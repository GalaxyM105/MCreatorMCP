package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.blockly.BlocklyCompileNote;
import net.mcreator.blockly.data.Dependency;
import net.mcreator.blockly.java.BlocklyToProcedure;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.KeyButton;
import net.mcreator.element.parts.procedure.Procedure;
import net.mcreator.element.types.KeyBinding;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorUtils;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.ui.MCreator;
import net.mcreator.util.StringUtils;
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

final class BridgeKeybind {

    private static final int MAX_COMMAND_LENGTH = 512;
    private static final Set<String> BUILT_IN_CATEGORIES = Set.of("movement", "misc", "multiplayer", "gameplay",
            "inventory", "creative", "spectator", "debug");
    private static final Set<String> LEGACY_BUILT_IN_CATEGORIES = Set.of("movement", "misc", "multiplayer", "gameplay",
            "inventory", "creative", "ui");
    private static final Pattern CUSTOM_CATEGORY = Pattern.compile("[a-z0-9_]+");
    private static final String PRESS_DEPENDENCIES = "x:number/y:number/z:number/world:world/entity:entity";
    private static final String RELEASE_DEPENDENCIES = "x:number/y:number/z:number/world:world/entity:entity/pressedms:number";

    private BridgeKeybind() {
    }

    static Map<String, Object> createKeybind(MCreator mcreator, CreateKeybindTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.KEYBIND))
            throw new IllegalArgumentException("The active generator does not support key binding elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.KEYBIND);
        Preflight preflight = preflight(mcreator, input, elementName);
        rejectSharedRegistrationCollisionIfFirstKeybind(mcreator);
        List<ProcedurePlan> procedurePlans = prepareCommandProcedures(mcreator, preflight);

        ModElement modElement = new ModElement(workspace, elementName, ModElementType.KEYBIND);
        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        List<GeneratorFile> procedurePreviewFiles = new ArrayList<>();
        List<GeneratorFile> keybindPreviewFiles = new ArrayList<>();
        try {
            for (ProcedurePlan plan : procedurePlans) {
                BridgeElementCreation.storeNewElement(mcreator, plan.modElement(), plan.procedure(), plan.extra(), createdElements);
                procedurePreviewFiles.addAll(plan.previewFiles());
            }

            KeyBinding keyBinding = buildKeyBinding(workspace, modElement, preflight);
            keybindPreviewFiles = previewGeneratedOutputs(mcreator, keyBinding);
            validateExpectedOutputs(mcreator, modElement, keybindPreviewFiles);

            Map<String, Object> extra = new LinkedHashMap<>();
            extra.put("triggerKey", keyBinding.triggerKey.getUnmappedValue());
            extra.put("keyBindingName", keyBinding.keyBindingName);
            extra.put("category", keyBinding.keyBindingCategoryKey);
            extra.put("generatedOutputs", workspaceRelativePaths(workspace, keybindPreviewFiles));
            Map<String, Object> creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, keyBinding,
                    extra, createdElements);

            verifyGeneratedOutputs("key binding procedure", procedurePreviewFiles);
            verifyGeneratedOutputs("key binding", keybindPreviewFiles);
            verifySharedKeyMappingOutput(mcreator, modElement, keyBinding);
            verifyLocalization(workspace, modElement, keyBinding);

            Map<String, Object> result = new LinkedHashMap<>(creationResult);
            result.put("atomicRollback", true);
            result.put("networkPayloadId", workspace.getWorkspaceSettings().getModID() + ":key_"
                    + modElement.getRegistryName());
            result.put("controlsLocalizationKey", "key." + workspace.getWorkspaceSettings().getModID() + "."
                    + modElement.getRegistryName());
            if (!procedurePlans.isEmpty()) {
                List<Map<String, Object>> procedures = new ArrayList<>();
                for (ProcedurePlan plan : procedurePlans) {
                    Map<String, Object> procedure = new LinkedHashMap<>();
                    procedure.put("elementName", plan.modElement().getName());
                    procedure.put("event", plan.release() ? "onKeyReleased" : "onKeyPressed");
                    procedure.put("command", plan.command());
                    procedure.put("dependencies", plan.dependencies());
                    procedures.add(procedure);
                }
                result.put("generatedCommandProcedures", procedures);
            }
            return result;
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            if (e instanceof IllegalArgumentException || e instanceof IllegalStateException)
                throw new IllegalStateException("Key binding creation failed; rolled back " + rolledBack
                        + " created element(s): " + e.getMessage(), e);
            throw e;
        }
    }

    private record Preflight(String displayName, KeyButton triggerKey, String category,
            @Nullable Procedure existingPressProcedure, @Nullable Procedure existingReleaseProcedure,
            @Nullable String pressCommand, @Nullable String releaseCommand,
            @Nullable String pressProcedureName, @Nullable String releaseProcedureName) {
    }

    private record ProcedurePlan(ModElement modElement, net.mcreator.element.types.Procedure procedure,
            List<GeneratorFile> previewFiles, Map<String, Object> extra, String command, boolean release,
            List<String> dependencies) {
    }

    private static Preflight preflight(MCreator mcreator, CreateKeybindTool.Args input, String elementName) {
        Workspace workspace = mcreator.getWorkspace();
        String displayName = input.keyBindingName == null || input.keyBindingName.isBlank()
                ? StringUtils.machineToReadableName(elementName) : input.keyBindingName.trim();
        if (displayName.isEmpty())
            throw new IllegalArgumentException("keyBindingName must not be blank");
        if (displayName.length() > 256)
            throw new IllegalArgumentException("keyBindingName must be at most 256 characters");
        KeyButton triggerKey = triggerKey(workspace, input.triggerKey);
        String category = category(input.category);

        boolean pressCommandSupplied = input.pressCommand != null && !input.pressCommand.isBlank();
        boolean releaseCommandSupplied = input.releaseCommand != null && !input.releaseCommand.isBlank();
        boolean pressReferenceSupplied = input.onKeyPressed != null && !input.onKeyPressed.isBlank();
        boolean releaseReferenceSupplied = input.onKeyReleased != null && !input.onKeyReleased.isBlank();
        if (pressCommandSupplied && pressReferenceSupplied)
            throw new IllegalArgumentException("pressCommand cannot be combined with onKeyPressed; choose an internally generated command procedure or an existing procedure");
        if (releaseCommandSupplied && releaseReferenceSupplied)
            throw new IllegalArgumentException("releaseCommand cannot be combined with onKeyReleased; choose an internally generated command procedure or an existing procedure");
        if (!pressCommandSupplied && input.pressProcedureName != null && !input.pressProcedureName.isBlank())
            throw new IllegalArgumentException("pressProcedureName is ignored unless pressCommand is set");
        if (!releaseCommandSupplied && input.releaseProcedureName != null && !input.releaseProcedureName.isBlank())
            throw new IllegalArgumentException("releaseProcedureName is ignored unless releaseCommand is set");

        String pressCommand = pressCommandSupplied ? validateCommand(input.pressCommand, "pressCommand") : null;
        String releaseCommand = releaseCommandSupplied ? validateCommand(input.releaseCommand, "releaseCommand") : null;
        String pressProcedureName = pressCommandSupplied
                ? generatedProcedureName(mcreator, input.pressProcedureName, elementName + "Press", "pressProcedureName")
                : null;
        String releaseProcedureName = releaseCommandSupplied
                ? generatedProcedureName(mcreator, input.releaseProcedureName, elementName + "Release", "releaseProcedureName")
                : null;
        validateDistinctNewNames(elementName, pressProcedureName, releaseProcedureName);

        Procedure existingPress = pressReferenceSupplied
                ? existingProcedure(workspace, input.onKeyPressed, "onKeyPressed", PRESS_DEPENDENCIES) : null;
        Procedure existingRelease = releaseReferenceSupplied
                ? existingProcedure(workspace, input.onKeyReleased, "onKeyReleased", RELEASE_DEPENDENCIES) : null;
        return new Preflight(displayName, triggerKey, category, existingPress, existingRelease, pressCommand,
                releaseCommand, pressProcedureName, releaseProcedureName);
    }

    private static List<ProcedurePlan> prepareCommandProcedures(MCreator mcreator, Preflight preflight) {
        Workspace workspace = mcreator.getWorkspace();
        List<ProcedurePlan> plans = new ArrayList<>();
        if (preflight.pressCommand() != null) {
            plans.add(prepareCommandProcedure(mcreator, workspace, preflight.pressProcedureName(),
                    preflight.pressCommand(), false));
        }
        if (preflight.releaseCommand() != null) {
            plans.add(prepareCommandProcedure(mcreator, workspace, preflight.releaseProcedureName(),
                    preflight.releaseCommand(), true));
        }
        return plans;
    }

    private static ProcedurePlan prepareCommandProcedure(MCreator mcreator, Workspace workspace, String elementName,
            String command, boolean release) {
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.PROCEDURE))
            throw new IllegalArgumentException("Key binding command procedures require a generator that supports procedure elements");
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.PROCEDURE);
        net.mcreator.element.types.Procedure procedure = new net.mcreator.element.types.Procedure(modElement);
        String xml = BridgeProcedureAutomation.buildTemplateXml(workspace, "execute_command", Map.of("command", command));
        procedure.procedurexml = xml;
        procedure.skipDependencyNullCheck = false;

        BlocklyToProcedure blocklyToProcedure;
        try {
            blocklyToProcedure = procedure.getBlocklyToProcedure(new HashMap<>());
        } catch (Exception e) {
            throw new IllegalArgumentException((release ? "releaseCommand" : "pressCommand")
                    + " procedure could not be compiled by the active generator: " + e.getMessage(), e);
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
            throw new IllegalArgumentException((release ? "releaseCommand" : "pressCommand")
                    + " procedure has Blockly compile errors: " + String.join("; ", errors));
        List<String> dependencies = new ArrayList<>();
        for (Dependency dependency : blocklyToProcedure.getDependencies())
            dependencies.add(dependency.name() + ":" + dependency.type());
        Set<Dependency> provided = new HashSet<>(List.of(Dependency.fromString(
                release ? RELEASE_DEPENDENCIES : PRESS_DEPENDENCIES)));
        List<String> missing = new ArrayList<>();
        for (Dependency dependency : blocklyToProcedure.getDependencies()) {
            if (!provided.contains(dependency))
                missing.add(dependency.name());
        }
        if (!missing.isEmpty())
            throw new IllegalArgumentException((release ? "releaseCommand" : "pressCommand")
                    + " procedure requires unavailable key binding dependencies: " + String.join(", ", missing));

        List<GeneratorFile> previewFiles = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, procedure,
                "key binding command procedure");
        BridgeElementCreation.rejectExistingGeneratedOutputs(workspace, previewFiles, "key binding command procedure");
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("procedureReturnType", blocklyToProcedure.getReturnType() == null ? "none"
                : blocklyToProcedure.getReturnType().getName().toLowerCase(Locale.ENGLISH));
        extra.put("procedureDependencies", dependencies);
        if (!warnings.isEmpty())
            extra.put("procedureWarnings", warnings);
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, previewFiles));
        return new ProcedurePlan(modElement, procedure, previewFiles, extra, command, release, dependencies);
    }

    private static KeyBinding buildKeyBinding(Workspace workspace, ModElement modElement, Preflight preflight) {
        KeyBinding keyBinding = new KeyBinding(modElement);
        keyBinding.triggerKey = preflight.triggerKey();
        keyBinding.keyBindingName = preflight.displayName();
        keyBinding.keyBindingCategoryKey = preflight.category();
        keyBinding.onKeyPressed = preflight.existingPressProcedure() != null ? preflight.existingPressProcedure()
                : preflight.pressProcedureName() == null ? null : new Procedure(preflight.pressProcedureName());
        keyBinding.onKeyReleased = preflight.existingReleaseProcedure() != null ? preflight.existingReleaseProcedure()
                : preflight.releaseProcedureName() == null ? null : new Procedure(preflight.releaseProcedureName());
        return keyBinding;
    }

    private static KeyButton triggerKey(Workspace workspace, @Nullable String input) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException("triggerKey is required and must name a keybuttons datalist entry such as G, R, SPACE, or MOUSERIGHT");
        String requested = input.trim();
        for (DataListEntry entry : DataListLoader.loadDataList("keybuttons")) {
            if (!entry.getName().equalsIgnoreCase(requested))
                continue;
            KeyButton keyButton = new KeyButton(workspace, entry.getName());
            String mapped = keyButton.getMappedValue();
            if (mapped == null || mapped.isBlank())
                throw new IllegalArgumentException("triggerKey is not supported by the active generator keybuttons mapping: "
                        + entry.getName());
            return keyButton;
        }
        throw new IllegalArgumentException("triggerKey must be a valid keybuttons datalist entry; got: " + input);
    }

    private static String category(@Nullable String input) {
        if (input == null || input.isBlank())
            return "misc";
        String requested = input.trim();
        for (String builtIn : BUILT_IN_CATEGORIES) {
            if (builtIn.equalsIgnoreCase(requested))
                return builtIn;
        }
        if (!CUSTOM_CATEGORY.matcher(requested).matches())
            throw new IllegalArgumentException("category must be one of " + BUILT_IN_CATEGORIES
                    + " or a lowercase custom category using letters, digits, and underscores; got: " + input);
        if (requested.length() > 64)
            throw new IllegalArgumentException("category must be at most 64 characters");
        return requested;
    }

    private static Procedure existingProcedure(Workspace workspace, String raw, String field, String providedDependencies) {
        String name = stripCustomPrefix(raw.trim());
        ModElement procedureElement = workspace.getModElementByName(name);
        if (procedureElement == null)
            throw new IllegalArgumentException(field + " references missing procedure element: " + name);
        if (procedureElement.getType() != ModElementType.PROCEDURE)
            throw new IllegalArgumentException(field + " does not reference a procedure element: " + name);
        BridgeProcedureAutomation.ProcedureAnalysis analysis = BridgeProcedureAutomation.analyzeExistingProcedure(workspace,
                procedureElement);
        if (!"none".equals(analysis.returnType()))
            throw new IllegalArgumentException(field + " must reference a non-returning procedure element, but " + name
                    + " returns " + analysis.returnType());
        Set<Dependency> provided = new HashSet<>(List.of(Dependency.fromString(providedDependencies)));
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
            throw new IllegalArgumentException(field + " procedure " + name + " requires unavailable dependencies: "
                    + String.join(", ", missing));
        return new Procedure(procedureElement.getName());
    }

    private static String stripCustomPrefix(String value) {
        return value.startsWith(NameMapper.MCREATOR_PREFIX) ? value.substring(NameMapper.MCREATOR_PREFIX.length()) : value;
    }

    private static String generatedProcedureName(MCreator mcreator, @Nullable String input, String defaultName,
            String field) {
        String requested = input == null || input.isBlank() ? defaultName : input.trim();
        String elementName = BridgeElementCreation.prepareNewElement(mcreator, requested, ModElementType.PROCEDURE);
        if (mcreator.getWorkspace().getModElementByName(elementName) != null)
            throw new IllegalArgumentException(field + " resolves to an existing mod element: " + elementName);
        return elementName;
    }

    private static void validateDistinctNewNames(String keybindName, @Nullable String pressProcedureName,
            @Nullable String releaseProcedureName) {
        Set<String> names = new HashSet<>();
        names.add(keybindName.toLowerCase(Locale.ROOT));
        if (pressProcedureName != null && !names.add(pressProcedureName.toLowerCase(Locale.ROOT)))
            throw new IllegalArgumentException("Key binding derived element names must be distinct; duplicate: " + pressProcedureName);
        if (releaseProcedureName != null && !names.add(releaseProcedureName.toLowerCase(Locale.ROOT)))
            throw new IllegalArgumentException("Key binding derived element names must be distinct; duplicate: " + releaseProcedureName);
    }

    private static String validateCommand(String command, String field) {
        String trimmed = command.trim();
        if (trimmed.isEmpty())
            throw new IllegalArgumentException(field + " must not be blank");
        if (trimmed.length() > MAX_COMMAND_LENGTH)
            throw new IllegalArgumentException(field + " must not exceed " + MAX_COMMAND_LENGTH + " characters");
        for (int i = 0; i < trimmed.length(); i++) {
            if (Character.isISOControl(trimmed.charAt(i)))
                throw new IllegalArgumentException(field + " must be a single server command without control characters or newlines");
        }
        return trimmed;
    }

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, KeyBinding keyBinding) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, keyBinding, "key binding");
        if (files.isEmpty())
            throw new IllegalArgumentException("The active generator emits no output for key binding elements");
        rejectSharedRegistrationCollisionIfFirstKeybind(mcreator);
        boolean hasExistingKeybinds = hasExistingKeybinds(mcreator.getWorkspace());
        List<GeneratorFile> collisionChecked = new ArrayList<>();
        String sharedName = mcreator.getWorkspace().getWorkspaceSettings().getJavaModName() + "KeyMappings.java";
        for (GeneratorFile file : files) {
            if (!hasExistingKeybinds || !sharedName.equals(file.getFile().getName()))
                collisionChecked.add(file);
        }
        BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), collisionChecked, "key binding");
        return files;
    }

    private static void validateExpectedOutputs(MCreator mcreator, ModElement modElement, List<GeneratorFile> preview) {
        boolean messageOutput = false;
        String sharedName = mcreator.getWorkspace().getWorkspaceSettings().getJavaModName() + "KeyMappings.java";
        for (GeneratorFile file : preview) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            if ((modElement.getName() + "Message.java").equals(file.getFile().getName()) && path.contains("/network/"))
                messageOutput = true;
            else if (!sharedName.equals(file.getFile().getName()))
                throw new IllegalArgumentException("The active generator emits an unexpected key binding output: " + path);
        }
        if (!messageOutput)
            throw new IllegalArgumentException("The active generator does not emit the expected key binding network-message output");
    }

    private static void verifyGeneratedOutputs(String description, List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            if ((file.getFile().getName()).endsWith("KeyMappings.java"))
                continue;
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

    private static void verifySharedKeyMappingOutput(MCreator mcreator, ModElement modElement, KeyBinding keyBinding)
            throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        File sourceRoot = GeneratorUtils.getSourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (sourceRoot == null)
            throw new IllegalStateException("Key binding generated-output verification failed; the active generator has no source root");
        File registrationFile = sharedKeyMappingFile(workspace);
        if (registrationFile == null)
            throw new IllegalStateException("Key binding generated-output verification failed; the active generator has no key-mapping registration path");
        if (!registrationFile.isFile())
            throw new IllegalStateException("Key binding generated-output verification failed; missing generated key-mapping registration: "
                    + registrationFile.getAbsolutePath());
        String source = Files.readString(registrationFile.toPath());
        String constant = modElement.getRegistryNameUpper();
        if (!source.contains("public static final KeyMapping " + constant))
            throw new IllegalStateException("Key binding generated-output verification failed; missing key-mapping constant " + constant);
        if (!source.contains("event.register(" + constant + ")"))
            throw new IllegalStateException("Key binding generated-output verification failed; missing key-mapping registration for " + constant);
        String translationKey = "key." + workspace.getWorkspaceSettings().getModID() + "." + modElement.getRegistryName();
        if (!source.contains('"' + translationKey + '"'))
            throw new IllegalStateException("Key binding generated-output verification failed; missing key mapping translation key "
                    + translationKey);
        boolean modernCategories = usesModernKeyCategories(workspace);
        boolean builtIn = modernCategories ? BUILT_IN_CATEGORIES.contains(keyBinding.keyBindingCategoryKey)
                : LEGACY_BUILT_IN_CATEGORIES.contains(keyBinding.keyBindingCategoryKey);
        if (builtIn) {
            String expected = modernCategories
                    ? "KeyMapping.Category." + keyBinding.keyBindingCategoryKey.toUpperCase(Locale.ROOT)
                    : "\"key.categories." + keyBinding.keyBindingCategoryKey + "\"";
            if (!source.contains(expected))
                throw new IllegalStateException("Key binding generated-output verification failed; missing built-in key category reference "
                        + expected);
        } else {
            String expected = modernCategories
                    ? "CATEGORY_" + keyBinding.keyBindingCategoryKey.toUpperCase(Locale.ROOT)
                    : "\"key.category." + workspace.getWorkspaceSettings().getModID() + "."
                            + keyBinding.keyBindingCategoryKey + "\"";
            if (!source.contains(expected))
                throw new IllegalStateException("Key binding generated-output verification failed; missing custom key category reference "
                        + expected);
        }
    }

    private static boolean hasExistingKeybinds(Workspace workspace) {
        for (ModElement existing : workspace.getModElements()) {
            if (existing.getType() == ModElementType.KEYBIND)
                return true;
        }
        return false;
    }

    private static void rejectSharedRegistrationCollisionIfFirstKeybind(MCreator mcreator) {
        Workspace workspace = mcreator.getWorkspace();
        if (hasExistingKeybinds(workspace))
            return;
        File sharedTarget = sharedKeyMappingFile(workspace);
        if (sharedTarget != null && sharedTarget.exists() && !isGeneratedSharedRegistration(workspace, sharedTarget))
            throw new IllegalArgumentException("Generated key binding output already exists and would be overwritten: "
                    + workspace.getFolderManager().getWorkspaceFolder().toPath().relativize(sharedTarget.toPath()));
    }

    private static boolean isGeneratedSharedRegistration(Workspace workspace, File file) {
        try {
            String source = Files.readString(file.toPath());
            return source.contains("This file will be REGENERATED on each build.")
                    && source.contains("class " + workspace.getWorkspaceSettings().getJavaModName() + "KeyMappings");
        } catch (IOException e) {
            return false;
        }
    }

    private static @Nullable File sharedKeyMappingFile(Workspace workspace) {
        File sourceRoot = GeneratorUtils.getSourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (sourceRoot == null)
            return null;
        String packagePath = workspace.getWorkspaceSettings().getModElementsPackage().replace('.', File.separatorChar);
        return new File(sourceRoot, packagePath + File.separator + "init" + File.separator
                + workspace.getWorkspaceSettings().getJavaModName() + "KeyMappings.java");
    }

    private static boolean usesModernKeyCategories(Workspace workspace) {
        String version = workspace.getGeneratorConfiguration().getGeneratorMinecraftVersion();
        int separator = version.indexOf('.');
        try {
            int major = Integer.parseInt(separator < 0 ? version : version.substring(0, separator));
            return major >= 26;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static void verifyLocalization(Workspace workspace, ModElement modElement, KeyBinding keyBinding)
            throws IOException {
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            return;
        File langFile = new File(resourceRoot, "assets" + File.separator + workspace.getWorkspaceSettings().getModID()
                + File.separator + "lang" + File.separator + "en_us.json");
        if (!langFile.isFile())
            throw new IllegalStateException("Key binding generated-output verification failed; missing generated en_us.json");
        JsonObject json = JsonParser.parseString(Files.readString(langFile.toPath())).getAsJsonObject();
        String key = "key." + workspace.getWorkspaceSettings().getModID() + "." + modElement.getRegistryName();
        JsonElement value = json.get(key);
        if (value == null || !value.isJsonPrimitive() || !keyBinding.keyBindingName.equals(value.getAsString()))
            throw new IllegalStateException("Key binding generated-output verification failed; missing localization " + key);
    }

    private static List<String> workspaceRelativePaths(Workspace workspace, List<GeneratorFile> files) {
        List<String> result = new ArrayList<>();
        for (GeneratorFile file : files) {
            try {
                result.add(workspace.getFolderManager().getWorkspaceFolder().toPath()
                        .relativize(file.getFile().toPath()).toString());
            } catch (Exception e) {
                result.add(file.getFile().getAbsolutePath());
            }
        }
        return result;
    }
}
