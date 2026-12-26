package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.EntityEntry;
import net.mcreator.element.types.Attribute;
import net.mcreator.generator.GeneratorUtils;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.ui.MCreator;
import net.mcreator.util.StringUtils;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class BridgeAttribute {

    private static final Set<String> SENTIMENTS = Set.of("POSITIVE", "NEUTRAL", "NEGATIVE");
    private static final Set<String> NON_LIVING_VANILLA_ENTITIES = Set.of(
            "EntityAreaEffectCloud", "EntityArrow", "EntityBoat", "EntityChestBoat", "EntityAcaciaBoat",
            "EntityAcaciaChestBoat", "EntityBambooChestRaft", "EntityBambooRaft", "EntityBirchBoat",
            "EntityBirchChestBoat", "EntityBreezeWindCharge", "EntityCherryBoat", "EntityCherryChestBoat",
            "EntityCushion", "EntityDarkOakBoat", "EntityDarkOakChestBoat", "EntityDragonFireball", "EntityEgg",
            "EntityEnderCrystal", "EntityEnderEye", "EntityEnderPearl", "EntityEvokerFangs", "EntityExpBottle",
            "EntityFallingBlock", "EntityFireball", "EntityFireworkRocket", "EntityGlowItemFrame", "EntityItem",
            "EntityItemFrame", "EntityJungleBoat", "EntityJungleChestBoat", "EntityLeashKnot", "EntityLightningBolt",
            "EntityLlamaSpit", "EntityMangroveBoat", "EntityMangroveChestBoat", "EntityMarker", "EntityMinecart",
            "EntityMinecartChest", "EntityMinecartCommandBlock", "EntityMinecartFurnace", "EntityMinecartHopper",
            "EntityMinecartMobSpawner", "EntityMinecartTNT", "EntityOminousItemSpawner", "EntityPainting",
            "EntityPaleOakBoat", "EntityPaleOakChestBoat", "EntityPoplarBoat", "EntityPoplarChestBoat", "EntityPotion",
            "EntityPotionLingering", "EntityShulkerBullet", "EntitySmallFireball", "EntitySnowball",
            "EntitySpectralArrow", "EntitySpruceBoat", "EntitySpruceChestBoat", "EntityTNTPrimed", "EntityTrident",
            "EntityWindCharge", "EntityWitherSkull", "EntityXPOrb", "EntityBlockDisplay", "EntityInteraction",
            "EntityItemDisplay", "EntityTextDisplay");
    private static final Pattern RANGED_ATTRIBUTE_PATTERN = Pattern.compile(
            "new RangedAttribute\\(\"attribute\\.([a-z0-9_.-]+)\\.([a-z0-9_.-]+)\",\\s*([^,]+?)d,\\s*([^,]+?)d,\\s*([^,)]+?)d\\)");

    private BridgeAttribute() {
    }

    static Map<String, Object> createAttribute(MCreator mcreator, CreateAttributeTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.ATTRIBUTE))
            throw new IllegalArgumentException("The active generator does not support attribute elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName,
                ModElementType.ATTRIBUTE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.ATTRIBUTE);
        Attribute attribute = buildAttribute(workspace, modElement, input);
        List<String> localizationKeys = validatedLocalizationKeys(mcreator, attribute);
        validateLocalizationCollisions(workspace, attribute, localizationKeys);
        File sharedOutput = sharedAttributesFile(workspace);
        validateSharedOutputCollision(workspace, sharedOutput);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("registryName", modElement.getRegistryName());
        extra.put("attributeKey", "attribute." + workspace.getWorkspaceSettings().getModID() + "." + modElement.getRegistryName());
        extra.put("sentiment", attribute.sentiment);
        extra.put("minValue", attribute.minValue);
        extra.put("maxValue", attribute.maxValue);
        extra.put("defaultValue", attribute.defaultValue);
        extra.put("addToAllEntities", attribute.addToAllEntities);
        extra.put("addToPlayers", attribute.addToPlayers);
        extra.put("entities", attribute.entities.stream().map(EntityEntry::getUnmappedValue).toList());
        extra.put("localizationKeys", localizationKeys);
        extra.put("generatedOutputs", List.of(workspaceRelativePath(workspace, sharedOutput)));

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> result = BridgeElementCreation.storeNewElement(mcreator, modElement, attribute, extra,
                createdElements);
        BridgeElementCreation.CreatedElement createdElement = BridgeElementCreation.findCreatedElement(createdElements,
                modElement);
        try {
            verifyManagedAttributeOutputs(workspace, modElement, attribute, localizationKeys, sharedOutput);
            result.put("atomicRollback", true);
            return result;
        } catch (Exception e) {
            BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, modElement, e,
                    () -> BridgeElementCreation.restoreCreatedElementLocalizations(workspace,
                            createdElement == null ? List.of() : List.of(createdElement)));
            throw e;
        }
    }

    private static Attribute buildAttribute(Workspace workspace, ModElement modElement, CreateAttributeTool.Args input) {
        Attribute attribute = new Attribute(modElement);
        attribute.name = validateText("displayName",
                input.displayName == null || input.displayName.isBlank()
                        ? StringUtils.machineToReadableName(modElement.getName()) : input.displayName.trim(), 256);
        attribute.minValue = finiteDouble("minValue", input.minValue, 0.0d);
        attribute.maxValue = finiteDouble("maxValue", input.maxValue, 1.0d);
        attribute.defaultValue = finiteDouble("defaultValue", input.defaultValue, 0.0d);
        if (attribute.minValue > attribute.maxValue)
            throw new IllegalArgumentException("minValue must be less than or equal to maxValue");
        if (attribute.defaultValue < attribute.minValue || attribute.defaultValue > attribute.maxValue)
            throw new IllegalArgumentException("defaultValue must be between minValue and maxValue");
        attribute.sentiment = validateSentiment(input.sentiment);
        attribute.addToAllEntities = input.addToAllEntities != null && input.addToAllEntities;
        attribute.addToPlayers = input.addToPlayers != null && input.addToPlayers;
        attribute.entities = parseEntities(workspace, input.entities);
        if (attribute.addToAllEntities && !attribute.entities.isEmpty())
            throw new IllegalArgumentException("entities must be empty when addToAllEntities is true because generated output ignores the specific entity list");
        if (!attribute.addToAllEntities && !attribute.addToPlayers && attribute.entities.isEmpty())
            throw new IllegalArgumentException("entities must contain at least one entity when neither addToAllEntities nor addToPlayers is true");
        return attribute;
    }

    private static double finiteDouble(String field, @Nullable Double value, double defaultValue) {
        double result = value == null ? defaultValue : value;
        if (!Double.isFinite(result))
            throw new IllegalArgumentException(field + " must be finite");
        return result;
    }

    private static String validateSentiment(@Nullable String input) {
        if (input == null || input.isBlank())
            return "POSITIVE";
        String normalized = input.trim().toUpperCase(Locale.ENGLISH);
        if (!SENTIMENTS.contains(normalized))
            throw new IllegalArgumentException("sentiment must be one of POSITIVE, NEUTRAL, NEGATIVE: " + input);
        return normalized;
    }

    private static List<EntityEntry> parseEntities(Workspace workspace, @Nullable List<String> input) {
        List<EntityEntry> result = new ArrayList<>();
        if (input == null)
            return result;
        Set<String> unique = new LinkedHashSet<>();
        for (int i = 0; i < input.size(); i++) {
            String field = "entities[" + i + "]";
            String normalized = BridgeBiome.normalizeMappableReference(workspace, input.get(i), field,
                    ElementUtil.loadAllSpawnableEntities(workspace), "entities", 2, "entity");
            validateLivingEntityTarget(workspace, normalized, field);
            if (!unique.add(normalized))
                throw new IllegalArgumentException(field + " duplicates entity: " + normalized);
            result.add(new EntityEntry(workspace, normalized));
        }
        return result;
    }

    private static void validateLivingEntityTarget(Workspace workspace, String normalized, String field) {
        if (normalized.startsWith("CUSTOM:")) {
            ModElement element = workspace.getModElementByName(normalized.substring("CUSTOM:".length()));
            if (element == null || element.getType() != ModElementType.LIVINGENTITY)
                throw new IllegalArgumentException(field + " must reference a custom living entity element: " + normalized);
            return;
        }
        if (NON_LIVING_VANILLA_ENTITIES.contains(normalized))
            throw new IllegalArgumentException(field + " must reference a living entity that supports attributes, not non-living entity "
                    + normalized);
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

    private static List<String> validatedLocalizationKeys(MCreator mcreator, Attribute attribute) {
        List<String> keys = mcreator.getGenerator().getElementLocalizationKeys(attribute);
        if (keys == null || keys.size() != 1)
            throw new IllegalArgumentException("The active generator does not expose exactly the canonical attribute localization key");
        return List.copyOf(keys);
    }

    private static void validateLocalizationCollisions(Workspace workspace, Attribute attribute,
            List<String> localizationKeys) {
        LinkedHashMap<String, String> english = workspace.getLanguageMap().get("en_us");
        if (english == null)
            return;
        for (String key : localizationKeys) {
            if (english.containsKey(key) && !attribute.name.equals(english.get(key)))
                throw new IllegalArgumentException("attribute localization collision: existing en_us value for " + key
                        + " would be overwritten by canonical generation");
        }
    }

    private static void validateSharedOutputCollision(Workspace workspace, File sharedOutput) {
        if (!sharedOutput.isFile())
            return;
        if (!isTrackedGeneratedFile(workspace, sharedOutput))
            throw new IllegalArgumentException("Generated attribute shared output is not tracked as canonical generator output and would be overwritten: "
                    + workspaceRelativePath(workspace, sharedOutput));
    }

    private static boolean isTrackedGeneratedFile(Workspace workspace, File file) {
        if (!(workspace.getMetadata("files") instanceof List<?> files))
            return false;
        String path = workspace.getFolderManager().getPathInWorkspace(file).replace(File.separator, "/");
        return files.stream().map(Object::toString).anyMatch(path::equals);
    }

    private static File sharedAttributesFile(Workspace workspace) {
        File sourceRoot = GeneratorUtils.getSourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (sourceRoot == null)
            throw new IllegalArgumentException("The active generator does not expose a Java source root for attribute generation");
        String packagePath = workspace.getWorkspaceSettings().getModElementsPackage().replace('.', File.separatorChar);
        return new File(sourceRoot, packagePath + File.separator + "init" + File.separator
                + workspace.getWorkspaceSettings().getJavaModName() + "Attributes.java");
    }

    private static void verifyManagedAttributeOutputs(Workspace workspace, ModElement modElement, Attribute attribute,
            List<String> localizationKeys, File sharedOutput) throws IOException {
        if (!sharedOutput.isFile())
            throw new IllegalStateException("Attribute generated-output verification failed; missing shared registration output: "
                    + sharedOutput.getAbsolutePath());
        verifyRegistrationOutput(Files.readString(sharedOutput.toPath()), workspace, modElement, attribute);
        verifyLocalization(workspace, localizationKeys, attribute);
    }

    private static void verifyRegistrationOutput(String source, Workspace workspace, ModElement modElement,
            Attribute attribute) {
        String compact = source.replaceAll("\\s+", " ");
        String marker = modElement.getRegistryNameUpper() + " = REGISTRY.register(\"" + modElement.getRegistryName() + "\"";
        int first = compact.indexOf(marker);
        if (first < 0)
            throw new IllegalStateException("Attribute registration verification failed; missing exact registration for "
                    + modElement.getRegistryName());
        if (compact.indexOf(marker, first + marker.length()) >= 0)
            throw new IllegalStateException("Attribute registration verification failed; duplicate registration for "
                    + modElement.getRegistryName());
        int next = compact.indexOf("= REGISTRY.register(\"", first + marker.length());
        String block = compact.substring(first, next < 0 ? compact.length() : next);
        Matcher matcher = RANGED_ATTRIBUTE_PATTERN.matcher(block);
        if (!matcher.find())
            throw new IllegalStateException("Attribute registration verification failed; missing RangedAttribute construction for "
                    + modElement.getRegistryName());
        if (!workspace.getWorkspaceSettings().getModID().equals(matcher.group(1))
                || !modElement.getRegistryName().equals(matcher.group(2)))
            throw new IllegalStateException("Attribute registration verification failed; mismatched attribute translation key for "
                    + modElement.getRegistryName());
        assertDouble("defaultValue", attribute.defaultValue, matcher.group(3));
        assertDouble("minValue", attribute.minValue, matcher.group(4));
        assertDouble("maxValue", attribute.maxValue, matcher.group(5));
        boolean hasSentiment = block.contains(".setSentiment(Attribute.Sentiment." + attribute.sentiment + ")");
        if (!"POSITIVE".equals(attribute.sentiment) && !hasSentiment)
            throw new IllegalStateException("Attribute registration verification failed; missing sentiment " + attribute.sentiment);
        if ("POSITIVE".equals(attribute.sentiment) && block.contains(".setSentiment("))
            throw new IllegalStateException("Attribute registration verification failed; unexpected explicit sentiment for POSITIVE attribute");

        int eventIndex = compact.indexOf("addAttributes(EntityAttributeModificationEvent event)");
        if (eventIndex < 0)
            throw new IllegalStateException("Attribute registration verification failed; missing EntityAttributeModificationEvent handler");
        String eventBlock = compact.substring(eventIndex);
        String upper = modElement.getRegistryNameUpper();
        if (attribute.addToAllEntities) {
            if (!eventBlock.contains("event.getTypes().forEach(entity -> event.add(entity, " + upper + "))"))
                throw new IllegalStateException("Attribute registration verification failed; missing all-entities attachment");
        } else {
            if (!attribute.entities.isEmpty() && !eventBlock.contains("forEach(entity -> event.add(entity, " + upper + "));"))
                throw new IllegalStateException("Attribute registration verification failed; missing specific-entity attachment");
            if (attribute.addToPlayers && !eventBlock.contains("event.add(EntityTypes.PLAYER, " + upper + ")")
                    && !eventBlock.contains("event.add(EntityType.PLAYER, " + upper + ")"))
                throw new IllegalStateException("Attribute registration verification failed; missing player attachment");
        }
    }

    private static void assertDouble(String field, double expected, String generated) {
        double generatedValue;
        try {
            generatedValue = Double.parseDouble(generated.trim());
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Attribute registration verification failed; generated " + field + " is not numeric: "
                    + generated, e);
        }
        DecimalFormat generatorFormat = new DecimalFormat("0.##########", DecimalFormatSymbols.getInstance(Locale.ENGLISH));
        double generatorRoundedExpected = Double.parseDouble(generatorFormat.format(expected));
        if (generatorRoundedExpected != generatedValue)
            throw new IllegalStateException("Attribute registration verification failed; generated " + field + " "
                    + generated + " does not match generator-rounded " + expected);
    }

    private static void verifyLocalization(Workspace workspace, List<String> localizationKeys, Attribute attribute)
            throws IOException {
        LinkedHashMap<String, String> english = workspace.getLanguageMap().get("en_us");
        if (english == null)
            throw new IllegalStateException("Attribute localization verification failed; missing en_us language map");
        for (String key : localizationKeys) {
            if (!attribute.name.equals(english.get(key)))
                throw new IllegalStateException("Attribute localization verification failed; missing or mismatched en_us key " + key);
        }

        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Attribute localization verification failed; the active generator has no resource root");
        File langFile = new File(resourceRoot, "assets/" + workspace.getWorkspaceSettings().getModID() + "/lang/en_us.json");
        if (!langFile.isFile())
            throw new IllegalStateException("Attribute localization verification failed; missing generated localization file");
        try {
            JsonObject lang = JsonParser.parseString(Files.readString(langFile.toPath())).getAsJsonObject();
            for (String key : localizationKeys) {
                if (!lang.has(key) || !attribute.name.equals(lang.get(key).getAsString()))
                    throw new IllegalStateException("Attribute generated-output verification failed; missing or mismatched localization key "
                            + key);
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Attribute generated-output verification failed; localization file is invalid", e);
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
