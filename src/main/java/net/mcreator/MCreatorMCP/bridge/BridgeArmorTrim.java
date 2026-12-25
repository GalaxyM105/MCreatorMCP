package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.types.ArmorTrim;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorUtils;
import java.lang.module.ModuleDescriptor;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class BridgeArmorTrim {

    private static final int TEXTURE_WIDTH = 64;
    private static final int TEXTURE_HEIGHT = 32;
    private static final String[][] LEGACY_TRIM_PERMUTATIONS = {
            { "quartz", "trims/color_palettes/quartz" },
            { "iron", "trims/color_palettes/iron" },
            { "gold", "trims/color_palettes/gold" },
            { "diamond", "trims/color_palettes/diamond" },
            { "netherite", "trims/color_palettes/netherite" },
            { "redstone", "trims/color_palettes/redstone" },
            { "copper", "trims/color_palettes/copper" },
            { "emerald", "trims/color_palettes/emerald" },
            { "lapis", "trims/color_palettes/lapis" },
            { "amethyst", "trims/color_palettes/amethyst" },
            { "iron_darker", "trims/color_palettes/iron_darker" },
            { "gold_darker", "trims/color_palettes/gold_darker" },
            { "diamond_darker", "trims/color_palettes/diamond_darker" },
            { "netherite_darker", "trims/color_palettes/netherite_darker" }
    };

    private BridgeArmorTrim() {
    }

    static Map<String, Object> createArmorTrim(MCreator mcreator, CreateArmorTrimTool.Args input)
            throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.ARMORTRIM))
            throw new IllegalArgumentException("The active generator does not support armor-trim elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName,
                ModElementType.ARMORTRIM);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.ARMORTRIM);
        Preflight preflight = preflight(mcreator, workspace, input, elementName, modElement.getRegistryName());
        ArmorTrim armorTrim = buildArmorTrim(workspace, modElement, preflight);
        validateLocalizationCollision(workspace, modElement, armorTrim.name);
        validateSmithingTemplateConflicts(mcreator, workspace, preflight);
        List<GeneratorFile> preview = previewGeneratedOutputs(mcreator, armorTrim);
        validateExpectedOutputs(mcreator, workspace, modElement, preview);

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("name", armorTrim.name);
        extra.put("item", preflight.normalizedItem());
        extra.put("armorTextureFile", armorTrim.armorTextureFile);
        extra.put("generatedArmorTexture", preflight.layer1().generated());
        extra.put("layer1Source", displayWorkspacePath(workspace, preflight.layer1().sourceFile()));
        extra.put("layer2Source", displayWorkspacePath(workspace, preflight.layer2().sourceFile()));
        extra.put("humanoidTextureTarget", displayWorkspacePath(workspace, preflight.layer1().targetFile()));
        extra.put("leggingsTextureTarget", displayWorkspacePath(workspace, preflight.layer2().targetFile()));
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));

        Map<String, Object> creationResult;
        try {
            writeGeneratedSourceTexture(preflight.layer1());
            writeGeneratedSourceTexture(preflight.layer2());
            creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, armorTrim, extra,
                    createdElements);
            verifyGeneratedOutputs(mcreator, workspace, modElement, armorTrim, preflight, preview);
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            try {
                cleanupTextureArtifacts(preflight.layer1());
                cleanupTextureArtifacts(preflight.layer2());
            } catch (IOException cleanupFailure) {
                e.addSuppressed(cleanupFailure);
            }
            throw new IllegalStateException("Basic armor-trim creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll(creationResult);
        result.put("atomicRollback", true);
        result.put("armorTrim", workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName());
        result.put("translationKey", "trim_pattern." + workspace.getWorkspaceSettings().getModID() + "."
                + modElement.getRegistryName());
        return result;
    }

    private record TexturePlan(File sourceFile, File targetFile, boolean generated, byte[] sourceBytes,
            boolean sourceExisted, boolean targetExisted) {
    }

    private record Preflight(String name, String normalizedItem, String armorTextureFile, TexturePlan layer1,
            TexturePlan layer2) {
    }

    private static Preflight preflight(MCreator mcreator, Workspace workspace, CreateArmorTrimTool.Args input,
            String elementName, String registryName) throws IOException {
        String name = input.name == null || input.name.isBlank() ? displayName(elementName) : input.name.trim();
        validateText("name", name, 256);

        String normalizedItem;
        if (input.item == null || input.item.isBlank()) {
            normalizedItem = BridgeGuiCreation.normalizeItemBlockReference(workspace, "minecraft:paper", "item");
        } else {
            normalizedItem = BridgeGuiCreation.normalizeItemBlockReference(workspace, input.item, "item");
        }
        if (normalizedItem.isEmpty() || normalizedItem.startsWith("TAG:"))
            throw new IllegalArgumentException("item must be a concrete item or block with an item form");
        if ("minecraft:air".equals(mappedTemplateItemId(mcreator, workspace, normalizedItem)))
            throw new IllegalArgumentException("item must map to an available concrete item in the selected generator");
        if (isVanillaArmorTrimTemplate(mcreator, workspace, normalizedItem))
            throw new IllegalArgumentException("item must not reuse a vanilla armor-trim smithing template; "
                    + "create or select a distinct custom template item so smithing recipes do not conflict");

        if (!TextureType.ARMOR.isSupported(workspace) || workspace.getFolderManager().getTexturesFolder(TextureType.ARMOR) == null)
            throw new IllegalArgumentException("The active generator does not support armor textures");
        if (!TextureType.OTHER.isSupported(workspace) || workspace.getFolderManager().getTexturesFolder(TextureType.OTHER) == null)
            throw new IllegalArgumentException("The active generator does not support canonical armor-trim textures");

        String textureBase = normalizeOptionalTexture(input.armorTextureFile, "armorTextureFile");
        boolean generated = textureBase == null;
        if (generated)
            textureBase = registryName + "_trim_generated";
        File armorFolder = workspace.getFolderManager().getTexturesFolder(TextureType.ARMOR);
        File layer1Source = new File(armorFolder, textureBase + "_layer_1.png");
        File layer2Source = new File(armorFolder, textureBase + "_layer_2.png");
        validateInsideWorkspace(workspace, layer1Source, "armor-trim layer 1 texture");
        validateInsideWorkspace(workspace, layer2Source, "armor-trim layer 2 texture");

        byte[] layer1Bytes;
        byte[] layer2Bytes;
        boolean layer1SourceExisted = layer1Source.isFile();
        boolean layer2SourceExisted = layer2Source.isFile();
        if (generated) {
            layer1Bytes = renderTrimLayer(registryName, false);
            layer2Bytes = renderTrimLayer(registryName, true);
            rejectMismatchedGeneratedSource(workspace, layer1Source, layer1Bytes, "armor-trim layer 1");
            rejectMismatchedGeneratedSource(workspace, layer2Source, layer2Bytes, "armor-trim layer 2");
        } else {
            if (!layer1SourceExisted || !layer2SourceExisted)
                throw new IllegalArgumentException("armorTextureFile must have both " + textureBase
                        + "_layer_1.png and " + textureBase + "_layer_2.png in workspace armor textures");
            validateImageDimensions(layer1Source, "armorTextureFile layer 1");
            validateImageDimensions(layer2Source, "armorTextureFile layer 2");
            layer1Bytes = Files.readAllBytes(layer1Source.toPath());
            layer2Bytes = Files.readAllBytes(layer2Source.toPath());
        }

        boolean modernTrimPath = modernTrimPath(mcreator);
        File otherFolder = workspace.getFolderManager().getTexturesFolder(TextureType.OTHER);
        File layer1Target = new File(otherFolder, modernTrimPath ?
                "trims/entity/humanoid/" + registryName + ".png" :
                "trims/models/armor/" + registryName + ".png");
        File layer2Target = new File(otherFolder, modernTrimPath ?
                "trims/entity/humanoid_leggings/" + registryName + ".png" :
                "trims/models/armor/" + registryName + "_leggings.png");
        TexturePlan layer1 = texturePlan(workspace, layer1Source, layer1Target, generated, layer1Bytes,
                layer1SourceExisted, "armor-trim layer 1");
        TexturePlan layer2 = texturePlan(workspace, layer2Source, layer2Target, generated, layer2Bytes,
                layer2SourceExisted, "armor-trim layer 2");
        return new Preflight(name, normalizedItem, textureBase, layer1, layer2);
    }

    private static ArmorTrim buildArmorTrim(Workspace workspace, ModElement modElement, Preflight preflight) {
        ArmorTrim armorTrim = new ArmorTrim(modElement);
        armorTrim.name = preflight.name();
        armorTrim.item = new MItemBlock(workspace, preflight.normalizedItem());
        armorTrim.armorTextureFile = preflight.armorTextureFile();
        return armorTrim;
    }

    private static boolean modernTrimPath(MCreator mcreator) {
        try {
            return ModuleDescriptor.Version.parse(
                            mcreator.getWorkspace().getGeneratorConfiguration().getGeneratorMinecraftVersion())
                    .compareTo(ModuleDescriptor.Version.parse("1.21.2")) >= 0;
        } catch (Exception e) {
            return true;
        }
    }

    private static void rejectMismatchedGeneratedSource(Workspace workspace, File file, byte[] expected,
            String label) throws IOException {
        if (file.isFile() && !Arrays.equals(Files.readAllBytes(file.toPath()), expected))
            throw new IllegalArgumentException("Generated " + label
                    + " source texture already exists and would be overwritten: " + displayWorkspacePath(workspace, file));
    }

    private static TexturePlan texturePlan(Workspace workspace, File source, File target, boolean generated,
            byte[] sourceBytes, boolean sourceExisted, String label) throws IOException {
        validateInsideWorkspace(workspace, target, "canonical " + label + " texture");
        boolean targetExisted = target.isFile();
        if (targetExisted && !Arrays.equals(Files.readAllBytes(target.toPath()), sourceBytes))
            throw new IllegalArgumentException("Canonical " + label
                    + " texture target already exists and would be overwritten: " + displayWorkspacePath(workspace, target));
        return new TexturePlan(source, target, generated, sourceBytes, sourceExisted, targetExisted);
    }

    private static boolean isVanillaArmorTrimTemplate(MCreator mcreator, Workspace workspace, String normalizedItem) {
        if (!normalizedItem.startsWith("Items.") && !normalizedItem.startsWith("Blocks."))
            return false;
        String mapped = mappedTemplateItemId(mcreator, workspace, normalizedItem);
        if ("minecraft:netherite_upgrade_smithing_template".equals(mapped))
            throw new IllegalArgumentException("item must not reuse the netherite upgrade smithing template; "
                    + "netherite armor upgrades would conflict with the generated trim recipe");
        return mapped != null && mapped.startsWith("minecraft:") && mapped.endsWith("_armor_trim_smithing_template");
    }

    private static void validateLocalizationCollision(Workspace workspace, ModElement modElement, String trimName) {
        LinkedHashMap<String, String> english = workspace.getLanguageMap().get("en_us");
        if (english == null)
            return;
        String key = "trim_pattern." + workspace.getWorkspaceSettings().getModID() + "." + modElement.getRegistryName();
        if (english.containsKey(key) && !trimName.equals(english.get(key)))
            throw new IllegalArgumentException("basic armor-trim localization collision: existing en_us value for "
                    + key + " would be overwritten by canonical generation");
    }

    private static void validateSmithingTemplateConflicts(MCreator mcreator, Workspace workspace, Preflight preflight) throws IOException {
        for (ModElement existing : workspace.getModElements()) {
            if (existing.getType() != ModElementType.ARMORTRIM)
                continue;
            if (!(existing.getGeneratableElement() instanceof ArmorTrim existingTrim) || existingTrim.item == null)
                continue;
            if (preflight.normalizedItem().equals(existingTrim.item.getUnmappedValue()))
                throw new IllegalArgumentException("item is already used as the smithing template by armor trim "
                        + existing.getName() + "; smithing recipes would conflict");
        }

        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null || !resourceRoot.isDirectory())
            return;
        File dataRoot = new File(resourceRoot, "data");
        if (!dataRoot.isDirectory())
            return;
        List<File> recipeFiles = new ArrayList<>();
        File[] namespaces = dataRoot.listFiles();
        if (namespaces != null) {
            for (File namespace : namespaces) {
                if (namespace.isDirectory())
                    collectJsonFiles(new File(namespace, "recipe"), recipeFiles);
            }
        }
        String expectedTemplate = mappedTemplateItemId(mcreator, workspace, preflight.normalizedItem());
        for (File recipeFile : recipeFiles) {
            if (!recipeFile.getName().endsWith("_armor_trim_smithing_template_smithing_trim.json"))
                continue;
            try {
                JsonObject recipe = JsonParser.parseString(Files.readString(recipeFile.toPath())).getAsJsonObject();
                if (!"minecraft:smithing_trim".equals(jsonString(recipe.get("type"))))
                    continue;
                String template = nestedValue(recipe.get("template"), "item");
                if (template != null && template.equals(expectedTemplate))
                    throw new IllegalArgumentException("item is already used by generated smithing-trim recipe "
                            + displayWorkspacePath(workspace, recipeFile) + "; smithing recipes would conflict");
            } catch (IllegalArgumentException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalArgumentException("basic armor-trim generated-output collision: existing smithing recipe is not valid JSON: "
                        + recipeFile.getAbsolutePath());
            }
        }
    }

    private static String mappedTemplateItemId(MCreator mcreator, Workspace workspace, String normalizedItem) {
        String modid = workspace.getWorkspaceSettings().getModID();
        if (normalizedItem.startsWith("CUSTOM:")) {
            net.mcreator.generator.GeneratorWrapper wrapper = new net.mcreator.generator.GeneratorWrapper(mcreator.getGenerator());
            String customElement = wrapper.getRegistryNameFromFullName(normalizedItem);
            if (customElement == null || customElement.isBlank())
                return "minecraft:air";
            String extension = normalizedItem.contains(".") ?
                    normalizedItem.substring(normalizedItem.lastIndexOf('.') + 1) : "";
            extension = extension.replace("body", "chestplate").replace("legs", "leggings");
            if ("wall".equals(extension)) {
                if (customElement.endsWith("hanging_sign"))
                    return modid + ":" + customElement.substring(0,
                            customElement.length() - "hanging_sign".length()) + "wall_hanging_sign";
                if (customElement.endsWith("sign"))
                    return modid + ":" + customElement.substring(0, customElement.length() - "sign".length())
                            + "wall_sign";
                return modid + ":wall_" + customElement;
            }
            return modid + ":" + (extension.isEmpty() ? customElement : customElement + "_" + extension);
        }
        MItemBlock item = new MItemBlock(workspace, normalizedItem);
        String mapped = item.getMappedValue(1);
        if (mapped == null || mapped.isBlank() || mapped.startsWith("#"))
            return "minecraft:air";
        return mapped.contains(":") ? mapped : "minecraft:" + mapped;
    }

    private static void collectJsonFiles(File root, List<File> result) {
        File[] files = root.listFiles();
        if (files == null)
            return;
        for (File file : files) {
            if (file.isDirectory())
                collectJsonFiles(file, result);
            else if (file.getName().endsWith(".json"))
                result.add(file);
        }
    }

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, ArmorTrim armorTrim) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, armorTrim,
                "basic armor trim");
        if (files.isEmpty())
            throw new IllegalArgumentException("Basic armor trim produced no canonical generated outputs in generation preflight");
        return files;
    }

    private static void validateExpectedOutputs(MCreator mcreator, Workspace workspace, ModElement modElement,
            List<GeneratorFile> files) throws IOException {
        validateLegacyArmorTrimsAtlasBeforeMutation(mcreator, workspace);
        boolean trimPattern = false;
        boolean smithingRecipe = false;
        int mcmetaCount = 0;
        for (GeneratorFile file : files) {
            String path = displayWorkspacePath(workspace, file.getFile()).replace('\\', '/');
            if (path.endsWith("data/" + workspace.getWorkspaceSettings().getModID() + "/trim_pattern/"
                    + modElement.getRegistryName() + ".json"))
                trimPattern = true;
            if (path.endsWith("data/" + workspace.getWorkspaceSettings().getModID() + "/recipe/"
                    + modElement.getRegistryName() + "_armor_trim_smithing_template_smithing_trim.json"))
                smithingRecipe = true;
            if (path.endsWith("assets/" + workspace.getWorkspaceSettings().getModID()
                    + "/textures/trims/entity/humanoid/" + modElement.getRegistryName() + ".png.mcmeta")
                    || path.endsWith("assets/" + workspace.getWorkspaceSettings().getModID()
                    + "/textures/trims/entity/humanoid_leggings/" + modElement.getRegistryName() + ".png.mcmeta"))
                mcmetaCount++;
        }
        if (!trimPattern || !smithingRecipe)
            throw new IllegalArgumentException("Basic armor trim canonical generation preflight did not produce the expected trim-pattern and smithing-recipe outputs");
        if (modernTrimPath(mcreator) && mcmetaCount != 2)
            throw new IllegalArgumentException("Basic armor trim canonical generation preflight did not produce both trim-palette mcmeta outputs");
        BridgeElementCreation.rejectExistingGeneratedOutputs(workspace, files, "armor-trim");
    }

    private static void verifyGeneratedOutputs(MCreator mcreator, Workspace workspace, ModElement modElement,
            ArmorTrim armorTrim, Preflight preflight, List<GeneratorFile> preview) throws IOException {
        for (GeneratorFile file : preview) {
            if (!file.getFile().isFile())
                throw new IllegalStateException("Basic armor-trim generated-output verification failed; missing generated output: "
                        + displayWorkspacePath(workspace, file.getFile()));
        }

        String modid = workspace.getWorkspaceSettings().getModID();
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Basic armor-trim generated-output verification failed; the active generator has no resource root");
        File patternFile = new File(resourceRoot, "data/" + modid + "/trim_pattern/"
                + modElement.getRegistryName() + ".json");
        File recipeFile = new File(resourceRoot, "data/" + modid + "/recipe/"
                + modElement.getRegistryName() + "_armor_trim_smithing_template_smithing_trim.json");
        verifyPatternJson(patternFile, modid, modElement.getRegistryName());
        verifyRecipeJson(recipeFile, mappedTemplateItemId(mcreator, workspace, preflight.normalizedItem()));
        verifyLocalization(workspace, modElement, armorTrim);
        verifyCopiedTexture(preflight.layer1(), "armor-trim layer 1");
        verifyCopiedTexture(preflight.layer2(), "armor-trim layer 2");
        if (!modernTrimPath(mcreator))
            verifyLegacyArmorTrimsAtlas(mcreator, workspace);
        if (modernTrimPath(mcreator)) {
            verifyPaletteMcmeta(new File(resourceRoot, "assets/" + modid
                    + "/textures/trims/entity/humanoid/" + modElement.getRegistryName() + ".png.mcmeta"));
            verifyPaletteMcmeta(new File(resourceRoot, "assets/" + modid
                    + "/textures/trims/entity/humanoid_leggings/" + modElement.getRegistryName() + ".png.mcmeta"));
        }
    }


    private static void validateLegacyArmorTrimsAtlasBeforeMutation(MCreator mcreator, Workspace workspace)
            throws IOException {
        if (modernTrimPath(mcreator))
            return;
        File atlasFile = legacyArmorTrimsAtlasFile(workspace);
        if (!atlasFile.isFile())
            return;
        if (!legacyArmorTrimsAtlasMatches(atlasFile, expectedLegacyArmorTrimTextures(workspace)))
            throw new IllegalArgumentException("basic armor-trim generated-output collision: existing legacy armor-trims atlas is not canonical workspace output and would be overwritten: "
                    + displayWorkspacePath(workspace, atlasFile));
    }

    private static void verifyLegacyArmorTrimsAtlas(MCreator mcreator, Workspace workspace) throws IOException {
        File atlasFile = legacyArmorTrimsAtlasFile(workspace);
        if (!atlasFile.isFile())
            throw new IllegalStateException("Basic armor-trim generated-output verification failed; missing legacy armor-trims atlas: "
                    + displayWorkspacePath(workspace, atlasFile));
        if (!legacyArmorTrimsAtlasMatches(atlasFile, expectedLegacyArmorTrimTextures(workspace)))
            throw new IllegalStateException("Basic armor-trim generated-output verification failed; legacy armor-trims atlas does not match canonical workspace armor trims");
    }

    private static File legacyArmorTrimsAtlasFile(Workspace workspace) {
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        return new File(resourceRoot, "assets/minecraft/atlases/armor_trims.json");
    }

    private static Set<String> expectedLegacyArmorTrimTextures(Workspace workspace) {
        String modid = workspace.getWorkspaceSettings().getModID();
        Set<String> expected = new LinkedHashSet<>();
        for (ModElement existing : workspace.getModElements()) {
            if (existing.getType() == ModElementType.ARMORTRIM
                    && existing.getGeneratableElement() instanceof ArmorTrim) {
                expected.add(modid + ":trims/models/armor/" + existing.getRegistryName());
                expected.add(modid + ":trims/models/armor/" + existing.getRegistryName() + "_leggings");
            }
        }
        return expected;
    }

    private static boolean legacyArmorTrimsAtlasMatches(File atlasFile, Set<String> expectedTextures) {
        try {
            JsonObject atlas = JsonParser.parseString(Files.readString(atlasFile.toPath())).getAsJsonObject();
            if (atlas.entrySet().size() != 1 || !atlas.has("sources") || !atlas.get("sources").isJsonArray()
                    || atlas.getAsJsonArray("sources").size() != 1)
                return false;
            JsonElement sourceElement = atlas.getAsJsonArray("sources").get(0);
            if (!sourceElement.isJsonObject())
                return false;
            JsonObject source = sourceElement.getAsJsonObject();
            if (source.entrySet().size() != 4 || !"paletted_permutations".equals(jsonString(source.get("type")))
                    || !"trims/color_palettes/trim_palette".equals(jsonString(source.get("palette_key"))))
                return false;
            if (!source.has("textures") || !source.get("textures").isJsonArray())
                return false;
            Set<String> textures = new LinkedHashSet<>();
            for (JsonElement texture : source.getAsJsonArray("textures")) {
                String value = jsonString(texture);
                if (value == null)
                    return false;
                textures.add(value);
            }
            if (textures.size() != source.getAsJsonArray("textures").size() || !textures.equals(expectedTextures))
                return false;
            if (!source.has("permutations") || !source.get("permutations").isJsonObject())
                return false;
            JsonObject permutations = source.getAsJsonObject("permutations");
            if (permutations.entrySet().size() != LEGACY_TRIM_PERMUTATIONS.length)
                return false;
            for (String[] permutation : LEGACY_TRIM_PERMUTATIONS) {
                if (!permutation[1].equals(jsonString(permutations.get(permutation[0]))))
                    return false;
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void verifyPatternJson(File file, String modid, String registryName) throws IOException {
        try {
            JsonObject pattern = JsonParser.parseString(Files.readString(file.toPath())).getAsJsonObject();
            if (!(modid + ":" + registryName).equals(jsonString(pattern.get("asset_id"))))
                throw new IllegalStateException("Basic armor-trim generated-output verification failed; trim-pattern asset id does not match the canonical definition");
            JsonObject description = pattern.has("description") && pattern.get("description").isJsonObject()
                    ? pattern.getAsJsonObject("description") : null;
            if (description == null || !("trim_pattern." + modid + "." + registryName)
                    .equals(jsonString(description.get("translate"))))
                throw new IllegalStateException("Basic armor-trim generated-output verification failed; trim-pattern translation key does not match the canonical definition");
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Basic armor-trim generated-output verification failed; trim-pattern JSON is invalid", e);
        }
    }

    private static void verifyRecipeJson(File file, String expectedTemplate) throws IOException {
        try {
            JsonObject recipe = JsonParser.parseString(Files.readString(file.toPath())).getAsJsonObject();
            if (!"minecraft:smithing_trim".equals(jsonString(recipe.get("type"))))
                throw new IllegalStateException("Basic armor-trim generated-output verification failed; smithing recipe type is invalid");
            String addition = nestedValue(recipe.get("addition"), "tag");
            String base = nestedValue(recipe.get("base"), "tag");
            String template = nestedValue(recipe.get("template"), "item");
            if (!"minecraft:trim_materials".equals(addition) && !"#minecraft:trim_materials".equals(jsonString(recipe.get("addition"))))
                throw new IllegalStateException("Basic armor-trim generated-output verification failed; smithing recipe addition tag is invalid");
            if (!"minecraft:trimmable_armor".equals(base) && !"#minecraft:trimmable_armor".equals(jsonString(recipe.get("base"))))
                throw new IllegalStateException("Basic armor-trim generated-output verification failed; smithing recipe base tag is invalid");
            if (!expectedTemplate.equals(template))
                throw new IllegalStateException("Basic armor-trim generated-output verification failed; smithing recipe template item does not match the canonical item mapping");
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Basic armor-trim generated-output verification failed; smithing recipe JSON is invalid", e);
        }
    }

    private static void verifyLocalization(Workspace workspace, ModElement modElement, ArmorTrim armorTrim)
            throws IOException {
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        String modid = workspace.getWorkspaceSettings().getModID();
        File langFile = new File(resourceRoot, "assets/" + modid + "/lang/en_us.json");
        try {
            JsonObject lang = JsonParser.parseString(Files.readString(langFile.toPath())).getAsJsonObject();
            String key = "trim_pattern." + modid + "." + modElement.getRegistryName();
            if (!armorTrim.name.equals(jsonString(lang.get(key))))
                throw new IllegalStateException("Basic armor-trim generated-output verification failed; missing or mismatched trim-pattern localization");
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Basic armor-trim generated-output verification failed; localization file is invalid", e);
        }
    }

    private static void verifyPaletteMcmeta(File file) throws IOException {
        try {
            JsonObject mcmeta = JsonParser.parseString(Files.readString(file.toPath())).getAsJsonObject();
            JsonObject palette = mcmeta.has("palette") && mcmeta.get("palette").isJsonObject()
                    ? mcmeta.getAsJsonObject("palette") : null;
            if (palette == null || !"trim_base".equals(jsonString(palette.get("base_palette"))))
                throw new IllegalStateException("Basic armor-trim generated-output verification failed; trim palette mcmeta is invalid: "
                        + file.getAbsolutePath());
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Basic armor-trim generated-output verification failed; trim palette mcmeta JSON is invalid", e);
        }
    }

    private static void verifyCopiedTexture(TexturePlan texture, String label) throws IOException {
        if (!texture.targetFile().isFile())
            throw new IllegalStateException("Basic armor-trim generated-output verification failed; missing canonical "
                    + label + " texture: " + texture.targetFile().getAbsolutePath());
        if (!Arrays.equals(Files.readAllBytes(texture.targetFile().toPath()), texture.sourceBytes()))
            throw new IllegalStateException("Basic armor-trim generated-output verification failed; canonical " + label
                    + " texture does not match the armor source texture");
    }

    private static String nestedValue(JsonElement element, String objectKey) {
        if (element == null)
            return null;
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString())
            return element.getAsString();
        if (element.isJsonObject()) {
            JsonElement value = element.getAsJsonObject().get(objectKey);
            if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString())
                return value.getAsString();
        }
        return null;
    }

    private static @Nullable String jsonString(@Nullable JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                ? element.getAsString() : null;
    }

    private static void writeGeneratedSourceTexture(TexturePlan texture) throws IOException {
        if (!texture.generated() || texture.sourceExisted())
            return;
        writeBytesAtomically(texture.sourceFile().toPath(), texture.sourceBytes());
    }

    private static void cleanupTextureArtifacts(TexturePlan texture) throws IOException {
        if (!texture.targetExisted() && texture.targetFile().isFile()
                && Arrays.equals(Files.readAllBytes(texture.targetFile().toPath()), texture.sourceBytes()))
            Files.deleteIfExists(texture.targetFile().toPath());
        if (texture.generated() && !texture.sourceExisted() && texture.sourceFile().isFile()
                && Arrays.equals(Files.readAllBytes(texture.sourceFile().toPath()), texture.sourceBytes()))
            Files.deleteIfExists(texture.sourceFile().toPath());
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

    private static byte[] renderTrimLayer(String registryName, boolean leggings) throws IOException {
        BufferedImage image = new BufferedImage(TEXTURE_WIDTH, TEXTURE_HEIGHT, BufferedImage.TYPE_INT_ARGB);
        int seed = registryName.hashCode();
        int minY = leggings ? 20 : 2;
        int maxY = leggings ? 31 : 29;
        int maxX = leggings ? 39 : 55;
        int[] shades = { 96, 128, 160, 192 };
        for (int y = minY; y <= maxY; y++) {
            for (int x = 0; x <= maxX; x++) {
                int lattice = Math.abs((x + seed) % 12 - 6) + Math.abs((y + seed / 3) % 8 - 4);
                boolean chevron = ((x + y + seed) % 11 == 0) || ((x - y + seed) % 13 == 0);
                boolean jewel = lattice <= 1 && (x + y) % 3 == 0;
                if (!chevron && !jewel)
                    continue;
                int shade = shades[Math.floorMod(x * 3 + y * 5 + seed, shades.length)];
                image.setRGB(x, y, 0xff000000 | shade << 16 | shade << 8 | shade);
            }
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", output))
            throw new IOException("No PNG writer available for generated armor-trim texture");
        return output.toByteArray();
    }

    private static void validateImageDimensions(File file, String field) {
        try {
            BufferedImage image = ImageIO.read(file);
            if (image == null || image.getWidth() != TEXTURE_WIDTH || image.getHeight() != TEXTURE_HEIGHT)
                throw new IllegalArgumentException(field + " PNG dimensions must be exactly 64x32: " + file.getName());
        } catch (IOException e) {
            throw new IllegalArgumentException(field + " is not a readable PNG image: " + file.getName(), e);
        }
    }

    private static @Nullable String normalizeOptionalTexture(@Nullable String input, String field) {
        if (input == null || input.isBlank())
            return null;
        String value = input.trim();
        if (value.endsWith(".png"))
            value = value.substring(0, value.length() - 4);
        if (value.endsWith("_layer_1") || value.endsWith("_layer_2"))
            throw new IllegalArgumentException(field + " must be the armor texture base name without the _layer_1/_layer_2 suffix");
        if (value.isEmpty() || value.contains("/") || value.contains("\\") || value.contains(":"))
            throw new IllegalArgumentException(field + " must be a simple workspace armor texture base name without .png: " + input);
        return value;
    }

    private static void validateInsideWorkspace(Workspace workspace, File file, String label) {
        if (!workspace.getFolderManager().isFileInWorkspace(file))
            throw new IllegalArgumentException(label + " resolves outside the workspace: " + file.getAbsolutePath());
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
