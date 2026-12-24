package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.GenerationStep;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.types.Feature;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorGradleCache;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.TagType;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.TagElement;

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
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Canonical schema-driven ore-feature creation helper exposed through MCreator's built-in MCP.
 */
final class BridgeOreFeature {

    private static final Set<String> HEIGHT_DISTRIBUTIONS = Set.of("uniform", "triangular");

    private BridgeOreFeature() {
    }

    static Map<String, Object> createOreFeature(MCreator mcreator, CreateOreFeatureTool.Args input) throws Exception {
        return createOreFeature(mcreator, input, new ArrayList<>());
    }

    static Map<String, Object> createOreFeature(MCreator mcreator, CreateOreFeatureTool.Args input,
            List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        MItemBlock oreBlock = BridgeDimension.requiredBlock(workspace, input.oreBlock, "Blocks.IRON_ORE", "oreBlock");
        String targetTag = normalizeTargetTag(workspace, input.targetTag, "targetTag");
        int veinSize = validateInt("veinSize", input.veinSize, 9, 1, 64);
        double discardChance = validateDouble("discardChanceOnAirExposure", input.discardChanceOnAirExposure, 0.0, 0.0, 1.0);
        int count = validateInt("countPerChunk", input.countPerChunk, 10, 1, 64);
        int minY = validateInt("minY", input.minY, 0, -2032, 2031);
        int maxY = validateInt("maxY", input.maxY, 64, -2032, 2031);
        if (minY > maxY)
            throw new IllegalArgumentException("minY must be less than or equal to maxY");
        String distribution = validateChoice("heightDistribution", input.heightDistribution, "uniform",
                HEIGHT_DISTRIBUTIONS);
        String generationStep = normalizeGenerationStep(workspace, input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = oreFeatureXml(oreBlock.getUnmappedValue(), targetTag, veinSize, discardChance, count,
                minY, maxY, distribution);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateOreFeatureOutputs(modElement, previewFiles);
        validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("oreBlock", oreBlock.getUnmappedValue());
        extra.put("targetTag", targetTag);
        extra.put("veinSize", veinSize);
        extra.put("discardChanceOnAirExposure", discardChance);
        extra.put("countPerChunk", count);
        extra.put("minY", minY);
        extra.put("maxY", maxY);
        extra.put("heightDistribution", distribution);
        extra.put("generationStep", generationStep);
        extra.put("restrictionBiomeCount", feature.restrictionBiomes.size());
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, previewFiles));

        try {
            Map<String, Object> result = BridgeElementCreation.storeNewElement(mcreator, modElement, feature, extra,
                    createdElements);
            verifyGeneratedOutputs(previewFiles);
            return result;
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            throw new IllegalStateException("Ore feature creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }
    }

    static void validateOreGeneratorSupport(MCreator mcreator) {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");
        ModElement probeElement = new ModElement(workspace, "OreGeneratorSupportProbe", ModElementType.FEATURE);
        Feature probe = new Feature(probeElement);
        probe.generationStep = new GenerationStep(workspace, "UNDERGROUND_ORES");
        probe.restrictionBiomes = new ArrayList<>();
        probe.skipPlacement = false;
        probe.generateCondition = null;
        probe.featurexml = oreFeatureXml("Blocks.IRON_ORE", "stone_ore_replaceables", 9, 0.0, 10, 0, 64,
                "uniform");
        validateOreFeatureOutputs(probeElement, dryRunFeatureGeneration(mcreator, probe));
    }

    private static String oreFeatureXml(String oreBlock, String targetTag, int veinSize, double discardChance,
            int count, int minY, int maxY, String distribution) {
        String oreBlockXml = xmlEscape(oreBlock);
        String targetTagXml = xmlEscape(targetTag);
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_ore\">");
        xml.append("<mutation inputs=\"1\"/>");
        xml.append("<field name=\"size\">").append(veinSize).append("</field>");
        xml.append("<field name=\"discardOnAirChance\">").append(formatDouble(discardChance)).append("</field>");
        xml.append("<value name=\"target0\"><block type=\"ore_target\">");
        xml.append("<value name=\"target\"><block type=\"rule_test_tag_match\"><field name=\"tag\">")
                .append(targetTagXml).append("</field></block></value>");
        xml.append("<value name=\"state\"><block type=\"blockstate_selector\"><mutation inputs=\"0\"/><field name=\"block\">")
                .append(oreBlockXml).append("</field></block></value>");
        xml.append("</block></value>");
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

    private static String normalizeTargetTag(Workspace workspace, @Nullable String input, String field) {
        String raw = input == null || input.isBlank() ? "stone_ore_replaceables" : input.trim();
        if (raw.startsWith("#") || raw.startsWith("TAG:"))
            throw new IllegalArgumentException(field + " must be a block tag path without '#' or TAG: prefix: " + raw);
        if (!raw.matches("[a-z0-9_.-]+(?::[a-z0-9_./-]+)?"))
            throw new IllegalArgumentException(field + " must use lowercase resource-location characters: " + raw);
        String namespace = "minecraft";
        String path = raw;
        int separator = raw.indexOf(':');
        if (separator >= 0) {
            namespace = raw.substring(0, separator);
            path = raw.substring(separator + 1);
        }
        String modId = workspace.getWorkspaceSettings().getModID();
        if ("mod".equals(namespace))
            namespace = modId;
        if (!"minecraft".equals(namespace) && !modId.equals(namespace))
            throw new IllegalArgumentException(field + " does not support external tag namespaces: " + raw);
        if (modId.equals(namespace)) {
            TagElement modAliasTag = new TagElement(TagType.BLOCKS, "mod:" + path);
            TagElement explicitNamespaceTag = new TagElement(TagType.BLOCKS, modId + ":" + path);
            if (!workspace.getTagElements().containsKey(modAliasTag)
                    && !workspace.getTagElements().containsKey(explicitNamespaceTag))
                throw new IllegalArgumentException(field + " references missing workspace block tag: " + raw);
        } else {
            validateVanillaBlockTag(workspace, path, raw, field);
        }
        return "minecraft".equals(namespace) ? path : namespace + ":" + path;
    }

    private static void validateVanillaBlockTag(Workspace workspace, String path, String raw, String field) {
        Set<String> vanillaBlockTags = loadVanillaBlockTags(workspace);
        if (vanillaBlockTags == null)
            throw new IllegalArgumentException(field + " cannot be validated because the active generator's Minecraft resources "
                    + "are unavailable; complete workspace setup or a workspace build first");
        if (!vanillaBlockTags.contains(path))
            throw new IllegalArgumentException(field + " references missing vanilla block tag: " + raw);
    }

    @Nullable private static Set<String> loadVanillaBlockTags(Workspace workspace) {
        try {
            String gradleHome = null;
            if (workspace.getGenerator().getProjectJarManager() != null) {
                for (GeneratorGradleCache.ClasspathEntry entry : workspace.getGenerator().getProjectJarManager().getClasspath()) {
                    String lib = entry.getLib(workspace);
                    if (lib == null)
                        continue;
                    File jar = new File(lib);
                    if (jar.isFile() && jar.getName().matches("minecraft-patched-.*\\.jar")) {
                        Set<String> tags = readVanillaBlockTags(jar);
                        if (tags != null)
                            return tags;
                    }
                    int cacheIndex = lib.replace(File.separatorChar, '/').indexOf("/caches/modules-2/");
                    if (cacheIndex > 0)
                        gradleHome = lib.replace(File.separatorChar, '/').substring(0, cacheIndex);
                }
            }
            if (gradleHome == null)
                gradleHome = System.getProperty("user.home") + "/.mcreator/gradle";
            String minecraftVersion = workspace.getGenerator().getGeneratorMinecraftVersion();
            File artifactsDir = new File(gradleHome + "/caches/neoformruntime/artifacts");
            File clientJar = new File(artifactsDir, "minecraft_" + minecraftVersion + "_client.jar");
            if (!clientJar.isFile() && minecraftVersion.endsWith(".x"))
                clientJar = new File(artifactsDir, "minecraft_"
                        + minecraftVersion.substring(0, minecraftVersion.length() - 2) + "_client.jar");
            if (clientJar.isFile())
                return readVanillaBlockTags(clientJar);
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }

    @Nullable private static Set<String> readVanillaBlockTags(File jar) {
        String prefix = "data/minecraft/tags/block/";
        Set<String> tags = new HashSet<>();
        try (ZipFile zipFile = new ZipFile(jar)) {
            java.util.Enumeration<? extends ZipEntry> entries = zipFile.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (name.startsWith(prefix) && name.endsWith(".json"))
                    tags.add(name.substring(prefix.length(), name.length() - ".json".length()));
            }
        } catch (Exception e) {
            return null;
        }
        return tags.isEmpty() ? null : tags;
    }

    private static String normalizeGenerationStep(Workspace workspace, @Nullable String input) {
        String value = input == null || input.isBlank() ? "UNDERGROUND_ORES" : input.trim()
                .toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        Map<String, ?> generationSteps = DataListLoader.loadDataMap("generationsteps");
        if (generationSteps == null || !generationSteps.containsKey(value))
            throw new IllegalArgumentException("generationStep must be one of "
                    + (generationSteps == null ? "<none>" : String.join(", ", generationSteps.keySet())) + "; got: " + input);
        Object generationStepMappings = workspace.getGenerator().getMappings().getMapping("generationsteps");
        if (!(generationStepMappings instanceof Map<?, ?> mapping))
            throw new IllegalArgumentException("generationStep is not supported by the active generator: " + input);
        Object mapped = mapping.get(value);
        if (mapped == null || mapped.toString().isBlank())
            throw new IllegalArgumentException("generationStep is not supported by the active generator: " + input);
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
            throw new IllegalArgumentException("Ore feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateOreFeatureOutputs(ModElement modElement, List<GeneratorFile> previewFiles) {
        boolean configured = false;
        boolean placed = false;
        boolean oreConfiguration = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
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
            if (contents.contains("\"minecraft:ore\"") && contents.contains("\"targets\"")
                    && contents.contains("discard_chance_on_air_exposure"))
                oreConfiguration = true;
            if ((path.contains("biome_modifier") || path.contains("worldgen/biome"))
                    && contents.contains(modElement.getRegistryName()))
                biomeAttachment = true;
        }
        if (!configured || !placed || !oreConfiguration || !completePlacement)
            throw new IllegalArgumentException("The active generator does not emit complete canonical ore configured-feature, "
                    + "placed-feature, ore-target, count, square, height-range, and biome-filter output");
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created ore would never generate naturally. Use a Java mod generator with biome-modifier output");
    }

    private static void validateGeneratedFeatureOutputs(MCreator mcreator, Workspace workspace,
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

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Generated feature output was not written: " + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Generated feature output differs from canonical generation preview: "
                        + target.getAbsolutePath());
        }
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

    private static List<String> workspaceRelativePaths(Workspace workspace, List<GeneratorFile> files) {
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

    private static double validateDouble(String field, @Nullable Double input, double defaultValue, double min, double max) {
        double value = input == null ? defaultValue : input;
        if (!Double.isFinite(value) || value < min || value > max)
            throw new IllegalArgumentException(field + " must be finite and between " + min + " and " + max + "; got: " + value);
        return value;
    }

    private static String validateChoice(String field, @Nullable String input, String defaultValue, Set<String> valid) {
        String value = input == null || input.isBlank() ? defaultValue : input.trim().toLowerCase(Locale.ROOT);
        if (!valid.contains(value))
            throw new IllegalArgumentException(field + " must be one of " + valid + "; got: " + input);
        return value;
    }

    private static String formatDouble(double value) {
        if (value == Math.rint(value))
            return String.valueOf((long) value);
        return String.valueOf(value);
    }

    private static String xmlEscape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}
