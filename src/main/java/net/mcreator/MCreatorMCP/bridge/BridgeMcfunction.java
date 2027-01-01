package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.GeneratableElement;
import net.mcreator.element.ModElementType;
import net.mcreator.element.types.Function;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.minecraft.RegistryNameFixer;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Canonical schema-driven mcfunction creation helper exposed through MCreator's built-in MCP.
 */
final class BridgeMcfunction {

    private BridgeMcfunction() {
    }

    static Map<String, Object> createMcfunction(MCreator mcreator, CreateMcfunctionTool.Args input) throws Exception {
        return createMcfunction(mcreator, input, null);
    }

    static Map<String, Object> createMcfunction(MCreator mcreator, CreateMcfunctionTool.Args input,
            @Nullable List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FUNCTION))
            throw new IllegalArgumentException("The active generator does not support function elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FUNCTION);
        String functionName = validateFunctionName(input.functionName, elementName);
        String code = validateCommands(input.commands);

        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FUNCTION);
        Function function = new Function(modElement);
        function.name = functionName;
        function.namespace = "mod";
        function.code = code;

        validateFunctionResourceAvailable(workspace, functionName);
        List<GeneratorFile> previewFiles = dryRunFunctionGeneration(mcreator, function);
        boolean bedrockOutput = validateFunctionOutput(workspace, modElement, function, previewFiles);
        ensureOutputTargetsAvailable(previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("functionName", functionName);
        extra.put("resourceLocation", bedrockOutput ? functionName : function.getResourceLocation());
        extra.put("commandCount", input.commands.size());
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, previewFiles));

        Map<String, Object> result = BridgeElementCreation.storeNewElement(mcreator, modElement, function, extra,
                createdElements);
        try {
            verifyGeneratedOutputs(previewFiles);
            return result;
        } catch (Exception e) {
            BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, modElement, e);
            throw e;
        }
    }

    private static String validateFunctionName(@Nullable String input, String elementName) {
        String value = input == null || input.isBlank() ? RegistryNameFixer.fromCamelCase(elementName) : input.trim();
        if (value.endsWith(".mcfunction"))
            throw new IllegalArgumentException("functionName must not include the .mcfunction extension");
        if (value.isEmpty() || value.length() > 128 || !value.matches("[a-z0-9_./-]+"))
            throw new IllegalArgumentException(
                    "functionName must be a lowercase resource path containing only letters, digits, '_', '/', '.', or '-'");
        if (value.startsWith("/") || value.endsWith("/") || value.contains("//"))
            throw new IllegalArgumentException("functionName must not start or end with '/' or contain empty path segments");
        for (String segment : value.split("/")) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment))
                throw new IllegalArgumentException("functionName contains an invalid or unsafe path segment: " + value);
        }
        return value;
    }

    private static String validateCommands(@Nullable List<String> commands) {
        if (commands == null || commands.isEmpty())
            throw new IllegalArgumentException("commands must contain at least one command line");
        boolean executableCommand = false;
        for (int i = 0; i < commands.size(); i++) {
            String line = commands.get(i);
            if (line == null)
                throw new IllegalArgumentException("commands[" + i + "] must not be null");
            if (line.indexOf('\r') >= 0 || line.indexOf('\n') >= 0)
                throw new IllegalArgumentException("commands[" + i + "] must be a single command line without embedded newlines");
            if (line.trim().startsWith("/"))
                throw new IllegalArgumentException("commands[" + i + "] must not start with '/'; omit the command prefix");
            for (int c = 0; c < line.length(); c++) {
                char ch = line.charAt(c);
                if (ch < 32 && ch != '\t')
                    throw new IllegalArgumentException("commands[" + i + "] contains an unsupported control character");
            }
            String trimmed = line.trim();
            if (!trimmed.isEmpty() && !trimmed.startsWith("#"))
                executableCommand = true;
        }
        if (!executableCommand)
            throw new IllegalArgumentException("commands must contain at least one executable non-comment command line");
        return String.join("\n", commands);
    }

    private static void validateFunctionResourceAvailable(Workspace workspace, String functionName) {
        String modId = workspace.getWorkspaceSettings().getModID();
        for (ModElement existing : workspace.getModElementsByType(ModElementType.FUNCTION)) {
            GeneratableElement generatableElement = existing.getGeneratableElement();
            if (!(generatableElement instanceof Function existingFunction) || existingFunction.name == null)
                continue;
            if (existingFunction.getName().equalsIgnoreCase(functionName)
                    && existingFunction.getNamespace().equalsIgnoreCase(modId)) {
                throw new IllegalArgumentException("Resource location '" + modId + ":" + functionName
                        + "' is already used by element " + existing.getName());
            }
        }
    }

    private static List<GeneratorFile> dryRunFunctionGeneration(MCreator mcreator, Function function) {
        try {
            List<GeneratorFile> files = mcreator.getGenerator().generateElement(function, true, false);
            if (files.isEmpty())
                throw new IllegalArgumentException("The active generator emits no output for function elements");
            return files;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Function failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static boolean validateFunctionOutput(Workspace workspace, ModElement modElement, Function function,
            List<GeneratorFile> previewFiles) {
        if (previewFiles.size() != 1)
            throw new IllegalArgumentException("The active generator does not emit exactly one canonical .mcfunction output");
        GeneratorFile output = previewFiles.get(0);
        File target = output.getFile();
        if (!target.getName().endsWith(".mcfunction"))
            throw new IllegalArgumentException("The active generator does not emit a .mcfunction output for function elements");
        if (!function.code.equals(output.contents()))
            throw new IllegalArgumentException("Generated .mcfunction content differs from canonical Function element input");

        String normalizedPath = target.getPath().replace(File.separatorChar, '/').toLowerCase(Locale.ENGLISH);
        String functionPath = function.getName() + ".mcfunction";
        String javaSuffix = "/data/" + workspace.getWorkspaceSettings().getModID().toLowerCase(Locale.ENGLISH)
                + "/function/" + functionPath;
        String bedrockSuffix = "/functions/" + functionPath;
        boolean javaOutput = normalizedPath.endsWith(javaSuffix);
        boolean bedrockOutput = normalizedPath.endsWith(bedrockSuffix);
        if (!javaOutput && !bedrockOutput) {
            throw new IllegalArgumentException("Generated .mcfunction output path is not the expected canonical function path for element "
                    + modElement.getName() + ": " + target.getPath());
        }
        return bedrockOutput && !javaOutput;
    }

    private static void ensureOutputTargetsAvailable(List<GeneratorFile> previewFiles) {
        for (GeneratorFile file : previewFiles) {
            if (file.getFile().exists())
                throw new IllegalArgumentException("Generated function output already exists and would be overwritten: "
                        + file.getFile().getAbsolutePath());
        }
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Generated function output was not written: " + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!file.contents().equals(actual))
                throw new IllegalStateException("Generated function output differs from canonical generation preview: "
                        + target.getAbsolutePath());
        }
    }

    private static List<String> workspaceRelativePaths(Workspace workspace, List<GeneratorFile> files) {
        List<String> result = new ArrayList<>();
        String workspaceRoot = workspace.getWorkspaceFolder().toPath().toAbsolutePath().normalize().toString();
        for (GeneratorFile file : files) {
            String path = file.getFile().toPath().toAbsolutePath().normalize().toString();
            if (path.startsWith(workspaceRoot + File.separator))
                result.add(path.substring(workspaceRoot.length() + 1).replace(File.separatorChar, '/'));
            else
                result.add(path.replace(File.separatorChar, '/'));
        }
        return result;
    }
}
