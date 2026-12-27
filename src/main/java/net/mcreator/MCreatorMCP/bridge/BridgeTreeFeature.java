package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.GenerationStep;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.types.Feature;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Canonical schema-driven simple tree feature creation helper exposed through MCreator's built-in MCP.
 */
final class BridgeTreeFeature {

    private static final Set<String> TREE_TYPES = Set.of("oak", "acacia", "dark oak", "jungle bush", "mega jungle",
            "fancy oak");

    private BridgeTreeFeature() {
    }

    static Map<String, Object> createTreeFeature(MCreator mcreator, CreateTreeFeatureTool.Args input) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        String treeType = normalizeTreeType(input.treeType);
        MItemBlock dirtBlock = BridgeDimension.requiredBlock(workspace, input.dirtBlock, "Blocks.DIRT#0", "dirtBlock");
        MItemBlock trunkBlock = BridgeDimension.requiredBlock(workspace, input.trunkBlock, "Blocks.LOG#0", "trunkBlock");
        MItemBlock foliageBlock = BridgeDimension.requiredBlock(workspace, input.foliageBlock, "Blocks.LEAVES#0",
                "foliageBlock");
        int baseHeight = validateInt("baseHeight", input.baseHeight, 4, 1, 32);
        int heightVariationA = validateInt("heightVariationA", input.heightVariationA, 2, 0, 24);
        int heightVariationB = validateInt("heightVariationB", input.heightVariationB, 0, 0, 24);
        boolean forceDirt = input.forceDirt != null && input.forceDirt;
        boolean ignoreVines = input.ignoreVines == null || input.ignoreVines;
        int count = validateInt("countPerChunk", input.countPerChunk, 1, 1, 16);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "VEGETAL_DECORATION" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = treeFeatureXml(treeType, dirtBlock.getUnmappedValue(), trunkBlock.getUnmappedValue(),
                foliageBlock.getUnmappedValue(), baseHeight, heightVariationA, heightVariationB, forceDirt, ignoreVines,
                count);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateTreeFeatureOutputs(modElement, previewFiles, treeType, baseHeight, heightVariationA, heightVariationB,
                forceDirt, ignoreVines);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("treeType", treeType);
        extra.put("dirtBlock", dirtBlock.getUnmappedValue());
        extra.put("trunkBlock", trunkBlock.getUnmappedValue());
        extra.put("foliageBlock", foliageBlock.getUnmappedValue());
        extra.put("baseHeight", baseHeight);
        extra.put("heightVariationA", heightVariationA);
        extra.put("heightVariationB", heightVariationB);
        extra.put("forceDirt", forceDirt);
        extra.put("ignoreVines", ignoreVines);
        extra.put("countPerChunk", count);
        extra.put("generationStep", generationStep);
        extra.put("restrictionBiomeCount", feature.restrictionBiomes.size());
        extra.put("generatedOutputs", BridgeBlockFeature.workspaceRelativePaths(workspace, previewFiles));

        Map<String, Object> result = BridgeElementCreation.storeNewElement(mcreator, modElement, feature, extra,
                new ArrayList<>());
        try {
            BridgeBlockFeature.verifyGeneratedOutputs(previewFiles);
            return result;
        } catch (Exception e) {
            BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, modElement, e);
            throw e;
        }
    }

    private static String normalizeTreeType(@Nullable String input) {
        String value = input == null || input.isBlank() ? "oak" : input.trim().toLowerCase(Locale.ROOT)
                .replace('-', ' ').replace('_', ' ');
        if (!TREE_TYPES.contains(value))
            throw new IllegalArgumentException("treeType must be one of " + String.join(", ", TREE_TYPES) + "; got: " + input);
        return value;
    }

    private static String treeFeatureXml(String treeType, String dirtBlock, String trunkBlock, String foliageBlock,
            int baseHeight, int heightVariationA, int heightVariationB, boolean forceDirt, boolean ignoreVines,
            int count) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_tree_simple\">");
        xml.append("<mutation inputs=\"0\"/>");
        xml.append("<field name=\"type\">").append(xmlEscape(treeType)).append("</field>");
        xml.append("<field name=\"base_height\">").append(baseHeight).append("</field>");
        xml.append("<field name=\"height_variation_a\">").append(heightVariationA).append("</field>");
        xml.append("<field name=\"height_variation_b\">").append(heightVariationB).append("</field>");
        xml.append("<field name=\"force_dirt\">").append(forceDirt ? "TRUE" : "FALSE").append("</field>");
        xml.append("<field name=\"ignore_vines\">").append(ignoreVines ? "TRUE" : "FALSE").append("</field>");
        appendBlockStateInput(xml, "dirt", dirtBlock);
        appendBlockStateInput(xml, "trunk", trunkBlock);
        appendBlockStateInput(xml, "foliage", foliageBlock);
        xml.append("<value name=\"root_placer\"><block type=\"root_placer_none\"></block></value>");
        xml.append("</block></value>");
        xml.append("<next><block type=\"placement_count\">");
        xml.append("<value name=\"count\"><block type=\"int_provider_constant\"><field name=\"value\">")
                .append(count).append("</field></block></value>");
        xml.append("<next><block type=\"placement_in_square\">");
        xml.append("<next><block type=\"placement_heightmap\"><field name=\"heightmap\">WORLD_SURFACE_WG</field>");
        xml.append("<next><block type=\"placement_biome_filter\"></block></next>");
        xml.append("</block></next></block></next></block></next>");
        xml.append("</block></xml>");
        return xml.toString();
    }

    private static void appendBlockStateInput(StringBuilder xml, String name, String block) {
        xml.append("<value name=\"").append(name).append("\"><block type=\"blockstate_selector\"><mutation inputs=\"0\"/><field name=\"block\">")
                .append(xmlEscape(block)).append("</field></block></value>");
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
            throw new IllegalArgumentException("Tree feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateTreeFeatureOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            String treeType, int baseHeight, int heightVariationA, int heightVariationB, boolean forceDirt,
            boolean ignoreVines) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject treeConfig = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String contents = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && (path.contains("configured_feature") || path.contains("worldgen/feature"))) {
                configured = true;
                try {
                    treeConfig = JsonParser.parseString(contents).getAsJsonObject();
                } catch (Exception ignored) {
                    treeConfig = null;
                }
            }
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName()) && path.contains("placed_feature")) {
                placed = true;
                if (contents.contains("\"minecraft:count\"") && contents.contains("\"minecraft:in_square\"")
                        && contents.contains("\"minecraft:heightmap\"") && contents.contains("WORLD_SURFACE_WG")
                        && contents.contains("\"minecraft:biome\""))
                    completePlacement = true;
            }
            if ((path.contains("/biome_modifier/") || path.contains("/worldgen/biome/"))
                    && BridgeBlockFeature.referencesGeneratedFeature(contents, modElement.getRegistryName()))
                biomeAttachment = true;
        }
        if (!configured || !placed || !completePlacement)
            throw new IllegalArgumentException("The active generator does not emit complete canonical tree configured-feature, "
                    + "surface heightmap placed-feature, count, square, and biome-filter output");
        if (!validTreeConfig(treeConfig, treeType, baseHeight, heightVariationA, heightVariationB, forceDirt, ignoreVines))
            throw new IllegalArgumentException("The active generator does not emit valid canonical simple-tree configuration output");
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created tree feature would never generate naturally. Use a Java mod generator with biome-modifier output");
    }

    private static boolean validTreeConfig(@Nullable JsonObject generatedConfig, String treeType, int baseHeight,
            int heightVariationA, int heightVariationB, boolean forceDirt, boolean ignoreVines) {
        if (generatedConfig == null || !generatedConfig.has("type")
                || !"minecraft:tree".equals(generatedConfig.get("type").getAsString()))
            return false;
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        if (!config.has("trunk_provider") || !config.has("foliage_provider") || !config.has("trunk_placer")
                || !config.has("foliage_placer") || !config.has("minimum_size") || !config.has("decorators"))
            return false;
        if (!config.has("ignore_vines") || config.get("ignore_vines").getAsBoolean() != ignoreVines)
            return false;
        JsonObject trunkPlacer = config.getAsJsonObject("trunk_placer");
        if (trunkPlacer == null || trunkPlacer.get("base_height") == null || trunkPlacer.get("height_rand_a") == null
                || trunkPlacer.get("height_rand_b") == null || trunkPlacer.get("base_height").getAsInt() != baseHeight
                || trunkPlacer.get("height_rand_a").getAsInt() != heightVariationA
                || trunkPlacer.get("height_rand_b").getAsInt() != heightVariationB)
            return false;
        String expectedTrunkPlacer = switch (treeType) {
            case "acacia" -> "minecraft:forking_trunk_placer";
            case "dark oak" -> "minecraft:dark_oak_trunk_placer";
            case "mega jungle" -> "minecraft:mega_jungle_trunk_placer";
            case "fancy oak" -> "minecraft:fancy_trunk_placer";
            default -> "minecraft:straight_trunk_placer";
        };
        if (!expectedTrunkPlacer.equals(trunkPlacer.get("type").getAsString()))
            return false;
        String expectedFoliagePlacer = switch (treeType) {
            case "acacia" -> "minecraft:acacia_foliage_placer";
            case "dark oak" -> "minecraft:dark_oak_foliage_placer";
            case "jungle bush" -> "minecraft:bush_foliage_placer";
            case "mega jungle" -> "minecraft:jungle_foliage_placer";
            case "fancy oak" -> "minecraft:fancy_foliage_placer";
            default -> "minecraft:blob_foliage_placer";
        };
        JsonObject foliagePlacer = config.getAsJsonObject("foliage_placer");
        if (foliagePlacer == null || !expectedFoliagePlacer.equals(foliagePlacer.get("type").getAsString()))
            return false;
        if (config.has("below_trunk_provider")) {
            JsonObject belowTrunk = config.getAsJsonObject("below_trunk_provider");
            boolean ruleBased = belowTrunk != null && belowTrunk.has("type")
                    && "minecraft:rule_based".equals(belowTrunk.get("type").getAsString());
            if (ruleBased == forceDirt)
                return false;
        } else {
            if (!config.has("dirt_provider") || !config.has("force_dirt")
                    || config.get("force_dirt").getAsBoolean() != forceDirt)
                return false;
        }
        return validBlockStateProvider(config.get("trunk_provider")) && validBlockStateProvider(config.get("foliage_provider"));
    }

    private static boolean validBlockStateProvider(com.google.gson.JsonElement element) {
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

    private static int validateInt(String field, @Nullable Integer value, int defaultValue, int min, int max) {
        int result = value == null ? defaultValue : value;
        if (result < min || result > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return result;
    }

    private static String xmlEscape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}
