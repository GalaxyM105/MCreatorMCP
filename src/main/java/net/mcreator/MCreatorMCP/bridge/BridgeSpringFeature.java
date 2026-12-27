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
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.ElementUtil;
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
 * Canonical schema-driven spring feature creation helper exposed through MCreator's built-in MCP.
 * Springs place fluid source blocks inside valid terrain blocks; the canonical
 * placement replicates the vanilla overworld spring shape (count, in-square,
 * biased-to-bottom height range, biome filter).
 */
final class BridgeSpringFeature {

    private static final List<String> DEFAULT_VALID_BLOCKS = List.of(
            "Blocks.STONE#0", "Blocks.STONE#1", "Blocks.STONE#3", "Blocks.STONE#5",
            "Blocks.DEEPSLATE", "Blocks.TUFF", "Blocks.CALCITE", "Blocks.DIRT#0");

    private BridgeSpringFeature() {
    }

    static Map<String, Object> createSpringFeature(MCreator mcreator, CreateSpringFeatureTool.Args input) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        String fluid = validateFluid(workspace, input.fluid);
        ValidBlockSet validBlockSet = validateValidBlocks(workspace, input.validBlocks);
        List<MItemBlock> validBlocks = validBlockSet.blocks;
        boolean requiresBlockBelow = input.requiresBlockBelow == null || input.requiresBlockBelow;
        int rockCount = validateInt("rockCount", input.rockCount, 4, 0, 5);
        int holeCount = validateInt("holeCount", input.holeCount, 1, 0, 5);
        if (rockCount + holeCount > 5)
            throw new IllegalArgumentException("rockCount + holeCount must not exceed 5; the spring checks exactly five"
                    + " neighbor positions and " + rockCount + " rock + " + holeCount + " holes can never occur together");
        if (requiresBlockBelow && rockCount == 0)
            throw new IllegalArgumentException("rockCount must be at least 1 when requiresBlockBelow is true;"
                    + " the required valid block below the fluid always counts as one rock neighbor");
        if (requiresBlockBelow && holeCount > 4)
            throw new IllegalArgumentException("holeCount must not exceed 4 when requiresBlockBelow is true;"
                    + " the required valid block below the fluid cannot be empty");
        int count = validateInt("count", input.count, 20, 1, 256);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "FLUID_SPRINGS" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = springFeatureXml(fluid, validBlocks, requiresBlockBelow, rockCount, holeCount, count);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateSpringFeatureOutputs(modElement, previewFiles, fluid, validBlockSet, requiresBlockBelow, rockCount, holeCount, count);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("fluid", fluid);
        extra.put("validBlockCount", validBlocks.size());
        extra.put("requiresBlockBelow", requiresBlockBelow);
        extra.put("rockCount", rockCount);
        extra.put("holeCount", holeCount);
        extra.put("count", count);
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

    private static String validateFluid(Workspace workspace, @Nullable String input) {
        String raw = input == null || input.isBlank() ? "LAVA" : input.trim();
        if ("WATER".equalsIgnoreCase(raw) || "LAVA".equalsIgnoreCase(raw))
            return raw.toUpperCase(Locale.ROOT);
        if (raw.regionMatches(true, 0, "CUSTOM:", 0, "CUSTOM:".length())) {
            String name = raw.substring("CUSTOM:".length());
            for (DataListEntry entry : ElementUtil.loadAllFluids(workspace)) {
                if (entry.getName().equalsIgnoreCase("CUSTOM:" + name)) {
                    ModElement element = workspace.getModElementByName(entry.getName().substring("CUSTOM:".length()));
                    if (element != null && element.getType() == ModElementType.FLUID)
                        return entry.getName();
                }
            }
            throw new IllegalArgumentException("fluid references unknown custom fluid element: " + input);
        }
        if (raw.contains(":")) {
            String namespace = raw.substring(0, raw.indexOf(':'));
            String path = raw.substring(raw.indexOf(':') + 1);
            if ("minecraft".equalsIgnoreCase(namespace) && ("water".equalsIgnoreCase(path) || "lava".equalsIgnoreCase(path)))
                return path.toUpperCase(Locale.ROOT);
            String modid = workspace.getWorkspaceSettings().getModID();
            if (!modid.equalsIgnoreCase(namespace))
                throw new IllegalArgumentException("fluid references external namespace " + namespace
                        + " that does not match the workspace mod id " + modid + ": " + input);
            // Accept namespaced custom registry references only when they map to a real fluid element.
            for (DataListEntry entry : ElementUtil.loadAllFluids(workspace)) {
                if (!entry.getName().startsWith("CUSTOM:"))
                    continue;
                String elementName = entry.getName().substring("CUSTOM:".length());
                ModElement element = workspace.getModElementByName(elementName);
                if (element == null)
                    continue;
                if (element.getRegistryName().equals(path) || element.getName().equalsIgnoreCase(path))
                    return entry.getName();
            }
            throw new IllegalArgumentException("fluid references unknown custom fluid element: " + input);
        }
        // Vanilla flowing variants are never valid source states for worldgen springs.
        throw new IllegalArgumentException("fluid must be WATER, LAVA, or a custom fluid element reference: " + input);
    }

    private static final class ValidBlockSet {
        final List<MItemBlock> blocks;
        final List<String> registryIds;

        ValidBlockSet(List<MItemBlock> blocks, List<String> registryIds) {
            this.blocks = blocks;
            this.registryIds = registryIds;
        }
    }

    private static ValidBlockSet validateValidBlocks(Workspace workspace, @Nullable List<String> values) {
        List<String> references = values == null || values.isEmpty() ? DEFAULT_VALID_BLOCKS : values;
        if (references.size() > 32)
            throw new IllegalArgumentException("validBlocks must contain at most 32 entries");
        List<MItemBlock> blocks = new ArrayList<>();
        List<String> registryIds = new ArrayList<>();
        for (int i = 0; i < references.size(); i++) {
            String value = references.get(i);
            if (value == null || value.isBlank())
                throw new IllegalArgumentException("validBlocks[" + i + "] must reference a block");
            MItemBlock block = BridgeDimension.requiredBlock(workspace, value, null, "validBlocks[" + i + "]");
            String unmapped = block.getUnmappedValue() == null ? "" : block.getUnmappedValue();
            if ("Blocks.WATER".equalsIgnoreCase(unmapped) || "Blocks.LAVA".equalsIgnoreCase(unmapped)
                    || unmapped.regionMatches(true, 0, "CUSTOM:", 0, "CUSTOM:".length()) && isFluidElement(workspace, unmapped))
                throw new IllegalArgumentException("validBlocks[" + i + "] must be a solid non-fluid block: " + value);
            blocks.add(block);
            registryIds.add(expectedRegistryId(workspace, unmapped));
        }
        return new ValidBlockSet(blocks, registryIds);
    }

    // Resolves a datalist block reference to the registry identifier the generator emits, so
    // generated-output validation compares exact identities rather than unresolvable raw keys.
    @Nullable private static String expectedRegistryId(Workspace workspace, String unmapped) {
        if (unmapped.regionMatches(true, 0, "CUSTOM:", 0, "CUSTOM:".length())) {
            ModElement element = workspace.getModElementByName(unmapped.substring("CUSTOM:".length()));
            if (element != null)
                return workspace.getWorkspaceSettings().getModID() + ":" + element.getRegistryName();
            return null;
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

    private static boolean isFluidElement(Workspace workspace, String unmapped) {
        for (ModElement element : workspace.getModElements())
            if (element.getType() == ModElementType.FLUID && unmapped.equalsIgnoreCase("CUSTOM:" + element.getName()))
                return true;
        return false;
    }

    private static String springFeatureXml(String fluid, List<MItemBlock> validBlocks, boolean requiresBlockBelow,
            int rockCount, int holeCount, int count) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_spring\">");
        xml.append("<field name=\"state\">").append(xmlEscape(fluid)).append("</field>");
        xml.append("<field name=\"requires_block_below\">").append(requiresBlockBelow ? "TRUE" : "FALSE").append("</field>");
        xml.append("<field name=\"rock_count\">").append(rockCount).append("</field>");
        xml.append("<field name=\"hole_count\">").append(holeCount).append("</field>");
        xml.append("<value name=\"valid_blocks\"><block type=\"block_holderset_list\">");
        xml.append("<mutation inputs=\"").append(validBlocks.size()).append("\"/>");
        for (int i = 0; i < validBlocks.size(); i++)
            xml.append("<field name=\"block").append(i).append("\">")
                    .append(xmlEscape(validBlocks.get(i).getUnmappedValue())).append("</field>");
        xml.append("</block></value>");
        xml.append("</block></value>");
        xml.append("<next><block type=\"placement_count\">");
        xml.append("<value name=\"count\"><block type=\"int_provider_constant\"><field name=\"value\">")
                .append(count).append("</field></block></value>");
        xml.append("<next><block type=\"placement_in_square\">");
        xml.append("<next><block type=\"placement_height_range\">");
        xml.append("<value name=\"height\"><block type=\"height_provider_very_biased_to_bottom\"><field name=\"inner\">8</field>");
        xml.append("<value name=\"min\"><block type=\"vertical_anchor_above_bottom\"><field name=\"value\">0</field></block></value>");
        xml.append("<value name=\"max\"><block type=\"vertical_anchor_below_top\"><field name=\"value\">8</field></block></value>");
        xml.append("</block></value>");
        xml.append("<next><block type=\"placement_biome_filter\"></block></next>");
        xml.append("</block></next></block></next></block></next>");
        xml.append("</block></xml>");
        return xml.toString();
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
            throw new IllegalArgumentException("Spring feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateSpringFeatureOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            String fluid, ValidBlockSet validBlockSet, boolean requiresBlockBelow, int rockCount, int holeCount, int count) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject springConfig = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String contents = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && isConfiguredFeaturePath(path)) {
                configured = true;
                try {
                    springConfig = JsonParser.parseString(contents).getAsJsonObject();
                } catch (Exception ignored) {
                    springConfig = null;
                }
            }
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && path.contains("/placed_feature/")) {
                placed = true;
                completePlacement = validPlacedFeature(contents, count, workspaceFeatureId(modElement));
            }
            if ((path.contains("/biome_modifier/") || path.contains("/worldgen/biome/"))
                    && BridgeBlockFeature.referencesGeneratedFeature(contents, modElement.getRegistryName()))
                biomeAttachment = true;
        }
        if (!configured || !placed || !completePlacement)
            throw new IllegalArgumentException("The active generator does not emit complete canonical spring configured-feature, "
                    + "count/square/height-range placed-feature, and biome-filter output");
        if (!validSpringConfig(springConfig, fluid, validBlockSet, requiresBlockBelow, rockCount, holeCount))
            throw new IllegalArgumentException("The active generator does not emit valid canonical spring configuration output: "
                    + (springConfig == null ? "<unparseable>" : springConfig.toString().substring(0, Math.min(900, springConfig.toString().length()))));
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created spring feature would never generate naturally. Use a Java mod generator with biome-modifier output");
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
            if (placement.size() != 4)
                return false;
            List<String> types = new ArrayList<>();
            boolean countOk = false;
            boolean heightRange = false;
            for (JsonElement element : placement) {
                if (!element.isJsonObject())
                    return false;
                JsonObject object = element.getAsJsonObject();
                String type = typeOf(object);
                types.add(type);
                if ("minecraft:count".equals(type)) {
                    JsonElement countElement = object.get("count");
                    if (countElement != null && countElement.isJsonPrimitive()
                            && countElement.getAsJsonPrimitive().isNumber()
                            && countElement.getAsInt() == count)
                        countOk = true;
                    if (countElement != null && countElement.isJsonObject()
                            && countElement.getAsJsonObject().has("value")
                            && countElement.getAsJsonObject().get("value").getAsInt() == count)
                        countOk = true;
                }
                if ("minecraft:height_range".equals(type) && object.has("height"))
                    heightRange = true;
            }
            return List.of("minecraft:count", "minecraft:in_square", "minecraft:height_range",
                    "minecraft:biome").equals(types) && countOk && heightRange;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean validSpringConfig(@Nullable JsonObject generatedConfig, String fluid,
            ValidBlockSet validBlockSet, boolean requiresBlockBelow, int rockCount, int holeCount) {
        return springConfigInvalidReason(generatedConfig, fluid, validBlockSet, requiresBlockBelow, rockCount, holeCount) == null;
    }

    @Nullable private static String springConfigInvalidReason(@Nullable JsonObject generatedConfig, String fluid,
            ValidBlockSet validBlockSet, boolean requiresBlockBelow, int rockCount, int holeCount) {
        if (generatedConfig == null || !generatedConfig.has("type") || !generatedConfig.get("type").isJsonPrimitive()
                || !"minecraft:spring_feature".equals(generatedConfig.get("type").getAsString()))
            return "type";
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        if (!validFluidState(config.get("state"), fluid))
            return "state=" + config.get("state") + " fluid=" + fluid;
        // Modern codecs omit default-valued fields entirely: a missing key means
        // the vanilla default (4/1/true), so compare effective values rather than
        // requiring key presence.
        if (config.has("rock_count") ? config.get("rock_count").getAsInt() != rockCount : rockCount != 4)
            return "rock_count";
        if (config.has("hole_count") ? config.get("hole_count").getAsInt() != holeCount : holeCount != 1)
            return "hole_count";
        if (config.has("requires_block_below")) {
            JsonElement below = config.get("requires_block_below");
            if (below.isJsonPrimitive() && below.getAsJsonPrimitive().isBoolean()
                    && below.getAsBoolean() != requiresBlockBelow)
                return "requires_block_below mismatch";
            if (below.isJsonPrimitive() && below.getAsJsonPrimitive().isString()
                    && !Boolean.toString(requiresBlockBelow).equalsIgnoreCase(below.getAsString()))
                return "requires_block_below string mismatch";
        } else if (!requiresBlockBelow) {
            return "requires_block_below absent but false requested";
        }
        return validBlocksReference(config.get("valid_blocks"), validBlockSet.registryIds) ? null
                : "valid_blocks=" + config.get("valid_blocks");
    }

    private static boolean validFluidState(@Nullable JsonElement state, String fluid) {
        if (state == null || !state.isJsonObject())
            return false;
        String name = null;
        JsonObject object = state.getAsJsonObject();
        if (object.has("Name") && object.get("Name").isJsonPrimitive())
            name = object.get("Name").getAsString();
        else if (object.has("name") && object.get("name").isJsonPrimitive())
            name = object.get("name").getAsString();
        else if (object.has("id") && object.get("id").isJsonPrimitive())
            name = object.get("id").getAsString();
        if (name == null)
            return false;
        String expected = "WATER".equals(fluid) ? "minecraft:water" : "LAVA".equals(fluid) ? "minecraft:lava" : null;
        if (expected != null)
            return expected.equalsIgnoreCase(name);
        // Custom fluids serialize with the mod namespace; just require a non-vanilla namespaced id here.
        return name.contains(":") && !name.startsWith("minecraft:");
    }

    // Exact ordered comparison: every generated valid_blocks entry must match the registry
    // identifier derived from the corresponding input reference through generator mappings.
    private static boolean validBlocksReference(@Nullable JsonElement validBlocks, List<String> expectedIds) {
        if (validBlocks == null)
            return false;
        if (validBlocks.isJsonPrimitive() && validBlocks.getAsJsonPrimitive().isString()) {
            String value = validBlocks.getAsString();
            if (value.startsWith("#"))
                return true; // holderset tag-reference form
            // Single-entry holder sets serialize as one bare block identifier rather than an array.
            return expectedIds.size() == 1 && expectedIds.get(0) != null && registryIdsEqual(value, expectedIds.get(0));
        }
        if (!validBlocks.isJsonArray())
            return false;
        JsonArray array = validBlocks.getAsJsonArray();
        if (array.size() != expectedIds.size())
            return false;
        for (int i = 0; i < array.size(); i++) {
            JsonElement entry = array.get(i);
            String id = null;
            if (entry.isJsonPrimitive())
                id = entry.getAsString();
            else if (entry.isJsonObject() && entry.getAsJsonObject().has("Name"))
                id = entry.getAsJsonObject().get("Name").getAsString();
            else if (entry.isJsonObject() && entry.getAsJsonObject().has("id"))
                id = entry.getAsJsonObject().get("id").getAsString();
            String expected = expectedIds.get(i);
            if (id == null || expected == null || !registryIdsEqual(id, expected))
                return false;
        }
        return true;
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
