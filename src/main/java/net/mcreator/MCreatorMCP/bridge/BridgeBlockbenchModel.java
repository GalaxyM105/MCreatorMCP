package net.mcreator.MCreatorMCP.bridge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.mcreator.ui.MCreator;

import java.io.File;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Strict Blockbench-to-vanilla-JSON conversion that delegates canonical storage,
 * generated-resource creation, binding, and rollback to the JSON model bridge.
 */
final class BridgeBlockbenchModel {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Pattern TEXTURE_KEY = Pattern.compile("[a-z0-9_]+");
    private static final Set<String> DIRECTIONS = Set.of("up", "down", "north", "south", "east", "west");
    private static final int MAX_SOURCE_BYTES = 1024 * 1024;
    private static final int MAX_ELEMENTS = 128;
    private static final int MAX_TEXTURE_ID_VARIABLES = 64;

    private BridgeBlockbenchModel() {
    }

    static Map<String, Object> convertBlockbenchModel(MCreator mcreator, ConvertBlockbenchModelTool.Args input)
            throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        String modelName = BridgeJsonModel.normalizeModelName(input.name);
        validateCanonicalTextureVariables(input.textures);
        Map<String, String> textureIdVariables = validateTextureIdVariables(input.textureIdVariables,
                input.textures.keySet());

        File source = resolveSourceFile(mcreator, input.sourcePath);
        JsonNode root = readSource(source);
        boolean nativeProject = isNativeBlockbenchProject(source);
        double[] uvResolution = nativeProject ? uvResolution(root) : new double[] { 16.0, 16.0 };
        JsonNode elementsNode = findElements(root);
        if (elementsNode.size() > MAX_ELEMENTS)
            throw new IllegalArgumentException("Blockbench source must not contain more than 128 elements");
        List<Set<String>> textureGroups = collectTextureGroups(root);

        List<CreateJsonModelTool.CuboidDefinition> elements = new ArrayList<>();
        int faceCount = 0;
        int skippedElements = 0;
        for (int i = 0; i < elementsNode.size(); i++) {
            JsonNode elementNode = elementsNode.get(i);
            String label = "elements[" + i + "]";
            if (!elementNode.isObject())
                throw new IllegalArgumentException("Blockbench " + label + " must be an object");
            if (elementNode.path("export").isBoolean() && !elementNode.path("export").asBoolean()) {
                skippedElements++;
                continue;
            }
            validateElementType(elementNode, label);
            validateFaceDirections(elementNode.path("faces"), label);
            if (nativeProject && !hasEnabledNativeFaces(elementNode)) {
                skippedElements++;
                continue;
            }
            validateSupportedCuboid(elementNode, label);

            CreateJsonModelTool.CuboidDefinition element = new CreateJsonModelTool.CuboidDefinition();
            element.from = vector3(elementNode.path("from"), "Blockbench " + label + ".from");
            element.to = vector3(elementNode.path("to"), "Blockbench " + label + ".to");
            element.rotation = convertRotation(elementNode, label, nativeProject);
            if (elementNode.path("shade").isBoolean())
                element.shade = elementNode.path("shade").asBoolean();
            element.faces = convertFaces(elementNode.path("faces"), label, textureGroups, textureIdVariables,
                    input.textures.keySet(), nativeProject, uvResolution[0], uvResolution[1]);
            if (element.faces.isEmpty()) {
                skippedElements++;
                continue;
            }
            faceCount += element.faces.size();
            elements.add(element);
        }
        if (elements.isEmpty())
            throw new IllegalArgumentException("Blockbench source does not contain any exportable cube elements");

        CreateJsonModelTool.Args conversion = new CreateJsonModelTool.Args();
        conversion.name = modelName;
        conversion.parent = "block/cube_all";
        conversion.textures = input.textures;
        conversion.elements = elements;
        conversion.bindElementName = input.bindElementName;

        Map<String, Object> result = BridgeJsonModel.createJsonModel(mcreator, conversion);
        result.put("converted", true);
        result.put("sourcePath", source.getAbsolutePath());
        result.put("sourceElementCount", elementsNode.size());
        result.put("skippedElementCount", skippedElements);
        result.put("faceCount", faceCount);
        result.put("textureIdVariableCount", textureIdVariables.size());
        return result;
    }

    private static File resolveSourceFile(MCreator mcreator, String rawPath) {
        if (rawPath == null || rawPath.isBlank())
            throw new IllegalArgumentException("sourcePath must not be empty");
        File source = new File(rawPath.trim());
        if (!source.isAbsolute())
            source = new File(mcreator.getWorkspace().getWorkspaceFolder(), rawPath.trim());
        source = source.getAbsoluteFile();
        String lowerName = source.getName().toLowerCase(Locale.ROOT);
        if (!lowerName.endsWith(".bbmodel") && !lowerName.endsWith(".json"))
            throw new IllegalArgumentException("Blockbench source file must use .bbmodel or .json extension: "
                    + source.getAbsolutePath());
        if (!source.isFile())
            throw new IllegalArgumentException("Blockbench source file not found: " + source.getAbsolutePath());
        if (!source.canRead())
            throw new IllegalArgumentException("Blockbench source file is not readable: " + source.getAbsolutePath());
        if (source.length() <= 0)
            throw new IllegalArgumentException("Blockbench source file is empty: " + source.getAbsolutePath());
        if (source.length() > MAX_SOURCE_BYTES)
            throw new IllegalArgumentException("Blockbench source file exceeds 1 MiB");
        return source;
    }

    private static JsonNode readSource(File source) throws Exception {
        JsonNode root;
        try {
            root = OBJECT_MAPPER.readTree(source);
        } catch (Exception e) {
            throw new IllegalArgumentException("Blockbench source is not valid JSON: " + source.getAbsolutePath());
        }
        if (root == null || !root.isObject())
            throw new IllegalArgumentException("Blockbench source root must be a JSON object");
        return root;
    }

    private static JsonNode findElements(JsonNode root) {
        JsonNode elements = root.path("model").path("elements");
        if (!elements.isArray() || elements.isEmpty())
            elements = root.path("elements");
        if (!elements.isArray() || elements.isEmpty())
            throw new IllegalArgumentException("Blockbench source does not contain a non-empty elements array");
        return elements;
    }

    private static boolean isNativeBlockbenchProject(File source) {
        return source.getName().toLowerCase(Locale.ROOT).endsWith(".bbmodel");
    }

    private static double[] uvResolution(JsonNode root) {
        double width = 16.0;
        double height = 16.0;
        JsonNode resolution = root.path("resolution");
        if (resolution.isObject()) {
            if (resolution.has("width")) {
                if (!resolution.path("width").isNumber() || !Double.isFinite(resolution.path("width").asDouble())
                        || resolution.path("width").asDouble() <= 0)
                    throw new IllegalArgumentException("Blockbench resolution.width must be a positive finite number");
                width = resolution.path("width").asDouble();
            }
            if (resolution.has("height")) {
                if (!resolution.path("height").isNumber() || !Double.isFinite(resolution.path("height").asDouble())
                        || resolution.path("height").asDouble() <= 0)
                    throw new IllegalArgumentException("Blockbench resolution.height must be a positive finite number");
                height = resolution.path("height").asDouble();
            }
        }
        return new double[] { width, height };
    }

    private static void validateCanonicalTextureVariables(Map<String, String> textures) {
        if (textures == null || textures.isEmpty())
            throw new IllegalArgumentException("textures must define at least one canonical texture variable");
        if (textures.size() > 64)
            throw new IllegalArgumentException("textures must not contain more than 64 entries");
        for (String key : textures.keySet()) {
            String normalized = key == null ? "" : key.trim();
            if (!TEXTURE_KEY.matcher(normalized).matches() || !normalized.equals(key))
                throw new IllegalArgumentException("textures key must use lowercase letters, digits, or '_': " + key);
        }
    }

    private static Map<String, String> validateTextureIdVariables(Map<String, String> input, Set<String> textureKeys) {
        if (input == null || input.isEmpty())
            return Map.of();
        if (input.size() > MAX_TEXTURE_ID_VARIABLES)
            throw new IllegalArgumentException("textureIdVariables must not contain more than 64 entries");
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : input.entrySet()) {
            String alias = entry.getKey() == null ? "" : entry.getKey().trim();
            if (alias.isEmpty() || alias.length() > 128 || !alias.equals(entry.getKey()))
                throw new IllegalArgumentException("textureIdVariables keys must be non-empty aliases up to 128 characters without leading/trailing whitespace");
            if (alias.startsWith("#"))
                alias = alias.substring(1);
            if (alias.isEmpty())
                throw new IllegalArgumentException("textureIdVariables keys must not consist only of '#'");
            String variable = entry.getValue() == null ? "" : entry.getValue().trim();
            if (!TEXTURE_KEY.matcher(variable).matches() || !textureKeys.contains(variable))
                throw new IllegalArgumentException("textureIdVariables value must reference a canonical texture variable: "
                        + entry.getValue());
            if (result.containsKey(alias))
                throw new IllegalArgumentException("textureIdVariables contains duplicate normalized alias: " + alias);
            result.put(alias, variable);
        }
        return result;
    }

    private static boolean hasEnabledNativeFaces(JsonNode node) {
        JsonNode faces = node.path("faces");
        if (!faces.isObject() || faces.isEmpty())
            return true;
        Iterator<Map.Entry<String, JsonNode>> entries = faces.fields();
        while (entries.hasNext()) {
            JsonNode face = entries.next().getValue();
            if (!face.isObject() || !face.path("texture").isNull())
                return true;
        }
        return false;
    }

    private static void validateElementType(JsonNode node, String label) {
        String type = node.path("type").asText("cube");
        if (!"cube".equals(type))
            throw new IllegalArgumentException("Blockbench " + label + " uses unsupported element type " + type
                    + "; only cube elements can be converted to vanilla JSON models");
    }

    private static void validateFaceDirections(JsonNode faces, String label) {
        if (!faces.isObject())
            return;
        Iterator<String> directions = faces.fieldNames();
        while (directions.hasNext()) {
            String rawDirection = directions.next();
            String direction = rawDirection.trim().toLowerCase(Locale.ROOT);
            if (!DIRECTIONS.contains(direction))
                throw new IllegalArgumentException("Blockbench " + label + ".faces contains unsupported direction "
                        + rawDirection);
        }
    }

    private static void validateSupportedCuboid(JsonNode node, String label) {
        if (node.path("mirror").isBoolean() && node.path("mirror").asBoolean())
            throw new IllegalArgumentException("Blockbench " + label + " uses mirrored UVs, which are not supported");
        if (node.path("inflate").isNumber() && node.path("inflate").asDouble() != 0.0)
            throw new IllegalArgumentException("Blockbench " + label + " uses inflate, which vanilla JSON models do not support");
        if (node.path("box_uv").isBoolean() && node.path("box_uv").asBoolean())
            throw new IllegalArgumentException("Blockbench " + label + " uses automatic box UVs; export explicit per-face UVs instead");
    }

    private static CreateJsonModelTool.RotationDefinition convertRotation(JsonNode elementNode, String label,
            boolean nativeProject) {
        JsonNode node = elementNode.path("rotation");
        if (!nativeProject) {
            if (node == null || node.isMissingNode() || node.isNull())
                return null;
            if (!node.isObject())
                throw new IllegalArgumentException("Blockbench " + label + ".rotation must be an object");
            CreateJsonModelTool.RotationDefinition rotation = new CreateJsonModelTool.RotationDefinition();
            rotation.origin = vector3(node.path("origin"), "Blockbench " + label + ".rotation.origin");
            rotation.axis = node.path("axis").asText("").trim().toLowerCase(Locale.ROOT);
            if (!node.path("angle").isNumber())
                throw new IllegalArgumentException("Blockbench " + label + ".rotation.angle must be numeric");
            rotation.angle = node.path("angle").asDouble();
            rotation.rescale = node.path("rescale").isBoolean() && node.path("rescale").asBoolean();
            return rotation;
        }

        boolean rescale = elementNode.path("rescale").isBoolean() && elementNode.path("rescale").asBoolean();
        if (node == null || node.isMissingNode() || node.isNull())
            return rescale ? nativeRotation(elementNode, label, new double[] { 0.0, 0.0, 0.0 }, true) : null;
        if (!node.isArray())
            throw new IllegalArgumentException("Blockbench " + label + ".rotation must be an array in a native project");
        List<Double> values = vector3(node, "Blockbench " + label + ".rotation");
        int rotatedAxes = 0;
        for (double value : values) {
            if (!Double.isFinite(value))
                throw new IllegalArgumentException("Blockbench " + label + ".rotation must contain finite angles");
            if (value != 0.0)
                rotatedAxes++;
        }
        if (rotatedAxes > 1)
            throw new IllegalArgumentException("Blockbench " + label
                    + " uses multi-axis rotation, which vanilla JSON element rotations do not support");
        if (rotatedAxes == 0 && !rescale)
            return null;
        return nativeRotation(elementNode, label, values.stream().mapToDouble(Double::doubleValue).toArray(), rescale);
    }

    private static CreateJsonModelTool.RotationDefinition nativeRotation(JsonNode elementNode, String label,
            double[] values, boolean rescale) {
        String axis = null;
        double angle = 0.0;
        String[] axes = { "x", "y", "z" };
        for (int i = 0; i < values.length; i++) {
            if (values[i] != 0.0) {
                axis = axes[i];
                angle = values[i];
                break;
            }
        }
        if (axis == null) {
            String savedAxis = elementNode.path("rotation_axis").asText("y").trim().toLowerCase(Locale.ROOT);
            axis = Set.of("x", "y", "z").contains(savedAxis) ? savedAxis : "y";
        }
        CreateJsonModelTool.RotationDefinition rotation = new CreateJsonModelTool.RotationDefinition();
        rotation.origin = elementNode.path("origin").isArray()
                ? vector3(elementNode.path("origin"), "Blockbench " + label + ".origin")
                : List.of(0.0, 0.0, 0.0);
        rotation.axis = axis;
        rotation.angle = angle;
        rotation.rescale = rescale;
        return rotation;
    }

    private static List<CreateJsonModelTool.FaceDefinition> convertFaces(JsonNode facesNode, String label,
            List<Set<String>> textureGroups, Map<String, String> textureIdVariables, Set<String> textureKeys,
            boolean nativeProject, double uvWidth, double uvHeight) {
        if (!facesNode.isObject() || facesNode.isEmpty())
            throw new IllegalArgumentException("Blockbench " + label + ".faces must define at least one face");
        List<CreateJsonModelTool.FaceDefinition> faces = new ArrayList<>();
        Iterator<Map.Entry<String, JsonNode>> iterator = facesNode.fields();
        while (iterator.hasNext()) {
            Map.Entry<String, JsonNode> entry = iterator.next();
            String direction = entry.getKey().trim().toLowerCase(Locale.ROOT);
            if (!DIRECTIONS.contains(direction))
                throw new IllegalArgumentException("Blockbench " + label + ".faces contains unsupported direction "
                        + entry.getKey());
            JsonNode faceNode = entry.getValue();
            String faceLabel = label + ".faces." + direction;
            if (!faceNode.isObject())
                throw new IllegalArgumentException("Blockbench " + faceLabel + " must be an object");
            if (nativeProject && faceNode.path("texture").isNull())
                continue;

            CreateJsonModelTool.FaceDefinition face = new CreateJsonModelTool.FaceDefinition();
            face.direction = direction;
            face.texture = resolveTextureKey(faceNode.path("texture"), faceLabel, textureGroups, textureIdVariables,
                    textureKeys);
            boolean faceEnabled = !nativeProject || !faceNode.path("enabled").isBoolean()
                    || faceNode.path("enabled").asBoolean();
            if (faceNode.has("uv") && faceEnabled) {
                face.uv = vector4(faceNode.path("uv"), "Blockbench " + faceLabel + ".uv");
                if (nativeProject) {
                    face.uv.set(0, face.uv.get(0) * 16.0 / uvWidth);
                    face.uv.set(1, face.uv.get(1) * 16.0 / uvHeight);
                    face.uv.set(2, face.uv.get(2) * 16.0 / uvWidth);
                    face.uv.set(3, face.uv.get(3) * 16.0 / uvHeight);
                }
            }
            if (faceNode.has("rotation")) {
                if (!faceNode.path("rotation").canConvertToInt() || faceNode.path("rotation").asDouble() % 1 != 0)
                    throw new IllegalArgumentException("Blockbench " + faceLabel + ".rotation must be an integer");
                face.rotation = faceNode.path("rotation").asInt();
            }
            if (faceNode.has("cullface")) {
                String cullface = faceNode.path("cullface").asText("").trim().toLowerCase(Locale.ROOT);
                if (!DIRECTIONS.contains(cullface))
                    throw new IllegalArgumentException("Blockbench " + faceLabel + ".cullface must be a valid direction");
                face.cullface = cullface;
            }
            if (faceNode.has("tintindex")) {
                if (!faceNode.path("tintindex").canConvertToInt() || faceNode.path("tintindex").asDouble() % 1 != 0)
                    throw new IllegalArgumentException("Blockbench " + faceLabel + ".tintindex must be an integer");
                face.tintindex = faceNode.path("tintindex").asInt();
            }
            faces.add(face);
        }
        return faces;
    }

    private static String resolveTextureKey(JsonNode textureNode, String faceLabel, List<Set<String>> textureGroups,
            Map<String, String> textureIdVariables, Set<String> textureKeys) {
        String raw = null;
        if (textureNode != null && textureNode.isTextual())
            raw = textureNode.asText().trim();
        else if (textureNode != null && textureNode.isNumber())
            raw = textureNode.asText();
        else if (textureNode != null && !textureNode.isMissingNode() && !textureNode.isNull())
            throw new IllegalArgumentException("Blockbench " + faceLabel + ".texture must be a string or number");
        if (raw != null && raw.startsWith("#"))
            raw = raw.substring(1);

        String mapped = raw == null || raw.isEmpty() ? null : textureIdVariables.get(raw);
        if (mapped != null)
            return mapped;
        if (raw != null && textureKeys.contains(raw))
            return raw;

        if (raw != null && !raw.isEmpty()) {
            String found = null;
            for (Set<String> group : textureGroups) {
                if (!group.contains(raw))
                    continue;
                for (String alias : group) {
                    String candidate = textureIdVariables.get(alias);
                    if (candidate == null)
                        continue;
                    if (found != null && !found.equals(candidate))
                        throw new IllegalArgumentException("Blockbench " + faceLabel
                                + " texture reference maps ambiguously to multiple canonical texture variables");
                    found = candidate;
                }
            }
            mapped = found;
        }
        if (mapped != null)
            return mapped;
        if (textureKeys.size() == 1)
            return textureKeys.iterator().next();
        if (raw == null || raw.isEmpty())
            throw new IllegalArgumentException("Blockbench " + faceLabel
                    + " does not reference a texture; provide a single canonical texture variable or textureIdVariables");
        throw new IllegalArgumentException("Blockbench " + faceLabel + " references unmapped texture '" + raw
                + "'; provide textureIdVariables for multi-texture Blockbench sources");
    }

    private static List<Set<String>> collectTextureGroups(JsonNode root) {
        List<Set<String>> groups = new ArrayList<>();
        JsonNode textures = root.path("textures");
        if (!textures.isArray())
            return groups;
        for (int i = 0; i < textures.size(); i++) {
            JsonNode texture = textures.get(i);
            if (!texture.isObject())
                continue;
            LinkedHashSet<String> aliases = new LinkedHashSet<>();
            addAlias(aliases, String.valueOf(i));
            addAlias(aliases, texture.path("id").asText(null));
            addAlias(aliases, texture.path("uuid").asText(null));
            addAlias(aliases, texture.path("name").asText(null));
            addPathAliases(aliases, texture.path("path").asText(null));
            addPathAliases(aliases, texture.path("relative_path").asText(null));
            addPathAliases(aliases, texture.path("source").asText(null));
            if (!aliases.isEmpty())
                groups.add(aliases);
        }
        return groups;
    }

    private static void addPathAliases(Set<String> aliases, String path) {
        addAlias(aliases, path);
        if (path == null)
            return;
        String normalized = path.trim();
        if (normalized.isEmpty())
            return;
        int slash = Math.max(normalized.lastIndexOf('/'), normalized.lastIndexOf('\\'));
        String basename = slash >= 0 ? normalized.substring(slash + 1) : normalized;
        if (basename.endsWith(".png"))
            basename = basename.substring(0, basename.length() - 4);
        addAlias(aliases, basename);
    }

    private static void addAlias(Set<String> aliases, String alias) {
        if (alias == null)
            return;
        String normalized = alias.trim();
        if (normalized.startsWith("#"))
            normalized = normalized.substring(1);
        if (!normalized.isEmpty())
            aliases.add(normalized);
    }

    private static List<Double> vector3(JsonNode node, String field) {
        if (!node.isArray() || node.size() != 3)
            throw new IllegalArgumentException(field + " must contain exactly three numeric coordinates");
        List<Double> result = new ArrayList<>(3);
        for (JsonNode value : node) {
            if (!value.isNumber())
                throw new IllegalArgumentException(field + " must contain only numeric coordinates");
            result.add(value.asDouble());
        }
        return result;
    }

    private static List<Double> vector4(JsonNode node, String field) {
        if (!node.isArray() || node.size() != 4)
            throw new IllegalArgumentException(field + " must contain exactly four numeric coordinates");
        List<Double> result = new ArrayList<>(4);
        for (JsonNode value : node) {
            if (!value.isNumber())
                throw new IllegalArgumentException(field + " must contain only numeric coordinates");
            result.add(value.asDouble());
        }
        return result;
    }
}
