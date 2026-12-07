package net.mcreator.MCreatorMCP.bridge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.localhistory.HistoryCheckpoint;
import net.mcreator.workspace.localhistory.HistoryManager;
import net.mcreator.workspace.localhistory.LocalHistoryException;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.treewalk.TreeWalk;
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
            String version1, String version2) throws IOException, InterruptedException {
        validateElementName(elementName);
        HistoryManager history = availableHistory(workspace);
        List<HistoryCheckpoint> checkpoints = checkpoints(history);
        VersionTarget firstTarget = resolveVersion(checkpoints, version1, true);
        VersionTarget secondTarget = resolveVersion(checkpoints, version2, false);
        ElementSnapshot first = readElementSnapshot(workspace, firstTarget, elementName);
        ElementSnapshot second = readElementSnapshot(workspace, secondTarget, elementName);
        if (first.metadata() == null) throw new IllegalArgumentException("Element not found in version1: " + elementName);
        if (second.metadata() == null) throw new IllegalArgumentException("Element not found in version2: " + elementName);

        List<String> differences = new ArrayList<>();
        diff(first.metadata(), second.metadata(), "/workspaceMetadata", differences);
        diff(first.definition(), second.definition(), "/definition", differences);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("elementName", elementName);
        result.put("version1", firstTarget.label());
        result.put("version2", secondTarget.label());
        if (firstTarget.hash() != null) result.put("version1Hash", firstTarget.hash());
        if (secondTarget.hash() != null) result.put("version2Hash", secondTarget.hash());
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
            throw new IllegalStateException("Could not inspect local-history working tree status", e);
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

    private static VersionTarget resolveVersion(List<HistoryCheckpoint> checkpoints, String requested,
            boolean firstVersion) {
        if (requested == null || requested.isBlank()) {
            if (firstVersion) {
                return new VersionTarget("current", null, true);
            }
            requested = "latest";
        }
        if ("current".equalsIgnoreCase(requested)) {
            return new VersionTarget("current", null, true);
        }
        if (checkpoints.isEmpty()) {
            throw new IllegalArgumentException("No local-history checkpoints found");
        }
        HistoryCheckpoint checkpoint = findCheckpoint(checkpoints, requested);
        if (checkpoint == null) {
            throw new IllegalArgumentException("Could not find " + (firstVersion ? "version1" : "version2") + ": " + requested);
        }
        return new VersionTarget(checkpoint.name(), checkpoint.hash(), false);
    }

    private static ElementSnapshot readElementSnapshot(Workspace workspace, VersionTarget target, String elementName)
            throws IOException {
        if (target.current()) {
            JsonNode workspaceJson = MAPPER.readTree(workspace.getFileManager().getWorkspaceFile());
            File definitionFile = elementDefinitionFile(workspace, elementName);
            JsonNode definition = definitionFile.isFile() ? definitionRoot(MAPPER.readTree(definitionFile)) : null;
            return new ElementSnapshot(findElement(workspaceJson, elementName), definition);
        }

        JsonNode workspaceJson = readGitWorkspaceJson(workspace, target.hash());
        JsonNode definition = definitionRoot(readGitJson(workspace, target.hash(), "elements/" + elementName + ".mod.json"));
        return new ElementSnapshot(findElement(workspaceJson, elementName), definition);
    }

    private static void validateElementName(String elementName) {
        if (elementName == null || elementName.isBlank()) {
            throw new IllegalArgumentException("elementName must not be empty");
        }
        if (elementName.indexOf('/') >= 0 || elementName.indexOf('\\') >= 0 || elementName.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("elementName must be a plain mod element name");
        }
    }

    private static File elementDefinitionFile(Workspace workspace, String elementName) throws IOException {
        File elementsDirectory = new File(workspace.getWorkspaceFolder(), "elements");
        File root = elementsDirectory.getCanonicalFile();
        File definitionFile = new File(elementsDirectory, elementName + ".mod.json").getCanonicalFile();
        if (!definitionFile.getPath().startsWith(root.getPath() + File.separator)) {
            throw new IllegalArgumentException("elementName must resolve inside the workspace elements folder");
        }
        return definitionFile;
    }

    private static JsonNode definitionRoot(JsonNode elementFile) {
        return elementFile != null && elementFile.has("definition") ? elementFile.get("definition") : elementFile;
    }

    private static JsonNode readGitWorkspaceJson(Workspace workspace, String commitHash) throws IOException {
        File historyRoot = HistoryManager.getLocalHistoryRoot(workspace.getWorkspaceFolder());
        try (Repository repository = new FileRepositoryBuilder().setGitDir(historyRoot)
                .setWorkTree(workspace.getWorkspaceFolder()).build();
                RevWalk walk = new RevWalk(repository)) {
            ObjectId commitId = repository.resolve(commitHash);
            if (commitId == null) return null;
            RevCommit commit = walk.parseCommit(commitId);
            String activeWorkspaceFileName = workspace.getFileManager().getWorkspaceFile().getName();
            try (TreeWalk directMatch = TreeWalk.forPath(repository, activeWorkspaceFileName, commit.getTree())) {
                if (directMatch != null) {
                    return MAPPER.readTree(repository.open(directMatch.getObjectId(0)).getBytes());
                }
            }
            ObjectId workspaceObjectId = null;
            int matches = 0;
            try (TreeWalk treeWalk = new TreeWalk(repository)) {
                treeWalk.addTree(commit.getTree());
                while (treeWalk.next()) {
                    if (!treeWalk.isSubtree() && treeWalk.getNameString().endsWith(".mcreator")) {
                        matches++;
                        if (workspaceObjectId == null) workspaceObjectId = treeWalk.getObjectId(0).toObjectId();
                    }
                }
            }
            if (matches > 1) {
                throw new IllegalStateException("Checkpoint contains multiple workspace metadata files");
            }
            return workspaceObjectId == null ? null : MAPPER.readTree(repository.open(workspaceObjectId).getBytes());
        }
    }

    private static JsonNode readGitJson(Workspace workspace, String commitHash, String path) throws IOException {
        File historyRoot = HistoryManager.getLocalHistoryRoot(workspace.getWorkspaceFolder());
        try (Repository repository = new FileRepositoryBuilder().setGitDir(historyRoot)
                .setWorkTree(workspace.getWorkspaceFolder()).build();
                RevWalk walk = new RevWalk(repository)) {
            ObjectId commitId = repository.resolve(commitHash);
            if (commitId == null) return null;
            RevCommit commit = walk.parseCommit(commitId);
            try (TreeWalk treeWalk = TreeWalk.forPath(repository, path, commit.getTree())) {
                if (treeWalk == null) return null;
                return MAPPER.readTree(repository.open(treeWalk.getObjectId(0)).getBytes());
            }
        }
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
        if (a == null && b == null) return;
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

    private record VersionTarget(String label, String hash, boolean current) {
    }

    private record ElementSnapshot(JsonNode metadata, JsonNode definition) {
    }

    private static void runOnEdt(Runnable runnable) throws InvocationTargetException, InterruptedException {
        if (SwingUtilities.isEventDispatchThread()) runnable.run(); else SwingUtilities.invokeAndWait(runnable);
    }
}
