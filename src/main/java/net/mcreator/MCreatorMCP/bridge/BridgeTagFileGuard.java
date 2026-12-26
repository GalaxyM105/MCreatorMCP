package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.generator.TagsUtils;
import net.mcreator.generator.mapping.MappableElement;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.TagType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.TagElement;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Validates that canonical tag regeneration will not silently discard file-only or malformed tag content.
 */
final class BridgeTagFileGuard {

    private BridgeTagFileGuard() {
    }

    static void validateManagedTagFile(Workspace workspace, TagElement tagElement,
            String featureLabel, String label) throws IOException {
        validateManagedTagFile(workspace, tagElement, featureLabel, label, Set.of());
    }

    static void validateManagedTagFile(Workspace workspace, TagElement tagElement,
            String featureLabel, String label, Set<String> additionalPreservedStringValues) throws IOException {
        File tagFile = TagsUtils.getTagFileFor(workspace, tagElement);
        if (tagFile == null || !tagFile.isFile())
            return;

        JsonObject tag;
        try {
            tag = JsonParser.parseString(Files.readString(tagFile.toPath())).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalArgumentException(featureLabel + " generated-output collision: existing " + label
                    + " is not valid JSON: " + displayWorkspacePath(workspace, tagFile));
        }
        boolean canonicalShape = tag.has("replace") && tag.get("replace").isJsonPrimitive()
                && tag.get("replace").getAsJsonPrimitive().isBoolean() && !tag.get("replace").getAsBoolean()
                && tag.has("values") && tag.get("values").isJsonArray() && tag.size() == 2;
        if (!canonicalShape)
            throw new IllegalArgumentException(featureLabel + " generated-output collision: existing " + label
                    + " has external content or replace semantics that canonical regeneration would overwrite: "
                    + displayWorkspacePath(workspace, tagFile));

        Set<String> preservedStringValues = new HashSet<>();
        Set<String> preservedOptionalValues = new HashSet<>();
        collectPreservedTagOutputs(workspace, tagElement, preservedStringValues, preservedOptionalValues);
        preservedStringValues.addAll(additionalPreservedStringValues);

        Set<String> seenValues = new HashSet<>();
        for (JsonElement value : tag.getAsJsonArray("values")) {
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                String existingValue = value.getAsString();
                if (!seenValues.add("string:" + existingValue))
                    throw new IllegalArgumentException(featureLabel + " generated-output collision: existing " + label
                            + " contains duplicate content that canonical regeneration would remove: "
                            + existingValue + " in " + displayWorkspacePath(workspace, tagFile));
                if (!preservedStringValues.contains(existingValue))
                    throw new IllegalArgumentException(featureLabel + " generated-output collision: existing " + label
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
                    throw new IllegalArgumentException(featureLabel + " generated-output collision: existing " + label
                            + " object entry is not preserved workspace tag content and regeneration would overwrite it: "
                            + value + " in " + displayWorkspacePath(workspace, tagFile));
            } else {
                throw new IllegalArgumentException(featureLabel + " generated-output collision: existing " + label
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

    private static String displayWorkspacePath(Workspace workspace, File file) {
        try {
            return workspace.getFolderManager().getWorkspaceFolder().toPath().relativize(file.toPath()).toString();
        } catch (Exception e) {
            return file.getAbsolutePath();
        }
    }
}
