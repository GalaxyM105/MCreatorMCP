package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.mcreator.element.ModElementType;
import net.mcreator.element.NamespacedGeneratableElement;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.types.BannerPattern;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorUtils;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.TagType;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.TagElement;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class BridgeBannerPattern {

    private static final int TEXTURE_SIZE = 64;

    private static final String[][] BANNER_COLORS = {
            { "white", "White" }, { "orange", "Orange" }, { "magenta", "Magenta" },
            { "light_blue", "Light Blue" }, { "yellow", "Yellow" }, { "lime", "Lime" },
            { "pink", "Pink" }, { "gray", "Gray" }, { "light_gray", "Light Gray" },
            { "cyan", "Cyan" }, { "purple", "Purple" }, { "blue", "Blue" },
            { "brown", "Brown" }, { "green", "Green" }, { "red", "Red" }, { "black", "Black" }
    };

    private BridgeBannerPattern() {
    }

    static Map<String, Object> createBannerPattern(MCreator mcreator, CreateBannerPatternTool.Args input)
            throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.BANNERPATTERN))
            throw new IllegalArgumentException("The active generator does not support banner-pattern elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName,
                ModElementType.BANNERPATTERN);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.BANNERPATTERN);
        Preflight preflight = preflight(workspace, input, elementName, modElement.getRegistryName());
        BannerPattern bannerPattern = buildBannerPattern(workspace, modElement, preflight);
        validateLocalizationCollisions(workspace, modElement, bannerPattern.name);
        validateManagedNoItemRequiredTag(workspace, modElement.getRegistryName(), bannerPattern.requireItem);
        List<GeneratorFile> preview = previewGeneratedOutputs(mcreator, bannerPattern);
        validateExpectedOutputs(modElement, preview);

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("name", bannerPattern.name);
        extra.put("requireItem", bannerPattern.requireItem);
        extra.put("texture", preflight.bannerTexture().textureName());
        extra.put("shieldTexture", preflight.shieldTexture().textureName());
        extra.put("generatedTexture", preflight.bannerTexture().generated());
        extra.put("generatedShieldTexture", preflight.shieldTexture().generated());
        extra.put("bannerTextureTarget", displayWorkspacePath(workspace, preflight.bannerTexture().targetFile()));
        extra.put("shieldTextureTarget", displayWorkspacePath(workspace, preflight.shieldTexture().targetFile()));
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));

        Map<String, Object> creationResult;
        try {
            writeGeneratedSourceTexture(preflight.bannerTexture());
            writeGeneratedSourceTexture(preflight.shieldTexture());
            creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, bannerPattern, extra,
                    createdElements);
            copyBannerTexture(preflight.bannerTexture());
            copyBannerTexture(preflight.shieldTexture());
            verifyGeneratedOutputs(preview);
            verifyManagedBannerPatternOutputs(mcreator, modElement, bannerPattern, preflight, preview);
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            try {
                cleanupTextureArtifacts(preflight.bannerTexture());
                cleanupTextureArtifacts(preflight.shieldTexture());
            } catch (IOException cleanupFailure) {
                e.addSuppressed(cleanupFailure);
            }
            throw new IllegalStateException("Basic banner-pattern creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        String patternId = workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName();
        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll(creationResult);
        result.put("atomicRollback", true);
        result.put("bannerPattern", patternId);
        result.put("translationKey", "block." + workspace.getWorkspaceSettings().getModID() + ".banner."
                + modElement.getRegistryName());
        result.put("noItemRequired", !bannerPattern.requireItem);
        return result;
    }

    private record TexturePlan(String textureName, File sourceFile, File targetFile, boolean generated,
            byte[] sourceBytes, boolean sourceExisted, boolean targetExisted, boolean sameFile) {
    }

    private record Preflight(String name, boolean requireItem, TexturePlan bannerTexture, TexturePlan shieldTexture) {
    }

    private static Preflight preflight(Workspace workspace, CreateBannerPatternTool.Args input, String elementName,
            String registryName) throws IOException {
        String name = input.name == null || input.name.isBlank() ? displayName(elementName) : input.name.trim();
        validateText("name", name, 256);
        boolean requireItem = input.requireItem != null && input.requireItem;

        if (!TextureType.OTHER.isSupported(workspace) || workspace.getFolderManager().getTexturesFolder(TextureType.OTHER) == null)
            throw new IllegalArgumentException("The active generator does not support banner-pattern textures");

        String bannerInput = normalizeOptionalTexture(input.texture, "texture");
        String shieldInput = normalizeOptionalTexture(input.shieldTexture, "shieldTexture");
        TexturePlan bannerTexture;
        TexturePlan shieldTexture;
        if (bannerInput == null && shieldInput == null) {
            byte[] bannerPng = renderPattern(registryName, false);
            byte[] shieldPng = renderPattern(registryName, true);
            String bannerTextureName = registryName + "_banner_generated";
            String shieldTextureName = registryName + "_shield_generated";
            File bannerSource = textureFile(workspace, bannerTextureName);
            File shieldSource = textureFile(workspace, shieldTextureName);
            validateInsideWorkspace(workspace, bannerSource, "generated banner texture");
            validateInsideWorkspace(workspace, shieldSource, "generated shield texture");
            boolean bannerSourceExisted = bannerSource.isFile();
            boolean shieldSourceExisted = shieldSource.isFile();
            if (bannerSourceExisted && !Arrays.equals(Files.readAllBytes(bannerSource.toPath()), bannerPng))
                throw new IllegalArgumentException("Generated banner source texture already exists and would be overwritten: "
                        + displayWorkspacePath(workspace, bannerSource));
            if (shieldSourceExisted && !Arrays.equals(Files.readAllBytes(shieldSource.toPath()), shieldPng))
                throw new IllegalArgumentException("Generated shield source texture already exists and would be overwritten: "
                        + displayWorkspacePath(workspace, shieldSource));
            bannerTexture = texturePlan(workspace, bannerTextureName, bannerSource, true, bannerPng,
                    bannerSourceExisted, registryName, "banner");
            shieldTexture = texturePlan(workspace, shieldTextureName, shieldSource, true, shieldPng,
                    shieldSourceExisted, registryName, "shield");
        } else {
            String textureName = bannerInput != null ? bannerInput : shieldInput;
            File source = textureFile(workspace, textureName);
            validateInsideWorkspace(workspace, source, "banner-pattern texture");
            if (!source.isFile())
                throw new IllegalArgumentException((bannerInput != null ? "texture" : "shieldTexture")
                        + " does not exist in workspace other textures: " + textureName);
            byte[] png = Files.readAllBytes(source.toPath());
            validateImageDimensions(source, "banner-pattern texture");
            bannerTexture = texturePlan(workspace, textureName, source, false, png, true, registryName, "banner");

            String shieldTextureName = shieldInput != null ? shieldInput : textureName;
            File shieldSource = shieldTextureName.equals(textureName) ? source : textureFile(workspace, shieldTextureName);
            validateInsideWorkspace(workspace, shieldSource, "shield texture");
            if (!shieldSource.isFile())
                throw new IllegalArgumentException("shieldTexture does not exist in workspace other textures: " + shieldTextureName);
            byte[] shieldPng = shieldTextureName.equals(textureName) ? png : Files.readAllBytes(shieldSource.toPath());
            if (!shieldTextureName.equals(textureName))
                validateImageDimensions(shieldSource, "shieldTexture");
            shieldTexture = texturePlan(workspace, shieldTextureName, shieldSource, false, shieldPng, true,
                    registryName, "shield");
        }
        return new Preflight(name, requireItem, bannerTexture, shieldTexture);
    }

    private static TexturePlan texturePlan(Workspace workspace, String textureName, File source, boolean generated,
            byte[] sourceBytes, boolean sourceExisted, String registryName, String textureKind) throws IOException {
        File target = new File(workspace.getFolderManager().getTexturesFolder(TextureType.OTHER),
                "entity/" + textureKind + "/" + registryName + ".png");
        validateInsideWorkspace(workspace, target, "canonical " + textureKind + " texture");
        boolean sameFile = sameFile(source, target);
        boolean targetExisted = target.isFile();
        if (!sameFile && targetExisted && !Arrays.equals(Files.readAllBytes(target.toPath()), sourceBytes))
            throw new IllegalArgumentException("canonical " + textureKind
                    + " texture target already exists and would be overwritten: " + displayWorkspacePath(workspace, target));
        return new TexturePlan(textureName, source, target, generated, sourceBytes, sourceExisted, targetExisted,
                sameFile);
    }

    private static void validateLocalizationCollisions(Workspace workspace, ModElement modElement, String patternName) {
        LinkedHashMap<String, String> english = workspace.getLanguageMap().get("en_us");
        if (english == null)
            return;
        String modid = workspace.getWorkspaceSettings().getModID();
        for (String[] color : BANNER_COLORS) {
            String key = "block." + modid + ".banner." + modElement.getRegistryName() + "." + color[0];
            String expected = color[1] + " " + patternName;
            if (english.containsKey(key) && !expected.equals(english.get(key)))
                throw new IllegalArgumentException("basic banner-pattern localization collision: existing en_us value for "
                        + key + " would be overwritten by canonical generation");
        }
    }

    private static void validateManagedNoItemRequiredTag(Workspace workspace, String registryName, boolean requireItem)
            throws IOException {
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("The active generator has no resource root for banner-pattern generation");
        File tagFile = new File(resourceRoot, "data/minecraft/tags/banner_pattern/no_item_required.json");
        if (!tagFile.isFile())
            return;

        JsonObject tag;
        try {
            tag = JsonParser.parseString(Files.readString(tagFile.toPath())).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalArgumentException("basic banner-pattern generated-output collision: existing no-item-required tag is not valid JSON: "
                    + tagFile.getAbsolutePath());
        }
        boolean canonicalShape = tag.has("replace") && tag.get("replace").isJsonPrimitive()
                && tag.get("replace").getAsJsonPrimitive().isBoolean() && !tag.get("replace").getAsBoolean()
                && tag.has("values") && tag.get("values").isJsonArray() && tag.size() == 2;
        if (!canonicalShape)
            throw new IllegalArgumentException("basic banner-pattern generated-output collision: existing no-item-required tag has external content or replace semantics that canonical regeneration would overwrite: "
                    + tagFile.getAbsolutePath());

        String modid = workspace.getWorkspaceSettings().getModID();
        Set<String> preservedStringValues = new HashSet<>();
        Set<String> preservedOptionalValues = new HashSet<>();
        collectPreservedTagOutputs(workspace, preservedStringValues, preservedOptionalValues);
        if (!requireItem)
            preservedStringValues.add(modid + ":" + registryName);

        Set<String> seenValues = new HashSet<>();
        for (JsonElement value : tag.getAsJsonArray("values")) {
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                String existingValue = value.getAsString();
                if (!seenValues.add("string:" + existingValue))
                    throw new IllegalArgumentException("basic banner-pattern generated-output collision: existing no-item-required tag contains duplicate content that canonical regeneration would remove: "
                            + existingValue + " in " + tagFile.getAbsolutePath());
                if (!preservedStringValues.contains(existingValue))
                    throw new IllegalArgumentException("basic banner-pattern generated-output collision: existing no-item-required tag entry is not preserved workspace tag content and regeneration would overwrite it: "
                            + existingValue + " in " + tagFile.getAbsolutePath());
            } else if (value.isJsonObject()) {
                JsonObject entryObject = value.getAsJsonObject();
                boolean optionalShape = entryObject.size() == 2 && entryObject.has("id")
                        && entryObject.get("id").isJsonPrimitive() && entryObject.get("id").getAsJsonPrimitive().isString()
                        && entryObject.has("required") && entryObject.get("required").isJsonPrimitive()
                        && entryObject.get("required").getAsJsonPrimitive().isBoolean()
                        && !entryObject.get("required").getAsBoolean();
                String existingValue = optionalShape ? entryObject.get("id").getAsString() : null;
                if (!optionalShape || !seenValues.add("optional:" + existingValue) || !preservedOptionalValues.contains(existingValue))
                    throw new IllegalArgumentException("basic banner-pattern generated-output collision: existing no-item-required tag object entry is not preserved workspace tag content and regeneration would overwrite it: "
                            + value + " in " + tagFile.getAbsolutePath());
            } else {
                throw new IllegalArgumentException("basic banner-pattern generated-output collision: existing no-item-required tag contains non-string external content that canonical regeneration would overwrite: "
                        + tagFile.getAbsolutePath());
            }
        }
    }

    private static void collectPreservedTagOutputs(Workspace workspace, Set<String> stringValues,
            Set<String> optionalValues) {
        TagElement tagElement = new TagElement(TagType.BANNER_PATTERNS, "minecraft:no_item_required");
        List<TagElement.Entry> entries = workspace.getTagElements().get(tagElement);
        if (entries == null)
            return;
        for (TagElement.Entry entry : entries) {
            String rawValue = entry.name();
            if (rawValue == null || rawValue.isBlank())
                continue;
            String outputValue = tagOutputValue(workspace, rawValue);
            if (rawValue.startsWith(NameMapper.EXTERNAL_PREFIX) || rawValue.startsWith("TAG:") || rawValue.startsWith("#"))
                optionalValues.add(outputValue);
            else
                stringValues.add(outputValue);
        }
    }

    private static String tagOutputValue(Workspace workspace, String rawValue) {
        String elementName = rawValue.startsWith(NameMapper.MCREATOR_PREFIX) ?
                rawValue.substring(NameMapper.MCREATOR_PREFIX.length()) : rawValue;
        elementName = elementName.replace(":Flowing", "");
        int lastDot = elementName.lastIndexOf('.');
        if (lastDot >= 0)
            elementName = elementName.substring(0, lastDot);
        ModElement element = workspace.getModElementByName(elementName);
        if (element != null) {
            if (element.getGeneratableElement() instanceof NamespacedGeneratableElement namespaced)
                return namespaced.getResourceLocation();
            return workspace.getWorkspaceSettings().getModID() + ":" + element.getRegistryName();
        }
        return workspace.getWorkspaceSettings().getModID() + ":" + NameMapper.UNKNOWN_ELEMENT;
    }

    private static BannerPattern buildBannerPattern(Workspace workspace, ModElement modElement, Preflight preflight) {
        BannerPattern bannerPattern = new BannerPattern(modElement);
        bannerPattern.texture = new TextureHolder(workspace, preflight.bannerTexture().textureName());
        bannerPattern.shieldTexture = new TextureHolder(workspace, preflight.shieldTexture().textureName());
        bannerPattern.name = preflight.name();
        bannerPattern.requireItem = preflight.requireItem();
        return bannerPattern;
    }

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, BannerPattern bannerPattern) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, bannerPattern,
                "basic banner pattern");
        if (files.isEmpty())
            throw new IllegalArgumentException("The active generator emits no output for basic banner-pattern elements");
        BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), files, "basic banner pattern");
        return files;
    }

    private static void validateExpectedOutputs(ModElement modElement, List<GeneratorFile> preview) {
        boolean patternJson = false;
        for (GeneratorFile file : preview) {
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && file.getFile().getParentFile() != null
                    && "banner_pattern".equals(file.getFile().getParentFile().getName()))
                patternJson = true;
        }
        if (!patternJson)
            throw new IllegalArgumentException("The active generator does not emit the expected banner-pattern JSON output");
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Basic banner-pattern generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Basic banner-pattern generated-output verification failed; generated content differs from canonical generation preview: "
                        + target.getAbsolutePath());
        }
    }

    private static boolean generatedContentsEqual(GeneratorFile file, String actual) {
        String expected = file.contents();
        if (expected.equals(actual))
            return true;
        if (file.writer() != GeneratorFile.Writer.JSON)
            return false;
        try {
            return normalizedJson(JsonParser.parseString(expected)).equals(normalizedJson(JsonParser.parseString(actual)));
        } catch (Exception e) {
            return false;
        }
    }

    private static JsonElement normalizedJson(JsonElement element) {
        if (element == null || element.isJsonNull())
            return element;
        if (element.isJsonObject()) {
            JsonObject result = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet())
                result.add(entry.getKey(), normalizedJson(entry.getValue()));
            return result;
        }
        if (element.isJsonArray()) {
            JsonArray result = new JsonArray();
            for (JsonElement child : element.getAsJsonArray())
                result.add(normalizedJson(child));
            return result;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber())
            return new JsonPrimitive(element.getAsBigDecimal().stripTrailingZeros());
        return element;
    }

    private static void verifyManagedBannerPatternOutputs(MCreator mcreator, ModElement modElement,
            BannerPattern bannerPattern, Preflight preflight, List<GeneratorFile> preview) throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        String modid = workspace.getWorkspaceSettings().getModID();
        File patternJson = null;
        for (GeneratorFile file : preview) {
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName()))
                patternJson = file.getFile();
        }
        if (patternJson == null || !patternJson.isFile())
            throw new IllegalStateException("Basic banner-pattern generated-output verification failed; missing banner-pattern JSON");
        try {
            JsonObject pattern = JsonParser.parseString(Files.readString(patternJson.toPath())).getAsJsonObject();
            if (!pattern.has("asset_id") || !(modid + ":" + modElement.getRegistryName())
                    .equals(pattern.get("asset_id").getAsString()))
                throw new IllegalStateException("Basic banner-pattern generated-output verification failed; banner-pattern asset id does not match the canonical definition");
            String translationKey = "block." + modid + ".banner." + modElement.getRegistryName();
            if (!pattern.has("translation_key") || !translationKey.equals(pattern.get("translation_key").getAsString()))
                throw new IllegalStateException("Basic banner-pattern generated-output verification failed; banner-pattern translation key does not match the canonical definition");
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Basic banner-pattern generated-output verification failed; banner-pattern JSON is invalid", e);
        }
        verifyLocalization(workspace, modElement, bannerPattern);
        verifyNoItemRequiredTag(workspace, modElement, bannerPattern.requireItem);
        verifyBannerTexture(preflight.bannerTexture(), "banner");
        verifyBannerTexture(preflight.shieldTexture(), "shield");
    }

    private static void verifyLocalization(Workspace workspace, ModElement modElement, BannerPattern bannerPattern)
            throws IOException {
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Basic banner-pattern generated-output verification failed; the active generator has no resource root");
        String modid = workspace.getWorkspaceSettings().getModID();
        File langFile = new File(resourceRoot, "assets/" + modid + "/lang/en_us.json");
        if (!langFile.isFile())
            throw new IllegalStateException("Basic banner-pattern generated-output verification failed; missing localization file");
        try {
            JsonObject lang = JsonParser.parseString(Files.readString(langFile.toPath())).getAsJsonObject();
            for (String[] color : BANNER_COLORS) {
                String key = "block." + modid + ".banner." + modElement.getRegistryName() + "." + color[0];
                String expected = color[1] + " " + bannerPattern.name;
                if (!lang.has(key) || !expected.equals(lang.get(key).getAsString()))
                    throw new IllegalStateException("Basic banner-pattern generated-output verification failed; missing or mismatched "
                            + color[0] + " banner-pattern localization");
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Basic banner-pattern generated-output verification failed; localization file is invalid", e);
        }
    }

    private static void verifyNoItemRequiredTag(Workspace workspace, ModElement modElement, boolean requireItem)
            throws IOException {
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Basic banner-pattern generated-output verification failed; the active generator has no resource root");
        File tagFile = new File(resourceRoot, "data/minecraft/tags/banner_pattern/no_item_required.json");
        String id = workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName();
        boolean found = false;
        if (tagFile.isFile()) {
            try {
                JsonObject tag = JsonParser.parseString(Files.readString(tagFile.toPath())).getAsJsonObject();
                JsonArray values = tag.has("values") && tag.get("values").isJsonArray() ? tag.getAsJsonArray("values") : null;
                if (values != null) {
                    for (JsonElement value : values) {
                        if (value.isJsonPrimitive() && id.equals(value.getAsString()))
                            found = true;
                        if (value.isJsonObject() && value.getAsJsonObject().has("id")
                                && id.equals(value.getAsJsonObject().get("id").getAsString()))
                            found = true;
                    }
                }
            } catch (Exception e) {
                throw new IllegalStateException("Basic banner-pattern generated-output verification failed; no-item-required tag is invalid", e);
            }
        }
        if (!requireItem && !found)
            throw new IllegalStateException("Basic banner-pattern generated-output verification failed; banner pattern is not present in the vanilla no-item-required tag");
        if (requireItem && found)
            throw new IllegalStateException("Basic banner-pattern generated-output verification failed; item-required banner pattern was incorrectly added to the no-item-required tag");
    }

    private static void verifyBannerTexture(TexturePlan texture, String textureKind) throws IOException {
        if (!texture.targetFile().isFile())
            throw new IllegalStateException("Basic banner-pattern generated-output verification failed; missing "
                    + textureKind + " texture: " + texture.targetFile().getAbsolutePath());
        if (!Arrays.equals(Files.readAllBytes(texture.targetFile().toPath()), texture.sourceBytes()))
            throw new IllegalStateException("Basic banner-pattern generated-output verification failed; " + textureKind
                    + " texture does not match the canonical source texture");
    }

    private static void copyBannerTexture(TexturePlan texture) throws IOException {
        if (texture.sameFile())
            return;
        File parent = texture.targetFile().getParentFile();
        if (parent != null)
            Files.createDirectories(parent.toPath());
        if (texture.targetFile().isFile()) {
            if (!Arrays.equals(Files.readAllBytes(texture.targetFile().toPath()), texture.sourceBytes()))
                throw new IllegalStateException("Basic banner-pattern texture verification failed; canonical texture target changed concurrently: "
                        + texture.targetFile().getAbsolutePath());
            return;
        }
        writeBytesAtomically(texture.targetFile().toPath(), texture.sourceBytes());
    }

    private static void writeGeneratedSourceTexture(TexturePlan texture) throws IOException {
        if (!texture.generated() || texture.sourceExisted())
            return;
        File parent = texture.sourceFile().getParentFile();
        if (parent != null)
            Files.createDirectories(parent.toPath());
        writeBytesAtomically(texture.sourceFile().toPath(), texture.sourceBytes());
    }

    private static void writeBytesAtomically(java.nio.file.Path target, byte[] bytes) throws IOException {
        java.nio.file.Path parent = target.getParent();
        if (parent != null)
            Files.createDirectories(parent);
        java.nio.file.Path temp = Files.createTempFile(parent, target.getFileName().toString(), ".tmp");
        try {
            Files.write(temp, bytes);
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static void cleanupTextureArtifacts(TexturePlan texture) throws IOException {
        if (!texture.sameFile() && !texture.targetExisted() && texture.targetFile().isFile()
                && Arrays.equals(Files.readAllBytes(texture.targetFile().toPath()), texture.sourceBytes()))
            Files.deleteIfExists(texture.targetFile().toPath());
        if (texture.generated() && !texture.sourceExisted() && texture.sourceFile().isFile()
                && Arrays.equals(Files.readAllBytes(texture.sourceFile().toPath()), texture.sourceBytes()))
            Files.deleteIfExists(texture.sourceFile().toPath());
    }

    private static byte[] renderPattern(String registryName, boolean shield) throws IOException {
        BufferedImage image = new BufferedImage(TEXTURE_SIZE, TEXTURE_SIZE, BufferedImage.TYPE_INT_ARGB);
        int seed = registryName.hashCode();
        int minX = shield ? 2 : 1;
        int minY = shield ? 2 : 1;
        int maxX = shield ? 12 : 41;
        int maxY = shield ? 22 : 40;
        int cx = (minX + maxX) / 2;
        int cy = (minY + maxY) / 2;
        double radiusX = Math.max(3, (maxX - minX) * 0.42);
        double radiusY = Math.max(5, (maxY - minY) * 0.43);
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                double dx = (x - cx) / radiusX;
                double dy = (y - cy) / radiusY;
                double diamond = Math.abs(dx) + Math.abs(dy);
                boolean accentStripe = Math.abs(x - cx) <= (shield ? 1 : 2)
                        || Math.abs(y - cy) <= (shield ? 1 : 2);
                boolean secondary = ((x + y + seed) % 7 == 0);
                if (diamond < 0.72)
                    image.setRGB(x, y, secondary ? 0xffd8d8d8 : 0xffffffff);
                else if (diamond < 0.92 && accentStripe)
                    image.setRGB(x, y, 0xfff0f0f0);
                else if (diamond >= 0.92 && diamond < 1.04 && (x + y + seed) % 3 == 0)
                    image.setRGB(x, y, 0xffb8b8b8);
            }
        }
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(new java.awt.Color(255, 255, 255, 255));
        int arm = shield ? 2 : 4;
        graphics.drawLine(cx - arm, cy - arm, cx + arm, cy + arm);
        graphics.drawLine(cx + arm, cy - arm, cx - arm, cy + arm);
        graphics.dispose();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", output))
            throw new IOException("No PNG writer available for generated banner-pattern texture");
        return output.toByteArray();
    }

    private static void validateImageDimensions(File file, String field) {
        try {
            BufferedImage image = ImageIO.read(file);
            if (image == null || image.getWidth() != TEXTURE_SIZE || image.getHeight() != TEXTURE_SIZE)
                throw new IllegalArgumentException(field + " PNG dimensions must be exactly 64x64: " + file.getName());
        } catch (IOException e) {
            throw new IllegalArgumentException(field + " is not a readable PNG image: " + file.getName(), e);
        }
    }

    private static File textureFile(Workspace workspace, String textureName) {
        return workspace.getFolderManager().getTextureFile(textureName, TextureType.OTHER);
    }

    private static void validateInsideWorkspace(Workspace workspace, File file, String label) {
        if (!workspace.getFolderManager().isFileInWorkspace(file))
            throw new IllegalArgumentException(label + " resolves outside the workspace: " + file.getAbsolutePath());
    }

    private static @Nullable String normalizeOptionalTexture(@Nullable String input, String field) {
        if (input == null || input.isBlank())
            return null;
        String value = input.trim();
        if (value.endsWith(".png"))
            value = value.substring(0, value.length() - 4);
        if (value.isEmpty() || value.contains("/") || value.contains("\\") || value.contains(":"))
            throw new IllegalArgumentException(field + " must be a simple workspace other texture name without .png: " + input);
        return value;
    }

    private static String displayName(String elementName) {
        return elementName.trim().replaceAll("(?<!^)(?=[A-Z])", " ");
    }

    private static void validateText(String field, String value, int maxLength) {
        if (value.isEmpty() || value.length() > maxLength)
            throw new IllegalArgumentException(field + " must be 1-" + maxLength + " characters");
        if (value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0)
            throw new IllegalArgumentException(field + " must be a single line");
    }

    private static boolean sameFile(File first, File second) {
        try {
            return first.getCanonicalFile().equals(second.getCanonicalFile());
        } catch (IOException e) {
            return first.toPath().toAbsolutePath().normalize().equals(second.toPath().toAbsolutePath().normalize());
        }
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
