package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.blockly.BlocklyCompileNote;
import net.mcreator.ui.blockly.BlocklyEditorType;
import net.mcreator.blockly.data.BlocklyLoader;
import net.mcreator.blockly.data.ToolboxBlock;
import net.mcreator.blockly.data.Dependency;
import net.mcreator.blockly.java.BlocklyToProcedure;
import net.mcreator.element.GeneratableElement;
import net.mcreator.element.ModElementType;
import net.mcreator.element.types.Command;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.RegistryNameFixer;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

final class BridgeCommand {

    private static final int MAX_COMMAND_LENGTH = 512;
    private static final Pattern COMMAND_LITERAL = Pattern.compile("[a-z0-9_]+");
    private static final Pattern BLOCK_TYPE = Pattern.compile("<(?:block|shadow)\\b[^>]*\\btype=\"([^\"]+)\"");
    private static final Set<String> TYPES = Set.of("STANDARD", "CLIENTSIDE", "SINGLEPLAYER_ONLY", "MULTIPLAYER_ONLY");
    private static final String COMMAND_DEPENDENCIES = "x:number/y:number/z:number/world:world/entity:entity/arguments:cmdcontext";

    private BridgeCommand() {
    }

    static Map<String, Object> createCommand(MCreator mcreator, CreateCommandTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.COMMAND))
            throw new IllegalArgumentException("The active generator does not support command elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.COMMAND);
        Preflight preflight = preflight(mcreator, input, elementName);
        ProcedurePlan procedurePlan = preflight.actionCommand() == null ? null : prepareActionProcedure(mcreator, preflight);

        ModElement modElement = new ModElement(workspace, elementName, ModElementType.COMMAND);
        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        List<GeneratorFile> procedurePreviewFiles = new ArrayList<>();
        List<GeneratorFile> commandPreviewFiles = new ArrayList<>();
        try {
            if (procedurePlan != null) {
                BridgeElementCreation.storeNewElement(mcreator, procedurePlan.modElement(), procedurePlan.procedure(),
                        procedurePlan.extra(), createdElements);
                procedurePreviewFiles.addAll(procedurePlan.previewFiles());
            }

            Command command = buildCommand(modElement, preflight);
            commandPreviewFiles = previewGeneratedOutputs(mcreator, command);
            validateExpectedOutputs(command, commandPreviewFiles);

            Map<String, Object> extra = new LinkedHashMap<>();
            extra.put("commandName", command.commandName);
            extra.put("type", command.type);
            extra.put("permissionLevel", command.permissionLevel);
            extra.put("procedure", preflight.procedureReferenceName());
            extra.put("generatedOutputs", workspaceRelativePaths(workspace, commandPreviewFiles));
            Map<String, Object> creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, command,
                    extra, createdElements);

            verifyGeneratedOutputs("command action procedure", procedurePreviewFiles);
            verifyGeneratedOutputs("command", commandPreviewFiles);
            verifyCommandSemantics(commandPreviewFiles, command, preflight.procedureReferenceName());

            Map<String, Object> result = new LinkedHashMap<>(creationResult);
            result.put("atomicRollback", true);
            if (procedurePlan != null) {
                Map<String, Object> procedure = new LinkedHashMap<>();
                procedure.put("elementName", procedurePlan.modElement().getName());
                procedure.put("actionCommand", procedurePlan.command());
                procedure.put("dependencies", procedurePlan.dependencies());
                result.put("generatedActionProcedure", procedure);
            }
            return result;
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            if (e instanceof IllegalArgumentException || e instanceof IllegalStateException)
                throw new IllegalStateException("Command creation failed; rolled back " + rolledBack
                        + " created element(s): " + e.getMessage(), e);
            throw e;
        }
    }

    private record Preflight(String commandName, String type, String permissionLevel,
            @Nullable String existingProcedure, @Nullable String actionCommand, @Nullable String procedureName,
            String procedureReferenceName) {
    }

    private record ProcedurePlan(ModElement modElement, net.mcreator.element.types.Procedure procedure,
            List<GeneratorFile> previewFiles, Map<String, Object> extra, String command, List<String> dependencies) {
    }

    private static Preflight preflight(MCreator mcreator, CreateCommandTool.Args input, String elementName) {
        Workspace workspace = mcreator.getWorkspace();
        String commandName = input.commandName == null || input.commandName.isBlank()
                ? RegistryNameFixer.fromCamelCase(elementName) : input.commandName.trim();
        validateCommandName(workspace, commandName);
        String type = validateType(input.type);
        String permissionLevel = validatePermissionLevel(input.permissionLevel);

        boolean existingSupplied = input.procedure != null && !input.procedure.isBlank();
        boolean actionSupplied = input.actionCommand != null && !input.actionCommand.isBlank();
        if (existingSupplied && actionSupplied)
            throw new IllegalArgumentException("actionCommand cannot be combined with procedure; choose an internally generated command procedure or an existing procedure");
        if (!existingSupplied && !actionSupplied)
            throw new IllegalArgumentException("Either procedure or actionCommand is required so the generated command has observable behavior");
        if (!actionSupplied && input.procedureName != null && !input.procedureName.isBlank())
            throw new IllegalArgumentException("procedureName is ignored unless actionCommand is set");

        if (actionSupplied && "CLIENTSIDE".equals(type))
            throw new IllegalArgumentException("actionCommand cannot be used with CLIENTSIDE commands because generated execute-command procedures run only on the server; use procedure for client-safe behavior");
        String actionCommand = actionSupplied ? validateServerCommand(input.actionCommand, "actionCommand") : null;
        String procedureName = actionSupplied
                ? generatedProcedureName(mcreator, input.procedureName, elementName + "Action")
                : null;
        if (procedureName != null && procedureName.equalsIgnoreCase(elementName))
            throw new IllegalArgumentException("Command and generated procedure element names must be distinct: " + procedureName);

        String existingProcedure = existingSupplied
                ? validateExistingProcedure(workspace, input.procedure, type) : null;
        return new Preflight(commandName, type, permissionLevel, existingProcedure, actionCommand, procedureName,
                existingProcedure != null ? existingProcedure : procedureName);
    }

    private static void validateCommandName(Workspace workspace, String commandName) {
        if (commandName.isEmpty() || commandName.length() > 64 || !COMMAND_LITERAL.matcher(commandName).matches())
            throw new IllegalArgumentException("commandName must be 1-64 lowercase letters, digits, or underscores");
        for (ModElement existing : workspace.getModElementsByType(ModElementType.COMMAND)) {
            GeneratableElement generatableElement = existing.getGeneratableElement();
            if (generatableElement instanceof Command existingCommand && commandName.equalsIgnoreCase(existingCommand.commandName))
                throw new IllegalArgumentException("Command literal is already used by element " + existing.getName()
                        + ": " + commandName);
        }
    }

    private static String validateType(@Nullable String input) {
        if (input == null || input.isBlank())
            return "STANDARD";
        String normalized = input.trim().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(normalized))
            throw new IllegalArgumentException("type must be one of " + TYPES + "; got: " + input);
        return normalized;
    }

    private static String validatePermissionLevel(@Nullable String input) {
        if (input == null || input.isBlank())
            return "4";
        String normalized = input.trim();
        if ("No requirement".equalsIgnoreCase(normalized))
            return "No requirement";
        if (normalized.matches("[1-4]"))
            return normalized;
        throw new IllegalArgumentException("permissionLevel must be 'No requirement' or a numeric level 1 through 4; got: "
                + input);
    }

    private static String validateServerCommand(String command, String field) {
        String trimmed = command.trim();
        if (trimmed.isEmpty())
            throw new IllegalArgumentException(field + " must not be blank");
        if (trimmed.startsWith("/"))
            throw new IllegalArgumentException(field + " must omit the leading '/'; enter the server command without a command prefix");
        if (trimmed.length() > MAX_COMMAND_LENGTH)
            throw new IllegalArgumentException(field + " must not exceed " + MAX_COMMAND_LENGTH + " characters");
        for (int i = 0; i < trimmed.length(); i++) {
            if (Character.isISOControl(trimmed.charAt(i)))
                throw new IllegalArgumentException(field + " must be a single server command without control characters or newlines");
        }
        return trimmed;
    }

    private static String generatedProcedureName(MCreator mcreator, @Nullable String input, String defaultName) {
        String requested = input == null || input.isBlank() ? defaultName : input.trim();
        String elementName = BridgeElementCreation.prepareNewElement(mcreator, requested, ModElementType.PROCEDURE);
        if (mcreator.getWorkspace().getModElementByName(elementName) != null)
            throw new IllegalArgumentException("procedureName resolves to an existing mod element: " + elementName);
        return elementName;
    }

    private static String validateExistingProcedure(Workspace workspace, String raw, String commandType) {
        String name = stripCustomPrefix(raw.trim());
        ModElement procedureElement = workspace.getModElementByName(name);
        if (procedureElement == null)
            throw new IllegalArgumentException("procedure references missing procedure element: " + name);
        if (procedureElement.getType() != ModElementType.PROCEDURE)
            throw new IllegalArgumentException("procedure does not reference a procedure element: " + name);
        BridgeProcedureAutomation.ProcedureAnalysis analysis = BridgeProcedureAutomation.analyzeExistingProcedure(workspace,
                procedureElement);
        if (!"none".equals(analysis.returnType()))
            throw new IllegalArgumentException("procedure must reference a non-returning procedure element, but " + name
                    + " returns " + analysis.returnType());
        Set<Dependency> provided = new HashSet<>(List.of(Dependency.fromString(COMMAND_DEPENDENCIES)));
        List<String> missing = new ArrayList<>();
        for (String dependencyDescription : analysis.dependencies()) {
            int separator = dependencyDescription.indexOf(':');
            Dependency dependency = separator >= 0
                    ? new Dependency(dependencyDescription.substring(0, separator), dependencyDescription.substring(separator + 1))
                    : new Dependency(dependencyDescription, "");
            if (!provided.contains(dependency))
                missing.add(dependency.name());
        }
        if (!missing.isEmpty())
            throw new IllegalArgumentException("procedure " + name + " requires unavailable command dependencies: "
                    + String.join(", ", missing));
        if ("CLIENTSIDE".equals(commandType)) {
            List<String> serverOnlyBlocks = serverOnlyProcedureBlocks(workspace, procedureElement);
            if (!serverOnlyBlocks.isEmpty())
                throw new IllegalArgumentException("procedure " + name
                        + " cannot be used with CLIENTSIDE commands because it contains server-side procedure blocks: "
                        + String.join(", ", serverOnlyBlocks));
        }
        return procedureElement.getName();
    }

    private static List<String> serverOnlyProcedureBlocks(Workspace workspace, ModElement procedureElement) {
        if (!(procedureElement.getGeneratableElement() instanceof net.mcreator.element.types.Procedure procedure)
                || procedure.procedurexml == null)
            return List.of();
        Map<String, ToolboxBlock> blocks = BlocklyLoader.INSTANCE.getBlockLoader(BlocklyEditorType.PROCEDURE)
                .getDefinedBlocks();
        List<String> result = new ArrayList<>();
        Matcher matcher = BLOCK_TYPE.matcher(procedure.procedurexml);
        while (matcher.find()) {
            String type = matcher.group(1);
            ToolboxBlock block = blocks.get(type);
            if (block != null && hasServerImage(block.getBlocklyJSON()) && !result.contains(type))
                result.add(type);
        }
        return result;
    }

    private static boolean hasServerImage(JsonElement element) {
        if (element == null)
            return false;
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (object.has("type") && "field_image".equals(object.get("type").getAsString()) && object.has("src")
                    && object.get("src").getAsString().contains("server.png"))
                return true;
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                if (hasServerImage(entry.getValue()))
                    return true;
            }
        } else if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                if (hasServerImage(child))
                    return true;
            }
        }
        return false;
    }

    private static String buildEntityAwareCommandXml(String actionCommand) {
        String firstCommand = textJoin(
                xmlText("execute as "), entityUuid(), xmlText(" rotated as @s run "), xmlText(actionCommand));
        String fallbackCommand = textJoin(
                xmlText("execute unless entity "), entityUuid(), xmlText(" run "), xmlText(actionCommand));
        String entityAction = executeCommandBlock(firstCommand, "");
        String action = executeCommandBlock(fallbackCommand, entityAction);
        return "<xml xmlns=\"https://developers.google.com/blockly/xml\"><block type=\"event_trigger\" deletable=\"false\" x=\"40\" y=\"40\"><field name=\"trigger\">no_ext_trigger</field><next>"
                + action + "</next></block></xml>";
    }

    private static String executeCommandBlock(String command, String next) {
        return "<block type=\"execute_command\"><value name=\"command\">" + command + "</value>"
                + "<value name=\"x\"><block type=\"coord_x\"></block></value>"
                + "<value name=\"y\"><block type=\"coord_y\"></block></value>"
                + "<value name=\"z\"><block type=\"coord_z\"></block></value>"
                + (next.isEmpty() ? "" : "<next>" + next + "</next>") + "</block>";
    }

    private static String textJoin(String... parts) {
        StringBuilder result = new StringBuilder("<block type=\"text_join\"><mutation items=\"" + parts.length + "\"></mutation>");
        for (int i = 0; i < parts.length; i++)
            result.append("<value name=\"ADD").append(i).append("\">").append(parts[i]).append("</value>");
        return result.append("</block>").toString();
    }

    private static String xmlText(String value) {
        return "<block type=\"text\"><field name=\"TEXT\">" + escapeXml(value) + "</field></block>";
    }

    private static String entityUuid() {
        return "<block type=\"entity_get_uuid\"><value name=\"entity\"><block type=\"entity_from_deps\"></block></value></block>";
    }

    private static ProcedurePlan prepareActionProcedure(MCreator mcreator, Preflight preflight) {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.PROCEDURE))
            throw new IllegalArgumentException("Command action procedures require a generator that supports procedure elements");
        ModElement modElement = new ModElement(workspace, preflight.procedureName(), ModElementType.PROCEDURE);
        net.mcreator.element.types.Procedure procedure = new net.mcreator.element.types.Procedure(modElement);
        procedure.procedurexml = buildEntityAwareCommandXml(preflight.actionCommand());
        procedure.skipDependencyNullCheck = false;

        BlocklyToProcedure blocklyToProcedure;
        try {
            blocklyToProcedure = procedure.getBlocklyToProcedure(new HashMap<>());
        } catch (Exception e) {
            throw new IllegalArgumentException("actionCommand procedure could not be compiled by the active generator: "
                    + e.getMessage(), e);
        }
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        for (BlocklyCompileNote note : blocklyToProcedure.getCompileNotes()) {
            if (note.type() == BlocklyCompileNote.Type.ERROR)
                errors.add(note.message());
            else
                warnings.add(note.type() + ": " + note.message());
        }
        if (!errors.isEmpty())
            throw new IllegalArgumentException("actionCommand procedure has Blockly compile errors: " + String.join("; ", errors));
        List<String> dependencies = new ArrayList<>();
        for (Dependency dependency : blocklyToProcedure.getDependencies())
            dependencies.add(dependency.name() + ":" + dependency.type());
        Set<Dependency> provided = new HashSet<>(List.of(Dependency.fromString(COMMAND_DEPENDENCIES)));
        List<String> missing = new ArrayList<>();
        for (Dependency dependency : blocklyToProcedure.getDependencies()) {
            if (!provided.contains(dependency))
                missing.add(dependency.name());
        }
        if (!missing.isEmpty())
            throw new IllegalArgumentException("actionCommand procedure requires unavailable command dependencies: "
                    + String.join(", ", missing));

        List<GeneratorFile> previewFiles = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, procedure,
                "command action procedure");
        validateProcedureOutput(modElement, previewFiles);
        BridgeElementCreation.rejectExistingGeneratedOutputs(workspace, previewFiles, "command action procedure");
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("procedureReturnType", blocklyToProcedure.getReturnType() == null ? "none"
                : blocklyToProcedure.getReturnType().getName().toLowerCase(Locale.ENGLISH));
        extra.put("procedureDependencies", dependencies);
        if (!warnings.isEmpty())
            extra.put("procedureWarnings", warnings);
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, previewFiles));
        return new ProcedurePlan(modElement, procedure, previewFiles, extra, preflight.actionCommand(), dependencies);
    }

    private static void validateProcedureOutput(ModElement modElement, List<GeneratorFile> previewFiles) {
        if (previewFiles.size() != 1)
            throw new IllegalArgumentException("The active generator does not emit exactly one canonical procedure output");
        String expected = modElement.getName() + "Procedure.java";
        if (!expected.equals(previewFiles.get(0).getFile().getName()))
            throw new IllegalArgumentException("The active generator emits an unexpected command action procedure output: "
                    + previewFiles.get(0).getFile().getPath());
    }

    private static Command buildCommand(ModElement modElement, Preflight preflight) {
        Command command = new Command(modElement);
        command.commandName = preflight.commandName();
        command.type = preflight.type();
        command.permissionLevel = preflight.permissionLevel();
        command.argsxml = "<xml xmlns=\"https://developers.google.com/blockly/xml\"><block type=\"args_start\" deletable=\"false\" x=\"40\" y=\"40\"><next><block type=\"call_procedure\"><field name=\"procedure\">"
                + escapeXml(preflight.procedureReferenceName()) + "</field></block></next></block></xml>";
        return command;
    }

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, Command command) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, command, "command");
        if (files.isEmpty())
            throw new IllegalArgumentException("The active generator emits no output for command elements");
        BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), files, "command");
        return files;
    }

    private static void validateExpectedOutputs(Command command, List<GeneratorFile> previewFiles) {
        if (previewFiles.size() != 1)
            throw new IllegalArgumentException("The active generator does not emit exactly one canonical command output");
        File output = previewFiles.get(0).getFile();
        String expected = command.getModElement().getName() + "Command.java";
        if (!expected.equals(output.getName()) || !output.getPath().replace(File.separatorChar, '/').contains("/command/"))
            throw new IllegalArgumentException("The active generator emits an unexpected command output: " + output.getPath());
    }

    private static void verifyGeneratedOutputs(String description, List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Canonical " + description + " generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Canonical " + description
                        + " generated-output verification failed; generated content differs from canonical generation preview: "
                        + target.getAbsolutePath());
        }
    }

    private static boolean generatedContentsEqual(GeneratorFile file, String actual) {
        String expected = file.contents();
        if (expected.equals(actual))
            return true;
        if (file.writer() == GeneratorFile.Writer.JAVA)
            return javaTokenStream(stripOrganizedImports(expected)).equals(javaTokenStream(stripOrganizedImports(actual)));
        try {
            return JsonParser.parseString(expected).equals(JsonParser.parseString(actual));
        } catch (Exception e) {
            return false;
        }
    }

    private static String stripOrganizedImports(String source) {
        return source.replaceAll("(?m)^\\s*import\\s+[^;]+;\\s*\\R?", "");
    }

    private static List<String> javaTokenStream(String source) {
        List<String> tokens = new ArrayList<>();
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*|\\d+|\\S")
                .matcher(source);
        while (matcher.find())
            tokens.add(matcher.group());
        return tokens;
    }

    private static void verifyCommandSemantics(List<GeneratorFile> previewFiles, Command command,
            String procedureName) throws IOException {
        String source = Files.readString(previewFiles.get(0).getFile().toPath());
        if (!source.contains("Commands.literal(\"" + command.commandName + "\")"))
            throw new IllegalStateException("Command generated-output verification failed; missing literal registration for "
                    + command.commandName);
        if (!source.contains(".executes(arguments ->"))
            throw new IllegalStateException("Command generated-output verification failed; missing executable command action");
        if (!source.contains(procedureName + "Procedure.execute("))
            throw new IllegalStateException("Command generated-output verification failed; missing procedure invocation for "
                    + procedureName);
        if ("CLIENTSIDE".equals(command.type) && !source.contains("RegisterClientCommandsEvent"))
            throw new IllegalStateException("Command generated-output verification failed; missing client command registration event");
        if (!"CLIENTSIDE".equals(command.type) && !source.contains("RegisterCommandsEvent"))
            throw new IllegalStateException("Command generated-output verification failed; missing server command registration event");
    }

    private static String stripCustomPrefix(String value) {
        return value.startsWith(NameMapper.MCREATOR_PREFIX) ? value.substring(NameMapper.MCREATOR_PREFIX.length()) : value;
    }

    private static String escapeXml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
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
