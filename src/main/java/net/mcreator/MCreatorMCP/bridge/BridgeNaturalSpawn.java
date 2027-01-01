package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.ModElementType;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Atomic orchestration of canonical living-entity creation preconfigured for natural
 * world spawning: biome-restricted spawn entries with weight and group size, spawn
 * category, idle despawn behavior, and optional dungeon spawner inclusion.
 */
final class BridgeNaturalSpawn {

    private BridgeNaturalSpawn() {
    }

    static Map<String, Object> createNaturalSpawn(MCreator mcreator, CreateNaturalSpawnTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (workspace == null)
            throw new IllegalStateException("No workspace is currently open");
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.LIVINGENTITY))
            throw new IllegalArgumentException("Natural spawning requires a generator that supports living entity elements");

        validateSpawnInputs(input);
        String elementName = BridgeBossEncounter.prepareUniqueElement(mcreator, input.elementName,
                ModElementType.LIVINGENTITY, "elementName");
        BridgeAIBehavior.requireEntityTexture(workspace, input.texture);

        BridgeAIBehavior.Spec spec = new BridgeAIBehavior.Spec();
        spec.texture = input.texture;
        spec.model = input.model;
        spec.aiBase = input.aiBase;
        spec.hasAI = input.aiBase != null ? Boolean.TRUE : null;
        spec.health = input.health;
        spec.spawnThisMob = Boolean.TRUE;
        spec.spawningProbability = input.weight;
        spec.minGroupSize = input.minGroupSize;
        spec.maxGroupSize = input.maxGroupSize;
        spec.mobSpawningType = input.spawnType;
        spec.spawnBiomes = input.biomes;
        spec.doesDespawnWhenIdle = input.despawnWhenIdle != null ? input.despawnWhenIdle
                : "monster".equals(normalizedSpawnType(input.spawnType)) ? Boolean.TRUE : null;
        spec.spawnInDungeons = input.spawnInDungeons;

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        try {
            Map<String, Object> creatureResult = BridgeAIBehavior.createAIBehavior(mcreator, elementName, spec,
                    createdElements);

            ModElement element = workspace.getModElementByName(elementName);
            String registryName = element == null ? null : element.getRegistryName();
            String modid = workspace.getWorkspaceSettings().getModID();

            SpawnOutputVerification verification = verifySpawnOutputs(mcreator, workspace, modid, registryName, input);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("created", true);
            result.put("atomicRollback", true);
            result.put("elementName", elementName);
            result.put("elementType", ModElementType.LIVINGENTITY.getRegistryName());
            result.put("entityRegistryName", registryName);
            result.put("entityType", modid + ":" + registryName);
            result.put("summonCommand",
                    element == null ? null : "summon " + modid + ":" + registryName + " ~ ~ ~");
            result.put("spawnType", normalizedSpawnType(input.spawnType));
            result.put("weight", input.weight == null ? 20 : input.weight);
            result.put("minGroupSize", input.minGroupSize == null ? 4 : input.minGroupSize);
            result.put("maxGroupSize", input.maxGroupSize == null ? 4 : input.maxGroupSize);
            result.put("biomeRestriction", input.biomes == null || input.biomes.isEmpty() ? "any" : input.biomes);
            result.put("despawnWhenIdle", spec.doesDespawnWhenIdle != null ? spec.doesDespawnWhenIdle : false);
            result.put("despawnWhenIdleDefaulted", input.despawnWhenIdle == null);
            result.put("spawnInDungeons", Boolean.TRUE.equals(input.spawnInDungeons));
            result.put("spawnBiomeModifierPath", verification.biomeModifierPath);
            result.put("spawnBiomeModifierVerified", verification.biomeModifierVerified);
            result.put("dungeonSpawnVerified", verification.dungeonVerified);
            result.put("creature", creatureResult);
            return result;
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            throw new IllegalStateException("Natural spawn creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }
    }

    private static void validateSpawnInputs(CreateNaturalSpawnTool.Args input) {
        if (input.weight != null && (input.weight < 1 || input.weight > 1000))
            throw new IllegalArgumentException("weight must be between 1 and 1000 (inclusive); got " + input.weight);
        if (input.minGroupSize != null && (input.minGroupSize < 1 || input.minGroupSize > 128))
            throw new IllegalArgumentException("minGroupSize must be between 1 and 128 (inclusive); got " + input.minGroupSize);
        if (input.maxGroupSize != null && (input.maxGroupSize < 1 || input.maxGroupSize > 128))
            throw new IllegalArgumentException("maxGroupSize must be between 1 and 128 (inclusive); got " + input.maxGroupSize);
        int min = input.minGroupSize == null ? 4 : input.minGroupSize;
        int max = input.maxGroupSize == null ? 4 : input.maxGroupSize;
        if (min > max)
            throw new IllegalArgumentException("minGroupSize must be less than or equal to maxGroupSize");
        String spawnType = normalizedSpawnType(input.spawnType);
        if ("misc".equals(spawnType))
            throw new IllegalArgumentException(
                    "spawnType misc is not valid for natural spawning: Minecraft excludes the misc category from the natural spawn cycle, so the mob would never spawn");
    }

    private static String normalizedSpawnType(String raw) {
        if (raw == null)
            return "monster";
        return BridgeAIBehavior.normalizeSpawningType(raw);
    }

    private static class SpawnOutputVerification {
        String biomeModifierPath;
        boolean biomeModifierVerified;
        boolean dungeonVerified;
    }

    private static SpawnOutputVerification verifySpawnOutputs(MCreator mcreator, Workspace workspace, String modid,
            String registryName, CreateNaturalSpawnTool.Args input) throws Exception {
        SpawnOutputVerification verification = new SpawnOutputVerification();
        if (registryName == null)
            throw new IllegalStateException("Created natural spawn entity is missing from the workspace");

        int weight = input.weight == null ? 20 : input.weight;
        int min = input.minGroupSize == null ? 4 : input.minGroupSize;
        int max = input.maxGroupSize == null ? 4 : input.maxGroupSize;

        File modifierFile = findGeneratedResource(workspace, registryName + "_biome_modifier.json");
        verification.biomeModifierPath = modifierFile == null ? null : modifierFile.getAbsolutePath();
        if (modifierFile == null)
            throw new IllegalStateException("Natural spawn biome modifier output was not written for " + modid + ":"
                    + registryName);
        String contents = Files.readString(modifierFile.toPath());
        List<String> mismatches = new ArrayList<>();
        if (!contents.contains("\"neoforge:add_spawns\""))
            mismatches.add("missing neoforge:add_spawns type");
        if (!contents.contains("\"type\": \"" + modid + ":" + registryName + "\""))
            mismatches.add("missing spawner entity type " + modid + ":" + registryName);
        if (!contents.contains("\"weight\": " + weight))
            mismatches.add("missing weight " + weight);
        // Modern generators (neoforge-26.3+) serialize the group count as a scalar or a minecraft:uniform
        // int provider; legacy NeoForge (1.21.1) serializes minCount/maxCount fields instead. Both are
        // canonical for their generator generation, so verification accepts either exact form.
        boolean countVerified;
        if (min == max) {
            countVerified = contents.contains("\"count\": " + min)
                    || (contents.contains("\"minCount\": " + min) && contents.contains("\"maxCount\": " + max));
        } else {
            countVerified = (contents.contains("\"min_inclusive\": " + min) && contents.contains("\"max_inclusive\": " + max))
                    || (contents.contains("\"minCount\": " + min) && contents.contains("\"maxCount\": " + max));
        }
        if (!countVerified)
            mismatches.add("missing canonical group count " + min + "-" + max
                    + " (scalar/uniform or legacy minCount/maxCount)");
        if (input.biomes == null || input.biomes.isEmpty()) {
            if (!contents.contains("\"neoforge:any\""))
                mismatches.add("missing neoforge:any biome wildcard for unrestricted spawning");
        } else {
            for (String biome : input.biomes) {
                // MCreator serializes vanilla biome entries by their plain datalist name without a
                // namespace (valid resource-location syntax defaulting to minecraft), and custom biome
                // entries as <modid>:<registry_name>. The registry name comes from the biome element
                // itself because MCreator's conversion splits before digits (CrystalCaves2 ->
                // crystal_caves_2), handles transliteration, and strips invalid characters.
                String reference;
                String customName = null;
                if (biome.startsWith("CUSTOM:"))
                    customName = biome.substring("CUSTOM:".length());
                else if (workspace.getModElementByName(biome) != null)
                    customName = biome;
                if (customName != null) {
                    net.mcreator.workspace.elements.ModElement biomeElement = workspace.getModElementByName(customName);
                    if (biomeElement == null)
                        throw new IllegalStateException("Custom biome element missing after creation: " + customName);
                    reference = "\"" + modid + ":" + biomeElement.getRegistryName() + "\"";
                } else {
                    String path = biome;
                    int separator = path.indexOf(':');
                    if (separator >= 0)
                        path = path.substring(separator + 1);
                    reference = "\"" + path + "\"";
                }
                if (!contents.contains(reference))
                    mismatches.add("missing biome reference " + reference);
            }
        }
        if (!mismatches.isEmpty())
            throw new IllegalStateException("Natural spawn biome modifier output verification failed: "
                    + String.join("; ", mismatches) + " in " + modifierFile.getAbsolutePath()
                    + " contents: " + abbreviate(contents));
        verification.biomeModifierVerified = true;

        if (Boolean.TRUE.equals(input.spawnInDungeons)) {
            File dataMapsFile = findGeneratedResource(workspace, "monster_room_mobs.json");
            if (dataMapsFile == null)
                throw new IllegalStateException("Dungeon spawn data map output was not written");
            String dataMapContents = Files.readString(dataMapsFile.toPath());
            if (!dataMapContents.contains("\"" + modid + ":" + registryName + "\""))
                throw new IllegalStateException("Dungeon spawn data map does not reference " + modid + ":" + registryName);
            verification.dungeonVerified = true;
        }
        return verification;
    }

    private static String abbreviate(String contents) {
        String collapsed = contents.replaceAll("\\s+", " ");
        return collapsed.substring(0, Math.min(800, collapsed.length()));
    }

    private static File findGeneratedResource(Workspace workspace, String fileName) throws Exception {
        File resourcesRoot = new File(workspace.getFolderManager().getWorkspaceFolder(),
                "src" + File.separator + "main" + File.separator + "resources");
        if (!resourcesRoot.isDirectory())
            return null;
        try (java.util.stream.Stream<java.nio.file.Path> stream = Files.walk(resourcesRoot.toPath())) {
            return stream.filter(path -> path.getFileName().toString().equals(fileName)).findFirst()
                    .map(java.nio.file.Path::toFile).orElse(null);
        }
    }
}
