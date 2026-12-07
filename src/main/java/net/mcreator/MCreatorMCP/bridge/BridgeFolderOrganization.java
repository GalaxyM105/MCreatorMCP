package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.FolderElement;
import net.mcreator.workspace.elements.ModElement;

import javax.swing.SwingUtilities;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Workspace folder organization operations shared by built-in MCP extension tools.
 */
final class BridgeFolderOrganization {

    private BridgeFolderOrganization() {
    }

    static Map<String, Object> folderTree(Workspace workspace) {
        return folderNode(workspace.getFoldersRoot());
    }

    static Map<String, Object> createFolder(Workspace workspace, String folderName, String parentPath)
            throws InvocationTargetException, InterruptedException {
        String cleanName = folderName == null ? "" : folderName.trim();
        if (cleanName.isEmpty()) {
            throw new IllegalArgumentException("folderName must not be empty");
        }
        if (cleanName.contains("/") || cleanName.equals("~")) {
            throw new IllegalArgumentException("folderName must be one folder name, not a path");
        }

        FolderElement parent = findFolder(workspace, parentPath);
        if (parent == null) {
            throw new IllegalArgumentException("Parent folder not found: " + parentPath);
        }

        boolean alreadyExisted = parent.getDirectFolderChildren().stream()
                .anyMatch(child -> child.getName().equals(cleanName));
        FolderElement newFolder = new FolderElement(cleanName, parent);
        runOnEdt(() -> {
            parent.addChild(newFolder);
            workspace.markDirty();
        });

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("created", !alreadyExisted);
        result.put("alreadyExisted", alreadyExisted);
        result.put("folderPath", newFolder.getPath());
        result.put("parentPath", parent.getPath());
        return result;
    }

    static Map<String, Object> moveElementsToFolder(Workspace workspace, List<String> elementNames, String folderPath)
            throws InvocationTargetException, InterruptedException {
        if (elementNames == null || elementNames.isEmpty()) {
            throw new IllegalArgumentException("elementNames must contain at least one element name");
        }
        FolderElement folder = findFolder(workspace, folderPath);
        if (folder == null) {
            throw new IllegalArgumentException("Folder not found: " + folderPath);
        }

        List<String> missing = new ArrayList<>();
        List<ModElement> elements = new ArrayList<>();
        for (String elementName : elementNames) {
            ModElement element = elementName == null ? null : workspace.getModElementByName(elementName);
            if (element == null) {
                missing.add(String.valueOf(elementName));
            } else {
                elements.add(element);
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("Elements not found: " + String.join(", ", missing));
        }

        List<String> moved = new ArrayList<>();
        runOnEdt(() -> {
            for (ModElement element : elements) {
                element.setParentFolder(folder);
                moved.add(element.getName());
            }
            workspace.markDirty();
        });

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("movedCount", moved.size());
        result.put("moved", moved);
        result.put("folderPath", folder.getPath());
        return result;
    }

    private static FolderElement findFolder(Workspace workspace, String folderPath) {
        if (folderPath == null || folderPath.isBlank() || folderPath.equals("~")) {
            return workspace.getFoldersRoot();
        }
        return FolderElement.findFolderByPath(workspace, folderPath);
    }

    private static Map<String, Object> folderNode(FolderElement folder) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("name", folder.getName());
        node.put("path", folder.getPath());
        node.put("isRoot", folder.isRoot());
        List<Map<String, Object>> children = new ArrayList<>();
        for (FolderElement child : folder.getDirectFolderChildren()) {
            children.add(folderNode(child));
        }
        node.put("children", children);
        return node;
    }

    private static void runOnEdt(Runnable runnable) throws InvocationTargetException, InterruptedException {
        if (SwingUtilities.isEventDispatchThread()) {
            runnable.run();
        } else {
            SwingUtilities.invokeAndWait(runnable);
        }
    }
}
