package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.BaseType;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.MobSpawnType;
import net.mcreator.element.parts.Sound;
import net.mcreator.element.types.LivingEntity;
import net.mcreator.element.types.interfaces.Numeric;
import net.mcreator.element.util.AnnotationUtils;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorFlavor;
import net.mcreator.generator.GeneratorWrapper;
import net.mcreator.ui.blockly.BlocklyEditorType;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.resources.Model;

import javax.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Canonical high-level LivingEntity AI creation and editing helpers.
 */
final class BridgeAIBehavior {

    private BridgeAIBehavior() {
    }

    static class Spec {
        @Nullable String texture;
        @Nullable String model;
        @Nullable String aiBase;
        @Nullable String mobBehaviourType;
        @Nullable String mobCreatureType;
        @Nullable Boolean hasAI;
        @Nullable Integer health;
        @Nullable Integer attackStrength;
        @Nullable Double attackKnockback;
        @Nullable Double movementSpeed;
        @Nullable Integer followRange;
        @Nullable Boolean isBoss;
        @Nullable String bossBarColor;
        @Nullable String bossBarType;
        @Nullable Double knockbackResistance;
        @Nullable Double armorBaseValue;
        @Nullable Integer trackingRange;
        @Nullable Integer xpAmount;
        @Nullable Boolean immuneToFire;
        @Nullable Boolean immuneToArrows;
        @Nullable Boolean immuneToFallDamage;
        @Nullable Boolean immuneToCactus;
        @Nullable Boolean immuneToDrowning;
        @Nullable Boolean immuneToLightning;
        @Nullable Boolean immuneToPotions;
        @Nullable Boolean immuneToPlayer;
        @Nullable Boolean immuneToExplosion;
        @Nullable Boolean immuneToTrident;
        @Nullable Boolean immuneToAnvil;
        @Nullable Boolean immuneToWither;
        @Nullable Boolean immuneToDragonBreath;
        @Nullable Boolean ranged;
        @Nullable String rangedAttackItem;
        @Nullable String rangedItemType;
        @Nullable Integer rangedAttackInterval;
        @Nullable Double rangedAttackRadius;
        @Nullable String aiTasksXml;
        @Nullable String booleanEntityDataName;
        @Nullable Boolean booleanEntityDataInitialValue;
        @Nullable Boolean spawnThisMob;
        @Nullable Integer spawningProbability;
        @Nullable Integer minGroupSize;
        @Nullable Integer maxGroupSize;
        @Nullable String mobSpawningType;
        @Nullable List<String> spawnBiomes;
        @Nullable Boolean doesDespawnWhenIdle;
        @Nullable Boolean spawnInDungeons;
    }

    static Map<String, Object> createAIBehavior(MCreator mcreator, String elementNameInput, Spec spec) throws Exception {
        return createAIBehavior(mcreator, elementNameInput, spec, null);
    }

    static Map<String, Object> createAIBehavior(MCreator mcreator, String elementNameInput, Spec spec,
            @Nullable List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.LIVINGENTITY))
            throw new IllegalArgumentException("The active generator does not support living entity elements");
        if (workspace.getFolderManager().getTexturesFolder(TextureType.ENTITY) == null)
            throw new IllegalArgumentException("The active generator does not support entity textures");
        validateSpecCombinations(spec);
        if (spec.texture == null || spec.texture.isBlank())
            throw new IllegalArgumentException("texture must reference an imported entity texture");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, elementNameInput, ModElementType.LIVINGENTITY);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.LIVINGENTITY);
        LivingEntity entity = new LivingEntity(modElement);
        applyCreationDefaults(workspace, entity, elementName);
        applySpec(workspace, entity, spec, true);
        validatePostState(workspace, entity);

        List<GeneratorFile> previewFiles = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, entity, "living entity");
        BridgeElementCreation.rejectExistingGeneratedOutputs(workspace, previewFiles, "living entity");
        Map<String, Object> extra = describeBehavior(entity);
        return BridgeElementCreation.storeNewElement(mcreator, modElement, entity, extra, createdElements);
    }

    static Map<String, Object> updateAIBehavior(MCreator mcreator, String elementName, Spec spec) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (elementName == null || elementName.isBlank())
            throw new IllegalArgumentException("elementName must not be empty");
        ModElement modElement = workspace.getModElementByName(elementName);
        if (modElement == null)
            throw new IllegalArgumentException("Element not found: " + elementName);
        if (modElement.getType() != ModElementType.LIVINGENTITY)
            throw new IllegalArgumentException("Element is not a living entity: " + elementName);
        validateSpecCombinations(spec);

        List<String> jsonValidationNotes = new ArrayList<>();
        BridgeElementLifecycle.GEResult result = BridgeElementLifecycle.updateExistingElement(mcreator, modElement, element -> {
            LivingEntity livingEntity = (LivingEntity) element;
            applySpec(workspace, livingEntity, spec, false);
            validatePostState(workspace, livingEntity);
        }, jsonValidationNotes::add);

        LivingEntity updated = (LivingEntity) result.generatableElement();
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("updated", true);
        response.put("elementName", modElement.getName());
        response.put("elementType", modElement.getType().getRegistryName());
        response.putAll(describeBehavior(updated));
        response.put("validationResults", BridgeElementLifecycle.validationSummary(result.validationResults()));
        if (!jsonValidationNotes.isEmpty())
            response.put("jsonValidationNotes", jsonValidationNotes);
        return response;
    }

    private static void applyCreationDefaults(Workspace workspace, LivingEntity entity, String elementName) {
        entity.mobName = humanize(elementName);
        entity.mobLabel = "";
        entity.mobModelName = "Biped";
        entity.mobModelTexture = "";
        entity.modelWidth = 0.6;
        entity.modelHeight = 1.8;
        entity.modelShadowSize = 0.5;
        entity.mountedYOffset = 0;
        entity.hasSpawnEgg = false;
        entity.isBoss = false;
        entity.bossBarColor = "PINK";
        entity.bossBarType = "PROGRESS";
        entity.equipmentMainHand = emptyItem(workspace);
        entity.equipmentOffHand = emptyItem(workspace);
        entity.equipmentHelmet = emptyItem(workspace);
        entity.equipmentBody = emptyItem(workspace);
        entity.equipmentLeggings = emptyItem(workspace);
        entity.equipmentBoots = emptyItem(workspace);
        entity.mobBehaviourType = "Mob";
        entity.mobCreatureType = "UNDEFINED";
        entity.attackStrength = 3;
        entity.attackKnockback = 0;
        entity.knockbackResistance = 0;
        entity.movementSpeed = 0.3;
        entity.stepHeight = 0.6;
        entity.armorBaseValue = 0;
        entity.trackingRange = 64;
        entity.followRange = 16;
        entity.health = 10;
        entity.xpAmount = 0;
        entity.inventorySize = 9;
        entity.inventoryStackSize = 99;
        entity.mobDrop = emptyItem(workspace);
        entity.livingSound = emptySound(workspace);
        entity.hurtSound = emptySound(workspace);
        entity.deathSound = emptySound(workspace);
        entity.stepSound = emptySound(workspace);
        entity.raidCelebrationSound = emptySound(workspace);
        entity.hasAI = true;
        entity.aiBase = "(none)";
        entity.aixml = AnnotationUtils.getBlocklyXMLDefaultValue(LivingEntity.class, "aixml");
        entity.ranged = false;
        entity.rangedAttackItem = emptyItem(workspace);
        entity.rangedItemType = "Default item";
        entity.rangedAttackInterval = 20;
        entity.rangedAttackRadius = 10;
        entity.spawnThisMob = false;
        entity.doesDespawnWhenIdle = false;
        entity.spawningProbability = 20;
        entity.mobSpawningType = new MobSpawnType(workspace, "monster");
        entity.minNumberOfMobsPerGroup = 4;
        entity.maxNumberOfMobsPerGroup = 4;
    }

    private static MItemBlock emptyItem(Workspace workspace) {
        return new MItemBlock(workspace, "");
    }

    private static Sound emptySound(Workspace workspace) {
        return new Sound(workspace, "");
    }

    private static void applySpec(Workspace workspace, LivingEntity entity, Spec spec, boolean creation) {
        if (spec.texture != null)
            entity.mobModelTexture = requireEntityTexture(workspace, spec.texture);
        if (spec.model != null) {
            entity.mobModelName = normalizeModel(workspace, spec.model);
            applyBuiltinModelDimensions(entity);
        }
        if (spec.aiBase != null)
            entity.aiBase = normalizeLimited("aiBase", spec.aiBase, true);
        if (spec.mobBehaviourType != null)
            entity.mobBehaviourType = normalizeLimited("mobBehaviourType", spec.mobBehaviourType, false);
        if (spec.mobCreatureType != null)
            entity.mobCreatureType = normalizeLimited("mobCreatureType", spec.mobCreatureType, false);
        if (spec.health != null)
            entity.health = validateInteger("health", spec.health);
        if (spec.attackStrength != null)
            entity.attackStrength = validateInteger("attackStrength", spec.attackStrength);
        if (spec.attackKnockback != null)
            entity.attackKnockback = validateDouble("attackKnockback", spec.attackKnockback);
        if (spec.movementSpeed != null)
            entity.movementSpeed = validateDouble("movementSpeed", spec.movementSpeed);
        if (spec.followRange != null)
            entity.followRange = validateInteger("followRange", spec.followRange);
        if (spec.isBoss != null)
            entity.isBoss = spec.isBoss;
        else if (hasBossBarConfiguration(spec))
            entity.isBoss = true;
        if (spec.bossBarColor != null)
            entity.bossBarColor = normalizeLimited("bossBarColor", spec.bossBarColor, false);
        if (spec.bossBarType != null)
            entity.bossBarType = normalizeLimited("bossBarType", spec.bossBarType, false);
        if (spec.knockbackResistance != null)
            entity.knockbackResistance = validateDouble("knockbackResistance", spec.knockbackResistance);
        if (spec.armorBaseValue != null)
            entity.armorBaseValue = validateDouble("armorBaseValue", spec.armorBaseValue);
        if (spec.trackingRange != null)
            entity.trackingRange = validateInteger("trackingRange", spec.trackingRange);
        if (spec.xpAmount != null)
            entity.xpAmount = validateInteger("xpAmount", spec.xpAmount);
        if (spec.immuneToFire != null)
            entity.immuneToFire = spec.immuneToFire;
        if (spec.immuneToArrows != null)
            entity.immuneToArrows = spec.immuneToArrows;
        if (spec.immuneToFallDamage != null)
            entity.immuneToFallDamage = spec.immuneToFallDamage;
        if (spec.immuneToCactus != null)
            entity.immuneToCactus = spec.immuneToCactus;
        if (spec.immuneToDrowning != null)
            entity.immuneToDrowning = spec.immuneToDrowning;
        if (spec.immuneToLightning != null)
            entity.immuneToLightning = spec.immuneToLightning;
        if (spec.immuneToPotions != null)
            entity.immuneToPotions = spec.immuneToPotions;
        if (spec.immuneToPlayer != null)
            entity.immuneToPlayer = spec.immuneToPlayer;
        if (spec.immuneToExplosion != null)
            entity.immuneToExplosion = spec.immuneToExplosion;
        if (spec.immuneToTrident != null)
            entity.immuneToTrident = spec.immuneToTrident;
        if (spec.immuneToAnvil != null)
            entity.immuneToAnvil = spec.immuneToAnvil;
        if (spec.immuneToWither != null)
            entity.immuneToWither = spec.immuneToWither;
        if (spec.immuneToDragonBreath != null)
            entity.immuneToDragonBreath = spec.immuneToDragonBreath;
        if (spec.rangedAttackInterval != null)
            entity.rangedAttackInterval = validateInteger("rangedAttackInterval", spec.rangedAttackInterval);
        if (spec.rangedAttackRadius != null)
            entity.rangedAttackRadius = validateDouble("rangedAttackRadius", spec.rangedAttackRadius);
        if (spec.rangedAttackItem != null)
            entity.rangedAttackItem = new MItemBlock(workspace,
                    BridgeGuiCreation.normalizeItemBlockReference(workspace, spec.rangedAttackItem, "rangedAttackItem"));
        if (spec.rangedItemType != null)
            entity.rangedItemType = normalizeRangedItemType(workspace, spec.rangedItemType);
        if (spec.ranged != null)
            entity.ranged = spec.ranged;
        else if (hasRangedConfiguration(spec))
            entity.ranged = true;
        if (spec.aiTasksXml != null) {
            validateAITasksXml(workspace, spec.aiTasksXml);
            entity.aixml = spec.aiTasksXml;
        } else if (creation && (entity.aixml == null || entity.aixml.isBlank())) {
            entity.aixml = AnnotationUtils.getBlocklyXMLDefaultValue(LivingEntity.class, "aixml");
        }
        if (spec.hasAI != null)
            entity.hasAI = spec.hasAI;
        else if (spec.aiBase != null || spec.aiTasksXml != null || Boolean.TRUE.equals(spec.ranged) || hasRangedConfiguration(spec))
            entity.hasAI = true;
        if (spec.spawnThisMob != null)
            entity.spawnThisMob = spec.spawnThisMob;
        if (spec.spawningProbability != null)
            entity.spawningProbability = validateBoundedInteger("spawningProbability", spec.spawningProbability, 1, 1000);
        if (spec.minGroupSize != null)
            entity.minNumberOfMobsPerGroup = validateBoundedInteger("minGroupSize", spec.minGroupSize, 1, 128);
        if (spec.maxGroupSize != null)
            entity.maxNumberOfMobsPerGroup = validateBoundedInteger("maxGroupSize", spec.maxGroupSize, 1, 128);
        if (spec.mobSpawningType != null)
            entity.mobSpawningType = new MobSpawnType(workspace, normalizeSpawningType(spec.mobSpawningType));
        if (spec.spawnBiomes != null)
            entity.restrictionBiomes = BridgeDimension.parseBiomes(workspace, spec.spawnBiomes, "spawnBiomes", false);
        if (spec.doesDespawnWhenIdle != null)
            entity.doesDespawnWhenIdle = spec.doesDespawnWhenIdle;
        if (spec.spawnInDungeons != null)
            entity.spawnInDungeons = spec.spawnInDungeons;
        if (spec.booleanEntityDataName != null) {
            if (!creation)
                throw new IllegalArgumentException("boolean entity data entries can only be created with a new living entity");
            String dataName = spec.booleanEntityDataName.trim();
            if (!net.mcreator.java.JavaConventions.isValidJavaIdentifier(dataName))
                throw new IllegalArgumentException("booleanEntityDataName must be a valid Java identifier");
            if (entity.entityDataEntries == null)
                entity.entityDataEntries = new ArrayList<>();
            for (net.mcreator.ui.minecraft.states.PropertyDataWithValue<?> entry : entity.entityDataEntries) {
                if (entry.property() instanceof net.mcreator.ui.minecraft.states.PropertyData.LogicType
                        && dataName.equals(entry.property().getName()))
                    throw new IllegalArgumentException("boolean entity data entry already exists: " + dataName);
            }
            entity.entityDataEntries.add(new net.mcreator.ui.minecraft.states.PropertyDataWithValue<>(
                    new net.mcreator.ui.minecraft.states.PropertyData.LogicType(dataName),
                    Boolean.TRUE.equals(spec.booleanEntityDataInitialValue)));
        }
    }

    private static void validateSpecCombinations(Spec spec) {
        if (Boolean.FALSE.equals(spec.hasAI) && (spec.aiBase != null || spec.aiTasksXml != null
                || Boolean.TRUE.equals(spec.ranged) || hasRangedConfiguration(spec)))
            throw new IllegalArgumentException("hasAI=false cannot be combined with AI base, tasks, or ranged behavior settings");
        if (Boolean.FALSE.equals(spec.ranged) && hasRangedConfiguration(spec))
            throw new IllegalArgumentException("ranged=false cannot be combined with ranged item or attack settings");
        if (Boolean.FALSE.equals(spec.isBoss) && hasBossBarConfiguration(spec))
            throw new IllegalArgumentException("isBoss=false cannot be combined with boss bar settings");
        if (Boolean.FALSE.equals(spec.hasAI) && (Boolean.TRUE.equals(spec.isBoss) || hasBossBarConfiguration(spec)))
            throw new IllegalArgumentException("hasAI=false cannot be combined with boss bar settings because boss bar progress is updated during AI server steps");
        if (Boolean.FALSE.equals(spec.spawnThisMob) && hasSpawnConfiguration(spec))
            throw new IllegalArgumentException("spawnThisMob=false cannot be combined with natural spawn settings");
    }

    static boolean hasSpawnConfiguration(Spec spec) {
        return spec.spawningProbability != null || spec.minGroupSize != null || spec.maxGroupSize != null
                || spec.mobSpawningType != null || spec.spawnBiomes != null || spec.doesDespawnWhenIdle != null
                || spec.spawnInDungeons != null;
    }

    private static int validateBoundedInteger(String field, int value, int min, int max) {
        if (value < min || value > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max + " (inclusive); got " + value);
        return value;
    }

    static final java.util.Set<String> SPAWNING_TYPES = java.util.Set.of("monster", "creature", "ambient", "axolotls",
            "undergroundWaterCreature", "waterCreature", "waterAmbient", "misc");

    static String normalizeSpawningType(String raw) {
        if (raw == null || raw.isBlank())
            throw new IllegalArgumentException("mobSpawningType must not be empty");
        String normalized = raw.trim();
        for (String candidate : SPAWNING_TYPES) {
            if (candidate.equalsIgnoreCase(normalized))
                return candidate;
        }
        throw new IllegalArgumentException("mobSpawningType must be one of " + SPAWNING_TYPES + "; got '" + raw + "'");
    }

    private static boolean hasBossBarConfiguration(Spec spec) {
        return spec.bossBarColor != null || spec.bossBarType != null;
    }

    private static void validateAITasksXml(Workspace workspace, String xml) {
        if (xml.isBlank())
            throw new IllegalArgumentException("aiTasksXml must not be blank when provided; omit it to keep the current AI tasks");
        Document document;
        try {
            document = BridgeDiagnostics.parseBlocklyXml(xml);
        } catch (Exception e) {
            throw new IllegalArgumentException("aiTasksXml is not well-formed Blockly XML");
        }
        if (!"xml".equals(document.getDocumentElement().getTagName()))
            throw new IllegalArgumentException("aiTasksXml must use a Blockly <xml> root element");

        Element container = null;
        int topLevelBlocks = 0;
        NodeList rootChildren = document.getDocumentElement().getChildNodes();
        for (int i = 0; i < rootChildren.getLength(); i++) {
            Node node = rootChildren.item(i);
            if (node instanceof Element element && ("block".equals(element.getTagName()) || "shadow".equals(element.getTagName()))) {
                topLevelBlocks++;
                if ("aitasks_container".equals(element.getAttribute("type")))
                    container = element;
            }
        }
        if (container == null || topLevelBlocks != 1)
            throw new IllegalArgumentException("aiTasksXml must contain exactly one top-level aitasks_container block");

        Set<String> supportedBlocks = workspace.getGeneratorStats().getBlocklyBlocks(BlocklyEditorType.AI_TASK);
        if (supportedBlocks == null) {
            workspace.getGeneratorStats().addBlocklyFolder(workspace.getGenerator().getGeneratorConfiguration(),
                    BlocklyEditorType.AI_TASK);
            supportedBlocks = workspace.getGeneratorStats().getBlocklyBlocks(BlocklyEditorType.AI_TASK);
        }
        if (supportedBlocks == null || supportedBlocks.isEmpty())
            throw new IllegalArgumentException("The active generator does not expose AI task Blockly blocks");
        validateBlockTypes(container, supportedBlocks);
    }

    private static void validateBlockTypes(Element parent, Set<String> supportedBlocks) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (!(node instanceof Element element))
                continue;
            if ("block".equals(element.getTagName()) || "shadow".equals(element.getTagName())) {
                String type = element.getAttribute("type");
                if (!"aitasks_container".equals(type) && !supportedBlocks.contains(type))
                    throw new IllegalArgumentException("aiTasksXml contains unsupported AI task block type: " + type);
            }
            validateBlockTypes(element, supportedBlocks);
        }
    }

    private static boolean hasRangedConfiguration(Spec spec) {
        return spec.rangedAttackItem != null || spec.rangedItemType != null || spec.rangedAttackInterval != null
                || spec.rangedAttackRadius != null;
    }

    private static void validatePostState(Workspace workspace, LivingEntity entity) {
        if (entity.mobModelTexture == null || entity.mobModelTexture.isBlank())
            throw new IllegalArgumentException("Living entity model texture is required");
        if (entity.isBoss && !entity.hasAI)
            throw new IllegalArgumentException("Boss bar entities require hasAI=true because boss bar progress is updated during AI server steps");
        validateEditorInvariantCombinations(entity);
        if (entity.hasAI) {
            if (entity.aixml == null || entity.aixml.isBlank())
                throw new IllegalArgumentException("AI-enabled living entities require AI task Blockly XML");
            if (hasDiscardedCustomAI(workspace, entity.aiBase, entity.aixml))
                throw new IllegalArgumentException("AI base '" + entity.aiBase
                        + "' does not support custom AI task XML in this generator; use a modifiable base such as Zombie or (none)");
        }
        if (entity.ranged && (entity.rangedItemType == null || "Default item".equals(entity.rangedItemType))) {
            if (entity.rangedAttackItem == null || entity.rangedAttackItem.isEmpty())
                throw new IllegalArgumentException("rangedAttackItem is required when ranged=true and rangedItemType is Default item");
            String itemReference = entity.rangedAttackItem.getUnmappedValue();
            if (itemReference != null && itemReference.startsWith("TAG:"))
                throw new IllegalArgumentException("rangedAttackItem must be a concrete item, not a tag");
        }
        if (entity.minNumberOfMobsPerGroup > entity.maxNumberOfMobsPerGroup)
            throw new IllegalArgumentException("minGroupSize must be less than or equal to maxGroupSize");
        if (entity.spawnThisMob && entity.spawningProbability < 1)
            throw new IllegalArgumentException("Naturally spawning entities require a positive spawningProbability");
        validateEntityRegistrationCollisions(workspace, entity);
    }

    static void validateEditorInvariantCombinations(LivingEntity entity) {
        if ("Raider".equals(entity.mobBehaviourType)) {
            if (!"(none)".equals(entity.aiBase))
                throw new IllegalArgumentException("mobBehaviourType Raider requires aiBase '(none)'; MCreator does not support custom AI bases for raiders");
            if (entity.breedable)
                throw new IllegalArgumentException("mobBehaviourType Raider cannot be combined with breedable=true");
        }
        if (entity.breedable) {
            if (!entity.hasAI)
                throw new IllegalArgumentException("breedable living entities require hasAI=true; MCreator forces AI on for breedable mobs");
            if (!"(none)".equals(entity.aiBase))
                throw new IllegalArgumentException("breedable living entities require aiBase '(none)'; MCreator does not support custom AI bases for breedable mobs");
        }
    }

    private static void validateEntityRegistrationCollisions(Workspace workspace, LivingEntity entity) {
        if (workspace.getGenerator().getGeneratorConfiguration().getGeneratorFlavor().getBaseLanguage() != GeneratorFlavor.BaseLanguage.JAVA)
            return;

        String ownRegistryName = entity.getModElement().getRegistryName();
        String ownProjectileRegistryName = generatesDefaultProjectile(entity) ? "projectile_" + ownRegistryName : null;
        for (ModElement existing : workspace.getModElements()) {
            if (existing == entity.getModElement() || existing.getName().equals(entity.getModElement().getName()))
                continue;
            if (!isEntityRegisteringElement(existing))
                continue;

            String existingRegistryName = existing.getRegistryName();
            if (ownRegistryName.equalsIgnoreCase(existingRegistryName))
                throw new IllegalArgumentException("Living entity registry id '" + ownRegistryName
                        + "' collides with existing entity element " + existing.getName());

            String existingProjectileRegistryName = null;
            if (existing.getType() == ModElementType.LIVINGENTITY
                    && existing.getGeneratableElement() instanceof LivingEntity livingEntity
                    && generatesDefaultProjectile(livingEntity))
                existingProjectileRegistryName = "projectile_" + existingRegistryName;

            if (existingProjectileRegistryName != null && ownRegistryName.equalsIgnoreCase(existingProjectileRegistryName))
                throw new IllegalArgumentException("Living entity registry id '" + ownRegistryName
                        + "' collides with the default projectile entity generated by " + existing.getName());

            if (ownProjectileRegistryName != null) {
                if (ownProjectileRegistryName.equalsIgnoreCase(existingRegistryName))
                    throw new IllegalArgumentException("Default projectile entity id '" + ownProjectileRegistryName
                            + "' collides with existing entity element " + existing.getName());
                if (existingProjectileRegistryName != null && ownProjectileRegistryName.equalsIgnoreCase(existingProjectileRegistryName))
                    throw new IllegalArgumentException("Default projectile entity id '" + ownProjectileRegistryName
                            + "' collides with the default projectile entity generated by " + existing.getName());
            }
        }
    }

    private static boolean isEntityRegisteringElement(ModElement element) {
        try {
            return element.getBaseTypesProvided().contains(BaseType.ENTITY);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean generatesDefaultProjectile(LivingEntity entity) {
        return entity.ranged && "Default item".equals(entity.rangedItemType) && entity.rangedAttackItem != null
                && !entity.rangedAttackItem.isEmpty();
    }

    private static boolean hasDiscardedCustomAI(Workspace workspace, String aiBase, String aiXml) {
        if (aiBase == null || aiXml == null || aiXml.isBlank())
            return false;
        try {
            List<?> unmodifiableAIBases = (List<?>) workspace.getGenerator().getGeneratorConfiguration()
                    .getDefinitionsProvider().getModElementDefinition(ModElementType.LIVINGENTITY)
                    .get("unmodifiable_ai_bases");
            return unmodifiableAIBases != null && unmodifiableAIBases.contains(aiBase) && !isDefaultAITasksXml(aiXml);
        } catch (Exception e) {
            return false;
        }
    }

    static boolean isDefaultAITasksXml(String aiXml) {
        String defaultXml = AnnotationUtils.getBlocklyXMLDefaultValue(LivingEntity.class, "aixml");
        if (aiXml.equals(defaultXml))
            return true;
        try {
            Document actual = BridgeDiagnostics.parseBlocklyXml(aiXml);
            Document expected = BridgeDiagnostics.parseBlocklyXml(defaultXml);
            removeNonSemanticXmlState(actual);
            removeNonSemanticXmlState(expected);
            return actual.getDocumentElement().isEqualNode(expected.getDocumentElement());
        } catch (Exception e) {
            return false;
        }
    }

    private static void removeNonSemanticXmlState(Node node) {
        if (node instanceof Element element) {
            element.removeAttribute("id");
            element.removeAttribute("x");
            element.removeAttribute("y");
            element.removeAttribute("deletable");
        }
        NodeList children = node.getChildNodes();
        for (int i = children.getLength() - 1; i >= 0; i--) {
            Node child = children.item(i);
            if (child.getNodeType() == Node.TEXT_NODE && child.getTextContent().isBlank())
                node.removeChild(child);
            else
                removeNonSemanticXmlState(child);
        }
    }

    static String requireEntityTexture(Workspace workspace, String textureInput) {
        String texture = textureInput.trim();
        if (texture.contains(":") || texture.contains("/") || texture.contains("\\"))
            throw new IllegalArgumentException("texture must be an entity texture name, not a path or external reference: " + texture);
        if (workspace.getFolderManager().getTextureFile(texture, TextureType.ENTITY).isFile())
            return texture + ".png";
        if (texture.toLowerCase(Locale.ROOT).endsWith(".png")) {
            String withoutExtension = texture.substring(0, texture.length() - 4);
            if (workspace.getFolderManager().getTextureFile(withoutExtension, TextureType.ENTITY).isFile())
                return withoutExtension + ".png";
        }
        File textureFile = workspace.getFolderManager().getTextureFile(texture, TextureType.ENTITY);
        throw new IllegalArgumentException("Entity texture not found: " + texture + " (" + textureFile.getAbsolutePath() + ")");
    }

    static void applyBuiltinModelDimensions(LivingEntity entity) {
        switch (entity.mobModelName) {
        case "Biped" -> setModelDimensions(entity, 0.6, 1.8);
        case "Chicken" -> setModelDimensions(entity, 0.4, 0.7);
        case "Cod" -> setModelDimensions(entity, 0.5, 0.3);
        case "Cow" -> setModelDimensions(entity, 0.9, 1.4);
        case "Creeper" -> setModelDimensions(entity, 0.6, 1.7);
        case "Ghast", "Slime" -> setModelDimensions(entity, 1.0, 1.0);
        case "Ocelot" -> setModelDimensions(entity, 0.6, 0.7);
        case "Pig" -> setModelDimensions(entity, 0.9, 0.9);
        case "Piglin", "Villager", "Witch" -> setModelDimensions(entity, 0.6, 1.95);
        case "Salmon" -> setModelDimensions(entity, 0.7, 0.4);
        case "Silverfish" -> setModelDimensions(entity, 0.4, 0.3);
        case "Spider" -> setModelDimensions(entity, 1.4, 0.9);
        default -> {
        }
        }
    }

    private static void setModelDimensions(LivingEntity entity, double width, double height) {
        entity.modelWidth = width;
        entity.modelHeight = height;
    }

    static String normalizeModel(Workspace workspace, String modelInput) {
        String model = modelInput.trim();
        if ("Default".equalsIgnoreCase(model))
            return "Biped";
        for (String builtin : AnnotationUtils.getLimitedOptionsList(LivingEntity.class, "mobModelName")) {
            if (builtin.equalsIgnoreCase(model))
                return builtin;
        }
        if (Model.getModelByParams(workspace, model, Model.Type.JAVA) != null)
            return model;
        throw new IllegalArgumentException("Unknown living entity model: " + modelInput
                + "; use a built-in model name or an imported compatible Java model");
    }

    static String normalizeLimited(String field, String value, boolean aiBase) {
        String input = value.trim();
        if (aiBase && "none".equalsIgnoreCase(input))
            return "(none)";
        for (String option : AnnotationUtils.getLimitedOptionsList(LivingEntity.class, field)) {
            if (option.equalsIgnoreCase(input))
                return option;
        }
        throw new IllegalArgumentException(field + " must be one of "
                + String.join(", ", AnnotationUtils.getLimitedOptionsList(LivingEntity.class, field)) + ": " + value);
    }

    private static String normalizeRangedItemType(Workspace workspace, String value) {
        String input = value.trim();
        if ("Default item".equalsIgnoreCase(input) || "default".equalsIgnoreCase(input))
            return "Default item";
        String plainName = input.startsWith("CUSTOM:") ? GeneratorWrapper.getElementPlainName(input) : input;
        ModElement element = workspace.getModElementByName(plainName);
        if (element == null) {
            String camel = toCamelCase(plainName);
            element = workspace.getModElementByName(camel);
        }
        if (element == null)
            throw new IllegalArgumentException("rangedItemType references missing projectile element: " + value);
        if (element.getType() != ModElementType.PROJECTILE)
            throw new IllegalArgumentException("rangedItemType must reference a projectile element or Default item: " + value);
        return element.getName();
    }

    static int validateInteger(String field, int value) {
        Numeric numeric = AnnotationUtils.getAnnotation(LivingEntity.class, field, Numeric.class);
        if (value < numeric.min() || value > numeric.max())
            throw new IllegalArgumentException(field + " must be between " + (int) numeric.min() + " and "
                    + (int) numeric.max());
        return value;
    }

    static double validateDouble(String field, double value) {
        Numeric numeric = AnnotationUtils.getAnnotation(LivingEntity.class, field, Numeric.class);
        if (!Double.isFinite(value) || value < numeric.min() || value > numeric.max())
            throw new IllegalArgumentException(field + " must be a finite number between " + numeric.min() + " and "
                    + numeric.max());
        return value;
    }

    private static Map<String, Object> describeBehavior(LivingEntity entity) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("mobModelName", entity.mobModelName);
        result.put("mobModelTexture", entity.mobModelTexture);
        result.put("modelWidth", entity.modelWidth);
        result.put("modelHeight", entity.modelHeight);
        result.put("hasAI", entity.hasAI);
        result.put("aiBase", entity.aiBase);
        result.put("mobBehaviourType", entity.mobBehaviourType);
        result.put("mobCreatureType", entity.mobCreatureType);
        result.put("health", entity.health);
        result.put("attackStrength", entity.attackStrength);
        result.put("attackKnockback", entity.attackKnockback);
        result.put("movementSpeed", entity.movementSpeed);
        result.put("followRange", entity.followRange);
        result.put("isBoss", entity.isBoss);
        result.put("bossBarColor", entity.bossBarColor);
        result.put("bossBarType", entity.bossBarType);
        result.put("knockbackResistance", entity.knockbackResistance);
        result.put("armorBaseValue", entity.armorBaseValue);
        result.put("trackingRange", entity.trackingRange);
        result.put("xpAmount", entity.xpAmount);
        result.put("immuneToFire", entity.immuneToFire);
        result.put("immuneToArrows", entity.immuneToArrows);
        result.put("immuneToFallDamage", entity.immuneToFallDamage);
        result.put("immuneToCactus", entity.immuneToCactus);
        result.put("immuneToDrowning", entity.immuneToDrowning);
        result.put("immuneToLightning", entity.immuneToLightning);
        result.put("immuneToPotions", entity.immuneToPotions);
        result.put("immuneToPlayer", entity.immuneToPlayer);
        result.put("immuneToExplosion", entity.immuneToExplosion);
        result.put("immuneToTrident", entity.immuneToTrident);
        result.put("immuneToAnvil", entity.immuneToAnvil);
        result.put("immuneToWither", entity.immuneToWither);
        result.put("immuneToDragonBreath", entity.immuneToDragonBreath);
        result.put("ranged", entity.ranged);
        result.put("rangedAttackItem", entity.rangedAttackItem == null ? "" : entity.rangedAttackItem.getUnmappedValue());
        result.put("rangedItemType", entity.rangedItemType);
        result.put("rangedAttackInterval", entity.rangedAttackInterval);
        result.put("rangedAttackRadius", entity.rangedAttackRadius);
        return result;
    }

    private static String humanize(String elementName) {
        return elementName.replaceAll("(?<!^)(?=[A-Z])", " ");
    }

    private static String toCamelCase(String value) {
        StringBuilder result = new StringBuilder();
        boolean capitalize = true;
        for (char c : value.toCharArray()) {
            if (Character.isLetterOrDigit(c)) {
                result.append(capitalize ? Character.toUpperCase(c) : c);
                capitalize = false;
            } else {
                capitalize = true;
            }
        }
        return result.toString();
    }
}
