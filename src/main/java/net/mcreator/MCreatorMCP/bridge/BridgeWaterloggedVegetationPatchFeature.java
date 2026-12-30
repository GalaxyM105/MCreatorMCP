package net.mcreator.MCreatorMCP.bridge;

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
 * Canonical schema-driven waterlogged-vegetation-patch feature creation helper exposed through MCreator's
 * built-in MCP. Serializes the vanilla {@code minecraft:waterlogged_vegetation_patch} shape (lush-cave
 * clay-pool style underwater surface conversion, verified against the vanilla clay_pool_with_dripleaves
 * configured feature): configurable floor/ceiling surface, uniform xz radius, vertical range, vegetation
 * chance, an inline simple-block vegetation feature, ground state conversion with uniform depth, replaceable
 * target tag, and the vanilla count/in-square/height-range/environment-scan/offset/biome anchoring chain
 * shared with lush-cave vegetation placement.
 */
final class BridgeWaterloggedVegetationPatchFeature {

    private BridgeWaterloggedVegetationPatchFeature() {
    }

    static Map<String, Object> createWaterloggedVegetationPatchFeature(MCreator mcreator, CreateWaterloggedVegetationPatchFeatureTool.Args input)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        String surface = normalizeSurface(input.surface);
        // Ceiling waterlogged patches are degenerate: every ceiling surface position is exposed
        // downward to open air, so WaterloggedVegetationPatchFeature never places water there, and
        // its vegetation is planted offset below the surface where it floats or fails to survive.
        // Ceiling conversion patches remain available through mcpext_create_vegetation_patch_feature.
        if ("ceiling".equals(surface))
            throw new IllegalArgumentException(
                    "waterlogged vegetation patches only support the floor surface: ceiling patches can never place water and their vegetation floats or fails; use mcpext_create_vegetation_patch_feature for ceiling conversion patches");
        // The codec leaves xz_radius unbounded, but vanilla samples the effective radius as
        // xz_radius + 1 and feature writes outside the generating 3x3 chunk region are silently
        // dropped; 15 is the largest radius whose sampled extent (16) always fits inside it.
        int xzMin = validateInt("xzRadiusMin", input.xzRadiusMin, 4, 1, 15);
        int xzMax = validateInt("xzRadiusMax", input.xzRadiusMax, 7, 1, 15);
        if (xzMin > xzMax)
            throw new IllegalArgumentException("xzRadiusMin must not exceed xzRadiusMax");
        int verticalRange = validateInt("verticalRange", input.verticalRange, 5, 1, 256);
        double vegetationChance = validateChance("vegetationChance", input.vegetationChance, 0.1);
        MItemBlock vegetationBlock = BridgeDimension.requiredBlock(workspace,
                input.vegetationBlock == null || input.vegetationBlock.isBlank() ? "minecraft:seagrass" : input.vegetationBlock,
                null, "vegetationBlock");
        MItemBlock groundBlock = BridgeDimension.requiredBlock(workspace,
                input.groundBlock == null || input.groundBlock.isBlank() ? "minecraft:clay" : input.groundBlock,
                null, "groundBlock");
        // Vanilla's vegetation-patch codec bounds depth with IntProviders.codec(1, 128).
        int depthMin = validateInt("depthMin", input.depthMin, 3, 1, 128);
        int depthMax = validateInt("depthMax", input.depthMax, 3, 1, 128);
        if (depthMin > depthMax)
            throw new IllegalArgumentException("depthMin must not exceed depthMax");
        String replaceableTag = normalizeTag(input.replaceableTag);
        double extraBottomBlockChance = validateChance("extraBottomBlockChance", input.extraBottomBlockChance, 0.8);
        double extraEdgeColumnChance = validateChance("extraEdgeColumnChance", input.extraEdgeColumnChance, 0.7);
        int count = validateInt("countPerChunk", input.countPerChunk, 1, 1, 16);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "VEGETAL_DECORATION" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = waterloggedVegetationPatchXml(surface, xzMin, xzMax, verticalRange, vegetationChance,
                vegetationBlock.getUnmappedValue(), groundBlock.getUnmappedValue(), depthMin, depthMax,
                replaceableTag, extraBottomBlockChance, extraEdgeColumnChance, count);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateWaterloggedVegetationPatchOutputs(modElement, previewFiles, workspace, surface, xzMin, xzMax, verticalRange,
                vegetationChance, vegetationBlock, groundBlock, depthMin, depthMax, replaceableTag,
                extraBottomBlockChance, extraEdgeColumnChance, count);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("surface", surface);
        extra.put("xzRadiusMin", xzMin);
        extra.put("xzRadiusMax", xzMax);
        extra.put("verticalRange", verticalRange);
        extra.put("vegetationChance", vegetationChance);
        extra.put("vegetationBlock", vegetationBlock.getUnmappedValue());
        extra.put("groundBlock", groundBlock.getUnmappedValue());
        extra.put("depthMin", depthMin);
        extra.put("depthMax", depthMax);
        extra.put("replaceableTag", "#" + replaceableTag);
        extra.put("extraBottomBlockChance", extraBottomBlockChance);
        extra.put("extraEdgeColumnChance", extraEdgeColumnChance);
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

    private static String normalizeSurface(@Nullable String input) {
        String value = input == null || input.isBlank() ? "floor" : input.trim().toLowerCase(Locale.ROOT);
        if ("floor".equals(value) || "ceiling".equals(value))
            return value;
        throw new IllegalArgumentException("surface must be floor or ceiling; got: " + input);
    }

    // The blockly field is a plain resource location the template prefixes with '#'; normalize optional
    // leading '#' and a missing namespace to the minecraft namespace, matching vanilla tag references.
    private static String normalizeTag(@Nullable String input) {
        String value = input == null || input.isBlank() ? "minecraft:lush_ground_replaceable" : input.trim();
        if (value.startsWith("#"))
            value = value.substring(1);
        if (value.isBlank())
            throw new IllegalArgumentException("replaceableTag must not be blank");
        if (!value.contains(":"))
            value = "minecraft:" + value;
        if (!value.matches("[a-z0-9_.-]+:[a-z0-9_/.-]+"))
            throw new IllegalArgumentException("replaceableTag must be a valid tag resource location; got: " + input);
        return value.toLowerCase(Locale.ROOT);
    }

    private static double validateChance(String field, @Nullable Double value, double defaultValue) {
        double result = value == null ? defaultValue : value;
        if (result < 0.0 || result > 1.0 || Double.isNaN(result))
            throw new IllegalArgumentException(field + " must be between 0.0 and 1.0");
        return result;
    }

    private static String waterloggedVegetationPatchXml(String surface, int xzMin, int xzMax, int verticalRange,
            double vegetationChance, String vegetationBlock, String groundBlock, int depthMin, int depthMax,
            String replaceableTag, double extraBottomBlockChance, double extraEdgeColumnChance, int count) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_waterlogged_vegetation_patch\">");
        xml.append("<field name=\"surface\">").append(surface).append("</field>");
        xml.append("<value name=\"xz_radius\"><block type=\"int_provider_uniform\">");
        xml.append("<field name=\"min\">").append(xzMin).append("</field>");
        xml.append("<field name=\"max\">").append(xzMax).append("</field>");
        xml.append("</block></value>");
        xml.append("<field name=\"vertical_range\">").append(verticalRange).append("</field>");
        xml.append("<field name=\"vegetation_chance\">").append(vegetationChance).append("</field>");
        // Vanilla moss patches nest their vegetation as an inline placed feature with no placement of its
        // own; the vegetation itself is the canonical simple-block shape with a configurable block.
        xml.append("<value name=\"vegetation_feature\"><block type=\"feature_simple_block\">");
        xml.append("<field name=\"schedule_tick\">FALSE</field>");
        appendBlockStateInput(xml, "block", vegetationBlock);
        xml.append("</block></value>");
        appendBlockStateInput(xml, "ground_state", groundBlock);
        xml.append("<value name=\"depth\"><block type=\"int_provider_uniform\">");
        xml.append("<field name=\"min\">").append(depthMin).append("</field>");
        xml.append("<field name=\"max\">").append(depthMax).append("</field>");
        xml.append("</block></value>");
        xml.append("<field name=\"replaceable\">").append(xmlEscape(replaceableTag)).append("</field>");
        xml.append("<field name=\"extra_bottom_block_chance\">").append(extraBottomBlockChance).append("</field>");
        xml.append("<field name=\"extra_edge_column_chance\">").append(extraEdgeColumnChance).append("</field>");
        xml.append("</block></value>");
        // Vanilla vegetation patches anchor with count/in_square/height_range/environment_scan/offset/biome
        // (lush_caves_clay, lush_caves_vegetation): scanning down through air onto the first solid surface
        // reaches enclosed cave floors and ceilings that a heightmap placement would never find, and it
        // resolves to the terrain surface in open air exactly like the pale-garden heightmap chain.
        xml.append("<next><block type=\"placement_count\">");
        xml.append("<value name=\"count\"><block type=\"int_provider_constant\"><field name=\"value\">")
                .append(count).append("</field></block></value>");
        xml.append("<next><block type=\"placement_in_square\">");
        xml.append("<next><block type=\"placement_height_range\">");
        xml.append("<value name=\"height\"><block type=\"height_provider_uniform\">");
        xml.append("<value name=\"min\"><block type=\"vertical_anchor_above_bottom\"><field name=\"value\">0</field></block></value>");
        xml.append("<value name=\"max\"><block type=\"vertical_anchor_absolute\"><field name=\"value\">256</field></block></value>");
        xml.append("</block></value>");
        xml.append("<next><block type=\"placement_environment_scan_advanced\">");
        xml.append("<field name=\"maxSteps\">12</field>");
        xml.append("<field name=\"direction\">DOWN</field>");
        xml.append("<value name=\"condition\"><block type=\"block_predicate_solid\">");
        xml.append("<field name=\"x\">0</field><field name=\"y\">0</field><field name=\"z\">0</field>");
        xml.append("</block></value>");
        xml.append("<value name=\"searchCondition\"><block type=\"block_predicate_matching_blocks\"><field name=\"x\">0</field><field name=\"y\">0</field><field name=\"z\">0</field><value name=\"blockSet\"><block type=\"block_holderset_tag\"><field name=\"tag\">minecraft:air</field></block></value></block></value>");
        xml.append("<next><block type=\"placement_offset\">");
        xml.append("<value name=\"xz\"><block type=\"int_provider_constant\"><field name=\"value\">0</field></block></value>");
        xml.append("<value name=\"y\"><block type=\"int_provider_constant\"><field name=\"value\">1</field></block></value>");
        xml.append("<next><block type=\"placement_biome_filter\"></block></next>");
        xml.append("</block></next></block></next></block></next></block></next></block></next>");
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
            throw new IllegalArgumentException("Vegetation-patch feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateWaterloggedVegetationPatchOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            Workspace workspace, String surface, int xzMin, int xzMax, int verticalRange, double vegetationChance,
            MItemBlock vegetationBlock, MItemBlock groundBlock, int depthMin, int depthMax, String replaceableTag,
            double extraBottomBlockChance, double extraEdgeColumnChance, int count) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject patchConfig = null;
        String placedOutput = null;
        String patchConfigOutput = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String output = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && isConfiguredFeaturePath(path)) {
                configured = true;
                try {
                    patchConfig = JsonParser.parseString(output).getAsJsonObject();
                    patchConfigOutput = output;
                } catch (Exception ignored) {
                    patchConfig = null;
                    patchConfigOutput = output;
                }
            }
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && path.contains("/worldgen/placed_feature/")) {
                placed = true;
                completePlacement = validPlacedFeature(output, count, workspaceFeatureId(modElement));
                placedOutput = output;
            }
            if ((path.contains("/biome_modifier/") || path.contains("/worldgen/biome/"))
                    && BridgeBlockFeature.referencesGeneratedFeature(output, modElement.getRegistryName()))
                biomeAttachment = true;
        }
        if (!configured || !placed || !completePlacement)
            throw new IllegalArgumentException("The active generator does not emit complete canonical vegetation-patch "
                    + "configured-feature, scan-anchored placed-feature, and biome-filter output (configured="
                    + configured + ", placed=" + placed + ", valid=" + completePlacement + "): " + abbreviate(placedOutput));
        if (!validWaterloggedVegetationPatchConfig(patchConfig, workspace, surface, xzMin, xzMax, verticalRange, vegetationChance,
                vegetationBlock, groundBlock, depthMin, depthMax, replaceableTag, extraBottomBlockChance, extraEdgeColumnChance))
            throw new IllegalArgumentException("The active generator does not emit valid canonical vegetation-patch "
                    + "configuration output: " + abbreviate(patchConfigOutput));
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created vegetation-patch feature would never generate naturally. Use a Java mod generator with biome-modifier output");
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
            List<String> types = new ArrayList<>();
            boolean countOk = false;
            boolean uniformHeight = false;
            boolean scanOk = false;
            boolean offsetOk = false;
            for (JsonElement element : placed.getAsJsonArray("placement")) {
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
                if ("minecraft:height_range".equals(type)) {
                    JsonElement height = object.get("height");
                    if (height != null && height.isJsonObject()) {
                        String heightType = stringOrNull(height.getAsJsonObject().get("type"));
                        if (heightType != null && heightType.endsWith("uniform"))
                            uniformHeight = true;
                    }
                }
                if ("minecraft:environment_scan".equals(type)) {
                    // Vanilla lush-caves patches scan down through air (the #minecraft:air tag, so cave and
                    // void air count too) onto the first solid surface, then offset up one into the air.
                    boolean airTagSearch = object.toString().contains("#minecraft:air");
                    if ("down".equals(stringOrNull(object.get("direction_of_search")))
                            && object.has("max_steps") && object.get("max_steps").getAsInt() == 12
                            && airTagSearch)
                        scanOk = true;
                }
                if ("minecraft:offset".equals(type) || "minecraft:random_offset".equals(type)) {
                    // Legacy generators serialize the same modifier as random_offset with xz_spread/y_spread.
                    int x = object.has("x") ? object.get("x").getAsInt()
                            : object.has("xz_spread") ? object.get("xz_spread").getAsInt() : Integer.MIN_VALUE;
                    int y = object.has("y") ? object.get("y").getAsInt()
                            : object.has("y_spread") ? object.get("y_spread").getAsInt() : Integer.MIN_VALUE;
                    int z = object.has("z") ? object.get("z").getAsInt()
                            : object.has("xz_spread") ? object.get("xz_spread").getAsInt() : Integer.MIN_VALUE;
                    if (x == 0 && y == 1 && z == 0)
                        offsetOk = true;
                }
            }
            List<String> expected = List.of("minecraft:count", "minecraft:in_square", "minecraft:height_range",
                    "minecraft:environment_scan", "minecraft:offset", "minecraft:biome");
            List<String> expectedLegacy = List.of("minecraft:count", "minecraft:in_square", "minecraft:height_range",
                    "minecraft:environment_scan", "minecraft:random_offset", "minecraft:biome");
            return (expected.equals(types) || expectedLegacy.equals(types)) && countOk && uniformHeight && scanOk && offsetOk;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean validWaterloggedVegetationPatchConfig(@Nullable JsonObject generatedConfig, Workspace workspace,
            String surface, int xzMin, int xzMax, int verticalRange, double vegetationChance,
            MItemBlock vegetationBlock, MItemBlock groundBlock, int depthMin, int depthMax, String replaceableTag,
            double extraBottomBlockChance, double extraEdgeColumnChance) {
        if (generatedConfig == null || !generatedConfig.has("type") || !generatedConfig.get("type").isJsonPrimitive()
                || !"minecraft:waterlogged_vegetation_patch".equals(generatedConfig.get("type").getAsString()))
            return false;
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        if (!surface.equalsIgnoreCase(stringOrNull(config.get("surface"))))
            return false;
        if (!validUniformRange(config.get("xz_radius"), xzMin, xzMax))
            return false;
        if (!intEquals(config.get("vertical_range"), verticalRange))
            return false;
        if (!doubleEquals(config.get("vegetation_chance"), vegetationChance))
            return false;
        if (!validNestedVegetation(config.get("vegetation_feature"), workspace, vegetationBlock))
            return false;
        if (!validExactBlockState(config.get("ground_state"), workspace, groundBlock))
            return false;
        if (!validUniformRange(config.get("depth"), depthMin, depthMax))
            return false;
        String replaceable = stringOrNull(config.get("replaceable"));
        if (replaceable == null || !replaceable.equals("#" + replaceableTag))
            return false;
        if (!doubleEquals(config.get("extra_bottom_block_chance"), extraBottomBlockChance))
            return false;
        return doubleEquals(config.get("extra_edge_column_chance"), extraEdgeColumnChance);
    }

    // The nested vegetation serializes as a placed-feature wrapper whose feature key carries the inline
    // simple-block object (or the configured-reference form); the exact vegetation block identity must be
    // present in its blockstate provider either way.
    private static boolean validNestedVegetation(@Nullable JsonElement vegetationFeature, Workspace workspace,
            MItemBlock vegetationBlock) {
        if (vegetationFeature == null || !vegetationFeature.isJsonObject())
            return false;
        JsonObject wrapper = vegetationFeature.getAsJsonObject();
        JsonElement featureElement = wrapper.get("feature");
        if (featureElement == null || !featureElement.isJsonObject())
            return false;
        JsonObject featureObject = featureElement.getAsJsonObject();
        String type = stringOrNull(featureObject.get("type"));
        if (type == null || !type.endsWith("simple_block"))
            return false;
        JsonObject inlineConfig = featureObject.has("config") && featureObject.get("config").isJsonObject()
                ? featureObject.getAsJsonObject("config") : featureObject;
        JsonElement toPlace = inlineConfig.get("to_place");
        return validExactBlockState(toPlace, workspace, vegetationBlock);
    }

    private static boolean validUniformRange(@Nullable JsonElement range, int min, int max) {
        if (range == null)
            return false;
        // Vanilla serializes constant ranges as a bare integer; uniform ranges as typed objects.
        if (range.isJsonPrimitive() && range.getAsJsonPrimitive().isNumber())
            return min == max && range.getAsInt() == min;
        if (range.isJsonObject()) {
            JsonObject object = range.getAsJsonObject();
            String type = stringOrNull(object.get("type"));
            if (type == null || !type.endsWith("uniform"))
                return false;
            return intEquals(object.get("min_inclusive"), min) && intEquals(object.get("max_inclusive"), max);
        }
        return false;
    }

    // Modern flat codecs serialize a plain blockstate provider as a bare object carrying the registry id,
    // while the legacy config-wrapped codec nests it inside simple_state_provider state; require the exact
    // identity either way.
    private static boolean validExactBlockState(@Nullable JsonElement blockState, Workspace workspace,
            MItemBlock expectedBlock) {
        if (blockState == null)
            return false;
        String normalizedExpected = normalizeRegistryId(expectedRegistryId(workspace, expectedBlock.getUnmappedValue()));
        if (normalizedExpected == null)
            return false; // fail closed: unresolvable block identity can never be certified
        if (blockState.isJsonPrimitive() && blockState.getAsJsonPrimitive().isString())
            return registryIdsEqual(blockState.getAsString(), normalizedExpected);
        if (blockState.isJsonObject()) {
            String generatedId = extractProviderBlockId(blockState);
            return generatedId != null && registryIdsEqual(generatedId, normalizedExpected);
        }
        return false;
    }

    private static boolean intEquals(@Nullable JsonElement element, int expected) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()
                && element.getAsInt() == expected;
    }

    private static boolean doubleEquals(@Nullable JsonElement element, double expected) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()
                && Math.abs(element.getAsDouble() - expected) < 1.0e-9;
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
