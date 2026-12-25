package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.GeneratableElement;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.TabEntry;
import net.mcreator.element.types.Tab;
import net.mcreator.element.types.interfaces.ITabContainedElement;
import net.mcreator.generator.GeneratorUtils;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.component.util.ThreadUtil;
import net.mcreator.util.StringUtils;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class BridgeCreativeTab {

    private static final int MAX_INITIAL_ELEMENTS = 32;

    private BridgeCreativeTab() {
    }

    static Map<String, Object> createCreativeTab(MCreator mcreator, CreateCreativeTabTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.TAB))
            throw new IllegalArgumentException("The active generator does not support creative tab elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.TAB);
        Preflight preflight = preflight(mcreator, input, elementName);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.TAB);
        String localizationKey = "item_group." + workspace.getWorkspaceSettings().getModID() + "."
                + modElement.getRegistryName();
        rejectExistingLocalization(workspace, localizationKey);

        OrderSnapshot orderSnapshot = orderSnapshot(workspace, preflight.tabKey());
        if (orderSnapshot.existed() && !orderSnapshot.elements().isEmpty())
            throw new IllegalArgumentException("Creative tab ordering metadata already exists for missing tab " + preflight.tabKey()
                    + " and is not empty; refusing to reuse non-empty stale ordering state");

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        List<MembershipRollback> membershipRollbacks = new ArrayList<>();
        boolean orderInstalled = false;
        try {
            Tab tab = buildTab(modElement, preflight);
            Map<String, Object> extra = new LinkedHashMap<>();
            extra.put("displayName", tab.name);
            extra.put("icon", preflight.icon());
            extra.put("showSearch", tab.showSearch);
            extra.put("hideTitle", tab.hideTitle);
            Map<String, Object> creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, tab,
                    extra, createdElements);

            installOrder(workspace, preflight.tabKey(), preflight.initialElementNames());
            orderInstalled = true;

            for (ModElement target : preflight.initialElements()) {
                membershipRollbacks.add(new MembershipRollback(target, creativeTabKeys(target)));
                BridgeElementLifecycle.updateExistingElement(mcreator, target, element -> addCreativeTab(element,
                        workspace, preflight.tabKey()), null);
            }

            File sharedOutput = sharedTabsFile(workspace);
            verifyLocalization(workspace, localizationKey, tab.name);
            boolean registrationVerified = !preflight.initialElements().isEmpty();
            if (registrationVerified)
                verifyRegistrationOutput(workspace, sharedOutput, modElement, tab, preflight);
            verifyOrder(workspace, preflight.tabKey(), preflight.initialElementNames());

            Map<String, Object> result = new LinkedHashMap<>(creationResult);
            result.put("atomicRollback", true);
            result.put("tabKey", preflight.tabKey());
            result.put("localizationKey", localizationKey);
            result.put("initialElements", preflight.initialElementNames());
            result.put("initialElementCount", preflight.initialElementNames().size());
            result.put("generatedOutputs", sharedOutput != null && sharedOutput.isFile()
                    ? List.of(workspaceRelativePath(workspace, sharedOutput)) : List.of());
            result.put("registrationVerified", registrationVerified);
            result.put("registersWhenContentAssigned", true);
            return result;
        } catch (Exception e) {
            rollbackMemberships(mcreator, membershipRollbacks, e);
            if (orderInstalled)
                restoreOrder(workspace, orderSnapshot, e);
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            if (e instanceof IllegalArgumentException || e instanceof IllegalStateException)
                throw new IllegalStateException("Creative tab creation failed; rolled back " + rolledBack
                        + " created element(s): " + e.getMessage(), e);
            throw e;
        }
    }

    private record Preflight(String displayName, String icon, boolean showSearch, boolean hideTitle, String tabKey,
            List<ModElement> initialElements, List<String> initialElementNames) {
    }

    private record OrderSnapshot(String tabKey, boolean existed, List<String> elements) {
    }

    private record MembershipRollback(ModElement element, List<String> tabKeys) {
    }

    private static Preflight preflight(MCreator mcreator, CreateCreativeTabTool.Args input, String elementName) {
        Workspace workspace = mcreator.getWorkspace();
        String displayName = input.displayName == null || input.displayName.isBlank()
                ? StringUtils.machineToReadableName(elementName) : input.displayName.trim();
        validateDisplayName(displayName);
        String icon = validateIcon(workspace, input.icon);
        boolean showSearch = input.showSearch != null && input.showSearch;
        boolean hideTitle = input.hideTitle != null && input.hideTitle;
        String tabKey = NameMapper.MCREATOR_PREFIX + elementName;

        List<ModElement> initialElements = new ArrayList<>();
        List<String> initialElementNames = new ArrayList<>();
        if (input.initialElements != null) {
            if (input.initialElements.size() > MAX_INITIAL_ELEMENTS)
                throw new IllegalArgumentException("initialElements supports at most " + MAX_INITIAL_ELEMENTS + " entries");
            Set<String> seen = new LinkedHashSet<>();
            for (int i = 0; i < input.initialElements.size(); i++) {
                String raw = input.initialElements.get(i);
                if (raw == null || raw.isBlank())
                    throw new IllegalArgumentException("initialElements entries must not be empty");
                String clean = raw.trim();
                if (clean.startsWith(NameMapper.MCREATOR_PREFIX))
                    clean = clean.substring(NameMapper.MCREATOR_PREFIX.length());
                ModElement target = findModElementAlias(workspace, clean);
                if (target == null)
                    throw new IllegalArgumentException("initialElements[" + i + "] references missing workspace element: " + raw);
                if (!seen.add(target.getName().toLowerCase(Locale.ROOT)))
                    throw new IllegalArgumentException("Duplicate initialElements entry: " + clean);
                if (target.getType() == ModElementType.TAB)
                    throw new IllegalArgumentException("initialElements[" + i + "] cannot reference a creative tab element: " + raw);
                if (!mcreator.getGeneratorStats().isModElementTypeCovered(target.getType()))
                    throw new IllegalArgumentException("initialElements[" + i + "] references an element type unsupported by the active generator: "
                            + target.getType().getRegistryName());
                if (target.isCodeLocked())
                    throw new IllegalArgumentException("initialElements[" + i + "] is code locked and cannot be updated through canonical generated JSON: "
                            + target.getName());
                GeneratableElement generatableElement = target.getGeneratableElement();
                if (!(generatableElement instanceof ITabContainedElement tabContainedElement))
                    throw new IllegalArgumentException("initialElements[" + i + "] cannot appear in creative tabs: " + target.getName());
                if (tabContainedElement.getCreativeTabItems() == null || tabContainedElement.getCreativeTabItems().isEmpty())
                    throw new IllegalArgumentException("initialElements[" + i + "] produces no creative-tab items: " + target.getName());
                initialElements.add(target);
                initialElementNames.add(target.getName());
            }
        }
        return new Preflight(displayName, icon, showSearch, hideTitle, tabKey, initialElements, initialElementNames);
    }

    private static void validateDisplayName(String displayName) {
        if (displayName.isEmpty() || displayName.length() > 128)
            throw new IllegalArgumentException("displayName must be 1-128 characters");
        for (int i = 0; i < displayName.length(); i++) {
            if (Character.isISOControl(displayName.charAt(i)))
                throw new IllegalArgumentException("displayName must not contain control characters");
        }
    }

    private static String validateIcon(Workspace workspace, @Nullable String input) {
        String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace,
                input == null || input.isBlank() ? "Blocks.STONE#0" : input, "icon");
        if (normalized.isBlank() || normalized.equalsIgnoreCase("Blocks.AIR") || normalized.equalsIgnoreCase("Items.AIR"))
            throw new IllegalArgumentException("icon must reference a concrete item or item-form block, not air");
        MItemBlock reference = new MItemBlock(workspace, normalized);
        if (reference.isTag() || normalized.startsWith("TAG:"))
            throw new IllegalArgumentException("icon must reference a concrete item or item-form block, not a tag");
        validateGeneratorSupportedVanillaReference(workspace, normalized,
                input == null || input.isBlank() ? "Blocks.STONE#0" : input);
        return normalized;
    }

    private static void validateGeneratorSupportedVanillaReference(Workspace workspace, String normalized, String input) {
        if (normalized.startsWith("CUSTOM:") || normalized.startsWith("TAG:"))
            return;
        Map<String, DataListEntry> blocksitems = DataListLoader.loadDataMap("blocksitems");
        DataListEntry entry = blocksitems == null ? null : blocksitems.get(normalized);
        if (entry == null || !entry.isSupportedInWorkspace(workspace))
            throw new IllegalArgumentException("icon references an item/block unavailable in the active generator: "
                    + input + " (" + normalized + "); choose an item mapped by this generator");
    }

    private static @Nullable ModElement findModElementAlias(Workspace workspace, String input) {
        for (ModElement element : workspace.getModElements()) {
            if (element.getName().equalsIgnoreCase(input))
                return element;
        }
        for (ModElement element : workspace.getModElements()) {
            if (element.getRegistryName().equalsIgnoreCase(input))
                return element;
        }
        return null;
    }

    private static void rejectExistingLocalization(Workspace workspace, String localizationKey) {
        for (Map.Entry<String, LinkedHashMap<String, String>> language : workspace.getLanguageMap().entrySet()) {
            if (language.getValue().containsKey(localizationKey))
                throw new IllegalArgumentException("Creative tab localization key already exists in " + language.getKey()
                        + ": " + localizationKey);
        }
    }

    private static OrderSnapshot orderSnapshot(Workspace workspace, String tabKey) {
        return new OrderSnapshot(tabKey, workspace.getCreativeTabsOrder().containsKey(tabKey),
                new ArrayList<>(workspace.getCreativeTabsOrder().getOrDefault(tabKey, new ArrayList<>())));
    }

    private static Tab buildTab(ModElement modElement, Preflight preflight) {
        Tab tab = new Tab(modElement);
        tab.name = preflight.displayName();
        tab.icon = new MItemBlock(modElement.getWorkspace(), preflight.icon());
        tab.showSearch = preflight.showSearch();
        tab.hideTitle = preflight.hideTitle();
        return tab;
    }

    private static void installOrder(Workspace workspace, String tabKey, List<String> elementNames) {
        ThreadUtil.runOnSwingThreadAndWait(() -> {
            workspace.getCreativeTabsOrder().put(tabKey, new ArrayList<>(elementNames));
            workspace.markDirty();
        });
    }

    private static void restoreOrder(Workspace workspace, OrderSnapshot snapshot, Exception cause) {
        try {
            ThreadUtil.runOnSwingThreadAndWait(() -> {
                if (snapshot.existed())
                    workspace.getCreativeTabsOrder().put(snapshot.tabKey(), new ArrayList<>(snapshot.elements()));
                else
                    workspace.getCreativeTabsOrder().remove(snapshot.tabKey());
                workspace.markDirty();
            });
        } catch (Exception rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
    }

    private static void addCreativeTab(GeneratableElement element, Workspace workspace, String tabKey) {
        if (!(element instanceof ITabContainedElement tabContainedElement))
            throw new IllegalArgumentException("Element cannot appear in creative tabs: "
                    + element.getModElement().getName());
        List<TabEntry> tabs = tabContainedElement.getCreativeTabs();
        if (tabs == null)
            throw new IllegalArgumentException("Element has no mutable creative tab list: " + element.getModElement().getName());
        for (TabEntry existing : tabs) {
            if (existing != null && tabKey.equals(existing.getUnmappedValue()))
                return;
        }
        tabs.add(new TabEntry(workspace, tabKey));
    }

    private static void restoreCreativeTabs(GeneratableElement element, Workspace workspace, List<String> tabKeys) {
        if (!(element instanceof ITabContainedElement tabContainedElement))
            throw new IllegalArgumentException("Element cannot appear in creative tabs during rollback: "
                    + element.getModElement().getName());
        List<TabEntry> tabs = tabContainedElement.getCreativeTabs();
        if (tabs == null)
            throw new IllegalArgumentException("Element has no mutable creative tab list during rollback: "
                    + element.getModElement().getName());
        tabs.clear();
        for (String key : tabKeys)
            tabs.add(new TabEntry(workspace, key));
    }

    private static List<String> creativeTabKeys(ModElement element) {
        List<String> result = new ArrayList<>();
        if (element.getGeneratableElement() instanceof ITabContainedElement tabContainedElement
                && tabContainedElement.getCreativeTabs() != null) {
            for (TabEntry entry : tabContainedElement.getCreativeTabs()) {
                if (entry != null)
                    result.add(entry.getUnmappedValue());
            }
        }
        return result;
    }

    private static void rollbackMemberships(MCreator mcreator, List<MembershipRollback> rollbacks, Exception cause) {
        Workspace workspace = mcreator.getWorkspace();
        for (int i = rollbacks.size() - 1; i >= 0; i--) {
            MembershipRollback rollback = rollbacks.get(i);
            try {
                BridgeElementLifecycle.updateExistingElement(mcreator, rollback.element(),
                        element -> restoreCreativeTabs(element, workspace, rollback.tabKeys()), null);
            } catch (Exception rollbackFailure) {
                cause.addSuppressed(rollbackFailure);
            }
        }
    }

    private static @Nullable File sharedTabsFile(Workspace workspace) {
        File sourceRoot = GeneratorUtils.getSourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (sourceRoot == null)
            return null;
        String packagePath = workspace.getWorkspaceSettings().getModElementsPackage().replace('.', File.separatorChar);
        return new File(sourceRoot, packagePath + File.separator + "init" + File.separator
                + workspace.getWorkspaceSettings().getJavaModName() + "Tabs.java");
    }

    private static void verifyLocalization(Workspace workspace, String localizationKey, String displayName) {
        LinkedHashMap<String, String> english = workspace.getLanguageMap().get("en_us");
        if (english == null || !displayName.equals(english.get(localizationKey)))
            throw new IllegalStateException("Creative tab localization verification failed for " + localizationKey);
    }

    private static void verifyRegistrationOutput(Workspace workspace, @Nullable File registrationFile,
            ModElement modElement, Tab tab, Preflight preflight) throws IOException {
        if (registrationFile == null)
            throw new IllegalStateException("Creative tab generated-output verification failed; the active generator has no creative-tab registration path");
        if (!registrationFile.isFile())
            throw new IllegalStateException("Creative tab generated-output verification failed; missing generated creative-tab registration: "
                    + registrationFile.getAbsolutePath());
        String source = Files.readString(registrationFile.toPath()).replaceAll("\\s+", " ");
        String registryName = modElement.getRegistryName();
        String registryNameUpper = modElement.getRegistryNameUpper();
        int registrationStart = source.indexOf(registryNameUpper + " = REGISTRY.register(\"" + registryName + "\"");
        if (registrationStart < 0)
            throw new IllegalStateException("Creative tab registration verification failed; missing registration for " + registryName);
        int registrationEnd = source.indexOf(".build()", registrationStart);
        if (registrationEnd < 0)
            throw new IllegalStateException("Creative tab registration verification failed; incomplete registration for " + registryName);
        String registration = source.substring(registrationStart, registrationEnd);
        String translationKey = "item_group." + workspace.getWorkspaceSettings().getModID() + "." + registryName;
        if (!registration.contains(translationKey))
            throw new IllegalStateException("Creative tab registration verification failed; missing translation key " + translationKey);
        if (!registration.contains(".displayItems("))
            throw new IllegalStateException("Creative tab registration verification failed; missing display item population for " + registryName);
        if (!registration.contains(".icon(() ->") || registration.contains("ItemStack.EMPTY"))
            throw new IllegalStateException("Creative tab registration verification failed; missing concrete icon for " + registryName);
        if (tab.showSearch && !registration.contains(".withSearchBar()"))
            throw new IllegalStateException("Creative tab registration verification failed; missing search-bar configuration");
        if (tab.hideTitle && !registration.contains(".hideTitle()"))
            throw new IllegalStateException("Creative tab registration verification failed; missing hidden-title configuration");
        if (preflight.icon().startsWith(NameMapper.MCREATOR_PREFIX)) {
            String iconElementName = preflight.icon().substring(NameMapper.MCREATOR_PREFIX.length());
            int suffixSeparator = iconElementName.indexOf('.');
            if (suffixSeparator >= 0)
                iconElementName = iconElementName.substring(0, suffixSeparator);
            ModElement iconElement = findModElementAlias(workspace, iconElementName);
            if (iconElement == null || !registration.contains(iconElement.getRegistryNameUpper()))
                throw new IllegalStateException("Creative tab registration verification failed; generated icon does not reference the requested custom element");
        }
        int displayItemsStart = registration.indexOf(".displayItems(");
        String displayItems = displayItemsStart >= 0 ? registration.substring(displayItemsStart) : registration;
        List<String> acceptEntries = new ArrayList<>();
        Matcher acceptMatcher = Pattern.compile("tabData\\.accept\\((.*?)\\);").matcher(displayItems);
        while (acceptMatcher.find())
            acceptEntries.add(acceptMatcher.group(1));

        int expectedEntryCount = 0;
        for (ModElement target : preflight.initialElements()) {
            GeneratableElement generatableElement = target.getGeneratableElement();
            if (!(generatableElement instanceof ITabContainedElement tabContainedElement)
                    || tabContainedElement.getCreativeTabItems() == null)
                throw new IllegalStateException("Creative tab registration verification failed; initial element no longer produces tab items: "
                        + target.getName());
            expectedEntryCount += tabContainedElement.getCreativeTabItems().size();
        }
        if (acceptEntries.size() != expectedEntryCount)
            throw new IllegalStateException("Creative tab registration verification failed; generated tab item count "
                    + acceptEntries.size() + " does not match expected count " + expectedEntryCount);

        int cursor = 0;
        for (ModElement target : preflight.initialElements()) {
            ITabContainedElement tabContainedElement = (ITabContainedElement) target.getGeneratableElement();
            int itemCount = tabContainedElement.getCreativeTabItems().size();
            boolean found = false;
            for (int i = cursor; i < cursor + itemCount; i++) {
                if (acceptEntries.get(i).contains(target.getRegistryNameUpper())) {
                    found = true;
                    break;
                }
            }
            if (!found)
                throw new IllegalStateException("Creative tab registration verification failed; generated tab contents do not preserve requested ordering for "
                        + target.getName());
            cursor += itemCount;
        }
    }

    private static void verifyOrder(Workspace workspace, String tabKey, List<String> expected) {
        List<String> actual = workspace.getCreativeTabsOrder().get(tabKey);
        if (actual == null || !actual.equals(expected))
            throw new IllegalStateException("Creative tab ordering verification failed for " + tabKey);
    }

    private static String workspaceRelativePath(Workspace workspace, File file) {
        File root = workspace.getFolderManager().getWorkspaceFolder();
        try {
            return root.toPath().relativize(file.toPath()).toString().replace(File.separatorChar, '/');
        } catch (Exception e) {
            return file.getAbsolutePath();
        }
    }

}
