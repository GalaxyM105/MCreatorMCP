package net.mcreator.MCreatorMCP.bridge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.localhistory.HistoryCheckpoint;
import net.mcreator.workspace.localhistory.HistoryManager;
import net.mcreator.workspace.localhistory.LocalHistoryException;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;

import javax.swing.SwingUtilities;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

final class BridgeBackupHistory {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private BridgeBackupHistory() {
    }

    static Map<String, Object> createBackup(Workspace workspace, String backupName) throws InterruptedException {
        HistoryManager history = availableHistory(workspace);
        waitForIdle(history);
        String cleanName = backupName == null || backupName.isBlank()
                ? "mcp-backup-" + System.currentTimeMillis() : backupName.trim();
        List<HistoryCheckpoint> before = checkpoints(history);
        boolean hadUncommittedChanges = hasUncommittedChanges(workspace);
        history.importantCheckpoint("MCP backup: " + cleanName);
        List<HistoryCheckpoint> after = checkpoints(history);
        String beforeHead = before.isEmpty() ? "" : before.getFirst().hash();
        String afterHead = after.isEmpty() ? "" : after.getFirst().hash();
        boolean created = !afterHead.isEmpty() && !afterHead.equals(beforeHead);
        if (!created && hadUncommittedChanges) {
            throw new IllegalStateException("Local history checkpoint did not complete");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("created", created);
        result.put("noChanges", !created);
        result.put("backupName", cleanName);
        if (created) {
            result.put("checkpointName", after.getFirst().name());
            result.put("hash", afterHead);
        }
        return result;
    }

    static Map<String, Object> listBackups(Workspace workspace) throws InterruptedException {
        HistoryManager history = availableHistory(workspace);
        List<HistoryCheckpoint> checkpoints = checkpoints(history);
        List<Map<String, Object>> backups = new ArrayList<>();
        for (HistoryCheckpoint checkpoint : checkpoints) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", checkpoint.name());
            item.put("hash", checkpoint.hash());
            item.put("timestamp", checkpoint.timestamp());
            item.put("timestampText", checkpoint.getTimestampString());
            backups.add(item);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("backupCount", backups.size());
        result.put("backups", backups);
        return result;
    }

    static Map<String, Object> restoreBackup(MCreator mcreator, String backupName)
            throws InterruptedException, InvocationTargetException, LocalHistoryException {
        Workspace workspace = mcreator.getWorkspace();
        HistoryManager history = availableHistory(workspace);
        waitForIdle(history);
        List<HistoryCheckpoint> checkpoints = checkpoints(history);
        if (checkpoints.isEmpty()) throw new IllegalArgumentException("No backups found");
        HistoryCheckpoint target = findCheckpoint(checkpoints, backupName);
        if (target == null) throw new IllegalArgumentException("Backup not found: " + backupName);
        ensurePreRevertCheckpoint(workspace, history);
        history.revertToCheckpoint(target);
        runOnEdt(mcreator::reloadWorkspaceFromFileSystem);
        history.importantCheckpoint("revert", target.getTimestampString());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("restored", true);
        result.put("backupName", target.name());
        result.put("hash", target.hash());
        return result;
    }

    static Map<String, Object> compareElementVersions(Workspace workspace, String elementName,
            String version1, String version2) throws IOException {
        if (elementName == null || elementName.isBlank()) throw new IllegalArgumentException("elementName must not be empty");
        File workspaceFile = workspace.getFileManager().getWorkspaceFile();
        File backupsDir = new File(workspace.getWorkspaceFolder(), ".mcreator/workspaceBackups");
        JsonNode first = readVersion(workspaceFile, backupsDir, version1 == null || version1.isBlank() ? "current" : version1);
        JsonNode second = readVersion(workspaceFile, backupsDir, version2 == null || version2.isBlank() ? "latest" : version2);
        if (first == null) throw new IllegalArgumentException("Could not find version1: " + version1);
        if (second == null) throw new IllegalArgumentException("Could not find version2: " + version2);
        JsonNode element1 = findElement(first, elementName);
        JsonNode element2 = findElement(second, elementName);
        if (element1 == null) throw new IllegalArgumentException("Element not found in version1: " + elementName);
        if (element2 == null) throw new IllegalArgumentException("Element not found in version2: " + elementName);
        List<String> differences = new ArrayList<>();
        diff(element1, element2, "", differences);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("elementName", elementName);
        result.put("differenceCount", differences.size());
        result.put("differences", differences);
        return result;
    }

    private static void ensurePreRevertCheckpoint(Workspace workspace, HistoryManager history) throws InterruptedException {
        if (!hasUncommittedChanges(workspace)) {
            return;
        }
        waitForIdle(history);
        List<HistoryCheckpoint> before = checkpoints(history);
        history.importantCheckpoint("pre_revert");
        List<HistoryCheckpoint> after = checkpoints(history);
        String beforeHead = before.isEmpty() ? "" : before.getFirst().hash();
        String afterHead = after.isEmpty() ? "" : after.getFirst().hash();
        if (afterHead.isEmpty() || afterHead.equals(beforeHead)) {
            throw new IllegalStateException("Pre-revert safety checkpoint did not complete; restore was not started");
        }
    }

    private static HistoryManager availableHistory(Workspace workspace) {
        HistoryManager history = workspace.getHistoryManager();
        if (history == null || !history.isAvailable()) throw new IllegalStateException("Local history is not available");
        return history;
    }

    private static boolean hasUncommittedChanges(Workspace workspace) {
        File historyRoot = HistoryManager.getLocalHistoryRoot(workspace.getWorkspaceFolder());
        try (Repository repository = new FileRepositoryBuilder().setGitDir(historyRoot)
                .setWorkTree(workspace.getWorkspaceFolder()).build(); Git git = new Git(repository)) {
            return !git.status().call().isClean();
        } catch (Exception e) {
            // If the status cannot be read, keep the checkpoint attempt authoritative rather than
            // preventing a backup because of an auxiliary probe failure.
            return false;
        }
    }

    private static void waitForIdle(HistoryManager history) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 30000;
        while (history.isBusy() && System.currentTimeMillis() < deadline) Thread.sleep(100);
        if (history.isBusy()) throw new IllegalStateException("Local history is busy");
    }

    private static List<HistoryCheckpoint> checkpoints(HistoryManager history) throws InterruptedException {
        List<HistoryCheckpoint> checkpoints = new ArrayList<>();
        CountDownLatch latch = new CountDownLatch(1);
        history.getCheckpoints(list -> { checkpoints.addAll(list); latch.countDown(); });
        if (!latch.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Timed out listing local history checkpoints");
        return checkpoints;
    }

    private static HistoryCheckpoint findCheckpoint(List<HistoryCheckpoint> checkpoints, String requested) {
        if (requested == null || requested.isBlank() || requested.equalsIgnoreCase("latest")) return checkpoints.getFirst();
        for (HistoryCheckpoint cp : checkpoints) if (requested.equals(cp.name()) || requested.equals(cp.hash())) return cp;
        for (HistoryCheckpoint cp : checkpoints) if (cp.name().contains(requested)) return cp;
        return null;
    }

    private static JsonNode readVersion(File currentFile, File backupsDir, String version) throws IOException {
        if ("current".equalsIgnoreCase(version)) return MAPPER.readTree(currentFile);
        File[] files = backupsDir.listFiles((dir, name) -> name.contains(".mcreator-backup"));
        if (files == null || files.length == 0) return null;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
        if ("latest".equalsIgnoreCase(version)) return MAPPER.readTree(files[0]);
        for (File file : files) if (file.getName().equals(version) || file.getName().contains(version)) return MAPPER.readTree(file);
        return null;
    }

    private static JsonNode findElement(JsonNode root, String elementName) {
        JsonNode elements = root.get("mod_elements");
        if (elements == null || !elements.isArray()) return null;
        for (JsonNode element : elements) {
            JsonNode name = element.get("name");
            if (name != null && elementName.equals(name.asText())) return element;
        }
        return null;
    }

    private static void diff(JsonNode a, JsonNode b, String path, List<String> differences) {
        if (a == null || b == null) { differences.add(path + (a == null ? " added in version2" : " removed in version2")); return; }
        if (a.isObject() && b.isObject()) {
            Iterator<String> fields = a.fieldNames();
            while (fields.hasNext()) { String field = fields.next(); diff(a.get(field), b.get(field), path + "/" + field, differences); }
            fields = b.fieldNames();
            while (fields.hasNext()) { String field = fields.next(); if (!a.has(field)) differences.add(path + "/" + field + " added in version2"); }
        } else if (a.isArray() && b.isArray()) {
            for (int i = 0; i < Math.max(a.size(), b.size()); i++) diff(i < a.size() ? a.get(i) : null, i < b.size() ? b.get(i) : null, path + "[" + i + "]", differences);
        } else if (!a.equals(b)) differences.add(path + " changed: " + a + " -> " + b);
    }

    private static void runOnEdt(Runnable runnable) throws InvocationTargetException, InterruptedException {
        if (SwingUtilities.isEventDispatchThread()) runnable.run(); else SwingUtilities.invokeAndWait(runnable);
    }
}
