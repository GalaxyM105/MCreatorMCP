package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.element.GeneratableElement;
import net.mcreator.element.ModElementType;
import net.mcreator.element.types.CustomElement;
import net.mcreator.minecraft.RegistryNameFixer;
import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.component.util.ThreadUtil;
import net.mcreator.ui.mcp.tools.utils.ModElementNameValidation;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import javax.swing.SwingUtilities;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Higher-level batch element lifecycle operations exposed only through built-in MCP extension tools.
 */
final class BridgeBatchLifecycle {

    private BridgeBatchLifecycle() {
    }

    static Map<String, Object> cloneElements(MCreator mcreator, List<CloneMapping> mappings) throws Exception {
        List<PreparedClone> prepared = prepareCloneMappings(mcreator, mappings);
        Map<String, LinkedHashMap<String, String>> localizationSnapshot = snapshotLocalizations(mcreator);
        List<ModElement> created = new ArrayList<>();
        List<Map<String, Object>> operations = new ArrayList<>();
        try {
            for (PreparedClone mapping : prepared) {
                Map<String, Object> result = BridgeElementLifecycle.cloneElement(mcreator, mapping.sourceElementName(),
                        mapping.targetElementName());
                ModElement createdElement = mcreator.getWorkspace().getModElementByName(mapping.targetElementName());
                if (createdElement != null)
                    created.add(createdElement);
                operations.add(successOperation("cloned", mapping.sourceElementName(), mapping.targetElementName(),
                        result));
            }
        } catch (Exception e) {
            List<String> rollbackErrors = rollbackCreatedElements(mcreator, created);
            if (rollbackErrors.isEmpty())
                restoreLocalizations(mcreator, localizationSnapshot);
            String message = "Failed to clone elements atomically at " + prepared.get(operations.size()).sourceElementName()
                    + " -> " + prepared.get(operations.size()).targetElementName() + ": " + e.getMessage()
                    + ". Rolled back " + (created.size() - rollbackErrors.size()) + " of " + created.size()
                    + " completed clones";
            if (!rollbackErrors.isEmpty())
                message += "; rollback errors: " + String.join("; ", rollbackErrors);
            throw new IllegalStateException(message, e);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("cloned", true);
        result.put("atomic", true);
        result.put("cloneCount", operations.size());
        result.put("operations", operations);
        return result;
    }

    static Map<String, Object> renameElements(MCreator mcreator, List<RenameMapping> mappings) throws Exception {
        List<PreparedRename> prepared = prepareRenameMappings(mcreator, mappings);
        Map<String, LinkedHashMap<String, String>> localizationSnapshot = snapshotLocalizations(mcreator);
        List<PreparedRename> completed = new ArrayList<>();
        List<Map<String, Object>> operations = new ArrayList<>();
        try {
            for (PreparedRename mapping : prepared) {
                Map<String, Object> result = BridgeElementLifecycle.renameElement(mcreator, mapping.sourceElementName(),
                        mapping.targetElementName());
                operations.add(successOperation(Boolean.TRUE.equals(result.get("renamed")) ? "renamed" : "alreadyNamed",
                        mapping.sourceElementName(), mapping.targetElementName(), result));
                if (Boolean.TRUE.equals(result.get("renamed")))
                    completed.add(mapping);
            }
        } catch (Exception e) {
            List<String> rollbackErrors = rollbackRenamedElements(mcreator, completed);
            if (rollbackErrors.isEmpty())
                restoreLocalizations(mcreator, localizationSnapshot);
            String message = "Failed to rename elements atomically at " + prepared.get(operations.size()).sourceElementName()
                    + " -> " + prepared.get(operations.size()).targetElementName() + ": " + e.getMessage()
                    + ". Rolled back " + (completed.size() - rollbackErrors.size()) + " of " + completed.size()
                    + " completed renames";
            if (!rollbackErrors.isEmpty())
                message += "; rollback errors: " + String.join("; ", rollbackErrors);
            throw new IllegalStateException(message, e);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("renamed", true);
        result.put("atomic", true);
        result.put("renameCount", completed.size());
        result.put("alreadyNamedCount", operations.size() - completed.size());
        result.put("operations", operations);
        return result;
    }

    static Map<String, Object> deleteElements(MCreator mcreator, List<String> elementNames) throws Exception {
        if (elementNames == null || elementNames.isEmpty())
            throw new IllegalArgumentException("elementNames must not be empty");

        LinkedHashSet<String> uniqueNames = new LinkedHashSet<>();
        List<String> validationErrors = new ArrayList<>();
        for (String elementName : elementNames) {
            if (elementName == null || elementName.isBlank()) {
                validationErrors.add("elementNames must not contain empty values");
            } else if (!uniqueNames.add(elementName)) {
                validationErrors.add("Duplicate element name in delete batch: " + elementName);
            }
        }
        List<ModElement> elements = new ArrayList<>();
        for (String elementName : uniqueNames) {
            try {
                elements.add(BridgeElementLifecycle.requireElement(mcreator, elementName));
            } catch (IllegalArgumentException e) {
                validationErrors.add(e.getMessage());
            }
        }
        if (!validationErrors.isEmpty())
            throw new IllegalArgumentException(String.join("; ", validationErrors));

        Set<String> ignoredReferences = new HashSet<>(uniqueNames);
        for (ModElement element : elements) {
            List<String> references = BridgeElementLifecycle.findBlockingReferences(mcreator, element, ignoredReferences);
            if (!references.isEmpty()) {
                validationErrors.add(element.getName() + " is referenced outside the delete batch by: "
                        + String.join(", ", references));
            }
        }
        if (!validationErrors.isEmpty())
            throw new IllegalArgumentException(String.join("; ", validationErrors));

        List<String> deleted = new ArrayList<>();
        try {
            for (ModElement element : elements) {
                mcreator.getWorkspace().removeModElement(element);
                deleted.add(element.getName());
            }
        } catch (RuntimeException e) {
            throw new IllegalStateException("Failed to delete elements after deleting " + deleted
                    + "; deletions cannot be rolled back automatically: " + e.getMessage(), e);
        }
        ThreadUtil.runOnSwingThreadAndWait(mcreator::reloadWorkspaceTabContents);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("deleted", true);
        result.put("deleteCount", deleted.size());
        result.put("elementNames", deleted);
        result.put("referencesChecked", true);
        return result;
    }

    static Map<String, Object> searchAndReplace(MCreator mcreator, String search, String replacement, boolean useRegex,
            boolean replaceLocalizations, @Nullable List<String> elementNames, boolean dryRun) throws Exception {
        if (search == null || search.isEmpty())
            throw new IllegalArgumentException("search must not be empty");
        if (replacement == null)
            throw new IllegalArgumentException("replacement must not be null");
        Pattern pattern = compileSearchPattern(search, useRegex);

        List<ModElement> targets = resolveSearchTargets(mcreator, elementNames);
        List<Map<String, Object>> operations = new ArrayList<>();
        List<Map<String, Object>> errors = new ArrayList<>();
        List<String> skippedLocked = new ArrayList<>();
        List<String> skippedUnsupported = new ArrayList<>();
        int replacementCount = 0;
        int protectedFieldsSkipped = 0;
        int changedElements = 0;

        for (ModElement element : targets) {
            GeneratableElement generatableElement = element.getGeneratableElement();
            if (element.isCodeLocked()) {
                skippedLocked.add(element.getName());
                continue;
            }
            if (generatableElement == null || generatableElement instanceof CustomElement
                    || element.getType() == ModElementType.CODE) {
                skippedUnsupported.add(element.getName());
                continue;
            }

            String originalJson = mcreator.getModElementManager().generatableElementToJSON(generatableElement);
            ReplacementResult replacementResult = replaceDefinitionStrings(originalJson, pattern, replacement, useRegex);
            replacementCount += replacementResult.replacementCount();
            protectedFieldsSkipped += replacementResult.protectedFieldsSkipped();
            if (replacementResult.replacementCount() == 0)
                continue;

            Map<String, Object> operation = new LinkedHashMap<>();
            operation.put("elementName", element.getName());
            operation.put("replacementCount", replacementResult.replacementCount());
            operation.put("dryRun", dryRun);
            if (!dryRun) {
                try {
                    List<String> jsonValidationNotes = new ArrayList<>();
                    BridgeElementLifecycle.GEResult result = BridgeElementLifecycle.deserializeValidateAndStore(mcreator,
                            element, replacementResult.json(), jsonValidationNotes::add);
                    mcreator.getWorkspace().getHistoryManager().checkpoint("mod_element_edited", element.getName());
                    changedElements++;
                    operation.put("changed", true);
                    operation.put("validationResults",
                            BridgeElementLifecycle.validationSummary(result.validationResults()));
                    if (!jsonValidationNotes.isEmpty())
                        operation.put("jsonValidationNotes", jsonValidationNotes);
                } catch (Exception e) {
                    String revertFailure = null;
                    try {
                        BridgeElementLifecycle.deserializeValidateAndStore(mcreator, element, originalJson, null);
                    } catch (Exception revertException) {
                        revertFailure = revertException.getMessage();
                    }
                    Map<String, Object> error = new LinkedHashMap<>();
                    error.put("elementName", element.getName());
                    error.put("error", e.getMessage());
                    error.put("reverted", revertFailure == null);
                    if (revertFailure != null)
                        error.put("revertError", revertFailure);
                    operation.put("changed", false);
                    operation.put("error", e.getMessage());
                    errors.add(error);
                }
            } else {
                operation.put("changed", false);
            }
            operations.add(operation);
        }

        Map<String, Object> localizationResult = replaceLocalizations(mcreator, pattern, replacement, useRegex,
                replaceLocalizations, dryRun);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", errors.isEmpty());
        result.put("dryRun", dryRun);
        result.put("elementsScanned", targets.size());
        result.put("elementsMatched", operations.size());
        result.put("elementsChanged", changedElements);
        result.put("replacementCount", replacementCount + (int) localizationResult.get("replacementCount"));
        result.put("operations", operations);
        result.put("skippedLockedElements", skippedLocked);
        result.put("skippedUnsupportedElements", skippedUnsupported);
        result.put("protectedStringFieldsSkipped", protectedFieldsSkipped);
        result.put("localizationsEnabled", replaceLocalizations);
        result.put("localizationEntriesChanged", localizationResult.get("entriesChanged"));
        result.put("localizationLanguagesChanged", localizationResult.get("languagesChanged"));
        result.put("errors", errors);
        return result;
    }

    static ReplacementResult replaceDefinitionStrings(String json, Pattern pattern, String replacement, boolean useRegex) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        if (!root.has("definition") || !root.get("definition").isJsonObject())
            return new ReplacementResult(json, 0, 0);
        JsonObject definition = root.getAsJsonObject("definition");
        int[] counts = new int[2];
        replaceObjectStrings(definition, pattern, replacement, useRegex, counts);
        return new ReplacementResult(root.toString(), counts[0], counts[1]);
    }

    static Pattern compileSearchPattern(String search, boolean useRegex) {
        try {
            return useRegex ? Pattern.compile(search) : Pattern.compile(search, Pattern.LITERAL);
        } catch (PatternSyntaxException e) {
            throw new IllegalArgumentException("Invalid search regex: " + e.getMessage(), e);
        }
    }

    private static void replaceObjectStrings(JsonObject object, Pattern pattern, String replacement, boolean useRegex,
            int[] counts) {
        for (Map.Entry<String, JsonElement> entry : new ArrayList<>(object.entrySet())) {
            JsonElement value = entry.getValue();
            if (value.isJsonObject()) {
                replaceObjectStrings(value.getAsJsonObject(), pattern, replacement, useRegex, counts);
            } else if (value.isJsonArray()) {
                replaceArrayStrings(value.getAsJsonArray(), pattern, replacement, useRegex, counts);
            } else if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                String key = entry.getKey().toLowerCase(Locale.ROOT);
                if ("name".equals(key) || key.endsWith("xml")) {
                    if (pattern.matcher(value.getAsString()).find())
                        counts[1]++;
                    continue;
                }
                ReplacementText replaced = replaceText(value.getAsString(), pattern, replacement, useRegex);
                if (replaced.replacementCount() > 0) {
                    object.addProperty(entry.getKey(), replaced.text());
                    counts[0] += replaced.replacementCount();
                }
            }
        }
    }

    private static void replaceArrayStrings(JsonArray array, Pattern pattern, String replacement, boolean useRegex,
            int[] counts) {
        for (int i = 0; i < array.size(); i++) {
            JsonElement value = array.get(i);
            if (value.isJsonObject()) {
                replaceObjectStrings(value.getAsJsonObject(), pattern, replacement, useRegex, counts);
            } else if (value.isJsonArray()) {
                replaceArrayStrings(value.getAsJsonArray(), pattern, replacement, useRegex, counts);
            } else if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                ReplacementText replaced = replaceText(value.getAsString(), pattern, replacement, useRegex);
                if (replaced.replacementCount() > 0) {
                    array.set(i, new com.google.gson.JsonPrimitive(replaced.text()));
                    counts[0] += replaced.replacementCount();
                }
            }
        }
    }

    private static ReplacementText replaceText(String input, Pattern pattern, String replacement, boolean useRegex) {
        Matcher matcher = pattern.matcher(input);
        StringBuffer output = new StringBuffer();
        int count = 0;
        try {
            while (matcher.find()) {
                count++;
                matcher.appendReplacement(output,
                        useRegex ? replacement : Matcher.quoteReplacement(replacement));
            }
        } catch (IndexOutOfBoundsException | IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid regex replacement: " + e.getMessage(), e);
        }
        matcher.appendTail(output);
        return new ReplacementText(output.toString(), count);
    }

    private static Map<String, Object> replaceLocalizations(MCreator mcreator, Pattern pattern, String replacement,
            boolean useRegex, boolean replaceLocalizations, boolean dryRun)
            throws InvocationTargetException, InterruptedException {
        AtomicReference<Map<String, Object>> result = new AtomicReference<>();
        Runnable task = () -> {
            int entriesChanged = 0;
            int replacementCount = 0;
            List<String> languagesChanged = new ArrayList<>();
            Map<String, LinkedHashMap<String, String>> pendingUpdates = new LinkedHashMap<>();
            if (replaceLocalizations) {
                for (Map.Entry<String, LinkedHashMap<String, String>> language : new LinkedHashMap<>(
                        mcreator.getWorkspace().getLanguageMap()).entrySet()) {
                    LinkedHashMap<String, String> updated = new LinkedHashMap<>(language.getValue());
                    int languageEntriesChanged = 0;
                    for (Map.Entry<String, String> entry : new ArrayList<>(updated.entrySet())) {
                        String value = entry.getValue();
                        if (value == null)
                            continue;
                        ReplacementText replaced = replaceText(value, pattern, replacement, useRegex);
                        if (replaced.replacementCount() > 0) {
                            updated.put(entry.getKey(), replaced.text());
                            languageEntriesChanged++;
                            replacementCount += replaced.replacementCount();
                        }
                    }
                    if (languageEntriesChanged > 0) {
                        languagesChanged.add(language.getKey());
                        entriesChanged += languageEntriesChanged;
                        pendingUpdates.put(language.getKey(), updated);
                    }
                }
                if (!dryRun) {
                    for (Map.Entry<String, LinkedHashMap<String, String>> update : pendingUpdates.entrySet())
                        mcreator.getWorkspace().updateLanguage(update.getKey(), update.getValue());
                }
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("entriesChanged", entriesChanged);
            item.put("replacementCount", replacementCount);
            item.put("languagesChanged", languagesChanged);
            result.set(item);
        };
        if (SwingUtilities.isEventDispatchThread()) {
            task.run();
        } else {
            AtomicReference<RuntimeException> failure = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> {
                try {
                    task.run();
                } catch (RuntimeException e) {
                    failure.set(e);
                }
            });
            if (failure.get() != null)
                throw failure.get();
        }
        return result.get();
    }

    private static List<PreparedClone> prepareCloneMappings(MCreator mcreator, List<CloneMapping> mappings) {
        if (mappings == null || mappings.isEmpty())
            throw new IllegalArgumentException("mappings must not be empty");
        List<PreparedClone> prepared = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        Set<String> targetNames = new HashSet<>();
        Map<String, String> targetRegistryNames = new LinkedHashMap<>();
        for (CloneMapping mapping : mappings) {
            String label = mapping == null ? "null mapping" : mapping.sourceElementName + " -> " + mapping.newElementName;
            try {
                if (mapping == null)
                    throw new IllegalArgumentException("mappings must not contain null values");
                ModElement source = BridgeElementLifecycle.requireElement(mcreator, mapping.sourceElementName);
                GeneratableElement sourceElement = source.getGeneratableElement();
                if (sourceElement == null)
                    throw new IllegalArgumentException("Could not load generatable element for " + source.getName());
                if (sourceElement instanceof CustomElement || source.getType() == ModElementType.CODE)
                    throw new IllegalArgumentException("Code/custom elements cannot be cloned as generated element JSON");
                String target = ModElementNameValidation.normalizeAndValidateName(mcreator.getWorkspace(),
                        mapping.newElementName);
                BridgeElementLifecycle.validateRegistryNameAvailable(mcreator.getWorkspace(), source.getType(), target);
                if (sourceElement instanceof net.mcreator.element.NamespacedGeneratableElement namespaced)
                    BridgeElementLifecycle.validateNamespacedTargetAvailable(mcreator.getWorkspace(), source.getType(),
                            target, namespaced.getNamespace());
                if (!targetNames.add(target))
                    throw new IllegalArgumentException("Duplicate clone target name in batch: " + target);
                String registryName = RegistryNameFixer.fromCamelCase(target);
                String registryKey = source.getType().getRegistryName() + ":" + registryName.toLowerCase(Locale.ROOT);
                String priorTarget = targetRegistryNames.putIfAbsent(registryKey, target);
                if (priorTarget != null && !priorTarget.equals(target)) {
                    throw new IllegalArgumentException("Clone target names " + priorTarget + " and " + target
                            + " collide on registry name " + registryName);
                }
                prepared.add(new PreparedClone(mapping.sourceElementName, target));
            } catch (IllegalArgumentException e) {
                errors.add(label + ": " + e.getMessage());
            }
        }
        if (!errors.isEmpty())
            throw new IllegalArgumentException(String.join("; ", errors));
        return prepared;
    }

    private static List<PreparedRename> prepareRenameMappings(MCreator mcreator, List<RenameMapping> mappings)
            throws Exception {
        if (mappings == null || mappings.isEmpty())
            throw new IllegalArgumentException("mappings must not be empty");
        List<PreparedRename> prepared = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        Set<String> sourceNames = new HashSet<>();
        Set<String> targetNames = new HashSet<>();
        Map<String, String> targetRegistryNames = new LinkedHashMap<>();
        for (RenameMapping mapping : mappings) {
            String label = mapping == null ? "null mapping" : mapping.elementName + " -> " + mapping.newName;
            try {
                if (mapping == null)
                    throw new IllegalArgumentException("mappings must not contain null values");
                ModElement source = BridgeElementLifecycle.requireElement(mcreator, mapping.elementName);
                if (!sourceNames.add(source.getName()))
                    throw new IllegalArgumentException("Duplicate rename source in batch: " + source.getName());
                String target = BridgeElementLifecycle.normalizeRenameTarget(mcreator, source, mapping.newName);
                boolean alreadyNamed = source.getName().equals(target);
                if (!alreadyNamed && !targetNames.add(target))
                    throw new IllegalArgumentException("Duplicate rename target name in batch: " + target);
                if (!alreadyNamed) {
                    BridgeElementLifecycle.validateRegistryNameAvailable(mcreator.getWorkspace(), source.getType(), target);
                    GeneratableElement sourceElement = source.getGeneratableElement();
                    if (sourceElement instanceof net.mcreator.element.NamespacedGeneratableElement namespaced)
                        BridgeElementLifecycle.validateNamespacedTargetAvailable(mcreator.getWorkspace(),
                                source.getType(), target, namespaced.getNamespace());
                    String registryName = RegistryNameFixer.fromCamelCase(target);
                    String registryKey = source.getType().getRegistryName() + ":" + registryName.toLowerCase(Locale.ROOT);
                    String priorTarget = targetRegistryNames.putIfAbsent(registryKey, target);
                    if (priorTarget != null && !priorTarget.equals(target)) {
                        throw new IllegalArgumentException("Rename target names " + priorTarget + " and " + target
                                + " collide on registry name " + registryName);
                    }
                    List<String> references = BridgeElementLifecycle.findBlockingReferences(mcreator, source, Set.of());
                    if (!references.isEmpty()) {
                        throw new IllegalArgumentException("Element is referenced by: " + String.join(", ", references));
                    }
                }
                prepared.add(new PreparedRename(mapping.elementName, target));
            } catch (IllegalArgumentException e) {
                errors.add(label + ": " + e.getMessage());
            }
        }
        if (!errors.isEmpty())
            throw new IllegalArgumentException(String.join("; ", errors));
        return prepared;
    }

    private static List<ModElement> resolveSearchTargets(MCreator mcreator, @Nullable List<String> elementNames) {
        if (elementNames == null)
            return new ArrayList<>(mcreator.getWorkspace().getModElements());
        if (elementNames.isEmpty())
            return List.of();
        LinkedHashSet<String> uniqueNames = new LinkedHashSet<>();
        for (String elementName : elementNames) {
            if (elementName == null || elementName.isBlank())
                throw new IllegalArgumentException("elementNames must not contain empty values");
            uniqueNames.add(elementName);
        }
        List<ModElement> result = new ArrayList<>();
        for (String elementName : uniqueNames)
            result.add(BridgeElementLifecycle.requireElement(mcreator, elementName));
        return result;
    }

    private static Map<String, LinkedHashMap<String, String>> snapshotLocalizations(MCreator mcreator) {
        AtomicReference<Map<String, LinkedHashMap<String, String>>> snapshot = new AtomicReference<>();
        ThreadUtil.runOnSwingThreadAndWait(() -> {
            Map<String, LinkedHashMap<String, String>> copy = new LinkedHashMap<>();
            mcreator.getWorkspace().getLanguageMap()
                    .forEach((language, entries) -> copy.put(language, new LinkedHashMap<>(entries)));
            snapshot.set(copy);
        });
        return snapshot.get();
    }

    private static void restoreLocalizations(MCreator mcreator,
            Map<String, LinkedHashMap<String, String>> snapshot) {
        ThreadUtil.runOnSwingThreadAndWait(() -> {
            mcreator.getWorkspace().getLanguageMap().clear();
            snapshot.forEach((language, entries) -> mcreator.getWorkspace().getLanguageMap()
                    .put(language, new LinkedHashMap<>(entries)));
            mcreator.getWorkspace().markDirty();
        });
    }

    private static Map<String, Object> successOperation(String status, String source, String target,
            Map<String, Object> details) {
        Map<String, Object> operation = new LinkedHashMap<>();
        operation.put("status", status);
        operation.put("sourceElementName", source);
        operation.put("targetElementName", target);
        operation.put("details", details);
        return operation;
    }

    private static List<String> rollbackCreatedElements(MCreator mcreator, List<ModElement> created) {
        List<String> errors = new ArrayList<>();
        for (int i = created.size() - 1; i >= 0; i--) {
            ModElement element = created.get(i);
            try {
                mcreator.getWorkspace().removeModElement(element);
            } catch (RuntimeException e) {
                errors.add(element.getName() + ": " + e.getMessage());
            }
        }
        if (!created.isEmpty())
            ThreadUtil.runOnSwingThreadAndWait(mcreator::reloadWorkspaceTabContents);
        return errors;
    }

    private static List<String> rollbackRenamedElements(MCreator mcreator, List<PreparedRename> completed) {
        List<String> errors = new ArrayList<>();
        for (int i = completed.size() - 1; i >= 0; i--) {
            PreparedRename rename = completed.get(i);
            try {
                BridgeElementLifecycle.renameElement(mcreator, rename.targetElementName(), rename.sourceElementName());
            } catch (Exception e) {
                errors.add(rename.targetElementName() + " -> " + rename.sourceElementName() + ": " + e.getMessage());
            }
        }
        return errors;
    }

    record PreparedClone(String sourceElementName, String targetElementName) {
    }

    record PreparedRename(String sourceElementName, String targetElementName) {
    }

    record ReplacementResult(String json, int replacementCount, int protectedFieldsSkipped) {
    }

    private record ReplacementText(String text, int replacementCount) {
    }

    /** Input mapping shape shared with CloneElementsTool. */
    public static class CloneMapping {
        @SchemaDescription("Exact name of the existing mod element to clone")
        public String sourceElementName;
        @SchemaDescription("CamelCase name for the new clone. Targets must not already exist.")
        public String newElementName;
    }

    /** Input mapping shape shared with RenameElementsTool. */
    public static class RenameMapping {
        @SchemaDescription("Exact name of the existing mod element to rename")
        public String elementName;
        @SchemaDescription("New CamelCase element name. Targets must not already exist, including another batch source.")
        public String newName;
    }
}
