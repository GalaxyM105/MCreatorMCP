package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.ModElementType;
import net.mcreator.java.JavaConventions;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.component.util.ThreadUtil;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import java.io.File;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Atomic orchestration of canonical animation import/generation, living-entity creation,
 * and animation binding.
 */
final class BridgeAnimatedCreature {

    private BridgeAnimatedCreature() {
    }

    static Map<String, Object> createAnimatedCreature(MCreator mcreator, CreateAnimatedCreatureTool.Args input)
            throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (workspace == null)
            throw new IllegalStateException("No workspace is currently open");
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.LIVINGENTITY))
            throw new IllegalArgumentException("Animated creatures require a generator that supports living entity elements");
        if (!mcreator.getGeneratorStats().hasBaseCoverage("model_animations_java"))
            throw new IllegalArgumentException("Animated creatures require a generator that supports Java model animations");

        String creatureName = BridgeBossEncounter.prepareUniqueElement(mcreator, input.creatureName,
                ModElementType.LIVINGENTITY, "creatureName");
        BridgeAIBehavior.requireEntityTexture(workspace, input.texture);
        String modelName = input.model == null ? null : BridgeAIBehavior.normalizeModel(workspace, input.model);
        validateSyncedDataConditionInput(input);

        AnimationPlan plan = planAnimation(mcreator, input, creatureName, modelName);
        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        boolean importedByThisCall = false;
        boolean animationsDirMissing = false;
        String importedAnimationName = null;
        GeneratedAnimationSnapshot generatedAnimationSnapshot = null;
        try {
            String animationName = plan.existingAnimationName();
            Map<String, Object> importResult = null;
            if (!plan.useExistingAnimation()) {
                File animationsDir = mcreator.getFolderManager().getModelAnimationsDir();
                animationsDirMissing = !Files.exists(animationsDir.toPath(), LinkOption.NOFOLLOW_LINKS);
                if (plan.generatedSource() != null) {
                    importResult = BridgeAnimation.importAnimationSource(mcreator, plan.generatedSource(),
                            "generated:" + plan.preset());
                } else {
                    ImportAnimationTool.Args importArgs = new ImportAnimationTool.Args();
                    importArgs.sourcePath = plan.sourcePath();
                    importResult = BridgeAnimation.importAnimation(mcreator, importArgs);
                }
                importedByThisCall = true;
                importedAnimationName = String.valueOf(importResult.get("animationName"));
                animationName = importedAnimationName;
                generatedAnimationSnapshot = GeneratedAnimationSnapshot.capture(workspace, importedAnimationName);
            }

            net.mcreator.workspace.resources.Animation animationResource = BridgeAnimation.requireAnimationResource(workspace,
                    animationName);
            String subanimation = BridgeAnimation.normalizeSubanimation(input.subanimation, animationName,
                    List.copyOf(animationResource.getSubanimations()));

            BridgeAIBehavior.Spec spec = behaviorSpec(input);
            Map<String, Object> creatureResult = BridgeAIBehavior.createAIBehavior(mcreator, creatureName, spec,
                    createdElements);

            BindAnimationTool.Args bindArgs = new BindAnimationTool.Args();
            bindArgs.elementName = creatureName;
            bindArgs.animationName = animationName;
            bindArgs.subanimation = subanimation;
            bindArgs.speed = input.speed;
            bindArgs.walking = input.walking;
            bindArgs.amplitude = input.amplitude;
            bindArgs.conditionProcedure = input.conditionProcedure;
            bindArgs.syncedDataCondition = input.syncedDataCondition;
            bindArgs.updateExisting = false;
            Map<String, Object> bindResult = BridgeAnimation.bindAnimation(mcreator, bindArgs);

            ModElement creatureElement = workspace.getModElementByName(creatureName);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("created", true);
            result.put("atomicRollback", true);
            result.put("creatureName", creatureName);
            result.put("elementName", creatureName);
            result.put("elementType", ModElementType.LIVINGENTITY.getRegistryName());
            result.put("creatureRegistryName", creatureElement == null ? null : creatureElement.getRegistryName());
            result.put("summonCommand", creatureElement == null ? null
                    : "summon " + workspace.getWorkspaceSettings().getModID() + ":" + creatureElement.getRegistryName()
                            + " ~ ~ ~");
            result.put("animationName", animationName);
            result.put("subanimation", subanimation);
            result.put("animationReference", "CUSTOM:" + animationName + "." + subanimation);
            result.put("animationSource", plan.useExistingAnimation() ? "existing"
                    : plan.generatedSource() != null ? "generated" : "imported");
            if (plan.generatedSource() != null) {
                result.put("animationPreset", plan.preset());
                result.put("animationTargetPart", plan.targetPart());
            }
            if (importResult != null)
                result.put("animationImport", importResult);
            result.put("creature", creatureResult);
            result.put("animationBinding", bindResult);
            return result;
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            boolean animationRolledBack = importedByThisCall
                    && rollbackImportedAnimation(mcreator, importedAnimationName, animationsDirMissing,
                            generatedAnimationSnapshot, e);
            throw new IllegalStateException("Animated creature creation failed; rolled back " + rolledBack
                    + " created element(s)" + (animationRolledBack ? " and the imported animation" : "")
                    + ": " + e.getMessage(), e);
        }
    }

    private static AnimationPlan planAnimation(MCreator mcreator, CreateAnimatedCreatureTool.Args input, String creatureName,
            String modelName) throws Exception {
        boolean hasExisting = input.animationName != null;
        boolean hasSource = input.animationSourcePath != null;
        boolean hasPreset = input.animationPreset != null;
        boolean hasTargetPart = input.animationTargetPart != null;
        if (hasExisting && input.animationName.isBlank())
            throw new IllegalArgumentException("animationName must not be blank when provided");
        if (hasSource && input.animationSourcePath.isBlank())
            throw new IllegalArgumentException("animationSourcePath must not be blank when provided");
        if (hasPreset && input.animationPreset.isBlank())
            throw new IllegalArgumentException("animationPreset must not be blank when provided");
        if (hasTargetPart && input.animationTargetPart.isBlank())
            throw new IllegalArgumentException("animationTargetPart must not be blank when provided");
        if (hasTargetPart && (hasExisting || hasSource))
            throw new IllegalArgumentException("animationTargetPart is only valid when generating a new animation");
        if (hasExisting && hasSource)
            throw new IllegalArgumentException("animationName and animationSourcePath are mutually exclusive");
        if (hasExisting && hasPreset)
            throw new IllegalArgumentException("animationPreset is only valid when generating a new animation; omit animationName");
        if (hasSource && hasPreset)
            throw new IllegalArgumentException("animationPreset is only valid when generating a new animation; omit animationSourcePath");

        if (hasExisting) {
            String animationName = BridgeAnimation.normalizeAnimationName(input.animationName);
            net.mcreator.workspace.resources.Animation resource = BridgeAnimation.requireAnimationResource(
                    mcreator.getWorkspace(), animationName);
            BridgeAnimation.normalizeSubanimation(input.subanimation, animationName, List.copyOf(resource.getSubanimations()));
            return AnimationPlan.existing(animationName);
        }
        if (hasSource) {
            File sourceFile = BridgeAnimation.requireSourceFile(input.animationSourcePath);
            String source = Files.readString(sourceFile.toPath());
            String canonicalName = BridgeAnimation.canonicalAnimationClassName(
                    BridgeAnimation.validateAnimationSource(source).className());
            rejectStaleGeneratedAnimationOutput(mcreator.getWorkspace(), canonicalName);
            return AnimationPlan.imported(sourceFile.getAbsolutePath());
        }

        String preset = input.animationPreset == null ? "pulse" : input.animationPreset.trim().toLowerCase(Locale.ROOT);
        if (!preset.equals("pulse") && !preset.equals("spin"))
            throw new IllegalArgumentException("animationPreset must be pulse or spin");
        String animationName = creatureName + "Animation";
        if (!JavaConventions.isValidJavaIdentifier(animationName))
            throw new IllegalArgumentException("Generated animation class name is not a valid Java identifier: " + animationName);
        File target = new File(mcreator.getFolderManager().getModelAnimationsDir(), animationName + ".java");
        if (target.exists())
            throw new IllegalArgumentException("Generated animation already exists: " + animationName
                    + "; pass animationName to reuse an existing animation or choose a different creatureName");
        rejectStaleGeneratedAnimationOutput(mcreator.getWorkspace(), animationName);
        String targetPart = normalizeAnimationTargetPart(input.animationTargetPart, modelName);
        return AnimationPlan.generated(preset, targetPart, buildGeneratedAnimationSource(animationName, preset, targetPart));
    }

    private static void rejectStaleGeneratedAnimationOutput(Workspace workspace, String animationName) {
        File generated = generatedAnimationOutput(workspace, animationName);
        if (generated.isFile())
            throw new IllegalArgumentException("Generated animation output already exists without the canonical animation resource: "
                    + generated.getAbsolutePath() + "; remove the stale generated file or choose a different animation");
    }

    private static File generatedAnimationOutput(Workspace workspace, String animationName) {
        String packagePath = workspace.getWorkspaceSettings().getModElementsPackage().replace('.', File.separatorChar);
        return new File(workspace.getFolderManager().getWorkspaceFolder(),
                "src/main/java/" + packagePath + "/client/model/animations/" + animationName + ".java");
    }

    private static String normalizeAnimationTargetPart(String raw, String modelName) {
        if (raw == null)
            return defaultAnimationTargetPart(modelName);
        String target = raw.trim();
        if (target.length() > 64 || !target.matches("[A-Za-z0-9_]+"))
            throw new IllegalArgumentException("animationTargetPart must contain only letters, digits, and underscores, up to 64 characters");
        return target;
    }

    private static String defaultAnimationTargetPart(String modelName) {
        if ("Spider".equals(modelName))
            return "body0";
        if ("Slime".equals(modelName))
            return "cube";
        if ("Salmon".equals(modelName))
            return "body_front";
        if ("Silverfish".equals(modelName))
            return "segment2";
        return "body";
    }

    private static String buildGeneratedAnimationSource(String className, String preset, String targetPart) {
        String field = preset.toUpperCase(Locale.ROOT);
        if ("spin".equals(preset)) {
            return "public class " + className + " {\n"
                    + "    public static final net.minecraft.client.animation.AnimationDefinition " + field
                    + " = net.minecraft.client.animation.AnimationDefinition.Builder.withLength(2.0f).looping()\n"
                    + "        .addAnimation(\"" + targetPart + "\", new net.minecraft.client.animation.AnimationChannel(net.minecraft.client.animation.AnimationChannel.Targets.ROTATION,\n"
                    + "            new net.minecraft.client.animation.Keyframe(0.0f, net.minecraft.client.animation.KeyframeAnimations.degreeVec(0.0f, 0.0f, 0.0f), net.minecraft.client.animation.AnimationChannel.Interpolations.LINEAR),\n"
                    + "            new net.minecraft.client.animation.Keyframe(1.0f, net.minecraft.client.animation.KeyframeAnimations.degreeVec(0.0f, 180.0f, 0.0f), net.minecraft.client.animation.AnimationChannel.Interpolations.LINEAR),\n"
                    + "            new net.minecraft.client.animation.Keyframe(2.0f, net.minecraft.client.animation.KeyframeAnimations.degreeVec(0.0f, 360.0f, 0.0f), net.minecraft.client.animation.AnimationChannel.Interpolations.LINEAR)))\n"
                    + "        .build();\n"
                    + "}\n";
        }
        return "public class " + className + " {\n"
                + "    public static final net.minecraft.client.animation.AnimationDefinition " + field
                + " = net.minecraft.client.animation.AnimationDefinition.Builder.withLength(1.0f).looping()\n"
                + "        .addAnimation(\"" + targetPart + "\", new net.minecraft.client.animation.AnimationChannel(net.minecraft.client.animation.AnimationChannel.Targets.SCALE,\n"
                + "            new net.minecraft.client.animation.Keyframe(0.0f, net.minecraft.client.animation.KeyframeAnimations.scaleVec(1.0f, 1.0f, 1.0f), net.minecraft.client.animation.AnimationChannel.Interpolations.LINEAR),\n"
                + "            new net.minecraft.client.animation.Keyframe(0.5f, net.minecraft.client.animation.KeyframeAnimations.scaleVec(1.35f, 1.35f, 1.35f), net.minecraft.client.animation.AnimationChannel.Interpolations.LINEAR),\n"
                + "            new net.minecraft.client.animation.Keyframe(1.0f, net.minecraft.client.animation.KeyframeAnimations.scaleVec(1.0f, 1.0f, 1.0f), net.minecraft.client.animation.AnimationChannel.Interpolations.LINEAR)))\n"
                + "        .build();\n"
                + "}\n";
    }

    private static BridgeAIBehavior.Spec behaviorSpec(CreateAnimatedCreatureTool.Args input) {
        BridgeAIBehavior.Spec spec = new BridgeAIBehavior.Spec();
        spec.texture = input.texture;
        spec.model = input.model;
        spec.aiBase = input.aiBase;
        spec.mobBehaviourType = input.mobBehaviourType;
        spec.mobCreatureType = input.mobCreatureType;
        spec.hasAI = input.hasAI;
        spec.health = input.health;
        spec.attackStrength = input.attackStrength;
        spec.attackKnockback = input.attackKnockback;
        spec.movementSpeed = input.movementSpeed;
        spec.followRange = input.followRange;
        spec.isBoss = input.isBoss;
        spec.bossBarColor = input.bossBarColor;
        spec.bossBarType = input.bossBarType;
        spec.knockbackResistance = input.knockbackResistance;
        spec.armorBaseValue = input.armorBaseValue;
        spec.trackingRange = input.trackingRange;
        spec.xpAmount = input.xpAmount;
        spec.immuneToFire = input.immuneToFire;
        spec.immuneToArrows = input.immuneToArrows;
        spec.immuneToFallDamage = input.immuneToFallDamage;
        spec.immuneToCactus = input.immuneToCactus;
        spec.immuneToDrowning = input.immuneToDrowning;
        spec.immuneToLightning = input.immuneToLightning;
        spec.immuneToPotions = input.immuneToPotions;
        spec.immuneToPlayer = input.immuneToPlayer;
        spec.immuneToExplosion = input.immuneToExplosion;
        spec.immuneToTrident = input.immuneToTrident;
        spec.immuneToAnvil = input.immuneToAnvil;
        spec.immuneToWither = input.immuneToWither;
        spec.immuneToDragonBreath = input.immuneToDragonBreath;
        spec.ranged = input.ranged;
        spec.rangedAttackItem = input.rangedAttackItem;
        spec.rangedItemType = input.rangedItemType;
        spec.rangedAttackInterval = input.rangedAttackInterval;
        spec.rangedAttackRadius = input.rangedAttackRadius;
        spec.aiTasksXml = input.aiTasksXml;
        if (input.syncedDataCondition != null) {
            spec.booleanEntityDataName = input.syncedDataCondition;
            spec.booleanEntityDataInitialValue = input.syncedDataConditionInitialValue;
        }
        return spec;
    }

    private static void validateSyncedDataConditionInput(CreateAnimatedCreatureTool.Args input) {
        if (input.conditionProcedure != null && input.syncedDataCondition != null)
            throw new IllegalArgumentException("conditionProcedure and syncedDataCondition are mutually exclusive");
        if (input.syncedDataConditionInitialValue != null && input.syncedDataCondition == null)
            throw new IllegalArgumentException("syncedDataConditionInitialValue is only valid when syncedDataCondition is provided");
        if (input.syncedDataCondition != null) {
            if (input.syncedDataCondition.isBlank())
                throw new IllegalArgumentException("syncedDataCondition must not be blank when provided");
            input.syncedDataCondition = input.syncedDataCondition.trim();
            if (!JavaConventions.isValidJavaIdentifier(input.syncedDataCondition))
                throw new IllegalArgumentException("syncedDataCondition must be a valid Java identifier because it is created as entity data");
        }
    }

    private static boolean rollbackImportedAnimation(MCreator mcreator, String animationName, boolean animationsDirMissing,
            GeneratedAnimationSnapshot generatedAnimationSnapshot, Exception cause) {
        if (animationName == null || animationName.isBlank())
            return false;
        boolean removed = false;
        try {
            File animationsDir = mcreator.getFolderManager().getModelAnimationsDir();
            removed = Files.deleteIfExists(new File(animationsDir, animationName + ".java").toPath());
            if (animationsDirMissing) {
                try {
                    Files.deleteIfExists(animationsDir.toPath());
                } catch (DirectoryNotEmptyException ignored) {
                    // Another animation appeared concurrently; keep the directory.
                }
            }
            if (generatedAnimationSnapshot != null)
                generatedAnimationSnapshot.restore();
            ThreadUtil.runOnSwingThreadAndWait(mcreator::reloadWorkspaceTabContents);
        } catch (Exception rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
        return removed;
    }

    private record GeneratedAnimationSnapshot(File file, boolean existedBefore, byte[] previousContents) {
        static GeneratedAnimationSnapshot capture(Workspace workspace, String animationName) throws Exception {
            File generated = generatedAnimationOutput(workspace, animationName);
            boolean existed = generated.isFile();
            return new GeneratedAnimationSnapshot(generated, existed, existed ? Files.readAllBytes(generated.toPath()) : null);
        }

        void restore() throws Exception {
            if (existedBefore) {
                Files.createDirectories(file.getParentFile().toPath());
                Files.write(file.toPath(), previousContents);
            } else {
                Files.deleteIfExists(file.toPath());
            }
        }
    }

    private record AnimationPlan(boolean useExistingAnimation, String existingAnimationName, String sourcePath,
            String preset, String targetPart, String generatedSource) {
        static AnimationPlan existing(String animationName) {
            return new AnimationPlan(true, animationName, null, null, null, null);
        }

        static AnimationPlan imported(String sourcePath) {
            return new AnimationPlan(false, null, sourcePath, null, null, null);
        }

        static AnimationPlan generated(String preset, String targetPart, String generatedSource) {
            return new AnimationPlan(false, null, null, preset, targetPart, generatedSource);
        }
    }
}
