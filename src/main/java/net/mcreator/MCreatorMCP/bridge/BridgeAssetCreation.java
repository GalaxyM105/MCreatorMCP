package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.blockly.data.Dependency;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.parts.procedure.NumberProcedure;
import net.mcreator.element.parts.procedure.Procedure;
import net.mcreator.element.types.Particle;
import net.mcreator.generator.GeneratorFlavor;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.RegistryNameFixer;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.validation.validators.RegistryNameValidator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.util.FilenameUtilsPatched;
import net.mcreator.util.image.ImageUtils;
import net.mcreator.util.image.TiledImageUtils;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.SoundElement;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import javax.swing.ImageIcon;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Canonical high-level asset creation helpers exposed through MCreator's built-in MCP.
 */
final class BridgeAssetCreation {

    private static final String PARTICLE_SCALE_DEPENDENCIES = "x:number/y:number/z:number/world:world/age:number/scale:number";
    private static final String PARTICLE_ROTATION_DEPENDENCIES = "x:number/y:number/z:number/world:world/speedX:number/speedY:number/speedZ:number/angularVelocity:number/angularAcceleration:number/age:number";
    private static final String PARTICLE_EXPIRY_DEPENDENCIES = "x:number/y:number/z:number/world:world/age:number/onGround:logic";

    private BridgeAssetCreation() {
    }

    static Map<String, Object> createParticleEffect(MCreator mcreator, String elementNameInput, String textureInput,
            @Nullable Boolean animate, @Nullable Integer frameDuration, @Nullable Double width, @Nullable Double height,
            @Nullable Double scale, @Nullable String scaleProcedure, @Nullable Boolean fixedScale,
            @Nullable Double speedFactor, @Nullable Double gravity, @Nullable Integer maxAge,
            @Nullable Integer maxAgeDiff, @Nullable Double angularVelocity, @Nullable Double angularAcceleration,
            @Nullable Boolean canCollide, @Nullable Boolean alwaysShow, @Nullable Boolean emissiveRendering,
            @Nullable String rotationProvider, @Nullable String renderType, @Nullable String additionalExpiryCondition)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.PARTICLE))
            throw new IllegalArgumentException("The active generator does not support particle elements");
        if (workspace.getFolderManager().getTexturesFolder(TextureType.PARTICLE) == null)
            throw new IllegalArgumentException("The active generator does not support particle textures");
        if (scale != null && scaleProcedure != null && !scaleProcedure.isBlank())
            throw new IllegalArgumentException("Use either scale or scaleProcedure, not both");
        String elementName = BridgeElementCreation.prepareNewElement(mcreator, elementNameInput, ModElementType.PARTICLE);

        ModElement modElement = new ModElement(workspace, elementName, ModElementType.PARTICLE);
        Particle particle = new Particle(modElement);
        String texture = requireParticleTexture(workspace, textureInput);
        particle.texture = new TextureHolder(workspace, texture);
        particle.animate = animate != null && animate;
        particle.frameDuration = validateInteger("frameDuration", frameDuration, 1, 1, 100000);
        particle.width = validateDouble("width", width, 0.2, 0, 4096);
        particle.height = validateDouble("height", height, 0.2, 0, 4096);
        String scaleProcedureName = validateProcedure(workspace, scaleProcedure, "scaleProcedure", "number",
                PARTICLE_SCALE_DEPENDENCIES);
        double fixedScaleValue = validateDouble("scale", scale, 1, 0.1, 4096);
        particle.scale = new NumberProcedure(scaleProcedureName, fixedScaleValue);
        particle.fixedScale = fixedScale != null && fixedScale;
        particle.speedFactor = validateDouble("speedFactor", speedFactor, 1, -100, 100);
        particle.gravity = validateDouble("gravity", gravity, 0, -100, 100);
        particle.maxAge = validateInteger("maxAge", maxAge, 7, 0, 100000);
        particle.maxAgeDiff = validateInteger("maxAgeDiff", maxAgeDiff, 0, 0, 100000);
        particle.angularVelocity = validateDouble("angularVelocity", angularVelocity, 0, -100, 100);
        particle.angularAcceleration = validateDouble("angularAcceleration", angularAcceleration, 0, -100, 100);
        particle.canCollide = canCollide == null || canCollide;
        particle.alwaysShow = alwaysShow != null && alwaysShow;
        particle.emissiveRendering = emissiveRendering != null && emissiveRendering;
        particle.rotationProvider = procedureReference(workspace, rotationProvider, "rotationProvider", "vector",
                PARTICLE_ROTATION_DEPENDENCIES);
        particle.renderType = validateRenderType(renderType);
        particle.additionalExpiryCondition = procedureReference(workspace, additionalExpiryCondition,
                "additionalExpiryCondition", "logic", PARTICLE_EXPIRY_DEPENDENCIES);
        validateParticleTextureOutputCollisions(workspace, modElement, particle, texture);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("texture", texture);
        extra.put("renderType", particle.renderType);
        extra.put("animated", particle.animate);
        extra.put("scaleProcedure", scaleProcedureName);
        extra.put("fixedScale", particle.fixedScale);
        return BridgeElementCreation.storeNewElement(mcreator, modElement, particle, extra);
    }

    static Map<String, Object> createSoundEvent(MCreator mcreator, String soundNameInput, List<String> audioFiles,
            @Nullable String categoryInput, @Nullable String subtitleInput)
            throws InvocationTargetException, InterruptedException {
        AtomicReference<Map<String, Object>> result = new AtomicReference<>();
        AtomicReference<Exception> failure = new AtomicReference<>();
        BridgeWorkspaceMaintenance.runOnEdt(() -> {
            try {
                result.set(createSoundEventOnEdt(mcreator, soundNameInput, audioFiles, categoryInput, subtitleInput));
            } catch (Exception e) {
                failure.set(e);
            }
        });
        if (failure.get() != null) {
            if (failure.get() instanceof IllegalArgumentException illegalArgumentException)
                throw illegalArgumentException;
            throw new IllegalStateException("Failed to create sound event: " + failure.get().getMessage(), failure.get());
        }
        return result.get();
    }

    private static Map<String, Object> createSoundEventOnEdt(MCreator mcreator, String soundNameInput,
            List<String> audioFiles, @Nullable String categoryInput, @Nullable String subtitleInput) throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().hasBaseCoverage("sounds")
                || workspace.getFolderManager().getSoundsDir() == null)
            throw new IllegalArgumentException("The active generator does not support custom sounds");
        if (soundNameInput == null || soundNameInput.isBlank())
            throw new IllegalArgumentException("soundName must not be empty");
        validateSoundResourceName(soundNameInput);
        String soundName = RegistryNameFixer.fix(soundNameInput);
        if (soundName.isBlank())
            throw new IllegalArgumentException("soundName does not produce a valid resource name");
        boolean duplicate = workspace.getSoundElements().stream()
                .anyMatch(existing -> existing.getName().equalsIgnoreCase(soundName));
        if (duplicate)
            throw new IllegalArgumentException("Sound event already exists: " + soundName);
        if (workspace.getGeneratorConfiguration().getGeneratorFlavor().getBaseLanguage() == GeneratorFlavor.BaseLanguage.JAVA) {
            String soundJavaName = new SoundElement(soundName, List.of(), "", null).getJavaName();
            String collidingJavaName = workspace.getSoundElements().stream()
                    .filter(existing -> existing.getJavaName().equals(soundJavaName))
                    .map(SoundElement::getName).findFirst().orElse(null);
            if (collidingJavaName != null)
                throw new IllegalArgumentException("Sound event Java registration name collides with existing sound "
                        + collidingJavaName + ": " + soundName);
        }
        if (audioFiles == null || audioFiles.isEmpty())
            throw new IllegalArgumentException("audioFiles must contain at least one .ogg file");
        String category = validateSoundCategory(categoryInput);

        File soundsDir = workspace.getFolderManager().getSoundsDir();
        List<File> sources = new ArrayList<>();
        List<File> targets = new ArrayList<>();
        List<String> targetNames = new ArrayList<>();
        Set<String> uniqueTargetNames = new LinkedHashSet<>();
        for (int i = 0; i < audioFiles.size(); i++) {
            String rawPath = audioFiles.get(i);
            if (rawPath == null || rawPath.isBlank())
                throw new IllegalArgumentException("audioFiles[" + i + "] must not be empty");
            File source = new File(rawPath);
            if (!source.isFile())
                throw new IllegalArgumentException("audioFiles[" + i + "] file not found: " + rawPath);
            if (!source.getName().endsWith(".ogg"))
                throw new IllegalArgumentException("audioFiles[" + i + "] must use a lowercase .ogg extension: " + source.getName());
            String targetFileName = RegistryNameFixer.fix(source.getName());
            String targetBaseName = FilenameUtilsPatched.removeExtension(targetFileName);
            if (targetBaseName.isBlank() || !targetFileName.endsWith(".ogg"))
                throw new IllegalArgumentException("audioFiles[" + i + "] does not produce a valid sound file name: " + source.getName());
            if (!uniqueTargetNames.add(targetBaseName))
                throw new IllegalArgumentException("audioFiles contains duplicate normalized sound file name: " + targetBaseName);
            File target = new File(soundsDir, targetFileName);
            if (target.exists())
                throw new IllegalArgumentException("Sound file already exists in workspace: " + targetFileName);
            sources.add(source);
            targets.add(target);
            targetNames.add(targetBaseName);
        }

        String localizationKey = "subtitles." + soundName;
        String subtitle = subtitleInput;
        if (subtitle == null) {
            subtitle = workspace.getLanguageMap().getOrDefault("en_us", new LinkedHashMap<>()).get(localizationKey);
            if (subtitle == null)
                subtitle = "";
        }
        Files.createDirectories(soundsDir.toPath());
        List<File> copied = new ArrayList<>();
        try {
            for (int i = 0; i < sources.size(); i++) {
                Files.copy(sources.get(i).toPath(), targets.get(i).toPath());
                copied.add(targets.get(i));
            }
        } catch (IOException | RuntimeException e) {
            for (File file : copied) {
                try {
                    Files.deleteIfExists(file.toPath());
                } catch (IOException cleanupFailure) {
                    e.addSuppressed(cleanupFailure);
                }
            }
            throw e;
        }

        workspace.setLocalization(localizationKey, subtitle);
        workspace.addSoundElement(new SoundElement(soundName, targetNames, category, subtitle));
        mcreator.reloadWorkspaceTabContents();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("created", true);
        result.put("soundName", soundName);
        result.put("files", targetNames);
        result.put("category", category);
        result.put("subtitle", subtitle);
        result.put("localizationKey", localizationKey);
        result.put("copiedFiles", targets.stream().map(File::getAbsolutePath).toList());
        return result;
    }

    private static void validateParticleTextureOutputCollisions(Workspace workspace, ModElement modElement,
            Particle particle, String texture) throws IOException {
        File textureFolder = workspace.getFolderManager().getTexturesFolder(TextureType.PARTICLE);
        File source = workspace.getFolderManager().getTextureFile(texture, TextureType.PARTICLE);
        int tiles = particle.getTextureTileCount();
        List<File> outputs = new ArrayList<>();
        if (tiles <= 1) {
            outputs.add(new File(textureFolder, modElement.getRegistryName() + ".png"));
        } else {
            for (int i = 1; i <= tiles; i++)
                outputs.add(new File(textureFolder, modElement.getRegistryName() + "_" + i + ".png"));
        }
        for (int outputIndex = 0; outputIndex < outputs.size(); outputIndex++) {
            File output = outputs.get(outputIndex);
            if (output.isFile() && !output.getCanonicalFile().equals(source.getCanonicalFile())
                    && !isGeneratedOutputEquivalent(output, source, tiles <= 1 ? 0 : outputIndex + 1))
                throw new IllegalArgumentException("Particle generation would overwrite existing workspace texture: "
                        + output.getName() + "; rename the element or remove the conflicting texture first");
        }
    }

    private static boolean isGeneratedOutputEquivalent(File output, File source, int tileIndex) {
        try {
            if (tileIndex == 0)
                return Files.mismatch(source.toPath(), output.toPath()) == -1;

            BufferedImage outputImage = ImageIO.read(output);
            if (outputImage == null)
                return false;

            ImageIcon original = new ImageIcon(source.getAbsolutePath());
            int tileSize = original.getIconWidth();
            if (tileSize < 1 || original.getIconHeight() < tileIndex * tileSize)
                return false;
            TiledImageUtils tiledImage = new TiledImageUtils(ImageUtils.toBufferedImage(original.getImage()), tileSize,
                    tileSize);
            BufferedImage expectedTile = ImageUtils.toBufferedImage(tiledImage.getIcon(1, tileIndex).getImage());
            return samePixels(expectedTile, outputImage);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean samePixels(BufferedImage expected, BufferedImage actual) {
        if (expected.getWidth() != actual.getWidth() || expected.getHeight() != actual.getHeight())
            return false;
        for (int y = 0; y < expected.getHeight(); y++) {
            for (int x = 0; x < expected.getWidth(); x++) {
                if (expected.getRGB(x, y) != actual.getRGB(x, y))
                    return false;
            }
        }
        return true;
    }

    private static String requireParticleTexture(Workspace workspace, @Nullable String textureInput) {
        if (textureInput == null || textureInput.isBlank())
            throw new IllegalArgumentException("texture must reference an imported particle texture");
        String texture = textureInput.trim();
        if (texture.contains(":"))
            throw new IllegalArgumentException("texture must be a workspace particle texture, not an external texture: " + texture);
        if (texture.contains("/") || texture.contains("\\"))
            throw new IllegalArgumentException("texture must be a particle texture name, not a path: " + texture);
        if (workspace.getFolderManager().getTextureFile(texture, TextureType.PARTICLE).isFile())
            return texture;
        if (texture.toLowerCase(Locale.ROOT).endsWith(".png")) {
            String withoutExtension = FilenameUtilsPatched.removeExtension(texture);
            if (workspace.getFolderManager().getTextureFile(withoutExtension, TextureType.PARTICLE).isFile())
                return withoutExtension;
        }
        throw new IllegalArgumentException("Particle texture not found: " + texture);
    }

    private static @Nullable String validateProcedure(Workspace workspace, @Nullable String raw, String field,
            String expectedReturnType, String providedDependencies) {
        if (raw == null || raw.isBlank())
            return null;
        String name = stripCustomPrefix(raw.trim());
        ModElement procedureElement = workspace.getModElementByName(name);
        if (procedureElement == null)
            throw new IllegalArgumentException(field + " references missing procedure element: " + name);
        if (procedureElement.getType() != ModElementType.PROCEDURE)
            throw new IllegalArgumentException(field + " does not reference a procedure element: " + name);
        Procedure procedure = new Procedure(name);
        String returnType = procedure.getReturnValueType(workspace);
        if (!expectedReturnType.equals(returnType))
            throw new IllegalArgumentException(field + " must reference a " + expectedReturnType
                    + "-returning procedure element: " + name);
        Set<Dependency> provided = new HashSet<>(List.of(Dependency.fromString(providedDependencies)));
        List<String> missing = new ArrayList<>();
        for (Dependency dependency : procedure.getDependencies(workspace)) {
            if (!provided.contains(dependency))
                missing.add(dependency.name());
        }
        if (!missing.isEmpty())
            throw new IllegalArgumentException(field + " procedure " + name + " requires unavailable dependencies: "
                    + String.join(", ", missing));
        return name;
    }

    private static @Nullable Procedure procedureReference(Workspace workspace, @Nullable String raw, String field,
            String expectedReturnType, String providedDependencies) {
        String name = validateProcedure(workspace, raw, field, expectedReturnType, providedDependencies);
        return name == null ? null : new Procedure(name);
    }

    private static String stripCustomPrefix(String value) {
        return value.startsWith(NameMapper.MCREATOR_PREFIX) ? value.substring(NameMapper.MCREATOR_PREFIX.length()) : value;
    }

    private static String validateRenderType(@Nullable String renderType) {
        if (renderType == null || renderType.isBlank())
            return "OPAQUE";
        String normalized = renderType.trim().toUpperCase(Locale.ROOT);
        if (!normalized.equals("OPAQUE") && !normalized.equals("TRANSLUCENT"))
            throw new IllegalArgumentException("renderType must be OPAQUE or TRANSLUCENT");
        return normalized;
    }

    static void validateSoundResourceName(String soundName) {
        if (soundName.length() > 64)
            throw new IllegalArgumentException("soundName must be at most 64 characters");
        char[] chars = soundName.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            char c = chars[i];
            boolean validSeparator = c == '_' || c == '/' || c == '.' || c == '-';
            if (i == 0 && (!RegistryNameValidator.isLCLetterOrDigit(c) || Character.isDigit(c) || validSeparator))
                throw new IllegalArgumentException("soundName must start with a lowercase letter");
            if (!RegistryNameValidator.isLCLetterOrDigit(c) && !validSeparator)
                throw new IllegalArgumentException("soundName may only contain lowercase letters, digits, '_', '/', '.', and '-'");
        }
    }

    private static String validateSoundCategory(@Nullable String categoryInput) {
        List<DataListEntry> categories = new ArrayList<>(DataListLoader.loadDataList("soundcategories"));
        if (categories.isEmpty())
            throw new IllegalStateException("No sound categories are available in this MCreator installation");
        if (categoryInput == null || categoryInput.isBlank())
            return categories.get(0).getName();
        for (DataListEntry category : categories) {
            if (category.getName().equalsIgnoreCase(categoryInput.trim()))
                return category.getName();
        }
        throw new IllegalArgumentException("Unknown sound category: " + categoryInput + "; valid categories: "
                + String.join(", ", categories.stream().map(DataListEntry::getName).toList()));
    }

    private static double validateDouble(String field, @Nullable Double value, double defaultValue, double min, double max) {
        double result = value == null ? defaultValue : value;
        if (!Double.isFinite(result) || result < min || result > max)
            throw new IllegalArgumentException(field + " must be a finite number between " + min + " and " + max);
        return result;
    }

    private static int validateInteger(String field, @Nullable Integer value, int defaultValue, int min, int max) {
        int result = value == null ? defaultValue : value;
        if (result < min || result > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return result;
    }
}
