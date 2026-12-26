package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.Sound;
import net.mcreator.element.types.Item;
import net.mcreator.generator.TagsUtils;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.minecraft.RegistryNameFixer;
import net.mcreator.minecraft.TagType;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.SoundElement;
import net.mcreator.workspace.elements.TagElement;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Atomic composition of a workspace sound event and a canonical music-disc item.
 */
final class BridgeMusicDisc {

    private static final int MAX_LENGTH_TICKS = 20 * 3600;
    private static final Set<String> RARITIES = Set.of("COMMON", "UNCOMMON", "RARE", "EPIC");

    private BridgeMusicDisc() {
    }

    static Map<String, Object> createMusicDisc(MCreator mcreator, CreateMusicDiscTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.ITEM))
            throw new IllegalArgumentException("The active generator does not support item elements");
        if (!mcreator.getGeneratorStats().hasBaseCoverage("sounds")
                || workspace.getFolderManager().getSoundsDir() == null)
            throw new IllegalArgumentException("The active generator does not support custom sounds");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.ITEM);
        rejectDetachedElementDefinition(workspace, elementName);
        SoundPlan soundPlan = preflightSound(workspace, elementName, input);
        int lengthInTicks = validateInt("lengthInTicks", input.lengthInTicks, 100, 1, MAX_LENGTH_TICKS);
        int comparatorOutput = validateInt("comparatorOutput", input.comparatorOutput, 0, 0, 15);
        String displayName = input.displayName == null || input.displayName.isBlank()
                ? net.mcreator.util.StringUtils.machineToReadableName(elementName) : input.displayName.trim();
        String description = input.musicDiscDescription == null || input.musicDiscDescription.isBlank()
                ? displayName : input.musicDiscDescription.trim();
        validateLocalizationCollisions(workspace, elementName, displayName, description);

        CreateItemTool.Args itemArgs = new CreateItemTool.Args();
        itemArgs.elementName = elementName;
        itemArgs.texture = input.texture;
        itemArgs.displayName = displayName;
        itemArgs.modelType = "Normal";
        itemArgs.creativeTab = input.creativeTab == null || input.creativeTab.isBlank() ? "TOOLS" : input.creativeTab;
        itemArgs.rarity = normalizedChoice("rarity", input.rarity, "UNCOMMON", RARITIES);
        itemArgs.stackSize = 1;
        BridgeItem.validateInput(mcreator, itemArgs);

        ModElement prospectiveElement = new ModElement(workspace, elementName, ModElementType.ITEM);
        String itemId = workspace.getWorkspaceSettings().getModID() + ":" + prospectiveElement.getRegistryName();
        TagElement musicDiscTag = new TagElement(TagType.ITEMS, "minecraft:music_discs");
        BridgeTagFileGuard.validateManagedTagFile(workspace, musicDiscTag, itemId, "Music disc", "music disc item tag");
        BridgeSoundFileGuard.validateGeneratedSoundsFile(workspace, "Music disc");
        BridgeTagSnapshot tagSnapshot = BridgeTagSnapshot.capture(workspace, List.of(musicDiscTag));

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        CreatedSound createdSound = null;
        Map<String, Object> soundResult = null;
        Map<String, Object> itemResult = null;
        try {
            String soundReference;
            if (soundPlan.createSound()) {
                Map<String, LocalizationValue> localizationSnapshot = snapshotLocalizationValues(workspace,
                        "subtitles." + soundPlan.soundName());
                soundResult = BridgeAssetCreation.createSoundEvent(mcreator, soundPlan.soundName(), input.audioFiles,
                        input.category == null || input.category.isBlank() ? "record" : input.category, input.subtitle);
                createdSound = new CreatedSound(String.valueOf(soundResult.get("soundName")), localizationSnapshot);
                soundReference = normalizeSoundReference(workspace, "CUSTOM:" + createdSound.soundName(), "soundName");
            } else {
                soundReference = soundPlan.normalizedExistingSound();
            }

            String finalSoundReference = soundReference;
            itemResult = BridgeItem.createItem(mcreator, itemArgs, createdElements, item -> {
                item.isMusicDisc = true;
                item.musicDiscMusic = new Sound(workspace, finalSoundReference);
                item.musicDiscDescription = description;
                item.musicDiscLengthInTicks = lengthInTicks;
                item.musicDiscAnalogOutput = comparatorOutput;
            });

            verifyComposition(mcreator, elementName, finalSoundReference, description, lengthInTicks,
                    comparatorOutput, soundPlan.createSound(), createdSound == null ? null : createdSound.soundName());

            ModElement createdElement = workspace.getModElementByName(elementName);
            String registryName = createdElement == null ? prospectiveElement.getRegistryName() : createdElement.getRegistryName();
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("created", true);
            result.put("atomicRollback", true);
            result.put("elementName", elementName);
            result.put("elementType", ModElementType.ITEM.getRegistryName());
            result.put("itemId", workspace.getWorkspaceSettings().getModID() + ":" + registryName);
            result.put("giveCommand", "give @p " + workspace.getWorkspaceSettings().getModID() + ":" + registryName);
            result.put("displayName", displayName);
            result.put("musicDiscDescription", description);
            result.put("soundReference", finalSoundReference);
            result.put("soundEventCreated", soundPlan.createSound());
            result.put("soundName", createdSound == null ? null : createdSound.soundName());
            result.put("lengthInTicks", lengthInTicks);
            result.put("comparatorOutput", comparatorOutput);
            result.put("compositionVerified", true);
            if (soundResult != null)
                result.put("soundEvent", soundResult);
            result.put("itemElement", itemResult);
            return result;
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            Set<String> rollbackOwners = new HashSet<>();
            rollbackOwners.add(elementName);
            for (BridgeElementCreation.CreatedElement createdElement : createdElements)
                rollbackOwners.add(createdElement.modElement().getName());
            try {
                tagSnapshot.restore(workspace, rollbackOwners);
            } catch (Exception rollbackFailure) {
                e.addSuppressed(rollbackFailure);
            }
            rollbackCreatedSound(mcreator, createdSound, e);
            try {
                mcreator.getGenerator().generateBase(true);
                BridgeWorkspaceMaintenance.runOnEdt(mcreator::reloadWorkspaceTabContents);
            } catch (Exception rollbackFailure) {
                e.addSuppressed(rollbackFailure);
            }
            throw new IllegalStateException("Music disc creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }
    }

    private record SoundPlan(boolean createSound, @Nullable String soundName,
            @Nullable String normalizedExistingSound) {
    }

    private static SoundPlan preflightSound(Workspace workspace, String elementName, CreateMusicDiscTool.Args input) {
        boolean hasAudioFiles = input.audioFiles != null && !input.audioFiles.isEmpty();
        boolean hasExistingSound = input.soundEvent != null && !input.soundEvent.isBlank();
        if (hasAudioFiles && hasExistingSound)
            throw new IllegalArgumentException("soundEvent is mutually exclusive with audioFiles; choose an existing sound or import a new one");
        if (!hasAudioFiles && !hasExistingSound)
            throw new IllegalArgumentException("Either soundEvent or audioFiles must be provided");
        if (hasAudioFiles) {
            String soundName = input.soundName == null || input.soundName.isBlank()
                    ? RegistryNameFixer.fromCamelCase(elementName) : input.soundName.trim();
            BridgeAssetCreation.validateSoundResourceName(soundName);
            soundName = RegistryNameFixer.fix(soundName);
            if (soundName.isBlank())
                throw new IllegalArgumentException("soundName does not produce a valid resource name");
            String finalSoundName = soundName;
            boolean duplicate = workspace.getSoundElements().stream()
                    .anyMatch(existing -> existing.getName().equalsIgnoreCase(finalSoundName));
            if (duplicate)
                throw new IllegalArgumentException("Sound event already exists: " + soundName);
            return new SoundPlan(true, soundName, null);
        }
        if (input.soundName != null && !input.soundName.isBlank())
            throw new IllegalArgumentException("soundName is ignored unless audioFiles is provided");
        if (input.category != null && !input.category.isBlank())
            throw new IllegalArgumentException("category is ignored unless audioFiles is provided");
        if (input.subtitle != null && !input.subtitle.isBlank())
            throw new IllegalArgumentException("subtitle is ignored unless audioFiles is provided");
        return new SoundPlan(false, null, normalizeSoundReference(workspace, input.soundEvent, "soundEvent"));
    }

    private static String normalizeSoundReference(Workspace workspace, String rawInput, String field) {
        String raw = rawInput.trim();
        List<DataListEntry> entries = ElementUtil.loadAllSounds(workspace);
        if (raw.startsWith("CUSTOM:")) {
            String custom = raw.substring("CUSTOM:".length());
            for (DataListEntry entry : entries) {
                if (entry.getName().equalsIgnoreCase("CUSTOM:" + custom))
                    return entry.getName();
            }
            throw new IllegalArgumentException(field + " references missing custom sound: " + rawInput);
        }
        String candidate = raw;
        int separator = candidate.indexOf(':');
        if (separator >= 0) {
            String namespace = candidate.substring(0, separator);
            String path = candidate.substring(separator + 1);
            if ("custom".equalsIgnoreCase(namespace) || namespace.equalsIgnoreCase(workspace.getWorkspaceSettings().getModID())) {
                for (DataListEntry entry : entries) {
                    if (entry.getName().equalsIgnoreCase("CUSTOM:" + path))
                        return entry.getName();
                }
                throw new IllegalArgumentException(field + " references missing custom sound: " + rawInput);
            }
            if (!"minecraft".equalsIgnoreCase(namespace))
                throw new IllegalArgumentException(field + " does not support external sound references: " + rawInput);
            candidate = path;
        }
        for (DataListEntry entry : entries) {
            if (!entry.getName().startsWith("CUSTOM:") && entry.getName().equalsIgnoreCase(candidate))
                return entry.getName();
        }
        throw new IllegalArgumentException(field + " sound reference not found or unsupported in the active generator: "
                + rawInput);
    }

    private record LocalizationValue(boolean present, String value) {
    }

    private record CreatedSound(String soundName, Map<String, LocalizationValue> localizationSnapshot) {
    }

    private static Map<String, LocalizationValue> snapshotLocalizationValues(Workspace workspace, String key) {
        Map<String, LocalizationValue> snapshot = new LinkedHashMap<>();
        for (Map.Entry<String, LinkedHashMap<String, String>> language : workspace.getLanguageMap().entrySet()) {
            snapshot.put(language.getKey(), new LocalizationValue(language.getValue().containsKey(key),
                    language.getValue().get(key)));
        }
        return snapshot;
    }

    private static void rollbackCreatedSound(MCreator mcreator, @Nullable CreatedSound createdSound, Exception cause) {
        if (createdSound == null)
            return;
        try {
            BridgeWorkspaceMaintenance.runOnEdt(() -> {
                Workspace workspace = mcreator.getWorkspace();
                SoundElement soundElement = null;
                for (SoundElement candidate : workspace.getSoundElements()) {
                    if (candidate.getName().equals(createdSound.soundName())) {
                        soundElement = candidate;
                        break;
                    }
                }
                if (soundElement != null)
                    workspace.removeSoundElement(soundElement);
                String localizationKey = "subtitles." + createdSound.soundName();
                for (Map.Entry<String, LinkedHashMap<String, String>> language : workspace.getLanguageMap().entrySet()) {
                    LocalizationValue before = createdSound.localizationSnapshot().get(language.getKey());
                    if (before == null)
                        continue;
                    if (before.present())
                        language.getValue().put(localizationKey, before.value());
                    else
                        language.getValue().remove(localizationKey);
                }
                workspace.markDirty();
            });
        } catch (Exception rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
    }

    private static void verifyComposition(MCreator mcreator, String elementName, String soundReference,
            String description, int lengthInTicks, int comparatorOutput, boolean customSoundCreated,
            @Nullable String createdSoundName) throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        ModElement modElement = workspace.getModElementByName(elementName);
        if (modElement == null)
            throw new IllegalStateException("Music disc verification failed; created element is missing");
        if (!(modElement.getGeneratableElement() instanceof Item item) || !item.isMusicDisc)
            throw new IllegalStateException("Music disc verification failed; canonical element is not a music disc item");
        if (!soundReference.equals(item.musicDiscMusic.getUnmappedValue()))
            throw new IllegalStateException("Music disc verification failed; canonical sound reference does not match");
        if (!description.equals(item.musicDiscDescription) || item.musicDiscLengthInTicks != lengthInTicks
                || item.musicDiscAnalogOutput != comparatorOutput)
            throw new IllegalStateException("Music disc verification failed; canonical disc properties do not match");

        String modid = workspace.getWorkspaceSettings().getModID();
        String registryName = modElement.getRegistryName();
        File songFile = new File(workspace.getGenerator().getResourceRoot(),
                "data" + File.separator + modid + File.separator + "jukebox_song" + File.separator + registryName + ".json");
        if (!songFile.isFile())
            throw new IllegalStateException("Music disc verification failed; missing jukebox song JSON: " + songFile);
        JsonObject song = JsonParser.parseString(Files.readString(songFile.toPath())).getAsJsonObject();
        String expectedMappedSound = item.musicDiscMusic.getMappedValue();
        if (!expectedMappedSound.equals(song.get("sound_event").getAsString()))
            throw new IllegalStateException("Music disc verification failed; jukebox song sound_event does not match canonical generation");
        if (song.get("comparator_output").getAsInt() != comparatorOutput)
            throw new IllegalStateException("Music disc verification failed; jukebox song comparator output does not match");
        double expectedSeconds = Math.max(lengthInTicks, 1) / 20.0;
        if (Math.abs(song.get("length_in_seconds").getAsDouble() - expectedSeconds) > 0.0001)
            throw new IllegalStateException("Music disc verification failed; jukebox song length does not match");

        TagElement musicDiscTag = new TagElement(TagType.ITEMS, "minecraft:music_discs");
        File tagFile = TagsUtils.getTagFileFor(workspace, musicDiscTag);
        if (tagFile == null || !tagFile.isFile())
            throw new IllegalStateException("Music disc verification failed; missing minecraft:music_discs tag file");
        JsonObject tag = JsonParser.parseString(Files.readString(tagFile.toPath())).getAsJsonObject();
        boolean tagContainsItem = false;
        for (JsonElement value : tag.getAsJsonArray("values")) {
            if (value.isJsonPrimitive() && value.getAsString().equals(modid + ":" + registryName))
                tagContainsItem = true;
        }
        if (!tagContainsItem)
            throw new IllegalStateException("Music disc verification failed; minecraft:music_discs tag does not contain the item");

        if (customSoundCreated) {
            File soundsJson = new File(workspace.getFolderManager().getSoundsDir().getParentFile(), "sounds.json");
            if (!soundsJson.isFile())
                throw new IllegalStateException("Music disc verification failed; missing generated sounds.json");
            String soundsContents = Files.readString(soundsJson.toPath());
            if (!soundsContents.contains('"' + createdSoundName + '"'))
                throw new IllegalStateException("Music disc verification failed; generated sounds.json does not contain the new sound event");
        }

        LinkedHashMap<String, String> english = workspace.getLanguageMap().get("en_us");
        if (english == null || !description.equals(english.get("item." + modid + "." + registryName + ".desc")))
            throw new IllegalStateException("Music disc verification failed; disc description localization does not match");
    }

    private static void rejectDetachedElementDefinition(Workspace workspace, String elementName) {
        File elementsFolder = new File(workspace.getWorkspaceFolder(), "elements");
        String fileName = elementName + ".mod.json";
        File[] matches = elementsFolder.listFiles((directory, name) -> name.equalsIgnoreCase(fileName));
        if (matches != null && matches.length > 0)
            throw new IllegalArgumentException("A detached item definition already exists and would be overwritten: "
                    + matches[0].getAbsolutePath());
    }

    private static void validateLocalizationCollisions(Workspace workspace, String elementName, String displayName,
            String description) {
        LinkedHashMap<String, String> english = workspace.getLanguageMap().get("en_us");
        if (english == null)
            return;
        String registryName = new ModElement(workspace, elementName, ModElementType.ITEM).getRegistryName();
        String modid = workspace.getWorkspaceSettings().getModID();
        validateLocalizationValue(english, "item." + modid + "." + registryName, displayName);
        validateLocalizationValue(english, "item." + modid + "." + registryName + ".desc", description);
    }

    private static void validateLocalizationValue(LinkedHashMap<String, String> english, String key, String expected) {
        if (english.containsKey(key) && !expected.equals(english.get(key)))
            throw new IllegalArgumentException("Music disc localization collision: existing en_us value for " + key
                    + " would be overwritten by canonical generation");
    }

    private static String normalizedChoice(String field, @Nullable String input, String defaultValue, Set<String> choices) {
        String value = input == null || input.isBlank() ? defaultValue : input.trim().toUpperCase(Locale.ROOT);
        if (!choices.contains(value))
            throw new IllegalArgumentException(field + " must be one of COMMON, UNCOMMON, RARE, or EPIC");
        return value;
    }

    private static int validateInt(String field, @Nullable Integer input, int defaultValue, int min, int max) {
        int value = input == null ? defaultValue : input;
        if (value < min || value > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return value;
    }
}
