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
import java.util.Set;

/**
 * Canonical schema-driven root-system feature creation helper exposed through MCreator's built-in MCP.
 * Serializes the vanilla {@code minecraft:root_system} shape (azalea-style tree with hanging root
 * formations below ground): an inline simple tree nested as the placed feature input, configurable
 * root/hanging-root blocks, radii, placement attempts, and the vanilla environment-scan placement chain.
 */
final class BridgeRootSystemFeature {

    private static final Set<String> TREE_TYPES = Set.of("oak", "acacia", "dark oak", "jungle bush", "mega jungle",
            "fancy oak");

    private BridgeRootSystemFeature() {
    }

    static Map<String, Object> createRootSystemFeature(MCreator mcreator, CreateRootSystemFeatureTool.Args input)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        String treeType = normalizeTreeType(input.treeType);
        MItemBlock trunkBlock = BridgeDimension.requiredBlock(workspace, input.trunkBlock, "minecraft:oak_log",
                "trunkBlock");
        MItemBlock foliageBlock = BridgeDimension.requiredBlock(workspace, input.foliageBlock, "minecraft:oak_leaves",
                "foliageBlock");
        MItemBlock rootBlock = BridgeDimension.requiredBlock(workspace, input.rootBlock, "minecraft:rooted_dirt",
                "rootBlock");
        MItemBlock hangingRootBlock = BridgeDimension.requiredBlock(workspace, input.hangingRootBlock,
                "minecraft:hanging_roots", "hangingRootBlock");

        int rootRadius = validateInt("rootRadius", input.rootRadius, 3, 1, 64);
        int rootColumnMaxHeight = validateInt("rootColumnMaxHeight", input.rootColumnMaxHeight, 100, 1, 4096);
        int rootPlacementAttempts = validateInt("rootPlacementAttempts", input.rootPlacementAttempts, 20, 1, 256);
        int hangingRootRadius = validateInt("hangingRootRadius", input.hangingRootRadius, 3, 1, 64);
        int hangingRootsVerticalSpan = validateInt("hangingRootsVerticalSpan", input.hangingRootsVerticalSpan, 2, 1, 16);
        int hangingRootPlacementAttempts = validateInt("hangingRootPlacementAttempts", input.hangingRootPlacementAttempts,
                20, 1, 256);
        int requiredVerticalSpace = validateInt("requiredVerticalSpaceForTree", input.requiredVerticalSpaceForTree, 3, 1, 64);
        int allowedVerticalWater = validateInt("allowedVerticalWaterForTree", input.allowedVerticalWaterForTree, 2, 1, 64);
        int count = validateInt("countPerChunk", input.countPerChunk, 1, 1, 16);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "VEGETAL_DECORATION" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = rootSystemXml(treeType, trunkBlock.getUnmappedValue(), foliageBlock.getUnmappedValue(),
                rootBlock.getUnmappedValue(), hangingRootBlock.getUnmappedValue(), rootRadius, rootColumnMaxHeight,
                rootPlacementAttempts, hangingRootRadius, hangingRootsVerticalSpan, hangingRootPlacementAttempts,
                requiredVerticalSpace, allowedVerticalWater, count);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateRootSystemOutputs(modElement, previewFiles, workspace, trunkBlock, foliageBlock, rootBlock,
                hangingRootBlock, rootRadius, rootColumnMaxHeight, rootPlacementAttempts, hangingRootRadius,
                hangingRootsVerticalSpan, hangingRootPlacementAttempts, requiredVerticalSpace, allowedVerticalWater,
                count);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("treeType", treeType);
        extra.put("trunkBlock", trunkBlock.getUnmappedValue());
        extra.put("foliageBlock", foliageBlock.getUnmappedValue());
        extra.put("rootBlock", rootBlock.getUnmappedValue());
        extra.put("hangingRootBlock", hangingRootBlock.getUnmappedValue());
        extra.put("rootRadius", rootRadius);
        extra.put("rootColumnMaxHeight", rootColumnMaxHeight);
        extra.put("rootPlacementAttempts", rootPlacementAttempts);
        extra.put("hangingRootRadius", hangingRootRadius);
        extra.put("hangingRootsVerticalSpan", hangingRootsVerticalSpan);
        extra.put("hangingRootPlacementAttempts", hangingRootPlacementAttempts);
        extra.put("requiredVerticalSpaceForTree", requiredVerticalSpace);
        extra.put("allowedVerticalWaterForTree", allowedVerticalWater);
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

    private static String rootSystemXml(String treeType, String trunkBlock, String foliageBlock, String rootBlock,
            String hangingRootBlock, int rootRadius, int rootColumnMaxHeight, int rootPlacementAttempts,
            int hangingRootRadius, int hangingRootsVerticalSpan, int hangingRootPlacementAttempts,
            int requiredVerticalSpace, int allowedVerticalWater, int count) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_root_system\">");
        xml.append("<field name=\"root_radius\">").append(rootRadius).append("</field>");
        xml.append("<field name=\"root_column_max_height\">").append(rootColumnMaxHeight).append("</field>");
        xml.append("<field name=\"root_placement_attempts\">").append(rootPlacementAttempts).append("</field>");
        xml.append("<field name=\"root_replaceable\">azalea_root_replaceable</field>");
        xml.append("<field name=\"required_vertical_space_for_tree\">").append(requiredVerticalSpace).append("</field>");
        xml.append("<field name=\"allowed_vertical_water_for_tree\">").append(allowedVerticalWater).append("</field>");
        xml.append("<field name=\"hanging_root_radius\">").append(hangingRootRadius).append("</field>");
        xml.append("<field name=\"hanging_roots_vertical_span\">").append(hangingRootsVerticalSpan).append("</field>");
        xml.append("<field name=\"hanging_root_placement_attempts\">").append(hangingRootPlacementAttempts).append("</field>");
        appendBlockStateInput(xml, "root_state_provider", rootBlock);
        appendBlockStateInput(xml, "hanging_root_state_provider", hangingRootBlock);
        // Vanilla azalea nests its tree as an inline placed feature; the tree itself is the canonical
        // simple-tree shape with configurable trunk/foliage blocks.
        xml.append("<value name=\"feature\"><block type=\"feature_tree_simple\">");
        xml.append("<mutation inputs=\"0\"/>");
        xml.append("<field name=\"type\">").append(xmlEscape(treeType)).append("</field>");
        xml.append("<field name=\"base_height\">5</field>");
        xml.append("<field name=\"height_variation_a\">2</field>");
        xml.append("<field name=\"height_variation_b\">1</field>");
        xml.append("<field name=\"force_dirt\">FALSE</field>");
        xml.append("<field name=\"ignore_vines\">TRUE</field>");
        appendBlockStateInput(xml, "dirt", "Blocks.DIRT#0");
        appendBlockStateInput(xml, "trunk", trunkBlock);
        appendBlockStateInput(xml, "foliage", foliageBlock);
        xml.append("<value name=\"root_placer\"><block type=\"root_placer_none\"></block></value>");
        xml.append("</block></value>");
        // Vanilla requires the tree position to be air or replaceable with soil the tree can grow on
        // below. No blockly matching-block-tag predicate exists, so the canonical approximation is
        // air-or-water at the tree position with solid ground directly below.
        xml.append("<value name=\"allowed_tree_position\"><block type=\"block_predicate_all_of\">");
        xml.append("<mutation inputs=\"2\"></mutation>");
        xml.append("<value name=\"condition0\"><block type=\"block_predicate_is_air_or_water\"></block></value>");
        xml.append("<value name=\"condition1\"><block type=\"block_predicate_solid\">");
        xml.append("<field name=\"x\">0</field><field name=\"y\">-1</field><field name=\"z\">0</field>");
        xml.append("</block></value>");
        xml.append("</block></value>");
        xml.append("</block></value>");
        // Vanilla rooted azalea trees place with count/in_square/height_range(uniform above_bottom 0 to
        // absolute 256)/environment_scan(up, 12 steps, solid target through air)/offset(0,-1,0)/biome.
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
        xml.append("<field name=\"direction\">UP</field>");
        xml.append("<value name=\"condition\"><block type=\"block_predicate_solid\">");
        xml.append("<field name=\"x\">0</field><field name=\"y\">0</field><field name=\"z\">0</field>");
        xml.append("</block></value>");
        xml.append("<value name=\"searchCondition\"><block type=\"block_predicate_matching_blocks\"><field name=\"x\">0</field><field name=\"y\">0</field><field name=\"z\">0</field><value name=\"blockSet\"><block type=\"block_holderset_tag\"><field name=\"tag\">minecraft:air</field></block></value></block></value>");
        xml.append("<next><block type=\"placement_offset\">");
        xml.append("<value name=\"xz\"><block type=\"int_provider_constant\"><field name=\"value\">0</field></block></value>");
        xml.append("<value name=\"y\"><block type=\"int_provider_constant\"><field name=\"value\">-1</field></block></value>");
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
            throw new IllegalArgumentException("Root-system feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateRootSystemOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            Workspace workspace, MItemBlock trunkBlock, MItemBlock foliageBlock, MItemBlock rootBlock,
            MItemBlock hangingRootBlock, int rootRadius, int rootColumnMaxHeight, int rootPlacementAttempts,
            int hangingRootRadius, int hangingRootsVerticalSpan, int hangingRootPlacementAttempts,
            int requiredVerticalSpace, int allowedVerticalWater, int count) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject rootConfig = null;
        String placedOutput = null;
        String rootConfigOutput = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String output = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && isConfiguredFeaturePath(path)) {
                configured = true;
                try {
                    rootConfig = JsonParser.parseString(output).getAsJsonObject();
                    rootConfigOutput = output;
                } catch (Exception ignored) {
                    rootConfig = null;
                    rootConfigOutput = output;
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
            throw new IllegalArgumentException("The active generator does not emit complete canonical root-system "
                    + "configured-feature, environment-scan placed-feature, and biome-filter output (configured="
                    + configured + ", placed=" + placed + ", valid=" + completePlacement + "): " + abbreviate(placedOutput));
        if (!validRootSystemConfig(rootConfig, workspace, trunkBlock, foliageBlock, rootBlock, hangingRootBlock,
                rootRadius, rootColumnMaxHeight, rootPlacementAttempts, hangingRootRadius, hangingRootsVerticalSpan,
                hangingRootPlacementAttempts, requiredVerticalSpace, allowedVerticalWater))
            throw new IllegalArgumentException("The active generator does not emit valid canonical root-system "
                    + "configuration output: " + abbreviate(rootConfigOutput));
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created root-system feature would never generate naturally. Use a Java mod generator with biome-modifier output");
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
            boolean uniformHeight = false;
            boolean scanOk = false;
            boolean offsetOk = false;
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
                if ("minecraft:height_range".equals(type)) {
                    JsonElement height = object.get("height");
                    if (height != null && height.isJsonObject()) {
                        String heightType = stringOrNull(height.getAsJsonObject().get("type"));
                        if (heightType != null && heightType.endsWith("uniform"))
                            uniformHeight = true;
                    }
                }
                if ("minecraft:environment_scan".equals(type)) {
                    String direction = stringOrNull(object.get("direction_of_search"));
                    // The search condition must match the #minecraft:air tag so cave and void air also count,
                    // matching vanilla rooted azalea scans; plain matching_blocks minecraft:air is insufficient.
                    boolean airTagSearch = object.toString().contains("#minecraft:air");
                    if ((direction == null || "up".equals(direction))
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
                    if (x == 0 && y == -1 && z == 0)
                        offsetOk = true;
                }
            }
            List<String> expectedOffsets = List.of("minecraft:count", "minecraft:in_square", "minecraft:height_range",
                    "minecraft:environment_scan", "minecraft:offset", "minecraft:biome");
            List<String> legacyOffsets = List.of("minecraft:count", "minecraft:in_square", "minecraft:height_range",
                    "minecraft:environment_scan", "minecraft:random_offset", "minecraft:biome");
            return (expectedOffsets.equals(types) || legacyOffsets.equals(types))
                    && countOk && uniformHeight && scanOk && offsetOk;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean validRootSystemConfig(@Nullable JsonObject generatedConfig, Workspace workspace,
            MItemBlock trunkBlock, MItemBlock foliageBlock, MItemBlock rootBlock, MItemBlock hangingRootBlock,
            int rootRadius, int rootColumnMaxHeight, int rootPlacementAttempts, int hangingRootRadius,
            int hangingRootsVerticalSpan, int hangingRootPlacementAttempts, int requiredVerticalSpace,
            int allowedVerticalWater) {
        if (generatedConfig == null || !generatedConfig.has("type") || !generatedConfig.get("type").isJsonPrimitive()
                || !generatedConfig.get("type").getAsString().endsWith("root_system"))
            return false;
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        if (!validExactBlockState(config.get("root_state_provider"), workspace, rootBlock))
            return false;
        if (!validExactBlockState(config.get("hanging_root_state_provider"), workspace, hangingRootBlock))
            return false;
        if (!validNestedTree(config.get("feature"), workspace, trunkBlock, foliageBlock))
            return false;
        if (!intEquals(config.get("root_radius"), rootRadius)
                || !intEquals(config.get("root_column_max_height"), rootColumnMaxHeight)
                || !intEquals(config.get("root_placement_attempts"), rootPlacementAttempts)
                || !intEquals(config.get("hanging_root_radius"), hangingRootRadius)
                || !intEquals(config.get("hanging_roots_vertical_span"), hangingRootsVerticalSpan)
                || !intEquals(config.get("hanging_root_placement_attempts"), hangingRootPlacementAttempts)
                || !intEquals(config.get("required_vertical_space_for_tree"), requiredVerticalSpace)
                || !intEquals(config.get("allowed_vertical_water_for_tree"), allowedVerticalWater))
            return false;
        String replaceable = stringOrNull(config.get("root_replaceable"));
        if (replaceable == null || !replaceable.endsWith("azalea_root_replaceable") || !replaceable.startsWith("#"))
            return false;
        JsonElement position = config.get("allowed_tree_position");
        if (position == null || !position.isJsonObject())
            return false;
        String positionType = stringOrNull(position.getAsJsonObject().get("type"));
        return positionType != null && positionType.endsWith("all_of");
    }

    // The nested tree serializes as a placed-feature wrapper whose feature key is either the inline
    // configured-tree object (modern flat and legacy config-wrapped) or a nested structure carrying it;
    // validate exact trunk/foliage registry identities wherever the tree object appears inside it.
    private static boolean validNestedTree(@Nullable JsonElement feature, Workspace workspace,
            MItemBlock trunkBlock, MItemBlock foliageBlock) {
        if (feature == null || !feature.isJsonObject())
            return false;
        String serialized = feature.toString();
        String expectedTrunk = expectedRegistryIdLoose(workspace, trunkBlock.getUnmappedValue());
        String expectedFoliage = expectedRegistryIdLoose(workspace, foliageBlock.getUnmappedValue());
        if (expectedTrunk == null || expectedFoliage == null)
            return false;
        // Blocks.DIRT resolves to the grouped "Any Dirt" entry that cannot serialize as a blockstate, so a
        // correct nested tree always carries the concrete minecraft:dirt below-trunk state (Blocks.DIRT#0).
        return serialized.contains(expectedTrunk) && serialized.contains(expectedFoliage)
                && serialized.contains("minecraft:dirt\"");
    }

    @Nullable private static String expectedRegistryIdLoose(Workspace workspace, String unmapped) {
        String resolved = expectedRegistryId(workspace, unmapped);
        return resolved == null ? null : normalizeRegistryId(resolved);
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
