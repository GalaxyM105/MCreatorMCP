package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.GeneratableElement;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.TabEntry;
import net.mcreator.element.types.Tab;
import net.mcreator.element.types.interfaces.ITabContainedElement;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.mapping.NameMapper;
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

            List<GeneratorFile> preview = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, tab, "creative tab");
            verifyGeneratedOutputs(preview);
            verifyLocalization(workspace, localizationKey, tab.name);
            boolean registrationVerified = !preflight.initialElements().isEmpty();
            if (registrationVerified)
                verifyRegistrationOutput(preview, modElement, tab);
            verifyOrder(workspace, preflight.tabKey(), preflight.initialElementNames());

            Map<String, Object> result = new LinkedHashMap<>(creationResult);
            result.put("atomicRollback", true);
            result.put("tabKey", preflight.tabKey());
            result.put("localizationKey", localizationKey);
            result.put("initialElements", preflight.initialElementNames());
            result.put("initialElementCount", preflight.initialElementNames().size());
            result.put("generatedOutputs", workspaceRelativePaths(workspace, preview));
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
                if (!seen.add(clean.toLowerCase(Locale.ROOT)))
                    throw new IllegalArgumentException("Duplicate initialElements entry: " + clean);
                ModElement target = findModElementAlias(workspace, clean);
                if (target == null)
                    throw new IllegalArgumentException("initialElements[" + i + "] references missing workspace element: " + raw);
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
                input == null || input.isBlank() ? "Blocks.STONE" : input, "icon");
        if (normalized.isBlank() || normalized.equalsIgnoreCase("Blocks.AIR") || normalized.equalsIgnoreCase("Items.AIR"))
            throw new IllegalArgumentException("icon must reference a concrete item or item-form block, not air");
        MItemBlock reference = new MItemBlock(workspace, normalized);
        if (reference.isTag() || normalized.startsWith("TAG:"))
            throw new IllegalArgumentException("icon must reference a concrete item or item-form block, not a tag");
        return normalized;
    }

    private static @Nullable ModElement findModElementAlias(Workspace workspace, String input) {
        for (ModElement element : workspace.getModElements()) {
            if (element.getName().equalsIgnoreCase(input) || element.getRegistryName().equalsIgnoreCase(input))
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

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Creative tab generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!file.contents().equals(actual))
                throw new IllegalStateException("Creative tab generated-output verification failed; generated content differs from canonical generation preview: "
                        + target.getAbsolutePath());
        }
    }

    private static void verifyLocalization(Workspace workspace, String localizationKey, String displayName) {
        LinkedHashMap<String, String> english = workspace.getLanguageMap().get("en_us");
        if (english == null || !displayName.equals(english.get(localizationKey)))
            throw new IllegalStateException("Creative tab localization verification failed for " + localizationKey);
    }

    private static void verifyRegistrationOutput(List<GeneratorFile> previewFiles, ModElement modElement, Tab tab)
            throws IOException {
        String registryName = modElement.getRegistryName();
        String registryNameUpper = modElement.getRegistryNameUpper();
        boolean verified = false;
        for (GeneratorFile file : previewFiles) {
            if (!file.getFile().getName().endsWith("Tabs.java") || !file.getFile().isFile())
                continue;
            String content = Files.readString(file.getFile().toPath()).replaceAll("\\s+", " ");
            boolean registration = content.contains(registryNameUpper + " = REGISTRY.register(\"" + registryName + "\"")
                    && content.contains("item_group." + modElement.getWorkspace().getWorkspaceSettings().getModID() + "." + registryName)
                    && content.contains(".displayItems(");
            boolean search = !tab.showSearch || content.contains(".withSearchBar()");
            boolean title = !tab.hideTitle || content.contains(".hideTitle()");
            if (registration && search && title)
                verified = true;
        }
        if (!verified)
            throw new IllegalStateException("Creative tab registration verification failed in generated shared creative-tab output");
    }

    private static void verifyOrder(Workspace workspace, String tabKey, List<String> expected) {
        List<String> actual = workspace.getCreativeTabsOrder().get(tabKey);
        if (actual == null || !actual.equals(expected))
            throw new IllegalStateException("Creative tab ordering verification failed for " + tabKey);
    }

    private static List<String> workspaceRelativePaths(Workspace workspace, List<GeneratorFile> files) {
        List<String> result = new ArrayList<>();
        File root = workspace.getFolderManager().getWorkspaceFolder();
        for (GeneratorFile file : files) {
            try {
                result.add(root.toPath().relativize(file.getFile().toPath()).toString().replace(File.separatorChar, '/'));
            } catch (Exception e) {
                result.add(file.getFile().getAbsolutePath());
            }
        }
        return result;
    }
}
