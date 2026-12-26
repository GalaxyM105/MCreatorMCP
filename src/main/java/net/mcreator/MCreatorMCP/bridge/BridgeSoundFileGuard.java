package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.SoundElement;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Validates that canonical sound manifest regeneration will not silently discard unmanaged sound definitions.
 */
final class BridgeSoundFileGuard {

    private BridgeSoundFileGuard() {
    }

    static void validateGeneratedSoundsFile(Workspace workspace, String featureLabel) throws IOException {
        File soundsDir = workspace.getFolderManager().getSoundsDir();
        if (soundsDir == null)
            return;
        File soundsFile = new File(soundsDir.getParentFile(), "sounds.json");
        if (!soundsFile.isFile())
            return;

        JsonObject sounds;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(soundsFile.toPath()));
            if (!parsed.isJsonObject())
                throw new IllegalArgumentException("not a JSON object");
            sounds = parsed.getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalArgumentException(featureLabel + " generated-output collision: existing sounds.json "
                    + "is not valid canonical JSON and regeneration would overwrite it: "
                    + displayWorkspacePath(workspace, soundsFile));
        }

        Map<String, SoundElement> workspaceSounds = new LinkedHashMap<>();
        for (SoundElement sound : workspace.getSoundElements())
            workspaceSounds.put(sound.getName(), sound);
        Set<String> expectedKeys = new HashSet<>(workspaceSounds.keySet());
        if (!sounds.keySet().equals(expectedKeys))
            throw new IllegalArgumentException(featureLabel + " generated-output collision: existing sounds.json "
                    + "contains file-only, missing, or otherwise noncanonical sound definitions that regeneration would overwrite: "
                    + displayWorkspacePath(workspace, soundsFile));

        for (Map.Entry<String, JsonElement> entry : sounds.entrySet()) {
            SoundElement sound = workspaceSounds.get(entry.getKey());
            if (sound == null || !entry.getValue().isJsonObject()
                    || !expectedSoundDefinition(workspace, sound).equals(entry.getValue()))
                throw new IllegalArgumentException(featureLabel + " generated-output collision: existing sounds.json "
                        + "definition is not canonical generated content and regeneration would overwrite it: "
                        + entry.getKey() + " in " + displayWorkspacePath(workspace, soundsFile));
        }
    }

    private static JsonObject expectedSoundDefinition(Workspace workspace, SoundElement sound) {
        JsonObject definition = new JsonObject();
        if (sound.getSubtitle() != null && !sound.getSubtitle().isEmpty())
            definition.addProperty("subtitle", "subtitles." + sound.getName());
        JsonArray files = new JsonArray();
        for (String file : sound.getFiles()) {
            JsonObject fileEntry = new JsonObject();
            fileEntry.addProperty("name", workspace.getWorkspaceSettings().getModID() + ":" + file);
            fileEntry.addProperty("stream", "record".equals(sound.getCategory()) || "music".equals(sound.getCategory()));
            files.add(fileEntry);
        }
        definition.add("sounds", files);
        return definition;
    }

    private static String displayWorkspacePath(Workspace workspace, File file) {
        try {
            return workspace.getFolderManager().getWorkspaceFolder().toPath().relativize(file.toPath()).toString();
        } catch (Exception e) {
            return file.getAbsolutePath();
        }
    }
}
