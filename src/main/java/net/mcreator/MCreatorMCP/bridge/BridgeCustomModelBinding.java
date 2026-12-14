package net.mcreator.MCreatorMCP.bridge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.java.JavaConventions;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.resources.Model;
import net.mcreator.workspace.resources.TexturedModel;
import org.jboss.forge.roaster.Roaster;
import org.jboss.forge.roaster.model.source.JavaClassSource;

import java.io.File;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class BridgeCustomModelBinding {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Pattern RESOURCE_MODEL_NAME = Pattern.compile("[a-z0-9._-]+");
    private static final Pattern TEXTURE_MAPPING_NAME = Pattern.compile("[a-z0-9_]+");
    private static final Pattern OBJ_VERTEX = Pattern.compile("v\\s+.+");
    private static final Pattern OBJ_FACE = Pattern.compile("f\\s+.+");
    private static final Pattern OBJ_MATERIAL = Pattern.compile("usemtl\\s+(.+)");

    private BridgeCustomModelBinding() {
    }

    static Map<String, Object> bindCustomModel(MCreator mcreator, BindCustomModelTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        ModElement target = BridgeElementLifecycle.requireElement(mcreator,
                input.elementName == null ? null : input.elementName.trim());
        BridgeJsonModel.validateBindTarget(target);

        String modelType = normalizeModelType(input.modelType);
        boolean javaModel = "java".equals(modelType);
        String modelName = javaModel ? normalizeJavaModelName(input.modelName)
                : resolveResourceModelName(mcreator, input.modelName, modelType);
        String textureMapping = normalizeTextureMapping(input.textureMapping, javaModel);
        String coverageKey = "model_" + modelType;
        if (!mcreator.getGeneratorStats().hasBaseCoverage(coverageKey))
            throw new IllegalArgumentException(modelType.toUpperCase(Locale.ROOT) + " models are not supported by the current generator");

        Model model = validateModelResource(mcreator, modelName, modelType, textureMapping);
        if (!javaModel) {
            TexturedModel.TextureMapping mapping = requireTextureMapping(mcreator, model, textureMapping);
            if (target.getType() == ModElementType.ITEM && mapping.getTextureMap().containsKey("particle"))
                throw new IllegalArgumentException(
                        "texture mapping key 'particle' is reserved by generated item model wrappers and cannot be overridden when binding an item");
            if ("json".equals(modelType))
                validateJsonTextureVariableCoverage(model.getFile(), mapping, textureMapping, target.getType() == ModElementType.BLOCK);
            else
                validateObjMaterialCoverage(model.getFile(), mapping, textureMapping);
        }
        String modelResourceName = javaModel ? modelName : modelName + ":" + textureMapping;
        int renderType = switch (modelType) {
            case "obj" -> target.getType() == ModElementType.BLOCK ? 3 : 2;
            case "java" -> target.getType() == ModElementType.BLOCK ? 4 : 3;
            default -> target.getType() == ModElementType.BLOCK ? 2 : 1;
        };

        BridgeElementLifecycle.GEResult validationResult = BridgeElementLifecycle.updateExistingElement(mcreator, target,
                element -> {
                    if (element instanceof net.mcreator.element.types.Block block) {
                        block.renderType = renderType;
                        block.customModelName = modelResourceName;
                    } else if (element instanceof net.mcreator.element.types.Item item) {
                        item.renderType = renderType;
                        item.customModelName = modelResourceName;
                    } else {
                        throw new IllegalArgumentException("elementName must reference a Block or Item element");
                    }
                }, null);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("bound", true);
        result.put("elementName", target.getName());
        result.put("elementType", target.getType().getRegistryName());
        result.put("modelName", modelName);
        result.put("modelType", modelType);
        result.put("modelPath", model.getFile().getAbsolutePath());
        if (!javaModel)
            result.put("textureMapping", textureMapping);
        result.put("modelResourceName", modelResourceName);
        result.put("renderType", renderType);
        result.put("validationResults", BridgeElementLifecycle.validationSummary(validationResult.validationResults()));
        return result;
    }

    static String normalizeModelType(String rawType) {
        String type = rawType == null || rawType.isBlank() ? "json" : rawType.trim().toLowerCase(Locale.ROOT);
        if (!List.of("json", "obj", "java").contains(type))
            throw new IllegalArgumentException("modelType must be json, obj, or java");
        return type;
    }

    static String normalizeResourceModelName(String rawName, String modelType) {
        if (rawName == null || rawName.isBlank())
            throw new IllegalArgumentException("modelName must not be empty");
        String name = rawName.trim();
        String suffix = "." + modelType;
        if (name.endsWith(suffix))
            name = name.substring(0, name.length() - suffix.length());
        if (name.isEmpty() || name.length() > 128 || !RESOURCE_MODEL_NAME.matcher(name).matches())
            throw new IllegalArgumentException("modelName must be a lowercase flat " + modelType.toUpperCase(Locale.ROOT)
                    + " model resource name without '/' or ." + modelType);
        if ("json".equals(modelType) && name.endsWith(".geo"))
            throw new IllegalArgumentException("modelName must not end with .geo because MCreator treats .geo.json files as Bedrock models");
        return name;
    }

    private static String resolveResourceModelName(MCreator mcreator, String rawName, String modelType) {
        String normalized = normalizeResourceModelName(rawName, modelType);
        String trimmed = rawName == null ? "" : rawName.trim();
        String suffix = "." + modelType;
        if (trimmed.endsWith(suffix) && RESOURCE_MODEL_NAME.matcher(trimmed).matches()
                && new File(mcreator.getFolderManager().getModelsDir(), trimmed + suffix).isFile())
            return trimmed;
        return normalized;
    }

    static String normalizeJavaModelName(String rawName) {
        if (rawName == null || rawName.isBlank())
            throw new IllegalArgumentException("modelName must not be empty");
        String name = rawName.trim();
        if (name.endsWith(".java"))
            name = name.substring(0, name.length() - 5);
        if (!JavaConventions.isValidJavaIdentifier(name) || !name.startsWith("Model"))
            throw new IllegalArgumentException("JAVA modelName must be a canonical imported Java model class name beginning with Model");
        return name;
    }

    static String normalizeTextureMapping(String rawMapping, boolean javaModel) {
        if (javaModel) {
            if (rawMapping != null && !rawMapping.isBlank())
                throw new IllegalArgumentException("textureMapping is not valid for JAVA models");
            return null;
        }
        String mapping = rawMapping == null || rawMapping.isBlank() ? "default" : rawMapping.trim();
        if (mapping.length() > 128 || !TEXTURE_MAPPING_NAME.matcher(mapping).matches())
            throw new IllegalArgumentException("textureMapping must use lowercase letters, digits, or '_'");
        return mapping;
    }

    private static Model validateModelResource(MCreator mcreator, String modelName, String modelType,
            String textureMapping) throws Exception {
        return switch (modelType) {
            case "obj" -> validateTexturedModel(mcreator, modelName, Model.Type.OBJ, textureMapping);
            case "java" -> validateJavaModel(mcreator, modelName);
            default -> validateJsonModel(mcreator, modelName, textureMapping);
        };
    }

    private static Model validateJsonModel(MCreator mcreator, String modelName, String textureMapping) throws Exception {
        File modelFile = new File(mcreator.getFolderManager().getModelsDir(), modelName + ".json");
        validateJsonModelFile(modelFile);
        Model model = requireModel(mcreator, modelName + ":" + textureMapping, Model.Type.JSON,
                "JSON model or texture mapping not found: " + modelName);
        requireTextureMapping(mcreator, model, textureMapping);
        return model;
    }

    private static Model validateTexturedModel(MCreator mcreator, String modelName, Model.Type type,
            String textureMapping) throws Exception {
        Model model = requireModel(mcreator, modelName + ":" + textureMapping, type,
                type + " model or texture mapping not found: " + modelName);
        validateObjGeometryFile(model.getFile());
        requireTextureMapping(mcreator, model, textureMapping);
        return model;
    }

    private static Model requireModel(MCreator mcreator, String resourceName, Model.Type type, String error) {
        Model model = Model.getModelByParams(mcreator.getWorkspace(), resourceName, type);
        if (model == null || model.getFile() == null)
            throw new IllegalArgumentException(error);
        return model;
    }

    private static TexturedModel.TextureMapping requireTextureMapping(MCreator mcreator, Model model, String textureMapping) {
        Map<String, TexturedModel.TextureMapping> mappings = TexturedModel.getTextureMappingsForModel(
                mcreator.getWorkspace(), model);
        if (mappings == null || mappings.isEmpty())
            throw new IllegalArgumentException("Canonical texture mapping file is missing or invalid for model "
                    + model.getReadableName());
        TexturedModel.TextureMapping mapping = mappings.get(textureMapping);
        if (mapping == null)
            throw new IllegalArgumentException("Texture mapping '" + textureMapping + "' does not exist for model "
                    + model.getReadableName());
        for (Map.Entry<String, TextureHolder> entry : mapping.getTextureMap().entrySet()) {
            TextureHolder texture = entry.getValue();
            if (texture == null || texture.isEmpty())
                throw new IllegalArgumentException("Texture mapping '" + textureMapping + "' has no texture assigned for key "
                        + entry.getKey());
            validateTextureReference(mcreator, texture, entry.getKey());
        }
        return mapping;
    }

    private static void validateTextureReference(MCreator mcreator, TextureHolder texture, String key) {
        String namespace = texture.namespace();
        if ("minecraft".equals(namespace))
            return;
        if (!namespace.equals(mcreator.getWorkspace().getWorkspaceSettings().getModID()))
            throw new IllegalArgumentException("Texture key " + key + " uses unsupported external texture namespace "
                    + namespace);
        if (!mcreator.getFolderManager().getTextureFile(texture.name(), TextureType.BLOCK).isFile())
            throw new IllegalArgumentException("Texture key " + key + " references missing block texture "
                    + texture.name());
    }

    private static void validateJsonModelFile(File modelFile) throws Exception {
        if (!modelFile.isFile())
            throw new IllegalArgumentException("JSON model file not found: " + modelFile.getAbsolutePath());
        JsonNode root;
        try {
            root = OBJECT_MAPPER.readTree(modelFile);
        } catch (Exception e) {
            throw new IllegalArgumentException("JSON model is not valid JSON: " + modelFile.getAbsolutePath());
        }
        if (!root.isObject())
            throw new IllegalArgumentException("JSON model root must be an object");
        boolean hasParent = root.path("parent").isTextual() && !root.path("parent").asText().isBlank();
        boolean hasElements = root.path("elements").isArray() && !root.path("elements").isEmpty();
        if (!hasParent && !hasElements)
            throw new IllegalArgumentException("JSON model must define a parent or at least one element");
        if (root.has("elements")) {
            if (!root.path("elements").isArray())
                throw new IllegalArgumentException("JSON model elements must be an array");
            for (int i = 0; i < root.path("elements").size(); i++) {
                JsonNode element = root.path("elements").get(i);
                if (!element.isObject() || !isVector3(element.path("from")) || !isVector3(element.path("to")))
                    throw new IllegalArgumentException("JSON model elements[" + i + "] must define numeric from/to vectors");
                if (!element.path("faces").isObject() || element.path("faces").isEmpty())
                    throw new IllegalArgumentException("JSON model elements[" + i + "] must define at least one face");
            }
        }
    }

    private static boolean isVector3(JsonNode node) {
        if (!node.isArray() || node.size() != 3)
            return false;
        for (JsonNode value : node)
            if (!value.isNumber())
                return false;
        return true;
    }

    private static void validateObjGeometryFile(File objFile) throws Exception {
        int vertices = 0;
        int faces = 0;
        for (String line : Files.readAllLines(objFile.toPath())) {
            String trimmed = line.trim();
            if (OBJ_VERTEX.matcher(trimmed).matches())
                vertices++;
            else if (OBJ_FACE.matcher(trimmed).matches())
                faces++;
        }
        if (vertices == 0 || faces == 0)
            throw new IllegalArgumentException("OBJ model must contain at least one vertex and one face");
    }

    private static void validateJsonTextureVariableCoverage(File modelFile, TexturedModel.TextureMapping mapping, String mappingName,
            boolean blockTarget) throws Exception {
        JsonNode root = OBJECT_MAPPER.readTree(modelFile);
        Set<String> references = new HashSet<>();
        collectTextureReferences(root, references);
        if (!root.path("elements").isArray() || root.path("elements").isEmpty())
            validateInheritedParentTextureCoverage(root.path("parent").asText(""), mapping, mappingName, blockTarget);
        for (String key : references) {
            if ("particle".equals(key) || (blockTarget && "all".equals(key)))
                continue;
            if (!mapping.getTextureMap().containsKey(key))
                throw new IllegalArgumentException("JSON model texture variable '" + key
                        + "' is not assigned in texture mapping '" + mappingName + "'");
        }
    }

    static boolean isVanillaModelParent(String parent) {
        int separator = parent.indexOf(':');
        return separator <= 0 || "minecraft".equals(parent.substring(0, separator));
    }

    private static void validateInheritedParentTextureCoverage(String parent, TexturedModel.TextureMapping mapping,
            String mappingName, boolean blockTarget) {
        if (!isVanillaModelParent(parent))
            return;
        String path = parent.contains(":") ? parent.substring(parent.indexOf(':') + 1) : parent;
        if ("item/generated".equals(path) || "builtin/generated".equals(path))
            requireInheritedTextureKey(path, "layer0", mapping, mappingName);
        if ("block/cube_all".equals(path) && !blockTarget)
            requireInheritedTextureKey(path, "all", mapping, mappingName);
        if ("block/cube".equals(path)) {
            for (String key : List.of("down", "up", "north", "south", "east", "west"))
                requireInheritedTextureKey(path, key, mapping, mappingName);
        }
    }

    private static void requireInheritedTextureKey(String parentPath, String key, TexturedModel.TextureMapping mapping,
            String mappingName) {
        if (!mapping.getTextureMap().containsKey(key))
            throw new IllegalArgumentException("JSON model parent '" + parentPath + "' requires texture variable '" + key
                    + "' to be assigned in texture mapping '" + mappingName + "'");
    }

    private static void collectTextureReferences(JsonNode node, Set<String> references) {
        if (node.isTextual() && node.asText().startsWith("#") && node.asText().length() > 1)
            references.add(node.asText().substring(1));
        else if (node.isContainerNode())
            node.forEach(child -> collectTextureReferences(child, references));
    }

    private static void validateObjMaterialCoverage(File objFile, TexturedModel.TextureMapping mapping, String mappingName) throws Exception {
        Set<String> materials = new HashSet<>();
        for (String line : Files.readAllLines(objFile.toPath())) {
            Matcher materialMatcher = OBJ_MATERIAL.matcher(line.trim());
            if (materialMatcher.matches()) {
                String material = materialMatcher.group(1).trim();
                if (!material.isEmpty())
                    materials.add(material);
            }
        }
        for (String material : materials) {
            if (!mapping.getTextureMap().containsKey(material))
                throw new IllegalArgumentException("OBJ material '" + material
                        + "' is not assigned in texture mapping '" + mappingName + "'");
        }
    }


    private static Model validateJavaModel(MCreator mcreator, String modelName) throws Exception {
        Model model = requireModel(mcreator, modelName, Model.Type.JAVA,
                "JAVA model not found in a generator-compatible models folder: " + modelName);
        String code = Files.readString(model.getFile().toPath());
        JavaClassSource classSource;
        try {
            classSource = (JavaClassSource) Roaster.parse(code);
            if (!modelName.equals(classSource.getName()))
                throw new IllegalArgumentException("JAVA model class name does not match modelName: " + classSource.getName());
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("JAVA model source is not a parseable Java class");
        }
        for (String keyword : mcreator.getGeneratorConfiguration().getJavaModelRequirementKeyWords()) {
            if (keyword.startsWith("~")) {
                if (code.contains(keyword.substring(1)))
                    throw new IllegalArgumentException("JAVA model is incompatible with the current generator");
            } else if (!code.contains(keyword)) {
                throw new IllegalArgumentException("JAVA model is incompatible with the current generator");
            }
        }
        org.jboss.forge.roaster.model.Field<JavaClassSource> layerLocation = classSource.getField("LAYER_LOCATION");
        boolean hasLayerLocation = layerLocation != null && layerLocation.isPublic() && layerLocation.isStatic()
                && isNamedType(layerLocation.getType(), "ModelLayerLocation",
                        "net.minecraft.client.model.geom.ModelLayerLocation");
        boolean hasBodyLayer = classSource.getMethods().stream()
                .anyMatch(method -> !method.isConstructor() && "createBodyLayer".equals(method.getName())
                        && method.isPublic() && method.isStatic() && method.getParameters().isEmpty()
                        && isNamedType(method.getReturnType(), "LayerDefinition",
                                "net.minecraft.client.model.geom.builders.LayerDefinition"));
        boolean hasModelPartConstructor = classSource.getMethods().stream()
                .anyMatch(method -> method.isConstructor() && method.isPublic() && method.getParameters().size() == 1
                        && isNamedType(method.getParameters().get(0).getType(), "ModelPart",
                                "net.minecraft.client.model.geom.ModelPart"));
        if (!hasLayerLocation || !hasBodyLayer || !hasModelPartConstructor)
            throw new IllegalArgumentException(
                    "JAVA model must define public static ModelLayerLocation LAYER_LOCATION, public static LayerDefinition createBodyLayer(), and a public ModelPart constructor for block/item rendering");
        if (code.contains("software.bernie.geckolib.animation.model.AnimatedEntityModel")
                && !mcreator.getWorkspaceSettings().getMCreatorDependencies().contains("geckolib"))
            throw new IllegalArgumentException("JAVA model requires the geckolib mod API dependency");
        return model;
    }

    private static boolean isNamedType(org.jboss.forge.roaster.model.Type<?> type, String simpleName,
            String qualifiedName) {
        return type != null && (simpleName.equals(type.getSimpleName()) || simpleName.equals(type.getName())
                || qualifiedName.equals(type.getQualifiedName()) || qualifiedName.equals(type.getName()));
    }
}
