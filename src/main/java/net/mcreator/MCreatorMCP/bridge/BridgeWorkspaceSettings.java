package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.plugin.modapis.ModAPIImplementation;
import net.mcreator.plugin.modapis.ModAPIManager;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.action.impl.workspace.WorkspaceSettingsAction;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.settings.WorkspaceSettings;
import net.mcreator.workspace.settings.WorkspaceSettingsChange;

import javax.lang.model.SourceVersion;
import javax.swing.SwingUtilities;
import java.lang.module.ModuleDescriptor;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

final class BridgeWorkspaceSettings {

    private BridgeWorkspaceSettings() {
    }

    static final class Patch {
        String modName;
        String version;
        String description;
        String author;
        String websiteURL;
        String license;
        String credits;
        String modPicture;
        String modIcon;
        String updateURL;
        String modElementsPackage;
        Boolean serverSideOnly;
        List<String> requiredMods;
        List<String> dependencies;
        List<String> dependants;
        List<String> mcreatorDependencies;
    }

    static Map<String, Object> updateSettings(MCreator mcreator, Patch patch)
            throws InvocationTargetException, InterruptedException {
        AtomicReference<Map<String, Object>> result = new AtomicReference<>();
        runOnEdt(() -> {
            Workspace workspace = mcreator.getWorkspace();
            WorkspaceSettings oldSettings = workspace.getWorkspaceSettings();
            WorkspaceSettings newSettings = new WorkspaceSettings(oldSettings);
            List<String> updatedFields = new ArrayList<>();

            applyString(patch.modName, "modName", updatedFields, value -> {
                if (value == null) throw new IllegalArgumentException("modName must not be empty");
                newSettings.setModName(value);
            });
            applyString(patch.version, "version", updatedFields, value -> {
                if (value == null) throw new IllegalArgumentException("version must not be empty");
                try {
                    ModuleDescriptor.Version.parse(value);
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("version is not a valid Java module version: " + value);
                }
                newSettings.setVersion(value);
            });
            applyNullableString(patch.description, "description", updatedFields, newSettings::setDescription);
            applyNullableString(patch.author, "author", updatedFields, newSettings::setAuthor);
            applyNullableString(patch.websiteURL, "websiteURL", updatedFields, newSettings::setWebsiteURL);
            applyNullableString(patch.license, "license", updatedFields, newSettings::setLicense);
            applyNullableString(patch.credits, "credits", updatedFields, newSettings::setCredits);
            applyNullableString(patch.modPicture, "modPicture", updatedFields, newSettings::setModPicture);
            applyNullableString(patch.modIcon, "modIcon", updatedFields, newSettings::setModIcon);
            applyNullableString(patch.updateURL, "updateURL", updatedFields, newSettings::setUpdateURL);
            applyNullableString(patch.modElementsPackage, "modElementsPackage", updatedFields, value -> {
                if (value != null) validatePackageName(value);
                newSettings.setModElementsPackage(value);
            });
            if (patch.serverSideOnly != null) {
                newSettings.setServerSideOnly(patch.serverSideOnly);
                updatedFields.add("serverSideOnly");
            }
            if (patch.requiredMods != null) {
                newSettings.setRequiredMods(validatedNamespaceSet(patch.requiredMods, "requiredMods"));
                updatedFields.add("requiredMods");
            }
            if (patch.dependencies != null) {
                newSettings.setDependencies(validatedNamespaceSet(patch.dependencies, "dependencies"));
                updatedFields.add("dependencies");
            }
            if (patch.dependants != null) {
                newSettings.setDependants(validatedNamespaceSet(patch.dependants, "dependants"));
                updatedFields.add("dependants");
            }
            if (patch.mcreatorDependencies != null) {
                newSettings.setMCreatorDependencies(validatedApiSet(workspace, patch.mcreatorDependencies));
                updatedFields.add("mcreatorDependencies");
            }

            validatePackageMove(oldSettings, newSettings);
            List<String> changedFields = changedFields(oldSettings, newSettings);
            boolean changed = !changedFields.isEmpty();
            WorkspaceSettingsChange change = new WorkspaceSettingsChange(newSettings, oldSettings);
            change.mcreatorDepsChanged = !Objects.equals(
                    newSettings.getMCreatorDependenciesRaw(), oldSettings.getMCreatorDependenciesRaw());
            if (changed && change.refactorNeeded() && workspace.getModElements().stream().anyMatch(ModElement::isCodeLocked)) {
                throw new IllegalStateException(
                        "Workspace contains code-locked elements; unlock them before changing packages or MCreator API dependencies");
            }
            if (changed) {
                workspace.getHistoryManager().checkpoint("settings_changed");
                workspace.setWorkspaceSettings(newSettings);
                WorkspaceSettingsAction.refactorWorkspace(mcreator, change);
                mcreator.reloadWorkspaceTabContents();
            }

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("updatedFields", List.copyOf(changedFields));
            item.put("changed", changed);
            item.put("refactorNeeded", change.refactorNeeded());
            item.put("packageChanged", change.packagechanged);
            item.put("mcreatorDependenciesChanged", change.mcreatorDepsChanged);
            item.put("gradleCachesRebuildNeeded", change.gradleCachesRebuildNeeded());
            item.put("settings", snapshot(newSettings));
            result.set(item);
        });
        return result.get();
    }

    private static List<String> changedFields(WorkspaceSettings oldSettings, WorkspaceSettings newSettings) {
        List<String> changed = new ArrayList<>();
        if (!Objects.equals(oldSettings.getModName(), newSettings.getModName())) changed.add("modName");
        if (!Objects.equals(oldSettings.getVersion(), newSettings.getVersion())) changed.add("version");
        if (!Objects.equals(oldSettings.getDescription(), newSettings.getDescription())) changed.add("description");
        if (!Objects.equals(oldSettings.getAuthor(), newSettings.getAuthor())) changed.add("author");
        if (!Objects.equals(oldSettings.getWebsiteURL(), newSettings.getWebsiteURL())) changed.add("websiteURL");
        if (!Objects.equals(oldSettings.getLicense(), newSettings.getLicense())) changed.add("license");
        if (!Objects.equals(oldSettings.getCredits(), newSettings.getCredits())) changed.add("credits");
        if (!Objects.equals(oldSettings.getModPicture(), newSettings.getModPicture())) changed.add("modPicture");
        if (!Objects.equals(oldSettings.getModIcon(), newSettings.getModIcon())) changed.add("modIcon");
        if (!Objects.equals(oldSettings.getUpdateURL(), newSettings.getUpdateURL())) changed.add("updateURL");
        if (!Objects.equals(oldSettings.getModElementsPackage(), newSettings.getModElementsPackage())) changed.add("modElementsPackage");
        if (oldSettings.isServerSideOnly() != newSettings.isServerSideOnly()) changed.add("serverSideOnly");
        if (!Objects.equals(oldSettings.requiredMods, newSettings.requiredMods)) changed.add("requiredMods");
        if (!Objects.equals(oldSettings.dependencies, newSettings.dependencies)) changed.add("dependencies");
        if (!Objects.equals(oldSettings.dependants, newSettings.dependants)) changed.add("dependants");
        if (!Objects.equals(oldSettings.getMCreatorDependenciesRaw(), newSettings.getMCreatorDependenciesRaw())) {
            changed.add("mcreatorDependencies");
        }
        return changed;
    }

    static Map<String, Object> listModApis(Workspace workspace) {
        String generator = workspace.getGenerator().getGeneratorName();
        Set<String> enabled = workspace.getWorkspaceSettings().getMCreatorDependencies();
        List<Map<String, Object>> apis = new ArrayList<>();
        for (ModAPIImplementation impl : ModAPIManager.getModAPIsForGenerator(generator)) {
            Map<String, Object> api = new LinkedHashMap<>();
            api.put("id", impl.parent().id());
            api.put("name", impl.parent().name());
            api.put("enabled", enabled.contains(impl.parent().id()));
            api.put("gradle", impl.gradle());
            api.put("requiredWhenEnabled", impl.requiredWhenEnabled());
            api.put("versionRange", impl.versionRange());
            apis.add(api);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("generator", generator);
        result.put("apiCount", apis.size());
        result.put("apis", apis);
        return result;
    }

    static Map<String, Object> setModApiEnabled(MCreator mcreator, String apiId, boolean enabled)
            throws InvocationTargetException, InterruptedException {
        if (apiId == null || apiId.isBlank()) throw new IllegalArgumentException("apiId must not be empty");
        Workspace workspace = mcreator.getWorkspace();
        ModAPIImplementation implementation = findApi(workspace, apiId);
        if (implementation == null) {
            throw new IllegalArgumentException("API is not available for generator "
                    + workspace.getGenerator().getGeneratorName() + ": " + apiId);
        }
        String canonicalId = implementation.parent().id();
        Patch patch = new Patch();
        Set<String> dependencies = new LinkedHashSet<>(workspace.getWorkspaceSettings().getMCreatorDependenciesRaw());
        if (enabled) dependencies.add(canonicalId);
        else dependencies.removeIf(id -> id.equalsIgnoreCase(canonicalId));
        patch.mcreatorDependencies = new ArrayList<>(dependencies);
        Map<String, Object> result = updateSettings(mcreator, patch);
        result.put("apiId", canonicalId);
        result.put("enabled", enabled);
        return result;
    }

    static boolean isApiAvailable(Workspace workspace, String apiId) {
        return findApi(workspace, apiId) != null;
    }

    private static ModAPIImplementation findApi(Workspace workspace, String apiId) {
        for (ModAPIImplementation implementation : ModAPIManager.getModAPIsForGenerator(
                workspace.getGenerator().getGeneratorName())) {
            if (implementation.parent().id().equalsIgnoreCase(apiId)) return implementation;
        }
        return null;
    }

    private static Set<String> validatedApiSet(Workspace workspace, List<String> values) {
        Set<String> result = new LinkedHashSet<>();
        Set<String> existing = workspace.getWorkspaceSettings().getMCreatorDependenciesRaw();
        for (String value : values) {
            if (value == null || value.isBlank()) throw new IllegalArgumentException("mcreatorDependencies entries must not be empty");
            ModAPIImplementation implementation = findApi(workspace, value);
            if (implementation != null) {
                result.add(existing.contains(value) ? value : implementation.parent().id());
                continue;
            }
            String existingMatch = null;
            for (String existingId : existing) {
                if (existingId.equalsIgnoreCase(value)) {
                    existingMatch = existingId;
                    break;
                }
            }
            if (existingMatch == null) {
                throw new IllegalArgumentException("API is not available for generator "
                        + workspace.getGenerator().getGeneratorName() + ": " + value);
            }
            result.add(existingMatch);
        }
        return result;
    }

    private static Set<String> validatedNamespaceSet(List<String> values, String field) {
        Set<String> result = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null || !value.matches("[a-z0-9_-]{1,64}")) {
                throw new IllegalArgumentException(field + " entries must be lowercase mod namespaces: " + value);
            }
            result.add(value);
        }
        return result;
    }

    private static void validatePackageMove(WorkspaceSettings oldSettings, WorkspaceSettings newSettings) {
        String oldPath = oldSettings.getModElementsPackage().replace('.', '/') + "/";
        String newPath = newSettings.getModElementsPackage().replace('.', '/') + "/";
        if (!oldPath.equals(newPath) && (newPath.startsWith(oldPath) || oldPath.startsWith(newPath))) {
            throw new IllegalArgumentException(
                    "modElementsPackage must not move into or out of one of its own nested packages");
        }
    }

    private static void validatePackageName(String value) {
        if (!SourceVersion.isName(value) || value.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("modElementsPackage must be a valid Java package name");
        }
    }

    private static void applyString(String input, String field, List<String> updated, java.util.function.Consumer<String> setter) {
        if (input != null) {
            setter.accept(input.isEmpty() ? null : input);
            updated.add(field);
        }
    }

    private static void applyNullableString(String input, String field, List<String> updated, java.util.function.Consumer<String> setter) {
        applyString(input, field, updated, setter);
    }

    private static Map<String, Object> snapshot(WorkspaceSettings settings) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("modid", settings.getModID());
        result.put("modName", settings.getModName());
        result.put("version", settings.getVersion());
        result.put("description", settings.getDescription());
        result.put("author", settings.getAuthor());
        result.put("license", settings.getLicense());
        result.put("serverSideOnly", settings.isServerSideOnly());
        result.put("modElementsPackage", settings.getModElementsPackage());
        result.put("mcreatorDependencies", new ArrayList<>(settings.getMCreatorDependenciesRaw()));
        return result;
    }

    private static void runOnEdt(Runnable runnable) throws InvocationTargetException, InterruptedException {
        if (SwingUtilities.isEventDispatchThread()) {
            runnable.run();
            return;
        }
        AtomicReference<RuntimeException> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                runnable.run();
            } catch (RuntimeException e) {
                failure.set(e);
            }
        });
        if (failure.get() != null) throw failure.get();
    }
}
