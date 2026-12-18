package net.mcreator.MCreatorMCP.bridge;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import net.mcreator.element.ModElementType;
import net.mcreator.generator.GeneratorTokens;
import net.mcreator.generator.io.GradleTrackingFileIO;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.action.impl.workspace.resources.ModelImportActions;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.resources.ModelUtils;
import net.mcreator.workspace.resources.TexturedModel;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

final class BridgeJsonModel {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Pattern MODEL_NAME = Pattern.compile("[a-z0-9][a-z0-9_.-]*");
    private static final Pattern PARENT_NAME = Pattern.compile("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+");
    private static final Pattern TEXTURE_KEY = Pattern.compile("[a-z0-9_]+");
    private static final Set<String> DIRECTIONS = Set.of("up", "down", "north", "south", "east", "west");
    private static final Set<Double> ROTATION_ANGLES = Set.of(-45.0, -22.5, 0.0, 22.5, 45.0);
    private static final Set<Integer> UV_ROTATIONS = Set.of(0, 90, 180, 270);
    private static final int MAX_ELEMENTS = 128;
    private static final int MAX_TEXTURES = 64;
    private static final int MAX_MODEL_BYTES = 256 * 1024;

    private BridgeJsonModel() {
    }

    static Map<String, Object> createJsonModel(MCreator mcreator, CreateJsonModelTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        String modelName = normalizeModelName(input.name);
        String parent = normalizeParent(input.parent);
        LinkedHashMap<String, String> textures = validateTextures(mcreator, input.textures);
        validateGeometry(input.elements, textures);
        if (input.elements == null || input.elements.isEmpty())
            validateParentTextureContract(parent, textures);

        ModElement bindTarget = null;
        if (input.bindElementName != null && !input.bindElementName.isBlank()) {
            bindTarget = BridgeElementLifecycle.requireElement(mcreator, input.bindElementName.trim());
            validateBindTarget(bindTarget);
            if (bindTarget.getType() == ModElementType.ITEM && textures.containsKey("particle"))
                throw new IllegalArgumentException(
                        "texture key 'particle' is reserved by generated item model wrappers and cannot be overridden when binding an item");
        }

        String modelJson = generateModelJson(parent, textures.keySet(), input.elements);
        byte[] modelBytes = modelJson.getBytes(StandardCharsets.UTF_8);
        if (modelBytes.length > MAX_MODEL_BYTES)
            throw new IllegalArgumentException("Generated model JSON exceeds 256 KiB");

        File modelsDir = mcreator.getFolderManager().getModelsDir();
        File modelFile = new File(modelsDir, modelName + ".json");
        File textureMappingFile = new File(modelsDir, modelName + ".json.textures");
        File copiedModelFile = copiedJsonModelFile(mcreator, modelName);
        if (modelFile.exists())
            throw new IllegalArgumentException("Model " + modelName + " already exists");
        if (textureMappingFile.exists())
            throw new IllegalArgumentException("Texture mapping for model " + modelName + " already exists");
        if (copiedModelFile.exists())
            throw new IllegalArgumentException(
                    "Generated custom model output already exists for " + modelName + "; remove the stale generated file or regenerate the workspace");
        if (!mcreator.getGeneratorStats().hasBaseCoverage("model_json"))
            throw new IllegalArgumentException("JSON models are not supported by the current generator");
        if (!Files.isWritable(nearestExistingParent(modelFile.toPath())))
            throw new IllegalArgumentException("The workspace models folder is not writable");
        if (!Files.isWritable(nearestExistingParent(copiedModelFile.toPath())))
            throw new IllegalArgumentException("The generated custom model folder is not writable");

        LinkedHashMap<String, TextureHolder> textureHolders = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : textures.entrySet())
            textureHolders.put(entry.getKey(), new TextureHolder(mcreator.getWorkspace(), entry.getValue()));
        Map<String, TexturedModel.TextureMapping> textureMappings = Map.of("default",
                new TexturedModel.TextureMapping("default", textureHolders));
        String expectedTextureMappingJson = TexturedModel.getJSONForTextureMapping(textureMappings);
        String expectedCopiedModelJson = ModelUtils.removeInlineTexturesSectionFromJSONModel(modelJson);
        String modelResourceName = modelName + ":default";
        List<java.nio.file.Path> directoriesCreatedByCopy = missingDirectoriesUpTo(
                copiedModelFile.getParentFile().toPath(), mcreator.getGenerator().getResourceRoot().toPath());
        boolean modelsDirMissing = !Files.exists(modelsDir.toPath(), LinkOption.NOFOLLOW_LINKS);

        boolean importAttempted = false;
        try {
            importAttempted = true;
            ModelImportActions.importJSONModel(mcreator.getWorkspace(), modelName, modelJson, textureMappings);
            verifyWrittenFile(modelFile, modelJson, "model JSON");
            verifyWrittenFile(textureMappingFile, expectedTextureMappingJson, "model texture mapping");
            GradleTrackingFileIO.writeFile(mcreator, expectedCopiedModelJson, copiedModelFile);
            verifyWrittenFile(copiedModelFile, expectedCopiedModelJson, "generated custom model");

            BridgeElementLifecycle.GEResult validationResult = null;
            if (bindTarget != null) {
                validationResult = BridgeElementLifecycle.updateExistingElement(mcreator, bindTarget, element -> {
                    if (element instanceof net.mcreator.element.types.Block block) {
                        block.renderType = 2;
                        block.customModelName = modelResourceName;
                    } else if (element instanceof net.mcreator.element.types.Item item) {
                        item.renderType = 1;
                        item.customModelName = modelResourceName;
                    } else {
                        throw new IllegalArgumentException("bindElementName must reference a Block or Item element");
                    }
                }, null);
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("created", true);
            result.put("modelName", modelName);
            result.put("modelResourceName", modelResourceName);
            result.put("modelType", "JSON");
            result.put("parent", parent);
            result.put("modelPath", modelFile.getAbsolutePath());
            result.put("textureMappingPath", textureMappingFile.getAbsolutePath());
            result.put("generatedModelPath", copiedModelFile.getAbsolutePath());
            result.put("textureKeys", List.copyOf(textures.keySet()));
            result.put("elementCount", input.elements == null ? 0 : input.elements.size());
            if (bindTarget != null) {
                result.put("bound", true);
                result.put("elementName", bindTarget.getName());
                result.put("elementType", bindTarget.getType().getRegistryName());
                result.put("renderType", bindTarget.getType() == ModElementType.BLOCK ? 2 : 1);
                if (validationResult != null)
                    result.put("validationResults",
                            BridgeElementLifecycle.validationSummary(validationResult.validationResults()));
            } else {
                result.put("bound", false);
            }
            return result;
        } catch (Exception e) {
            if (importAttempted) {
                try {
                    Files.deleteIfExists(modelFile.toPath());
                    Files.deleteIfExists(textureMappingFile.toPath());
                    GradleTrackingFileIO.deleteFile(mcreator, copiedModelFile);
                    Files.deleteIfExists(copiedModelFile.toPath());
                    for (java.nio.file.Path directory : directoriesCreatedByCopy)
                        Files.deleteIfExists(directory);
                    if (modelsDirMissing)
                        Files.deleteIfExists(modelsDir.toPath());
                    mcreator.getWorkspace().getModelManager().invalidateCache(modelFile);
                } catch (Exception rollbackFailure) {
                    e.addSuppressed(rollbackFailure);
                }
            }
            throw e;
        }
    }

    static String normalizeModelName(String rawName) {
        if (rawName == null || rawName.isBlank())
            throw new IllegalArgumentException("name must not be empty");
        String name = rawName.trim();
        if (name.endsWith(".json"))
            name = name.substring(0, name.length() - 5);
        if (name.isEmpty() || name.length() > 128 || !MODEL_NAME.matcher(name).matches())
            throw new IllegalArgumentException(
                    "name must be a lowercase flat JSON model resource name without '/' or .json");
        if (name.endsWith(".geo"))
            throw new IllegalArgumentException("name must not end with .geo because MCreator treats .geo.json files as Bedrock models");
        return name;
    }

    static String normalizeParent(String rawParent) {
        String parent = rawParent == null || rawParent.isBlank() ? "block/cube_all" : rawParent.trim();
        if (parent.length() > 128 || !PARENT_NAME.matcher(parent).matches() || parent.contains("..")
                || parent.startsWith("/") || parent.endsWith("/"))
            throw new IllegalArgumentException("parent must be a valid lowercase model resource location");
        return parent;
    }

    private static LinkedHashMap<String, String> validateTextures(MCreator mcreator, Map<String, String> input) {
        if (input == null || input.isEmpty())
            throw new IllegalArgumentException("textures must define at least one texture variable");
        if (input.size() > MAX_TEXTURES)
            throw new IllegalArgumentException("textures must not contain more than 64 entries");
        LinkedHashMap<String, String> textures = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : input.entrySet()) {
            String key = entry.getKey() == null ? "" : entry.getKey().trim();
            if (!TEXTURE_KEY.matcher(key).matches())
                throw new IllegalArgumentException("textures key must use lowercase letters, digits, or '_': " + key);
            String texture = normalizeTextureName(entry.getValue());
            if (!mcreator.getFolderManager().getTextureFile(texture, TextureType.BLOCK).isFile())
                throw new IllegalArgumentException("Block texture " + texture + " does not exist for key " + key);
            textures.put(key, texture);
        }
        return textures;
    }

    static String normalizeTextureName(String rawTexture) {
        if (rawTexture == null || rawTexture.isBlank())
            throw new IllegalArgumentException("texture names must not be empty");
        String texture = rawTexture.trim();
        if (texture.endsWith(".png"))
            texture = texture.substring(0, texture.length() - 4);
        if (texture.isEmpty() || texture.length() > 128 || !MODEL_NAME.matcher(texture).matches())
            throw new IllegalArgumentException("texture names must be lowercase flat texture resource names");
        return texture;
    }

    private static void validateParentTextureContract(String parent, Map<String, String> textures) {
        String path = parent.contains(":") ? parent.substring(parent.indexOf(':') + 1) : parent;
        if (path.endsWith("cube_all") && !textures.containsKey("all"))
            throw new IllegalArgumentException("textures must define key 'all' when parent is cube_all without explicit elements");
        if (path.endsWith("/cube") || path.equals("cube")) {
            for (String key : List.of("down", "up", "north", "south", "east", "west")) {
                if (!textures.containsKey(key))
                    throw new IllegalArgumentException(
                            "textures must define key '" + key + "' when parent is cube without explicit elements");
            }
        }
        if (path.endsWith("generated") && !textures.containsKey("layer0"))
            throw new IllegalArgumentException("textures must define key 'layer0' when parent is item/generated without explicit elements");
    }

    private static void validateGeometry(List<CreateJsonModelTool.CuboidDefinition> elements,
            Map<String, String> textures) {
        if (elements == null)
            return;
        if (elements.size() > MAX_ELEMENTS)
            throw new IllegalArgumentException("elements must not contain more than 128 cuboids");
        for (int i = 0; i < elements.size(); i++) {
            CreateJsonModelTool.CuboidDefinition element = elements.get(i);
            if (element == null)
                throw new IllegalArgumentException("elements[" + i + "] must not be null");
            validateVector(element.from, "elements[" + i + "].from", -16, 32);
            validateVector(element.to, "elements[" + i + "].to", -16, 32);
            for (int axis = 0; axis < 3; axis++) {
                if (element.to.get(axis) <= element.from.get(axis))
                    throw new IllegalArgumentException("elements[" + i + "].to must be greater than from on every axis");
                if (element.to.get(axis) - element.from.get(axis) > 48)
                    throw new IllegalArgumentException("elements[" + i + "] must not exceed 48 units on any axis");
            }
            if (element.rotation != null)
                validateRotation(element.rotation, i);
            validateFaces(element.faces, textures, i);
        }
    }

    private static void validateRotation(CreateJsonModelTool.RotationDefinition rotation, int elementIndex) {
        validateVector(rotation.origin, "elements[" + elementIndex + "].rotation.origin", -16, 32);
        String axis = rotation.axis == null ? "" : rotation.axis.trim().toLowerCase(Locale.ROOT);
        if (!Set.of("x", "y", "z").contains(axis))
            throw new IllegalArgumentException("elements[" + elementIndex + "].rotation.axis must be x, y, or z");
        if (rotation.angle == null || !ROTATION_ANGLES.contains(rotation.angle))
            throw new IllegalArgumentException(
                    "elements[" + elementIndex + "].rotation.angle must be -45, -22.5, 0, 22.5, or 45");
    }

    private static void validateFaces(List<CreateJsonModelTool.FaceDefinition> faces, Map<String, String> textures,
            int elementIndex) {
        if (faces == null || faces.isEmpty())
            throw new IllegalArgumentException("elements[" + elementIndex + "].faces must define at least one face");
        if (faces.size() > 6)
            throw new IllegalArgumentException("elements[" + elementIndex + "].faces must not contain more than 6 faces");
        Set<String> usedDirections = new HashSet<>();
        for (int faceIndex = 0; faceIndex < faces.size(); faceIndex++) {
            CreateJsonModelTool.FaceDefinition face = faces.get(faceIndex);
            if (face == null)
                throw new IllegalArgumentException("elements[" + elementIndex + "].faces[" + faceIndex + "] must not be null");
            String direction = normalizeDirection(face.direction);
            if (!usedDirections.add(direction))
                throw new IllegalArgumentException(
                        "elements[" + elementIndex + "].faces must not repeat direction " + direction);
            String textureKey = face.texture == null || face.texture.isBlank() ? "all" : face.texture.trim();
            if (!textures.containsKey(textureKey))
                throw new IllegalArgumentException("elements[" + elementIndex + "].faces[" + faceIndex
                        + "] references undefined texture key " + textureKey);
            if (face.uv != null) {
                validateVector4(face.uv, "elements[" + elementIndex + "].faces[" + faceIndex + "].uv");
                if (face.uv.get(2) <= face.uv.get(0) || face.uv.get(3) <= face.uv.get(1))
                    throw new IllegalArgumentException("elements[" + elementIndex + "].faces[" + faceIndex
                            + "].uv must have positive width and height");
            }
            if (face.rotation != null && !UV_ROTATIONS.contains(face.rotation))
                throw new IllegalArgumentException(
                        "elements[" + elementIndex + "].faces[" + faceIndex + "].rotation must be 0, 90, 180, or 270");
            if (face.cullface != null && !face.cullface.isBlank())
                normalizeDirection(face.cullface);
            if (face.tintindex != null && face.tintindex < 0)
                throw new IllegalArgumentException(
                        "elements[" + elementIndex + "].faces[" + faceIndex + "].tintindex must be non-negative");
        }
    }

    private static String normalizeDirection(String direction) {
        String normalized = direction == null ? "" : direction.trim().toLowerCase(Locale.ROOT);
        if (!DIRECTIONS.contains(normalized))
            throw new IllegalArgumentException("direction must be up, down, north, south, east, or west");
        return normalized;
    }

    private static void validateVector(List<Double> vector, String field, double min, double max) {
        if (vector == null || vector.size() != 3)
            throw new IllegalArgumentException(field + " must contain exactly three coordinates");
        for (Double value : vector) {
            if (value == null || !Double.isFinite(value) || value < min || value > max)
                throw new IllegalArgumentException(field + " coordinates must be finite values from " + min + " to " + max);
        }
    }

    private static void validateVector4(List<Double> vector, String field) {
        if (vector == null || vector.size() != 4)
            throw new IllegalArgumentException(field + " must contain exactly four coordinates");
        for (Double value : vector) {
            if (value == null || !Double.isFinite(value) || value < 0 || value > 16)
                throw new IllegalArgumentException(field + " coordinates must be finite values from 0 to 16");
        }
    }

    static String generateModelJson(String parent, Set<String> textureKeys,
            List<CreateJsonModelTool.CuboidDefinition> elements) {
        ObjectNode root = OBJECT_MAPPER.createObjectNode();
        root.put("parent", parent);
        ObjectNode texturesNode = root.putObject("textures");
        for (String key : textureKeys)
            texturesNode.put(key, "#" + key);
        if (elements != null && !elements.isEmpty()) {
            ArrayNode elementsNode = root.putArray("elements");
            for (CreateJsonModelTool.CuboidDefinition element : elements) {
                ObjectNode elementNode = elementsNode.addObject();
                addVector(elementNode.putArray("from"), element.from);
                addVector(elementNode.putArray("to"), element.to);
                if (element.rotation != null) {
                    ObjectNode rotationNode = elementNode.putObject("rotation");
                    addVector(rotationNode.putArray("origin"), element.rotation.origin);
                    rotationNode.put("axis", element.rotation.axis.trim().toLowerCase(Locale.ROOT));
                    rotationNode.put("angle", element.rotation.angle);
                    if (element.rotation.rescale != null)
                        rotationNode.put("rescale", element.rotation.rescale);
                }
                if (element.shade != null)
                    elementNode.put("shade", element.shade);
                ObjectNode facesNode = elementNode.putObject("faces");
                for (CreateJsonModelTool.FaceDefinition face : element.faces) {
                    String direction = normalizeDirection(face.direction);
                    ObjectNode faceNode = facesNode.putObject(direction);
                    String textureKey = face.texture == null || face.texture.isBlank() ? "all" : face.texture.trim();
                    faceNode.put("texture", "#" + textureKey);
                    if (face.uv != null)
                        addVector(faceNode.putArray("uv"), face.uv);
                    if (face.rotation != null)
                        faceNode.put("rotation", face.rotation);
                    if (face.cullface != null && !face.cullface.isBlank())
                        faceNode.put("cullface", normalizeDirection(face.cullface));
                    if (face.tintindex != null)
                        faceNode.put("tintindex", face.tintindex);
                }
            }
        }
        try {
            return OBJECT_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(root) + "\n";
        } catch (Exception e) {
            throw new IllegalStateException("Could not serialize generated model JSON", e);
        }
    }

    private static void addVector(ArrayNode node, List<Double> values) {
        for (Double value : values)
            node.add(value);
    }

    static void validateBindTarget(ModElement element) {
        if (element.getType() != ModElementType.BLOCK && element.getType() != ModElementType.ITEM)
            throw new IllegalArgumentException("target element must reference a Block or Item element");
        if (element.getType() == ModElementType.BLOCK
                && element.getGeneratableElement() instanceof net.mcreator.element.types.Block block
                && block.blockBase != null && !block.blockBase.isBlank() && !"FlowerPot".equals(block.blockBase))
            throw new IllegalArgumentException(
                    "Block base " + block.blockBase + " uses generator-owned models; bind a default basic block or FlowerPot instead");
        if (element.isCodeLocked())
            throw new IllegalArgumentException(
                    "Element code is locked; unlock the code before binding a custom model");
    }

    private static java.nio.file.Path nearestExistingParent(java.nio.file.Path path) {
        java.nio.file.Path current = path.getParent();
        while (current != null && !Files.exists(current, LinkOption.NOFOLLOW_LINKS))
            current = current.getParent();
        if (current == null)
            throw new IllegalArgumentException("The generated custom model folder does not have an existing parent");
        if (!Files.isDirectory(current))
            throw new IllegalArgumentException("A model output path segment is not a directory: " + current);
        return current;
    }

    static File copiedJsonModelFile(MCreator mcreator, String modelName) {
        File copiedModelFile = copiedJsonModelFileOrNull(mcreator, modelName);
        if (copiedModelFile == null)
            throw new IllegalArgumentException("The current generator does not define a canonical JSON model copy target");
        return copiedModelFile;
    }

    static File copiedJsonModelFileOrNull(MCreator mcreator, String modelName) {
        List<?> resourceSetupTasks = mcreator.getGeneratorConfiguration().getResourceSetupTasks();
        if (resourceSetupTasks == null)
            return null;
        for (Object taskObject : resourceSetupTasks) {
            if (!(taskObject instanceof Map<?, ?> task) || !"copy_models".equals(task.get("task"))
                    || !"JSON_noinlinetextures".equals(String.valueOf(task.get("type"))))
                continue;
            Object target = task.get("to");
            if (target == null)
                continue;
            String targetPath = GeneratorTokens.replaceTokens(mcreator.getWorkspace(), mcreator.getGeneratorConfiguration(),
                    mcreator.getWorkspaceSettings(), target.toString());
            return new File(new File(targetPath), modelName + ".json");
        }
        return null;
    }

    private static List<java.nio.file.Path> missingDirectoriesUpTo(java.nio.file.Path current,
            java.nio.file.Path stopAt) {
        List<java.nio.file.Path> missing = new ArrayList<>();
        while (current != null && !current.equals(stopAt) && current.startsWith(stopAt)) {
            if (Files.exists(current))
                break;
            missing.add(current);
            current = current.getParent();
        }
        return missing;
    }

    private static void verifyWrittenFile(File file, String expectedContents, String description) throws Exception {
        if (!file.isFile())
            throw new IllegalStateException("Canonical generation did not create " + description + " file");
        String actual = Files.readString(file.toPath(), StandardCharsets.UTF_8);
        if (!expectedContents.equals(actual))
            throw new IllegalStateException("Canonical generation wrote unexpected " + description + " contents");
    }
}
