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
 * Canonical schema-driven disk feature creation helper exposed through MCreator's built-in MCP.
 */
final class BridgeDiskFeature {

    private BridgeDiskFeature() {
    }

    static Map<String, Object> createDiskFeature(MCreator mcreator, CreateDiskFeatureTool.Args input)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        MItemBlock diskBlock = BridgeDimension.requiredBlock(workspace, input.diskBlock, "Blocks.CLAY", "diskBlock");
        List<String> targetInputs = input.targetBlocks;
        if (targetInputs == null || targetInputs.isEmpty())
            targetInputs = List.of("minecraft:dirt");
        if (targetInputs.size() > 16)
            throw new IllegalArgumentException("targetBlocks must contain at most 16 blocks");
        List<MItemBlock> targets = new ArrayList<>();
        for (int i = 0; i < targetInputs.size(); i++) {
            MItemBlock target = BridgeDimension.requiredBlock(workspace, targetInputs.get(i), null,
                    "targetBlocks[" + i + "]");
            String unmapped = target.getUnmappedValue();
            boolean duplicate = false;
            for (MItemBlock existing : targets)
                if (existing.getUnmappedValue().equalsIgnoreCase(unmapped))
                    duplicate = true;
            if (duplicate)
                throw new IllegalArgumentException("targetBlocks contains duplicate block reference: " + targetInputs.get(i));
            targets.add(target);
        }
        MItemBlock underside = null;
        if (input.undersideBlock != null && !input.undersideBlock.isBlank())
            underside = BridgeDimension.requiredBlock(workspace, input.undersideBlock, null, "undersideBlock");

        int radiusMin = validateInt("radiusMin", input.radiusMin, 2, 0, 8);
        int radiusMax = validateInt("radiusMax", input.radiusMax, 3, 0, 8);
        if (radiusMax < radiusMin)
            throw new IllegalArgumentException("radiusMax must not be smaller than radiusMin");
        int halfHeight = validateInt("halfHeight", input.halfHeight, 1, 0, 4);
        int count = validateInt("countPerChunk", input.countPerChunk, 1, 1, 16);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "UNDERGROUND_DECORATION" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = diskFeatureXml(diskBlock.getUnmappedValue(), targets, underside, radiusMin, radiusMax,
                halfHeight, count);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateDiskFeatureOutputs(modElement, previewFiles, workspace, diskBlock, targets, underside, radiusMin,
                radiusMax, halfHeight, count);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("diskBlock", diskBlock.getUnmappedValue());
        List<String> targetNames = new ArrayList<>();
        for (MItemBlock target : targets)
            targetNames.add(target.getUnmappedValue());
        extra.put("targetBlocks", targetNames);
        extra.put("undersideBlock", underside == null ? null : underside.getUnmappedValue());
        extra.put("radiusMin", radiusMin);
        extra.put("radiusMax", radiusMax);
        extra.put("halfHeight", halfHeight);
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

    private static String diskFeatureXml(String diskBlock, List<MItemBlock> targets, @Nullable MItemBlock underside,
            int radiusMin, int radiusMax, int halfHeight, int count) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_disk\">");
        xml.append("<mutation inputs=\"").append(underside == null ? 0 : 1).append("\"/>");
        xml.append("<field name=\"half_height\">").append(halfHeight).append("</field>");
        xml.append("<value name=\"target\"><block type=\"block_predicate_matching_blocks\">");
        xml.append("<field name=\"x\">0</field><field name=\"y\">0</field><field name=\"z\">0</field>");
        xml.append("<value name=\"blockSet\"><block type=\"block_holderset_list\">");
        xml.append("<mutation inputs=\"").append(targets.size()).append("\"/>");
        for (int i = 0; i < targets.size(); i++)
            xml.append("<field name=\"block").append(i).append("\">")
                    .append(xmlEscape(targets.get(i).getUnmappedValue())).append("</field>");
        xml.append("</block></value>");
        xml.append("</block></value>");
        xml.append("<value name=\"radius\"><block type=\"int_provider_uniform\">");
        xml.append("<field name=\"min\">").append(radiusMin).append("</field>");
        xml.append("<field name=\"max\">").append(radiusMax).append("</field>");
        xml.append("</block></value>");
        appendBlockStateInput(xml, "fallback", diskBlock);
        if (underside != null) {
            xml.append("<value name=\"rule0\"><block type=\"disk_rule\">");
            xml.append("<value name=\"if_true\"><block type=\"block_predicate_matching_blocks\">");
            xml.append("<field name=\"x\">0</field><field name=\"y\">-1</field><field name=\"z\">0</field>");
            xml.append("<value name=\"blockSet\"><block type=\"block_holderset_list\">");
            xml.append("<mutation inputs=\"1\"/>");
            xml.append("<field name=\"block0\">Blocks.AIR</field>");
            xml.append("</block></value>");
            xml.append("</block></value>");
            appendBlockStateInput(xml, "then", underside.getUnmappedValue());
            xml.append("</block></value>");
        }
        xml.append("</block></value>");
        xml.append("<next><block type=\"placement_count\">");
        xml.append("<value name=\"count\"><block type=\"int_provider_constant\"><field name=\"value\">")
                .append(count).append("</field></block></value>");
        xml.append("<next><block type=\"placement_in_square\">");
        // Vanilla clay/gravel/sand/grass disks all place on HEIGHTMAP_TOP_SOLID (OCEAN_FLOOR_WG),
        // which ignores water and resolves the riverbed/seabed; WORLD_SURFACE_WG would stop at the
        // water surface, where target blocks such as dirt are never present, so underwater disks
        // would never generate.
        xml.append("<next><block type=\"placement_heightmap\"><field name=\"heightmap\">OCEAN_FLOOR_WG</field>");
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
            throw new IllegalArgumentException("Disk feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateDiskFeatureOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            Workspace workspace, MItemBlock diskBlock, List<MItemBlock> targets, @Nullable MItemBlock underside,
            int radiusMin, int radiusMax, int halfHeight, int count) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject diskConfig = null;
        String placedOutput = null;
        String diskConfigOutput = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String output = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && isConfiguredFeaturePath(path)) {
                configured = true;
                try {
                    diskConfig = JsonParser.parseString(output).getAsJsonObject();
                    diskConfigOutput = output;
                } catch (Exception ignored) {
                    diskConfig = null;
                    diskConfigOutput = output;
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
            throw new IllegalArgumentException("The active generator does not emit complete canonical disk "
                    + "configured-feature, top-solid-heightmap placed-feature, and biome-filter output (configured="
                    + configured + ", placed=" + placed + ", valid=" + completePlacement + "): " + abbreviate(placedOutput));
        if (!validDiskConfig(diskConfig, workspace, diskBlock, targets, underside, radiusMin, radiusMax, halfHeight))
            throw new IllegalArgumentException("The active generator does not emit valid canonical disk "
                    + "configuration output (failed check: " + diskConfigFailureDetail(diskConfig, workspace, diskBlock,
                    targets, underside, radiusMin, radiusMax, halfHeight) + "): " + abbreviate(diskConfigOutput));
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created disk feature would never generate naturally. Use a Java mod generator with biome-modifier output");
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
                    if (heightmap != null && heightmap.endsWith("OCEAN_FLOOR_WG"))
                        surfaceHeightmap = true;
                }
            }
            return List.of("minecraft:count", "minecraft:in_square", "minecraft:heightmap", "minecraft:biome").equals(types)
                    && countOk && surfaceHeightmap;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean validDiskConfig(@Nullable JsonObject generatedConfig, Workspace workspace,
            MItemBlock diskBlock, List<MItemBlock> targets, @Nullable MItemBlock underside, int radiusMin,
            int radiusMax, int halfHeight) {
        if (generatedConfig == null || !generatedConfig.has("type") || !generatedConfig.get("type").isJsonPrimitive()
                || !"minecraft:disk".equals(generatedConfig.get("type").getAsString()))
            return false;
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;

        JsonElement stateProvider = firstPresent(config, "state_provider", "state");
        if (!validStateProvider(stateProvider, workspace, diskBlock, underside))
            return false;
        if (!validTargetPredicate(firstPresent(config, "target"), workspace, targets))
            return false;
        if (!validRadius(firstPresent(config, "radius"), radiusMin, radiusMax))
            return false;
        JsonElement halfHeightElement = firstPresent(config, "half_height", "halfHeight");
        return halfHeightElement != null && halfHeightElement.isJsonPrimitive()
                && halfHeightElement.getAsInt() == halfHeight;
    }

    static String diskConfigFailureDetail(@Nullable JsonObject generatedConfig, Workspace workspace,
            MItemBlock diskBlock, List<MItemBlock> targets, @Nullable MItemBlock underside, int radiusMin,
            int radiusMax, int halfHeight) {
        if (generatedConfig == null)
            return "config-unparseable";
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        if (!validStateProvider(firstPresent(config, "state_provider", "state"), workspace, diskBlock, underside))
            return "state_provider";
        if (!validTargetPredicate(firstPresent(config, "target"), workspace, targets))
            return "target";
        if (!validRadius(firstPresent(config, "radius"), radiusMin, radiusMax))
            return "radius";
        JsonElement halfHeightElement = firstPresent(config, "half_height", "halfHeight");
        if (halfHeightElement == null || !halfHeightElement.isJsonPrimitive()
                || halfHeightElement.getAsInt() != halfHeight)
            return "half_height";
        return "type";
    }

    private static boolean validStateProvider(@Nullable JsonElement provider, Workspace workspace,
            MItemBlock diskBlock, @Nullable MItemBlock underside) {
        if (provider == null)
            return false;
        // Legacy or simplified serializers may emit a plain single-block provider for uniform disks.
        if (!provider.isJsonObject() || !provider.getAsJsonObject().has("rules")) {
            if (underside != null)
                return false; // an underside rule can never collapse to a plain provider
            return validBlockStateProvider(provider, diskBlock, workspace);
        }
        JsonObject object = provider.getAsJsonObject();
        String type = stringOrNull(object.get("type"));
        if (type != null && !type.endsWith("rule_based"))
            return false;
        JsonElement fallback = firstPresent(object, "fallback");
        if (!validBlockStateProvider(fallback, diskBlock, workspace))
            return false;
        JsonElement rules = firstPresent(object, "rules");
        if (rules == null || !rules.isJsonArray())
            return false;
        if (underside == null)
            return rules.getAsJsonArray().isEmpty();
        if (rules.getAsJsonArray().size() != 1)
            return false;
        JsonObject rule = rules.getAsJsonArray().get(0).isJsonObject()
                ? rules.getAsJsonArray().get(0).getAsJsonObject() : null;
        if (rule == null)
            return false;
        JsonElement thenProvider = firstPresent(rule, "then", "state_provider", "then_state_provider");
        if (!validBlockStateProvider(thenProvider, underside, workspace))
            return false;
        JsonElement ifTrue = firstPresent(rule, "if_true", "predicate");
        return ifTrue != null && ifTrue.isJsonObject();
    }

    private static boolean validTargetPredicate(@Nullable JsonElement predicate, Workspace workspace,
            List<MItemBlock> targets) {
        if (predicate == null || !predicate.isJsonObject())
            return false;
        // Resolve every requested target block to its exact registry identity and require each to appear in
        // the generated predicate's block list; fail closed when any identity is unresolvable.
        List<String> expectedIds = new ArrayList<>();
        for (MItemBlock target : targets) {
            String normalized = normalizeRegistryId(expectedRegistryId(workspace, target.getUnmappedValue()));
            if (normalized == null) {
                return false;
            }
            expectedIds.add(normalized);
        }
        String serialized = predicate.toString().toLowerCase(Locale.ROOT);
        for (String expected : expectedIds) {
            String path = expected.contains(":") ? expected.substring(expected.indexOf(':') + 1) : expected;
            boolean found = serialized.contains(expected) || serialized.contains("\"" + path + "\"")
                    || serialized.contains("\"" + expected + "\"");
            if (!found)
                return false;
        }
        return true;
    }

    private static boolean validRadius(@Nullable JsonElement radius, int radiusMin, int radiusMax) {
        if (radius == null)
            return false;
        if (radius.isJsonPrimitive() && radius.getAsJsonPrimitive().isNumber())
            return radiusMin == radiusMax && radius.getAsInt() == radiusMin;
        if (!radius.isJsonObject())
            return false;
        JsonObject object = radius.getAsJsonObject();
        JsonElement min = firstPresent(object, "min_inclusive", "min", "value");
        JsonElement max = firstPresent(object, "max_inclusive", "max");
        if (min == null || max == null) {
            // Constant provider serialized as a single value field.
            return radiusMin == radiusMax && min != null && min.getAsInt() == radiusMin;
        }
        return min.getAsInt() == radiusMin && max.getAsInt() == radiusMax;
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
