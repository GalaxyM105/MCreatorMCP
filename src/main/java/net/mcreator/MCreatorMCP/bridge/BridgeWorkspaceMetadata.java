package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.GeneratableElement;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.TabEntry;
import net.mcreator.element.types.interfaces.ITabContainedElement;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.RegistryNameFixer;
import net.mcreator.minecraft.TagType;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.TagElement;
import net.mcreator.workspace.elements.VariableElement;
import net.mcreator.workspace.elements.VariableType;
import net.mcreator.workspace.elements.VariableTypeLoader;

import javax.annotation.Nullable;
import javax.swing.SwingUtilities;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Workspace metadata operations that extend upstream variable/tag primitives without duplicating them.
 */
final class BridgeWorkspaceMetadata {

    private static final Set<TagType> READ_ONLY_TAG_TYPES = Set.of(TagType.PAINTING_VARIANTS,
            TagType.BANNER_PATTERNS, TagType.POINTS_OF_INTEREST, TagType.VILLAGER_TRADES);

    private BridgeWorkspaceMetadata() {
    }

    static Map<String, Object> updateVariable(MCreator mcreator, String variableName, @Nullable String variableTypeName,
            @Nullable VariableType.Scope variableScope, @Nullable String initialValue)
            throws InvocationTargetException, InterruptedException {
        if (!mcreator.getGeneratorStats().hasBaseCoverage("variables")) {
            throw new IllegalArgumentException("Generator does not support variables");
        }
        if (variableName == null || variableName.isBlank()) {
            throw new IllegalArgumentException("variableName must not be empty");
        }
        String cleanName = variableName.trim();
        AtomicReference<Map<String, Object>> result = new AtomicReference<>();
        runOnEdt(() -> {
            Workspace workspace = mcreator.getWorkspace();
            VariableElement variable = workspace.getVariableElementByName(cleanName);
            if (variable == null) {
                throw new IllegalArgumentException("Variable not found: " + cleanName);
            }

            VariableType oldType = variable.getType();
            VariableType newType = oldType;
            if (variableTypeName != null) {
                if (variableTypeName.isBlank()) {
                    throw new IllegalArgumentException("variableType must not be empty when supplied");
                }
                newType = VariableTypeLoader.INSTANCE.fromName(variableTypeName.trim());
                if (newType == null || !VariableTypeLoader.INSTANCE.getGlobalVariableTypes(
                        mcreator.getGeneratorConfiguration()).contains(newType)) {
                    throw new IllegalArgumentException("Invalid or unsupported variableType: " + variableTypeName);
                }
            }

            VariableType.Scope newScope = variableScope != null ? variableScope : variable.getScope();
            VariableType.Scope[] supportedScopes = newType.getSupportedScopesWithoutLocal(
                    mcreator.getGeneratorConfiguration());
            if (!Arrays.asList(supportedScopes).contains(newScope)) {
                throw new IllegalArgumentException("Scope not supported for this variable type: " + newScope);
            }

            Object oldValue = variable.getValue();
            boolean typeChanged = !Objects.equals(oldType == null ? null : oldType.getName(), newType.getName());
            Object newValue = oldValue;
            boolean initialValueIgnored = false;
            if (initialValue != null) {
                if (initialValue.isBlank() && (newType == VariableTypeLoader.BuiltInTypes.LOGIC
                        || newType == VariableTypeLoader.BuiltInTypes.NUMBER
                        || newType == VariableTypeLoader.BuiltInTypes.DIRECTION)) {
                    throw new IllegalArgumentException("initialValue must not be empty for " + newType.getName()
                            + " variables");
                }
                if (newType == VariableTypeLoader.BuiltInTypes.LOGIC) {
                    String raw = initialValue.trim();
                    if (raw.equalsIgnoreCase("true") || raw.equals("1")) {
                        newValue = "true";
                    } else if (raw.equalsIgnoreCase("false") || raw.equals("0")) {
                        newValue = "false";
                    } else {
                        throw new IllegalArgumentException("Invalid initialValue for logic variable, use true or false");
                    }
                } else if (newType == VariableTypeLoader.BuiltInTypes.NUMBER) {
                    String raw = initialValue.trim();
                    try {
                        if (!Double.isFinite(Double.parseDouble(raw))) {
                            throw new IllegalArgumentException(
                                    "Invalid initialValue for number variable, must be a finite number");
                        }
                    } catch (NumberFormatException e) {
                        throw new IllegalArgumentException("Invalid initialValue for number variable, must be a number");
                    }
                    newValue = raw;
                } else if (newType == VariableTypeLoader.BuiltInTypes.DIRECTION) {
                    String raw = initialValue.trim();
                    newValue = DataListLoader.loadDataList("directions").stream().map(DataListEntry::getName)
                            .filter(direction -> direction.equalsIgnoreCase(raw)).findFirst().orElse(null);
                    if (newValue == null) {
                        throw new IllegalArgumentException("Invalid initialValue for direction variable: " + initialValue);
                    }
                } else if (newType == VariableTypeLoader.BuiltInTypes.STRING) {
                    newValue = initialValue;
                } else {
                    newValue = newType.getDefaultValue(workspace);
                    initialValueIgnored = true;
                }
            } else if (typeChanged) {
                newValue = newType.getDefaultValue(workspace);
            }

            List<String> updatedFields = new ArrayList<>();
            if (typeChanged) {
                variable.setType(newType);
                updatedFields.add("variableType");
            }
            if (newScope != variable.getScope()) {
                variable.setScope(newScope);
                updatedFields.add("variableScope");
            }
            if (!Objects.equals(oldValue, newValue)) {
                variable.setValue(newValue);
                updatedFields.add("initialValue");
            }

            if (!updatedFields.isEmpty()) {
                workspace.markDirty();
                mcreator.reloadWorkspaceTabContents();
            }

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("variableName", variable.getName());
            item.put("variableType", variable.getTypeString());
            item.put("variableScope", variable.getScope().name());
            item.put("initialValue", variable.getValue());
            item.put("updatedFields", updatedFields);
            item.put("changed", !updatedFields.isEmpty());
            item.put("initialValueIgnored", initialValueIgnored);
            result.set(item);
        });
        return result.get();
    }

    static Map<String, Object> deleteTag(MCreator mcreator, String tagTypeName, String tagResourcePath)
            throws InvocationTargetException, InterruptedException {
        if (!mcreator.getGeneratorStats().hasBaseCoverage("tags")) {
            throw new IllegalArgumentException("Generator does not support tags");
        }
        TagType tagType = parseTagType(tagTypeName);
        if (tagType == null || READ_ONLY_TAG_TYPES.contains(tagType)) {
            throw new IllegalArgumentException("Invalid tagType: " + tagTypeName);
        }
        List<String> resourcePathCandidates = parseTagResourcePathCandidates(mcreator.getWorkspace(), tagResourcePath);
        if (resourcePathCandidates == null) {
            throw new IllegalArgumentException("Invalid tagResourcePath: " + tagResourcePath);
        }

        AtomicReference<Map<String, Object>> result = new AtomicReference<>();
        runOnEdt(() -> {
            Workspace workspace = mcreator.getWorkspace();
            TagElement tag = null;
            List<TagElement.Entry> entries = null;
            String resourcePath = null;
            for (String candidate : resourcePathCandidates) {
                TagElement candidateTag = new TagElement(tagType, candidate);
                List<TagElement.Entry> candidateEntries = workspace.getTagElements().get(candidateTag);
                if (candidateEntries != null) {
                    tag = candidateTag;
                    entries = candidateEntries;
                    resourcePath = candidate;
                    break;
                }
            }
            if (entries == null || tag == null || resourcePath == null) {
                throw new IllegalArgumentException(
                        "Tag not found: " + tagType.name() + " " + resourcePathCandidates.get(0));
            }
            if (entries.stream().anyMatch(TagElement.Entry::isManaged)) {
                throw new IllegalArgumentException("Tag contains generator-managed entries and cannot be deleted: "
                        + tagType.name() + " " + resourcePath);
            }
            int entriesRemoved = entries.size();
            workspace.removeTagElement(tag);
            mcreator.reloadWorkspaceTabContents();

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("deleted", true);
            item.put("tagType", tagType.name());
            item.put("tagResourcePath", resourcePath);
            item.put("entriesRemoved", entriesRemoved);
            result.set(item);
        });
        return result.get();
    }

    static Map<String, Object> listCreativeTabs(Workspace workspace)
            throws InvocationTargetException, InterruptedException {
        AtomicReference<Map<String, Object>> output = new AtomicReference<>();
        runOnEdt(() -> {
            List<String> tabElements = new ArrayList<>();
            for (ModElement element : workspace.getModElements()) {
                if (element.getType() == ModElementType.TAB) {
                    tabElements.add(element.getName());
                }
            }
            Map<String, List<String>> order = new LinkedHashMap<>();
            for (Map.Entry<String, ArrayList<String>> entry : workspace.getCreativeTabsOrder().entrySet()) {
                order.put(entry.getKey(), new ArrayList<>(entry.getValue()));
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("tabElements", tabElements);
            result.put("tabOrder", order);
            result.put("tabElementCount", tabElements.size());
            result.put("orderOverrideCount", order.size());
            output.set(result);
        });
        return output.get();
    }

    static Map<String, Object> updateCreativeTabOrder(MCreator mcreator, String tabName, List<String> elementNames)
            throws InvocationTargetException, InterruptedException {
        if (tabName == null || tabName.isBlank()) {
            throw new IllegalArgumentException("tabName must not be empty");
        }
        if (elementNames == null) {
            throw new IllegalArgumentException("elementNames is required");
        }
        String cleanTabName = tabName.trim();
        String tabKey = cleanTabName.startsWith(NameMapper.MCREATOR_PREFIX) ? cleanTabName
                : NameMapper.MCREATOR_PREFIX + cleanTabName;

        AtomicReference<Map<String, Object>> result = new AtomicReference<>();
        runOnEdt(() -> {
            Workspace workspace = mcreator.getWorkspace();
            String elementName = tabKey.substring(NameMapper.MCREATOR_PREFIX.length());
            ModElement tabElement = workspace.getModElementByName(elementName);
            if (tabElement == null || tabElement.getType() != ModElementType.TAB) {
                throw new IllegalArgumentException("Creative tab element not found: " + elementName);
            }

            Set<String> duplicates = new LinkedHashSet<>();
            Set<String> seen = new LinkedHashSet<>();
            List<String> missingElements = new ArrayList<>();
            List<String> notInTab = new ArrayList<>();
            List<ModElement> orderedElements = new ArrayList<>();
            List<String> cleanElementNames = new ArrayList<>();
            for (String rawName : elementNames) {
                if (rawName == null || rawName.isBlank()) {
                    throw new IllegalArgumentException("elementNames entries must not be empty");
                }
                String cleanName = rawName.trim();
                if (!seen.add(cleanName)) {
                    duplicates.add(cleanName);
                }
                cleanElementNames.add(cleanName);
                ModElement modElement = workspace.getModElementByName(cleanName);
                if (modElement == null) {
                    missingElements.add(cleanName);
                    continue;
                }
                GeneratableElement generatableElement = modElement.getGeneratableElement();
                boolean inTab = generatableElement instanceof ITabContainedElement tabContainedElement
                        && tabContainedElement.getCreativeTabs() != null
                        && tabContainedElement.getCreativeTabs().stream().filter(Objects::nonNull)
                                .map(TabEntry::getUnmappedValue).anyMatch(tabKey::equals);
                if (!inTab) {
                    notInTab.add(cleanName);
                    continue;
                }
                orderedElements.add(modElement);
            }
            if (!duplicates.isEmpty()) {
                throw new IllegalArgumentException("Duplicate elementNames entries: " + String.join(", ", duplicates));
            }
            if (!missingElements.isEmpty()) {
                throw new IllegalArgumentException("Elements not found: " + String.join(", ", missingElements));
            }
            if (!notInTab.isEmpty()) {
                throw new IllegalArgumentException("Elements are not assigned to creative tab " + tabKey + ": "
                        + String.join(", ", notInTab) + "; update their creativeTabs definition first");
            }

            if (!cleanElementNames.isEmpty()) {
                Set<String> requestedNames = new LinkedHashSet<>(cleanElementNames);
                List<String> omittedAssignedElements = new ArrayList<>();
                for (ModElement candidate : workspace.getModElements()) {
                    if (requestedNames.contains(candidate.getName())) {
                        continue;
                    }
                    GeneratableElement generatableElement = candidate.getGeneratableElement();
                    if (generatableElement instanceof ITabContainedElement tabContainedElement
                            && tabContainedElement.getCreativeTabs() != null
                            && tabContainedElement.getCreativeTabs().stream().filter(Objects::nonNull)
                                    .map(TabEntry::getUnmappedValue).anyMatch(tabKey::equals)
                            && tabContainedElement.getCreativeTabItems() != null
                            && !tabContainedElement.getCreativeTabItems().isEmpty()) {
                        omittedAssignedElements.add(candidate.getName());
                    }
                }
                if (!omittedAssignedElements.isEmpty()) {
                    throw new IllegalArgumentException("Order omits elements assigned to creative tab " + tabKey + ": "
                            + String.join(", ", omittedAssignedElements)
                            + "; include every assigned element or pass an empty array to clear the override");
                }
            }

            List<String> oldOrder = new ArrayList<>(workspace.getCreativeTabsOrder().getOrDefault(tabKey, new ArrayList<>()));
            boolean hadOverride = workspace.getCreativeTabsOrder().containsKey(tabKey);
            if (cleanElementNames.isEmpty()) {
                workspace.getCreativeTabsOrder().remove(tabKey);
            } else {
                workspace.getCreativeTabsOrder().setElementOrderInTab(tabKey, orderedElements);
            }
            boolean changed = hadOverride != !cleanElementNames.isEmpty() || !oldOrder.equals(cleanElementNames);
            if (changed) {
                workspace.getHistoryManager().checkpoint("tab_order_changed");
                workspace.markDirty();
                mcreator.reloadWorkspaceTabContents();
            }

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("tabName", tabElement.getName());
            item.put("tabKey", tabKey);
            item.put("elementNames", List.copyOf(cleanElementNames));
            item.put("orderedCount", cleanElementNames.size());
            item.put("orderOverride", !cleanElementNames.isEmpty());
            item.put("changed", changed);
            result.set(item);
        });
        return result.get();
    }

    @Nullable private static TagType parseTagType(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return TagType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    @Nullable private static List<String> parseTagResourcePathCandidates(Workspace workspace, @Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String path = raw.trim();
        int colon = path.indexOf(':');
        String namespace = colon < 0 ? "minecraft" : path.substring(0, colon);
        String name = colon < 0 ? path : path.substring(colon + 1);
        if (name.isEmpty() || !isRegistryName(namespace) || !isRegistryName(name)) {
            return null;
        }

        String fixedName = RegistryNameFixer.fix(name);
        String exactResourcePath = RegistryNameFixer.fix(namespace) + ":" + fixedName;
        String canonicalResourcePath = exactResourcePath;
        if (namespace.equals(workspace.getWorkspaceSettings().getModID()) || namespace.equals("mod")) {
            canonicalResourcePath = "mod:" + fixedName;
        }

        Set<String> candidates = new LinkedHashSet<>();
        candidates.add(exactResourcePath);
        candidates.add(canonicalResourcePath);
        return List.copyOf(candidates);
    }

    private static boolean isRegistryName(String value) {
        String fixed = RegistryNameFixer.fix(value);
        return !fixed.isEmpty() && Character.isLetter(fixed.charAt(0)) && fixed.equals(
                RegistryNameFixer.fix(value.trim()));
    }

    private static void runOnEdt(Runnable runnable) throws InvocationTargetException, InterruptedException {
        if (SwingUtilities.isEventDispatchThread()) {
            runnable.run();
        } else {
            SwingUtilities.invokeAndWait(runnable);
        }
    }
}
