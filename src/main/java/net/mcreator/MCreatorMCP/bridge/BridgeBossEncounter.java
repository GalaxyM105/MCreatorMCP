package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.ModElementType;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.component.util.ThreadUtil;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Atomic orchestration of canonical projectile, boss entity, and procedure helpers.
 */
final class BridgeBossEncounter {

    private static final String DEFAULT_PROJECTILE_ITEM = "minecraft:fire_charge";
    private static final String DEFAULT_ARRIVAL_COMMAND = "particle minecraft:soul_fire_flame ~ ~1 ~ 0.5 1 0.5 0.05 120 force";
    private static final String DEFAULT_AURA_COMMAND = "particle minecraft:flame ~ ~1 ~ 0.35 0.7 0.35 0.01 4 force";
    private static final int MAX_COMMAND_LENGTH = 512;

    private BridgeBossEncounter() {
    }

    static Map<String, Object> createBossEncounter(MCreator mcreator, CreateBossEncounterTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.PROJECTILE))
            throw new IllegalArgumentException("Boss encounters require a generator that supports projectile elements");
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.LIVINGENTITY))
            throw new IllegalArgumentException("Boss encounters require a generator that supports living entity elements");

        String bossElementName = prepareUniqueElement(mcreator, input.encounterName, ModElementType.LIVINGENTITY, "encounterName");
        String projectileInputName = input.projectileName == null || input.projectileName.isBlank()
                ? bossElementName + "Bolt" : input.projectileName;
        String projectileElementName = prepareUniqueElement(mcreator, projectileInputName, ModElementType.PROJECTILE,
                "projectileName");

        String hitCommand = optionalCommand(input.projectileHitCommand, null, "projectileHitCommand");
        String arrivalCommand = input.arrivalCommand == null ? validateCommand(DEFAULT_ARRIVAL_COMMAND, "arrivalCommand")
                : optionalCommand(input.arrivalCommand, null, "arrivalCommand");
        String auraCommand = input.auraCommand == null ? validateCommand(DEFAULT_AURA_COMMAND, "auraCommand")
                : optionalCommand(input.auraCommand, null, "auraCommand");

        boolean usesProcedures = hitCommand != null || arrivalCommand != null || auraCommand != null;
        if (usesProcedures && !mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.PROCEDURE))
            throw new IllegalArgumentException("Boss encounter command procedures require a generator that supports procedure elements");

        String hitProcedureName = hitCommand == null ? null
                : prepareUniqueElement(mcreator, bossElementName + "HitProcedure", ModElementType.PROCEDURE, "projectileHitCommand");
        String arrivalProcedureName = arrivalCommand == null ? null
                : prepareUniqueElement(mcreator, bossElementName + "ArrivalProcedure", ModElementType.PROCEDURE, "arrivalCommand");
        String auraProcedureName = auraCommand == null ? null
                : prepareUniqueElement(mcreator, bossElementName + "AuraProcedure", ModElementType.PROCEDURE, "auraCommand");
        validateDistinctNames(bossElementName, projectileElementName, hitProcedureName, arrivalProcedureName, auraProcedureName);
        preflightReferencesAndRanges(mcreator, input);

        if (hitCommand != null)
            BridgeProcedureAutomation.buildTemplateXml(workspace, "execute_command", Map.of("command", hitCommand));
        if (arrivalCommand != null)
            BridgeProcedureAutomation.buildTemplateXml(workspace, "execute_command", Map.of("command", arrivalCommand));
        if (auraCommand != null)
            BridgeProcedureAutomation.buildTemplateXml(workspace, "execute_command", Map.of("command", auraCommand));

        List<ModElement> createdElements = new ArrayList<>();
        List<String> plannedElementNames = new ArrayList<>();
        plannedElementNames.add(projectileElementName);
        if (hitProcedureName != null)
            plannedElementNames.add(hitProcedureName);
        plannedElementNames.add(bossElementName);
        if (arrivalProcedureName != null)
            plannedElementNames.add(arrivalProcedureName);
        if (auraProcedureName != null)
            plannedElementNames.add(auraProcedureName);
        Map<String, Object> projectileResult = null;
        Map<String, Object> bossResult = null;
        Map<String, Map<String, Object>> procedureResults = new LinkedHashMap<>();
        try {
            CreateProjectileTool.Args projectileArgs = new CreateProjectileTool.Args();
            projectileArgs.elementName = projectileElementName;
            projectileArgs.projectileItem = input.projectileItem == null || input.projectileItem.isBlank()
                    ? DEFAULT_PROJECTILE_ITEM : input.projectileItem;
            projectileArgs.showParticles = input.projectileShowParticles == null || input.projectileShowParticles;
            projectileArgs.igniteFire = input.projectileIgniteFire != null && input.projectileIgniteFire;
            projectileArgs.disableGravity = input.projectileDisableGravity != null && input.projectileDisableGravity;
            projectileArgs.power = input.projectilePower == null ? 1.0 : input.projectilePower;
            projectileArgs.damage = input.projectileDamage == null ? 5.0 : input.projectileDamage;
            projectileArgs.knockback = input.projectileKnockback == null ? 1 : input.projectileKnockback;
            projectileResult = BridgeProjectile.createProjectile(mcreator, projectileArgs);
            trackCreated(workspace, createdElements, projectileElementName);

            if (hitCommand != null) {
                procedureResults.put("projectileHit", BridgeProcedureAutomation.applyProcedureTemplate(mcreator,
                        projectileElementName, "onHitsEntity", hitProcedureName, "execute_command",
                        Map.of("command", hitCommand), false));
                trackCreated(workspace, createdElements, hitProcedureName);
            }

            BridgeAIBehavior.Spec bossSpec = new BridgeAIBehavior.Spec();
            bossSpec.texture = input.texture;
            bossSpec.model = input.model;
            bossSpec.aiBase = input.aiBase == null || input.aiBase.isBlank() ? "Zombie" : input.aiBase;
            bossSpec.mobCreatureType = input.mobCreatureType == null || input.mobCreatureType.isBlank()
                    ? "UNDEAD" : input.mobCreatureType;
            bossSpec.health = input.health == null ? 120 : input.health;
            bossSpec.attackStrength = input.attackStrength == null ? 6 : input.attackStrength;
            bossSpec.attackKnockback = input.attackKnockback;
            bossSpec.movementSpeed = input.movementSpeed;
            bossSpec.followRange = input.followRange == null ? 32 : input.followRange;
            bossSpec.isBoss = true;
            bossSpec.bossBarColor = input.bossBarColor == null || input.bossBarColor.isBlank()
                    ? "PURPLE" : input.bossBarColor;
            bossSpec.bossBarType = input.bossBarType == null || input.bossBarType.isBlank()
                    ? "NOTCHED_10" : input.bossBarType;
            bossSpec.knockbackResistance = input.knockbackResistance == null ? 0.5 : input.knockbackResistance;
            bossSpec.armorBaseValue = input.armorBaseValue == null ? 4.0 : input.armorBaseValue;
            bossSpec.trackingRange = input.trackingRange == null ? 64 : input.trackingRange;
            bossSpec.xpAmount = input.xpAmount == null ? 20 : input.xpAmount;
            bossSpec.ranged = true;
            bossSpec.rangedItemType = projectileElementName;
            bossSpec.rangedAttackInterval = input.rangedAttackInterval == null ? 40 : input.rangedAttackInterval;
            bossSpec.rangedAttackRadius = input.rangedAttackRadius == null ? 16.0 : input.rangedAttackRadius;
            bossResult = BridgeAIBehavior.createAIBehavior(mcreator, bossElementName, bossSpec);
            trackCreated(workspace, createdElements, bossElementName);

            if (arrivalCommand != null) {
                procedureResults.put("arrival", BridgeProcedureAutomation.applyProcedureTemplate(mcreator,
                        bossElementName, "onInitialSpawn", arrivalProcedureName, "execute_command",
                        Map.of("command", arrivalCommand), false));
                trackCreated(workspace, createdElements, arrivalProcedureName);
            }
            if (auraCommand != null) {
                procedureResults.put("aura", BridgeProcedureAutomation.applyProcedureTemplate(mcreator,
                        bossElementName, "onMobTickUpdate", auraProcedureName, "execute_command",
                        Map.of("command", auraCommand), false));
                trackCreated(workspace, createdElements, auraProcedureName);
            }
        } catch (Exception e) {
            int rolledBack = rollbackCreatedElements(mcreator, createdElements, plannedElementNames, e);
            throw new IllegalStateException("Boss encounter creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        ModElement bossElement = workspace.getModElementByName(bossElementName);
        ModElement projectileElement = workspace.getModElementByName(projectileElementName);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("created", true);
        result.put("atomicRollback", true);
        result.put("encounterName", bossElementName);
        result.put("bossElementName", bossElementName);
        result.put("bossRegistryName", bossElement == null ? null : bossElement.getRegistryName());
        result.put("bossSummonCommand", bossElement == null ? null
                : "summon " + workspace.getWorkspaceSettings().getModID() + ":" + bossElement.getRegistryName() + " ~ ~ ~");
        result.put("projectileElementName", projectileElementName);
        result.put("projectileRegistryName", projectileElement == null ? null : projectileElement.getRegistryName());
        result.put("ranged", true);
        result.put("bossBar", true);
        result.put("procedures", procedureResults);
        result.put("procedureCount", procedureResults.size());
        result.put("projectile", projectileResult);
        result.put("boss", bossResult);
        return result;
    }

    private static void preflightReferencesAndRanges(MCreator mcreator, CreateBossEncounterTool.Args input) {
        Workspace workspace = mcreator.getWorkspace();
        if (input.texture == null || input.texture.isBlank())
            throw new IllegalArgumentException("texture must reference an imported entity texture");
        BridgeAIBehavior.requireEntityTexture(workspace, input.texture);
        if (input.model != null)
            BridgeAIBehavior.normalizeModel(workspace, input.model);
        BridgeAIBehavior.normalizeLimited("aiBase", input.aiBase == null || input.aiBase.isBlank() ? "Zombie" : input.aiBase, true);
        BridgeAIBehavior.normalizeLimited("mobCreatureType",
                input.mobCreatureType == null || input.mobCreatureType.isBlank() ? "UNDEAD" : input.mobCreatureType, false);
        BridgeAIBehavior.normalizeLimited("bossBarColor",
                input.bossBarColor == null || input.bossBarColor.isBlank() ? "PURPLE" : input.bossBarColor, false);
        BridgeAIBehavior.normalizeLimited("bossBarType",
                input.bossBarType == null || input.bossBarType.isBlank() ? "NOTCHED_10" : input.bossBarType, false);

        BridgeProjectile.requiredProjectileItem(workspace, input.projectileItem == null || input.projectileItem.isBlank()
                ? DEFAULT_PROJECTILE_ITEM : input.projectileItem);
        BridgeProjectile.validateDouble("power", input.projectilePower, 1);
        BridgeProjectile.validateDouble("damage", input.projectileDamage, 5);
        BridgeProjectile.validateInteger("knockback", input.projectileKnockback, 1);

        BridgeAIBehavior.validateInteger("health", input.health == null ? 120 : input.health);
        BridgeAIBehavior.validateInteger("attackStrength", input.attackStrength == null ? 6 : input.attackStrength);
        if (input.attackKnockback != null)
            BridgeAIBehavior.validateDouble("attackKnockback", input.attackKnockback);
        if (input.movementSpeed != null)
            BridgeAIBehavior.validateDouble("movementSpeed", input.movementSpeed);
        BridgeAIBehavior.validateInteger("followRange", input.followRange == null ? 32 : input.followRange);
        BridgeAIBehavior.validateDouble("knockbackResistance", input.knockbackResistance == null ? 0.5 : input.knockbackResistance);
        BridgeAIBehavior.validateDouble("armorBaseValue", input.armorBaseValue == null ? 4.0 : input.armorBaseValue);
        BridgeAIBehavior.validateInteger("trackingRange", input.trackingRange == null ? 64 : input.trackingRange);
        BridgeAIBehavior.validateInteger("xpAmount", input.xpAmount == null ? 20 : input.xpAmount);
        BridgeAIBehavior.validateInteger("rangedAttackInterval", input.rangedAttackInterval == null ? 40 : input.rangedAttackInterval);
        BridgeAIBehavior.validateDouble("rangedAttackRadius", input.rangedAttackRadius == null ? 16.0 : input.rangedAttackRadius);
    }

    private static String prepareUniqueElement(MCreator mcreator, String inputName, ModElementType<?> type, String field) {
        if (inputName == null || inputName.isBlank())
            throw new IllegalArgumentException(field + " must not be empty");
        String elementName = BridgeElementCreation.prepareNewElement(mcreator, inputName.trim(), type);
        if (mcreator.getWorkspace().getModElementByName(elementName) != null)
            throw new IllegalArgumentException(field + " resolves to an existing mod element: " + elementName);
        return elementName;
    }

    private static void validateDistinctNames(String... names) {
        Set<String> unique = new HashSet<>();
        for (String name : names) {
            if (name != null && !unique.add(name.toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("Boss encounter derived element names must be distinct; duplicate: " + name);
        }
    }

    private static @Nullable String optionalCommand(@Nullable String command, @Nullable String defaultValue, String field) {
        if (command == null)
            return defaultValue;
        if (command.isEmpty())
            return null;
        return validateCommand(command, field);
    }

    private static String validateCommand(String command, String field) {
        String trimmed = command.trim();
        if (trimmed.isEmpty())
            throw new IllegalArgumentException(field + " must not be blank; pass an empty string to disable an optional command");
        if (trimmed.length() > MAX_COMMAND_LENGTH)
            throw new IllegalArgumentException(field + " must not exceed " + MAX_COMMAND_LENGTH + " characters");
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (Character.isISOControl(c))
                throw new IllegalArgumentException(field + " must be a single server command without control characters or newlines");
        }
        return trimmed;
    }

    private static void trackCreated(Workspace workspace, List<ModElement> createdElements, String elementName) {
        ModElement element = workspace.getModElementByName(elementName);
        if (element == null)
            throw new IllegalStateException("Canonical creation did not produce expected element: " + elementName);
        if (!createdElements.contains(element))
            createdElements.add(element);
    }

    private static int rollbackCreatedElements(MCreator mcreator, List<ModElement> createdElements,
            List<String> plannedElementNames, Exception cause) {
        Workspace workspace = mcreator.getWorkspace();
        List<ModElement> rollbackElements = new ArrayList<>();
        for (int i = plannedElementNames.size() - 1; i >= 0; i--) {
            ModElement element = workspace.getModElementByName(plannedElementNames.get(i));
            if (element != null && !rollbackElements.contains(element))
                rollbackElements.add(element);
        }
        for (int i = createdElements.size() - 1; i >= 0; i--) {
            ModElement element = createdElements.get(i);
            if (!rollbackElements.contains(element))
                rollbackElements.add(element);
        }
        for (ModElement element : rollbackElements) {
            try {
                workspace.removeModElement(element);
            } catch (Exception rollbackFailure) {
                cause.addSuppressed(rollbackFailure);
            }
        }
        try {
            mcreator.getGenerator().generateBase(true);
        } catch (Exception rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
        try {
            ThreadUtil.runOnSwingThreadAndWait(mcreator::reloadWorkspaceTabContents);
        } catch (Exception rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
        return rollbackElements.size();
    }
}
