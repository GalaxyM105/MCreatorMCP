package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.GeneratableElement;
import net.mcreator.element.ModElementType;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.component.util.ThreadUtil;
import net.mcreator.ui.mcp.tools.utils.ModElementNameValidation;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Shared canonical creation pipeline for newly constructed generatable elements.
 */
final class BridgeElementCreation {

    private BridgeElementCreation() {
    }

    static String prepareNewElement(MCreator mcreator, String elementNameInput, ModElementType<?> type) {
        if (elementNameInput == null || elementNameInput.isBlank())
            throw new IllegalArgumentException("elementName must not be empty");
        String elementName = ModElementNameValidation.normalizeAndValidateName(mcreator.getWorkspace(), elementNameInput);
        BridgeElementLifecycle.validateRegistryNameAvailable(mcreator.getWorkspace(), type, elementName);
        return elementName;
    }

    static Map<String, Object> storeNewElement(MCreator mcreator, ModElement modElement,
            GeneratableElement element, Map<String, Object> extraResult) throws Exception {
        return storeNewElement(mcreator, modElement, element, extraResult, null);
    }

    static Map<String, Object> storeNewElement(MCreator mcreator, ModElement modElement,
            GeneratableElement element, Map<String, Object> extraResult, @Nullable List<CreatedElement> createdElements)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (workspace.getModElementByName(modElement.getName()) != null)
            throw new IllegalArgumentException("Mod element name was claimed concurrently: " + modElement.getName());
        CreatedElement createdElementSnapshot = snapshotCreatedElement(mcreator, workspace, modElement, element);
        workspace.addModElement(modElement);
        if (workspace.getModElementByName(modElement.getName()) != modElement)
            throw new IllegalStateException("Mod element name was claimed concurrently: " + modElement.getName());
        try {
            String json = mcreator.getModElementManager().generatableElementToJSON(element);
            List<String> jsonValidationNotes = new ArrayList<>();
            BridgeElementLifecycle.GEResult result = BridgeElementLifecycle.deserializeValidateAndStore(
                    mcreator, modElement, json, jsonValidationNotes::add);
            workspace.getHistoryManager().checkpoint("mod_element_added", modElement.getType().getReadableName(),
                    modElement.getName());

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("created", true);
            response.put("elementName", modElement.getName());
            response.put("elementType", modElement.getType().getRegistryName());
            response.putAll(extraResult);
            response.put("validationResults", BridgeElementLifecycle.validationSummary(result.validationResults()));
            if (!jsonValidationNotes.isEmpty())
                response.put("jsonValidationNotes", jsonValidationNotes);
            if (createdElements != null && !containsElementIdentity(createdElements, modElement))
                createdElements.add(createdElementSnapshot);
            return response;
        } catch (Exception e) {
            BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, modElement, e,
                    () -> restoreCreatedElementLocalizations(workspace, List.of(createdElementSnapshot)));
            throw e;
        }
    }

    record CreatedElement(ModElement modElement, List<String> localizationKeys,
            Map<String, Map<String, String>> localizationValuesByLanguage) {
    }

    static boolean containsElementIdentity(List<CreatedElement> elements, ModElement element) {
        return findCreatedElement(elements, element) != null;
    }

    static @Nullable CreatedElement findCreatedElement(List<CreatedElement> elements, ModElement element) {
        for (CreatedElement candidate : elements) {
            if (candidate.modElement() == element)
                return candidate;
        }
        return null;
    }

    private static CreatedElement snapshotCreatedElement(MCreator mcreator, Workspace workspace, ModElement modElement,
            GeneratableElement element) {
        AtomicReference<CreatedElement> snapshot = new AtomicReference<>();
        ThreadUtil.runOnSwingThreadAndWait(() -> {
            List<String> keys = List.copyOf(mcreator.getGenerator().getElementLocalizationKeys(element));
            Map<String, Map<String, String>> valuesByLanguage = new LinkedHashMap<>();
            for (Map.Entry<String, LinkedHashMap<String, String>> language : workspace.getLanguageMap().entrySet()) {
                Map<String, String> values = new HashMap<>();
                for (String key : keys) {
                    if (language.getValue().containsKey(key))
                        values.put(key, language.getValue().get(key));
                }
                valuesByLanguage.put(language.getKey(), values);
            }
            snapshot.set(new CreatedElement(modElement, keys, valuesByLanguage));
        });
        return snapshot.get();
    }

    static void restoreCreatedElementLocalizations(Workspace workspace, List<CreatedElement> createdElements) {
        ThreadUtil.runOnSwingThreadAndWait(() -> {
            for (int i = createdElements.size() - 1; i >= 0; i--) {
                CreatedElement created = createdElements.get(i);
                for (Map.Entry<String, LinkedHashMap<String, String>> language : workspace.getLanguageMap().entrySet()) {
                    Map<String, String> values = created.localizationValuesByLanguage()
                            .getOrDefault(language.getKey(), Map.of());
                    for (String key : created.localizationKeys()) {
                        if (values.containsKey(key))
                            language.getValue().put(key, values.get(key));
                        else
                            language.getValue().remove(key);
                    }
                }
            }
            workspace.markDirty();
        });
    }

    static List<GeneratorFile> dryRunGeneratedOutputs(MCreator mcreator, GeneratableElement element,
            String elementDescription) {
        try {
            List<GeneratorFile> files = mcreator.getGenerator().generateElement(element, true, false);
            return files == null ? List.of() : files;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException(elementDescription + " failed canonical generation preflight: "
                    + e.getMessage(), e);
        }
    }

    static void rejectExistingGeneratedOutputs(Workspace workspace, List<GeneratorFile> files, String elementDescription) {
        for (GeneratorFile file : files) {
            File target = file.getFile();
            if (target.exists())
                throw new IllegalArgumentException("Generated " + elementDescription
                        + " output already exists and would be overwritten: " + displayWorkspacePath(workspace, target));
        }
    }

    private static String displayWorkspacePath(Workspace workspace, File file) {
        try {
            return workspace.getFolderManager().getWorkspaceFolder().toPath().relativize(file.toPath()).toString();
        } catch (Exception e) {
            return file.getAbsolutePath();
        }
    }

}
