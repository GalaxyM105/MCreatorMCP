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
 * Canonical schema-driven huge mushroom feature creation helper exposed through MCreator's built-in MCP.
 */
final class BridgeHugeMushroomFeature {

    private static final int CODEC_DEFAULT_RADIUS = 2;

    private BridgeHugeMushroomFeature() {
    }

    static Map<String, Object> createHugeMushroomFeature(MCreator mcreator, CreateHugeMushroomFeatureTool.Args input)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        String mushroomType = input.mushroomType == null || input.mushroomType.isBlank()
                ? "RED" : input.mushroomType.trim().toUpperCase(Locale.ROOT);
        if (!"RED".equals(mushroomType) && !"BROWN".equals(mushroomType))
            throw new IllegalArgumentException("mushroomType must be RED or BROWN: " + input.mushroomType);
        boolean red = "RED".equals(mushroomType);

        MItemBlock cap = BridgeDimension.requiredBlock(workspace, input.capBlock,
                red ? "Blocks.RED_MUSHROOM_BLOCK" : "Blocks.BROWN_MUSHROOM_BLOCK", "capBlock");
        MItemBlock stem = BridgeDimension.requiredBlock(workspace, input.stemBlock, "Blocks.MUSHROOM_STEM", "stemBlock");
        int radius = validateInt("radius", input.radius, red ? 2 : 3, 0, 8);
        int count = validateInt("countPerChunk", input.countPerChunk, 1, 1, 16);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "VEGETAL_DECORATION" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = hugeMushroomFeatureXml(red, cap.getUnmappedValue(), stem.getUnmappedValue(), radius, count);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateHugeMushroomFeatureOutputs(modElement, previewFiles, workspace, red, cap, stem, radius, count);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("mushroomType", mushroomType);
        extra.put("capBlock", cap.getUnmappedValue());
        extra.put("stemBlock", stem.getUnmappedValue());
        extra.put("radius", radius);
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

    private static String hugeMushroomFeatureXml(boolean red, String cap, String stem, int radius, int count) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_huge_").append(red ? "red" : "brown")
                .append("_mushroom\">");
        appendBlockStateInput(xml, "cap", cap);
        appendBlockStateInput(xml, "stem", stem);
        xml.append("<field name=\"radius\">").append(radius).append("</field>");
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
            throw new IllegalArgumentException("Huge mushroom feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateHugeMushroomFeatureOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            Workspace workspace, boolean red, MItemBlock cap, MItemBlock stem, int radius, int count) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject mushroomConfig = null;
        String placedOutput = null;
        String mushroomConfigOutput = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String output = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && isConfiguredFeaturePath(path)) {
                configured = true;
                try {
                    mushroomConfig = JsonParser.parseString(output).getAsJsonObject();
                    mushroomConfigOutput = output;
                } catch (Exception ignored) {
                    mushroomConfig = null;
                    mushroomConfigOutput = output;
                }
            }
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && path.contains("/placed_feature/")) {
                placed = true;
                completePlacement = validPlacedFeature(output, count, workspaceFeatureId(modElement));
                placedOutput = output;
            }
            if ((path.contains("/biome_modifier/") || path.contains("/worldgen/biome/"))
                    && BridgeBlockFeature.referencesGeneratedFeature(output, modElement.getRegistryName()))
                biomeAttachment = true;
        }
        if (!configured || !placed || !completePlacement)
            throw new IllegalArgumentException("The active generator does not emit complete canonical huge mushroom "
                    + "configured-feature, surface-heightmap placed-feature, and biome-filter output (configured="
                    + configured + ", placed=" + placed + ", valid=" + completePlacement + "): " + abbreviate(placedOutput));
        if (!validHugeMushroomConfig(mushroomConfig, workspace, red, cap, stem, radius))
            throw new IllegalArgumentException("The active generator does not emit valid canonical huge mushroom "
                    + "configuration output: " + abbreviate(mushroomConfigOutput));
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created huge mushroom feature would never generate naturally. Use a Java mod generator with biome-modifier output");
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

    private static boolean validPlacedFeature(String contents, int count, String expectedFeature) {
        try {
            JsonObject placed = JsonParser.parseString(contents).getAsJsonObject();
            if (!expectedFeature.equals(stringOrNull(placed.get("feature")))
                    || !placed.has("placement") || !placed.get("placement").isJsonArray())
                return false;
            JsonArray placement = placed.getAsJsonArray("placement");
            List<String> types = new ArrayList<>();
            boolean countOk = false;
            boolean surfaceHeightmap = false;
            for (JsonElement element : placement) {
                if (!element.isJsonObject())
                    return false;
                JsonObject object = element.getAsJsonObject();
                String type = typeOf(object);
                types.add(type);
                if ("minecraft:count".equals(type)) {
                    if (object.has("count") && object.get("count").isJsonObject()
                            && object.getAsJsonObject("count").has("value")
                            && object.getAsJsonObject("count").get("value").getAsInt() == count)
                        countOk = true;
                    if (object.has("count") && object.get("count").isJsonPrimitive()
                            && object.get("count").getAsInt() == count)
                        countOk = true;
                }
                if ("minecraft:heightmap".equals(type)) {
                    String heightmap = stringOrNull(object.get("heightmap"));
                    if (heightmap != null && heightmap.endsWith("WORLD_SURFACE_WG"))
                        surfaceHeightmap = true;
                }
            }
            return List.of("minecraft:count", "minecraft:in_square", "minecraft:heightmap", "minecraft:biome").equals(types)
                    && countOk && surfaceHeightmap;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean validHugeMushroomConfig(@Nullable JsonObject generatedConfig, Workspace workspace,
            boolean red, MItemBlock cap, MItemBlock stem, int radius) {
        String expectedType = red ? "minecraft:huge_red_mushroom" : "minecraft:huge_brown_mushroom";
        if (generatedConfig == null || !generatedConfig.has("type") || !generatedConfig.get("type").isJsonPrimitive()
                || !expectedType.equals(generatedConfig.get("type").getAsString()))
            return false;
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        if (!validBlockStateProvider(firstPresent(config, "cap_provider", "cap_state", "cap"), cap, workspace)
                || !validBlockStateProvider(firstPresent(config, "stem_provider", "stem_state", "stem"), stem, workspace))
            return false;
        // Codec optional field: foliage_radius is omitted when it equals the codec default of 2.
        if (config.has("foliage_radius") ? config.get("foliage_radius").getAsInt() != radius : radius != CODEC_DEFAULT_RADIUS)
            return false;
        // can_place_on is generator-supplied placement terrain validation. The modern flat codec requires it
        // (mandatory fieldOf), so flat output must contain it; legacy config-wrapped codecs that lack the
        // field entirely predate it and are validated structurally without it.
        boolean flatModernFormat = !(generatedConfig.has("config") && generatedConfig.get("config").isJsonObject());
        JsonElement canPlaceOn = firstPresent(config, "can_place_on", "canPlaceOn");
        if (canPlaceOn != null)
            return canPlaceOn.isJsonObject() || canPlaceOn.isJsonPrimitive();
        return !flatModernFormat;
    }

    @Nullable private static JsonElement firstPresent(JsonObject object, String... keys) {
        for (String key : keys) {
            if (object.has(key))
                return object.get(key);
        }
        return null;
    }

    private static boolean validBlockStateProvider(@Nullable JsonElement provider, MItemBlock expectedBlock,
            Workspace workspace) {
        if (provider == null)
            return false;
        String expected = expectedRegistryId(workspace, expectedBlock.getUnmappedValue());
        String normalizedExpected = normalizeRegistryId(expected);
        if (normalizedExpected == null)
            return false; // fail closed: unresolvable block identity can never be certified
        if (provider.isJsonPrimitive() && provider.getAsJsonPrimitive().isString())
            return registryIdsEqual(provider.getAsString(), normalizedExpected);
        boolean validObjectProvider = BridgeBlockFeature.validGeneratedBlockStateProvider(provider)
                || (provider.isJsonObject() && provider.getAsJsonObject().has("Name"))
                || (provider.isJsonObject() && provider.getAsJsonObject().has("id"));
        if (!validObjectProvider)
            return false;
        String generatedId = extractProviderBlockId(provider);
        return generatedId != null && registryIdsEqual(generatedId, normalizedExpected);
    }

    // Resolves a datalist block reference to the registry identifier the generator emits, so
    // generated-output validation compares exact identities rather than unresolvable raw keys.
    // Custom elements resolve to modid:registryname; block-variant suffixes such as
    // CUSTOM:DimensionName.portal resolve to modid:registryname_suffix, matching the generator's
    // dimension templates. NameMapper cannot resolve these because the generator's blocksitems
    // mappings define no _mcreator_map_template.
    @Nullable private static String expectedRegistryId(Workspace workspace, String unmapped) {
        if (unmapped.regionMatches(true, 0, "CUSTOM:", 0, "CUSTOM:".length())) {
            String name = unmapped.substring("CUSTOM:".length());
            ModElement element = workspace.getModElementByName(name);
            String suffix = null;
            if (element == null) {
                int dot = name.lastIndexOf('.');
                if (dot > 0 && dot < name.length() - 1) {
                    element = workspace.getModElementByName(name.substring(0, dot));
                    if (element != null)
                        suffix = name.substring(dot + 1);
                }
            }
            if (element == null)
                return null;
            String registryName = element.getRegistryName();
            if (suffix != null)
                registryName = registryName + "_" + suffix.toLowerCase(Locale.ROOT);
            return workspace.getWorkspaceSettings().getModID() + ":" + registryName;
        }
        Map<?, ?> mapping = workspace.getGenerator().getMappings().getMapping("blocksitems");
        if (mapping == null)
            return null;
        Object value = mapping.get(unmapped);
        if (value instanceof List<?> values && values.size() > 1 && values.get(1) instanceof String listValue)
            return listValue;
        if (value instanceof String stringValue)
            return stringValue;
        return null;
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
        if (object.has("Name") && object.get("Name").isJsonPrimitive())
            return object.get("Name").getAsString();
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
        if (object == null || !object.has("type") || !object.get("type").isJsonPrimitive())
            return null;
        String type = object.get("type").getAsString();
        return type.startsWith("minecraft:") ? type : "minecraft:" + type;
    }

    private static String abbreviate(@Nullable String output) {
        if (output == null)
            return "<unparseable>";
        String compact = output.replaceAll("\s+", " ").trim();
        return compact.length() <= 1000 ? compact : compact.substring(0, 1000) + "...";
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
