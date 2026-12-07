package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.Launcher;
import net.mcreator.generator.Generator;
import net.mcreator.generator.GeneratorConfiguration;
import net.mcreator.generator.GeneratorConfiguration;
import net.mcreator.generator.GeneratorFlavor;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.MCreatorApplication;
import net.mcreator.util.MCreatorVersionNumber;
import net.mcreator.util.io.FileIO;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.WorkspaceFileManager;
import net.mcreator.workspace.WorkspaceUtils;
import net.mcreator.workspace.settings.WorkspaceSettings;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.lang.model.SourceVersion;
import javax.swing.SwingUtilities;
import java.io.File;
import java.lang.module.ModuleDescriptor;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

final class BridgeWorkspaceLifecycle {

    private static final Logger LOG = LogManager.getLogger("MCreatorMCP Workspace Lifecycle");

    private BridgeWorkspaceLifecycle() {
    }

    static Map<String, Object> listGenerators() {
        List<Map<String, Object>> generators = new ArrayList<>();
        Generator.GENERATOR_CACHE.values().stream().sorted().forEach(configuration -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", configuration.getGeneratorName());
            item.put("name", configuration.toString());
            item.put("minecraftVersion", configuration.getGeneratorMinecraftVersion());
            item.put("buildFileVersion", configuration.getGeneratorBuildFileVersion());
            item.put("flavor", configuration.getGeneratorFlavor().name().toLowerCase());
            item.put("baseLanguage", configuration.getGeneratorFlavor().getBaseLanguage() == null ? null
                    : configuration.getGeneratorFlavor().getBaseLanguage().name().toLowerCase());
            item.put("status", configuration.getGeneratorStats().getStatus().name().toLowerCase());
            generators.add(item);
        });
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("generatorCount", generators.size());
        result.put("generators", generators);
        return result;
    }

    static Map<String, Object> createWorkspace(MCreatorApplication application, Supplier<MCreator> currentMCreator,
            String workspaceFolderValue, String modid, String modName, String generator, String packageName,
            String version, String author, String description, boolean openWorkspace)
            throws InvocationTargetException, InterruptedException {
        if (workspaceFolderValue == null || workspaceFolderValue.isBlank())
            throw new IllegalArgumentException("workspaceFolder must not be empty");
        if (modid == null || !modid.matches("[a-z][a-z0-9_]{1,31}"))
            throw new IllegalArgumentException("modid must be 2-32 characters, start with a letter, and contain only lowercase letters, numbers, and underscores");
        if (modName == null || modName.isBlank())
            throw new IllegalArgumentException("modName must not be empty");
        if (generator == null || generator.isBlank()) {
            GeneratorConfiguration recommended = GeneratorConfiguration.getRecommendedGeneratorForFlavor(
                    Generator.GENERATOR_CACHE.values(), GeneratorFlavor.NEOFORGE);
            if (recommended == null) throw new IllegalStateException("No NeoForge generator is installed");
            generator = recommended.getGeneratorName();
        }
        if (!Generator.GENERATOR_CACHE.containsKey(generator))
            throw new IllegalArgumentException("Unknown generator: " + generator);
        if (version == null || version.isBlank())
            throw new IllegalArgumentException("version must not be empty");
        try {
            ModuleDescriptor.Version.parse(version);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("version is not a valid Java module version: " + version);
        }
        if (packageName == null || packageName.isBlank())
            packageName = "net.mcreator." + modid;
        validatePackageName(packageName);

        File workspaceFolder = new File(workspaceFolderValue).getAbsoluteFile();
        if (workspaceFolder.exists() && !workspaceFolder.isDirectory())
            throw new IllegalArgumentException("workspaceFolder exists and is not a directory: " + workspaceFolder);
        if (workspaceFolder.isDirectory()) {
            String[] existing = workspaceFolder.list();
            if (existing != null && existing.length > 0)
                throw new IllegalArgumentException("workspaceFolder is not empty: " + workspaceFolder);
        }
        File workspaceFile = new File(workspaceFolder, modid + ".mcreator");
        if (workspaceFile.exists())
            throw new IllegalArgumentException("Workspace file already exists: " + workspaceFile);

        final String finalGenerator = generator;
        final String finalModName = modName;
        final String finalPackageName = packageName;
        AtomicReference<Map<String, Object>> result = new AtomicReference<>();
        runOnEdt(() -> {
            WorkspaceSettings settings = new WorkspaceSettings(modid);
            settings.setModName(finalModName);
            settings.setVersion(version);
            settings.setDescription(description == null || description.isEmpty() ? null : description);
            settings.setAuthor(author == null || author.isEmpty() ? null : author);
            settings.setModElementsPackage(finalPackageName);
            settings.setCurrentGenerator(finalGenerator);
            Workspace workspace = Workspace.createWorkspace(workspaceFile, settings);
            workspace.close();
            if (!workspaceFile.isFile() || workspaceFile.length() == 0)
                throw new IllegalStateException("MCreator did not write the workspace file: " + workspaceFile.getAbsolutePath());

            Map<String, Object> item = workspaceResult(workspaceFile);
            item.put("created", true);
            item.put("modid", modid);
            item.put("generator", finalGenerator);
            item.put("modName", finalModName);
            item.put("modElementsPackage", finalPackageName);
            result.set(item);
        });

        Map<String, Object> item = result.get();
        if (openWorkspace) {
            normalizeGradlewExecutableAsync(workspaceFolder);
            Map<String, Object> open = openWorkspace(application, currentMCreator, workspaceFile.getAbsolutePath());
            item.put("opened", open.get("opened"));
            item.put("alreadyOpen", open.get("alreadyOpen"));
            item.put("workspaceSelectedForMcp", open.get("workspaceSelectedForMcp"));
        } else {
            item.put("opened", false);
        }
        return item;
    }

    static Map<String, Object> openWorkspace(MCreatorApplication application, Supplier<MCreator> currentMCreator,
            String workspacePath) throws InvocationTargetException, InterruptedException {
        if (application == null)
            throw new IllegalStateException("MCreator application is not fully loaded");
        File workspaceFile = resolveWorkspaceFile(workspacePath);
        if (!workspaceFile.isFile())
            throw new IllegalArgumentException("Workspace file not found: " + workspaceFile.getAbsolutePath());
        preflightWorkspaceOpen(workspaceFile);

        AtomicReference<Map<String, Object>> result = new AtomicReference<>();
        runOnEdt(() -> {
            MCreator existing = findOpenMCreator(application, workspaceFile);
            boolean alreadyOpen = existing != null;
            MCreator opened = existing;
            if (existing != null) {
                existing.requestFocusInWindow();
                existing.toFront();
            } else {
                opened = application.openWorkspaceInMCreator(workspaceFile);
            }
            if (opened == null)
                throw new IllegalStateException("MCreator failed to open workspace: " + workspaceFile.getAbsolutePath());

            Map<String, Object> item = workspaceResult(workspaceFile);
            item.put("opened", true);
            item.put("alreadyOpen", alreadyOpen);
            item.put("workspaceSelectedForMcp", isSelectedWorkspace(currentMCreator.get(), workspaceFile));
            result.set(item);
        });
        return result.get();
    }

    private static void preflightWorkspaceOpen(File workspaceFile) {
        Workspace workspace;
        try {
            workspace = WorkspaceFileManager.gson.fromJson(FileIO.readFileToString(workspaceFile), Workspace.class);
        } catch (Exception e) {
            throw new IllegalStateException("Workspace file is corrupted or unreadable; open it manually in MCreator to use recovery options", e);
        }
        if (workspace == null || workspace.getWorkspaceSettings() == null)
            throw new IllegalStateException("Workspace file is corrupted or unreadable; open it manually in MCreator to use recovery options");

        if (workspace.getMCreatorVersion() > Launcher.version.versionlong
                && !MCreatorVersionNumber.isBuildNumberDevelopment(workspace.getMCreatorVersion()))
            throw new IllegalStateException("Workspace was created with a newer MCreator version and cannot be opened automatically");

        String generatorName = workspace.getWorkspaceSettings().getCurrentGenerator();
        GeneratorConfiguration generatorConfiguration = Generator.GENERATOR_CACHE.get(generatorName);
        if (generatorConfiguration == null)
            throw new IllegalStateException("Workspace uses an unknown generator and cannot be opened automatically: " + generatorName);

        try {
            WorkspaceUtils.verifyPluginRequirements(workspace, generatorConfiguration);
        } catch (Exception e) {
            throw new IllegalStateException("Workspace requires missing generator features or plugins; install them before opening automatically", e);
        }
    }

    private static Map<String, Object> workspaceResult(File workspaceFile) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("workspaceFile", workspaceFile.getAbsolutePath());
        item.put("workspaceFolder", workspaceFile.getParentFile().getAbsolutePath());
        return item;
    }

    private static File resolveWorkspaceFile(String workspacePath) {
        if (workspacePath == null || workspacePath.isBlank())
            throw new IllegalArgumentException("workspacePath must not be empty");
        File selected = new File(workspacePath).getAbsoluteFile();
        if (selected.isDirectory()) {
            File expected = new File(selected, selected.getName() + ".mcreator");
            if (expected.isFile()) return expected;
            File[] candidates = selected.listFiles((dir, name) -> name.endsWith(".mcreator") && new File(dir, name).isFile());
            if (candidates != null && candidates.length == 1) return candidates[0];
            if (candidates != null && candidates.length > 1)
                throw new IllegalArgumentException("Workspace folder contains multiple .mcreator files: " + selected);
            return expected;
        }
        return selected;
    }

    private static MCreator findOpenMCreator(MCreatorApplication application, File workspaceFile) {
        try {
            String target = workspaceFile.getCanonicalPath();
            for (MCreator mcreator : application.getOpenMCreators()) {
                if (mcreator.getWorkspace() != null && mcreator.getWorkspace().getFileManager() != null) {
                    File openFile = mcreator.getWorkspace().getFileManager().getWorkspaceFile();
                    if (openFile != null && openFile.getCanonicalPath().equals(target)) return mcreator;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static boolean isSelectedWorkspace(MCreator selected, File workspaceFile) {
        try {
            return selected != null && selected.getWorkspace() != null
                    && selected.getWorkspace().getFileManager().getWorkspaceFile().getCanonicalPath()
                            .equals(workspaceFile.getCanonicalPath());
        } catch (Exception e) {
            return false;
        }
    }

    private static void normalizeGradlewExecutableAsync(File workspaceFolder) {
        Thread normalizer = new Thread(() -> {
            File setupInfo = new File(new File(workspaceFolder, ".mcreator"), "setupInfo");
            long deadline = System.currentTimeMillis() + 300_000;
            while (!setupInfo.exists() && System.currentTimeMillis() < deadline) {
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
            File gradlew = new File(workspaceFolder, "gradlew");
            if (gradlew.isFile() && !gradlew.canExecute()) {
                if (gradlew.setExecutable(true, false))
                    LOG.info("Restored executable permission on {}", gradlew.getAbsolutePath());
                else
                    LOG.warn("Could not restore executable permission on {}", gradlew.getAbsolutePath());
            }
        }, "mcpext-gradlew-permissions");
        normalizer.setDaemon(true);
        normalizer.start();
    }

    private static void validatePackageName(String value) {
        if (!SourceVersion.isName(value) || value.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("packageName must be a valid Java package name");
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
