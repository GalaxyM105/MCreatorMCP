package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.BiomeEntry;
import net.mcreator.element.parts.GenerationStep;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.types.Structure;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.minecraft.MCItem;
import net.mcreator.minecraft.RegistryNameFixer;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Canonical schema-driven structure creation helper exposed through MCreator's built-in MCP.
 */
final class BridgeStructure {

    private static final Set<String> PROJECTIONS = Set.of("rigid", "terrain_matching");
    private static final Set<String> TERRAIN_ADAPTATIONS = Set.of("none", "beard_thin", "beard_box", "bury", "encapsulate");
    private static final Set<String> SURFACE_DETECTION_TYPES = Set.of("WORLD_SURFACE_WG", "WORLD_SURFACE",
            "OCEAN_FLOOR_WG", "OCEAN_FLOOR", "MOTION_BLOCKING", "MOTION_BLOCKING_NO_LEAVES");
    private static final Set<String> HEIGHT_PROVIDERS = Set.of("UNIFORM", "BIASED_TO_BOTTOM",
            "VERY_BIASED_TO_BOTTOM", "TRAPEZOID");
    private static final String RESOURCE_NAME_PATTERN = "[a-z0-9_.-]+";
    private static final String RESOURCE_LOCATION_PATTERN = "[a-z0-9_.-]+:[a-z0-9_./-]+";

    private BridgeStructure() {
    }

    static Map<String, Object> createStructure(MCreator mcreator, CreateStructureTool.Args input) throws Exception {
        return createStructure(mcreator, input, null);
    }

    static Map<String, Object> createStructure(MCreator mcreator, CreateStructureTool.Args input,
            @Nullable List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.STRUCTURE))
            throw new IllegalArgumentException("The active generator does not support structure elements");
        File structuresDir = workspace.getFolderManager().getStructuresDir();
        if (structuresDir == null)
            throw new IllegalArgumentException("The active generator does not support workspace structure resources");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.STRUCTURE);
        String structureName = validateStructureResourceName(input.structure == null || input.structure.isBlank()
                ? RegistryNameFixer.fromCamelCase(elementName) : input.structure, "structure");
        String extension = workspace.getGeneratorConfiguration().getStructureExtension();
        StructureFileImport fileImport = prepareStructureFileImport(workspace, structuresDir, structureName, extension,
                input.structureFile, Boolean.TRUE.equals(input.overwriteStructureFile));

        Set<String> availableStructures = new LinkedHashSet<>(workspace.getFolderManager().getStructureList());
        if (fileImport != null)
            availableStructures.add(structureName);
        if (fileImport == null && !availableStructures.contains(structureName))
            throw new IllegalArgumentException("Workspace structure resource not found: " + structureName
                    + "; import it with structureFile or use an existing canonical structure resource");

        ModElement modElement = new ModElement(workspace, elementName, ModElementType.STRUCTURE);
        Structure structure = new Structure(modElement);
        structure.structure = structureName;
        structure.projection = validateChoice("projection", input.projection, "rigid", PROJECTIONS);
        structure.ignoredBlocks = parseIgnoredBlocks(workspace,
                input.ignoredBlocks == null ? List.of("Blocks.STRUCTURE_BLOCK") : input.ignoredBlocks, "ignoredBlocks");
        structure.spacing = validateInt("spacing", input.spacing, 5, 1, 4096);
        structure.separation = validateInt("separation", input.separation, 2, 0, 4096);
        if (structure.separation >= structure.spacing)
            throw new IllegalArgumentException("separation must be smaller than spacing");
        structure.restrictionBiomes = parseBiomes(workspace, input.biomes);
        structure.terrainAdaptation = validateChoice("terrainAdaptation", input.terrainAdaptation, "none", TERRAIN_ADAPTATIONS);
        structure.generationStep = parseGenerationStep(workspace, input.generationStep);
        structure.useStartHeight = Boolean.TRUE.equals(input.useStartHeight);
        structure.surfaceDetectionType = validateChoice("surfaceDetectionType", input.surfaceDetectionType,
                "WORLD_SURFACE_WG", SURFACE_DETECTION_TYPES);
        structure.startHeightProviderType = validateChoice("startHeightProviderType", input.startHeightProviderType,
                "UNIFORM", HEIGHT_PROVIDERS);
        structure.startHeightMin = validateInt("startHeightMin", input.startHeightMin, 0, -64, 320);
        structure.startHeightMax = validateInt("startHeightMax", input.startHeightMax, 128, -64, 320);
        if (structure.useStartHeight && structure.startHeightMin > structure.startHeightMax)
            throw new IllegalArgumentException("startHeightMin must be less than or equal to startHeightMax");
        structure.size = validateInt("size", input.size, 1, 0, 20);
        int maxDistanceLimit = "none".equals(structure.terrainAdaptation) ? 128 : 116;
        structure.maxDistanceFromCenter = validateInt("maxDistanceFromCenter", input.maxDistanceFromCenter, 64, 1,
                maxDistanceLimit);
        structure.jigsawPools = parseJigsawPools(workspace, modElement, input.jigsawPools, availableStructures,
                structure.ignoredBlocks);

        List<GeneratorFile> previewFiles = dryRunStructureGeneration(mcreator, structure);
        validateGeneratedStructureOutputs(mcreator, workspace, previewFiles);

        List<Path> createdDirectories = new ArrayList<>();
        boolean copied = false;
        boolean stored = false;
        byte[] overwrittenBytes = null;
        try {
            if (fileImport != null) {
                overwrittenBytes = copyStructureFile(fileImport, createdDirectories);
                copied = true;
            }
            Map<String, Object> extra = new LinkedHashMap<>();
            extra.put("structure", structureName);
            extra.put("structureFileImported", copied);
            extra.put("structureFileOverwritten", copied && overwrittenBytes != null);
            extra.put("projection", structure.projection);
            extra.put("generationStep", structure.generationStep.getUnmappedValue());
            extra.put("spacing", structure.spacing);
            extra.put("separation", structure.separation);
            extra.put("jigsawPoolCount", structure.jigsawPools.size());
            extra.put("generatedOutputs", workspaceRelativePaths(workspace, previewFiles));
            Map<String, Object> result = BridgeElementCreation.storeNewElement(mcreator, modElement, structure, extra,
                    createdElements);
            stored = true;
            verifyGeneratedOutputs(previewFiles);
            return result;
        } catch (Exception e) {
            if (stored)
                BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, modElement, e);
            if (copied)
                rollbackStructureFile(fileImport, overwrittenBytes, createdDirectories, e);
            throw e;
        }
    }

    private static StructureFileImport prepareStructureFileImport(Workspace workspace, File structuresDir,
            String structureName, String extension, @Nullable String structureFileInput, boolean overwrite) {
        if (structureFileInput == null || structureFileInput.isBlank())
            return null;
        File source = new File(structureFileInput).getAbsoluteFile();
        if (!source.isFile())
            throw new IllegalArgumentException("structureFile not found: " + structureFileInput);
        if (!source.getName().endsWith("." + extension))
            throw new IllegalArgumentException("structureFile must use the active generator structure extension ." + extension
                    + ": " + source.getName());
        try {
            if (source.length() == 0)
                throw new IllegalArgumentException("structureFile must not be empty: " + structureFileInput);
        } catch (SecurityException e) {
            throw new IllegalArgumentException("structureFile is not readable: " + structureFileInput, e);
        }
        File target = new File(structuresDir, structureName + "." + extension);
        try {
            if (source.getCanonicalFile().equals(target.getCanonicalFile()))
                throw new IllegalArgumentException("structureFile already is the target workspace structure resource; omit structureFile");
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not resolve structureFile path: " + e.getMessage(), e);
        }
        if (target.exists() && !overwrite)
            throw new IllegalArgumentException("Workspace structure resource file already exists: " + target.getName()
                    + "; pass overwriteStructureFile=true only when replacement is intended");
        return new StructureFileImport(source, target);
    }

    private static byte[] copyStructureFile(StructureFileImport fileImport, List<Path> createdDirectories) throws IOException {
        byte[] overwrittenBytes = fileImport.target().isFile() ? Files.readAllBytes(fileImport.target().toPath()) : null;
        Path targetParent = fileImport.target().getParentFile().toPath();
        List<Path> missing = new ArrayList<>();
        Path cursor = targetParent;
        while (cursor != null && !Files.exists(cursor)) {
            missing.add(0, cursor);
            cursor = cursor.getParent();
        }
        for (Path directory : missing) {
            Files.createDirectory(directory);
            createdDirectories.add(directory);
        }
        try {
            Files.copy(fileImport.source().toPath(), fileImport.target().toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException copyFailure) {
            try {
                if (overwrittenBytes != null)
                    Files.write(fileImport.target().toPath(), overwrittenBytes);
                else
                    Files.deleteIfExists(fileImport.target().toPath());
            } catch (IOException restoreFailure) {
                copyFailure.addSuppressed(restoreFailure);
            }
            throw copyFailure;
        }
        return overwrittenBytes;
    }

    private static void rollbackStructureFile(StructureFileImport fileImport, @Nullable byte[] overwrittenBytes,
            List<Path> createdDirectories, Exception cause) {
        try {
            if (overwrittenBytes != null)
                Files.write(fileImport.target().toPath(), overwrittenBytes);
            else
                Files.deleteIfExists(fileImport.target().toPath());
            for (int i = createdDirectories.size() - 1; i >= 0; i--) {
                Path directory = createdDirectories.get(i);
                try {
                    if (isDirectoryEmpty(directory))
                        Files.deleteIfExists(directory);
                } catch (IOException cleanupFailure) {
                    cause.addSuppressed(cleanupFailure);
                }
            }
        } catch (IOException rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
    }

    private static boolean isDirectoryEmpty(Path directory) throws IOException {
        try (var stream = Files.list(directory)) {
            return stream.findFirst().isEmpty();
        }
    }

    private static List<BiomeEntry> parseBiomes(Workspace workspace, @Nullable List<String> rawBiomes) {
        if (rawBiomes == null || rawBiomes.isEmpty())
            throw new IllegalArgumentException("biomes must contain at least one biome or exactly one biome tag");
        List<BiomeEntry> result = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        int tagCount = 0;
        for (int i = 0; i < rawBiomes.size(); i++) {
            String raw = rawBiomes.get(i);
            String normalized = normalizeBiomeReference(workspace, raw, "biomes[" + i + "]");
            if (normalized.startsWith("#"))
                tagCount++;
            if (!unique.add(normalized))
                throw new IllegalArgumentException("biomes contains duplicate reference: " + normalized);
            result.add(new BiomeEntry(workspace, normalized));
        }
        if (tagCount > 1 || (tagCount == 1 && result.size() > 1))
            throw new IllegalArgumentException("biomes may contain either individual biomes or exactly one biome tag, not both");
        return result;
    }

    private static String normalizeBiomeReference(Workspace workspace, @Nullable String rawInput, String field) {
        if (rawInput == null || rawInput.isBlank())
            throw new IllegalArgumentException(field + " must not be empty");
        String raw = rawInput.trim();
        if (raw.startsWith("#")) {
            String tag = raw.substring(1);
            if (!tag.contains(":"))
                tag = "minecraft:" + tag;
            if (!tag.matches(RESOURCE_LOCATION_PATTERN))
                throw new IllegalArgumentException(field + " invalid biome tag: " + raw);
            return "#" + tag;
        }

        String candidate = raw;
        if (candidate.startsWith("CUSTOM:")) {
            String customName = candidate.substring("CUSTOM:".length());
            ModElement biome = findBiomeElement(workspace, customName);
            if (biome == null)
                throw new IllegalArgumentException(field + " references missing custom biome element: " + raw);
            return "CUSTOM:" + biome.getName();
        }
        boolean explicitVanillaNamespace = false;
        int separator = candidate.indexOf(':');
        if (separator >= 0) {
            String namespace = candidate.substring(0, separator);
            String path = candidate.substring(separator + 1);
            if ("custom".equalsIgnoreCase(namespace) || namespace.equalsIgnoreCase(workspace.getWorkspaceSettings().getModID())) {
                ModElement biome = findBiomeElement(workspace, path);
                if (biome == null)
                    throw new IllegalArgumentException(field + " references missing custom biome element: " + raw);
                return "CUSTOM:" + biome.getName();
            }
            if (!"minecraft".equalsIgnoreCase(namespace))
                throw new IllegalArgumentException(field + " does not support external biome references: " + raw);
            explicitVanillaNamespace = true;
            candidate = path;
        }

        if (!explicitVanillaNamespace) {
            ModElement customBiome = findBiomeElement(workspace, candidate);
            if (customBiome != null)
                return "CUSTOM:" + customBiome.getName();
        }
        for (DataListEntry entry : ElementUtil.loadAllBiomes(workspace)) {
            if (!entry.getName().startsWith("CUSTOM:") && entry.getName().equals(candidate))
                return candidate;
        }
        String reverseMapped = reverseMapVanillaBiome(workspace, candidate);
        if (reverseMapped != null)
            return reverseMapped;
        throw new IllegalArgumentException(field + " biome not found or unsupported in the active generator: " + raw);
    }

    private static @Nullable String reverseMapVanillaBiome(Workspace workspace, String candidate) {
        Map<?, ?> biomeMappings = workspace.getGenerator().getMappings().getMapping("biomes");
        if (biomeMappings == null)
            return null;
        for (DataListEntry entry : ElementUtil.loadAllBiomes(workspace)) {
            if (!entry.getName().startsWith("CUSTOM:") && candidate.equals(biomeMappings.get(entry.getName())))
                return entry.getName();
        }
        return null;
    }

    private static @Nullable ModElement findBiomeElement(Workspace workspace, String name) {
        for (ModElement element : workspace.getModElementsByType(ModElementType.BIOME)) {
            if (element.getName().equalsIgnoreCase(name) || element.getRegistryName().equalsIgnoreCase(name))
                return element;
        }
        return null;
    }

    private static GenerationStep parseGenerationStep(Workspace workspace, @Nullable String input) {
        String value = input == null || input.isBlank() ? "SURFACE_STRUCTURES" : input.trim().toUpperCase(Locale.ROOT);
        for (DataListEntry entry : DataListLoader.loadDataList("generationsteps")) {
            if (entry.getName().equals(value) && entry.isSupportedInWorkspace(workspace))
                return new GenerationStep(workspace, value);
        }
        throw new IllegalArgumentException("generationStep is not supported by the active generator: " + input);
    }

    private static List<MItemBlock> parseIgnoredBlocks(Workspace workspace, @Nullable List<String> rawBlocks, String field) {
        List<MItemBlock> result = new ArrayList<>();
        if (rawBlocks == null)
            return result;
        Set<String> blockNames = new HashSet<>();
        for (MCItem item : ElementUtil.loadBlocks(workspace))
            blockNames.add(item.getName());
        Set<String> unique = new LinkedHashSet<>();
        for (int i = 0; i < rawBlocks.size(); i++) {
            String itemField = field + "[" + i + "]";
            String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, rawBlocks.get(i), itemField, true);
            if (normalized.isBlank())
                throw new IllegalArgumentException(itemField + " must not reference air");
            if (normalized.startsWith("TAG:"))
                throw new IllegalArgumentException(itemField + " must reference a concrete block, not a tag");
            if (!blockNames.contains(normalized))
                throw new IllegalArgumentException(itemField + " does not reference a block available in the active generator: "
                        + rawBlocks.get(i) + " (" + normalized + ")");
            if (!unique.add(normalized))
                throw new IllegalArgumentException(field + " contains duplicate block: " + normalized);
            result.add(new MItemBlock(workspace, normalized));
        }
        return result;
    }

    private static List<Structure.JigsawPool> parseJigsawPools(Workspace workspace, ModElement modElement,
            @Nullable List<CreateStructureTool.JigsawPoolSpec> specs, Set<String> availableStructures,
            List<MItemBlock> defaultIgnoredBlocks) {
        List<Structure.JigsawPool> result = new ArrayList<>();
        if (specs == null)
            return result;
        Set<String> poolNames = new HashSet<>();
        for (int i = 0; i < specs.size(); i++) {
            CreateStructureTool.JigsawPoolSpec spec = specs.get(i);
            if (spec == null)
                throw new IllegalArgumentException("jigsawPools[" + i + "] must not be null");
            String poolName = validateStructureResourceName(spec.poolName, "jigsawPools[" + i + "].poolName");
            if (!poolNames.add(poolName))
                throw new IllegalArgumentException("jigsawPools contains duplicate poolName: " + poolName);
            if (spec.parts == null || spec.parts.isEmpty())
                throw new IllegalArgumentException("jigsawPools[" + i + "].parts must contain at least one part");

            Structure.JigsawPool pool = new Structure.JigsawPool();
            pool.poolName = poolName;
            pool.fallbackPool = normalizeFallbackPool(workspace, spec.fallbackPool, "jigsawPools[" + i + "].fallbackPool");
            pool.poolParts = new ArrayList<>();
            for (int partIndex = 0; partIndex < spec.parts.size(); partIndex++) {
                CreateStructureTool.JigsawPartSpec partSpec = spec.parts.get(partIndex);
                if (partSpec == null)
                    throw new IllegalArgumentException("jigsawPools[" + i + "].parts[" + partIndex + "] must not be null");
                String partStructure = validateStructureResourceName(partSpec.structure,
                        "jigsawPools[" + i + "].parts[" + partIndex + "].structure");
                if (!availableStructures.contains(partStructure))
                    throw new IllegalArgumentException("jigsawPools[" + i + "].parts[" + partIndex
                            + "] references missing workspace structure resource: " + partStructure);
                Structure.JigsawPool.JigsawPart part = new Structure.JigsawPool.JigsawPart();
                part.structure = partStructure;
                part.weight = validateInt("jigsawPools[" + i + "].parts[" + partIndex + "].weight", partSpec.weight, 1, 1, 150);
                part.projection = validateChoice("jigsawPools[" + i + "].parts[" + partIndex + "].projection",
                        partSpec.projection, "rigid", PROJECTIONS);
                part.ignoredBlocks = partSpec.ignoredBlocks == null ? new ArrayList<>(defaultIgnoredBlocks)
                        : parseIgnoredBlocks(workspace, partSpec.ignoredBlocks,
                                "jigsawPools[" + i + "].parts[" + partIndex + "].ignoredBlocks");
                pool.poolParts.add(part);
            }
            result.add(pool);
        }
        validateFallbackPoolReferences(workspace, modElement, result);
        return result;
    }

    private static @Nullable String normalizeFallbackPool(Workspace workspace, @Nullable String input, String field) {
        if (input == null || input.isBlank())
            return null;
        String value = input.trim();
        if ("empty".equals(value) || "minecraft:empty".equals(value))
            return "minecraft:empty";
        String modNamespace = workspace.getWorkspaceSettings().getModID() + ":";
        if (!value.contains(":"))
            value = "mod:" + value;
        else if (value.startsWith(modNamespace))
            value = "mod:" + value.substring(modNamespace.length());
        if (!value.matches(RESOURCE_LOCATION_PATTERN))
            throw new IllegalArgumentException(field + " invalid fallback pool resource location: " + input);
        return value;
    }

    private static void validateFallbackPoolReferences(Workspace workspace, ModElement modElement,
            List<Structure.JigsawPool> pools) {
        Set<String> validModPools = new LinkedHashSet<>();
        addGeneratedPoolNames(validModPools, modElement.getRegistryName(), pools);
        for (ModElement existing : workspace.getModElementsByType(ModElementType.STRUCTURE)) {
            if (existing.getGeneratableElement() instanceof Structure existingStructure)
                addGeneratedPoolNames(validModPools, existing.getRegistryName(), existingStructure.jigsawPools);
        }
        for (int i = 0; i < pools.size(); i++) {
            String fallbackPool = pools.get(i).fallbackPool;
            if (fallbackPool == null || "minecraft:empty".equals(fallbackPool))
                continue;
            if (!fallbackPool.startsWith("mod:"))
                throw new IllegalArgumentException("jigsawPools[" + i
                        + "].fallbackPool must reference minecraft:empty or a template pool generated by this structure or an existing workspace structure: "
                        + fallbackPool);
            if (!validModPools.contains(fallbackPool))
                throw new IllegalArgumentException("jigsawPools[" + i
                        + "].fallbackPool references a template pool that is not generated by this structure or an existing workspace structure: "
                        + fallbackPool);
        }
    }

    private static void addGeneratedPoolNames(Set<String> validModPools, String elementRegistryName,
            @Nullable List<Structure.JigsawPool> pools) {
        validModPools.add("mod:" + elementRegistryName);
        if (pools == null)
            return;
        for (Structure.JigsawPool pool : pools) {
            if (pool != null && pool.poolName != null && !pool.poolName.isBlank())
                validModPools.add("mod:" + elementRegistryName + "_" + pool.poolName);
        }
    }

    private static List<GeneratorFile> dryRunStructureGeneration(MCreator mcreator, Structure structure) {
        try {
            List<GeneratorFile> files = mcreator.getGenerator().generateElement(structure, true, false);
            if (files.isEmpty())
                throw new IllegalArgumentException("The active generator emits no output for structure elements");
            return files;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Structure failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Generated structure output was not written: " + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file.contents(), actual))
                throw new IllegalStateException("Generated structure output differs from canonical generation preview: "
                        + target.getAbsolutePath());
        }
    }

    private static boolean generatedContentsEqual(String expected, String actual) {
        if (expected.equals(actual))
            return true;
        try {
            return JsonParser.parseString(expected).equals(JsonParser.parseString(actual));
        } catch (Exception e) {
            return false;
        }
    }

    private static void validateGeneratedStructureOutputs(MCreator mcreator, Workspace workspace,
            List<GeneratorFile> previewFiles) {
        Set<String> newKeys = generatedFileKeys(previewFiles);
        for (ModElement existing : workspace.getModElementsByType(ModElementType.STRUCTURE)) {
            if (!(existing.getGeneratableElement() instanceof Structure existingStructure))
                continue;
            Set<String> existingKeys = new HashSet<>();
            for (File associatedFile : existing.getAssociatedFiles())
                existingKeys.add(generatedFileKey(associatedFile));
            try {
                existingKeys.addAll(generatedFileKeys(mcreator.getGenerator().generateElement(existingStructure, true, false)));
            } catch (Exception ignored) {
                // Broken pre-existing structures are handled by workspace validation; exact output collisions are still preflighted.
            }
            for (String candidateKey : newKeys) {
                if (existingKeys.contains(candidateKey))
                    throw new IllegalArgumentException("Generated structure output collides with existing structure element "
                            + existing.getName() + ": " + displayWorkspacePath(workspace, candidateKey));
            }
        }
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (target.exists())
                throw new IllegalArgumentException("Generated structure output already exists and would be overwritten: "
                        + displayWorkspacePath(workspace, generatedFileKey(target)));
        }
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

    private static String validateStructureResourceName(@Nullable String input, String field) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException(field + " must not be empty");
        String value = input.trim();
        if (value.endsWith(".nbt") || value.endsWith(".mcstructure"))
            throw new IllegalArgumentException(field + " must not include a structure file extension: " + input);
        if (!value.matches(RESOURCE_NAME_PATTERN) || value.contains("/"))
            throw new IllegalArgumentException(field + " must be a lowercase flat resource name using letters, digits, '_', '.' or '-': " + input);
        return value;
    }

    private static String validateChoice(String field, @Nullable String input, String defaultValue, Set<String> valid) {
        String value = input == null || input.isBlank() ? defaultValue : input.trim();
        if (!valid.contains(value))
            throw new IllegalArgumentException(field + " must be one of " + valid + "; got: " + input);
        return value;
    }

    private static int validateInt(String field, @Nullable Integer input, int defaultValue, int min, int max) {
        int value = input == null ? defaultValue : input;
        if (value < min || value > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return value;
    }

    private record StructureFileImport(File source, File target) {
    }
}
