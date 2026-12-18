package net.mcreator.MCreatorMCP.bridge;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.views.editor.image.metadata.MetadataManager;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.resources.Model;
import net.mcreator.workspace.resources.TexturedModel;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Read-only canonical inspection helpers for workspace assets and standalone model sources.
 */
final class BridgeAssetInspection {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern RESOURCE_LOCATION = Pattern.compile("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+");
    private static final Set<String> DIRECTIONS = Set.of("up", "down", "north", "south", "east", "west");
    private static final Set<Double> ROTATION_ANGLES = Set.of(-45.0, -22.5, 0.0, 22.5, 45.0);
    private static final Set<Integer> UV_ROTATIONS = Set.of(0, 90, 180, 270);

    private BridgeAssetInspection() {
    }

    static Map<String, Object> getAssetMetadata(MCreator mcreator, GetAssetMetadataTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = requireWorkspace(mcreator);
        String assetType = input.assetType == null ? "" : input.assetType.trim().toLowerCase(Locale.ROOT);
        return switch (assetType) {
            case "texture" -> textureMetadata(workspace, input);
            case "model" -> modelMetadata(workspace, input);
            default -> throw new IllegalArgumentException("assetType must be texture or model");
        };
    }

    static Map<String, Object> validateModel(MCreator mcreator, ValidateModelTool.Args input) {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = requireWorkspace(mcreator);
        File source = resolveModelSource(workspace, input.sourcePath);
        Map<String, Object> report = new LinkedHashMap<>();
        List<String> issues = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        report.put("path", source.getAbsolutePath());
        report.put("workspacePath", BridgeAssetLifecycle.workspaceRelative(workspace, source));
        report.put("size", source.length());
        String lowerName = source.getName().toLowerCase(Locale.ROOT);
        if (lowerName.endsWith(".json")) {
            report.put("format", "json");
            validateJsonModel(source, report, issues, warnings);
        } else {
            report.put("format", "obj");
            validateObjModel(source, report, issues, warnings);
        }
        report.put("valid", issues.isEmpty());
        report.put("issues", issues);
        report.put("warnings", warnings);
        return report;
    }

    private static Workspace requireWorkspace(MCreator mcreator) {
        Workspace workspace = mcreator.getWorkspace();
        if (workspace == null)
            throw new IllegalStateException("No workspace is currently open");
        return workspace;
    }

    private static Map<String, Object> textureMetadata(Workspace workspace, GetAssetMetadataTool.Args input)
            throws Exception {
        String textureName = BridgeAssetLifecycle.normalizeTextureName(input.assetName);
        if (input.modelType != null && !input.modelType.isBlank())
            throw new IllegalArgumentException("modelType is only valid when assetType is model");
        TextureMatch match = resolveTexture(workspace, textureName, input.textureType);
        LinkedHashSet<File> files = new LinkedHashSet<>();
        if (match.armorPair()) {
            files.add(match.armorLayerOne());
            files.add(match.armorLayerTwo());
        } else {
            files.add(match.primaryFile());
        }

        List<File> imageFiles = List.copyOf(files);
        for (File imageFile : imageFiles) {
            File mcmetaFile = new File(imageFile.getAbsolutePath() + ".mcmeta");
            if (mcmetaFile.isFile())
                files.add(mcmetaFile);
            File editorMetadataFile = MetadataManager.getMetadataFile(workspace, imageFile);
            if (editorMetadataFile.isFile())
                files.add(editorMetadataFile);
        }

        List<Map<String, Object>> fileEntries = new ArrayList<>();
        long totalSize = 0;
        int animationMetadataCount = 0;
        int editorMetadataCount = 0;
        for (File file : files) {
            String kind = file.getName().endsWith(".png.mcmeta") ? "animationMetadata"
                    : imageFiles.contains(file) ? "image" : "editorMetadata";
            if ("animationMetadata".equals(kind))
                animationMetadataCount++;
            if ("editorMetadata".equals(kind))
                editorMetadataCount++;
            totalSize += file.length();
            fileEntries.add(fileEntry(workspace, file, kind, "image".equals(kind)));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("assetType", "texture");
        result.put("assetName", textureName);
        result.put("textureType", match.textureType().getID());
        result.put("resourceFileCount", files.size());
        result.put("totalSizeBytes", totalSize);
        result.put("animationMetadataCount", animationMetadataCount);
        result.put("editorMetadataCount", editorMetadataCount);
        result.put("files", fileEntries);
        if (match.armorPair()) {
            result.put("armorLayerScope", "pair");
            result.put("layerOnePath", match.armorLayerOne().getAbsolutePath());
            result.put("layerTwoPath", match.armorLayerTwo().getAbsolutePath());
        } else {
            BufferedImage image = readImage(match.primaryFile());
            result.put("name", match.primaryFile().getName());
            result.put("path", match.primaryFile().getAbsolutePath());
            result.put("workspacePath", BridgeAssetLifecycle.workspaceRelative(workspace, match.primaryFile()));
            result.put("size", match.primaryFile().length());
            result.put("width", image.getWidth());
            result.put("height", image.getHeight());
        }
        return result;
    }

    private static TextureMatch resolveTexture(Workspace workspace, String textureName, @Nullable String rawType) {
        if (rawType != null && !rawType.isBlank()) {
            TextureType type = BridgeAssetLifecycle.parseTextureType(rawType);
            if (!type.isSupported(workspace) || workspace.getFolderManager().getTexturesFolder(type) == null)
                throw new IllegalArgumentException("textureType " + type.getID()
                        + " is not supported by the active generator");
            TextureMatch match = textureMatch(workspace, textureName, type);
            if (match == null)
                throw new IllegalArgumentException("Texture not found for type " + type.getID() + ": " + textureName);
            return match;
        }

        List<TextureMatch> matches = new ArrayList<>();
        for (TextureType type : TextureType.values()) {
            if (!type.isSupported(workspace) || workspace.getFolderManager().getTexturesFolder(type) == null)
                continue;
            TextureMatch match = textureMatch(workspace, textureName, type);
            if (match != null)
                matches.add(match);
        }
        if (matches.isEmpty())
            throw new IllegalArgumentException("Texture not found in any generator-supported texture type: " + textureName);
        if (matches.size() > 1) {
            List<String> types = matches.stream().map(match -> match.textureType().getID()).distinct().sorted().toList();
            throw new IllegalArgumentException("Texture name is ambiguous across types " + types
                    + "; pass textureType explicitly");
        }
        return matches.get(0);
    }

    private static @Nullable TextureMatch textureMatch(Workspace workspace, String textureName, TextureType type) {
        File exactFile = workspace.getFolderManager().getTextureFile(textureName, type);
        if (exactFile.isFile())
            return new TextureMatch(type, exactFile, null, null, false);
        if (type == TextureType.ARMOR) {
            File[] armorLayers = workspace.getFolderManager().getArmorTextureFilesForName(textureName);
            if (armorLayers[0].isFile() && armorLayers[1].isFile())
                return new TextureMatch(type, null, armorLayers[0], armorLayers[1], true);
        }
        return null;
    }

    private static Map<String, Object> modelMetadata(Workspace workspace, GetAssetMetadataTool.Args input) {
        if (input.textureType != null && !input.textureType.isBlank())
            throw new IllegalArgumentException("textureType is only valid when assetType is texture");
        Model.Type requestedType = BridgeAssetLifecycle.parseModelType(input.modelType);
        Model model = BridgeAssetLifecycle.resolveModel(workspace, input.assetName, requestedType);
        List<Map<String, Object>> files = new ArrayList<>();
        long totalSize = 0;
        for (File file : model.getFiles()) {
            totalSize += file.length();
            files.add(fileEntry(workspace, file, modelResourceKind(file, model), false));
        }

        List<Map<String, Object>> mappings = new ArrayList<>();
        int textureVariableCount = 0;
        String textureMappingError = null;
        Map<String, TexturedModel.TextureMapping> textureMappings = Map.of();
        try {
            workspace.getModelManager().invalidateCache(model.getFile());
            textureMappings = TexturedModel.getTextureMappingsForModel(workspace, model);
        } catch (Exception e) {
            textureMappingError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        }
        if (textureMappings == null)
            textureMappings = Map.of();
        for (Map.Entry<String, TexturedModel.TextureMapping> mappingEntry : textureMappings.entrySet().stream()
                .sorted(Map.Entry.comparingByKey()).toList()) {
            List<Map<String, Object>> textures = new ArrayList<>();
            Map<String, TextureHolder> textureMap = mappingEntry.getValue() == null ? null : mappingEntry.getValue().getTextureMap();
            if (textureMap == null)
                textureMap = Map.of();
            for (Map.Entry<String, TextureHolder> textureEntry : textureMap.entrySet().stream()
                    .sorted(Map.Entry.comparingByKey()).toList()) {
                TextureHolder holder = textureEntry.getValue();
                Map<String, Object> texture = new LinkedHashMap<>();
                texture.put("key", textureEntry.getKey());
                texture.put("texture", holder == null ? null : holder.getRawTextureName());
                texture.put("namespace", holder == null ? null : holder.namespace());
                textures.add(texture);
                textureVariableCount++;
            }
            Map<String, Object> mapping = new LinkedHashMap<>();
            mapping.put("name", mappingEntry.getKey());
            mapping.put("textures", textures);
            mappings.add(mapping);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("assetType", "model");
        result.put("assetName", model.getReadableName());
        result.put("modelType", model.getType().name().toLowerCase(Locale.ROOT));
        result.put("name", model.getFile().getName());
        result.put("path", model.getFile().getAbsolutePath());
        result.put("workspacePath", BridgeAssetLifecycle.workspaceRelative(workspace, model.getFile()));
        result.put("size", model.getFile().length());
        result.put("resourceFileCount", files.size());
        result.put("totalSizeBytes", totalSize);
        result.put("files", files);
        result.put("textureMappingCount", mappings.size());
        result.put("textureMappingVariableCount", textureVariableCount);
        result.put("textureMappings", mappings);
        if (textureMappingError != null)
            result.put("textureMappingError", textureMappingError);
        return result;
    }

    private static String modelResourceKind(File file, Model model) {
        if (file.equals(model.getFile()))
            return "model";
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".mtl"))
            return "material";
        if (name.endsWith(".textures"))
            return "textureMapping";
        return "companion";
    }

    private static Map<String, Object> fileEntry(Workspace workspace, File file, String kind, boolean image) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("kind", kind);
        entry.put("name", file.getName());
        entry.put("path", file.getAbsolutePath());
        entry.put("workspacePath", BridgeAssetLifecycle.workspaceRelative(workspace, file));
        entry.put("sizeBytes", file.length());
        if (image) {
            BufferedImage bufferedImage = readImage(file);
            entry.put("width", bufferedImage.getWidth());
            entry.put("height", bufferedImage.getHeight());
        }
        return entry;
    }

    private static BufferedImage readImage(File file) {
        try {
            BufferedImage image = ImageIO.read(file);
            if (image == null)
                throw new IllegalStateException("Texture file is not a readable image: " + file.getAbsolutePath());
            return image;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Texture file is not a readable image: " + file.getAbsolutePath());
        }
    }

    private record TextureMatch(TextureType textureType, @Nullable File primaryFile, @Nullable File armorLayerOne,
            @Nullable File armorLayerTwo, boolean armorPair) {
    }

    private static File resolveModelSource(Workspace workspace, @Nullable String rawPath) {
        if (rawPath == null || rawPath.isBlank())
            throw new IllegalArgumentException("sourcePath must not be empty");
        File source = new File(rawPath.trim());
        if (!source.isAbsolute())
            source = new File(workspace.getWorkspaceFolder(), rawPath.trim());
        source = source.getAbsoluteFile();
        String lowerName = source.getName().toLowerCase(Locale.ROOT);
        if (!lowerName.endsWith(".json") && !lowerName.endsWith(".obj"))
            throw new IllegalArgumentException("Model source file must use .json or .obj extension: "
                    + source.getAbsolutePath());
        if (!source.isFile())
            throw new IllegalArgumentException("Model source file not found: " + source.getAbsolutePath());
        if (!source.canRead())
            throw new IllegalArgumentException("Model source file is not readable: " + source.getAbsolutePath());
        if (source.length() <= 0)
            throw new IllegalArgumentException("Model source file is empty: " + source.getAbsolutePath());
        return source;
    }

    private static void validateJsonModel(File source, Map<String, Object> report, List<String> issues,
            List<String> warnings) {
        JsonNode root;
        try (JsonParser parser = MAPPER.getFactory().createParser(source)) {
            root = MAPPER.readTree(parser);
            if (root != null && parser.nextToken() != null) {
                issues.add("Model JSON must not contain content after the root object");
                return;
            }
        } catch (Exception e) {
            report.put("valid", false);
            issues.add("Model source is not valid JSON");
            return;
        }
        if (root == null || !root.isObject()) {
            issues.add("Model JSON root must be an object");
            return;
        }

        boolean hasParent = root.has("parent");
        boolean parentSyntaxValid = false;
        String parent = null;
        if (hasParent) {
            if (!root.path("parent").isTextual() || root.path("parent").asText().isBlank()) {
                issues.add("parent must be a non-empty string");
            } else {
                try {
                    parent = BridgeJsonModel.normalizeParent(root.path("parent").asText());
                    parentSyntaxValid = true;
                } catch (IllegalArgumentException e) {
                    issues.add(e.getMessage());
                }
            }
        }

        JsonNode texturesNode = root.get("textures");
        boolean hasTextures = texturesNode != null;
        TextureObjectValidation textureValidation = validateTextureObject(texturesNode, issues, warnings);
        Set<String> textureKeys = textureValidation.keys();
        JsonNode elementsNode = root.get("elements");
        boolean hasElements = elementsNode != null;
        if (!hasParent && !hasElements)
            issues.add("Model must define 'parent' or 'elements'");

        int[] counts = validateElements(elementsNode, textureKeys, issues, warnings);
        if (parentSyntaxValid && !hasElements)
            validateParentTextureContract(parent, textureKeys, warnings);

        report.put("hasParent", hasParent);
        report.put("hasTextures", hasTextures);
        report.put("hasElements", hasElements);
        report.put("textureCount", texturesNode != null && texturesNode.isObject() ? texturesNode.size() : 0);
        report.put("validTextureCount", textureValidation.validTextureCount());
        report.put("elementCount", counts[0]);
        report.put("faceCount", counts[1]);
    }

    private static TextureObjectValidation validateTextureObject(@Nullable JsonNode texturesNode, List<String> issues,
            List<String> warnings) {
        Set<String> keys = new LinkedHashSet<>();
        int validTextureCount = 0;
        if (texturesNode == null)
            return new TextureObjectValidation(keys, validTextureCount);
        if (!texturesNode.isObject()) {
            issues.add("textures must be an object");
            return new TextureObjectValidation(keys, validTextureCount);
        }
        Map<String, String> aliases = new LinkedHashMap<>();
        for (Iterator<Map.Entry<String, JsonNode>> it = texturesNode.fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> entry = it.next();
            String key = entry.getKey();
            keys.add(key);
            JsonNode value = entry.getValue();
            if (!value.isTextual() || value.asText().isBlank()) {
                issues.add("texture reference must be a non-empty string: " + key);
            } else {
                String texture = value.asText();
                if (texture.startsWith("#")) {
                    String alias = texture.substring(1);
                    if (alias.isBlank()) {
                        issues.add("texture alias for key " + key + " must reference a texture variable");
                    } else {
                        aliases.put(key, alias);
                        validTextureCount++;
                    }
                } else if (!RESOURCE_LOCATION.matcher(texture).matches() || texture.contains("..")
                        || texture.startsWith("/") || texture.endsWith("/")) {
                    issues.add("texture reference for key " + key + " must be a valid lowercase resource location");
                } else {
                    validTextureCount++;
                }
            }
        }
        for (Map.Entry<String, String> alias : aliases.entrySet()) {
            if (!keys.contains(alias.getValue()))
                warnings.add("texture alias references texture key " + alias.getValue()
                        + " that is not defined locally; it must be supplied by the model inheritance chain");
        }
        Set<String> reportedCycles = new LinkedHashSet<>();
        for (String start : aliases.keySet()) {
            Map<String, Integer> seen = new LinkedHashMap<>();
            List<String> path = new ArrayList<>();
            String current = start;
            while (aliases.containsKey(current)) {
                Integer priorIndex = seen.get(current);
                if (priorIndex != null) {
                    List<String> cycleNodes = path.subList(priorIndex, path.size());
                    String identity = new TreeSet<>(cycleNodes).toString();
                    if (reportedCycles.add(identity))
                        warnings.add("texture aliases contain a local reference cycle that must be broken by the model inheritance chain: "
                                + String.join(" -> ", cycleNodes) + " -> " + current);
                    break;
                }
                seen.put(current, path.size());
                path.add(current);
                current = aliases.get(current);
            }
        }
        return new TextureObjectValidation(keys, validTextureCount);
    }

    private record TextureObjectValidation(Set<String> keys, int validTextureCount) {
    }

    private static int[] validateElements(@Nullable JsonNode elementsNode, Set<String> textureKeys,
            List<String> issues, List<String> warnings) {
        if (elementsNode == null)
            return new int[] { 0, 0 };
        if (!elementsNode.isArray()) {
            issues.add("elements must be an array");
            return new int[] { 0, 0 };
        }
        if (elementsNode.isEmpty())
            warnings.add("elements is empty; the model defines no cuboids");
        int elementCount = 0;
        int faceCount = 0;
        for (int i = 0; i < elementsNode.size(); i++) {
            JsonNode element = elementsNode.get(i);
            String label = "elements[" + i + "]";
            if (!element.isObject()) {
                issues.add(label + " must be an object");
                continue;
            }
            elementCount++;
            boolean fromValid = validateVector(element.path("from"), label + ".from", 3, -16, 32, issues);
            boolean toValid = validateVector(element.path("to"), label + ".to", 3, -16, 32, issues);
            if (fromValid && toValid) {
                for (int axis = 0; axis < 3; axis++) {
                    double from = element.path("from").path(axis).asDouble();
                    double to = element.path("to").path(axis).asDouble();
                    if (to < from)
                        issues.add(label + ".to must not be lower than from on any axis");
                    if (to - from > 48)
                        issues.add(label + " must not exceed 48 units on any axis");
                }
            }
            validateRotation(element.path("rotation"), label, issues);
            faceCount += validateFaces(element.path("faces"), label, textureKeys, issues, warnings);
        }
        return new int[] { elementCount, faceCount };
    }

    private static boolean validateVector(JsonNode vector, String label, int size, List<String> issues) {
        if (!vector.isArray() || vector.size() != size) {
            issues.add(label + " must contain exactly " + size + " coordinates");
            return false;
        }
        boolean valid = true;
        for (int i = 0; i < size; i++) {
            JsonNode value = vector.path(i);
            if (!value.isNumber() || !Double.isFinite(value.asDouble())) {
                issues.add(label + " coordinates must be finite numbers");
                valid = false;
            }
        }
        return valid;
    }

    private static boolean validateVector(JsonNode vector, String label, int size, double min, double max,
            List<String> issues) {
        if (!validateVector(vector, label, size, issues))
            return false;
        boolean valid = true;
        for (int i = 0; i < size; i++) {
            double value = vector.path(i).asDouble();
            if (value < min || value > max) {
                issues.add(label + " coordinates must be values from " + min + " to " + max);
                valid = false;
            }
        }
        return valid;
    }

    private static void validateRotation(JsonNode rotation, String elementLabel, List<String> issues) {
        if (rotation == null || rotation.isMissingNode() || rotation.isNull())
            return;
        if (!rotation.isObject()) {
            issues.add(elementLabel + ".rotation must be an object");
            return;
        }
        validateVector(rotation.path("origin"), elementLabel + ".rotation.origin", 3, issues);
        JsonNode axis = rotation.path("axis");
        if (!axis.isTextual() || !Set.of("x", "y", "z").contains(axis.asText()))
            issues.add(elementLabel + ".rotation.axis must be x, y, or z");
        JsonNode angle = rotation.path("angle");
        if (!angle.isNumber() || !ROTATION_ANGLES.contains(angle.asDouble()))
            issues.add(elementLabel + ".rotation.angle must be -45, -22.5, 0, 22.5, or 45");
        JsonNode rescale = rotation.path("rescale");
        if (!rescale.isMissingNode() && !rescale.isBoolean())
            issues.add(elementLabel + ".rotation.rescale must be a boolean");
    }

    private static int validateFaces(JsonNode faces, String elementLabel, Set<String> textureKeys,
            List<String> issues, List<String> warnings) {
        if (!faces.isObject()) {
            issues.add(elementLabel + ".faces must be an object");
            return 0;
        }
        if (faces.isEmpty())
            warnings.add(elementLabel + ".faces is empty; the cuboid defines no visible faces");
        int faceCount = 0;
        for (Iterator<Map.Entry<String, JsonNode>> it = faces.fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> faceEntry = it.next();
            String direction = faceEntry.getKey();
            String faceLabel = elementLabel + ".faces." + faceEntry.getKey();
            JsonNode face = faceEntry.getValue();
            if (face.isObject())
                faceCount++;
            if (!DIRECTIONS.contains(direction)) {
                issues.add(faceLabel + " direction must be up, down, north, south, east, or west");
                continue;
            }
            if (!face.isObject()) {
                issues.add(faceLabel + " must be an object");
                continue;
            }
            JsonNode texture = face.path("texture");
            if (!texture.isTextual() || texture.asText().isBlank()) {
                issues.add(faceLabel + ".texture must be a non-empty texture reference");
            } else {
                String reference = texture.asText();
                if (reference.startsWith("#")) {
                    String key = reference.substring(1);
                    if (!key.isEmpty() && !textureKeys.contains(key)) {
                        warnings.add(faceLabel + ".texture references texture key " + key
                                + " that is not defined locally; it must be supplied by the model inheritance chain");
                    } else if (key.isEmpty()) {
                        issues.add(faceLabel + ".texture references an empty texture variable");
                    }
                } else if (!RESOURCE_LOCATION.matcher(reference).matches() || reference.contains("..")
                        || reference.startsWith("/") || reference.endsWith("/")) {
                    issues.add(faceLabel + ".texture must be a texture variable reference or valid lowercase resource location");
                }
            }
            JsonNode uv = face.path("uv");
            if (!uv.isMissingNode() && !uv.isNull() && validateVector(uv, faceLabel + ".uv", 4, issues)) {
                for (int i = 0; i < 4; i++) {
                    if (uv.path(i).asDouble() < 0 || uv.path(i).asDouble() > 16) {
                        warnings.add(faceLabel + ".uv coordinates are outside the usual 0 to 16 texture range");
                        break;
                    }
                }
                if (uv.path(2).asDouble() == uv.path(0).asDouble() || uv.path(3).asDouble() == uv.path(1).asDouble())
                    issues.add(faceLabel + ".uv must have nonzero width and height");
            }
            JsonNode rotation = face.path("rotation");
            if (!rotation.isMissingNode() && (!rotation.isInt() || !UV_ROTATIONS.contains(rotation.asInt())))
                issues.add(faceLabel + ".rotation must be 0, 90, 180, or 270");
            JsonNode cullface = face.path("cullface");
            if (!cullface.isMissingNode() && (!cullface.isTextual()
                    || !DIRECTIONS.contains(cullface.asText())))
                issues.add(faceLabel + ".cullface must be up, down, north, south, east, or west");
            JsonNode tintindex = face.path("tintindex");
            if (!tintindex.isMissingNode()) {
                if (!tintindex.isInt())
                    issues.add(faceLabel + ".tintindex must be an integer");
                else if (tintindex.asInt() < 0)
                    warnings.add(faceLabel + ".tintindex is negative and will not select a tint color");
            }
        }
        return faceCount;
    }

    private static void validateParentTextureContract(String parent, Set<String> textureKeys, List<String> warnings) {
        String path = parent.contains(":") ? parent.substring(parent.indexOf(':') + 1) : parent;
        if (path.endsWith("cube_all") && !textureKeys.contains("all"))
            warnings.add("textures does not define key 'all' locally for parent cube_all; it must be supplied by the model inheritance chain");
        if (path.endsWith("/cube") || path.equals("cube")) {
            for (String key : List.of("down", "up", "north", "south", "east", "west")) {
                if (!textureKeys.contains(key))
                    warnings.add("textures does not define key '" + key
                            + "' locally for parent cube; it must be supplied by the model inheritance chain");
            }
        }
        if (path.endsWith("generated") && !textureKeys.contains("layer0"))
            warnings.add("textures does not define key 'layer0' locally for parent item/generated; it must be supplied by the model inheritance chain");
    }

    private static void validateObjModel(File source, Map<String, Object> report, List<String> issues,
            List<String> warnings) {
        try {
            BridgeObjModel.ObjInspection inspection = BridgeObjModel.inspectObjModel(source);
            report.put("vertexCount", inspection.vertexCount());
            report.put("textureCoordinateCount", inspection.textureCoordinateCount());
            report.put("normalCount", inspection.normalCount());
            report.put("faceCount", inspection.faceCount());
            report.put("cuboidConversionCompatible", inspection.cuboidConversionCompatible());
            report.put("convertibleFaceCount", inspection.convertibleFaceCount());
            report.put("emittedFaceCount", inspection.emittedFaceCount());
            if (inspection.textureCoordinateCount() == 0)
                warnings.add("OBJ source contains no texture coordinates");
            if (inspection.normalCount() == 0)
                warnings.add("OBJ source contains no normals");
            if (!inspection.cuboidConversionCompatible())
                warnings.add("OBJ source is valid Wavefront geometry but not compatible with simple cuboid conversion: "
                        + inspection.cuboidConversionIssue());
        } catch (IllegalArgumentException e) {
            issues.add(e.getMessage());
        } catch (Exception e) {
            issues.add("OBJ source could not be read as UTF-8 Wavefront geometry");
        }
    }
}
