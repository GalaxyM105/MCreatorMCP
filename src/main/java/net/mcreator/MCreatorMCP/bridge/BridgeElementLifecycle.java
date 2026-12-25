package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.element.GeneratableElement;
import net.mcreator.element.ModElementType;
import net.mcreator.element.ModElementTypeLoader;
import net.mcreator.element.NamespacedGeneratableElement;
import net.mcreator.element.types.CustomElement;
import net.mcreator.generator.GeneratorTemplate;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.io.FileIO;
import net.mcreator.java.JavaConventions;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.MCreatorTabs;
import net.mcreator.ui.blockly.BlocklyPanel;
import net.mcreator.ui.component.util.ThreadUtil;
import net.mcreator.ui.mcp.tools.utils.ModElementNameValidation;
import net.mcreator.ui.modgui.IBlocklyPanelHolder;
import net.mcreator.ui.modgui.ModElementGUI;
import net.mcreator.ui.validation.AggregatedValidationResult;
import net.mcreator.ui.validation.ValidationResult;
import net.mcreator.minecraft.RegistryNameFixer;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.FolderElement;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.TagElement;
import net.mcreator.workspace.references.ReferencesFinder;

import javax.annotation.Nullable;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Canonical element lifecycle operations shared by built-in MCP extension tools.
 */
final class BridgeElementLifecycle {

    private static final Set<String> EXTERNAL_CONSTANT_HOLDER_CLASSES = Set.of("Items", "Blocks", "EntityType",
            "Fluids", "MobEffects", "ParticleTypes", "SoundEvents", "GameRules", "Attributes", "CreativeModeTabs",
            "MenuType", "Potions", "BlockEntityType", "VillagerProfession", "Enchantments");
    private static final Pattern VANILLA_STATIC_IMPORT = Pattern.compile(
            "(?m)^\\s*import\\s+static\\s+net\\.minecraft\\.([\\w.]+)\\.([A-Z][A-Z0-9_]*)\\s*;");

    private BridgeElementLifecycle() {
    }

    static Map<String, Object> exportElement(MCreator mcreator, String elementName, String outputPathValue,
            boolean overwrite) throws Exception {
        ModElement element = requireElement(mcreator, elementName);
        if (element.isCodeLocked())
            throw new IllegalArgumentException(
                    "Element code is locked; portable JSON cannot represent manual code edits. Unlock the code or clone the element inside the workspace instead.");
        GeneratableElement generatableElement = element.getGeneratableElement();
        if (generatableElement == null)
            throw new IllegalArgumentException("Element has no generatable data: " + elementName);

        if (outputPathValue == null || outputPathValue.isBlank())
            throw new IllegalArgumentException("outputPath must not be empty");
        File output = new File(outputPathValue).getAbsoluteFile();
        if (!output.getName().endsWith(".json"))
            throw new IllegalArgumentException("outputPath must end with .json");
        if (output.exists() && !overwrite)
            throw new IllegalArgumentException("outputPath already exists; pass overwrite=true to replace it");
        File parent = output.getParentFile();
        if (parent != null)
            parent.mkdirs();

        String json = mcreator.getModElementManager().generatableElementToJSON(generatableElement);
        Files.writeString(output.toPath(), json, StandardCharsets.UTF_8);
        if (!output.isFile() || output.length() == 0)
            throw new IllegalStateException("Element export did not create a non-empty JSON file");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("exported", true);
        result.put("elementName", element.getName());
        result.put("elementType", element.getType().getRegistryName());
        result.put("outputPath", output.getAbsolutePath());
        result.put("sizeBytes", output.length());
        result.put("format", "mcreator-generatable-element-json");
        result.put("codeLocked", element.isCodeLocked());
        return result;
    }

    static Map<String, Object> importElement(MCreator mcreator, String inputPathValue, @Nullable String newName)
            throws Exception {
        if (inputPathValue == null || inputPathValue.isBlank())
            throw new IllegalArgumentException("inputPath must not be empty");
        File input = new File(inputPathValue).getAbsoluteFile();
        if (!input.isFile())
            throw new IllegalArgumentException("Input file not found: " + input);

        String json = Files.readString(input.toPath(), StandardCharsets.UTF_8);
        JsonObject root;
        try {
            root = JsonParser.parseString(json).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalArgumentException("Input file is not valid element JSON: " + e.getMessage(), e);
        }
        if (!root.has("_type") || !root.has("definition") || !root.has("_fv"))
            throw new IllegalArgumentException(
                    "Input file is not a canonical MCreator element export; expected _fv, _type, and definition");

        String typeName = root.get("_type").getAsString().toLowerCase(Locale.ROOT);
        ModElementType<?> type = ModElementTypeLoader.getModElementType(typeName);
        if (type == null)
            throw new IllegalArgumentException("Unknown element type: " + typeName);
        if (type == ModElementType.CODE)
            throw new IllegalArgumentException("Code/custom elements cannot be imported as generated element JSON");

        String suggestedName = newName;
        if ((suggestedName == null || suggestedName.isBlank()) && root.get("definition").isJsonObject()
                && root.getAsJsonObject("definition").has("name")) {
            suggestedName = root.getAsJsonObject("definition").get("name").getAsString();
        }
        if (suggestedName == null || suggestedName.isBlank()) {
            suggestedName = input.getName().replaceAll("\\.mcelement\\.json$", "").replaceAll("\\.json$", "");
        }
        String elementName = ModElementNameValidation.normalizeAndValidateName(mcreator.getWorkspace(), suggestedName);
        validateRegistryNameAvailable(mcreator.getWorkspace(), type, elementName);
        String importedNamespace = "mod";
        if (root.get("definition").isJsonObject()
                && root.getAsJsonObject("definition").get("namespace") != null
                && root.getAsJsonObject("definition").get("namespace").isJsonPrimitive())
            importedNamespace = root.getAsJsonObject("definition").get("namespace").getAsString();
        validateNamespacedTargetAvailable(mcreator.getWorkspace(), type, elementName, importedNamespace);

        ModElement modElement = new ModElement(mcreator.getWorkspace(), elementName, type);
        mcreator.getWorkspace().addModElement(modElement);
        try {
            List<String> jsonValidationNotes = new ArrayList<>();
            GEResult result = deserializeValidateAndStore(mcreator, modElement, json, jsonValidationNotes::add, true);
            mcreator.getWorkspace().getHistoryManager()
                    .checkpoint("mod_element_added", type.getReadableName(), modElement.getName());

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("imported", true);
            response.put("elementName", modElement.getName());
            response.put("elementType", type.getRegistryName());
            response.put("inputPath", input.getAbsolutePath());
            response.put("validationResults", validationSummary(result.validationResults()));
            if (!jsonValidationNotes.isEmpty())
                response.put("jsonValidationNotes", jsonValidationNotes);
            return response;
        } catch (Exception e) {
            removeNewElementAndRestoreBase(mcreator, modElement, e);
            throw e;
        }
    }

    static Map<String, Object> cloneElement(MCreator mcreator, String sourceElementName, String newElementName)
            throws Exception {
        ModElement source = requireElement(mcreator, sourceElementName);
        String targetName = ModElementNameValidation.normalizeAndValidateName(mcreator.getWorkspace(), newElementName);
        validateRegistryNameAvailable(mcreator.getWorkspace(), source.getType(), targetName);
        GeneratableElement sourceElement = source.getGeneratableElement();
        if (sourceElement == null)
            throw new IllegalArgumentException("Could not load generatable element for " + sourceElementName);
        if (sourceElement instanceof CustomElement || source.getType() == ModElementType.CODE)
            throw new IllegalArgumentException("Code/custom elements cannot be cloned as generated element JSON");
        if (sourceElement instanceof NamespacedGeneratableElement namespaced)
            validateNamespacedTargetAvailable(mcreator.getWorkspace(), source.getType(), targetName,
                    namespaced.getNamespace());

        ModElement duplicate = new ModElement(mcreator.getWorkspace(), source, targetName);
        GeneratableElement duplicateElement = mcreator.getModElementManager().fromJSONtoGeneratableElementOrNull(
                mcreator.getModElementManager().generatableElementToJSON(sourceElement), duplicate);
        if (duplicateElement == null)
            throw new IllegalStateException("Could not deserialize cloned element");
        if (duplicateElement instanceof NamespacedGeneratableElement namespaced)
            namespaced.name = RegistryNameFixer.fromCamelCase(targetName);

        duplicate.setParentFolder(folderForPath(mcreator, source.getFolderPath()));
        mcreator.getModElementManager().storeModElementPicture(duplicateElement);
        mcreator.getWorkspace().addModElement(duplicate);
        Map<String, LinkedHashMap<String, String>> localizationSnapshot = snapshotLocalizations(mcreator.getWorkspace());
        try {
            mcreator.getGenerator().generateElement(duplicateElement, true);
            mcreator.getModElementManager().storeModElementPicture(duplicateElement);
            mcreator.getModElementManager().storeModElement(duplicateElement);
            copyElementLocalization(mcreator, sourceElement, duplicateElement);
            mcreator.getWorkspace().getHistoryManager()
                    .checkpoint("mod_element_added", source.getType().getReadableName(), targetName);

            if (source.isCodeLocked()) {
                copyLockedElementCode(mcreator, sourceElement, duplicateElement);
                duplicate.setCodeLock(true);
            }

            mcreator.getWorkspace().markDirty();
            ThreadUtil.runOnSwingThreadAndWait(mcreator::reloadWorkspaceTabContents);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("cloned", true);
            result.put("sourceElementName", source.getName());
            result.put("elementName", duplicate.getName());
            result.put("elementType", duplicate.getType().getRegistryName());
            result.put("folderPath", duplicate.getFolderPath());
            result.put("codeLocked", duplicate.isCodeLocked());
            return result;
        } catch (Exception e) {
            mcreator.getWorkspace().removeModElement(duplicate);
            restoreLocalizations(mcreator.getWorkspace(), localizationSnapshot);
            ThreadUtil.runOnSwingThreadAndWait(mcreator::reloadWorkspaceTabContents);
            throw e;
        }
    }

    static Map<String, Object> renameElement(MCreator mcreator, String elementName, String newElementName)
            throws Exception {
        ModElement source = requireElement(mcreator, elementName);
        String targetName = normalizeRenameTarget(mcreator, source, newElementName);
        if (source.getName().equals(targetName)) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("renamed", false);
            result.put("alreadyNamed", true);
            result.put("elementName", source.getName());
            result.put("elementType", source.getType().getRegistryName());
            return result;
        }

        List<String> references = findBlockingReferences(mcreator, source, Set.of());
        if (!references.isEmpty())
            throw new IllegalArgumentException(
                    "Element cannot be renamed automatically because it is referenced by: " + String.join(", ", references));

        GeneratableElement sourceElement = source.getGeneratableElement();
        List<String> sourceLocalizationKeys = sourceElement == null ? List.of() :
                elementSpecificLocalizationKeys(mcreator, sourceElement);
        List<TagMembershipTransfer> tagMemberships = collectTagMemberships(mcreator.getWorkspace(), source);
        Map<String, Object> cloneResult = cloneElement(mcreator, source.getName(), targetName);
        mcreator.getWorkspace().removeModElement(source);
        restoreTagMemberships(mcreator.getWorkspace(), tagMemberships, source.getName(), targetName);
        sourceLocalizationKeys.forEach(mcreator.getWorkspace()::removeLocalizationEntryByKey);
        // Shared base templates can reference element registrations even when no tag membership moved.
        mcreator.getGenerator().generateBase(true);
        mcreator.getWorkspace().getHistoryManager().checkpoint("mod_element_edited", targetName);
        ThreadUtil.runOnSwingThreadAndWait(mcreator::reloadWorkspaceTabContents);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("renamed", true);
        result.put("oldElementName", elementName);
        result.put("elementName", targetName);
        result.put("elementType", cloneResult.get("elementType"));
        result.put("folderPath", cloneResult.get("folderPath"));
        result.put("codeLocked", cloneResult.get("codeLocked"));
        result.put("referencesChecked", true);
        return result;
    }

    static List<String> findBlockingReferences(MCreator mcreator, ModElement source, Set<String> ignoredElementNames)
            throws Exception {
        Set<String> references = new TreeSet<>();
        ReferencesFinder.searchModElementUsages(mcreator.getWorkspace(), source).stream()
                .filter(reference -> !reference.equals(source)).map(ModElement::getName)
                .filter(name -> !ignoredElementNames.contains(name)).forEach(references::add);

        String sourceName = source.getName();
        Pattern customElementReference = Pattern.compile(
                "CUSTOM:" + Pattern.quote(sourceName) + "(?:[.:][A-Za-z0-9_]+)?(?![A-Za-z0-9_.:])");
        Set<String> sourceCodeIdentifiers = new TreeSet<>();
        sourceCodeIdentifiers.add(sourceName);
        for (File file : source.getAssociatedFiles()) {
            if (file.getName().endsWith(".java"))
                sourceCodeIdentifiers.add(file.getName().substring(0, file.getName().length() - 5));
        }
        Pattern sourceRegistryUpperWord = Pattern.compile(
                "\\b" + Pattern.quote(source.getRegistryNameUpper()) + "\\b");
        String sourceResourceLocation = mcreator.getWorkspaceSettings().getModID() + ":" + source.getRegistryName();
        Set<String> generatedConstantIdentifiers = generatedRegistryConstantIdentifiers(mcreator.getWorkspace(), source,
                sourceCodeIdentifiers, sourceRegistryUpperWord, sourceResourceLocation);
        List<Pattern> sourceCodePatterns = sourceCodeIdentifiers.stream()
                .map(identifier -> Pattern.compile("\\b" + Pattern.quote(identifier) + "\\b")).toList();
        Set<String> constantIdentifiers = new java.util.TreeSet<>(generatedConstantIdentifiers);
        constantIdentifiers.add(source.getRegistryNameUpper());
        List<ConstantReferencePattern> constantPatterns = constantIdentifiers.stream()
                .map(identifier -> new ConstantReferencePattern(identifier,
                        Pattern.compile("\\b" + Pattern.quote(identifier) + "\\b")))
                .toList();

        for (ModElement candidate : mcreator.getWorkspace().getModElements()) {
            if (candidate.getName().equals(sourceName) || ignoredElementNames.contains(candidate.getName())
                    || references.contains(candidate.getName()))
                continue;

            if ((candidate.isCodeLocked() || candidate.getType() == ModElementType.CODE)
                    && lockedElementMayReference(candidate, sourceCodePatterns, constantPatterns, sourceResourceLocation))
                references.add(candidate.getName());

            GeneratableElement candidateElement = candidate.getGeneratableElement();
            if (candidateElement != null) {
                String json = mcreator.getModElementManager().generatableElementToJSON(candidateElement);
                if (customElementReference.matcher(json).find() || json.contains(sourceResourceLocation))
                    references.add(candidate.getName());
            }
        }
        return List.copyOf(references);
    }

    private static Set<String> generatedRegistryConstantIdentifiers(Workspace workspace, ModElement source,
            Set<String> baseSourceIdentifiers, Pattern sourceRegistryUpperWord, String sourceResourceLocation) {
        Set<String> constants = new TreeSet<>();
        File workspaceFolder = workspace.getFolderManager().getWorkspaceFolder();
        String packagePath = workspace.getWorkspaceSettings().getModElementsPackage().replace('.', File.separatorChar);
        File initDirectory = new File(new File(new File(workspaceFolder, "src/main/java"), packagePath), "init");
        File[] initFiles = initDirectory.listFiles(
                file -> file.isFile() && file.getName().endsWith(".java") && file.length() <= 2 * 1024 * 1024);
        if (initFiles == null)
            return constants;

        List<Pattern> baseSourcePatterns = baseSourceIdentifiers.stream()
                .map(identifier -> Pattern.compile("\\b" + Pattern.quote(identifier) + "\\b")).toList();
        Pattern uppercaseAssignment = Pattern.compile("\\b([A-Z][A-Z0-9_]*)\\s*=");
        String sourceRegistryUpper = source.getRegistryNameUpper();
        String quotedRegistryName = "\"" + source.getRegistryName() + "\"";

        for (File initFile : initFiles) {
            try {
                String content = Files.readString(initFile.toPath(), StandardCharsets.UTF_8);
                for (String statement : content.split(";")) {
                    boolean referencesSource = baseSourcePatterns.stream().anyMatch(pattern -> pattern.matcher(statement).find())
                            || sourceRegistryUpperWord.matcher(statement).find()
                            || statement.contains(sourceResourceLocation) || statement.contains(quotedRegistryName);
                    if (!referencesSource)
                        continue;
                    java.util.regex.Matcher assignments = uppercaseAssignment.matcher(statement);
                    while (assignments.find()) {
                        String constant = assignments.group(1);
                        if (constant.equals(sourceRegistryUpper) || constant.startsWith(sourceRegistryUpper + "_")
                                || constant.endsWith("_" + sourceRegistryUpper))
                            constants.add(constant);
                    }
                }
            } catch (Exception ignored) {
                // Unreadable shared registry files should not prevent the direct source scan below.
            }
        }
        return constants;
    }

    private static List<TagMembershipTransfer> collectTagMemberships(Workspace workspace, ModElement source) {
        String sourceEntryName = NameMapper.MCREATOR_PREFIX + source.getName();
        List<TagMembershipTransfer> transfers = new ArrayList<>();
        workspace.getTagElements().forEach((tag, entries) -> {
            for (int index = 0; index < entries.size(); index++) {
                TagElement.Entry entry = entries.get(index);
                if (sourceEntryName.equals(entry.name()))
                    transfers.add(new TagMembershipTransfer(tag, index, entry));
            }
        });
        return transfers;
    }

    private static void restoreTagMemberships(Workspace workspace, List<TagMembershipTransfer> transfers,
            String sourceElementName, String targetElementName) {
        String targetEntryName = NameMapper.MCREATOR_PREFIX + targetElementName;
        for (TagMembershipTransfer transfer : transfers) {
            ArrayList<TagElement.Entry> entries = workspace.getTagElements().get(transfer.tag());
            if (entries == null) {
                workspace.addTagElement(transfer.tag());
                entries = workspace.getTagElements().get(transfer.tag());
            }
            boolean alreadyPresent = entries.stream().anyMatch(entry -> targetEntryName.equals(entry.name()));
            if (alreadyPresent)
                continue;
            String owner = transfer.entry().owner();
            if (sourceElementName.equals(owner))
                owner = targetElementName;
            entries.add(Math.min(transfer.index(), entries.size()),
                    new TagElement.Entry(targetEntryName, transfer.entry().isManaged(), owner));
        }
        if (!transfers.isEmpty())
            workspace.markDirty();
    }

    private record TagMembershipTransfer(TagElement tag, int index, TagElement.Entry entry) {
    }

    private static boolean lockedElementMayReference(ModElement candidate, List<Pattern> sourceCodePatterns,
            List<ConstantReferencePattern> constantPatterns, String sourceResourceLocation) {
        java.util.LinkedHashSet<File> filesToScan = new java.util.LinkedHashSet<>(candidate.getAssociatedFiles());
        if (candidate.getType() == ModElementType.CODE) {
            File workspaceFolder = candidate.getWorkspace().getFolderManager().getWorkspaceFolder();
            String packagePath = candidate.getWorkspace().getWorkspaceSettings().getModElementsPackage()
                    .replace('.', File.separatorChar);
            filesToScan.add(new File(new File(workspaceFolder, "src/main/java"),
                    packagePath + File.separator + candidate.getName() + ".java"));
        }
        for (File file : filesToScan) {
            if (!file.isFile() || file.length() > 2 * 1024 * 1024)
                continue;
            try {
                String content = stripJavaComments(Files.readString(file.toPath(), StandardCharsets.UTF_8));
                if (sourceCodePatterns.stream().anyMatch(pattern -> pattern.matcher(content).find())
                        || constantPatterns.stream().anyMatch(pattern -> constantReferenceMatches(content, pattern, file))
                        || content.contains(sourceResourceLocation))
                    return true;
            } catch (Exception ignored) {
                // Binary or unreadable generated assets cannot establish a source-code reference.
            }
        }
        return false;
    }

    static void validateRegistryNameAvailable(Workspace workspace, ModElementType<?> type, String elementName) {
        String registryName = RegistryNameFixer.fromCamelCase(elementName);
        if (registryName.isBlank())
            throw new IllegalArgumentException("Invalid mod element name: it does not produce a valid registry name");
        for (ModElement existing : workspace.getModElements()) {
            if (existing.getType() == type && existing.getRegistryName().equalsIgnoreCase(registryName)) {
                throw new IllegalArgumentException("Registry name '" + registryName + "' is already used by element "
                        + existing.getName() + "; choose a less ambiguous element name");
            }
        }
    }

    private static boolean constantReferenceMatches(String content, ConstantReferencePattern constant, File sourceFile) {
        java.util.regex.Matcher matcher = constant.pattern().matcher(content);
        while (matcher.find()) {
            String qualifier = javaQualifierBefore(content, matcher.start());
            if (isExternalConstantHolderQualifier(qualifier, content, sourceFile))
                continue;
            if (qualifier == null && hasExternalConstantStaticImport(content, constant.identifier()))
                continue;
            return true;
        }
        return false;
    }

    private static @Nullable String javaQualifierBefore(String content, int start) {
        int index = start - 1;
        while (index >= 0 && Character.isWhitespace(content.charAt(index)))
            index--;
        if (index < 0 || content.charAt(index) != '.')
            return null;
        index--;

        StringBuilder qualifier = new StringBuilder();
        boolean expectIdentifier = true;
        while (index >= 0) {
            while (index >= 0 && Character.isWhitespace(content.charAt(index)))
                index--;
            if (index < 0)
                break;

            if (expectIdentifier) {
                int end = index + 1;
                while (index >= 0 && Character.isJavaIdentifierPart(content.charAt(index)))
                    index--;
                if (end - index <= 1)
                    return null;
                qualifier.insert(0, content.substring(index + 1, end));
                expectIdentifier = false;
            } else {
                if (content.charAt(index) != '.')
                    break;
                qualifier.insert(0, '.');
                index--;
                expectIdentifier = true;
            }
        }
        return qualifier.isEmpty() || expectIdentifier ? null : qualifier.toString();
    }

    static boolean isExternalConstantHolderQualifier(@Nullable String qualifier, String content,
            File sourceFile) {
        if (qualifier == null)
            return false;
        int lastDot = qualifier.lastIndexOf('.');
        String simpleName = lastDot >= 0 ? qualifier.substring(lastDot + 1) : qualifier;
        if (!EXTERNAL_CONSTANT_HOLDER_CLASSES.contains(simpleName))
            return false;
        if (lastDot >= 0)
            return qualifier.startsWith("net.minecraft.");

        boolean vanillaImport = false;
        boolean customImport = false;
        java.util.regex.Matcher typeImports = Pattern.compile(
                "(?m)^\\s*import\\s+(?!static\\s)([\\w.]+\\." + Pattern.quote(simpleName) + ")\\s*;")
                .matcher(content);
        while (typeImports.find()) {
            if (typeImports.group(1).startsWith("net.minecraft."))
                vanillaImport = true;
            else
                customImport = true;
        }
        if (customImport)
            return false;
        if (vanillaImport)
            return true;

        File customHolder = new File(sourceFile.getParentFile(), simpleName + ".java");
        if (customHolder.isFile())
            return false;

        String vanillaPackage = vanillaPackageForHolder(simpleName);
        if (vanillaPackage == null)
            return false;

        boolean vanillaWildcardImport = false;
        boolean customWildcardImport = false;
        java.util.regex.Matcher wildcardImports = Pattern.compile(
                "(?m)^\\s*import\\s+(?!static\\s)([\\w.]+)\\.\\*\\s*;").matcher(content);
        while (wildcardImports.find()) {
            String packageName = wildcardImports.group(1);
            if (packageName.equals(vanillaPackage))
                vanillaWildcardImport = true;
            else if (wildcardImportProvidesHolder(sourceFile, packageName, simpleName))
                customWildcardImport = true;
        }
        return vanillaWildcardImport && !customWildcardImport;
    }

    private static boolean wildcardImportProvidesHolder(File sourceFile, String packageName, String simpleName) {
        try {
            String sourcePath = sourceFile.getCanonicalPath();
            String marker = File.separator + "src" + File.separator + "main" + File.separator + "java"
                    + File.separator;
            int sourceRootEnd = sourcePath.indexOf(marker);
            if (sourceRootEnd < 0)
                return false;
            String sourceRoot = sourcePath.substring(0, sourceRootEnd + marker.length());
            String packagePath = packageName.replace('.', File.separatorChar);
            return new File(sourceRoot, packagePath + File.separator + simpleName + ".java").isFile();
        } catch (Exception ignored) {
            return false;
        }
    }

    private static @Nullable String vanillaPackageForHolder(String simpleName) {
        return switch (simpleName) {
        case "Items", "CreativeModeTabs" -> "net.minecraft.world.item";
        case "Blocks" -> "net.minecraft.world.level.block";
        case "EntityType" -> "net.minecraft.world.entity";
        case "Fluids" -> "net.minecraft.world.level.material";
        case "MobEffects" -> "net.minecraft.world.effect";
        case "ParticleTypes" -> "net.minecraft.core.particles";
        case "SoundEvents" -> "net.minecraft.sounds";
        case "GameRules" -> "net.minecraft.world.level";
        case "Attributes" -> "net.minecraft.world.entity.ai.attributes";
        case "MenuType" -> "net.minecraft.world.inventory";
        case "Potions" -> "net.minecraft.world.item.alchemy";
        case "BlockEntityType" -> "net.minecraft.world.level.block.entity";
        case "VillagerProfession" -> "net.minecraft.world.entity.npc";
        case "Enchantments" -> "net.minecraft.world.item.enchantment";
        default -> null;
        };
    }

    static String stripJavaComments(String content) {
        StringBuilder stripped = new StringBuilder(content.length());
        boolean lineComment = false;
        boolean blockComment = false;
        boolean stringLiteral = false;
        boolean charLiteral = false;
        boolean textBlock = false;
        boolean escaped = false;
        for (int i = 0; i < content.length(); i++) {
            char current = content.charAt(i);
            char next = i + 1 < content.length() ? content.charAt(i + 1) : '\0';
            char nextNext = i + 2 < content.length() ? content.charAt(i + 2) : '\0';

            if (lineComment) {
                if (current == '\n' || current == '\r') {
                    lineComment = false;
                    stripped.append(current);
                } else {
                    stripped.append(' ');
                }
                continue;
            }
            if (blockComment) {
                if (current == '*' && next == '/') {
                    stripped.append(' ').append(' ');
                    i++;
                    blockComment = false;
                } else {
                    stripped.append(current == '\n' ? current : ' ');
                }
                continue;
            }
            if (textBlock) {
                stripped.append(current);
                if (current == '"' && next == '"' && nextNext == '"' && !isEscaped(content, i)) {
                    stripped.append(next).append(nextNext);
                    i += 2;
                    textBlock = false;
                }
                continue;
            }
            if (stringLiteral) {
                stripped.append(current);
                if (escaped) {
                    escaped = false;
                } else if (current == '\\') {
                    escaped = true;
                } else if (current == '"') {
                    stringLiteral = false;
                }
                continue;
            }
            if (charLiteral) {
                stripped.append(current);
                if (escaped) {
                    escaped = false;
                } else if (current == '\\') {
                    escaped = true;
                } else if (current == '\'') {
                    charLiteral = false;
                }
                continue;
            }

            if (current == '/' && next == '/') {
                stripped.append(' ').append(' ');
                i++;
                lineComment = true;
            } else if (current == '/' && next == '*') {
                stripped.append(' ').append(' ');
                i++;
                blockComment = true;
            } else if (current == '"' && next == '"' && nextNext == '"') {
                stripped.append(current).append(next).append(nextNext);
                i += 2;
                textBlock = true;
            } else if (current == '"') {
                stripped.append(current);
                stringLiteral = true;
            } else if (current == '\'') {
                stripped.append(current);
                charLiteral = true;
            } else {
                stripped.append(current);
            }
        }
        return stripped.toString();
    }

    static boolean hasExternalConstantStaticImport(String content, String identifier) {
        java.util.regex.Matcher imports = VANILLA_STATIC_IMPORT.matcher(content);
        while (imports.find()) {
            if (!identifier.equals(imports.group(2)))
                continue;
            String holder = imports.group(1);
            int lastDot = holder.lastIndexOf('.');
            String simpleName = lastDot >= 0 ? holder.substring(lastDot + 1) : holder;
            if (EXTERNAL_CONSTANT_HOLDER_CLASSES.contains(simpleName))
                return true;
        }

        boolean vanillaWildcardImport = false;
        boolean nonVanillaWildcardImport = false;
        java.util.regex.Matcher wildcardImports = Pattern.compile(
                "(?m)^\\s*import\\s+static\\s+([\\w.]+)\\.\\*\\s*;").matcher(content);
        while (wildcardImports.find()) {
            String holder = wildcardImports.group(1);
            int lastDot = holder.lastIndexOf('.');
            String simpleName = lastDot >= 0 ? holder.substring(lastDot + 1) : holder;
            if (holder.startsWith("net.minecraft.") && EXTERNAL_CONSTANT_HOLDER_CLASSES.contains(simpleName))
                vanillaWildcardImport = true;
            else
                nonVanillaWildcardImport = true;
        }
        return vanillaWildcardImport && !nonVanillaWildcardImport;
    }

    private record ConstantReferencePattern(String identifier, Pattern pattern) {
    }

    private static void validateNamespacedElementAvailable(Workspace workspace, ModElement modElement,
            NamespacedGeneratableElement candidate) {
        String candidateName = candidate.getName();
        String candidateNamespace = candidate.getNamespace();
        for (ModElement existing : workspace.getModElements()) {
            if (existing.equals(modElement) || existing.getType() != modElement.getType())
                continue;
            GeneratableElement existingElement = existing.getGeneratableElement();
            if (!(existingElement instanceof NamespacedGeneratableElement existingNamespaced)
                    || existingNamespaced.name == null)
                continue;
            if (existingNamespaced.getName().equalsIgnoreCase(candidateName)
                    && existingNamespaced.getNamespace().equalsIgnoreCase(candidateNamespace)) {
                throw new IllegalArgumentException("Resource location '" + candidateNamespace + ":" + candidateName
                        + "' is already used by element " + existing.getName());
            }
        }
    }

    static void validateNamespacedTargetAvailable(Workspace workspace, ModElementType<?> type, String elementName,
            String namespace) {
        String targetName = RegistryNameFixer.fromCamelCase(elementName).toLowerCase(Locale.ENGLISH);
        String targetNamespace = namespace == null || "mod".equals(namespace) ?
                workspace.getWorkspaceSettings().getModID() : namespace.toLowerCase(Locale.ENGLISH);
        for (ModElement existing : workspace.getModElements()) {
            if (existing.getType() != type)
                continue;
            GeneratableElement existingElement = existing.getGeneratableElement();
            if (!(existingElement instanceof NamespacedGeneratableElement namespaced) || namespaced.name == null)
                continue;
            if (namespaced.getName().equalsIgnoreCase(targetName)
                    && namespaced.getNamespace().equalsIgnoreCase(targetNamespace)) {
                throw new IllegalArgumentException("Resource location '" + targetNamespace + ":" + targetName
                        + "' is already used by element " + existing.getName()
                        + "; choose a less ambiguous element name");
            }
        }
    }

    static String normalizeRenameTarget(MCreator mcreator, ModElement source, String newElementName) {
        try {
            return ModElementNameValidation.normalizeAndValidateName(mcreator.getWorkspace(), newElementName);
        } catch (IllegalArgumentException e) {
            if (newElementName != null) {
                String canonical = JavaConventions.convertToValidClassName(newElementName.trim());
                if (source.getName().equals(canonical))
                    return source.getName();
            }
            throw e;
        }
    }

    static ModElement requireElement(MCreator mcreator, String elementName) {
        if (elementName == null || elementName.isBlank())
            throw new IllegalArgumentException("elementName must not be empty");
        ModElement element = mcreator.getWorkspace().getModElementByName(elementName);
        if (element == null)
            throw new IllegalArgumentException("Element not found. Names usually CamelCase: " + elementName);
        return element;
    }

    private static FolderElement folderForPath(MCreator mcreator, @Nullable String folderPath) {
        if (folderPath == null || folderPath.isBlank())
            return mcreator.getWorkspace().getFoldersRoot();
        return Objects.requireNonNullElse(FolderElement.findFolderByPath(mcreator.getWorkspace(), folderPath),
                mcreator.getWorkspace().getFoldersRoot());
    }

    static Map<String, String> inferResourceLocationReplacements(String duplicateGeneratedContent, String namespace,
            String originalRegistryName, String duplicateRegistryName) {
        Map<String, String> replacements = new LinkedHashMap<>();

        Pattern resourceLocation = Pattern.compile(
                "(?<![a-z0-9_])" + Pattern.quote(namespace) + ":[a-z0-9_./-]+");
        Matcher matcher = resourceLocation.matcher(duplicateGeneratedContent);
        while (matcher.find()) {
            String duplicateLocation = matcher.group();
            String path = duplicateLocation.substring(namespace.length() + 1);
            int lastSlash = path.lastIndexOf('/');
            String parentPath = lastSlash >= 0 ? path.substring(0, lastSlash + 1) : "";
            String duplicateSegment = lastSlash >= 0 ? path.substring(lastSlash + 1) : path;
            String originalSegment = null;
            if (duplicateSegment.equals(duplicateRegistryName)) {
                originalSegment = originalRegistryName;
            } else if (duplicateSegment.startsWith(duplicateRegistryName + "_")) {
                originalSegment = originalRegistryName + duplicateSegment.substring(duplicateRegistryName.length());
            }
            if (originalSegment != null) {
                replacements.put(namespace + ":" + parentPath + originalSegment, duplicateLocation);
            }
        }
        return replacements;
    }

    static String replaceResourceLocationLiterals(String content, Map<String, String> replacements) {
        List<Map.Entry<String, String>> longestFirst = replacements.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getKey().length(), a.getKey().length())).toList();
        if (longestFirst.isEmpty())
            return content;
        String alternation = longestFirst.stream().map(entry -> Pattern.quote(entry.getKey()))
                .reduce((a, b) -> a + "|" + b).orElse("");
        Pattern combined = Pattern.compile("(?<![a-z0-9_])(" + alternation + ")(?![a-z0-9_./-])");
        Matcher matcher = combined.matcher(content);
        StringBuffer replaced = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(replaced,
                    Matcher.quoteReplacement(replacements.get(matcher.group(1))));
        }
        matcher.appendTail(replaced);
        return replaced.toString();
    }


    static String replaceQualifiedRegistryConstantMap(String content, Map<String, String> replacements) {
        List<Map.Entry<String, String>> longestFirst = replacements.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getKey().length(), a.getKey().length())).toList();
        if (longestFirst.isEmpty())
            return content;
        String alternation = longestFirst.stream().map(entry -> Pattern.quote(entry.getKey()))
                .reduce((a, b) -> a + "|" + b).orElse("");
        Pattern combined = Pattern.compile("(?<![A-Za-z0-9_])(" + alternation + ")(?![A-Za-z0-9_])");
        Matcher matcher = combined.matcher(content);
        StringBuffer replaced = new StringBuffer();
        while (matcher.find())
            matcher.appendReplacement(replaced, Matcher.quoteReplacement(replacements.get(matcher.group(1))));
        matcher.appendTail(replaced);
        return replaced.toString();
    }

    static String replacePrefixedQualifiedRegistryConstant(String content, String javaModName, String initClassSuffix,
            String constantPrefix, String originalRegistryName, String duplicateRegistryName) {
        Pattern constant = Pattern.compile("\\b" + Pattern.quote(javaModName + initClassSuffix) + "\\."
                + Pattern.quote(constantPrefix + originalRegistryName) + "\\b");
        return constant.matcher(content).replaceAll(Matcher.quoteReplacement(
                javaModName + initClassSuffix + "." + constantPrefix + duplicateRegistryName));
    }

    static String replaceSuffixedQualifiedRegistryConstants(String content, String javaModName,
            Map<String, List<String>> initClassConstantSuffixes, String originalRegistryName,
            String duplicateRegistryName) {
        String replaced = content;
        for (Map.Entry<String, List<String>> initClass : initClassConstantSuffixes.entrySet()) {
            for (String constantSuffix : initClass.getValue()) {
                Pattern constant = Pattern.compile("\\b" + Pattern.quote(javaModName + initClass.getKey()) + "\\."
                        + Pattern.quote(originalRegistryName + constantSuffix) + "\\b");
                replaced = constant.matcher(replaced).replaceAll(Matcher.quoteReplacement(
                        javaModName + initClass.getKey() + "." + duplicateRegistryName + constantSuffix));
            }
        }
        return replaced;
    }

    static String replaceQualifiedRegistryConstants(String content, String javaModName, List<String> initClassSuffixes,
            String originalRegistryName, String duplicateRegistryName) {
        if (initClassSuffixes.isEmpty())
            return content;
        String suffixPattern = initClassSuffixes.stream().map(Pattern::quote)
                .reduce((a, b) -> a + "|" + b).orElse("");
        Pattern qualifiedConstant = Pattern.compile("\\b(" + Pattern.quote(javaModName) + "(?:" + suffixPattern + "))\\."
                + Pattern.quote(originalRegistryName) + "\\b");
        Matcher matcher = qualifiedConstant.matcher(content);
        StringBuffer replaced = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(replaced,
                    Matcher.quoteReplacement(matcher.group(1) + "." + duplicateRegistryName));
        }
        matcher.appendTail(replaced);
        return replaced.toString();
    }

    static String replaceJavaResourceLocations(String content, String namespace, String originalRegistryName,
            String duplicateRegistryName, boolean rewriteAssociatedBlockLoot) {
        Pattern resourceLocation = Pattern.compile("(?<![a-z0-9_])" + Pattern.quote(namespace)
                + ":((?:[a-z0-9_.-]+/)*)" + Pattern.quote(originalRegistryName) + "(?![a-z0-9_./-])");
        Matcher matcher = resourceLocation.matcher(content);
        StringBuffer replaced = new StringBuffer();
        while (matcher.find()) {
            String parentPath = matcher.group(1);
            boolean selfOwnedPath = parentPath.isEmpty()
                    || ("blocks/".equals(parentPath) && rewriteAssociatedBlockLoot);
            if (!selfOwnedPath) {
                matcher.appendReplacement(replaced, Matcher.quoteReplacement(matcher.group()));
            } else {
                matcher.appendReplacement(replaced, Matcher.quoteReplacement(
                        namespace + ":" + parentPath + duplicateRegistryName));
            }
        }
        matcher.appendTail(replaced);
        return replaced.toString();
    }

    static Map<String, String> inferQuotedIdentifierReplacements(String duplicateGeneratedContent,
            String originalRegistryName, String duplicateRegistryName) {
        Map<String, String> replacements = new LinkedHashMap<>();
        Pattern quotedIdentifier = Pattern.compile("\"([a-z0-9_]+)\"");
        Matcher matcher = quotedIdentifier.matcher(duplicateGeneratedContent);
        while (matcher.find()) {
            String duplicateIdentifier = matcher.group(1);
            String originalIdentifier = null;
            if (duplicateIdentifier.equals(duplicateRegistryName)) {
                originalIdentifier = originalRegistryName;
            } else if (duplicateIdentifier.startsWith(duplicateRegistryName + "_")) {
                originalIdentifier = originalRegistryName + duplicateIdentifier.substring(duplicateRegistryName.length());
            }
            if (originalIdentifier != null) {
                replacements.put("\"" + originalIdentifier + "\"", "\"" + duplicateIdentifier + "\"");
            }
        }
        return replacements;
    }

    static Set<String> inferVanillaQuotedIdentifierKeys(String duplicateGeneratedContent,
            String originalRegistryName, String duplicateRegistryName) {
        Set<String> vanillaKeys = new HashSet<>();
        Pattern quotedIdentifier = Pattern.compile("\"([a-z0-9_]+)\"");
        Matcher matcher = quotedIdentifier.matcher(duplicateGeneratedContent);
        while (matcher.find()) {
            String duplicateIdentifier = matcher.group(1);
            String originalIdentifier = null;
            if (duplicateIdentifier.equals(duplicateRegistryName)) {
                originalIdentifier = originalRegistryName;
            } else if (duplicateIdentifier.startsWith(duplicateRegistryName + "_")) {
                originalIdentifier = originalRegistryName + duplicateIdentifier.substring(duplicateRegistryName.length());
            }
            if (originalIdentifier != null && isVanillaNamespaceContext(duplicateGeneratedContent, matcher.start()))
                vanillaKeys.add("\"" + originalIdentifier + "\"");
        }
        return vanillaKeys;
    }

    static String replaceQuotedIdentifierLiterals(String content, Map<String, String> replacements) {
        return replaceQuotedIdentifierLiterals(content, replacements, Set.of());
    }

    static String replaceQuotedIdentifierLiterals(String content, Map<String, String> replacements,
            Set<String> generatedVanillaKeys) {
        List<Map.Entry<String, String>> longestFirst = replacements.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getKey().length(), a.getKey().length())).toList();
        if (longestFirst.isEmpty())
            return content;
        String alternation = longestFirst.stream().map(entry -> Pattern.quote(entry.getKey()))
                .reduce((a, b) -> a + "|" + b).orElse("");
        Matcher matcher = Pattern.compile(alternation).matcher(content);
        StringBuffer replaced = new StringBuffer();
        while (matcher.find()) {
            String key = matcher.group();
            if (isResourceLocationContext(content, matcher.start())
                    && (!isVanillaNamespaceContext(content, matcher.start()) || generatedVanillaKeys.contains(key))) {
                matcher.appendReplacement(replaced, Matcher.quoteReplacement(replacements.get(key)));
            } else {
                matcher.appendReplacement(replaced, Matcher.quoteReplacement(key));
            }
        }
        matcher.appendTail(replaced);
        return replaced.toString();
    }

    static String replaceJavaIdentifierMap(String content, Map<String, String> replacements) {
        List<Map.Entry<String, String>> longestFirst = replacements.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getKey().length(), a.getKey().length())).toList();
        if (longestFirst.isEmpty())
            return content;
        String alternation = longestFirst.stream().map(entry -> Pattern.quote(entry.getKey()))
                .reduce((a, b) -> a + "|" + b).orElse("");
        Matcher matcher = Pattern.compile("\\b(" + alternation + ")\\b").matcher(content);
        StringBuffer replaced = new StringBuffer();
        while (matcher.find())
            matcher.appendReplacement(replaced, Matcher.quoteReplacement(replacements.get(matcher.group(1))));
        matcher.appendTail(replaced);
        return replaced.toString();
    }

    private static boolean isResourceLocationContext(String content, int stringLiteralStart) {
        String methodToken = enclosingMethodToken(content, stringLiteralStart);
        return methodToken.contains("ResourceLocation") || methodToken.contains("Identifier");
    }

    private static boolean isVanillaNamespaceContext(String content, int stringLiteralStart) {
        String methodToken = enclosingMethodToken(content, stringLiteralStart);
        String argumentsPrefix = enclosingArgumentsPrefix(content, stringLiteralStart);
        return methodToken.endsWith("parse") || methodToken.contains("withDefaultNamespace")
                || argumentsPrefix.contains("DEFAULT_NAMESPACE") || argumentsPrefix.contains("\"minecraft\"");
    }

    private static String enclosingMethodToken(String content, int stringLiteralStart) {
        List<Integer> invocationStarts = enclosingInvocationStarts(content, stringLiteralStart);
        for (int index = invocationStarts.size() - 1; index >= 0; index--) {
            String token = methodTokenAt(content, invocationStarts.get(index));
            if (!token.isEmpty())
                return token;
        }
        return "";
    }

    private static String enclosingArgumentsPrefix(String content, int stringLiteralStart) {
        List<Integer> invocationStarts = enclosingInvocationStarts(content, stringLiteralStart);
        for (int index = invocationStarts.size() - 1; index >= 0; index--) {
            int invocationStart = invocationStarts.get(index);
            if (!methodTokenAt(content, invocationStart).isEmpty())
                return content.substring(invocationStart, stringLiteralStart);
        }
        return "";
    }

    private static String methodTokenAt(String content, int invocationStart) {
        int tokenEnd = invocationStart - 1;
        while (tokenEnd >= 0 && Character.isWhitespace(content.charAt(tokenEnd)))
            tokenEnd--;
        int tokenStart = tokenEnd;
        while (tokenStart >= 0) {
            char c = content.charAt(tokenStart);
            if (!Character.isJavaIdentifierPart(c) && c != '.')
                break;
            tokenStart--;
        }
        return tokenEnd >= 0 ? content.substring(tokenStart + 1, tokenEnd + 1) : "";
    }

    private static boolean isEscaped(String content, int index) {
        int backslashes = 0;
        for (int cursor = index - 1; cursor >= 0 && content.charAt(cursor) == '\\'; cursor--)
            backslashes++;
        return backslashes % 2 != 0;
    }

    private static List<Integer> enclosingInvocationStarts(String content, int stringLiteralStart) {
        List<Integer> invocations = new ArrayList<>();
        boolean inString = false;
        boolean inTextBlock = false;
        boolean inChar = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;
        boolean escaped = false;
        for (int index = 0; index < stringLiteralStart; index++) {
            char c = content.charAt(index);
            char next = index + 1 < stringLiteralStart ? content.charAt(index + 1) : '\0';
            char nextNext = index + 2 < stringLiteralStart ? content.charAt(index + 2) : '\0';
            if (inLineComment) {
                if (c == '\n')
                    inLineComment = false;
                continue;
            }
            if (inBlockComment) {
                if (c == '*' && next == '/') {
                    inBlockComment = false;
                    index++;
                }
                continue;
            }
            if (inTextBlock) {
                if (c == '"' && next == '"' && nextNext == '"' && !isEscaped(content, index)) {
                    inTextBlock = false;
                    index += 2;
                }
                continue;
            }
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (inChar) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '\'') {
                    inChar = false;
                }
                continue;
            }
            if (c == '/' && next == '/') {
                inLineComment = true;
                index++;
                continue;
            }
            if (c == '/' && next == '*') {
                inBlockComment = true;
                index++;
                continue;
            }
            if (c == '"' && next == '"' && nextNext == '"') {
                inTextBlock = true;
                index += 2;
                continue;
            }
            if (c == '"') {
                inString = true;
                continue;
            }
            if (c == '\'') {
                inChar = true;
                continue;
            }
            if (c == '(') {
                invocations.add(index);
            } else if (c == ')' && !invocations.isEmpty()) {
                invocations.remove(invocations.size() - 1);
            }
        }
        return invocations;
    }

    private static String readTextFileOrNull(File file) {
        if (!file.isFile() || file.length() > 10 * 1024 * 1024)
            return null;
        try {
            return Files.readString(file.toPath(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    private static void copyElementLocalization(MCreator mcreator, GeneratableElement original,
            GeneratableElement duplicate) {
        List<String> originalKeys = elementSpecificLocalizationKeys(mcreator, original);
        List<String> duplicateKeys = elementSpecificLocalizationKeys(mcreator, duplicate);
        if (originalKeys.isEmpty() || duplicateKeys.isEmpty())
            return;

        String originalRegistryName = original.getModElement().getRegistryName();
        String duplicateRegistryName = duplicate.getModElement().getRegistryName();
        String originalName = original.getModElement().getName();
        String duplicateName = duplicate.getModElement().getName();
        Map<String, String> keyMap = new LinkedHashMap<>();
        for (String duplicateKey : duplicateKeys) {
            String originalKey = replaceLastOccurrence(duplicateKey, duplicateRegistryName, originalRegistryName);
            originalKey = replaceLastOccurrence(originalKey, duplicateName, originalName);
            originalKey = replaceLastOccurrence(originalKey, lowercaseFirst(duplicateName), lowercaseFirst(originalName));
            if (originalKeys.contains(originalKey))
                keyMap.put(originalKey, duplicateKey);
        }

        AtomicReference<Boolean> copied = new AtomicReference<>(false);
        ThreadUtil.runOnSwingThreadAndWait(() -> {
            for (LinkedHashMap<String, String> languageEntries : mcreator.getWorkspace().getLanguageMap().values()) {
                for (Map.Entry<String, String> entry : keyMap.entrySet()) {
                    String value = languageEntries.get(entry.getKey());
                    if (value != null) {
                        languageEntries.put(entry.getValue(), value);
                        copied.set(true);
                    }
                }
            }
            if (copied.get())
                mcreator.getWorkspace().markDirty();
        });
    }

    private static Map<String, LinkedHashMap<String, String>> snapshotLocalizations(Workspace workspace) {
        AtomicReference<Map<String, LinkedHashMap<String, String>>> snapshot = new AtomicReference<>();
        ThreadUtil.runOnSwingThreadAndWait(() -> {
            Map<String, LinkedHashMap<String, String>> copy = new LinkedHashMap<>();
            workspace.getLanguageMap().forEach((language, entries) -> copy.put(language, new LinkedHashMap<>(entries)));
            snapshot.set(copy);
        });
        return snapshot.get();
    }

    private static void restoreLocalizations(Workspace workspace,
            Map<String, LinkedHashMap<String, String>> snapshot) {
        ThreadUtil.runOnSwingThreadAndWait(() -> {
            workspace.getLanguageMap().clear();
            snapshot.forEach((language, entries) -> workspace.getLanguageMap().put(language, new LinkedHashMap<>(entries)));
            workspace.markDirty();
        });
    }

    private static List<String> elementSpecificLocalizationKeys(MCreator mcreator, GeneratableElement element) {
        String registryName = element.getModElement().getRegistryName();
        Pattern registryToken = Pattern.compile("(?<![a-z0-9_])" + Pattern.quote(registryName) + "(?![a-z0-9_])");
        return mcreator.getGenerator().getElementLocalizationKeys(element).stream()
                .filter(key -> registryToken.matcher(key).find()).toList();
    }

    static String replaceLastOccurrence(String value, String target, String replacement) {
        if (target == null || target.isEmpty())
            return value;
        int index = value.lastIndexOf(target);
        if (index < 0)
            return value;
        return value.substring(0, index) + replacement + value.substring(index + target.length());
    }

    private static String lowercaseFirst(String value) {
        if (value == null || value.isEmpty())
            return value;
        return Character.toLowerCase(value.charAt(0)) + value.substring(1);
    }

    private static List<String> initClassSuffixes(ModElementType<?> type) {
        if (type == ModElementType.BLOCK || type == ModElementType.PLANT)
            return List.of("Blocks");
        if (type == ModElementType.ITEM || type == ModElementType.TOOL)
            return List.of("Items");
        if (type == ModElementType.PROJECTILE || type == ModElementType.LIVINGENTITY)
            return List.of("Entities");
        if (type == ModElementType.SPECIALENTITY)
            return List.of("Entities", "Items");
        if (type == ModElementType.ATTRIBUTE)
            return List.of("Attributes");
        if (type == ModElementType.FEATURE)
            return List.of("Features", "FeatureTypes");
        if (type == ModElementType.FLUID)
            return List.of("Blocks", "Fluids");
        if (type == ModElementType.GAMERULE)
            return List.of("GameRules");
        if (type == ModElementType.GUI)
            return List.of("Menus");
        if (type == ModElementType.KEYBIND)
            return List.of("KeyMappings");
        if (type == ModElementType.PARTICLE)
            return List.of("ParticleTypes");
        if (type == ModElementType.POTION)
            return List.of("Potions");
        if (type == ModElementType.POTIONEFFECT)
            return List.of("MobEffects");
        if (type == ModElementType.TAB)
            return List.of("Tabs");
        if (type == ModElementType.VILLAGERPROFESSION)
            return List.of("VillagerProfessions");
        return List.of();
    }

    private static List<String> exactInitClassSuffixes(GeneratableElement element) {
        List<String> suffixes = new ArrayList<>(initClassSuffixes(element.getModElement().getType()));
        ModElementType<?> type = element.getModElement().getType();
        if (type == ModElementType.BLOCK && element instanceof net.mcreator.element.types.Block block) {
            if (block.hasBlockItem)
                suffixes.add("Items");
            if (block.hasInventory)
                suffixes.add("BlockEntities");
        }
        if (type == ModElementType.PLANT && element instanceof net.mcreator.element.types.Plant plant) {
            if (plant.hasBlockItem)
                suffixes.add("Items");
            if (plant.hasTileEntity)
                suffixes.add("BlockEntities");
        }
        if (type == ModElementType.DIMENSION && element instanceof net.mcreator.element.types.Dimension dimension
                && dimension.hasIgniter())
            suffixes.add("Items");
        return suffixes;
    }

    static String replaceQualifiedRegistryConstant(String content, String javaModName, String initClassSuffix,
            String originalConstant, String duplicateConstant) {
        Pattern constant = Pattern.compile("\\b" + Pattern.quote(javaModName + initClassSuffix) + "\\."
                + Pattern.quote(originalConstant) + "\\b");
        return constant.matcher(content).replaceAll(Matcher.quoteReplacement(
                javaModName + initClassSuffix + "." + duplicateConstant));
    }

    private static String wallRegistryName(String registryName) {
        if (registryName.endsWith("hanging_sign"))
            return registryName.substring(0, registryName.length() - 12) + "wall_hanging_sign";
        if (registryName.endsWith("sign"))
            return registryName.substring(0, registryName.length() - 4) + "wall_sign";
        return "wall_" + registryName;
    }

    private static Map<String, List<String>> initClassConstantSuffixes(GeneratableElement element) {
        ModElementType<?> type = element.getModElement().getType();
        if (type == ModElementType.BLOCK && element instanceof net.mcreator.element.types.Block block
                && ("Sign".equals(block.blockBase) || "HangingSign".equals(block.blockBase)))
            return Map.of("WoodTypes", List.of("_WOOD_TYPE"));
        if (type == ModElementType.ARMOR && element instanceof net.mcreator.element.types.Armor armor) {
            List<String> pieces = new ArrayList<>();
            if (armor.enableHelmet)
                pieces.add("_HELMET");
            if (armor.enableBody)
                pieces.add("_CHESTPLATE");
            if (armor.enableLeggings)
                pieces.add("_LEGGINGS");
            if (armor.enableBoots)
                pieces.add("_BOOTS");
            return pieces.isEmpty() ? Map.of() : Map.of("Items", pieces);
        }
        if (type == ModElementType.LIVINGENTITY && element instanceof net.mcreator.element.types.LivingEntity entity) {
            Map<String, List<String>> suffixes = new LinkedHashMap<>();
            if (entity.hasSpawnEgg)
                suffixes.put("Items", List.of("_SPAWN_EGG"));
            if (entity.hasCustomProjectile())
                suffixes.put("Entities", List.of("_PROJECTILE"));
            return suffixes;
        }
        if (type == ModElementType.DIMENSION && element instanceof net.mcreator.element.types.Dimension dimension
                && dimension.enablePortal)
            return Map.of("Blocks", List.of("_PORTAL"));
        if (type == ModElementType.SPECIALENTITY)
            return Map.of("BoatTypes", List.of("_TYPE"));
        if (type == ModElementType.KEYBIND)
            return Map.of("KeyMappings", List.of("_LASTPRESS"));
        if (type == ModElementType.FLUID && element instanceof net.mcreator.element.types.Fluid fluid) {
            Map<String, List<String>> suffixes = new LinkedHashMap<>();
            suffixes.put("FluidTypes", List.of("_TYPE"));
            if (fluid.generateBucket)
                suffixes.put("Items", List.of("_BUCKET"));
            return suffixes;
        }
        return Map.of();
    }


    private static void copyLockedElementCode(MCreator mcreator, GeneratableElement original,
            GeneratableElement duplicate) throws Exception {
        List<GeneratorTemplate> originalFiles = mcreator.getGenerator().getModElementGeneratorTemplatesList(original);
        List<GeneratorTemplate> duplicateFiles = mcreator.getGenerator().getModElementGeneratorTemplatesList(duplicate);
        Map<File, File> filePairs = new LinkedHashMap<>();
        Map<String, String> identifierReplacements = new LinkedHashMap<>();

        for (GeneratorTemplate originalTemplate : originalFiles) {
            File originalFile = originalTemplate.getFile();
            File duplicateFile = null;
            for (GeneratorTemplate candidate : duplicateFiles) {
                if (candidate.getTemplateIdentifier().equals(originalTemplate.getTemplateIdentifier())) {
                    duplicateFile = candidate.getFile();
                    break;
                }
            }
            if (duplicateFile != null && originalFile.isFile()) {
                filePairs.put(originalFile, duplicateFile);
                if (originalFile.getName().endsWith(".java") && duplicateFile.getName().endsWith(".java")) {
                    String originalClass = originalFile.getName().substring(0, originalFile.getName().length() - 5);
                    String duplicateClass = duplicateFile.getName().substring(0, duplicateFile.getName().length() - 5);
                    if (!originalClass.equals(duplicateClass))
                        identifierReplacements.put(originalClass, duplicateClass);
                }
            }
        }

        List<Map.Entry<String, String>> replacements = identifierReplacements.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getKey().length(), a.getKey().length())).toList();
        String modid = original.getModElement().getWorkspaceSettings().getModID();
        String javaModName = original.getModElement().getWorkspaceSettings().getJavaModName();
        String originalRegistryName = original.getModElement().getRegistryName();
        String duplicateRegistryName = duplicate.getModElement().getRegistryName();
        String originalRegistryNameUpper = original.getModElement().getRegistryNameUpper();
        String duplicateRegistryNameUpper = duplicate.getModElement().getRegistryNameUpper();

        for (Map.Entry<File, File> pair : filePairs.entrySet()) {
            File originalFile = pair.getKey();
            File duplicateFile = pair.getValue();
            boolean rewriteAssociatedBlockLoot = originalFiles.stream()
                    .map(template -> template.getFile().getPath().replace('\\', '/'))
                    .anyMatch(path -> path.endsWith("data/" + modid + "/loot_table/blocks/"
                            + originalRegistryName + ".json"));
            String content = readTextFileOrNull(originalFile);
            if (content != null) {
                String duplicateGeneratedContent = readTextFileOrNull(duplicateFile);
                String generatedContent = duplicateGeneratedContent == null ? "" : duplicateGeneratedContent;
                content = replaceResourceLocationLiterals(content, inferResourceLocationReplacements(
                        generatedContent, modid, originalRegistryName, duplicateRegistryName));
                content = replaceQuotedIdentifierLiterals(content, inferQuotedIdentifierReplacements(
                        generatedContent, originalRegistryName, duplicateRegistryName),
                        inferVanillaQuotedIdentifierKeys(generatedContent, originalRegistryName, duplicateRegistryName));
                if (originalFile.getName().endsWith(".java") && duplicateFile.getName().endsWith(".java")) {
                    content = replaceJavaResourceLocations(content, modid, originalRegistryName, duplicateRegistryName,
                            rewriteAssociatedBlockLoot);
                    Map<String, String> exactConstantReplacements = new LinkedHashMap<>();
                    for (String initializerSuffix : exactInitClassSuffixes(original)) {
                        exactConstantReplacements.put(javaModName + initializerSuffix + "." + originalRegistryNameUpper,
                                javaModName + initializerSuffix + "." + duplicateRegistryNameUpper);
                    }
                    if (original instanceof net.mcreator.element.types.Block originalBlock && originalBlock.isSign()) {
                        exactConstantReplacements.put(
                                javaModName + "Blocks." + originalBlock.getWallRegistryNameUpper(),
                                javaModName + "Blocks."
                                        + wallRegistryName(duplicateRegistryName).toUpperCase(Locale.ENGLISH));
                    }
                    for (Map.Entry<String, List<String>> initClass : initClassConstantSuffixes(original).entrySet()) {
                        for (String constantSuffix : initClass.getValue()) {
                            exactConstantReplacements.put(
                                    javaModName + initClass.getKey() + "." + originalRegistryNameUpper + constantSuffix,
                                    javaModName + initClass.getKey() + "." + duplicateRegistryNameUpper + constantSuffix);
                        }
                    }
                    if (original.getModElement().getType() == ModElementType.FLUID) {
                        exactConstantReplacements.put(
                                javaModName + "Fluids.FLOWING_" + originalRegistryNameUpper,
                                javaModName + "Fluids.FLOWING_" + duplicateRegistryNameUpper);
                    }
                    content = replaceQualifiedRegistryConstantMap(content, exactConstantReplacements);
                    content = replaceJavaIdentifierMap(content, identifierReplacements);
                }
                Files.writeString(duplicateFile.toPath(), content, StandardCharsets.UTF_8);
            } else {
                FileIO.copyFile(originalFile, duplicateFile);
            }
        }
    }

    interface ElementMutator {
        void mutate(GeneratableElement element) throws Exception;
    }

    static GEResult updateExistingElement(MCreator mcreator, ModElement modElement, ElementMutator mutator,
            @Nullable Consumer<String> validationLog) throws Exception {
        if (modElement.isCodeLocked())
            throw new IllegalArgumentException(
                    "Element code is locked; generated JSON cannot represent manual code edits. Unlock the code before using this tool.");
        GeneratableElement original = modElement.getGeneratableElement();
        if (original == null)
            throw new IllegalArgumentException("Element has no generatable data: " + modElement.getName());

        String originalJson = mcreator.getModElementManager().generatableElementToJSON(original);
        GeneratableElement working = mcreator.getModElementManager()
                .fromJSONtoGeneratableElement(originalJson, modElement, validationLog);
        mutator.mutate(working);
        String editedJson = mcreator.getModElementManager().generatableElementToJSON(working);
        try {
            GEResult result = deserializeValidateAndStore(mcreator, modElement, editedJson, validationLog);
            mcreator.getWorkspace().getHistoryManager().checkpoint("mod_element_edited", modElement.getName());
            return result;
        } catch (Exception e) {
            try {
                revertGeneratableElement(mcreator, original);
            } catch (Exception revertFailure) {
                e.addSuppressed(revertFailure);
            }
            throw e;
        }
    }

    private static void revertGeneratableElement(MCreator mcreator, GeneratableElement element) throws Exception {
        mcreator.getModElementManager().storeModElement(element);
        mcreator.getGenerator().generateBase(true);
        mcreator.getGenerator().generateElement(element, true);
        mcreator.getGenerator().generateBase(true);
        mcreator.getModElementManager().storeModElementPicture(element);
        element.getModElement().reinit(mcreator.getWorkspace());
        mcreator.getWorkspace().markDirty();
        reloadUI(mcreator, element.getModElement());
    }

    static void removeNewElementAndRestoreBase(MCreator mcreator, ModElement modElement, Exception cause) {
        removeNewElementAndRestoreBase(mcreator, modElement, cause, null);
    }

    static void removeNewElementAndRestoreBase(MCreator mcreator, ModElement modElement, Exception cause,
            @Nullable Runnable afterRemovalBeforeBase) {
        mcreator.getWorkspace().removeModElement(modElement);
        if (afterRemovalBeforeBase != null) {
            try {
                afterRemovalBeforeBase.run();
            } catch (Exception rollbackFailure) {
                cause.addSuppressed(rollbackFailure);
            }
        }
        try {
            mcreator.getGenerator().generateBase(true);
        } catch (Exception rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
        ThreadUtil.runOnSwingThreadAndWait(mcreator::reloadWorkspaceTabContents);
    }

    static GEResult deserializeValidateAndStore(MCreator mcreator, ModElement modElement, String json,
            @Nullable Consumer<String> validationLog) throws Exception {
        return deserializeValidateAndStore(mcreator, modElement, json, validationLog, false);
    }

    static GEResult deserializeValidateAndStore(MCreator mcreator, ModElement modElement, String json,
            @Nullable Consumer<String> validationLog, boolean resetNamespacedName) throws Exception {
        GeneratableElement element = mcreator.getModElementManager()
                .fromJSONtoGeneratableElement(json, modElement, validationLog);
        if (resetNamespacedName && element instanceof NamespacedGeneratableElement namespaced)
            namespaced.name = RegistryNameFixer.fromCamelCase(modElement.getName());
        mcreator.getModElementManager().storeModElement(element);

        GEResult result = validateThroughUI(mcreator, element);
        element = result.generatableElement();
        if (element instanceof NamespacedGeneratableElement namespaced)
            validateNamespacedElementAvailable(mcreator.getWorkspace(), modElement, namespaced);
        mcreator.getModElementManager().storeModElement(element);

        mcreator.getGenerator().generateBase(true);
        mcreator.getGenerator().generateElement(element, true);
        // Base files can reference classes produced by the element templates. Regenerate them after
        // those files exist so import organization can resolve the new mod classes.
        mcreator.getGenerator().generateBase(true);
        mcreator.getModElementManager().storeModElementPicture(element);
        modElement.reinit(mcreator.getWorkspace());
        mcreator.getWorkspace().markDirty();
        reloadUI(mcreator, modElement);
        return result;
    }

    private static GEResult validateThroughUI(MCreator mcreator, GeneratableElement generatableElement) throws Exception {
        AtomicReference<ModElementGUI<?>> modElementGUIRef = new AtomicReference<>();
        ThreadUtil.runOnSwingThreadAndWait(() -> {
            ModElementGUI<?> modElementGUI = generatableElement.getModElement().getType()
                    .getModElementGUI(mcreator, generatableElement.getModElement(), true);
            modElementGUI.reloadDataLists();
            modElementGUIRef.set(modElementGUI);
        });

        ModElementGUI<?> modElementGUI = modElementGUIRef.get();
        try {
            if (modElementGUI instanceof IBlocklyPanelHolder panelHolder) {
                CountDownLatch latch = new CountDownLatch(1);
                Set<BlocklyPanel> blocklyPanels = new HashSet<>();
                panelHolder.addBlocklyChangedListener((blocklyPanel, jsEventTriggeredChange) -> {
                    if (jsEventTriggeredChange) {
                        blocklyPanels.add(blocklyPanel);
                        if (blocklyPanels.equals(panelHolder.getBlocklyPanels()))
                            latch.countDown();
                    }
                });
                panelHolder.forceLoadPanels();
                if (!latch.await(10, TimeUnit.SECONDS))
                    throw new Exception("BlocklyPanel(s) did not respond within 10 seconds");
            }

            AtomicReference<AggregatedValidationResult> validationResultRef = new AtomicReference<>();
            ThreadUtil.runOnSwingThreadAndWait(() -> validationResultRef.set(modElementGUI.validateAllPages()));
            AggregatedValidationResult validationResult = validationResultRef.get();

            List<String> errors = new ArrayList<>();
            List<ValidationResult> validationResults = validationResult.getGroupedValidationResults();
            for (ValidationResult result : validationResults) {
                if (result.type() == ValidationResult.Type.ERROR)
                    errors.add(result.message());
            }
            if (!errors.isEmpty())
                throw new Exception("Validation failed: " + String.join(", ", errors));

            AtomicReference<GeneratableElement> elementFromGUIRef = new AtomicReference<>();
            ThreadUtil.runOnSwingThreadAndWait(() -> {
                modElementGUI.afterGeneratableElementGenerated(true);
                elementFromGUIRef.set(modElementGUI.getElementFromGUI());
            });
            return new GEResult(elementFromGUIRef.get(), validationResults);
        } finally {
            ThreadUtil.runOnSwingThreadAndWait(modElementGUI::onViewClosed);
        }
    }

    private static void reloadUI(MCreator mcreator, ModElement element) {
        ThreadUtil.runOnSwingThreadAndWait(() -> {
            mcreator.reloadWorkspaceTabContents();
            MCreatorTabs.Tab currentTab = mcreator.getTabs().getCurrentTab();
            if (currentTab != null && currentTab.getContent() instanceof ModElementGUI<?> modElementGUI) {
                if (modElementGUI.getModElement().equals(element)) {
                    mcreator.getTabs().closeTab(currentTab);
                    modElementGUI = element.getType().getModElementGUI(mcreator, element, true);
                    if (modElementGUI != null)
                        modElementGUI.showView();
                }
            }
        });
    }

    static List<Map<String, Object>> validationSummary(List<ValidationResult> validationResults) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ValidationResult validationResult : validationResults) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("type", validationResult.type().toString());
            entry.put("message", validationResult.message());
            result.add(entry);
        }
        return result;
    }

    record GEResult(GeneratableElement generatableElement, List<ValidationResult> validationResults) {
    }
}
