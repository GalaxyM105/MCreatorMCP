package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.zip.ZipIO;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.MCreatorApplication;
import net.mcreator.workspace.Workspace;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

final class BridgeWorkspaceArchive {

    private static final Set<String> EXPORT_EXCLUDES = Set.of(
            ".eclipse/", ".gradle/", ".mcreator/", "build/", "gradle/", "#build.gradle", "#gradlew",
            "#gradlew.bat", "#mcreator.gradle", "#.classpath", "#.project", ".idea/", ".settings/", ".git/");

    private BridgeWorkspaceArchive() {
    }

    static Map<String, Object> exportWorkspace(Workspace workspace, String outputPathValue, boolean includeRunDir,
            boolean overwrite) throws IOException {
        if (outputPathValue == null || outputPathValue.isBlank())
            throw new IllegalArgumentException("outputPath must not be empty");
        File output = new File(outputPathValue).getAbsoluteFile();
        if (!output.getName().endsWith(".zip"))
            throw new IllegalArgumentException("outputPath must end with .zip");
        File workspaceFolder = workspace.getFolderManager().getWorkspaceFolder().getCanonicalFile();
        if (output.getCanonicalFile().equals(workspaceFolder)
                || output.getCanonicalPath().startsWith(workspaceFolder.getCanonicalPath() + File.separator))
            throw new IllegalArgumentException("outputPath must be outside the workspace folder");
        if (output.exists() && !overwrite)
            throw new IllegalArgumentException("outputPath already exists; pass overwrite=true to replace it");
        File parent = output.getParentFile();
        if (parent != null) parent.mkdirs();

        workspace.getFileManager().saveWorkspaceDirectlyAndWait();
        Set<String> excludes = new HashSet<>(EXPORT_EXCLUDES);
        if (!includeRunDir) {
            excludes.add("run/");
            excludes.add("runs/");
        }
        ZipIO.zipDir(workspaceFolder.getAbsolutePath(), output.getAbsolutePath(), excludes.toArray(new String[0]));
        if (!output.isFile() || output.length() == 0)
            throw new IllegalStateException("Workspace export did not create a non-empty ZIP file");
        workspace.getHistoryManager().importantCheckpoint("export_workspace");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("exported", true);
        result.put("outputPath", output.getAbsolutePath());
        result.put("sizeBytes", output.length());
        result.put("includeRunDir", includeRunDir);
        result.put("workspaceFolder", workspaceFolder.getAbsolutePath());
        return result;
    }

    static Map<String, Object> importWorkspace(MCreatorApplication application, Supplier<MCreator> currentMCreator,
            String zipPathValue, String targetFolderValue, boolean openWorkspace)
            throws IOException, InvocationTargetException, InterruptedException {
        if (zipPathValue == null || zipPathValue.isBlank())
            throw new IllegalArgumentException("zipPath must not be empty");
        if (targetFolderValue == null || targetFolderValue.isBlank())
            throw new IllegalArgumentException("targetFolder must not be empty");
        File zip = new File(zipPathValue).getAbsoluteFile();
        if (!zip.isFile()) throw new IllegalArgumentException("ZIP file not found: " + zip);
        File target = new File(targetFolderValue).getAbsoluteFile();
        if (target.exists() && !target.isDirectory())
            throw new IllegalArgumentException("targetFolder exists and is not a directory: " + target);
        if (target.isDirectory()) {
            String[] existing = target.list();
            if (existing != null && existing.length > 0)
                throw new IllegalArgumentException("targetFolder is not empty: " + target);
        }
        int workspaceEntries = countWorkspaceEntries(zip);
        if (workspaceEntries == 0)
            throw new IllegalArgumentException("ZIP does not contain a .mcreator workspace file");
        if (workspaceEntries > 1)
            throw new IllegalArgumentException("ZIP contains multiple .mcreator workspace files");

        target.mkdirs();
        ZipIO.unzip(zip.getAbsolutePath(), target.getAbsolutePath());
        File workspaceFile = findSingleWorkspaceFile(target);
        if (workspaceFile == null)
            throw new IllegalStateException("Import extraction did not produce exactly one .mcreator workspace file");

        new File(workspaceFile.getParentFile(), ".mcreator/setupInfo").delete();
        new File(workspaceFile.getParentFile(), ".mcreator/generatorGradleCache").delete();
        new File(workspaceFile.getParentFile(), "gradle.properties").delete();
        net.mcreator.io.FileIO.deleteDir(new File(workspaceFile.getParentFile(), "buildSrc"));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("imported", true);
        result.put("workspaceFile", workspaceFile.getAbsolutePath());
        result.put("workspaceFolder", workspaceFile.getParentFile().getAbsolutePath());
        result.put("targetFolder", target.getAbsolutePath());
        if (openWorkspace) {
            Map<String, Object> opened = BridgeWorkspaceLifecycle.openWorkspace(application, currentMCreator,
                    workspaceFile.getAbsolutePath());
            result.put("opened", opened.get("opened"));
            result.put("alreadyOpen", opened.get("alreadyOpen"));
            result.put("workspaceSelectedForMcp", opened.get("workspaceSelectedForMcp"));
        } else {
            result.put("opened", false);
        }
        return result;
    }

    private static int countWorkspaceEntries(File zip) throws IOException {
        try (java.util.zip.ZipFile zipFile = ZipIO.openZipFile(zip)) {
            return (int) zipFile.stream()
                    .filter(entry -> !entry.isDirectory() && entry.getName().endsWith(".mcreator")).count();
        }
    }

    private static File findSingleWorkspaceFile(File target) throws IOException {
        List<File> matches = new ArrayList<>();
        try (Stream<Path> stream = Files.walk(target.toPath())) {
            stream.filter(Files::isRegularFile).filter(path -> path.getFileName().toString().endsWith(".mcreator"))
                    .forEach(path -> matches.add(path.toFile()));
        }
        if (matches.size() > 1)
            throw new IllegalStateException("Import extraction produced multiple .mcreator workspace files");
        return matches.isEmpty() ? null : matches.getFirst().getCanonicalFile();
    }
}
