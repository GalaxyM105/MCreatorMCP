package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.GeneratableElement;
import net.mcreator.element.ModElementType;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.tools.utils.ModElementNameValidation;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
            GeneratableElement element, Map<String, Object> extraResult, @Nullable List<ModElement> createdElements)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (workspace.getModElementByName(modElement.getName()) != null)
            throw new IllegalArgumentException("Mod element name was claimed concurrently: " + modElement.getName());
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
                createdElements.add(modElement);
            return response;
        } catch (Exception e) {
            BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, modElement, e);
            throw e;
        }
    }


    static boolean containsElementIdentity(List<ModElement> elements, ModElement element) {
        for (ModElement candidate : elements) {
            if (candidate == element)
                return true;
        }
        return false;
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
