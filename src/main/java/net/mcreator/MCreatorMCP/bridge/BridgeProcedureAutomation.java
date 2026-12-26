package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.blockly.BlocklyCompileNote;
import net.mcreator.blockly.InternalBlocksLoader;
import net.mcreator.blockly.data.DynamicBlockLoader;
import net.mcreator.blockly.data.ToolboxBlock;
import net.mcreator.blockly.data.Dependency;
import net.mcreator.blockly.java.BlocklyToProcedure;
import net.mcreator.element.BaseType;
import net.mcreator.element.GeneratableElement;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.procedure.LogicProcedure;
import net.mcreator.element.parts.procedure.NumberProcedure;
import net.mcreator.element.parts.procedure.Procedure;
import net.mcreator.element.parts.procedure.RetvalProcedure;
import net.mcreator.element.parts.procedure.StringListProcedure;
import net.mcreator.element.parts.procedure.StringProcedure;
import net.mcreator.element.util.AnnotationUtils;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.java.JavaConventions;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.blockly.BlocklyEditorType;
import net.mcreator.ui.mcp.tools.utils.ModElementNameValidation;
import net.mcreator.ui.modgui.ModElementGUI;
import net.mcreator.ui.procedure.AbstractProcedureSelector;
import net.mcreator.workspace.Workspace;
import net.mcreator.util.StringUtils;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.references.ReferencesFinder;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Canonical high-level procedure creation, attachment, and template orchestration.
 */
final class BridgeProcedureAutomation {

    private static final String DEFAULT_TRIGGER = "no_ext_trigger";

    private BridgeProcedureAutomation() {
    }

    static Map<String, Object> getEventProcedures(MCreator mcreator, String elementName) {
        Workspace workspace = mcreator.getWorkspace();
        ModElement modElement = requireElement(workspace, elementName, "elementName");
        GeneratableElement generatableElement = modElement.getGeneratableElement();
        if (generatableElement == null)
            throw new IllegalArgumentException("Element has no generatable data: " + modElement.getName());

        List<Map<String, Object>> events = new ArrayList<>();
        for (Field field : procedureFields(generatableElement.getClass())) {
            try {
                field.setAccessible(true);
                Object value = field.get(generatableElement);
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("eventType", field.getName());
                entry.put("fieldType", field.getType().getSimpleName());
                entry.put("declaringClass", field.getDeclaringClass().getSimpleName());
                if (value instanceof Procedure procedure) {
                    String procedureName = procedure.getName();
                    entry.put("procedureName", procedureName);
                    if (procedure instanceof RetvalProcedure<?> retvalProcedure)
                        entry.put("fixedValue", retvalProcedure.getFixedValue());
                    ModElement procedureElement = procedureName == null ? null : workspace.getModElementByName(procedureName);
                    boolean exists = procedureElement != null && procedureElement.getType() == ModElementType.PROCEDURE;
                    entry.put("procedureExists", exists);
                    if (exists) {
                        entry.put("procedureReturnType", returnTypeName(workspace, procedureElement));
                        entry.put("procedureDependencies", dependencyDescriptions(workspace, procedureElement));
                        GeneratableElement procedureGE = procedureElement.getGeneratableElement();
                        if (procedureGE instanceof net.mcreator.element.types.Procedure procedureData)
                            entry.put("procedureXml", procedureData.procedurexml);
                    }
                } else {
                    entry.put("procedureName", null);
                    entry.put("procedureExists", false);
                }
                events.add(entry);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("Could not inspect procedure field " + field.getName(), e);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("elementName", modElement.getName());
        result.put("elementType", modElement.getType().getRegistryName());
        result.put("events", events);
        result.put("eventCount", events.size());
        return result;
    }

    static Map<String, Object> updateEventProcedure(MCreator mcreator, String elementName, String eventType,
            @Nullable String procedureNameInput, @Nullable String xml, boolean createIfMissing, boolean clear)
            throws Exception {
        return updateEventProcedure(mcreator, elementName, eventType, procedureNameInput, xml, createIfMissing, clear, null);
    }

    private static Map<String, Object> updateEventProcedure(MCreator mcreator, String elementName, String eventType,
            @Nullable String procedureNameInput, @Nullable String xml, boolean createIfMissing, boolean clear,
            @Nullable List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        if (clear && (procedureNameInput != null && !procedureNameInput.isBlank() || xml != null && !xml.isBlank()))
            throw new IllegalArgumentException("clear=true cannot be combined with procedureName or xml");
        if (!clear && (procedureNameInput == null || procedureNameInput.isBlank()))
            throw new IllegalArgumentException("procedureName is required unless clear=true");

        Workspace workspace = mcreator.getWorkspace();
        ModElement target = requireElement(workspace, elementName, "elementName");
        GeneratableElement targetGE = target.getGeneratableElement();
        if (targetGE == null)
            throw new IllegalArgumentException("Element has no generatable data: " + target.getName());
        Field eventField = requireProcedureField(targetGE.getClass(), eventType, target.getName());

        if (clear) {
            List<String> validationLog = new ArrayList<>();
            BridgeElementLifecycle.GEResult result = attachProcedure(mcreator, target, eventField, null, validationLog);
            Map<String, Object> response = baseAttachmentResponse(target, eventField, null, false, false, result, validationLog);
            response.put("cleared", true);
            return response;
        }

        String requestedName = stripCustomPrefix(procedureNameInput.trim());
        ModElement procedureElement = workspace.getModElementByName(requestedName);
        boolean existed = procedureElement != null;
        boolean created = false;
        boolean procedureUpdated = false;
        String originalXml = null;
        String procedureName = requestedName;
        ProcedureAnalysis analysis;

        if (procedureElement == null) {
            if (!createIfMissing)
                throw new IllegalArgumentException("Procedure element does not exist: " + requestedName
                        + "; pass createIfMissing=true or use mcpext_create_procedure_and_attach");
            String newName = ModElementNameValidation.normalizeAndValidateName(workspace, requestedName);
            List<BridgeElementCreation.CreatedElement> procedureHolder = new ArrayList<>();
            Map<String, Object> createResult = createProcedureElement(mcreator, newName,
                    xml == null || xml.isBlank() ? defaultProcedureXml() : xml, procedureHolder);
            procedureName = String.valueOf(createResult.get("elementName"));
            procedureElement = procedureHolder.get(0).modElement();
            if (createdElements != null && !BridgeElementCreation.containsElementIdentity(createdElements, procedureElement))
                createdElements.add(procedureHolder.get(0));
            created = true;
            analysis = analyzeExistingProcedure(workspace, procedureElement);
        } else {
            requireProcedureElement(procedureElement, requestedName);
            if (xml != null && !xml.isBlank()) {
                net.mcreator.element.types.Procedure current = requireProcedureData(procedureElement);
                originalXml = current.procedurexml;
                analysis = analyzeProcedureXml(workspace, procedureElement, xml);
                procedureUpdated = true;
                updateProcedureElement(mcreator, procedureElement, xml);
            } else {
                analysis = analyzeExistingProcedure(workspace, procedureElement);
            }
        }

        List<String> validationLog = new ArrayList<>();
        try {
            validateReturnTypeCompatibility(eventField.getType(), analysis, procedureName, eventField.getName());
            validateEditorCompatibility(mcreator, target, eventField, analysis, procedureName);
            BridgeElementLifecycle.GEResult result = attachProcedure(mcreator, target, eventField, procedureName, validationLog);
            Map<String, Object> response = baseAttachmentResponse(target, eventField, procedureName, created,
                    procedureUpdated, result, validationLog);
            response.put("cleared", false);
            response.put("procedureExistedBefore", existed);
            response.put("procedureReturnType", analysis.returnType());
            response.put("procedureDependencies", analysis.dependencies());
            if (!analysis.warnings().isEmpty())
                response.put("procedureWarnings", analysis.warnings());
            return response;
        } catch (Exception e) {
            if (created && procedureElement != null) {
                BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, procedureElement, e);
            } else if (procedureUpdated && originalXml != null) {
                try {
                    analyzeProcedureXml(workspace, procedureElement, originalXml);
                    updateProcedureElement(mcreator, procedureElement, originalXml);
                } catch (Exception rollbackFailure) {
                    e.addSuppressed(rollbackFailure);
                }
            }
            throw e;
        }
    }

    static Map<String, Object> createProcedureAndAttach(MCreator mcreator, String procedureName, String elementName,
            String eventType, @Nullable String xml) throws Exception {
        return createProcedureAndAttach(mcreator, procedureName, elementName, eventType, xml, null);
    }

    static Map<String, Object> createProcedureAndAttach(MCreator mcreator, String procedureName, String elementName,
            String eventType, @Nullable String xml,
            @Nullable List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        if (procedureName == null || procedureName.isBlank())
            throw new IllegalArgumentException("procedureName must not be empty");
        String normalized = ModElementNameValidation.normalizeAndValidateName(mcreator.getWorkspace(), procedureName);
        if (mcreator.getWorkspace().getModElementByName(normalized) != null)
            throw new IllegalArgumentException("Procedure element already exists: " + normalized);
        return updateEventProcedure(mcreator, elementName, eventType, normalized, xml, true, false, createdElements);
    }

    static List<Map<String, Object>> listProcedureTemplates(MCreator mcreator) {
        Set<String> supportedBlocks = procedureBlocklyBlocks(mcreator.getWorkspace());
        List<Map<String, Object>> result = new ArrayList<>();
        for (TemplateSpec spec : templateSpecs().values()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("templateName", spec.name());
            entry.put("description", spec.description());
            entry.put("parameters", spec.parameters());
            entry.put("defaults", spec.defaults());
            entry.put("requiredBlocks", spec.requiredBlocks());
            entry.put("approximateDependencies", spec.dependencies());
            entry.put("supportedByGenerator", supportedBlocks != null && supportedBlocks.containsAll(spec.requiredBlocks()));
            result.add(entry);
        }
        return result;
    }

    static Map<String, Object> applyProcedureTemplate(MCreator mcreator, String elementName, String eventType,
            @Nullable String procedureName, String templateName, @Nullable Map<String, String> values,
            boolean overwriteExisting) throws Exception {
        return applyProcedureTemplate(mcreator, elementName, eventType, procedureName, templateName, values,
                overwriteExisting, null);
    }

    static Map<String, Object> applyProcedureTemplate(MCreator mcreator, String elementName, String eventType,
            @Nullable String procedureName, String templateName, @Nullable Map<String, String> values,
            boolean overwriteExisting, @Nullable List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (procedureName == null || procedureName.isBlank()) {
            Field field = requireProcedureField(requireElement(workspace, elementName, "elementName")
                    .getGeneratableElement().getClass(), eventType, elementName);
            procedureName = JavaConventions.convertToValidClassName(elementName + " " + StringUtils.uppercaseFirstLetter(field.getName())) + "Procedure";
        }
        procedureName = canonicalProcedureName(procedureName);
        boolean exists = workspace.getModElementByName(procedureName) != null;
        if (exists && !overwriteExisting)
            throw new IllegalArgumentException("Procedure element already exists: " + procedureName
                    + "; pass overwriteExisting=true to replace its Blockly XML");
        String xml = buildTemplateXml(workspace, templateName, values == null ? Map.of() : values);
        return updateEventProcedure(mcreator, elementName, eventType, procedureName, xml, true, false, createdElements);
    }

    private static Map<String, Object> baseAttachmentResponse(ModElement target, Field eventField,
            @Nullable String procedureName, boolean created, boolean procedureUpdated,
            BridgeElementLifecycle.GEResult result, List<String> validationLog) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("updated", true);
        response.put("elementName", target.getName());
        response.put("elementType", target.getType().getRegistryName());
        response.put("eventType", eventField.getName());
        response.put("fieldType", eventField.getType().getSimpleName());
        response.put("procedureName", procedureName);
        response.put("procedureCreated", created);
        response.put("procedureXmlUpdated", procedureUpdated);
        response.put("validationResults", BridgeElementLifecycle.validationSummary(result.validationResults()));
        if (!validationLog.isEmpty())
            response.put("jsonValidationNotes", validationLog);
        return response;
    }

    private static Map<String, Object> createProcedureElement(MCreator mcreator, String elementNameInput, String xml)
            throws Exception {
        return createProcedureElement(mcreator, elementNameInput, xml, null);
    }

    private static Map<String, Object> createProcedureElement(MCreator mcreator, String elementNameInput, String xml,
            @Nullable List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.PROCEDURE))
            throw new IllegalArgumentException("The active generator does not support procedure elements");
        String elementName = BridgeElementCreation.prepareNewElement(mcreator, elementNameInput, ModElementType.PROCEDURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.PROCEDURE);
        net.mcreator.element.types.Procedure procedure = new net.mcreator.element.types.Procedure(modElement);
        ProcedureAnalysis analysis = analyzeProcedureXml(workspace, modElement, xml);
        procedure.procedurexml = xml;
        procedure.skipDependencyNullCheck = false;

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("procedureReturnType", analysis.returnType());
        extra.put("procedureDependencies", analysis.dependencies());
        if (!analysis.warnings().isEmpty())
            extra.put("procedureWarnings", analysis.warnings());
        List<GeneratorFile> previewFiles = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, procedure, "procedure");
        BridgeElementCreation.rejectExistingGeneratedOutputs(workspace, previewFiles, "procedure");
        return BridgeElementCreation.storeNewElement(mcreator, modElement, procedure, extra, createdElements);
    }

    private static void updateProcedureElement(MCreator mcreator, ModElement procedureElement, String xml)
            throws Exception {
        List<String> validationLog = new ArrayList<>();
        Map<String, ModElement> callers = new HashMap<>();
        collectProcedureCallers(mcreator.getWorkspace(), procedureElement, callers, new java.util.HashSet<>());
        Map<String, CallerLocalizationSnapshot> localizationSnapshots = snapshotCallerLocalizations(mcreator, callers.values());
        try {
            BridgeElementLifecycle.updateExistingElement(mcreator, procedureElement, element -> {
                if (!(element instanceof net.mcreator.element.types.Procedure procedure))
                    throw new IllegalArgumentException("Element is not a procedure: " + procedureElement.getName());
                procedure.procedurexml = xml;
            }, validationLog::add);
            regenerateProcedureCallers(mcreator, procedureElement, new java.util.HashSet<>());
        } finally {
            restoreCallerLocalizations(mcreator.getWorkspace(), localizationSnapshots);
        }
    }

    private static void regenerateProcedureCallers(MCreator mcreator, ModElement procedure, Set<String> recursionLock)
            throws Exception {
        if (!recursionLock.add(procedure.getName()))
            return;
        try {
            for (ModElement caller : ReferencesFinder.searchModElementUsages(mcreator.getWorkspace(), procedure)) {
                GeneratableElement callerElement = caller.getGeneratableElement();
                if (caller.isCodeLocked() || callerElement == null)
                    continue;
                mcreator.getGenerator().generateElement(callerElement, true);
                if (caller.getType() == ModElementType.PROCEDURE)
                    regenerateProcedureCallers(mcreator, caller, recursionLock);
            }
        } finally {
            recursionLock.remove(procedure.getName());
        }
    }

    private static void collectProcedureCallers(Workspace workspace, ModElement procedure,
            Map<String, ModElement> callers, Set<String> recursionLock) {
        if (!recursionLock.add(procedure.getName()))
            return;
        try {
            for (ModElement caller : ReferencesFinder.searchModElementUsages(workspace, procedure)) {
                callers.putIfAbsent(caller.getName(), caller);
                if (caller.getType() == ModElementType.PROCEDURE)
                    collectProcedureCallers(workspace, caller, callers, recursionLock);
            }
        } finally {
            recursionLock.remove(procedure.getName());
        }
    }

    private record CallerLocalizationSnapshot(List<String> keys, Map<String, Map<String, String>> valuesByLanguage) {
    }

    private static Map<String, CallerLocalizationSnapshot> snapshotCallerLocalizations(MCreator mcreator,
            java.util.Collection<ModElement> callers) {
        Workspace workspace = mcreator.getWorkspace();
        Map<String, CallerLocalizationSnapshot> result = new HashMap<>();
        for (ModElement caller : callers) {
            GeneratableElement callerElement = caller.getGeneratableElement();
            if (callerElement == null)
                continue;
            List<String> keys = mcreator.getGenerator().getElementLocalizationKeys(callerElement);
            Map<String, Map<String, String>> valuesByLanguage = new HashMap<>();
            for (Map.Entry<String, LinkedHashMap<String, String>> language : workspace.getLanguageMap().entrySet()) {
                Map<String, String> values = new HashMap<>();
                for (String key : keys) {
                    if (language.getValue().containsKey(key))
                        values.put(key, language.getValue().get(key));
                }
                valuesByLanguage.put(language.getKey(), values);
            }
            result.put(caller.getName(), new CallerLocalizationSnapshot(keys, valuesByLanguage));
        }
        return result;
    }

    private static void restoreCallerLocalizations(Workspace workspace,
            Map<String, CallerLocalizationSnapshot> snapshots) {
        for (CallerLocalizationSnapshot snapshot : snapshots.values()) {
            for (Map.Entry<String, LinkedHashMap<String, String>> language : workspace.getLanguageMap().entrySet()) {
                Map<String, String> values = snapshot.valuesByLanguage().getOrDefault(language.getKey(), Map.of());
                for (String key : snapshot.keys()) {
                    if (values.containsKey(key))
                        language.getValue().put(key, values.get(key));
                    else
                        language.getValue().remove(key);
                }
            }
        }
    }

    private static String canonicalProcedureName(String name) {
        if (name == null || name.isBlank())
            throw new IllegalArgumentException("procedureName must be provided");
        String canonical = JavaConventions.convertToValidClassName(name.trim());
        if (canonical == null || canonical.isEmpty())
            throw new IllegalArgumentException("Invalid mod element name");
        if (!JavaConventions.isValidJavaIdentifier(canonical))
            throw new IllegalArgumentException("Invalid mod element name: not a valid Java identifier");
        if (JavaConventions.isStringReservedJavaWord(canonical))
            throw new IllegalArgumentException("Invalid mod element name: contains reserved Java keyword");
        if (net.mcreator.ui.validation.validators.JavaMemberNameValidator.VANILLA_NAMES.contains(canonical))
            throw new IllegalArgumentException(
                    "Invalid mod element name: do not use vanilla names, this can cause build problems");
        if (JavaConventions.containsInvalidJavaNameCharacters(canonical))
            throw new IllegalArgumentException("Invalid mod element name: contains characters that are not allowed");
        if (!StringUtils.isUppercaseLetter(canonical.charAt(0)))
            throw new IllegalArgumentException(
                    "Invalid mod element name: must start with an uppercase letter (CamelCase)");
        return canonical;
    }

    private static void validateEditorCompatibility(MCreator mcreator, ModElement target, Field eventField,
            ProcedureAnalysis analysis, String procedureName) throws Exception {
        ProcedureSelectorContext selectorContext = procedureSelectorContext(mcreator, target, eventField);
        String expectedReturnType = selectorContext.returnType();
        if (expectedReturnType != null && !expectedReturnType.equals(analysis.returnType())
                && !(selectorContext.returnTypeOptional() && "none".equals(analysis.returnType()))) {
            throw new IllegalArgumentException("Event '" + eventField.getName() + "' requires a " + expectedReturnType
                    + "-returning procedure, but " + procedureName + " returns " + analysis.returnType()
                    + (selectorContext.returnTypeOptional() ? " (a non-returning procedure is also allowed)" : ""));
        }

        Set<Dependency> provided = selectorContext.dependencies();
        List<String> missing = new ArrayList<>();
        for (String dependencyDescription : analysis.dependencies()) {
            int separator = dependencyDescription.indexOf(':');
            Dependency dependency = separator >= 0 ?
                    new Dependency(dependencyDescription.substring(0, separator), dependencyDescription.substring(separator + 1)) :
                    new Dependency(dependencyDescription, "");
            if (!provided.contains(dependency))
                missing.add(dependency.name());
        }
        if (!missing.isEmpty()) {
            List<String> providedNames = provided.stream().map(Dependency::name).sorted().toList();
            throw new IllegalArgumentException("Procedure dependencies are not available on event '" + eventField.getName()
                    + "'; missing: " + String.join(", ", missing) + "; provided by this event: "
                    + String.join(", ", providedNames));
        }
    }

    private record ProcedureSelectorContext(Set<Dependency> dependencies, @Nullable String returnType,
            boolean returnTypeOptional) {
    }

    private static ProcedureSelectorContext procedureSelectorContext(MCreator mcreator, ModElement target, Field eventField)
            throws Exception {
        AtomicReference<ModElementGUI<?>> guiReference = new AtomicReference<>();
        AtomicReference<Exception> creationFailure = new AtomicReference<>();
        BridgeWorkspaceMaintenance.runOnEdt(() -> {
            try {
                ModElementGUI<?> gui = target.getType().getModElementGUI(mcreator, target, true);
                gui.reloadDataLists();
                guiReference.set(gui);
            } catch (Exception e) {
                creationFailure.set(e);
            }
        });
        if (creationFailure.get() != null)
            throw creationFailure.get();
        ModElementGUI<?> gui = guiReference.get();
        if (gui == null)
            throw new IllegalArgumentException("Could not inspect editor dependencies for " + target.getName());
        try {
            for (Field guiField : allFields(gui.getClass())) {
                if (!guiField.getName().equalsIgnoreCase(eventField.getName())
                        || !AbstractProcedureSelector.class.isAssignableFrom(guiField.getType()))
                    continue;
                guiField.setAccessible(true);
                Object selector = guiField.get(gui);
                if (!(selector instanceof AbstractProcedureSelector))
                    continue;
                Field dependenciesField = AbstractProcedureSelector.class.getDeclaredField("providedDependencies");
                dependenciesField.setAccessible(true);
                Object value = dependenciesField.get(selector);
                if (value instanceof Set<?> dependencies) {
                    Set<Dependency> result = new java.util.HashSet<>();
                    for (Object dependency : dependencies) {
                        if (dependency instanceof Dependency dep)
                            result.add(dep);
                    }
                    Field returnTypeField = AbstractProcedureSelector.class.getDeclaredField("returnType");
                    returnTypeField.setAccessible(true);
                    Object returnTypeValue = returnTypeField.get(selector);
                    String returnType = returnTypeValue instanceof net.mcreator.workspace.elements.VariableType variableType ?
                            variableType.getName().toLowerCase(Locale.ENGLISH) : null;
                    Field optionalField = AbstractProcedureSelector.class.getDeclaredField("returnTypeOptional");
                    optionalField.setAccessible(true);
                    return new ProcedureSelectorContext(result, returnType, optionalField.getBoolean(selector));
                }
            }
            throw new IllegalArgumentException("Could not verify dependencies for event '" + eventField.getName()
                    + "' because no matching editor procedure selector was found");
        } catch (IllegalAccessException | NoSuchFieldException e) {
            throw new IllegalStateException("Could not inspect editor dependencies for event '" + eventField.getName() + "'", e);
        } finally {
            BridgeWorkspaceMaintenance.runOnEdt(gui::onViewClosed);
        }
    }

    private static List<Field> allFields(Class<?> type) {
        List<Field> result = new ArrayList<>();
        Class<?> current = type;
        while (current != null && current != Object.class) {
            Collections.addAll(result, current.getDeclaredFields());
            current = current.getSuperclass();
        }
        return result;
    }

    private static BridgeElementLifecycle.GEResult attachProcedure(MCreator mcreator, ModElement target, Field eventField,
            @Nullable String procedureName, List<String> validationLog) throws Exception {
        return BridgeElementLifecycle.updateExistingElement(mcreator, target, element -> {
            Field field = requireProcedureField(element.getClass(), eventField.getName(), target.getName());
            field.setAccessible(true);
            Procedure existing = field.get(element) instanceof Procedure procedure ? procedure : null;
            field.set(element, newProcedureReference(field.getType(), procedureName, existing));
        }, validationLog::add);
    }

    private static Procedure newProcedureReference(Class<?> type, @Nullable String name, @Nullable Procedure existing) {
        if (type == Procedure.class)
            return new Procedure(name);
        if (type == LogicProcedure.class) {
            boolean fixed = existing instanceof LogicProcedure logic && logic.getFixedValue() != null ? logic.getFixedValue() : false;
            return new LogicProcedure(name, fixed);
        }
        if (type == NumberProcedure.class) {
            double fixed = existing instanceof NumberProcedure number && number.getFixedValue() != null ? number.getFixedValue() : 0;
            return new NumberProcedure(name, fixed);
        }
        if (type == StringProcedure.class) {
            String fixed = existing instanceof StringProcedure string && string.getFixedValue() != null ? string.getFixedValue() : "";
            return new StringProcedure(name, fixed);
        }
        if (type == StringListProcedure.class) {
            List<String> fixed = existing instanceof StringListProcedure list && list.getFixedValue() != null ?
                    List.copyOf(list.getFixedValue()) : List.of();
            return new StringListProcedure(name, fixed);
        }
        throw new IllegalArgumentException("Unsupported procedure reference field type: " + type.getName());
    }

    private static void validateReturnTypeCompatibility(Class<?> fieldType, ProcedureAnalysis analysis,
            String procedureName, String eventType) {
        String expected = null;
        if (fieldType == LogicProcedure.class)
            expected = "logic";
        else if (fieldType == NumberProcedure.class)
            expected = "number";
        else if (fieldType == StringProcedure.class || fieldType == StringListProcedure.class)
            expected = "string";

        if (expected != null && !expected.equals(analysis.returnType()))
            throw new IllegalArgumentException("Event '" + eventType + "' requires a " + expected
                    + "-returning procedure, but " + procedureName + " returns " + analysis.returnType());
    }

    static ProcedureAnalysis analyzeExistingProcedure(Workspace workspace, ModElement procedureElement) {
        net.mcreator.element.types.Procedure procedure = requireProcedureData(procedureElement);
        return analyzeProcedureXml(workspace, procedureElement, procedure.procedurexml);
    }

    private static ProcedureAnalysis analyzeProcedureXml(Workspace workspace, ModElement modElement, String xml) {
        validateProcedureXmlStructure(workspace, xml);
        net.mcreator.element.types.Procedure procedure = new net.mcreator.element.types.Procedure(modElement);
        procedure.procedurexml = xml;
        BlocklyToProcedure blocklyToProcedure;
        try {
            blocklyToProcedure = procedure.getBlocklyToProcedure(new HashMap<>());
        } catch (Exception e) {
            throw new IllegalArgumentException("procedure XML could not be compiled by the active generator: "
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
            throw new IllegalArgumentException("procedure XML has Blockly compile errors: " + String.join("; ", errors));

        List<String> dependencies = new ArrayList<>();
        for (Dependency dependency : blocklyToProcedure.getDependencies())
            dependencies.add(dependency.name() + ":" + dependency.type());
        String returnType = blocklyToProcedure.getReturnType() == null ? "none" :
                blocklyToProcedure.getReturnType().getName().toLowerCase(Locale.ENGLISH);
        return new ProcedureAnalysis(returnType, dependencies, warnings);
    }

    private static void validateProcedureXmlStructure(Workspace workspace, String xml) {
        if (xml == null || xml.isBlank())
            throw new IllegalArgumentException("xml must not be blank when provided");
        Document document;
        try {
            document = BridgeDiagnostics.parseBlocklyXml(xml);
        } catch (Exception e) {
            throw new IllegalArgumentException("xml is not well-formed Blockly XML");
        }
        if (!"xml".equals(document.getDocumentElement().getTagName()))
            throw new IllegalArgumentException("procedure xml must use a Blockly <xml> root element");

        Element trigger = null;
        int topLevelBlocks = 0;
        NodeList children = document.getDocumentElement().getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node instanceof Element element && ("block".equals(element.getTagName()) || "shadow".equals(element.getTagName()))) {
                topLevelBlocks++;
                if ("event_trigger".equals(element.getAttribute("type")))
                    trigger = element;
            }
        }
        if (trigger == null || topLevelBlocks != 1)
            throw new IllegalArgumentException("procedure xml must contain exactly one top-level event_trigger block");
        String triggerValue = null;
        for (Element field : directChildren(trigger, "field")) {
            if ("trigger".equals(field.getAttribute("name")))
                triggerValue = field.getTextContent();
        }
        if (triggerValue == null || triggerValue.isBlank())
            throw new IllegalArgumentException("event_trigger requires a non-empty trigger field");

        Set<String> supportedBlocks = procedureBlocklyBlocks(workspace);
        if (supportedBlocks == null || supportedBlocks.isEmpty())
            throw new IllegalArgumentException("The active generator does not expose procedure Blockly blocks");
        validateBlockTypes(trigger, supportedBlocks);
    }

    private static Set<String> procedureBlocklyBlocks(Workspace workspace) {
        Set<String> generatorBlocks = workspace.getGeneratorStats().getBlocklyBlocks(BlocklyEditorType.PROCEDURE);
        if (generatorBlocks == null) {
            workspace.getGeneratorStats().addBlocklyFolder(workspace.getGenerator().getGeneratorConfiguration(),
                    BlocklyEditorType.PROCEDURE);
            generatorBlocks = workspace.getGeneratorStats().getBlocklyBlocks(BlocklyEditorType.PROCEDURE);
        }
        Set<String> supportedBlocks = new java.util.HashSet<>();
        if (generatorBlocks != null)
            supportedBlocks.addAll(generatorBlocks);
        supportedBlocks.addAll(InternalBlocksLoader.getAllInternalBlockTypeIDs());
        supportedBlocks.addAll(DynamicBlockLoader.getDynamicBlocks(BlocklyEditorType.PROCEDURE).stream()
                .filter(block -> block.shouldLoad(workspace.getGeneratorConfiguration()))
                .map(ToolboxBlock::getMachineName).toList());
        return supportedBlocks;
    }

    private static void validateBlockTypes(Element parent, Set<String> supportedBlocks) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (!(node instanceof Element element))
                continue;
            if ("block".equals(element.getTagName()) || "shadow".equals(element.getTagName())) {
                String type = element.getAttribute("type");
                if (!"event_trigger".equals(type) && !supportedBlocks.contains(type))
                    throw new IllegalArgumentException("procedure xml contains unsupported procedure block type: " + type);
            }
            validateBlockTypes(element, supportedBlocks);
        }
    }

    static String buildTemplateXml(Workspace workspace, String templateNameInput, Map<String, String> values) {
        if (templateNameInput == null || templateNameInput.isBlank())
            throw new IllegalArgumentException("templateName must not be empty");
        String templateName = templateNameInput.trim().toLowerCase(Locale.ROOT);
        TemplateSpec spec = templateSpecs().get(templateName);
        if (spec == null)
            throw new IllegalArgumentException("Unknown procedure template: " + templateName + "; available: "
                    + String.join(", ", templateSpecs().keySet()));

        String block;
        switch (templateName) {
        case "empty" -> {
            return wrapProcedure(null);
        }
        case "give_item" -> {
            String item = concreteItemReference(workspace, value(values, "item", "Items.DIAMOND"), "item");
            String amount = numberValue(values, "amount", "1", 0, 4096);
            block = "entity_add_item";
            return wrapProcedure(block(block,
                    value("item", "mcitem_all", field("value", item))
                            + value("amount", "math_number", field("NUM", amount))
                            + value("entity", "entity_from_deps", "")));
        }
        case "send_message", "message" -> {
            String message = value(values, "message", "Hello from MCreator");
            boolean actionBar = boolValue(values, "actbar", false);
            return wrapProcedure(block("entity_send_chat",
                    value("text", "text", field("TEXT", message))
                            + value("actbar", "logic_boolean", field("BOOL", actionBar ? "TRUE" : "FALSE"))
                            + value("entity", "entity_from_deps", "")));
        }
        case "execute_command" -> {
            String command = commandValue(values, "command", "say Hello");
            return wrapProcedure(block("execute_command", commandInputs(command)));
        }
        case "entity_execute_command" -> {
            String command = commandValue(values, "command", "say Hello");
            return wrapProcedure(block("entity_execute_command",
                    value("command", "text", field("TEXT", command)) + value("entity", "entity_from_deps", "")));
        }
        case "projectile_flying_execute_command" -> {
            String command = commandValue(values, "command", "say Hello");
            String nestedCommand = command.startsWith("/") ? command.substring(1) : command;
            String guardedCommand = "execute unless entity @s[nbt={inGround:1b}] at @s run " + nestedCommand;
            return wrapProcedure(block("entity_execute_command",
                    value("command", "text", field("TEXT", guardedCommand))
                            + value("entity", "immediate_source_entity_from_deps", "")));
        }
        case "kill_entity" -> {
            return wrapProcedure(block("entity_execute_command",
                    value("command", "text", field("TEXT", "kill")) + value("entity", "entity_from_deps", "")));
        }
        case "set_block" -> {
            String blockReference = concreteBlockReference(workspace, value(values, "block", "minecraft:stone"), "block");
            return wrapProcedure(block("block_add",
                    value("block", "mcitem_allblocks", field("value", blockReference)) + coordinateValues()));
        }
        case "spawn_entity" -> {
            String entity = entityReference(workspace, value(values, "entity", "minecraft:cow"), "entity");
            return wrapProcedure(block("spawn_entity", field("entity", entity) + coordinateValues()));
        }
        case "apply_potion" -> {
            String potion = effectReference(workspace, value(values, "potion", "minecraft:regeneration"), "potion");
            String level = numberValue(values, "level", "1", 0, 255);
            String duration = numberValue(values, "duration", "60", 1, 1000000);
            return wrapProcedure(block("entity_add_potion",
                    value("level", "math_number", field("NUM", level))
                            + value("duration", "math_number", field("NUM", duration))
                            + value("entity", "entity_from_deps", "") + field("potion", potion)));
        }
        case "explode" -> {
            String power = numberValue(values, "power", "2", 0, 1000);
            String mode = enumValue(values, "mode", "TNT", Set.of("TNT", "BLOCK", "MOB", "TRIGGER", "NONE"));
            return wrapProcedure(block("explode",
                    value("power", "math_number", field("NUM", power)) + coordinateValues() + field("mode", mode)));
        }
        case "play_sound" -> {
            String sound = soundReference(workspace, value(values, "sound", "entity.creeper.primed"), "sound");
            String volume = numberValue(values, "volume", "1", 0, 1000);
            String pitch = numberValue(values, "pitch", "1", 0, 2);
            String category = soundCategory(value(values, "category", "master"));
            return wrapProcedure(block("play_sound", coordinateValues()
                    + value("level", "math_number", field("NUM", volume))
                    + value("pitch", "math_number", field("NUM", pitch))
                    + field("soundcategory", category) + field("sound", sound)));
        }
        case "if_then" -> {
            boolean condition = boolValue(values, "condition", true);
            String actionCommand = commandValue(values, "actionCommand", "say condition met");
            String nested = block("execute_command", commandInputs(actionCommand));
            return wrapProcedure(block("controls_if",
                    value("IF0", "logic_boolean", field("BOOL", condition ? "TRUE" : "FALSE"))
                            + statement("DO0", nested)));
        }
        case "if_else" -> {
            boolean condition = boolValue(values, "condition", true);
            String thenCommand = commandValue(values, "thenCommand", "say yes");
            String elseCommand = commandValue(values, "elseCommand", "say no");
            return wrapProcedure(block("controls_if", "<mutation else=\"1\"></mutation>"
                    + value("IF0", "logic_boolean", field("BOOL", condition ? "TRUE" : "FALSE"))
                    + statement("DO0", block("execute_command", commandInputs(thenCommand)))
                    + statement("ELSE", block("execute_command", commandInputs(elseCommand)))));
        }
        case "repeat" -> {
            String times = numberValue(values, "times", "5", 1, 1000000);
            String repeatCommand = commandValue(values, "command", "say repeat");
            return wrapProcedure(block("controls_repeat_ext",
                    value("TIMES", "math_number", field("NUM", times))
                            + statement("DO", block("execute_command", commandInputs(repeatCommand)))));
        }
        default -> throw new IllegalArgumentException("Unsupported procedure template: " + templateName);
        }
    }

    private static Map<String, TemplateSpec> templateSpecs() {
        Map<String, TemplateSpec> specs = new LinkedHashMap<>();
        specs.put("empty", new TemplateSpec("empty", "Empty event-trigger procedure.", List.of(), List.of(), Map.of(), List.of()));
        specs.put("give_item", new TemplateSpec("give_item", "Give an item stack to the event entity.", List.of("entity"), List.of("item", "amount"),
                Map.of("item", "Items.DIAMOND", "amount", "1"), List.of("entity_add_item")));
        specs.put("send_message", new TemplateSpec("send_message", "Send a chat or action-bar message to the event entity.", List.of("entity"),
                List.of("message", "actbar"), Map.of("message", "Hello from MCreator", "actbar", "false"), List.of("entity_send_chat")));
        specs.put("message", specs.get("send_message").withName("message"));
        specs.put("execute_command", new TemplateSpec("execute_command", "Execute a server command at the event position.", List.of("world", "x", "y", "z"),
                List.of("command"), Map.of("command", "say Hello"), List.of("execute_command")));
        specs.put("entity_execute_command", new TemplateSpec("entity_execute_command", "Execute a server command as the event entity.", List.of("entity"),
                List.of("command"), Map.of("command", "say Hello"), List.of("entity_execute_command")));
        specs.put("projectile_flying_execute_command", new TemplateSpec("projectile_flying_execute_command",
                "Execute a server command as the projectile only while it is not embedded in a block.", List.of("immediatesourceentity"),
                List.of("command"), Map.of("command", "say Hello"), List.of("entity_execute_command")));
        specs.put("kill_entity", new TemplateSpec("kill_entity", "Kill the event entity by executing kill as that entity.", List.of("entity"),
                List.of(), Map.of(), List.of("entity_execute_command")));
        specs.put("set_block", new TemplateSpec("set_block", "Place a block at the event position.", List.of("world", "x", "y", "z"),
                List.of("block"), Map.of("block", "minecraft:stone"), List.of("block_add")));
        specs.put("spawn_entity", new TemplateSpec("spawn_entity", "Spawn an entity at the event position.", List.of("world", "x", "y", "z"),
                List.of("entity"), Map.of("entity", "minecraft:cow"), List.of("spawn_entity")));
        specs.put("apply_potion", new TemplateSpec("apply_potion", "Apply a potion effect to the event entity.", List.of("entity"),
                List.of("potion", "level", "duration"), Map.of("potion", "minecraft:regeneration", "level", "1", "duration", "60"),
                List.of("entity_add_potion")));
        specs.put("explode", new TemplateSpec("explode", "Create an explosion at the event position.", List.of("world", "x", "y", "z"),
                List.of("power", "mode"), Map.of("power", "2", "mode", "TNT"), List.of("explode")));
        specs.put("play_sound", new TemplateSpec("play_sound", "Play a sound at the event position.", List.of("world", "x", "y", "z"),
                List.of("sound", "volume", "pitch", "category"), Map.of("sound", "entity.creeper.primed", "volume", "1", "pitch", "1", "category", "master"),
                List.of("play_sound")));
        specs.put("if_then", new TemplateSpec("if_then", "Run a command only when a static boolean condition is true.", List.of("world", "x", "y", "z"),
                List.of("condition", "actionCommand"), Map.of("condition", "true", "actionCommand", "say condition met"), List.of("controls_if", "execute_command")));
        specs.put("if_else", new TemplateSpec("if_else", "Run one command when a static boolean condition is true and another when false.", List.of("world", "x", "y", "z"),
                List.of("condition", "thenCommand", "elseCommand"), Map.of("condition", "true", "thenCommand", "say yes", "elseCommand", "say no"),
                List.of("controls_if", "execute_command")));
        specs.put("repeat", new TemplateSpec("repeat", "Repeat a command a fixed number of times.", List.of("world", "x", "y", "z"),
                List.of("times", "command"), Map.of("times", "5", "command", "say repeat"), List.of("controls_repeat_ext", "execute_command")));
        return specs;
    }

    private record TemplateSpec(String name, String description, List<String> dependencies, List<String> parameters,
            Map<String, String> defaults, List<String> requiredBlocks) {
        TemplateSpec withName(String newName) {
            return new TemplateSpec(newName, description, dependencies, parameters, defaults, requiredBlocks);
        }
    }

    record ProcedureAnalysis(String returnType, List<String> dependencies, List<String> warnings) {
    }

    private static String defaultProcedureXml() {
        return AnnotationUtils.getBlocklyXMLDefaultValue(net.mcreator.element.types.Procedure.class, "procedurexml");
    }

    private static List<Field> procedureFields(Class<?> type) {
        List<Field> result = new ArrayList<>();
        Class<?> current = type;
        while (current != null && current != Object.class) {
            Collections.addAll(result, current.getDeclaredFields());
            current = current.getSuperclass();
        }
        result.removeIf(field -> Modifier.isStatic(field.getModifiers()) || !Procedure.class.isAssignableFrom(field.getType()));
        result.sort(Comparator.comparing(Field::getName));
        return result;
    }

    private static Field requireProcedureField(Class<?> type, String eventType, String elementName) {
        if (eventType == null || eventType.isBlank())
            throw new IllegalArgumentException("eventType must not be empty");
        Field exact = null;
        for (Field field : procedureFields(type)) {
            if (field.getName().equals(eventType))
                exact = field;
            if (field.getName().equalsIgnoreCase(eventType))
                return field;
        }
        throw new IllegalArgumentException("Event '" + eventType + "' not found or is not a direct procedure field on "
                + elementName + (exact == null ? "" : "; exact match was " + exact.getName()));
    }

    private static ModElement requireElement(Workspace workspace, String name, String field) {
        if (name == null || name.isBlank())
            throw new IllegalArgumentException(field + " must not be empty");
        ModElement element = workspace.getModElementByName(name.trim());
        if (element == null)
            throw new IllegalArgumentException("Element not found: " + name);
        return element;
    }

    private static void requireProcedureElement(ModElement element, String name) {
        if (element.getType() != ModElementType.PROCEDURE)
            throw new IllegalArgumentException("Referenced element is not a procedure: " + name);
    }

    private static net.mcreator.element.types.Procedure requireProcedureData(ModElement element) {
        requireProcedureElement(element, element.getName());
        if (!(element.getGeneratableElement() instanceof net.mcreator.element.types.Procedure procedure))
            throw new IllegalArgumentException("Procedure element has no generatable data: " + element.getName());
        return procedure;
    }

    private static String returnTypeName(Workspace workspace, ModElement procedureElement) {
        Object metadata = procedureElement.getMetadata("return_type");
        return metadata == null ? "none" : String.valueOf(metadata).toLowerCase(Locale.ENGLISH);
    }

    private static List<String> dependencyDescriptions(Workspace workspace, ModElement procedureElement) {
        List<String> result = new ArrayList<>();
        if (procedureElement.getGeneratableElement() instanceof net.mcreator.element.types.Procedure procedure) {
            for (Dependency dependency : procedure.getDependencies())
                result.add(dependency.name() + ":" + dependency.type());
        }
        return result;
    }

    private static String stripCustomPrefix(String value) {
        return value.startsWith(NameMapper.MCREATOR_PREFIX) ? value.substring(NameMapper.MCREATOR_PREFIX.length()) : value;
    }

    private static List<Element> directChildren(Element parent, String name) {
        List<Element> result = new ArrayList<>();
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element element && name.equals(element.getTagName()))
                result.add(element);
        }
        return result;
    }

    private static String wrapProcedure(@Nullable String contents) {
        String next = contents == null ? "" : "<next>" + contents + "</next>";
        return "<xml xmlns=\"https://developers.google.com/blockly/xml\"><block type=\"event_trigger\" deletable=\"false\" x=\"40\" y=\"40\"><field name=\"trigger\">"
                + DEFAULT_TRIGGER + "</field>" + next + "</block></xml>";
    }

    private static String block(String type, String body) {
        return "<block type=\"" + type + "\">" + body + "</block>";
    }

    private static String value(String name, String blockType, String inner) {
        return "<value name=\"" + name + "\">" + block(blockType, inner) + "</value>";
    }

    private static String statement(String name, String blockXml) {
        return "<statement name=\"" + name + "\">" + blockXml + "</statement>";
    }

    private static String field(String name, String value) {
        return "<field name=\"" + name + "\">" + escapeXml(value) + "</field>";
    }

    private static String coordinateValues() {
        return value("x", "coord_x", "") + value("y", "coord_y", "") + value("z", "coord_z", "");
    }

    private static String commandInputs(String command) {
        return value("command", "text", field("TEXT", command)) + coordinateValues();
    }

    private static String escapeXml(String value) {
        if (value == null)
            return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static String value(Map<String, String> values, String key, String defaultValue) {
        String value = values.get(key);
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    private static String commandValue(Map<String, String> values, String key, String defaultValue) {
        String command = value(values, key, defaultValue);
        if (command.isBlank())
            throw new IllegalArgumentException(key + " must not be blank");
        return command;
    }

    private static boolean boolValue(Map<String, String> values, String key, boolean defaultValue) {
        String raw = values.get(key);
        if (raw == null || raw.isBlank())
            return defaultValue;
        if ("true".equalsIgnoreCase(raw.trim()))
            return true;
        if ("false".equalsIgnoreCase(raw.trim()))
            return false;
        throw new IllegalArgumentException(key + " must be true or false");
    }

    private static String numberValue(Map<String, String> values, String key, String defaultValue, double min, double max) {
        String raw = value(values, key, defaultValue);
        double parsed;
        try {
            parsed = Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + " must be a number: " + raw);
        }
        if (!Double.isFinite(parsed) || parsed < min || parsed > max)
            throw new IllegalArgumentException(key + " must be a finite number between " + min + " and " + max);
        if (parsed == Math.rint(parsed))
            return String.valueOf((long) parsed);
        return Double.toString(parsed);
    }

    private static String enumValue(Map<String, String> values, String key, String defaultValue, Set<String> valid) {
        String raw = value(values, key, defaultValue).toUpperCase(Locale.ROOT);
        if (!valid.contains(raw))
            throw new IllegalArgumentException(key + " must be one of " + valid);
        return raw;
    }

    private static String concreteItemReference(Workspace workspace, String raw, String field) {
        String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, raw, field);
        if (normalized.isBlank() || normalized.startsWith("TAG:") || normalized.startsWith("EXTERNAL:"))
            throw new IllegalArgumentException(field + " must reference a concrete item, not air, tags, or external references");
        return normalized;
    }

    private static String concreteBlockReference(Workspace workspace, String raw, String field) {
        String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, raw, field, true);
        if (normalized.isBlank() || normalized.startsWith("TAG:") || normalized.startsWith("EXTERNAL:"))
            throw new IllegalArgumentException(field + " must reference a concrete block, not air, tags, or external references");
        if (normalized.startsWith("Items.")) {
            String blockKey = "Blocks." + normalized.substring("Items.".length());
            Map<String, DataListEntry> blocksitems = DataListLoader.loadDataMap("blocksitems");
            if (blocksitems != null && blocksitems.containsKey(blockKey))
                normalized = blockKey;
        }
        if (normalized.startsWith("Blocks."))
            return normalized;
        if (normalized.startsWith("CUSTOM:")) {
            ModElement element = workspace.getModElementByName(normalized.substring("CUSTOM:".length()));
            if (element != null) {
                try {
                    if (element.getBaseTypesProvided().contains(BaseType.BLOCK))
                        return normalized;
                } catch (Exception ignored) {
                }
            }
            throw new IllegalArgumentException(field + " must reference a block-providing custom element: " + raw);
        }
        throw new IllegalArgumentException(field + " must reference a block, not an item: " + raw);
    }

    private static String entityReference(Workspace workspace, String raw, String field) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.isEmpty())
            throw new IllegalArgumentException(field + " must not be empty");
        if (trimmed.startsWith("CUSTOM:")) {
            String name = trimmed.substring("CUSTOM:".length());
            ModElement element = workspace.getModElementByName(name);
            if (element != null) {
                try {
                    if (element.getBaseTypesProvided().contains(BaseType.ENTITY))
                        return "CUSTOM:" + element.getName();
                } catch (Exception ignored) {
                }
            }
            throw new IllegalArgumentException(field + " references a missing or non-entity custom element: " + raw);
        }
        List<DataListEntry> entries = ElementUtil.loadAllSpawnableEntities(workspace);
        for (DataListEntry entry : entries) {
            if (entry.getName().equalsIgnoreCase(trimmed))
                return entry.getName();
        }
        String path = trimmed.startsWith("minecraft:") ? trimmed.substring("minecraft:".length()) : trimmed;
        String reverse = reverseMappedDataListKey(workspace, entries, "entities", 2, path, true);
        if (reverse != null)
            return reverse;
        for (DataListEntry entry : entries) {
            String readable = entry.getReadableName() == null ? "" : entry.getReadableName().toLowerCase(Locale.ROOT).replace(' ', '_');
            if (path.equalsIgnoreCase(readable))
                return entry.getName();
        }
        throw new IllegalArgumentException(field + " entity reference not found: " + raw
                + "; use a datalist key such as EntityCow, minecraft:cow, or a custom entity");
    }

    static String effectReference(Workspace workspace, String raw, String field) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.isEmpty())
            throw new IllegalArgumentException(field + " must not be empty");
        List<DataListEntry> entries = ElementUtil.getAllEntriesFor(workspace, "effects");
        for (DataListEntry entry : entries) {
            if (entry.getName().equalsIgnoreCase(trimmed) || entry.getName().equalsIgnoreCase(stripCustomPrefix(trimmed)))
                return entry.getName();
        }
        String path = trimmed.startsWith("minecraft:") ? trimmed.substring("minecraft:".length()) : trimmed;
        String reverse = reverseMappedDataListKey(workspace, entries, "effects", 1, path, true);
        if (reverse != null)
            return reverse;
        throw new IllegalArgumentException(field + " potion effect reference not found: " + raw
                + "; use a datalist key such as REGENERATION or minecraft:regeneration");
    }

    private static String soundReference(Workspace workspace, String raw, String field) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.isEmpty())
            throw new IllegalArgumentException(field + " must not be empty");
        List<DataListEntry> entries = ElementUtil.getAllEntriesFor(workspace, "sounds");
        String normalized = trimmed.startsWith("minecraft:") ? trimmed.substring("minecraft:".length()) : trimmed;
        for (DataListEntry entry : entries) {
            if (entry.getName().equalsIgnoreCase(trimmed) || entry.getName().equalsIgnoreCase(normalized))
                return entry.getName();
        }
        throw new IllegalArgumentException(field + " sound reference not found: " + raw
                + "; use a sound key such as entity.creeper.primed or CUSTOM:<soundEvent>");
    }

    private static String soundCategory(String raw) {
        for (DataListEntry entry : DataListLoader.loadDataList("soundcategories")) {
            if (entry.getName().equalsIgnoreCase(raw))
                return entry.getName();
        }
        throw new IllegalArgumentException("category must be a valid sound category");
    }

    static @Nullable String reverseMappedDataListKey(Workspace workspace, List<DataListEntry> entries,
            String mappingSource, int registryIndex, String path, boolean allowMinecraftNamespace) {
        Map<?, ?> mapping = workspace.getGenerator().getMappings().getMapping(mappingSource);
        if (mapping == null)
            return null;
        Set<String> validKeys = new java.util.HashSet<>();
        for (DataListEntry entry : entries)
            validKeys.add(entry.getName());
        for (Map.Entry<?, ?> entry : mapping.entrySet()) {
            if (!(entry.getKey() instanceof String key) || !validKeys.contains(key) || !(entry.getValue() instanceof List<?> values))
                continue;
            if (values.size() <= registryIndex || !(values.get(registryIndex) instanceof String mapped))
                continue;
            if (path.equalsIgnoreCase(mapped) || (allowMinecraftNamespace && ("minecraft:" + path).equalsIgnoreCase(mapped)))
                return key;
        }
        return null;
    }
}
