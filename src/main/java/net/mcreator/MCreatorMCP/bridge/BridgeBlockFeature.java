package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.GenerationStep;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.types.Feature;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Canonical schema-driven simple-block/block-column feature creation helper exposed through MCreator's built-in MCP.
 */
final class BridgeBlockFeature {

    private static final Set<String> FEATURE_TYPES = Set.of("simple_block", "block_column");
    private static final Set<String> HEIGHT_DISTRIBUTIONS = Set.of("uniform", "triangular");
    private static final Set<String> DIRECTIONS = Set.of("DOWN", "UP", "NORTH", "SOUTH", "WEST", "EAST");

    private BridgeBlockFeature() {
    }

    static Map<String, Object> createBlockFeature(MCreator mcreator, CreateBlockFeatureTool.Args input) throws Exception {
        return createBlockFeature(mcreator, input, new ArrayList<>());
    }

    static Map<String, Object> createBlockFeature(MCreator mcreator, CreateBlockFeatureTool.Args input,
            List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        String featureType = validateChoice("featureType", input.featureType, "simple_block", FEATURE_TYPES);
        MItemBlock block = BridgeDimension.requiredBlock(workspace, input.block, "Blocks.STONE#0", "block");
        int count = validateInt("countPerChunk", input.countPerChunk, 10, 1, 64);
        int minY = validateInt("minY", input.minY, 0, -2032, 2031);
        int maxY = validateInt("maxY", input.maxY, 64, -2032, 2031);
        if (minY > maxY)
            throw new IllegalArgumentException("minY must be less than or equal to maxY");
        String distribution = validateChoice("heightDistribution", input.heightDistribution, "uniform",
                HEIGHT_DISTRIBUTIONS);
        String generationStep = normalizeGenerationStep(workspace, input.generationStep);

        boolean scheduleTick = input.scheduleTick != null && input.scheduleTick;
        int columnHeight = 5;
        String direction = "UP";
        boolean prioritizeTip = input.prioritizeTip != null && input.prioritizeTip;
        if ("simple_block".equals(featureType)) {
            if (input.columnHeight != null)
                throw new IllegalArgumentException("columnHeight applies only when featureType is block_column");
            if (input.direction != null)
                throw new IllegalArgumentException("direction applies only when featureType is block_column");
            if (input.prioritizeTip != null)
                throw new IllegalArgumentException("prioritizeTip applies only when featureType is block_column");
        } else {
            if (input.scheduleTick != null)
                throw new IllegalArgumentException("scheduleTick applies only when featureType is simple_block");
            columnHeight = validateInt("columnHeight", input.columnHeight, 5, 1, 64);
            direction = validateDirection(input.direction);
            validateDirectionSupport(workspace, direction);
        }

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = blockFeatureXml(featureType, block.getUnmappedValue(), count, minY, maxY, distribution,
                scheduleTick, columnHeight, direction, prioritizeTip);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateBlockFeatureOutputs(modElement, previewFiles, featureType, scheduleTick);
        validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("featureType", featureType);
        extra.put("block", block.getUnmappedValue());
        extra.put("countPerChunk", count);
        extra.put("minY", minY);
        extra.put("maxY", maxY);
        extra.put("heightDistribution", distribution);
        extra.put("generationStep", generationStep);
        extra.put("restrictionBiomeCount", feature.restrictionBiomes.size());
        if ("simple_block".equals(featureType))
            extra.put("scheduleTick", scheduleTick);
        else {
            extra.put("columnHeight", columnHeight);
            extra.put("direction", direction);
            extra.put("prioritizeTip", prioritizeTip);
        }
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, previewFiles));

        Map<String, Object> result = BridgeElementCreation.storeNewElement(mcreator, modElement, feature, extra, createdElements);
        try {
            verifyGeneratedOutputs(previewFiles);
            return result;
        } catch (Exception e) {
            BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, modElement, e);
            throw e;
        }
    }

    private static String blockFeatureXml(String featureType, String block, int count, int minY, int maxY,
            String distribution, boolean scheduleTick, int columnHeight, String direction, boolean prioritizeTip) {
        String blockXml = xmlEscape(block);
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\">");
        if ("simple_block".equals(featureType)) {
            xml.append("<block type=\"feature_simple_block\">");
            xml.append("<field name=\"schedule_tick\">").append(scheduleTick ? "TRUE" : "FALSE").append("</field>");
            xml.append("<value name=\"block\"><block type=\"blockstate_selector\"><mutation inputs=\"0\"/><field name=\"block\">")
                    .append(blockXml).append("</field></block></value>");
        } else {
            xml.append("<block type=\"feature_block_column\">");
            xml.append("<mutation inputs=\"1\"/>");
            xml.append("<field name=\"direction\">").append(direction).append("</field>");
            xml.append("<field name=\"prioritize_tip\">").append(prioritizeTip ? "TRUE" : "FALSE").append("</field>");
            xml.append("<value name=\"allowed_placement\"><block type=\"block_predicate_true\"></block></value>");
            xml.append("<value name=\"layer0\"><block type=\"block_column_layer\">");
            xml.append("<value name=\"height\"><block type=\"int_provider_constant\"><field name=\"value\">")
                    .append(columnHeight).append("</field></block></value>");
            xml.append("<value name=\"block\"><block type=\"blockstate_selector\"><mutation inputs=\"0\"/><field name=\"block\">")
                    .append(blockXml).append("</field></block></value>");
            xml.append("</block></value>");
        }
        xml.append("</block></value>");
        xml.append("<next><block type=\"placement_count\">");
        xml.append("<value name=\"count\"><block type=\"int_provider_constant\"><field name=\"value\">")
                .append(count).append("</field></block></value>");
        xml.append("<next><block type=\"placement_in_square\">");
        if ("triangular".equals(distribution)) {
            xml.append("<next><block type=\"placement_height_triangular\">");
            appendAnchorInput(xml, "min", minY);
            appendAnchorInput(xml, "max", maxY);
        } else {
            xml.append("<next><block type=\"placement_height_range\">");
            xml.append("<value name=\"height\"><block type=\"height_provider_uniform\">");
            appendAnchorInput(xml, "min", minY);
            appendAnchorInput(xml, "max", maxY);
            xml.append("</block></value>");
        }
        xml.append("<next><block type=\"placement_biome_filter\"></block></next>");
        xml.append("</block></next></block></next></block></next>");
        xml.append("</block></xml>");
        return xml.toString();
    }

    private static void appendAnchorInput(StringBuilder xml, String name, int value) {
        xml.append("<value name=\"").append(name).append("\"><block type=\"vertical_anchor_absolute\"><field name=\"value\">")
                .append(value).append("</field></block></value>");
    }

    private static String validateDirection(@Nullable String input) {
        String value = input == null || input.isBlank() ? "UP" : input.trim().toUpperCase(Locale.ROOT);
        if (!DIRECTIONS.contains(value))
            throw new IllegalArgumentException("direction must be one of " + String.join(", ", DIRECTIONS) + "; got: " + input);
        return value;
    }

    static String normalizeGenerationStep(Workspace workspace, @Nullable String input) {
        return normalizeGenerationStep(workspace, input, "generationStep");
    }

    static String normalizeGenerationStep(Workspace workspace, @Nullable String input, String field) {
        String value = input == null || input.isBlank() ? "UNDERGROUND_DECORATION" : input.trim()
                .toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        Map<String, ?> generationSteps = DataListLoader.loadDataMap("generationsteps");
        if (generationSteps == null || !generationSteps.containsKey(value))
            throw new IllegalArgumentException(field + " must be one of "
                    + (generationSteps == null ? "<none>" : String.join(", ", generationSteps.keySet())) + "; got: " + input);
        Object generationStepMappings = workspace.getGenerator().getMappings().getMapping("generationsteps");
        if (!(generationStepMappings instanceof Map<?, ?> mapping))
            throw new IllegalArgumentException(field + " is not supported by the active generator: " + input);
        Object mapped = mapping.get(value);
        if (mapped == null || mapped.toString().isBlank())
            throw new IllegalArgumentException(field + " is not supported by the active generator: " + input);
        return value;
    }

    private static List<GeneratorFile> dryRunFeatureGeneration(MCreator mcreator, Feature feature) {
        try {
            List<GeneratorFile> files = mcreator.getGenerator().generateElement(feature, true, false);
            if (files.isEmpty())
                throw new IllegalArgumentException("The active generator emits no output for feature elements");
            return files;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Block feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateBlockFeatureOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            String featureType, boolean scheduleTick) {
        boolean configured = false;
        boolean placed = false;
        boolean blockConfiguration = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        boolean scheduleTickOutput = false;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String contents = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && (path.contains("configured_feature") || path.contains("worldgen/feature")))
                configured = true;
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName()) && path.contains("placed_feature")) {
                placed = true;
                if (contents.contains("\"minecraft:count\"") && contents.contains("\"minecraft:in_square\"")
                        && contents.contains("\"minecraft:height_range\"") && contents.contains("\"minecraft:biome\""))
                    completePlacement = true;
            }
            if ("simple_block".equals(featureType)) {
                if (contents.contains("\"minecraft:simple_block\"") && contents.contains("\"to_place\"")) {
                    blockConfiguration = true;
                    if (simpleBlockOutputHasScheduleTick(contents))
                        scheduleTickOutput = true;
                }
            } else if (contents.contains("\"minecraft:block_column\"") && contents.contains("\"layers\"")
                    && contents.contains("\"allowed_placement\""))
                blockConfiguration = true;
            if ((path.contains("/biome_modifier/") || path.contains("/worldgen/biome/"))
                    && referencesGeneratedFeature(contents, modElement.getRegistryName()))
                biomeAttachment = true;
        }
        if (!configured || !placed || !blockConfiguration || !completePlacement)
            throw new IllegalArgumentException("The active generator does not emit complete canonical block configured-feature, "
                    + "placed-feature, block configuration, count, square, height-range, and biome-filter output");
        if ("simple_block".equals(featureType) && scheduleTick && !scheduleTickOutput)
            throw new IllegalArgumentException("scheduleTick is not supported by the active generator: "
                    + "generated simple_block output omits schedule_tick");
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created block feature would never generate naturally. Use a Java mod generator with biome-modifier output");
    }

    private static boolean simpleBlockOutputHasScheduleTick(String contents) {
        try {
            JsonObject object = JsonParser.parseString(contents).getAsJsonObject();
            return object.has("schedule_tick") && object.get("schedule_tick").getAsBoolean();
        } catch (Exception e) {
            return false;
        }
    }

    static boolean referencesGeneratedFeature(String contents, String registryName) {
        try {
            return featureReferenceMatches(JsonParser.parseString(contents), registryName, false);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean featureReferenceMatches(JsonElement element, String registryName, boolean inFeatureReference) {
        if (element == null || element.isJsonNull())
            return false;
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String value = element.getAsString();
            return inFeatureReference && (value.equals(registryName) || value.endsWith(":" + registryName));
        }
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                if (featureReferenceMatches(child, registryName, inFeatureReference))
                    return true;
            }
            return false;
        }
        if (!element.isJsonObject())
            return false;
        for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
            boolean featureKey = "feature".equalsIgnoreCase(entry.getKey()) || "features".equalsIgnoreCase(entry.getKey());
            if (featureReferenceMatches(entry.getValue(), registryName, inFeatureReference || featureKey))
                return true;
        }
        return false;
    }

    static boolean validGeneratedBlockStateProvider(JsonElement element) {
        if (element == null || !element.isJsonObject())
            return false;
        JsonObject object = element.getAsJsonObject();
        boolean modernBlockState = object.has("id") && object.get("id").isJsonPrimitive()
                && !object.get("id").getAsString().isBlank();
        boolean legacyBlockState = object.has("type") && object.has("state") && object.get("state").isJsonObject()
                && object.getAsJsonObject("state").has("Name")
                && !object.getAsJsonObject("state").get("Name").getAsString().isBlank();
        return modernBlockState || legacyBlockState;
    }

    static void validateDirectionSupport(Workspace workspace, String direction) {
        Object directionMappings = workspace.getGenerator().getMappings().getMapping("directions");
        if (!(directionMappings instanceof Map<?, ?> mapping)) {
            throw new IllegalArgumentException("direction is not supported by the active generator: " + direction);
        }
        Object mapped = mapping.get(direction);
        if (mapped == null || mapped.toString().isBlank())
            throw new IllegalArgumentException("direction is not supported by the active generator: " + direction);
    }

    static void validateGeneratedFeatureOutputs(MCreator mcreator, Workspace workspace,
            List<GeneratorFile> previewFiles) {
        Set<String> newKeys = generatedFileKeys(previewFiles);
        for (ModElement existing : workspace.getModElementsByType(ModElementType.FEATURE)) {
            if (!(existing.getGeneratableElement() instanceof Feature existingFeature))
                continue;
            Set<String> existingKeys = new HashSet<>();
            for (File associatedFile : existing.getAssociatedFiles())
                existingKeys.add(generatedFileKey(associatedFile));
            try {
                existingKeys.addAll(generatedFileKeys(mcreator.getGenerator().generateElement(existingFeature, true, false)));
            } catch (Exception ignored) {
                // Broken pre-existing features are handled by workspace validation; exact output collisions are still preflighted.
            }
            for (String candidateKey : newKeys) {
                if (existingKeys.contains(candidateKey))
                    throw new IllegalArgumentException("Generated feature output collides with existing feature element "
                            + existing.getName() + ": " + displayWorkspacePath(workspace, candidateKey));
            }
        }
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (target.exists())
                throw new IllegalArgumentException("Generated feature output already exists and would be overwritten: "
                        + displayWorkspacePath(workspace, generatedFileKey(target)));
        }
    }

    static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Generated feature output was not written: " + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Generated feature output differs from canonical generation preview: "
                        + target.getAbsolutePath() + " (expected " + abbreviateForError(file.contents())
                        + " but was " + abbreviateForError(actual) + ")");
        }
    }

    private static String abbreviateForError(String content) {
        String compact = content == null ? "<null>" : content.replaceAll("\s+", " ").trim();
        return compact.length() <= 700 ? compact : compact.substring(0, 700) + "...";
    }

    private static boolean generatedContentsEqual(GeneratorFile file, String actual) {
        String expected = file.contents();
        if (expected.equals(actual))
            return true;
        if (file.writer() == GeneratorFile.Writer.JAVA)
            return javaTokenStream(expected).equals(javaTokenStream(actual));
        try {
            return JsonParser.parseString(expected).equals(JsonParser.parseString(actual));
        } catch (Exception e) {
            return false;
        }
    }

    private static String javaTokenStream(String source) {
        String withoutImports = source.replaceAll("(?m)^\\s*import\\s+[^;]+;\\s*$", "");
        return withoutImports.replaceAll("\\s+", "");
    }

    static List<String> workspaceRelativePaths(Workspace workspace, List<GeneratorFile> files) {
        List<String> result = new ArrayList<>();
        for (GeneratorFile file : files)
            result.add(displayWorkspacePath(workspace, generatedFileKey(file.getFile())));
        return result;
    }

    private static Set<String> generatedFileKeys(List<GeneratorFile> files) {
        Set<String> keys = new HashSet<>();
        for (GeneratorFile file : files)
            keys.add(generatedFileKey(file.getFile()));
        return keys;
    }

    private static String generatedFileKey(File file) {
        return file.toPath().toAbsolutePath().normalize().toString();
    }

    private static String displayWorkspacePath(Workspace workspace, String fileKey) {
        String workspaceRoot = workspace.getWorkspaceFolder().toPath().toAbsolutePath().normalize().toString();
        if (fileKey.startsWith(workspaceRoot + File.separator))
            return fileKey.substring(workspaceRoot.length() + 1);
        return fileKey;
    }

    private static int validateInt(String field, @Nullable Integer input, int defaultValue, int min, int max) {
        int value = input == null ? defaultValue : input;
        if (value < min || value > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max + "; got: " + value);
        return value;
    }

    private static String validateChoice(String field, @Nullable String input, String defaultValue, Set<String> choices) {
        String value = input == null || input.isBlank() ? defaultValue : input.trim().toLowerCase(Locale.ROOT);
        if (!choices.contains(value))
            throw new IllegalArgumentException(field + " must be one of " + String.join(", ", choices) + "; got: " + input);
        return value;
    }

    private static String xmlEscape(String input) {
        return input.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
