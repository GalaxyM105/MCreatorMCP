package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.generator.Generator;
import net.mcreator.generator.GeneratorConfiguration;
import net.mcreator.generator.GeneratorFlavor;
import net.mcreator.generator.setup.WorkspaceGeneratorSetup;
import net.mcreator.generator.usercode.UserCodeProcessor;
import net.mcreator.gradle.GradleUtils;
import net.mcreator.plugin.PluginLoader;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.gradle.GradleConsole;
import net.mcreator.util.diff.ListDiff;
import net.mcreator.workspace.MissingGeneratorFeaturesException;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.WorkspaceUtils;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.SoundElement;
import net.mcreator.workspace.references.ReferencesFinder;
import net.mcreator.workspace.resources.Model;
import org.gradle.tooling.BuildActionExecuter;
import org.gradle.tooling.ProjectConnection;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

final class BridgeGeneratorSwitching {

    private static final int WAIT_TIMEOUT_SECONDS = 45;
    private static final Object STATUS_LOCK = new Object();
    private static final AtomicBoolean SWITCH_RUNNING = new AtomicBoolean(false);
    private static final Map<String, Object> LAST_STATUS = new LinkedHashMap<>();

    static {
        resetStatus();
    }

    private BridgeGeneratorSwitching() {
    }

    static Map<String, Object> switchGenerator(MCreator mcreator, String generatorName, boolean waitForCompletion)
            throws Exception {
        if (generatorName == null || generatorName.isBlank())
            throw new IllegalArgumentException("generatorName must not be empty");

        Workspace workspace = mcreator.getWorkspace();
        if (workspace == null)
            throw new IllegalStateException("No workspace is selected for built-in MCP use");
        if (workspace.getGenerator() == null)
            throw new IllegalStateException("The selected workspace has no loaded generator");

        GeneratorConfiguration targetConfiguration = Generator.GENERATOR_CACHE.get(generatorName);
        if (targetConfiguration == null)
            throw new IllegalArgumentException("Unknown generator: " + generatorName);

        String previousGenerator = workspace.getWorkspaceSettings().getCurrentGenerator();
        if (generatorName.equals(previousGenerator)) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", true);
            result.put("finished", true);
            result.put("switched", false);
            result.put("alreadyInPlace", true);
            result.put("generator", generatorName);
            result.put("previousGenerator", previousGenerator);
            return result;
        }

        GradleConsole gradleConsole = mcreator.getGradleConsole();
        if (gradleConsole.getStatus() == GradleConsole.RUNNING || gradleConsole.isGradleSetupTaskRunning()
                || SWITCH_RUNNING.get())
            throw new IllegalStateException("Gradle or workspace setup is already running. Try again after it finishes.");

        try {
            WorkspaceUtils.verifyPluginRequirements(workspace, targetConfiguration);
        } catch (MissingGeneratorFeaturesException e) {
            throw new IllegalArgumentException("Target generator cannot represent this workspace: "
                    + formatMissingDefinitions(e.getMissingDefinitions()));
        }
        validateTargetSoundRegistrationNames(workspace, targetConfiguration);

        List<String> removedJavaModels = findRemovedJavaModels(workspace, targetConfiguration);
        String customAccessTransformerUserCode = readCustomAccessTransformerUserCode(workspace);
        String workspaceFolder = workspace.getWorkspaceFolder().getAbsolutePath();
        if (!SWITCH_RUNNING.compareAndSet(false, true))
            throw new IllegalStateException("Another generator switch is already running");

        gradleConsole.markRunning();
        gradleConsole.setGradleSetupTaskRunningFlag(true);
        String stage = "generator cleanup";
        try {
            updateStatus(true, false, workspaceFolder, previousGenerator, generatorName, stage, null, null);
            WorkspaceGeneratorSetup.cleanupGeneratorForSwitchTo(workspace, targetConfiguration);

            stage = "generator switch";
            updateStatus(true, false, workspaceFolder, previousGenerator, generatorName, stage, null, null);
            workspace.switchGenerator(generatorName);

            stage = "workspace generator hook";
            updateStatus(true, false, workspaceFolder, previousGenerator, generatorName, stage, null, null);
            BridgeWorkspaceMaintenance.runOnEdt(mcreator::workspaceGeneratorSwitched);

            stage = "workspace base setup";
            updateStatus(true, false, workspaceFolder, previousGenerator, generatorName, stage, null, null);
            WorkspaceGeneratorSetup.setupWorkspaceBase(workspace);
        } catch (Exception e) {
            gradleConsole.setGradleSetupTaskRunningFlag(false);
            gradleConsole.markReady();
            SWITCH_RUNNING.set(false);
            Map<String, Object> failure = failureResult(workspaceFolder, previousGenerator, generatorName, stage, e);
            failure.put("switched", !"generator cleanup".equals(stage));
            updateStatus(false, true, workspaceFolder, previousGenerator, generatorName, stage, failure, e.getMessage());
            throw new IllegalStateException("Generator switch to " + generatorName + " failed during " + stage
                    + "; the workspace may be partially cleaned up and the original generator may need to be restored. "
                    + "Use the workspace local history checkpoint made before generator_switch_cleanup. Cause: "
                    + e.getMessage(), e);
        }

        CompletableFuture<Map<String, Object>> completion = new CompletableFuture<>();
        try {
            Thread finalizer = new Thread(() -> {
                Map<String, Object> outcome;
                String finalStage = "post-switch setup";
                String finalError = null;
                try {
                    outcome = finishGeneratorSwitch(mcreator, workspace, targetConfiguration,
                            workspaceFolder, previousGenerator, generatorName, removedJavaModels,
                            customAccessTransformerUserCode);
                    Object failedStage = outcome.get("failedStage");
                    finalStage = failedStage instanceof String ? (String) failedStage : "completed";
                    finalError = outcome.get("error") instanceof String ? (String) outcome.get("error") : null;
                } catch (Exception e) {
                    outcome = failureResult(workspaceFolder, previousGenerator, generatorName, finalStage, e);
                    finalError = e.getMessage();
                }
                gradleConsole.setGradleSetupTaskRunningFlag(false);
                gradleConsole.markReady();
                SWITCH_RUNNING.set(false);
                updateStatus(false, true, workspaceFolder, previousGenerator, generatorName, finalStage, outcome,
                        finalError);
                completion.complete(outcome);
            }, "mcpext-generator-switch");
            finalizer.start();
        } catch (RuntimeException e) {
            gradleConsole.setGradleSetupTaskRunningFlag(false);
            gradleConsole.markReady();
            SWITCH_RUNNING.set(false);
            throw e;
        }

        if (!waitForCompletion)
            return pendingResult(workspaceFolder, previousGenerator, generatorName, false);

        try {
            return completion.get(WAIT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            return pendingResult(workspaceFolder, previousGenerator, generatorName, true);
        }
    }

    static Map<String, Object> getStatus() {
        synchronized (STATUS_LOCK) {
            return new LinkedHashMap<>(LAST_STATUS);
        }
    }

    private static Map<String, Object> finishGeneratorSwitch(MCreator mcreator, Workspace workspace,
            GeneratorConfiguration targetConfiguration, String workspaceFolder, String previousGenerator,
            String generatorName, List<String> removedJavaModels,
            String customAccessTransformerUserCode) throws Exception {
        String stage = "access transformer preservation";
        int preservedAccessTransformerLines = 0;
        try {
            updateStatus(true, false, workspaceFolder, previousGenerator, generatorName, stage, null, null);
            preservedAccessTransformerLines = restoreCustomAccessTransformerUserCode(workspace, targetConfiguration,
                    customAccessTransformerUserCode);

            stage = "Gradle synchronization";
            updateStatus(true, false, workspaceFolder, previousGenerator, generatorName, stage, null, null);
            runGradleSync(workspace, targetConfiguration);

            stage = "Gradle cache reload";
            updateStatus(true, false, workspaceFolder, previousGenerator, generatorName, stage, null, null);
            workspace.getGenerator().reloadGradleCaches();

            stage = "generator base generation";
            updateStatus(true, false, workspaceFolder, previousGenerator, generatorName, stage, null, null);
            boolean initialBaseGenerationSuccess = workspace.getGenerator().generateBase();
            String initialBaseGenerationError = initialBaseGenerationSuccess ? null : "Generator base generation failed";

            stage = "setup completion marker";
            updateStatus(true, false, workspaceFolder, previousGenerator, generatorName, stage, null, null);
            WorkspaceGeneratorSetup.completeSetup(workspace.getGenerator());

            stage = "code regeneration";
            updateStatus(true, false, workspaceFolder, previousGenerator, generatorName, stage, null, null);
            Map<String, Object> regeneration = BridgeWorkspaceMaintenance.regenerateCode(mcreator);

            stage = "broken reference scan";
            updateStatus(true, false, workspaceFolder, previousGenerator, generatorName, stage, null, null);
            Map<ModElement, Set<String>> brokenReferences = ReferencesFinder.searchBrokenReferences(workspace);
            List<String> brokenReferenceElements = brokenReferences.keySet().stream().map(ModElement::getName)
                    .sorted().toList();

            boolean regenerationSuccess = Boolean.TRUE.equals(regeneration.get("success"));
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", regenerationSuccess);
            result.put("finished", true);
            result.put("switched", true);
            result.put("alreadyInPlace", false);
            result.put("previousGenerator", previousGenerator);
            result.put("generator", generatorName);
            result.put("setupCompleted", true);
            result.put("initialBaseGenerationError", initialBaseGenerationError);
            result.put("preservedAccessTransformerLines", preservedAccessTransformerLines);
            result.put("removedJavaModels", removedJavaModels);
            result.put("brokenReferenceCount", brokenReferences.size());
            result.put("brokenReferenceElements", brokenReferenceElements);
            result.put("regeneration", regeneration);
            result.put("historyCheckpoint", "generator_switch_cleanup");
            return result;
        } catch (Exception e) {
            return failureResult(workspaceFolder, previousGenerator, generatorName, stage, e);
        }
    }

    private static String readCustomAccessTransformerUserCode(Workspace workspace) throws IOException {
        java.io.File accessTransformer = accessTransformerFile(workspace);
        if (!accessTransformer.isFile())
            return null;
        return UserCodeProcessor.getUserCodeBlocks(Files.readString(accessTransformer.toPath(), StandardCharsets.UTF_8), "#")
                .get("custom ATs");
    }

    private static int restoreCustomAccessTransformerUserCode(Workspace workspace,
            GeneratorConfiguration targetConfiguration, String customUserCode) throws IOException {
        if (customUserCode == null || customUserCode.isBlank() || targetConfiguration.getGeneratorFlavor()
                .getBaseLanguage() != GeneratorFlavor.BaseLanguage.JAVA)
            return 0;

        java.io.File accessTransformer = accessTransformerFile(workspace);
        Files.createDirectories(accessTransformer.toPath().getParent());
        String existingContent = accessTransformer.isFile() ?
                Files.readString(accessTransformer.toPath(), StandardCharsets.UTF_8) : "";
        String mergedContent = mergeCustomAccessTransformerUserCode(existingContent, customUserCode);
        if (!mergedContent.equals(existingContent))
            Files.writeString(accessTransformer.toPath(), mergedContent, StandardCharsets.UTF_8);
        return (int) customUserCode.lines().filter(line -> !line.isBlank()).count();
    }

    static String mergeCustomAccessTransformerUserCode(String existingContent, String customUserCode) {
        String startMarker = "# Start of user code block custom ATs";
        String endMarker = "# End of user code block custom ATs";
        List<String> customLines = customUserCode.lines().toList();
        List<String> lines = new ArrayList<>();
        if (existingContent != null && !existingContent.isEmpty())
            existingContent.lines().forEach(lines::add);

        int startIndex = -1;
        int endIndex = -1;
        for (int i = 0; i < lines.size(); i++) {
            String trimmed = lines.get(i).trim();
            if (startMarker.equals(trimmed))
                startIndex = i;
            if (endMarker.equals(trimmed) && startIndex >= 0) {
                endIndex = i;
                break;
            }
        }

        List<String> output = new ArrayList<>();
        if (startIndex >= 0 && endIndex > startIndex) {
            output.addAll(lines.subList(0, startIndex + 1));
            output.addAll(customLines);
            output.addAll(lines.subList(endIndex, lines.size()));
        } else {
            output.addAll(lines);
            if (!output.isEmpty() && !output.get(output.size() - 1).isBlank())
                output.add("");
            output.add(startMarker);
            output.addAll(customLines);
            output.add(endMarker);
        }
        return String.join("\n", output) + "\n";
    }

    private static java.io.File accessTransformerFile(Workspace workspace) {
        return new java.io.File(new java.io.File(workspace.getWorkspaceFolder(), "src/main/resources/META-INF"),
                "accesstransformer.cfg");
    }

    private static void runGradleSync(Workspace workspace, GeneratorConfiguration targetConfiguration) {
        ProjectConnection connection = GradleUtils.getGradleProjectConnection(workspace);
        String syncTask = targetConfiguration.getGradleTaskFor("sync_task");
        BuildActionExecuter<Void> launcher = syncTask == null ?
                GradleUtils.getGradleSyncLauncher(targetConfiguration, connection) :
                GradleUtils.getGradleSyncLauncher(targetConfiguration, connection, syncTask);
        launcher.run();
    }

    private static Map<String, Object> pendingResult(String workspaceFolder, String previousGenerator,
            String generatorName, boolean waitTimedOut) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("finished", false);
        result.put("running", true);
        result.put("switched", true);
        result.put("previousGenerator", previousGenerator);
        result.put("generator", generatorName);
        result.put("workspaceFolder", workspaceFolder);
        result.put("message", waitTimedOut ?
                "Generator switch is still running in the background after " + WAIT_TIMEOUT_SECONDS
                        + " seconds. Poll mcpext_generator_switch_status until finished is true." :
                "Generator switch is running in the background. Poll mcpext_generator_switch_status until finished is true.");
        return result;
    }

    private static Map<String, Object> failureResult(String workspaceFolder, String previousGenerator,
            String generatorName, String stage, Exception e) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", false);
        result.put("finished", true);
        result.put("switched", true);
        result.put("previousGenerator", previousGenerator);
        result.put("generator", generatorName);
        result.put("workspaceFolder", workspaceFolder);
        result.put("failedStage", stage);
        result.put("error", e.getMessage());
        result.put("recovery", "Inspect the workspace and use the local history checkpoint made before generator_switch_cleanup if restoration is needed.");
        return result;
    }

    private static void updateStatus(boolean running, boolean finished, String workspaceFolder, String previousGenerator,
            String generatorName, String stage, Map<String, Object> result, String error) {
        synchronized (STATUS_LOCK) {
            LAST_STATUS.clear();
            LAST_STATUS.put("running", running);
            LAST_STATUS.put("finished", finished);
            LAST_STATUS.put("workspaceFolder", workspaceFolder);
            LAST_STATUS.put("previousGenerator", previousGenerator);
            LAST_STATUS.put("generator", generatorName);
            LAST_STATUS.put("stage", stage);
            LAST_STATUS.put("result", result);
            LAST_STATUS.put("error", error);
        }
    }

    private static void resetStatus() {
        synchronized (STATUS_LOCK) {
            LAST_STATUS.clear();
            LAST_STATUS.put("running", false);
            LAST_STATUS.put("finished", false);
            LAST_STATUS.put("message", "No generator switch has run in this MCreator session");
        }
    }

    private static void validateTargetSoundRegistrationNames(Workspace workspace, GeneratorConfiguration targetConfiguration) {
        if (!targetEmitsSoundJavaNames(targetConfiguration))
            return;

        Map<String, List<String>> soundsByJavaName = new LinkedHashMap<>();
        for (SoundElement sound : workspace.getSoundElements())
            soundsByJavaName.computeIfAbsent(sound.getJavaName(), key -> new ArrayList<>()).add(sound.getName());

        List<String> collisions = new ArrayList<>();
        soundsByJavaName.forEach((javaName, soundNames) -> {
            if (soundNames.size() > 1)
                collisions.add(String.join(" + ", soundNames) + " map to " + javaName);
        });
        if (!collisions.isEmpty())
            throw new IllegalArgumentException("Target Java generator cannot represent sound events with colliding "
                    + "registration names: " + String.join("; ", collisions)
                    + ". Remove or rename one sound event before switching generators");
    }

    private static boolean targetEmitsSoundJavaNames(GeneratorConfiguration targetConfiguration) {
        if (targetConfiguration.getGeneratorFlavor().getBaseLanguage() != GeneratorFlavor.BaseLanguage.JAVA)
            return false;

        for (Object baseTemplate : targetConfiguration.getBaseTemplates()) {
            if (!(baseTemplate instanceof Map<?, ?> templateDefinition))
                continue;
            if (!(templateDefinition.get("template") instanceof String template)
                    || !(templateDefinition.get("name") instanceof String outputName)
                    || !outputName.endsWith(".java"))
                continue;

            String content = readGeneratorTemplate(targetConfiguration, template);
            if (content == null) {
                if (template.toLowerCase(Locale.ENGLISH).contains("sound"))
                    return true;
                continue;
            }
            String normalizedContent = content.toLowerCase(Locale.ENGLISH);
            if (normalizedContent.contains("sounds") && normalizedContent.contains("javaname"))
                return true;
        }
        return false;
    }

    private static String readGeneratorTemplate(GeneratorConfiguration targetConfiguration, String template) {
        for (String path : targetConfiguration.getGeneratorPaths("templates/" + template)) {
            try (InputStream stream = PluginLoader.INSTANCE.getResourceAsStream(path)) {
                if (stream != null)
                    return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException ignored) {
            }
        }
        return null;
    }

    private static List<String> findRemovedJavaModels(Workspace workspace, GeneratorConfiguration targetConfiguration) {
        if (!targetConfiguration.getGeneratorStats().hasBaseCoverage("model_java"))
            return List.of();
        GeneratorConfiguration currentConfiguration = workspace.getGeneratorConfiguration();
        if (currentConfiguration == null)
            return List.of();
        List<Model> oldModels = Model.getJavaModels(workspace, currentConfiguration.getCompatibleJavaModelKeys());
        List<Model> newModels = Model.getJavaModels(workspace, targetConfiguration.getCompatibleJavaModelKeys());
        return ListDiff.getListDiff(oldModels, newModels).removed().stream().map(Model::getReadableName).sorted().toList();
    }

    private static String formatMissingDefinitions(Map<String, Collection<String>> missingDefinitions) {
        List<String> parts = new ArrayList<>();
        missingDefinitions.forEach((category, values) -> parts.add(category + ": " + String.join(", ", values)));
        return String.join("; ", parts);
    }
}
