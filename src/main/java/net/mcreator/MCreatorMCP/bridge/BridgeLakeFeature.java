package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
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

/**
 * Canonical schema-driven lake feature creation helper exposed through MCreator's built-in MCP.
 */
final class BridgeLakeFeature {

    private BridgeLakeFeature() {
    }

    static Map<String, Object> createLakeFeature(MCreator mcreator, CreateLakeFeatureTool.Args input) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        MItemBlock fluid = BridgeDimension.requiredBlock(workspace, input.fluidBlock, "Blocks.LAVA", "fluidBlock");
        MItemBlock border = BridgeDimension.requiredBlock(workspace, input.borderBlock, "Blocks.STONE#0", "borderBlock");
        validateWorldgenSafeFluid(workspace, fluid);
        validateSolidBarrier(workspace, border);
        int rarity = validateInt("rarity", input.rarity, 8, 1, 1024);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "LAKES" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = lakeFeatureXml(fluid.getUnmappedValue(), border.getUnmappedValue(), rarity);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateLakeFeatureOutputs(modElement, previewFiles, fluid, border, rarity);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("fluidBlock", fluid.getUnmappedValue());
        extra.put("borderBlock", border.getUnmappedValue());
        extra.put("rarity", rarity);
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

    private static void validateWorldgenSafeFluid(Workspace workspace, MItemBlock fluid) {
        if (isVanillaWater(fluid))
            throw new IllegalArgumentException("fluidBlock=water is not safe for naturally generated lake features: "
                    + "MCreator warns that water lake features can crash during world generation. "
                    + "Use lava or a non-water custom fluid instead");
        if (isVanillaLava(fluid) || isCustomFluid(workspace, fluid))
            return;
        throw new IllegalArgumentException("fluidBlock must reference lava or a custom fluid element; "
                + "solid, waterlogged, or non-fluid blocks such as " + fluid.getUnmappedValue()
                + " cannot be used as the lake fluid");
    }

    private static void validateSolidBarrier(Workspace workspace, MItemBlock border) {
        if (isVanillaWater(border) || isVanillaLava(border) || isCustomFluid(workspace, border))
            throw new IllegalArgumentException("borderBlock must reference a solid non-fluid block; "
                    + border.getUnmappedValue() + " is a fluid block");
    }

    private static boolean isVanillaWater(MItemBlock block) {
        return isVanillaBlock(block, "Blocks.WATER", "minecraft:water");
    }

    private static boolean isVanillaLava(MItemBlock block) {
        return isVanillaBlock(block, "Blocks.LAVA", "minecraft:lava");
    }

    private static boolean isVanillaBlock(MItemBlock block, String datalistKey, String registryId) {
        if (datalistKey.equalsIgnoreCase(block.getUnmappedValue()))
            return true;
        for (int index = 0; index <= 1; index++) {
            String mapped = block.getMappedValue(index);
            if (registryId.equalsIgnoreCase(mapped))
                return true;
        }
        return registryId.equalsIgnoreCase(block.getMappedValue());
    }

    private static boolean isCustomFluid(Workspace workspace, MItemBlock block) {
        String unmapped = block.getUnmappedValue();
        if (unmapped == null || !unmapped.regionMatches(true, 0, "CUSTOM:", 0, "CUSTOM:".length()))
            return false;
        for (ModElement element : workspace.getModElements()) {
            if (element.getType() == ModElementType.FLUID
                    && unmapped.equalsIgnoreCase("CUSTOM:" + element.getName()))
                return true;
        }
        return false;
    }

    private static String lakeFeatureXml(String fluid, String border, int rarity) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_lake\">");
        appendBlockStateInput(xml, "fluid", fluid);
        appendBlockStateInput(xml, "border", border);
        xml.append("</block></value>");
        xml.append("<next><block type=\"placement_rarity\"><field name=\"rarity\">").append(rarity).append("</field>");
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
            throw new IllegalArgumentException("Lake feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateLakeFeatureOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            MItemBlock fluid, MItemBlock border, int rarity) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject lakeConfig = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String contents = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && isConfiguredFeaturePath(path)) {
                configured = true;
                try {
                    lakeConfig = JsonParser.parseString(contents).getAsJsonObject();
                } catch (Exception ignored) {
                    lakeConfig = null;
                }
            }
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && path.contains("/placed_feature/")) {
                placed = true;
                completePlacement = validPlacedFeature(contents, rarity, workspaceFeatureId(modElement));
            }
            if ((path.contains("/biome_modifier/") || path.contains("/worldgen/biome/"))
                    && BridgeBlockFeature.referencesGeneratedFeature(contents, modElement.getRegistryName()))
                biomeAttachment = true;
        }
        if (!configured || !placed || !completePlacement)
            throw new IllegalArgumentException("The active generator does not emit complete canonical lake configured-feature, "
                    + "rarity/square/surface-heightmap placed-feature, and biome-filter output");
        if (!validLakeConfig(lakeConfig, fluid, border))
            throw new IllegalArgumentException("The active generator does not emit valid canonical lake configuration output");
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created lake feature would never generate naturally. Use a Java mod generator with biome-modifier output");
    }

    private static boolean isConfiguredFeaturePath(String path) {
        int slash = path.lastIndexOf('/');
        String parent = slash < 0 ? "" : path.substring(0, slash);
        return parent.endsWith("/worldgen/feature") || parent.endsWith("/worldgen/configured_feature")
                || parent.endsWith("/configured_feature");
    }

    private static String workspaceFeatureId(ModElement modElement) {
        return modElement.getWorkspace().getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName();
    }

    private static boolean validPlacedFeature(String contents, int rarity, String expectedFeature) {
        try {
            JsonObject placed = JsonParser.parseString(contents).getAsJsonObject();
            if (!expectedFeature.equals(stringOrNull(placed.get("feature")))
                    || !placed.has("placement") || !placed.get("placement").isJsonArray())
                return false;
            JsonArray placement = placed.getAsJsonArray("placement");
            if (placement.size() != 4)
                return false;
            List<String> types = new ArrayList<>();
            boolean rarityFilter = false;
            boolean heightmap = false;
            for (JsonElement element : placement) {
                if (!element.isJsonObject())
                    return false;
                JsonObject object = element.getAsJsonObject();
                String type = typeOf(object);
                types.add(type);
                if ("minecraft:rarity_filter".equals(type) && object.has("chance")
                        && object.get("chance").getAsInt() == rarity)
                    rarityFilter = true;
                if ("minecraft:heightmap".equals(type)
                        && "WORLD_SURFACE_WG".equals(stringOrNull(object.get("heightmap"))))
                    heightmap = true;
            }
            return List.of("minecraft:rarity_filter", "minecraft:in_square", "minecraft:heightmap",
                    "minecraft:biome").equals(types) && rarityFilter && heightmap;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean validLakeConfig(@Nullable JsonObject generatedConfig, MItemBlock fluid, MItemBlock border) {
        if (generatedConfig == null || !generatedConfig.has("type") || !generatedConfig.get("type").isJsonPrimitive()
                || !"minecraft:lake".equals(generatedConfig.get("type").getAsString()))
            return false;
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        JsonElement fluidProvider = firstPresent(config, "fluid", "fluid_provider");
        JsonElement barrierProvider = firstPresent(config, "barrier", "barrier_provider", "border", "border_provider");
        return validBlockStateProvider(fluidProvider, fluid) && validBlockStateProvider(barrierProvider, border);
    }

    @Nullable private static JsonElement firstPresent(JsonObject object, String... keys) {
        for (String key : keys) {
            if (object.has(key))
                return object.get(key);
        }
        return null;
    }

    private static boolean validBlockStateProvider(@Nullable JsonElement provider, MItemBlock expectedBlock) {
        if (!BridgeBlockFeature.validGeneratedBlockStateProvider(provider))
            return false;
        String generatedId = extractProviderBlockId(provider);
        if (generatedId == null)
            return false;
        boolean comparable = false;
        boolean matched = false;
        for (int index = 0; index <= 1; index++) {
            String expected = normalizeRegistryId(expectedBlock.getMappedValue(index));
            if (expected == null)
                continue;
            comparable = true;
            if (registryIdsEqual(generatedId, expected))
                matched = true;
        }
        String expectedDefault = normalizeRegistryId(expectedBlock.getMappedValue());
        if (expectedDefault != null) {
            comparable = true;
            if (registryIdsEqual(generatedId, expectedDefault))
                matched = true;
        }
        return !comparable || matched;
    }

    @Nullable private static String extractProviderBlockId(@Nullable JsonElement provider) {
        if (provider == null || !provider.isJsonObject())
            return null;
        JsonObject object = provider.getAsJsonObject();
        if (object.has("id") && object.get("id").isJsonPrimitive())
            return object.get("id").getAsString();
        JsonObject state = object.getAsJsonObject("state");
        if (state != null && state.has("Name") && state.get("Name").isJsonPrimitive())
            return state.get("Name").getAsString();
        return null;
    }

    @Nullable private static String normalizeRegistryId(@Nullable String value) {
        if (value == null || value.isBlank() || value.startsWith("Blocks.") || value.startsWith("CUSTOM:"))
            return null;
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        int bracket = normalized.indexOf('[');
        if (bracket >= 0)
            normalized = normalized.substring(0, bracket);
        return normalized.isBlank() ? null : normalized;
    }

    private static boolean registryIdsEqual(String generated, String expected) {
        String left = generated.toLowerCase(Locale.ROOT);
        String right = expected.toLowerCase(Locale.ROOT);
        if (left.equals(right))
            return true;
        if (!left.contains(":") && right.endsWith(":" + left))
            return true;
        return !right.contains(":") && left.endsWith(":" + right);
    }

    @Nullable private static String stringOrNull(@Nullable JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                ? element.getAsString() : null;
    }

    @Nullable private static String typeOf(@Nullable JsonObject object) {
        return object != null && object.has("type") && object.get("type").isJsonPrimitive()
                ? object.get("type").getAsString() : null;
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
