package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.TabEntry;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.blockly.data.Dependency;
import net.mcreator.element.parts.procedure.Procedure;
import net.mcreator.element.types.SpecialEntity;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorFlavor;
import net.mcreator.generator.GeneratorUtils;
import net.mcreator.generator.TagsUtils;
import net.mcreator.generator.mapping.MappableElement;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.minecraft.TagType;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.util.StringUtils;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.TagElement;
import net.mcreator.element.BaseType;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.Color;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class BridgeSpecialEntity {

    private static final List<String> ENTITY_TYPES = List.of("Boat", "ChestBoat", "Raft", "ChestRaft");
    private static final List<String> RARITIES = List.of("COMMON", "UNCOMMON", "RARE", "EPIC");
    private static final int BOAT_TEXTURE_WIDTH = 128;
    private static final int BOAT_TEXTURE_HEIGHT = 64;
    private static final int CHEST_TEXTURE_HEIGHT = 128;

    private enum OutputShape {
        CUSTOM_ENTITY,
        BOAT_TYPE_EXTENSION
    }

    private BridgeSpecialEntity() {
    }

    static Map<String, Object> createSpecialEntity(MCreator mcreator, CreateSpecialEntityTool.Args input)
            throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Missing special entity arguments");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.SPECIALENTITY))
            throw new IllegalArgumentException("The active generator does not support special entity elements");
        if (!TextureType.ENTITY.isSupported(workspace) || !TextureType.ITEM.isSupported(workspace)
                || !TextureType.OTHER.isSupported(workspace))
            throw new IllegalArgumentException("The active generator does not support the entity/item texture types required by special entities");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.SPECIALENTITY);
        rejectDetachedElementDefinition(workspace, elementName);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.SPECIALENTITY);
        Preflight preflight = preflight(mcreator, modElement, input);
        validateRegistrationCollisions(workspace, modElement);

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        List<GeneratorFile> previewFiles = new ArrayList<>();
        try {
            SpecialEntity specialEntity = buildSpecialEntity(modElement, preflight);
            validateLocalizationCollisions(mcreator, workspace, specialEntity);
            previewFiles = previewGeneratedOutputs(mcreator, specialEntity);
            OutputShape outputShape = validateExpectedOutputs(mcreator, modElement, specialEntity, previewFiles);
            validateManagedTagFiles(workspace, modElement, specialEntity, outputShape);
            if (outputShape == OutputShape.BOAT_TYPE_EXTENSION && specialEntity.onPlayerCollidesWith != null)
                throw new IllegalArgumentException("The active generator does not support special entity collision procedures; omit onPlayerCollidesWith");

            writeTextureIfNeeded(preflight.entityTexture());
            writeTextureIfNeeded(preflight.itemTexture());

            Map<String, Object> extra = new LinkedHashMap<>();
            extra.put("entityType", specialEntity.entityType);
            extra.put("displayName", specialEntity.name);
            extra.put("rarity", specialEntity.rarity);
            extra.put("creativeTabs", tabKeys(preflight.creativeTabs()));
            extra.put("entityTexture", preflight.entityTexture().textureName());
            extra.put("itemTexture", preflight.itemTexture().textureName());
            extra.put("generatedEntityTexture", preflight.entityTexture().generated());
            extra.put("generatedItemTexture", preflight.itemTexture().generated());
            extra.put("onTickUpdate", procedureName(specialEntity.onTickUpdate));
            extra.put("onPlayerCollidesWith", procedureName(specialEntity.onPlayerCollidesWith));
            if (!preflight.procedureWarnings().isEmpty())
                extra.put("procedureWarnings", preflight.procedureWarnings());
            extra.put("generatedOutputs", workspaceRelativePaths(workspace, previewFiles));

            Map<String, Object> creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement,
                    specialEntity, extra, createdElements);

            verifyGeneratedOutputs("special entity", previewFiles);
            verifyCanonicalJson(mcreator, modElement, specialEntity, preflight);
            verifySemanticOutputs(mcreator, modElement, specialEntity, preflight, outputShape);
            verifyTextureCopy(preflight.entityTexture(), preflight.entityCopyTarget());

            Map<String, Object> result = new LinkedHashMap<>(creationResult);
            result.put("atomicRollback", true);
            result.put("itemId", workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName());
            result.put("giveCommand", "give @p " + workspace.getWorkspaceSettings().getModID() + ":"
                    + modElement.getRegistryName());
            result.put("specialEntityImplementation", outputShape == OutputShape.CUSTOM_ENTITY
                    ? "custom-entity" : "boat-type-enum-extension");
            if (outputShape == OutputShape.CUSTOM_ENTITY) {
                result.put("entityId", workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName());
                result.put("summonCommand", "summon " + workspace.getWorkspaceSettings().getModID() + ":"
                        + modElement.getRegistryName() + " ~ ~ ~");
            } else {
                result.put("entityId", specialEntity.isBoatChestVariant() ? "minecraft:chest_boat" : "minecraft:boat");
                result.put("customBoatVariantId", workspace.getWorkspaceSettings().getModID() + ":"
                        + modElement.getRegistryName());
            }
            return result;
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            cleanupTextureArtifacts(preflight, e);
            if (e instanceof IllegalArgumentException || e instanceof IllegalStateException)
                throw new IllegalStateException("Special entity creation failed; rolled back " + rolledBack
                        + " created element(s): " + e.getMessage(), e);
            throw e;
        }
    }

    private static void validateLocalizationCollisions(MCreator mcreator, Workspace workspace,
            SpecialEntity specialEntity) {
        LinkedHashMap<String, String> english = workspace.getLanguageMap().get("en_us");
        if (english == null)
            return;
        for (String key : mcreator.getGenerator().getElementLocalizationKeys(specialEntity)) {
            if (english.containsKey(key) && !specialEntity.name.equals(english.get(key)))
                throw new IllegalArgumentException("Special entity localization collision: existing en_us value for "
                        + key + " would be overwritten by canonical generation");
        }
    }

    private static void rejectDetachedElementDefinition(Workspace workspace, String elementName) {
        File elementsFolder = new File(workspace.getWorkspaceFolder(), "elements");
        String fileName = elementName + ".mod.json";
        File[] matches = elementsFolder.listFiles((directory, name) -> name.equalsIgnoreCase(fileName));
        if (matches != null && matches.length > 0)
            throw new IllegalArgumentException("A detached special entity definition already exists and would be overwritten: "
                    + displayWorkspacePath(workspace, matches[0]));
    }

    private record TexturePlan(String textureName, File file, boolean generated, byte[] bytes, boolean existedBefore) {
    }

    private record Preflight(String entityType, String displayName, String rarity, List<TabEntry> creativeTabs,
            TexturePlan entityTexture, TexturePlan itemTexture, @Nullable Procedure onTickUpdate,
            @Nullable Procedure onPlayerCollidesWith, Map<String, List<String>> procedureWarnings,
            File entityCopyTarget, boolean entityCopyExistedBefore) {
    }

    private static Preflight preflight(MCreator mcreator, ModElement modElement, CreateSpecialEntityTool.Args input) {
        Workspace workspace = mcreator.getWorkspace();
        String readableName = StringUtils.machineToReadableName(modElement.getName());
        String entityType = inferEntityType(input.entityType, readableName);
        String displayName = input.displayName == null || input.displayName.isBlank()
                ? defaultDisplayName(readableName, entityType) : input.displayName.trim();
        validateText("displayName", displayName, 256);
        String rarity = input.rarity == null || input.rarity.isBlank() ? "COMMON" : input.rarity.trim().toUpperCase(Locale.ROOT);
        if (!RARITIES.contains(rarity))
            throw new IllegalArgumentException("rarity must be one of COMMON, UNCOMMON, RARE, or EPIC");

        if (input.creativeTab != null && !input.creativeTab.isBlank() && input.creativeTabs != null)
            throw new IllegalArgumentException("creativeTab is mutually exclusive with creativeTabs");
        List<TabEntry> creativeTabs = validateCreativeTabs(workspace, input.creativeTab, input.creativeTabs);

        boolean generateEntity = input.entityTexture == null || input.entityTexture.isBlank();
        boolean generateItem = input.itemTexture == null || input.itemTexture.isBlank();
        if (!generateEntity && !generateItem) {
            if ((input.primaryColor != null && !input.primaryColor.isBlank())
                    || (input.secondaryColor != null && !input.secondaryColor.isBlank()))
                throw new IllegalArgumentException("primaryColor/secondaryColor are only valid when a texture is generated");
        }
        Color primary = parseColor(input.primaryColor, "primaryColor", new Color(0x2a9d8f));
        Color secondary = parseColor(input.secondaryColor, "secondaryColor", new Color(0xf4a261));
        boolean chest = isChestVariant(entityType);
        int textureHeight = chest ? CHEST_TEXTURE_HEIGHT : BOAT_TEXTURE_HEIGHT;

        String defaultEntityTextureName = modElement.getRegistryName() + "_entity";
        String defaultItemTextureName = modElement.getRegistryName() + "_item";
        TexturePlan entityTexture = texturePlan(workspace, input.entityTexture, defaultEntityTextureName,
                TextureType.ENTITY, generateEntity, "entityTexture");
        TexturePlan itemTexture = texturePlan(workspace, input.itemTexture, defaultItemTextureName,
                TextureType.ITEM, generateItem, "itemTexture");
        try {
            if (generateEntity) {
                entityTexture = new TexturePlan(entityTexture.textureName(), entityTexture.file(), true,
                        renderEntityTexture(BOAT_TEXTURE_WIDTH, textureHeight, primary, secondary, modElement.getRegistryName(), chest),
                        entityTexture.existedBefore());
            } else {
                validateImageDimensions(entityTexture.file(), BOAT_TEXTURE_WIDTH, textureHeight, "entityTexture");
            }
            if (generateItem) {
                itemTexture = new TexturePlan(itemTexture.textureName(), itemTexture.file(), true,
                        renderItemIcon(primary, secondary, modElement.getRegistryName(), chest), itemTexture.existedBefore());
            } else {
                validateItemTexture(itemTexture.file());
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Failed to generate deterministic special entity textures", e);
        }

        validateGeneratedTextureTargetReusable(entityTexture, "entityTexture");
        validateGeneratedTextureTargetReusable(itemTexture, "itemTexture");

        File otherRoot = workspace.getFolderManager().getTexturesFolder(TextureType.OTHER);
        File entityCopyTarget = new File(new File(otherRoot, "entity"),
                (chest ? "chest_boat/" : "boat/") + modElement.getRegistryName() + ".png");
        validateInsideWorkspace(workspace, entityCopyTarget, "generated boat texture copy target");
        boolean entityCopyExistedBefore = entityCopyTarget.exists();
        if (entityCopyExistedBefore) {
            try {
                if (!Arrays.equals(Files.readAllBytes(entityCopyTarget.toPath()), textureBytes(entityTexture)))
                    throw new IllegalArgumentException("Generated boat texture copy target already exists with different content and would be overwritten: "
                            + displayWorkspacePath(workspace, entityCopyTarget));
            } catch (IOException e) {
                throw new IllegalArgumentException("Generated boat texture copy target exists but is not readable: "
                        + displayWorkspacePath(workspace, entityCopyTarget), e);
            }
        }

        Map<String, List<String>> procedureWarnings = new LinkedHashMap<>();
        Procedure onTickUpdate = procedureReference(workspace, input.onTickUpdate, "onTickUpdate",
                "x:number/y:number/z:number/world:world/entity:entity", procedureWarnings);
        Procedure onPlayerCollidesWith = procedureReference(workspace, input.onPlayerCollidesWith,
                "onPlayerCollidesWith", "x:number/y:number/z:number/world:world/entity:entity/sourceentity:entity",
                procedureWarnings);

        return new Preflight(entityType, displayName, rarity, creativeTabs, entityTexture, itemTexture,
                onTickUpdate, onPlayerCollidesWith, procedureWarnings, entityCopyTarget, entityCopyExistedBefore);
    }

    private static SpecialEntity buildSpecialEntity(ModElement modElement, Preflight preflight) {
        SpecialEntity specialEntity = new SpecialEntity(modElement);
        specialEntity.entityType = preflight.entityType();
        specialEntity.name = preflight.displayName();
        specialEntity.rarity = preflight.rarity();
        specialEntity.creativeTabs = new ArrayList<>(preflight.creativeTabs());
        specialEntity.entityTexture = new TextureHolder(modElement.getWorkspace(), preflight.entityTexture().textureName());
        specialEntity.itemTexture = new TextureHolder(modElement.getWorkspace(), preflight.itemTexture().textureName());
        specialEntity.onTickUpdate = preflight.onTickUpdate();
        specialEntity.onPlayerCollidesWith = preflight.onPlayerCollidesWith();
        return specialEntity;
    }

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, SpecialEntity specialEntity) {
        try {
            List<GeneratorFile> files = mcreator.getGenerator().generateElement(specialEntity, true, false);
            if (files.isEmpty())
                throw new IllegalArgumentException("The active generator emits no output for special entity elements");
            return files;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Special entity failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static OutputShape validateExpectedOutputs(MCreator mcreator, ModElement modElement, SpecialEntity specialEntity,
            List<GeneratorFile> previewFiles) {
        boolean entityOutput = false;
        boolean legacyModelOutput = false;
        boolean itemDefinitionOutput = false;
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (target.exists())
                throw new IllegalArgumentException("Generated special entity output already exists and would be overwritten: "
                        + displayWorkspacePath(mcreator.getWorkspace(), target));
            if ((modElement.getName() + "Entity.java").equals(target.getName()))
                entityOutput = true;
            if ((modElement.getRegistryName() + ".json").equals(target.getName())
                    && target.getParentFile() != null && "item".equals(target.getParentFile().getName()))
                legacyModelOutput = true;
            if ((modElement.getRegistryName() + ".json").equals(target.getName())
                    && target.getParentFile() != null && "items".equals(target.getParentFile().getName()))
                itemDefinitionOutput = true;
        }
        if (entityOutput && legacyModelOutput && itemDefinitionOutput)
            return OutputShape.CUSTOM_ENTITY;
        if (!entityOutput && legacyModelOutput && !itemDefinitionOutput)
            return OutputShape.BOAT_TYPE_EXTENSION;
        throw new IllegalArgumentException("The active generator does not emit a recognized special entity output shape");
    }

    private static void verifyGeneratedOutputs(String label, List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Canonical " + label + " generation did not write " + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Canonical " + label + " generated output differs from the generation preview: "
                        + target.getAbsolutePath());
        }
    }

    private static void validateManagedTagFiles(Workspace workspace, ModElement modElement,
            SpecialEntity specialEntity, OutputShape outputShape) throws IOException {
        boolean chest = specialEntity.isBoatChestVariant();
        String id = workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName();
        validateManagedTagFile(workspace, new TagElement(TagType.ITEMS,
                chest ? "minecraft:chest_boats" : "minecraft:boats"), id, "item boat tag");
        if (outputShape == OutputShape.CUSTOM_ENTITY)
            validateManagedTagFile(workspace, new TagElement(TagType.ENTITIES,
                    chest ? "c:boats" : "minecraft:boat"), id, "entity boat tag");
    }

    private static void validateManagedTagFile(Workspace workspace, TagElement tagElement, String expectedNewId,
            String label) throws IOException {
        File tagFile = TagsUtils.getTagFileFor(workspace, tagElement);
        if (tagFile == null || !tagFile.isFile())
            return;

        JsonObject tag;
        try {
            tag = JsonParser.parseString(Files.readString(tagFile.toPath())).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalArgumentException("Special entity generated-output collision: existing " + label
                    + " is not valid JSON: " + displayWorkspacePath(workspace, tagFile));
        }
        boolean canonicalShape = tag.has("replace") && tag.get("replace").isJsonPrimitive()
                && tag.get("replace").getAsJsonPrimitive().isBoolean() && !tag.get("replace").getAsBoolean()
                && tag.has("values") && tag.get("values").isJsonArray() && tag.size() == 2;
        if (!canonicalShape)
            throw new IllegalArgumentException("Special entity generated-output collision: existing " + label
                    + " has external content or replace semantics that canonical regeneration would overwrite: "
                    + displayWorkspacePath(workspace, tagFile));

        Set<String> preservedStringValues = new HashSet<>();
        Set<String> preservedOptionalValues = new HashSet<>();
        collectPreservedTagOutputs(workspace, tagElement, preservedStringValues, preservedOptionalValues);
        preservedStringValues.add(expectedNewId);

        Set<String> seenValues = new HashSet<>();
        for (JsonElement value : tag.getAsJsonArray("values")) {
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                String existingValue = value.getAsString();
                if (!seenValues.add("string:" + existingValue))
                    throw new IllegalArgumentException("Special entity generated-output collision: existing " + label
                            + " contains duplicate content that canonical regeneration would remove: "
                            + existingValue + " in " + displayWorkspacePath(workspace, tagFile));
                if (!preservedStringValues.contains(existingValue))
                    throw new IllegalArgumentException("Special entity generated-output collision: existing " + label
                            + " entry is not preserved workspace tag content and regeneration would overwrite it: "
                            + existingValue + " in " + displayWorkspacePath(workspace, tagFile));
            } else if (value.isJsonObject()) {
                JsonObject entryObject = value.getAsJsonObject();
                boolean optionalShape = entryObject.size() == 2 && entryObject.has("id")
                        && entryObject.get("id").isJsonPrimitive() && entryObject.get("id").getAsJsonPrimitive().isString()
                        && entryObject.has("required") && entryObject.get("required").isJsonPrimitive()
                        && entryObject.get("required").getAsJsonPrimitive().isBoolean()
                        && !entryObject.get("required").getAsBoolean();
                String existingValue = optionalShape ? entryObject.get("id").getAsString() : null;
                if (!optionalShape || !seenValues.add("optional:" + existingValue)
                        || !preservedOptionalValues.contains(existingValue))
                    throw new IllegalArgumentException("Special entity generated-output collision: existing " + label
                            + " object entry is not preserved workspace tag content and regeneration would overwrite it: "
                            + value + " in " + displayWorkspacePath(workspace, tagFile));
            } else {
                throw new IllegalArgumentException("Special entity generated-output collision: existing " + label
                        + " contains non-string external content that canonical regeneration would overwrite: "
                        + displayWorkspacePath(workspace, tagFile));
            }
        }
    }

    private static void collectPreservedTagOutputs(Workspace workspace, TagElement tagElement,
            Set<String> stringValues, Set<String> optionalValues) {
        List<TagElement.Entry> entries = workspace.getTagElements().get(tagElement);
        if (entries == null)
            return;
        for (TagElement.Entry entry : entries) {
            String rawValue = entry.name();
            if (rawValue == null || rawValue.isBlank())
                continue;
            String outputValue = tagOutputValue(workspace, tagElement.type(), rawValue);
            if (rawValue.startsWith(NameMapper.EXTERNAL_PREFIX) || rawValue.startsWith("TAG:") || rawValue.startsWith("#"))
                optionalValues.add(outputValue);
            else
                stringValues.add(outputValue);
        }
    }

    private static String tagOutputValue(Workspace workspace, TagType type, String rawValue) {
        if (rawValue.startsWith(NameMapper.MCREATOR_PREFIX) && type == TagType.ITEMS)
            return customItemTagOutputValue(workspace, rawValue);

        MappableElement mappable = type.getMappableElementProvider().apply(workspace, rawValue);
        int mappingTable = type == TagType.ITEMS ? 1 : type == TagType.ENTITIES ? 2 : 0;
        String mapped = mappable.getMappedValue(mappingTable);
        if (rawValue.startsWith("TAG:") || rawValue.startsWith("#")) {
            String tagValue = rawValue.startsWith("#") ? rawValue.substring(1) : mapped.startsWith("#")
                    ? mapped.substring(1) : mapped;
            tagValue = NameMapper.resolveModNamespace(tagValue, workspace);
            if (!tagValue.contains(":"))
                tagValue = "minecraft:" + tagValue;
            return "#" + tagValue.toLowerCase(Locale.ROOT);
        }
        if (type == TagType.ENTITIES || mapped.startsWith("#") || mapped.contains(":"))
            return mapped;
        return "minecraft:" + mapped;
    }

    private static String customItemTagOutputValue(Workspace workspace, String rawValue) {
        String elementName = rawValue.substring(NameMapper.MCREATOR_PREFIX.length()).replace(":Flowing", "");
        String suffix = "";
        int lastDot = elementName.lastIndexOf('.');
        if (lastDot >= 0) {
            suffix = elementName.substring(lastDot + 1);
            elementName = elementName.substring(0, lastDot);
        }
        ModElement element = workspace.getModElementByName(elementName);
        String registryName = element == null ? NameMapper.UNKNOWN_ELEMENT : element.getRegistryName();
        if (!suffix.isEmpty()) {
            String extension = suffix.replace("body", "chestplate").replace("legs", "leggings");
            if ("wall".equals(extension)) {
                if (registryName.endsWith("hanging_sign"))
                    registryName = registryName.substring(0, registryName.length() - "hanging_sign".length())
                            + "wall_hanging_sign";
                else if (registryName.endsWith("sign"))
                    registryName = registryName.substring(0, registryName.length() - "sign".length()) + "wall_sign";
                else
                    registryName = "wall_" + registryName;
            } else {
                registryName += "_" + extension;
            }
        }
        return workspace.getWorkspaceSettings().getModID() + ":" + registryName;
    }

    private static void verifyCanonicalJson(MCreator mcreator, ModElement modElement, SpecialEntity specialEntity,
            Preflight preflight) throws IOException {
        File jsonFile = new File(mcreator.getWorkspace().getWorkspaceFolder(),
                "elements" + File.separator + modElement.getName() + ".mod.json");
        if (!jsonFile.isFile())
            throw new IllegalStateException("Special entity canonical verification failed; missing generated element JSON");
        JsonObject root = JsonParser.parseString(Files.readString(jsonFile.toPath())).getAsJsonObject();
        JsonObject definition = root.getAsJsonObject("definition");
        if (definition == null)
            throw new IllegalStateException("Special entity canonical verification failed; generated element JSON has no definition");
        assertJsonString(definition, "entityType", specialEntity.entityType);
        assertJsonString(definition, "name", specialEntity.name);
        assertJsonString(definition, "rarity", specialEntity.rarity);
        assertJsonString(definition, "entityTexture", preflight.entityTexture().textureName());
        assertJsonString(definition, "itemTexture", preflight.itemTexture().textureName());
        if (!definition.has("creativeTabs") || !definition.get("creativeTabs").isJsonArray())
            throw new IllegalStateException("Special entity canonical verification failed; missing creativeTabs array");
        Set<String> expectedTabs = new LinkedHashSet<>(tabKeys(preflight.creativeTabs()));
        Set<String> actualTabs = new LinkedHashSet<>();
        for (JsonElement tab : definition.getAsJsonArray("creativeTabs"))
            actualTabs.add(tab.getAsString());
        if (!actualTabs.equals(expectedTabs))
            throw new IllegalStateException("Special entity canonical verification failed; creative tabs do not match the canonical definition");
    }

    private static void assertJsonString(JsonObject object, String key, String expected) {
        if (!object.has(key) || !expected.equals(object.get(key).getAsString()))
            throw new IllegalStateException("Special entity canonical verification failed; JSON field " + key
                    + " does not match the canonical definition");
    }

    private static void verifySemanticOutputs(MCreator mcreator, ModElement modElement, SpecialEntity specialEntity,
            Preflight preflight, OutputShape outputShape) throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        if (outputShape == OutputShape.CUSTOM_ENTITY)
            verifyEntityClass(mcreator, modElement, specialEntity);
        verifyRegistrationOutputs(workspace, modElement, specialEntity, outputShape);
        verifyItemModels(workspace, modElement, preflight, outputShape);
        verifyLocalization(workspace, modElement, specialEntity, outputShape);
        verifyCreativeTabMembership(workspace, modElement, preflight);
        verifyTags(workspace, modElement, specialEntity, outputShape);
    }

    private static void verifyEntityClass(MCreator mcreator, ModElement modElement, SpecialEntity specialEntity)
            throws IOException {
        File sourceRoot = GeneratorUtils.getSourceRoot(mcreator.getWorkspace(), mcreator.getWorkspace().getGeneratorConfiguration());
        if (sourceRoot == null)
            throw new IllegalStateException("Special entity generated-output verification failed; the active generator has no source root");
        String packagePath = mcreator.getWorkspace().getWorkspaceSettings().getModElementsPackage().replace('.', File.separatorChar);
        File entityFile = new File(sourceRoot, packagePath + File.separator + "entity" + File.separator
                + modElement.getName() + "Entity.java");
        if (!entityFile.isFile())
            throw new IllegalStateException("Special entity generated-output verification failed; missing entity class: "
                    + displayWorkspacePath(mcreator.getWorkspace(), entityFile));
        String source = Files.readString(entityFile.toPath()).replaceAll("\\s+", " ");
        if (!source.contains("public class " + modElement.getName() + "Entity extends " + specialEntity.entityType))
            throw new IllegalStateException("Special entity generated-output verification failed; entity class does not extend "
                    + specialEntity.entityType);
        if (specialEntity.onTickUpdate != null && !source.contains("baseTick()"))
            throw new IllegalStateException("Special entity generated-output verification failed; missing tick procedure hook");
        if (specialEntity.onPlayerCollidesWith != null && !source.contains("playerTouch("))
            throw new IllegalStateException("Special entity generated-output verification failed; missing collision procedure hook");
    }

    private static void verifyRegistrationOutputs(Workspace workspace, ModElement modElement, SpecialEntity specialEntity,
            OutputShape outputShape) throws IOException {
        String javaModName = workspace.getWorkspaceSettings().getJavaModName();
        String registryName = modElement.getRegistryName();
        String constant = modElement.getRegistryNameUpper();

        String items = readInitFile(workspace, "Items");
        if (!items.contains(constant + " = register(\"" + registryName + "\"")
                && !items.contains(constant + " = REGISTRY.register(\"" + registryName + "\""))
            throw new IllegalStateException("Special entity registration verification failed; missing boat item registration");
        if (!"COMMON".equals(specialEntity.rarity) && !items.contains("Rarity." + specialEntity.rarity))
            throw new IllegalStateException("Special entity registration verification failed; missing item rarity");

        if (outputShape == OutputShape.CUSTOM_ENTITY) {
            String entities = readInitFile(workspace, "Entities");
            if (!entities.contains(constant + " = register(\"" + registryName + "\""))
                throw new IllegalStateException("Special entity registration verification failed; missing entity registration");
            if (!entities.contains(".noLootTable()"))
                throw new IllegalStateException("Special entity registration verification failed; entity registration is missing no-loot-table behavior");
            if (!items.contains("new BoatItem(" + javaModName + "Entities." + constant + ".get()"))
                throw new IllegalStateException("Special entity registration verification failed; boat item does not reference the generated entity type");

            String renderers = readInitFile(workspace, "EntityRenderers");
            String rendererClass = specialEntity.isAnyRaft() ? "RaftRenderer" : "BoatRenderer";
            if (!renderers.contains("new " + rendererClass))
                throw new IllegalStateException("Special entity registration verification failed; missing " + rendererClass);
            if (!renderers.contains(javaModName + "Models." + constant + "_LAYER_LOCATION"))
                throw new IllegalStateException("Special entity registration verification failed; renderer does not use the generated model layer");

            String models = readInitFile(workspace, "Models");
            String modelPath = workspace.getWorkspaceSettings().getModID() + ":"
                    + (specialEntity.isBoatChestVariant() ? "chest_boat/" : "boat/") + registryName;
            if (!models.contains(constant + "_LAYER_LOCATION") || !models.contains(modelPath))
                throw new IllegalStateException("Special entity registration verification failed; missing generated boat model layer");
            String modelClass = specialEntity.isAnyRaft() ? "RaftModel" : "BoatModel";
            if (!models.contains(modelClass + "::create" + specialEntity.entityType + "Model"))
                throw new IllegalStateException("Special entity registration verification failed; missing generated boat model definition");

            String dispense = readInitFile(workspace, "DispenseBehaviors");
            if (!dispense.contains("new BoatDispenseItemBehavior(" + javaModName + "Entities." + constant + ".get()"))
                throw new IllegalStateException("Special entity registration verification failed; missing boat dispense behavior");
            return;
        }

        String boatTypes = readInitFile(workspace, "BoatTypes");
        if (!boatTypes.contains(constant + "_TYPE = new EnumProxy<>(Boat.Type.class"))
            throw new IllegalStateException("Special entity registration verification failed; missing boat type enum extension");
        if (!boatTypes.contains("\"" + workspace.getWorkspaceSettings().getModID() + ":" + registryName + "\""))
            throw new IllegalStateException("Special entity registration verification failed; boat type enum extension has the wrong resource id");
        if (!items.contains(javaModName + "BoatTypes." + constant + "_TYPE.getValue()"))
            throw new IllegalStateException("Special entity registration verification failed; boat item does not reference the generated boat type");
        if (specialEntity.onTickUpdate != null
                && (!boatTypes.contains("EntityTickEvent.Pre") || !boatTypes.contains(constant + "_TYPE.getValue()")))
            throw new IllegalStateException("Special entity registration verification failed; missing boat tick procedure hook");

        String dispense = readInitFile(workspace, "DispenseBehaviors");
        if (!dispense.contains("new BoatDispenseItemBehavior(" + javaModName + "BoatTypes." + constant + "_TYPE.getValue()"))
            throw new IllegalStateException("Special entity registration verification failed; missing boat dispense behavior");
    }

    private static String readInitFile(Workspace workspace, String suffix) throws IOException {
        File sourceRoot = GeneratorUtils.getSourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (sourceRoot == null)
            throw new IllegalStateException("Special entity generated-output verification failed; the active generator has no source root");
        String packagePath = workspace.getWorkspaceSettings().getModElementsPackage().replace('.', File.separatorChar);
        File file = new File(sourceRoot, packagePath + File.separator + "init" + File.separator
                + workspace.getWorkspaceSettings().getJavaModName() + suffix + ".java");
        if (!file.isFile())
            throw new IllegalStateException("Special entity generated-output verification failed; missing shared registration file: "
                    + displayWorkspacePath(workspace, file));
        return Files.readString(file.toPath()).replaceAll("\\s+", " ");
    }

    private static void verifyItemModels(Workspace workspace, ModElement modElement, Preflight preflight,
            OutputShape outputShape) throws IOException {
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Special entity generated-output verification failed; the active generator has no resource root");
        String modid = workspace.getWorkspaceSettings().getModID();
        String registryName = modElement.getRegistryName();

        File legacyModel = new File(resourceRoot, "assets/" + modid + "/models/item/" + registryName + ".json");
        JsonObject legacy = readJsonObject(legacyModel, "legacy item model");
        if (!legacy.has("textures") || !legacy.getAsJsonObject("textures").has("layer0")
                || !(modid + ":item/" + preflight.itemTexture().textureName()).equals(
                        legacy.getAsJsonObject("textures").get("layer0").getAsString()))
            throw new IllegalStateException("Special entity generated-output verification failed; legacy item model does not use the canonical item texture");

        if (outputShape != OutputShape.CUSTOM_ENTITY)
            return;
        File itemDefinition = new File(resourceRoot, "assets/" + modid + "/items/" + registryName + ".json");
        JsonObject definition = readJsonObject(itemDefinition, "modern item definition");
        if (!definition.has("model") || !definition.getAsJsonObject("model").has("model")
                || !(modid + ":item/" + registryName).equals(definition.getAsJsonObject("model").get("model").getAsString()))
            throw new IllegalStateException("Special entity generated-output verification failed; modern item definition does not reference the generated item model");
    }

    private static JsonObject readJsonObject(File file, String label) throws IOException {
        if (!file.isFile())
            throw new IllegalStateException("Special entity generated-output verification failed; missing " + label + ": "
                    + file.getAbsolutePath());
        try {
            return JsonParser.parseString(Files.readString(file.toPath())).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalStateException("Special entity generated-output verification failed; " + label + " is invalid JSON", e);
        }
    }

    private static void verifyLocalization(Workspace workspace, ModElement modElement, SpecialEntity specialEntity,
            OutputShape outputShape) throws IOException {
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Special entity generated-output verification failed; the active generator has no resource root");
        String modid = workspace.getWorkspaceSettings().getModID();
        File langFile = new File(resourceRoot, "assets/" + modid + "/lang/en_us.json");
        JsonObject lang = readJsonObject(langFile, "localization file");
        String entityKey = "entity." + modid + "." + modElement.getRegistryName();
        String itemKey = "item." + modid + "." + modElement.getRegistryName();
        if (outputShape == OutputShape.CUSTOM_ENTITY
                && (!lang.has(entityKey) || !specialEntity.name.equals(lang.get(entityKey).getAsString())))
            throw new IllegalStateException("Special entity generated-output verification failed; missing or mismatched entity localization");
        if (!lang.has(itemKey) || !specialEntity.name.equals(lang.get(itemKey).getAsString()))
            throw new IllegalStateException("Special entity generated-output verification failed; missing or mismatched item localization");
    }

    private static void verifyCreativeTabMembership(Workspace workspace, ModElement modElement, Preflight preflight)
            throws IOException {
        if (preflight.creativeTabs().isEmpty())
            return;
        String tabs = readInitFile(workspace, "Tabs");
        String reference = workspace.getWorkspaceSettings().getJavaModName() + "Items." + modElement.getRegistryNameUpper() + ".get()";
        int count = 0;
        int index = 0;
        while ((index = tabs.indexOf(reference, index)) >= 0) {
            count++;
            index += reference.length();
        }
        if (count != preflight.creativeTabs().size())
            throw new IllegalStateException("Special entity creative-tab verification failed; generated tab item count " + count
                    + " does not match expected count " + preflight.creativeTabs().size());
    }

    private static void verifyTags(Workspace workspace, ModElement modElement, SpecialEntity specialEntity,
            OutputShape outputShape) throws IOException {
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Special entity generated-output verification failed; the active generator has no resource root");
        String id = workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName();
        boolean chest = specialEntity.isBoatChestVariant();
        if (outputShape == OutputShape.CUSTOM_ENTITY)
            verifyTagValue(resourceRoot, chest ? "c" : "minecraft", chest ? "boats" : "boat", "entity_type", id,
                    "entity boat tag");
        verifyTagValue(resourceRoot, "minecraft", chest ? "chest_boats" : "boats", "item", id,
                "item boat tag");
    }

    private static void verifyTagValue(File resourceRoot, String namespace, String name, String folder, String id,
            String label) throws IOException {
        List<String> folders = "entity_type".equals(folder) ? List.of("entity_type", "entity_types")
                : "item".equals(folder) ? List.of("item", "items") : List.of(folder);
        File tagFile = null;
        for (String candidate : folders) {
            File file = new File(resourceRoot, "data/" + namespace + "/tags/" + candidate + "/" + name + ".json");
            if (file.isFile()) {
                tagFile = file;
                break;
            }
        }
        if (tagFile == null)
            throw new IllegalStateException("Special entity generated-output verification failed; missing " + label);
        JsonObject tag = readJsonObject(tagFile, label);
        JsonArray values = tag.has("values") && tag.get("values").isJsonArray() ? tag.getAsJsonArray("values") : null;
        if (values == null)
            throw new IllegalStateException("Special entity generated-output verification failed; " + label + " has no values array");
        for (JsonElement value : values) {
            if (value.isJsonPrimitive() && id.equals(value.getAsString()))
                return;
        }
        throw new IllegalStateException("Special entity generated-output verification failed; missing " + id + " in " + label);
    }

    private static void verifyTextureCopy(TexturePlan source, File target) throws IOException {
        if (!target.isFile())
            throw new IllegalStateException("Special entity texture-copy verification failed; missing generated entity texture copy: "
                    + target.getAbsolutePath());
        byte[] sourceBytes = source.generated() ? source.bytes() : Files.readAllBytes(source.file().toPath());
        if (!Arrays.equals(Files.readAllBytes(target.toPath()), sourceBytes))
            throw new IllegalStateException("Special entity texture-copy verification failed; generated entity texture copy does not match the canonical entity texture");
    }

    private static boolean generatedContentsEqual(GeneratorFile file, String actual) {
        String expected = file.contents();
        if (expected.equals(actual))
            return true;
        if (file.writer() == GeneratorFile.Writer.JAVA)
            return javaTokenStream(stripOrganizedImports(expected)).equals(javaTokenStream(stripOrganizedImports(actual)));
        try {
            return JsonParser.parseString(expected).equals(JsonParser.parseString(actual));
        } catch (Exception e) {
            return false;
        }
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

    private static void validateRegistrationCollisions(Workspace workspace, ModElement specialElement) {
        if (workspace.getGenerator().getGeneratorConfiguration().getGeneratorFlavor().getBaseLanguage()
                != GeneratorFlavor.BaseLanguage.JAVA)
            return;
        String ownRegistryName = specialElement.getRegistryName();
        for (ModElement existing : workspace.getModElements()) {
            if (existing == specialElement)
                continue;
            java.util.Collection<BaseType> baseTypes;
            try {
                baseTypes = existing.getBaseTypesProvided();
            } catch (Exception e) {
                continue;
            }
            if (!ownRegistryName.equalsIgnoreCase(existing.getRegistryName()))
                continue;
            if (baseTypes.contains(BaseType.ENTITY))
                throw new IllegalArgumentException("Special entity registry id '" + ownRegistryName
                        + "' collides with existing entity-registering element " + existing.getName());
            if (baseTypes.contains(BaseType.of("item")))
                throw new IllegalArgumentException("Special entity item registry id '" + ownRegistryName
                        + "' collides with existing item-registering element " + existing.getName());
        }
    }

    private static List<TabEntry> validateCreativeTabs(Workspace workspace, @Nullable String creativeTab,
            @Nullable List<String> creativeTabs) {
        List<String> raw;
        if (creativeTab != null && !creativeTab.isBlank())
            raw = List.of(creativeTab.trim());
        else if (creativeTabs == null)
            raw = List.of("TOOLS");
        else
            raw = creativeTabs;
        if (raw.size() > 16)
            throw new IllegalArgumentException("creativeTabs may contain at most 16 entries");
        List<TabEntry> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String input : raw) {
            if (input == null || input.isBlank())
                throw new IllegalArgumentException("creativeTabs entries must not be blank");
            String requested = input.trim();
            DataListEntry match = null;
            for (DataListEntry entry : ElementUtil.loadAllTabs(workspace)) {
                if (entry.getName().equalsIgnoreCase(requested)) {
                    match = entry;
                    break;
                }
            }
            if (match == null)
                throw new IllegalArgumentException("creativeTab reference not found or unsupported in the active generator: " + input);
            if (seen.add(match.getName().toLowerCase(Locale.ROOT)))
                result.add(new TabEntry(workspace, match.getName()));
        }
        return result;
    }

    private static @Nullable Procedure procedureReference(Workspace workspace, @Nullable String raw, String field,
            String providedDependencies, Map<String, List<String>> procedureWarnings) {
        if (raw == null || raw.isBlank())
            return null;
        String name = stripCustomPrefix(raw.trim());
        ModElement procedureElement = workspace.getModElementByName(name);
        if (procedureElement == null)
            throw new IllegalArgumentException(field + " references missing procedure element: " + name);
        if (procedureElement.getType() != ModElementType.PROCEDURE)
            throw new IllegalArgumentException(field + " does not reference a procedure element: " + name);
        BridgeProcedureAutomation.ProcedureAnalysis analysis = BridgeProcedureAutomation.analyzeExistingProcedure(workspace,
                procedureElement);
        if (!"none".equals(analysis.returnType()))
            throw new IllegalArgumentException(field + " must reference a non-returning procedure element, but " + name
                    + " returns " + analysis.returnType());
        Set<Dependency> provided = new HashSet<>(List.of(Dependency.fromString(providedDependencies)));
        List<String> missing = new ArrayList<>();
        for (String dependencyDescription : analysis.dependencies()) {
            int separator = dependencyDescription.indexOf(':');
            Dependency dependency = separator >= 0
                    ? new Dependency(dependencyDescription.substring(0, separator), dependencyDescription.substring(separator + 1))
                    : new Dependency(dependencyDescription, "");
            if (!provided.contains(dependency))
                missing.add(dependency.name());
        }
        if (!missing.isEmpty())
            throw new IllegalArgumentException(field + " procedure " + name + " requires unavailable dependencies: "
                    + String.join(", ", missing));
        if (!analysis.warnings().isEmpty())
            procedureWarnings.put(field, analysis.warnings());
        return new Procedure(procedureElement.getName());
    }

    private static String stripCustomPrefix(String value) {
        return value.startsWith(NameMapper.MCREATOR_PREFIX) ? value.substring(NameMapper.MCREATOR_PREFIX.length()) : value;
    }

    private static void validateGeneratedTextureTargetReusable(TexturePlan texture, String field) {
        if (!texture.generated() || !texture.existedBefore())
            return;
        try {
            if (!Arrays.equals(Files.readAllBytes(texture.file().toPath()), texture.bytes()))
                throw new IllegalArgumentException(field + " generated texture target already exists with different content and would be overwritten: "
                        + texture.file().getAbsolutePath());
        } catch (IOException e) {
            throw new IllegalArgumentException(field + " generated texture target exists but is not readable: "
                    + texture.file().getAbsolutePath(), e);
        }
    }

    private static TexturePlan texturePlan(Workspace workspace, @Nullable String input, String generatedName,
            TextureType type, boolean generated, String field) {
        String name = generated ? generatedName : normalizeTextureName(input, field);
        File file = workspace.getFolderManager().getTextureFile(name, type);
        validateInsideWorkspace(workspace, file, field);
        boolean existed = file.isFile();
        if (!generated) {
            if (!existed)
                throw new IllegalArgumentException(field + " texture not found in workspace " + type.getID()
                        + " textures: " + name);
            try {
                return new TexturePlan(name, file, false, Files.readAllBytes(file.toPath()), true);
            } catch (IOException e) {
                throw new IllegalArgumentException(field + " texture is not readable: " + name, e);
            }
        }
        if (existed) {
            try {
                return new TexturePlan(name, file, true, Files.readAllBytes(file.toPath()), true);
            } catch (IOException e) {
                throw new IllegalArgumentException(field + " generated texture target exists but is not readable: " + name, e);
            }
        }
        return new TexturePlan(name, file, true, null, false);
    }

    private static void writeTextureIfNeeded(TexturePlan texture) throws IOException {
        if (!texture.generated() || texture.existedBefore())
            return;
        if (texture.file().exists()) {
            if (!Arrays.equals(Files.readAllBytes(texture.file().toPath()), texture.bytes()))
                throw new IllegalStateException("Special entity texture verification failed; generated texture target changed concurrently: "
                        + texture.file().getAbsolutePath());
            return;
        }
        writeBytesAtomically(texture.file().toPath(), texture.bytes());
    }

    private static void cleanupTextureArtifacts(Preflight preflight, Exception cause) {
        try {
            if (!preflight.entityCopyExistedBefore() && preflight.entityCopyTarget().isFile()
                    && Arrays.equals(Files.readAllBytes(preflight.entityCopyTarget().toPath()), textureBytes(preflight.entityTexture())))
                Files.deleteIfExists(preflight.entityCopyTarget().toPath());
        } catch (Exception cleanupFailure) {
            cause.addSuppressed(cleanupFailure);
        }
        cleanupGeneratedTexture(preflight.entityTexture(), cause);
        cleanupGeneratedTexture(preflight.itemTexture(), cause);
    }

    private static void cleanupGeneratedTexture(TexturePlan texture, Exception cause) {
        try {
            if (texture.generated() && !texture.existedBefore() && texture.file().isFile()
                    && Arrays.equals(Files.readAllBytes(texture.file().toPath()), texture.bytes()))
                Files.deleteIfExists(texture.file().toPath());
        } catch (Exception cleanupFailure) {
            cause.addSuppressed(cleanupFailure);
        }
    }

    private static byte[] textureBytes(TexturePlan texture) throws IOException {
        return texture.generated() ? texture.bytes() : Files.readAllBytes(texture.file().toPath());
    }

    private static byte[] renderEntityTexture(int width, int height, Color primary, Color secondary,
            String registryName, boolean chest) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        int seed = registryName.hashCode();
        Color dark = scale(primary, 0.45);
        Color mid = scale(primary, 0.82);
        Color light = scale(primary, 1.18);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int plank = y / 8;
                int noise = Math.abs((x * 13 + y * 29 + seed) % 17);
                Color color = noise < 4 ? dark : noise < 10 ? mid : primary;
                if (plank % 2 == 0)
                    color = scale(color, 0.9);
                if (y % 8 == 0 || x % 16 == 0)
                    color = dark;
                image.setRGB(x, y, color.getRGB());
            }
        }
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(scale(secondary, 0.9));
        graphics.fillRect(0, 0, width, 2);
        graphics.fillRect(0, height - 2, width, 2);
        graphics.setColor(light);
        for (int y = 4; y < height; y += 16)
            graphics.fillRect(0, y, width, 2);
        if (chest) {
            int top = height / 2;
            graphics.setColor(scale(secondary, 0.72));
            graphics.fillRect(10, top + 10, width - 20, height - top - 20);
            graphics.setColor(scale(secondary, 1.15));
            graphics.drawRect(10, top + 10, width - 21, height - top - 21);
            graphics.fillRect(width / 2 - 4, top + 10, 8, 14);
        }
        graphics.dispose();
        return pngBytes(image);
    }

    private static byte[] renderItemIcon(Color primary, Color secondary, String registryName, boolean chest)
            throws IOException {
        int size = 16;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(scale(primary, 0.5));
        graphics.fillPolygon(new int[] { 2, 14, 12, 4 }, new int[] { 9, 9, 13, 13 }, 4);
        graphics.setColor(primary);
        graphics.fillPolygon(new int[] { 3, 13, 11, 5 }, new int[] { 8, 8, 11, 11 }, 4);
        graphics.setColor(secondary);
        graphics.fillRect(7, 3, 2, 8);
        graphics.fillRect(5, 4, 6, 2);
        if (chest) {
            graphics.setColor(scale(secondary, 0.75));
            graphics.fillRect(6, 9, 4, 3);
            graphics.setColor(scale(secondary, 1.15));
            graphics.drawRect(6, 9, 3, 2);
        }
        graphics.dispose();
        return pngBytes(image);
    }

    private static byte[] pngBytes(BufferedImage image) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", output))
            throw new IOException("No PNG writer available for generated special entity texture");
        return output.toByteArray();
    }

    private static void validateImageDimensions(File file, int width, int height, String field) {
        try {
            BufferedImage image = ImageIO.read(file);
            if (image == null || image.getWidth() != width || image.getHeight() != height)
                throw new IllegalArgumentException(field + " PNG dimensions must exactly match the required entity texture size ("
                        + width + "x" + height + "): " + file.getName());
        } catch (IOException e) {
            throw new IllegalArgumentException(field + " is not a readable PNG image: " + file.getName(), e);
        }
    }

    private static void validateItemTexture(File file) {
        try {
            BufferedImage image = ImageIO.read(file);
            if (image == null)
                throw new IllegalArgumentException("itemTexture is not a readable PNG image: " + file.getName());
            if (image.getWidth() != image.getHeight() || image.getWidth() < 16 || image.getWidth() > 1024
                    || image.getWidth() % 16 != 0)
                throw new IllegalArgumentException("itemTexture must be a square PNG with dimensions that are a multiple of 16 from 16 through 1024 pixels: "
                        + file.getName());
        } catch (IOException e) {
            throw new IllegalArgumentException("itemTexture is not a readable PNG image: " + file.getName(), e);
        }
    }

    private static Color scale(Color color, double factor) {
        return new Color(Math.min(255, (int) Math.round(color.getRed() * factor)),
                Math.min(255, (int) Math.round(color.getGreen() * factor)),
                Math.min(255, (int) Math.round(color.getBlue() * factor)));
    }

    private static Color parseColor(@Nullable String input, String field, Color defaultColor) {
        if (input == null || input.isBlank())
            return defaultColor;
        String value = input.trim();
        if (value.startsWith("#"))
            value = value.substring(1);
        if (!value.matches("[0-9a-fA-F]{6}"))
            throw new IllegalArgumentException(field + " must be an opaque hex color in #RRGGBB form");
        return new Color(Integer.parseInt(value, 16));
    }

    private static String inferEntityType(@Nullable String input, String readableName) {
        if (input != null && !input.isBlank()) {
            String normalized = input.trim().replace(" ", "").replace("_", "");
            for (String type : ENTITY_TYPES) {
                if (type.equalsIgnoreCase(normalized))
                    return type;
            }
            throw new IllegalArgumentException("entityType must be one of Boat, ChestBoat, Raft, or ChestRaft");
        }
        if (readableName.endsWith("Chest Boat"))
            return "ChestBoat";
        if (readableName.endsWith("Chest Raft"))
            return "ChestRaft";
        if (readableName.endsWith("Raft"))
            return "Raft";
        return "Boat";
    }

    private static String defaultDisplayName(String readableName, String entityType) {
        if (readableName.endsWith("Chest Boat"))
            return readableName.substring(0, readableName.length() - 10) + "Boat with Chest";
        if (readableName.endsWith("Chest Raft"))
            return readableName.substring(0, readableName.length() - 10) + "Raft with Chest";
        return readableName;
    }

    private static void validateText(String field, String value, int maxLength) {
        if (value.isEmpty() || value.length() > maxLength)
            throw new IllegalArgumentException(field + " must be 1-" + maxLength + " characters");
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (character == '\n' || character == '\r')
                throw new IllegalArgumentException(field + " must be a single line");
            if (Character.isISOControl(character))
                throw new IllegalArgumentException(field + " must not contain control characters");
        }
    }

    private static String normalizeTextureName(@Nullable String input, String field) {
        String value = input == null ? "" : input.trim();
        if (value.endsWith(".png"))
            value = value.substring(0, value.length() - 4);
        if (value.isEmpty() || value.contains("/") || value.contains("\\") || value.contains(":"))
            throw new IllegalArgumentException(field + " must be a simple workspace texture name without .png: " + input);
        return value;
    }

    private static void validateInsideWorkspace(Workspace workspace, File file, String label) {
        if (!workspace.getFolderManager().isFileInWorkspace(file))
            throw new IllegalArgumentException(label + " resolves outside the workspace: " + file.getAbsolutePath());
    }

    private static boolean isChestVariant(String entityType) {
        return "ChestBoat".equals(entityType) || "ChestRaft".equals(entityType);
    }

    private static List<String> tabKeys(List<TabEntry> creativeTabs) {
        List<String> result = new ArrayList<>();
        for (TabEntry entry : creativeTabs)
            result.add(entry.getUnmappedValue());
        return result;
    }

    private static @Nullable String procedureName(@Nullable Procedure procedure) {
        return procedure == null ? null : procedure.getName();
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
