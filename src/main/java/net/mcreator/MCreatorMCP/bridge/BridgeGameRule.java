package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.types.GameRule;
import net.mcreator.generator.GeneratorUtils;
import net.mcreator.ui.MCreator;
import net.mcreator.util.StringUtils;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.lang.module.ModuleDescriptor;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class BridgeGameRule {

    private static final Set<String> TYPE_VALUES = Set.of("Logic", "Number");
    private static final Set<String> CATEGORY_VALUES = Set.of("PLAYER", "UPDATES", "CHAT", "DROPS", "MISC", "MOBS",
            "SPAWNING");
    private static final Set<String> LEGACY_VANILLA_GAME_RULES = Set.of("doFireTick", "mobGriefing", "keepInventory",
            "doMobSpawning", "doMobLoot", "projectilesCanBreakBlocks", "doTileDrops", "doEntityDrops",
            "commandBlockOutput", "naturalRegeneration", "doDaylightCycle", "logAdminCommands", "showDeathMessages",
            "randomTickSpeed", "sendCommandFeedback", "reducedDebugInfo", "spectatorsGenerateChunks", "spawnRadius",
            "disableElytraMovementCheck", "maxEntityCramming", "doWeatherCycle", "doLimitedCrafting",
            "maxCommandChainLength", "maxCommandForkCount", "commandModificationBlockLimit", "announceAdvancements",
            "disableRaids", "doInsomnia", "doImmediateRespawn", "playersNetherPortalDefaultDelay",
            "playersNetherPortalCreativeDelay", "drowningDamage", "fallDamage", "fireDamage", "freezeDamage",
            "doPatrolSpawning", "doTraderSpawning", "doWardenSpawning", "forgiveDeadPlayers", "universalAnger",
            "playersSleepingPercentage", "blockExplosionDropDecay", "mobExplosionDropDecay", "tntExplosionDropDecay",
            "snowAccumulationHeight", "waterSourceConversion", "lavaSourceConversion", "globalSoundEvents",
            "doVinesSpread", "enderPearlsVanishOnDeath", "spawnChunkRadius");

    private BridgeGameRule() {
    }

    static Map<String, Object> createGameRule(MCreator mcreator, CreateGameRuleTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.GAMERULE))
            throw new IllegalArgumentException("The active generator does not support game-rule elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName,
                ModElementType.GAMERULE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.GAMERULE);
        GameRule gameRule = buildGameRule(modElement, input);
        List<String> localizationKeys = validatedLocalizationKeys(mcreator, gameRule);
        validateLocalizationCollisions(workspace, gameRule, localizationKeys);
        File sharedOutput = sharedGameRulesFile(workspace);
        validateSharedOutputCollision(workspace, sharedOutput);
        boolean registryBacked = registryBackedGameRules(workspace);
        String gameRuleName = registryBacked ? workspace.getWorkspaceSettings().getModID() + ":"
                + modElement.getRegistryName() : StringUtils.lowercaseFirstLetter(elementName);
        if (!registryBacked && LEGACY_VANILLA_GAME_RULES.contains(gameRuleName))
            throw new IllegalArgumentException("Legacy game-rule name collides with vanilla game rule " + gameRuleName
                    + "; choose a different elementName");
        String metadataType = "Number".equals(gameRule.type) ? "number" : "logic";
        modElement.putMetadata("type", metadataType);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("gameRuleName", gameRuleName);
        extra.put("registryName", modElement.getRegistryName());
        extra.put("registryBacked", registryBacked);
        extra.put("type", gameRule.type);
        extra.put("category", gameRule.category);
        extra.put("defaultValue", "Number".equals(gameRule.type) ? gameRule.defaultValueNumber : gameRule.defaultValueLogic);
        extra.put("metadataType", metadataType);
        extra.put("localizationKeys", localizationKeys);
        extra.put("generatedOutputs", List.of(workspaceRelativePath(workspace, sharedOutput)));

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> result = BridgeElementCreation.storeNewElement(mcreator, modElement, gameRule, extra,
                createdElements);
        BridgeElementCreation.CreatedElement createdElement = BridgeElementCreation.findCreatedElement(createdElements,
                modElement);
        try {
            verifyManagedGameRuleOutputs(workspace, modElement, gameRule, localizationKeys, registryBacked,
                    gameRuleName, metadataType, sharedOutput);
            result.put("atomicRollback", true);
            return result;
        } catch (Exception e) {
            BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, modElement, e,
                    () -> BridgeElementCreation.restoreCreatedElementLocalizations(workspace,
                            createdElement == null ? List.of() : List.of(createdElement)));
            throw e;
        }
    }

    private static GameRule buildGameRule(ModElement modElement, CreateGameRuleTool.Args input) {
        if (input.defaultValueLogic != null && input.defaultValueNumber != null)
            throw new IllegalArgumentException("defaultValueLogic and defaultValueNumber cannot both be supplied");
        String type = validateType(input);
        GameRule gameRule = new GameRule(modElement);
        gameRule.type = type;
        gameRule.category = validateCategory(input.category);
        gameRule.displayName = validateText("displayName",
                input.displayName == null || input.displayName.isBlank() ? StringUtils.machineToReadableName(modElement.getName())
                        : input.displayName.trim(), 256);
        gameRule.description = validateText("description",
                input.description == null || input.description.isBlank() ? gameRule.displayName : input.description.trim(), 1024);
        if ("Number".equals(type)) {
            if (input.defaultValueLogic != null)
                throw new IllegalArgumentException("defaultValueLogic requires type Logic");
            gameRule.defaultValueNumber = input.defaultValueNumber == null ? 0 : input.defaultValueNumber;
            gameRule.defaultValueLogic = false;
        } else {
            if (input.defaultValueNumber != null)
                throw new IllegalArgumentException("defaultValueNumber requires type Number");
            gameRule.defaultValueLogic = input.defaultValueLogic != null && input.defaultValueLogic;
            gameRule.defaultValueNumber = 0;
        }
        return gameRule;
    }

    private static String validateType(CreateGameRuleTool.Args input) {
        String raw = input.type;
        if ((raw == null || raw.isBlank()) && input.defaultValueLogic != null)
            raw = "Logic";
        if ((raw == null || raw.isBlank()) && input.defaultValueNumber != null)
            raw = "Number";
        if (raw == null || raw.isBlank())
            raw = "Number";
        for (String allowed : TYPE_VALUES) {
            if (allowed.equalsIgnoreCase(raw.trim()))
                return allowed;
        }
        throw new IllegalArgumentException("type must be one of Logic, Number: " + input.type);
    }

    private static String validateCategory(@Nullable String input) {
        if (input == null || input.isBlank())
            return "MISC";
        String normalized = input.trim().toUpperCase(Locale.ENGLISH);
        if (!CATEGORY_VALUES.contains(normalized))
            throw new IllegalArgumentException("category must be one of PLAYER, UPDATES, CHAT, DROPS, MISC, MOBS, SPAWNING: "
                    + input);
        return normalized;
    }

    private static String validateText(String field, String value, int maxLength) {
        if (value.isEmpty() || value.length() > maxLength)
            throw new IllegalArgumentException(field + " must be 1-" + maxLength + " characters");
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i)))
                throw new IllegalArgumentException(field + " must not contain control characters or newlines");
        }
        return value;
    }

    private static List<String> validatedLocalizationKeys(MCreator mcreator, GameRule gameRule) {
        List<String> keys = mcreator.getGenerator().getElementLocalizationKeys(gameRule);
        if (keys == null || keys.size() != 2)
            throw new IllegalArgumentException(
                    "The active generator does not expose exactly the canonical game-rule display-name and description localization keys");
        return List.copyOf(keys);
    }

    private static void validateLocalizationCollisions(Workspace workspace, GameRule gameRule,
            List<String> localizationKeys) {
        LinkedHashMap<String, String> english = workspace.getLanguageMap().get("en_us");
        if (english == null)
            return;
        for (String key : localizationKeys)
            validateLocalizationValue(english, key, expectedLocalizationValue(key, gameRule));
    }

    private static String expectedLocalizationValue(String key, GameRule gameRule) {
        return key.endsWith(".description") ? gameRule.description : gameRule.displayName;
    }

    private static void validateLocalizationValue(LinkedHashMap<String, String> english, String key, String expected) {
        if (english.containsKey(key) && !expected.equals(english.get(key)))
            throw new IllegalArgumentException("game-rule localization collision: existing en_us value for " + key
                    + " would be overwritten by canonical generation");
    }

    private static void validateSharedOutputCollision(Workspace workspace, File sharedOutput) {
        if (!sharedOutput.isFile())
            return;
        if (!isTrackedGeneratedFile(workspace, sharedOutput))
            throw new IllegalArgumentException("Generated game-rule shared output is not tracked as canonical generator output and would be overwritten: "
                    + workspaceRelativePath(workspace, sharedOutput));
    }

    private static boolean isTrackedGeneratedFile(Workspace workspace, File file) {
        if (!(workspace.getMetadata("files") instanceof List<?> files))
            return false;
        String path = workspace.getFolderManager().getPathInWorkspace(file).replace(File.separator, "/");
        return files.stream().map(Object::toString).anyMatch(path::equals);
    }

    private static File sharedGameRulesFile(Workspace workspace) {
        File sourceRoot = GeneratorUtils.getSourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (sourceRoot == null)
            throw new IllegalArgumentException("The active generator does not expose a Java source root for game-rule generation");
        String packagePath = workspace.getWorkspaceSettings().getModElementsPackage().replace('.', File.separatorChar);
        return new File(sourceRoot, packagePath + File.separator + "init" + File.separator
                + workspace.getWorkspaceSettings().getJavaModName() + "GameRules.java");
    }

    private static boolean registryBackedGameRules(Workspace workspace) {
        return ModuleDescriptor.Version.parse(workspace.getGenerator().getGeneratorMinecraftVersion())
                .compareTo(ModuleDescriptor.Version.parse("1.21.11")) >= 0;
    }

    private static void verifyManagedGameRuleOutputs(Workspace workspace, ModElement modElement, GameRule gameRule,
            List<String> localizationKeys, boolean registryBacked, String gameRuleName, String metadataType,
            File sharedOutput) throws IOException {
        if (!sharedOutput.isFile())
            throw new IllegalStateException("Game-rule generated-output verification failed; missing shared registration output: "
                    + sharedOutput.getAbsolutePath());
        verifyRegistrationOutput(Files.readString(sharedOutput.toPath()), modElement, gameRule, registryBacked,
                gameRuleName);
        verifyLocalization(workspace, localizationKeys, gameRule);
        if (!metadataType.equals(modElement.getMetadata("type")))
            throw new IllegalStateException("Game-rule metadata verification failed; expected type metadata " + metadataType);
    }

    private static void verifyRegistrationOutput(String source, ModElement modElement, GameRule gameRule,
            boolean registryBacked, String gameRuleName) {
        String compact = source.replaceAll("\\s+", " ");
        String fragment;
        if (registryBacked) {
            if (!compact.contains("DeferredRegister<GameRule<?>> REGISTRY"))
                throw new IllegalStateException("Game-rule registration verification failed; missing registry-backed DeferredRegister output");
            if ("Number".equals(gameRule.type))
                fragment = modElement.getRegistryNameUpper() + " = registerInteger(\"" + modElement.getRegistryName()
                        + "\", GameRuleCategory." + gameRule.category + ", " + gameRule.defaultValueNumber + ")";
            else
                fragment = modElement.getRegistryNameUpper() + " = registerBoolean(\"" + modElement.getRegistryName()
                        + "\", GameRuleCategory." + gameRule.category + ", " + gameRule.defaultValueLogic + ")";
        } else {
            String factory = "Number".equals(gameRule.type)
                    ? "GameRules.IntegerValue.create(" + gameRule.defaultValueNumber + ")"
                    : "GameRules.BooleanValue.create(" + gameRule.defaultValueLogic + ")";
            fragment = modElement.getRegistryNameUpper() + " = GameRules.register(\"" + gameRuleName
                    + "\", GameRules.Category." + gameRule.category + ", " + factory + ")";
        }
        int first = compact.indexOf(fragment);
        if (first < 0)
            throw new IllegalStateException("Game-rule registration verification failed; missing exact registration for "
                    + modElement.getRegistryName());
        if (compact.indexOf(fragment, first + fragment.length()) >= 0)
            throw new IllegalStateException("Game-rule registration verification failed; duplicate registration for "
                    + modElement.getRegistryName());
    }

    private static void verifyLocalization(Workspace workspace, List<String> localizationKeys, GameRule gameRule)
            throws IOException {
        LinkedHashMap<String, String> english = workspace.getLanguageMap().get("en_us");
        if (english == null)
            throw new IllegalStateException("Game-rule localization verification failed; missing en_us language map");
        for (String key : localizationKeys) {
            String expected = expectedLocalizationValue(key, gameRule);
            if (!expected.equals(english.get(key)))
                throw new IllegalStateException("Game-rule localization verification failed; missing or mismatched en_us key " + key);
        }

        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Game-rule localization verification failed; the active generator has no resource root");
        File langFile = new File(resourceRoot, "assets/" + workspace.getWorkspaceSettings().getModID() + "/lang/en_us.json");
        if (!langFile.isFile())
            throw new IllegalStateException("Game-rule localization verification failed; missing generated localization file");
        try {
            JsonObject lang = JsonParser.parseString(Files.readString(langFile.toPath())).getAsJsonObject();
            for (String key : localizationKeys) {
                String expected = expectedLocalizationValue(key, gameRule);
                if (!lang.has(key) || !expected.equals(lang.get(key).getAsString()))
                    throw new IllegalStateException("Game-rule generated-output verification failed; missing or mismatched localization key "
                            + key);
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Game-rule generated-output verification failed; localization file is invalid", e);
        }
    }

    private static String workspaceRelativePath(Workspace workspace, File file) {
        try {
            return workspace.getWorkspaceFolder().toPath().relativize(file.toPath()).toString().replace(File.separatorChar, '/');
        } catch (Exception e) {
            return file.getAbsolutePath().replace(File.separatorChar, '/');
        }
    }
}
