package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.AttributeEntry;
import net.mcreator.element.parts.AttributeModifierEntry;
import net.mcreator.element.parts.ParticleEntry;
import net.mcreator.element.parts.Sound;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.types.PotionEffect;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorUtils;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class BridgePotionEffect {

    private static final Set<String> CATEGORIES = Set.of("BENEFICIAL", "HARMFUL", "NEUTRAL");
    private static final Set<String> OPERATIONS = Set.of("ADD_VALUE", "ADD_MULTIPLIED_BASE", "ADD_MULTIPLIED_TOTAL");
    private static final String DEFAULT_COLOR = "#4CCB8A";

    private BridgePotionEffect() {
    }

    static Map<String, Object> createPotionEffect(MCreator mcreator, CreatePotionEffectTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.POTIONEFFECT))
            throw new IllegalArgumentException("The active generator does not support potion-effect elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName,
                ModElementType.POTIONEFFECT);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.POTIONEFFECT);
        Preflight preflight = preflight(workspace, input, elementName, modElement.getRegistryName());
        PotionEffect effect = buildPotionEffect(workspace, modElement, preflight);
        List<GeneratorFile> preview = previewGeneratedOutputs(mcreator, effect);
        validateExpectedOutputs(modElement, preview);

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("displayName", effect.effectName);
        extra.put("category", effect.mobEffectCategory);
        extra.put("instant", effect.isInstant);
        extra.put("color", colorHex(effect.color));
        extra.put("iconTexture", preflight.icon().textureName());
        extra.put("effectIcon", displayWorkspacePath(workspace, preflight.icon().targetFile()));
        extra.put("renderInInventory", effect.renderStatusInInventory);
        extra.put("renderInHUD", effect.renderStatusInHUD);
        extra.put("curedByHoney", effect.isCuredbyHoney);
        extra.put("attributeModifierCount", effect.modifiers.size());
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));
        Map<String, Object> creationResult;
        try {
            creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, effect, extra,
                    createdElements);
            verifyGeneratedOutputs(preview);
            verifyManagedPotionEffectOutputs(mcreator, modElement, effect, preview);
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            try {
                cleanupCopiedIcon(preflight.icon());
            } catch (IOException cleanupFailure) {
                e.addSuppressed(cleanupFailure);
            }
            throw new IllegalStateException("Basic potion-effect creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        String effectId = workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName();
        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll(creationResult);
        result.put("atomicRollback", true);
        result.put("effectId", effectId);
        result.put("giveCommand", effect.isInstant ? "effect give @p " + effectId
                : "effect give @p " + effectId + " 60 0");
        result.put("clearCommand", "effect clear @p " + effectId);
        return result;
    }

    private record ModifierPlan(String attribute, double amount, String operation) {
    }

    private record IconPlan(String textureName, File sourceFile, File targetFile, boolean copiesToTarget,
            String contentHash) {
    }

    private record Preflight(String displayName, IconPlan icon, Color color, @Nullable String particle,
            @Nullable String sound, boolean instant, String category, boolean renderInInventory,
            boolean renderInHUD, boolean curedByHoney, List<ModifierPlan> modifiers) {
    }

    private static Preflight preflight(Workspace workspace, CreatePotionEffectTool.Args input, String elementName,
            String registryName) {
        String displayName = displayName(input.displayName, elementName);
        validateText("displayName", displayName, 256);
        Color color = parseColor(input.color == null || input.color.isBlank() ? DEFAULT_COLOR : input.color);
        boolean instant = input.instant != null && input.instant;
        boolean curedByHoney = input.curedByHoney != null && input.curedByHoney;
        boolean renderInInventory = input.renderInInventory == null || input.renderInInventory;
        boolean renderInHUD = input.renderInHUD == null || input.renderInHUD;
        List<ModifierPlan> modifiers = modifiers(workspace, input.attributeModifiers);

        if (instant) {
            if (input.particle != null && !input.particle.isBlank())
                throw new IllegalArgumentException("particle is not used by the generator for instant effects");
            if (curedByHoney)
                throw new IllegalArgumentException("curedByHoney is ineffective for instant effects because they do not persist");
            if (!modifiers.isEmpty())
                throw new IllegalArgumentException("attributeModifiers are ineffective for instant effects because they do not persist");
            if (input.renderInInventory != null && !input.renderInInventory)
                throw new IllegalArgumentException("renderInInventory=false is ineffective for instant effects because they do not persist");
            if (input.renderInHUD != null && !input.renderInHUD)
                throw new IllegalArgumentException("renderInHUD=false is ineffective for instant effects because they do not persist");
        }

        String particle = null;
        if (input.particle != null && !input.particle.isBlank())
            particle = BridgeBiome.normalizeMappableReference(workspace, input.particle, "particle",
                    ElementUtil.loadAllParticles(workspace), "particles", 1, "particle");
        String sound = null;
        if (input.onAddedSound != null && !input.onAddedSound.isBlank())
            sound = BridgeBiome.normalizeMappableReference(workspace, input.onAddedSound, "onAddedSound",
                    ElementUtil.loadAllSounds(workspace), "sounds", 0, "sound");
        IconPlan icon = iconTexture(workspace, input.iconTexture, registryName);
        return new Preflight(displayName, icon, color, particle, sound, instant,
                validateChoiceCaseInsensitive("category", input.category, "NEUTRAL", CATEGORIES),
                renderInInventory, renderInHUD, curedByHoney, modifiers);
    }

    private static PotionEffect buildPotionEffect(Workspace workspace, ModElement modElement, Preflight preflight) {
        PotionEffect effect = new PotionEffect(modElement);
        effect.effectName = preflight.displayName();
        effect.icon = new TextureHolder(workspace, preflight.icon().textureName());
        effect.color = preflight.color();
        effect.particle = preflight.particle() == null ? null : new ParticleEntry(workspace, preflight.particle());
        effect.onAddedSound = preflight.sound() == null ? null : new Sound(workspace, preflight.sound());
        effect.isInstant = preflight.instant();
        effect.mobEffectCategory = preflight.category();
        effect.renderStatusInInventory = preflight.renderInInventory();
        effect.renderStatusInHUD = preflight.renderInHUD();
        effect.isCuredbyHoney = preflight.curedByHoney();
        effect.modifiers = new ArrayList<>();
        for (ModifierPlan plan : preflight.modifiers()) {
            AttributeModifierEntry modifier = new AttributeModifierEntry();
            modifier.attribute = new AttributeEntry(workspace, plan.attribute());
            modifier.amount = plan.amount();
            modifier.operation = plan.operation();
            effect.modifiers.add(modifier);
        }
        return effect;
    }

    private static List<ModifierPlan> modifiers(Workspace workspace,
            @Nullable List<CreatePotionEffectTool.AttributeModifierSpec> input) {
        if (input == null || input.isEmpty())
            return List.of();
        if (input.size() > 10)
            throw new IllegalArgumentException("attributeModifiers supports at most 10 entries");
        List<ModifierPlan> result = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        for (int i = 0; i < input.size(); i++) {
            CreatePotionEffectTool.AttributeModifierSpec spec = input.get(i);
            String field = "attributeModifiers[" + i + "]";
            if (spec == null)
                throw new IllegalArgumentException(field + " must not be null");
            if (spec.attribute == null || spec.attribute.isBlank())
                throw new IllegalArgumentException(field + ".attribute must not be blank");
            if (spec.amount == null)
                throw new IllegalArgumentException(field + ".amount is required");
            if (!Double.isFinite(spec.amount) || spec.amount < -1024 || spec.amount > 1024)
                throw new IllegalArgumentException(field + ".amount must be finite and between -1024 and 1024");
            String attribute = BridgeBiome.normalizeMappableReference(workspace, spec.attribute,
                    field + ".attribute", ElementUtil.loadAllAttributes(workspace), "attributes", 1, "attribute");
            if (!unique.add(attribute.toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("attributeModifiers contains duplicate attribute: " + spec.attribute);
            String operation = validateChoiceCaseInsensitive(field + ".operation", spec.operation, "ADD_VALUE", OPERATIONS);
            result.add(new ModifierPlan(attribute, spec.amount, operation));
        }
        return result;
    }

    private static IconPlan iconTexture(Workspace workspace, @Nullable String input, String registryName) {
        if (!TextureType.EFFECT.isSupported(workspace))
            throw new IllegalArgumentException("The active generator does not support potion-effect icon textures");
        String value = input == null || input.isBlank() ? registryName : input.trim();
        if (value.endsWith(".png"))
            value = value.substring(0, value.length() - 4);
        if (value.isEmpty() || value.contains("/") || value.contains("\\") || value.contains(":"))
            throw new IllegalArgumentException("iconTexture must be a simple workspace effect texture name without .png: " + input);
        TextureHolder holder = new TextureHolder(workspace, value);
        File textureFile;
        try {
            textureFile = holder.toFile(TextureType.EFFECT);
        } catch (IOException e) {
            throw new IllegalArgumentException("iconTexture could not be resolved: " + input, e);
        }
        if (!workspace.getFolderManager().isFileInWorkspace(textureFile))
            throw new IllegalArgumentException("iconTexture resolves outside the workspace: " + input);
        if (!textureFile.isFile())
            throw new IllegalArgumentException("iconTexture does not exist in workspace effect textures: " + value
                    + "; create it first with mcpext_create_texture_set using type effect");
        String contentHash;
        try {
            contentHash = sha256File(textureFile);
            BufferedImage image = ImageIO.read(textureFile);
            if (image == null || image.getWidth() < 1 || image.getHeight() < 1)
                throw new IllegalArgumentException("iconTexture is not a readable non-empty PNG image: " + input);
        } catch (IOException e) {
            throw new IllegalArgumentException("iconTexture is not a readable PNG image: " + input, e);
        }
        File targetFile = workspace.getFolderManager().getTextureFile(registryName, TextureType.EFFECT);
        boolean copiesToTarget = !sameFile(textureFile, targetFile);
        if (copiesToTarget && targetFile.exists())
            throw new IllegalArgumentException("canonical potion-effect icon target already exists and would be overwritten: "
                    + displayWorkspacePath(workspace, targetFile));
        return new IconPlan(value, textureFile, targetFile, copiesToTarget, contentHash);
    }

    private static boolean sameFile(File first, File second) {
        try {
            return first.getCanonicalFile().equals(second.getCanonicalFile());
        } catch (IOException e) {
            return first.toPath().toAbsolutePath().normalize().equals(second.toPath().toAbsolutePath().normalize());
        }
    }

    private static void cleanupCopiedIcon(IconPlan icon) throws IOException {
        if (!icon.copiesToTarget() || !icon.targetFile().isFile())
            return;
        if (sha256File(icon.targetFile()).equals(icon.contentHash()))
            Files.deleteIfExists(icon.targetFile().toPath());
    }

    private static String sha256File(File file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
        byte[] buffer = new byte[8192];
        try (InputStream input = Files.newInputStream(file.toPath())) {
            int read;
            while ((read = input.read(buffer)) >= 0)
                digest.update(buffer, 0, read);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, PotionEffect effect) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, effect,
                "basic potion effect");
        if (files.isEmpty())
            throw new IllegalArgumentException("The active generator emits no output for basic potion-effect elements");
        BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), files, "basic potion effect");
        return files;
    }

    private static void validateExpectedOutputs(ModElement modElement, List<GeneratorFile> preview) {
        boolean effectJava = false;
        for (GeneratorFile file : preview) {
            if ((modElement.getName() + "MobEffect.java").equals(file.getFile().getName()))
                effectJava = true;
        }
        if (!effectJava)
            throw new IllegalArgumentException("The active generator does not emit the expected potion-effect Java output");
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Basic potion-effect generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Basic potion-effect generated-output verification failed; generated content differs from canonical generation preview: "
                        + target.getAbsolutePath());
        }
    }

    private static boolean generatedContentsEqual(GeneratorFile file, String actual) {
        String expected = file.contents();
        if (expected.equals(actual))
            return true;
        if (file.writer() == GeneratorFile.Writer.JAVA)
            return javaTokenStream(stripOrganizedImports(expected)).equals(javaTokenStream(stripOrganizedImports(actual)));
        return false;
    }

    private static String stripOrganizedImports(String source) {
        return source.replaceAll("(?m)^\\s*import\\s+[^;]+;\\s*\\R?", "");
    }

    private static List<String> javaTokenStream(String source) {
        List<String> tokens = new ArrayList<>();
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*|\\d+|\\S")
                .matcher(source);
        while (matcher.find())
            tokens.add(matcher.group());
        return tokens;
    }

    private static void verifyManagedPotionEffectOutputs(MCreator mcreator, ModElement modElement,
            PotionEffect effect, List<GeneratorFile> preview) throws IOException {
        File effectJava = null;
        for (GeneratorFile file : preview) {
            if ((modElement.getName() + "MobEffect.java").equals(file.getFile().getName()))
                effectJava = file.getFile();
        }
        if (effectJava == null || !effectJava.isFile())
            throw new IllegalStateException("Basic potion-effect generated-output verification failed; missing generated effect Java");
        String source = Files.readString(effectJava.toPath());
        if (!source.contains("MobEffectCategory." + effect.mobEffectCategory)
                || !source.contains(String.valueOf(effect.color.getRGB())))
            throw new IllegalStateException("Basic potion-effect generated-output verification failed; generated category or color does not match the canonical definition");
        int expectedModifierCalls = effect.modifiers.size();
        int actualModifierCalls = countOccurrences(source, "this.addAttributeModifier(");
        if (actualModifierCalls != expectedModifierCalls)
            throw new IllegalStateException("Basic potion-effect generated-output verification failed; expected "
                    + expectedModifierCalls + " attribute modifier calls but found " + actualModifierCalls);
        if ((effect.onAddedSound != null && !effect.onAddedSound.isEmpty()) != source.contains("withSoundOnAdded"))
            throw new IllegalStateException("Basic potion-effect generated-output verification failed; generated on-added sound hook does not match the canonical definition");
        boolean generatedCustomParticle = source.contains("mobEffectInstance ->") || source.contains("createParticleOptions");
        if ((effect.particle != null && !effect.isInstant) != generatedCustomParticle)
            throw new IllegalStateException("Basic potion-effect generated-output verification failed; generated custom particle output does not match the canonical definition");
        if (effect.hasCustomRenderer() != source.contains("registerMobEffectExtensions"))
            throw new IllegalStateException("Basic potion-effect generated-output verification failed; generated render visibility hook does not match the canonical definition");
        boolean generatedHoneyCure = source.contains("modifyItemComponents") || source.contains("fillEffectCures");
        if (effect.isCuredbyHoney != generatedHoneyCure)
            throw new IllegalStateException("Basic potion-effect generated-output verification failed; generated honey-cure hook does not match the canonical definition");
        verifyLocalization(mcreator, modElement, effect);
        verifyEffectIcon(mcreator, modElement, effect.icon == null ? null : effect.icon.getRawTextureName());
    }

    private static void verifyLocalization(MCreator mcreator, ModElement modElement, PotionEffect effect)
            throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Basic potion-effect generated-output verification failed; the active generator has no resource root");
        String modid = workspace.getWorkspaceSettings().getModID();
        String key = "effect." + modid + "." + modElement.getRegistryName();
        File langFile = new File(resourceRoot, "assets/" + modid + "/lang/en_us.json");
        if (!langFile.isFile())
            throw new IllegalStateException("Basic potion-effect generated-output verification failed; missing localization file for " + key);
        try {
            JsonObject lang = JsonParser.parseString(Files.readString(langFile.toPath())).getAsJsonObject();
            if (!lang.has(key) || !effect.effectName.equals(lang.get(key).getAsString()))
                throw new IllegalStateException("Basic potion-effect generated-output verification failed; missing or mismatched localization value for " + key);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Basic potion-effect generated-output verification failed; localization file is invalid: "
                    + langFile.getAbsolutePath(), e);
        }
    }

    private static void verifyEffectIcon(MCreator mcreator, ModElement modElement, @Nullable String sourceTextureName)
            throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        File target = workspace.getFolderManager().getTextureFile(modElement.getRegistryName(), TextureType.EFFECT);
        if (!target.isFile())
            throw new IllegalStateException("Basic potion-effect generated-output verification failed; missing effect icon: "
                    + target.getAbsolutePath());
        if (sourceTextureName != null && !sourceTextureName.equals(modElement.getRegistryName())) {
            File source = workspace.getFolderManager().getTextureFile(sourceTextureName, TextureType.EFFECT);
            if (!source.isFile() || Files.mismatch(source.toPath(), target.toPath()) != -1)
                throw new IllegalStateException("Basic potion-effect generated-output verification failed; copied effect icon does not match the selected source texture");
        }
    }

    private static int countOccurrences(String source, String token) {
        int count = 0;
        int index = 0;
        while ((index = source.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }

    private static Color parseColor(String input) {
        String value = input.trim();
        if (value.startsWith("#"))
            value = value.substring(1);
        if (!value.matches("[0-9a-fA-F]{6}"))
            throw new IllegalArgumentException("color must be an opaque hex color in #RRGGBB form");
        return new Color(Integer.parseInt(value, 16));
    }

    private static String colorHex(Color color) {
        return String.format("#%02X%02X%02X", color.getRed(), color.getGreen(), color.getBlue());
    }

    private static String displayName(@Nullable String input, @Nullable String elementName) {
        if (input != null && !input.isBlank())
            return input.trim();
        String base = elementName == null ? "Potion Effect" : elementName.trim();
        return base.replaceAll("(?<!^)(?=[A-Z])", " ");
    }

    private static void validateText(String field, String value, int maxLength) {
        if (value.isEmpty() || value.length() > maxLength)
            throw new IllegalArgumentException(field + " must be 1-" + maxLength + " characters");
        if (value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0)
            throw new IllegalArgumentException(field + " must be a single line");
    }

    private static String validateChoiceCaseInsensitive(String field, @Nullable String input, String defaultValue,
            Set<String> allowed) {
        if (input == null || input.isBlank())
            return defaultValue;
        String value = input.trim();
        for (String candidate : allowed) {
            if (candidate.equalsIgnoreCase(value))
                return candidate;
        }
        throw new IllegalArgumentException(field + " must be one of: " + String.join(", ", allowed));
    }

    private static List<String> workspaceRelativePaths(Workspace workspace, List<GeneratorFile> files) {
        List<String> result = new ArrayList<>();
        for (GeneratorFile file : files)
            result.add(displayWorkspacePath(workspace, file.getFile()));
        return result;
    }

    private static String displayWorkspacePath(Workspace workspace, File file) {
        String workspaceRoot = workspace.getWorkspaceFolder().toPath().toAbsolutePath().normalize().toString();
        String path = file.toPath().toAbsolutePath().normalize().toString();
        if (path.startsWith(workspaceRoot + File.separator))
            return path.substring(workspaceRoot.length() + 1).replace(File.separatorChar, '/');
        return path.replace(File.separatorChar, '/');
    }
}
