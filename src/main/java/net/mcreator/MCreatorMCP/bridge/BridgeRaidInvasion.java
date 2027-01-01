package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.ModElementType;
import net.mcreator.generator.GeneratorFlavor;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Atomic orchestration of a raid/wave invasion event: a scoreboard-driven wave
 * controller composed of canonical mcfunction elements. The start function
 * initializes the wave counter and spawns the first wave around the executor;
 * the check function reschedules itself every five seconds, detects wave clears
 * (no tagged wave mobs remaining), escalates to the next wave with a larger
 * spawn count, and announces victory after the final wave. No Java code is
 * generated: the whole mechanic is canonical datapack mcfunction logic.
 */
final class BridgeRaidInvasion {

    private BridgeRaidInvasion() {
    }

    static Map<String, Object> createRaidInvasion(MCreator mcreator, CreateRaidInvasionTool.Args input)
            throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FUNCTION))
            throw new IllegalArgumentException("The active generator does not support function elements");
        if (workspace.getGeneratorConfiguration().getGeneratorFlavor() == GeneratorFlavor.ADDON)
            throw new IllegalArgumentException(
                    "Raid invasion requires a Java-edition generator: the wave controller depends on the /schedule "
                    + "command, which does not exist on Bedrock, so the escalation loop would never run");

        validateInputs(input);

        String baseName = normalizeName(input.name);
        int waves = input.waves != null ? input.waves : 3;
        int baseCount = input.baseCount != null ? input.baseCount : 2;
        int scalePerWave = input.scalePerWave != null ? input.scalePerWave : 1;
        List<String> mobs = resolveMobs(workspace, input.mobs);
        String objective = baseName.length() > 12 ? baseName.substring(0, 12) : baseName;
        String tag = baseName + "_mob";
        String modid = workspace.getWorkspaceSettings().getModID();
        String startFunctionName = baseName + "_start";
        String checkFunctionName = baseName + "_check";
        String spawnFunctionName = baseName + "_spawn";

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        try {
            CreateMcfunctionTool.Args startArgs = new CreateMcfunctionTool.Args();
            startArgs.elementName = toCamelCase(baseName) + "Start";
            startArgs.functionName = startFunctionName;
            startArgs.commands = buildStartCommands(objective, tag, mobs, waves, baseCount, scalePerWave, modid,
                    checkFunctionName);
            Map<String, Object> startResult = BridgeMcfunction.createMcfunction(mcreator, startArgs, createdElements);

            CreateMcfunctionTool.Args checkArgs = new CreateMcfunctionTool.Args();
            checkArgs.elementName = toCamelCase(baseName) + "Check";
            checkArgs.functionName = checkFunctionName;
            checkArgs.commands = buildCheckCommands(objective, tag, mobs, waves, baseCount, scalePerWave, modid,
                    checkFunctionName, spawnFunctionName);
            Map<String, Object> checkResult = BridgeMcfunction.createMcfunction(mcreator, checkArgs, createdElements);

            Map<String, Object> spawnResult = null;
            if (waves > 1) {
                CreateMcfunctionTool.Args spawnArgs = new CreateMcfunctionTool.Args();
                spawnArgs.elementName = toCamelCase(baseName) + "Spawn";
                spawnArgs.functionName = spawnFunctionName;
                spawnArgs.commands = buildSpawnCommands(objective, tag, mobs, waves, baseCount, scalePerWave);
                spawnResult = BridgeMcfunction.createMcfunction(mcreator, spawnArgs, createdElements);
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("created", true);
            result.put("atomicRollback", true);
            result.put("name", baseName);
            result.put("waves", waves);
            result.put("baseCount", baseCount);
            result.put("scalePerWave", scalePerWave);
            result.put("mobs", mobs);
            result.put("totalFinalWaveMobs", baseCount + (waves - 1) * scalePerWave);
            result.put("startCommand", "function " + modid + ":" + startFunctionName);
            result.put("startFunctionElement", startResult.get("elementName"));
            result.put("checkFunctionElement", checkResult.get("elementName"));
            if (spawnResult != null)
                result.put("spawnFunctionElement", spawnResult.get("elementName"));
            return result;
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            throw new IllegalStateException("Raid invasion creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }
    }

    private static void validateInputs(CreateRaidInvasionTool.Args input) {
        if (input.waves != null && (input.waves < 1 || input.waves > 8))
            throw new IllegalArgumentException("waves must be between 1 and 8; got " + input.waves);
        if (input.baseCount != null && (input.baseCount < 1 || input.baseCount > 16))
            throw new IllegalArgumentException("baseCount must be between 1 and 16; got " + input.baseCount);
        if (input.scalePerWave != null && (input.scalePerWave < 0 || input.scalePerWave > 8))
            throw new IllegalArgumentException("scalePerWave must be between 0 and 8; got " + input.scalePerWave);
        if (input.mobs == null || input.mobs.isEmpty())
            throw new IllegalArgumentException("mobs must not be empty: at least one wave mob is required "
                    + "(vanilla id such as minecraft:zombie or CUSTOM:<living entity element name>)");
    }

    private static List<String> resolveMobs(Workspace workspace, List<String> mobs) {
        List<String> resolved = new ArrayList<>();
        for (String mob : mobs) {
            if (mob == null || mob.isBlank())
                throw new IllegalArgumentException("mobs entries must not be empty");
            String trimmed = mob.trim();
            if (trimmed.startsWith("CUSTOM:")) {
                String elementName = trimmed.substring("CUSTOM:".length());
                ModElement element = workspace.getModElementByName(elementName);
                if (element == null)
                    throw new IllegalArgumentException("Custom mob element missing: " + elementName);
                if (element.getType() != ModElementType.LIVINGENTITY)
                    throw new IllegalArgumentException("Custom mob element " + elementName + " is a "
                            + element.getType() + " element, not a living entity");
                resolved.add(workspace.getWorkspaceSettings().getModID() + ":" + element.getRegistryName());
            } else {
                String id = trimmed.contains(":") ? trimmed : "minecraft:" + trimmed;
                if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
                    throw new IllegalArgumentException("mobs entries must be valid entity ids; got " + trimmed);
                resolved.add(id);
            }
        }
        return resolved;
    }

    private static String normalizeName(String raw) {
        if (raw == null || raw.isBlank())
            throw new IllegalArgumentException("name must not be empty");
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < raw.trim().length(); i++) {
            char c = raw.trim().charAt(i);
            if (Character.isUpperCase(c) && i > 0)
                result.append('_');
            result.append(Character.toLowerCase(c));
        }
        String normalized = result.toString().replaceAll("[^a-z0-9_]", "");
        if (normalized.isEmpty())
            throw new IllegalArgumentException("name must contain at least one letter or digit; got " + raw);
        return normalized;
    }

    private static String toCamelCase(String snake) {
        StringBuilder result = new StringBuilder();
        for (String part : snake.split("_"))
            if (!part.isEmpty())
                result.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        return result.toString();
    }

    private static List<String> summonLines(String objective, String tag, List<String> mobs, int wave, int count,
            String waveCondition) {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String mob = mobs.get(i % mobs.size());
            double angle = (2 * Math.PI * i) / count;
            int dx = (int) Math.round(6 * Math.cos(angle));
            int dz = (int) Math.round(6 * Math.sin(angle));
            String prefix = waveCondition.isEmpty() ? "execute at @s " : waveCondition + "run execute at @a[tag="
                    + tag + "_starter,limit=1] ";
            lines.add(prefix + "run summon " + mob + " ~" + dx + " ~ ~" + dz
                    + " {Tags:[\"" + tag + "\"]}");
        }
        return lines;
    }

    private static List<String> buildStartCommands(String objective, String tag, List<String> mobs, int waves,
            int baseCount, int scalePerWave, String modid, String checkFunctionName) {
        List<String> lines = new ArrayList<>();
        lines.add("scoreboard objectives add " + objective + " dummy");
        lines.add("scoreboard players set $wave " + objective + " 1");
        lines.add("tellraw @s {\"text\":\"Wave 1 of " + waves + " — the invasion begins!\",\"color\":\"red\"}");
        lines.add("tag @s add " + tag + "_starter");
        lines.addAll(summonLines(objective, tag, mobs, 1, baseCount, ""));
        lines.add("schedule function " + modid + ":" + checkFunctionName + " 5s");
        return lines;
    }

    private static List<String> buildCheckCommands(String objective, String tag, List<String> mobs, int waves,
            int baseCount, int scalePerWave, String modid, String checkFunctionName, String spawnFunctionName) {
        List<String> lines = new ArrayList<>();
        // Detection and action must not share a condition within one tick: any summon line
        // would invalidate the mob-absence condition for the lines after it, and any score
        // mutation would invalidate the wave match. So the check only schedules the spawn
        // function one tick ahead; the spawn function itself increments the wave and spawns
        // the next wave keyed purely on the wave score, with no mob-absence conditions.
        // Branches are emitted in descending order for clarity; correctness no longer
        // depends on it because the score never mutates inside the check itself.
        for (int wave = waves - 1; wave >= 1; wave--) {
            String condition = "execute if score $wave " + objective + " matches " + wave
                    + " unless entity @e[tag=" + tag + "] ";
            lines.add(condition + "run schedule function " + modid + ":" + spawnFunctionName + " 1t");
        }
        // victory after the final wave clears. The wave score only reaches the final value
        // inside the spawn function, which also spawns that wave's mobs in the same run, so
        // victory cannot fire in the same tick as the final escalation.
        String victoryCondition = "execute if score $wave " + objective + " matches " + waves
                + " unless entity @e[tag=" + tag + "] ";
        lines.add(victoryCondition + "run tellraw @a {\"text\":\"Invasion repelled — victory!\",\"color\":\"green\"}");
        // The untag must precede the score reset: both share the matches-final-wave condition,
        // and the reset would invalidate it before the untag evaluates.
        lines.add(victoryCondition + "run tag @a[tag=" + tag + "_starter] remove " + tag + "_starter");
        lines.add(victoryCondition + "run scoreboard players set $wave " + objective + " 0");
        // keep checking while the objective lives
        lines.add("execute if score $wave " + objective + " matches 1.. run schedule function " + modid + ":"
                + checkFunctionName + " 5s");
        return lines;
    }

    private static List<String> buildSpawnCommands(String objective, String tag, List<String> mobs, int waves,
            int baseCount, int scalePerWave) {
        List<String> lines = new ArrayList<>();
        // Runs one tick after a wave clear is detected. Lines are keyed purely on the wave
        // score; wave mobs never invalidate anything here because no line tests mob absence.
        // The score increments first so every following line keys on the new wave value.
        // Descending order here is load-bearing: each increment would otherwise enable the
        // next wave's increment line within the same run, chaining straight to the final wave.
        for (int wave = waves; wave >= 2; wave--) {
            // The increment is gated on a tagged starter being online: summons target the
            // starter, so without one they would fail silently and the raid would ratchet
            // through waves that never spawned. Gating the increment pauses the invasion
            // until a starter is present again.
            String waveKey = "execute if score $wave " + objective + " matches " + (wave - 1)
                    + " if entity @a[tag=" + tag + "_starter] ";
            int count = baseCount + (wave - 1) * scalePerWave;
            lines.add(waveKey + "run scoreboard players set $wave " + objective + " " + wave);
            lines.add("execute if score $wave " + objective + " matches " + wave
                    + " run tellraw @a {\"text\":\"Wave " + wave + " of " + waves + "!\",\"color\":\"gold\"}");
            lines.addAll(summonLines(objective, tag, mobs, wave, count,
                    "execute if score $wave " + objective + " matches " + wave + " "));
        }
        return lines;
    }
}
