package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.GeneratableElement;
import net.mcreator.element.ModElementType;
import net.mcreator.java.JavaConventions;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.action.impl.workspace.resources.AnimationImportActions;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.resources.Model;
import org.jboss.forge.roaster.Roaster;
import org.jboss.forge.roaster.model.source.FieldSource;
import org.jboss.forge.roaster.model.source.JavaClassSource;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class BridgeAnimation {

    private static final long MAX_ANIMATION_SOURCE_BYTES = 1024 * 1024;

    private BridgeAnimation() {
    }

    static Map<String, Object> importAnimation(MCreator mcreator, ImportAnimationTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        if (!mcreator.getGeneratorStats().hasBaseCoverage("model_animations_java"))
            throw new IllegalArgumentException("Java model animations are not supported by the current generator");

        File sourceFile = requireSourceFile(input.sourcePath);
        String source = Files.readString(sourceFile.toPath());
        ParsedAnimation parsed = validateAnimationSource(source);
        String canonicalName = canonicalAnimationClassName(parsed.className());

        File animationsDir = mcreator.getFolderManager().getModelAnimationsDir();
        File targetFile = new File(animationsDir, canonicalName + ".java");
        if (targetFile.exists())
            throw new IllegalArgumentException("Animation already exists: " + canonicalName);
        Path nearestExistingParent = nearestExistingParent(targetFile.toPath());
        if (!Files.isDirectory(nearestExistingParent) || !Files.isWritable(nearestExistingParent))
            throw new IllegalArgumentException("The workspace model animations path is not a writable directory");

        boolean animationsDirMissing = !Files.exists(animationsDir.toPath(), LinkOption.NOFOLLOW_LINKS);
        try {
            String importedName = AnimationImportActions.importJavaModelAnimation(null, mcreator.getWorkspace(),
                    parsed.normalizedSource());
            if (importedName == null || importedName.isBlank())
                throw new IllegalStateException("Canonical animation importer did not return an animation name");
            if (!canonicalName.equals(importedName)) {
                Files.deleteIfExists(new File(animationsDir, importedName + ".java").toPath());
                throw new IllegalStateException("Canonical animation importer returned unexpected name " + importedName);
            }
            if (!targetFile.isFile() || targetFile.length() == 0)
                throw new IllegalStateException("Canonical animation importer did not create a non-empty animation file");

            net.mcreator.workspace.resources.Animation resource = findAnimationResource(mcreator.getWorkspace(),
                    canonicalName);
            if (resource == null)
                throw new IllegalStateException("Imported animation is not visible as a canonical workspace resource");
            if (resource.getSubanimations().isEmpty())
                throw new IllegalStateException("Imported animation has no parseable AnimationDefinition fields");

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("imported", true);
            result.put("animationName", canonicalName);
            result.put("sourceClassName", parsed.className());
            result.put("renamed", !canonicalName.equals(parsed.className()));
            result.put("sourcePath", sourceFile.getAbsolutePath());
            result.put("path", targetFile.getAbsolutePath());
            result.put("subanimations", List.copyOf(resource.getSubanimations()));
            result.put("subanimationCount", resource.getSubanimations().size());
            return result;
        } catch (Exception e) {
            try {
                Files.deleteIfExists(targetFile.toPath());
                if (animationsDirMissing)
                    Files.deleteIfExists(animationsDir.toPath());
            } catch (Exception rollbackFailure) {
                e.addSuppressed(rollbackFailure);
            }
            throw e;
        }
    }

    static Map<String, Object> bindAnimation(MCreator mcreator, BindAnimationTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        if (!mcreator.getGeneratorStats().hasBaseCoverage("model_animations_java"))
            throw new IllegalArgumentException("Java model animations are not supported by the current generator");

        ModElement target = BridgeElementLifecycle.requireElement(mcreator,
                input.elementName == null ? null : input.elementName.trim());
        String animationName = normalizeAnimationName(input.animationName);
        net.mcreator.workspace.resources.Animation resource = requireAnimationResource(mcreator.getWorkspace(),
                animationName);
        String subanimation = normalizeSubanimation(input.subanimation, animationName, resource.getSubanimations());
        String animationReference = "CUSTOM:" + animationName + "." + subanimation;
        double speed = validateSpeed(input.speed);
        boolean walking = input.walking != null && input.walking;
        double amplitude = validateAmplitude(input.amplitude);

        boolean livingEntityTarget = target.getType() == ModElementType.LIVINGENTITY;
        if (!livingEntityTarget && Boolean.TRUE.equals(input.walking))
            throw new IllegalArgumentException("walking is only valid for LivingEntity animation targets");
        if (!livingEntityTarget && input.amplitude != null)
            throw new IllegalArgumentException("amplitude is only valid for LivingEntity animation targets");
        if (livingEntityTarget && !walking && input.amplitude != null && amplitude != 1.0)
            throw new IllegalArgumentException("amplitude is only meaningful when walking=true");

        GeneratableElement current = target.getGeneratableElement();
        if (current == null)
            throw new IllegalArgumentException("Element has no generatable data: " + target.getName());
        validateAnimatableTarget(mcreator, target, current);

        BridgeElementLifecycle.GEResult validationResult = BridgeElementLifecycle.updateExistingElement(mcreator, target,
                element -> {
                    validateAnimatableTarget(mcreator, target, element);
                    if (element instanceof net.mcreator.element.types.LivingEntity livingEntity) {
                        if (livingEntity.animations == null)
                            livingEntity.animations = new ArrayList<>();
                        for (net.mcreator.element.types.LivingEntity.AnimationEntry existing : livingEntity.animations) {
                            if (hasAnimationReference(existing.animation, animationReference))
                                throw new IllegalArgumentException(
                                        "Element already binds animation " + animationReference);
                        }
                        net.mcreator.element.types.LivingEntity.AnimationEntry entry =
                                new net.mcreator.element.types.LivingEntity.AnimationEntry();
                        entry.animation = new net.mcreator.element.parts.Animation(mcreator.getWorkspace(),
                                animationReference);
                        entry.speed = speed;
                        entry.walking = walking;
                        entry.amplitude = amplitude;
                        livingEntity.animations.add(entry);
                    } else if (element instanceof net.mcreator.element.types.Block block) {
                        if (block.animations == null)
                            block.animations = new ArrayList<>();
                        for (net.mcreator.element.types.Block.AnimationEntry existing : block.animations) {
                            if (hasAnimationReference(existing.animation, animationReference))
                                throw new IllegalArgumentException(
                                        "Element already binds animation " + animationReference);
                        }
                        net.mcreator.element.types.Block.AnimationEntry entry =
                                new net.mcreator.element.types.Block.AnimationEntry();
                        entry.animation = new net.mcreator.element.parts.Animation(mcreator.getWorkspace(),
                                animationReference);
                        entry.speed = speed;
                        block.animations.add(entry);
                    } else if (element instanceof net.mcreator.element.types.Item item) {
                        if (item.animations == null)
                            item.animations = new ArrayList<>();
                        for (net.mcreator.element.types.Item.AnimationEntry existing : item.animations) {
                            if (hasAnimationReference(existing.animation, animationReference))
                                throw new IllegalArgumentException(
                                        "Element already binds animation " + animationReference);
                        }
                        net.mcreator.element.types.Item.AnimationEntry entry =
                                new net.mcreator.element.types.Item.AnimationEntry();
                        entry.animation = new net.mcreator.element.parts.Animation(mcreator.getWorkspace(),
                                animationReference);
                        entry.speed = speed;
                        item.animations.add(entry);
                    } else {
                        throw new IllegalArgumentException("elementName must reference a LivingEntity, Block, or Item element");
                    }
                }, null);

        int entryCount = animationEntryCount(validationResult.generatableElement());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("bound", true);
        result.put("elementName", target.getName());
        result.put("elementType", target.getType().getRegistryName());
        result.put("animationName", animationName);
        result.put("subanimation", subanimation);
        result.put("animationReference", animationReference);
        result.put("animationPath", resource.getFile().getAbsolutePath());
        result.put("speed", speed);
        if (livingEntityTarget) {
            result.put("walking", walking);
            result.put("amplitude", amplitude);
        }
        result.put("animationEntryCount", entryCount);
        result.put("validationResults", BridgeElementLifecycle.validationSummary(validationResult.validationResults()));
        return result;
    }

    private static File requireSourceFile(String rawPath) {
        if (rawPath == null || rawPath.isBlank())
            throw new IllegalArgumentException("sourcePath must not be empty");
        File sourceFile = new File(rawPath).getAbsoluteFile();
        if (!sourceFile.isFile())
            throw new IllegalArgumentException("Animation source file not found: " + sourceFile);
        if (!sourceFile.getName().endsWith(".java"))
            throw new IllegalArgumentException("sourcePath must reference a .java animation source file");
        if (!Files.isReadable(sourceFile.toPath()))
            throw new IllegalArgumentException("Animation source file is not readable: " + sourceFile);
        if (sourceFile.length() == 0)
            throw new IllegalArgumentException("Animation source file must not be empty");
        if (sourceFile.length() > MAX_ANIMATION_SOURCE_BYTES)
            throw new IllegalArgumentException("Animation source file exceeds 1 MiB");
        return sourceFile;
    }

    private static ParsedAnimation validateAnimationSource(String source) {
        if (source == null || source.isBlank())
            throw new IllegalArgumentException("Animation source must not be empty");
        if (!source.contains("AnimationDefinition") || !source.contains("AnimationChannel"))
            throw new IllegalArgumentException("Animation source must contain AnimationDefinition and AnimationChannel keyframes");

        JavaClassSource classSource;
        try {
            classSource = (JavaClassSource) Roaster.parse(source);
            classSource.toString();
        } catch (Exception e) {
            throw new IllegalArgumentException("Animation source is not a parseable Java class", e);
        }
        String className = classSource.getName();
        if (!JavaConventions.isValidJavaIdentifier(className))
            throw new IllegalArgumentException("Animation class name is not a valid Java identifier: " + className);
        if (!classSource.isPublic())
            throw new IllegalArgumentException("Animation class must be public so generated renderers can access it");

        List<String> definitionFields = new ArrayList<>();
        for (FieldSource<JavaClassSource> field : classSource.getFields()) {
            if (field.getType() != null && field.getType().getName().contains("AnimationDefinition")) {
                if (!field.isPublic() || !field.isStatic())
                    throw new IllegalArgumentException("AnimationDefinition field " + field.getName()
                            + " must be public static so generated renderers can access it");
                String initializer = field.getLiteralInitializer();
                if (initializer == null || initializer.isBlank() || "null".equals(initializer.trim()))
                    throw new IllegalArgumentException("AnimationDefinition field " + field.getName()
                            + " must be initialized to a non-null AnimationDefinition");
                definitionFields.add(field.getName());
            }
        }
        if (definitionFields.isEmpty())
            throw new IllegalArgumentException("Animation source must define at least one AnimationDefinition field");
        return new ParsedAnimation(className, definitionFields, classSource.toString());
    }

    private static String canonicalAnimationClassName(String className) {
        return className.contains("Animation") ? className : "Animations" + className;
    }

    static String normalizeAnimationName(String rawName) {
        if (rawName == null || rawName.isBlank())
            throw new IllegalArgumentException("animationName must not be empty");
        String name = rawName.trim();
        if (name.endsWith(".java"))
            name = name.substring(0, name.length() - 5);
        if (name.isEmpty() || name.length() > 128 || !JavaConventions.isValidJavaIdentifier(name))
            throw new IllegalArgumentException("animationName must be a canonical Java animation class name without .java");
        return name;
    }

    static String normalizeSubanimation(String rawSubanimation, String animationName, List<String> available) {
        if (available == null || available.isEmpty())
            throw new IllegalArgumentException("Animation " + animationName + " has no parseable subanimations");
        if (rawSubanimation == null || rawSubanimation.isBlank()) {
            if (available.size() == 1)
                return available.get(0);
            throw new IllegalArgumentException("subanimation is required because animation " + animationName
                    + " contains multiple subanimations: " + String.join(", ", available));
        }

        String subanimation = rawSubanimation.trim();
        if (subanimation.startsWith("CUSTOM:"))
            subanimation = subanimation.substring("CUSTOM:".length());
        int separator = subanimation.indexOf('.');
        if (separator >= 0) {
            String owner = subanimation.substring(0, separator);
            if (!animationName.equals(owner))
                throw new IllegalArgumentException("subanimation owner " + owner + " does not match animationName "
                        + animationName);
            subanimation = subanimation.substring(separator + 1);
        }
        if (!JavaConventions.isValidJavaIdentifier(subanimation))
            throw new IllegalArgumentException("subanimation must be a valid Java AnimationDefinition field name");
        if (!available.contains(subanimation))
            throw new IllegalArgumentException("Subanimation " + subanimation + " not found in animation " + animationName
                    + "; available: " + String.join(", ", available));
        return subanimation;
    }

    static double validateSpeed(Double rawSpeed) {
        double speed = rawSpeed == null ? 1.0 : rawSpeed;
        if (!Double.isFinite(speed) || speed < 0 || speed > 100)
            throw new IllegalArgumentException("speed must be a finite number from 0 to 100");
        return speed;
    }

    static double validateAmplitude(Double rawAmplitude) {
        double amplitude = rawAmplitude == null ? 1.0 : rawAmplitude;
        if (!Double.isFinite(amplitude) || amplitude < 0 || amplitude > 1000)
            throw new IllegalArgumentException("amplitude must be a finite number from 0 to 1000");
        return amplitude;
    }

    private static net.mcreator.workspace.resources.Animation requireAnimationResource(Workspace workspace,
            String animationName) {
        net.mcreator.workspace.resources.Animation resource = findAnimationResource(workspace, animationName);
        if (resource == null)
            throw new IllegalArgumentException("Java animation not found in the workspace animations folder: " + animationName);
        return resource;
    }

    private static net.mcreator.workspace.resources.Animation findAnimationResource(Workspace workspace,
            String animationName) {
        for (net.mcreator.workspace.resources.Animation animation
                : net.mcreator.workspace.resources.Animation.getAnimations(workspace)) {
            if (animation.getName().equals(animationName))
                return animation;
        }
        return null;
    }

    private static void validateAnimatableTarget(MCreator mcreator, ModElement target, GeneratableElement element) {
        if (element instanceof net.mcreator.element.types.LivingEntity) {
            return;
        }
        if (element instanceof net.mcreator.element.types.Block block) {
            requireJavaRenderTarget(mcreator.getWorkspace(), block.customModelName, block.renderType, 4, "Block");
            return;
        }
        if (element instanceof net.mcreator.element.types.Item item) {
            requireJavaRenderTarget(mcreator.getWorkspace(), item.customModelName, item.renderType, 3, "Item");
            return;
        }
        throw new IllegalArgumentException("elementName must reference a LivingEntity, Block, or Item element");
    }

    private static void requireJavaRenderTarget(Workspace workspace, String customModelName, int renderType,
            int expectedRenderType, String targetKind) {
        if (renderType != expectedRenderType)
            throw new IllegalArgumentException(targetKind
                    + " animation targets must already use a JAVA custom model render type; bind a Java custom model first");
        if (customModelName == null || customModelName.isBlank())
            throw new IllegalArgumentException(targetKind + " animation target has no custom Java model name");
        String modelName = customModelName.split(":", 2)[0];
        if (Model.getModelByParams(workspace, modelName, Model.Type.JAVA) == null)
            throw new IllegalArgumentException(targetKind + " animation target references missing JAVA model: " + modelName);
    }

    private static boolean hasAnimationReference(net.mcreator.element.parts.Animation animation, String reference) {
        return animation != null && reference.equals(animation.getUnmappedValue());
    }

    private static int animationEntryCount(GeneratableElement element) {
        if (element instanceof net.mcreator.element.types.LivingEntity livingEntity)
            return livingEntity.animations == null ? 0 : livingEntity.animations.size();
        if (element instanceof net.mcreator.element.types.Block block)
            return block.animations == null ? 0 : block.animations.size();
        if (element instanceof net.mcreator.element.types.Item item)
            return item.animations == null ? 0 : item.animations.size();
        return 0;
    }

    private static Path nearestExistingParent(Path path) {
        Path current = path.getParent();
        while (current != null && !Files.exists(current, LinkOption.NOFOLLOW_LINKS))
            current = current.getParent();
        return current == null ? path.getRoot() : current;
    }

    private record ParsedAnimation(String className, List<String> definitionFields, String normalizedSource) {
    }
}
