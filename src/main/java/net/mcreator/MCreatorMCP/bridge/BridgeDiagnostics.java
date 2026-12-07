package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.GeneratableElement;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.util.GEValidator;
import net.mcreator.generator.mapping.MappableElement;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.references.ReferencesFinder;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.RandomAccessFile;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Workspace diagnostics shared by built-in MCP extension tools.
 */
final class BridgeDiagnostics {

    private BridgeDiagnostics() {
    }

    static Map<String, Object> validateElement(Workspace workspace, String elementName) {
        String cleanName = elementName == null ? "" : elementName.trim();
        if (cleanName.isEmpty()) {
            throw new IllegalArgumentException("elementName must not be empty");
        }
        ModElement element = workspace.getModElementByName(cleanName);
        if (element == null) {
            throw new IllegalArgumentException("Element not found: " + cleanName);
        }

        List<String> warnings = new ArrayList<>();
        List<String> automaticCorrections = new ArrayList<>();
        validateGeneratableElement(element, warnings, automaticCorrections);
        validateElementReferences(element, warnings,
                ReferencesFinder.searchBrokenReferences(workspace).get(element));

        Map<String, Object> result = baseValidationResult(warnings, automaticCorrections);
        result.put("elementName", element.getName());
        result.put("elementType", element.getType().getRegistryName());
        return result;
    }

    static Map<String, Object> validateWorkspace(Workspace workspace) {
        List<String> warnings = new ArrayList<>();
        List<String> automaticCorrections = new ArrayList<>();
        for (ModElement element : workspace.getModElements()) {
            validateGeneratableElement(element, warnings, automaticCorrections);
        }
        Map<ModElement, Set<String>> brokenReferences = ReferencesFinder.searchBrokenReferences(workspace);
        for (ModElement element : workspace.getModElements()) {
            validateElementReferences(element, warnings, brokenReferences.get(element));
        }

        return baseValidationResult(warnings, automaticCorrections);
    }

    private static void validateElementReferences(ModElement element, List<String> warnings,
            Set<String> canonicalBroken) {
        Set<String> brokenReferences = new TreeSet<>();
        if (canonicalBroken != null) {
            brokenReferences.addAll(canonicalBroken);
        }

        for (String brokenReference : brokenReferences) {
            if (!referenceAlreadyReported(element, warnings, brokenReference)) {
                warnings.add(element.getName() + ": broken reference " + brokenReference);
            }
        }
    }

    private static boolean referenceAlreadyReported(ModElement element, List<String> warnings, String brokenReference) {
        String warningPrefix = element.getName() + ": invalid reference ";
        for (String warning : warnings) {
            if (!warning.startsWith(warningPrefix)) {
                continue;
            }
            int referenceStart = warningPrefix.length();
            int referenceEnd = warning.indexOf(" in ", referenceStart);
            if (referenceEnd <= referenceStart) {
                continue;
            }
            String reportedReference = warning.substring(referenceStart, referenceEnd);
            if (brokenReference.equals(reportedReference) || ("CUSTOM:" + brokenReference).equals(reportedReference)
                    || reportedReference.startsWith("CUSTOM:" + brokenReference + ".")) {
                return true;
            }
        }
        return false;
    }

    private static Map<String, Object> baseValidationResult(List<String> warnings,
            List<String> automaticCorrections) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("valid", warnings.isEmpty());
        result.put("warningCount", warnings.size());
        result.put("warnings", warnings);
        result.put("automaticCorrectionCount", automaticCorrections.size());
        result.put("automaticCorrections", automaticCorrections);
        return result;
    }

    private static void validateGeneratableElement(ModElement element, List<String> warnings,
            List<String> automaticCorrections) {
        GeneratableElement generatable = element.getGeneratableElement();
        if (generatable == null) {
            warnings.add(element.getName() + ": missing generatable data");
            return;
        }

        try {
            GEValidator.validateAndTryToCorrect(generatable,
                    message -> automaticCorrections.add(element.getName() + ": " + message));
        } catch (Exception e) {
            warnings.add(element.getName() + ": validation error " + e.getMessage());
        }

        for (Field field : allFields(generatable.getClass())) {
            field.setAccessible(true);
            try {
                Object value = field.get(generatable);
                if (value instanceof TextureHolder textureHolder) {
                    if (!textureExists(textureHolder) && textureHolder.toString() != null
                            && !textureHolder.toString().isEmpty()) {
                        warnings.add(element.getName() + ": missing texture " + textureHolder);
                    }
                } else if (value instanceof MappableElement mappableElement) {
                    if (!mappableElement.isValidReference() && !mappableElement.isEmpty()) {
                        warnings.add(element.getName() + ": invalid reference "
                                + mappableElement.getUnmappedValue() + " in " + field.getName());
                    }
                } else if (value instanceof List<?> list) {
                    for (Object item : list) {
                        if (item instanceof MappableElement mappableElement
                                && !mappableElement.isValidReference() && !mappableElement.isEmpty()) {
                            warnings.add(element.getName() + ": invalid reference "
                                    + mappableElement.getUnmappedValue() + " in " + field.getName());
                        }
                    }
                }
            } catch (Exception ignored) {
                // Reflection is best-effort here; GEValidator remains the authoritative validation pass.
            }
        }
    }

    static Map<String, Object> diagnoseBuildErrors(Workspace workspace, String logName, int lines)
            throws FileNotFoundException {
        File workspaceFolder = workspace.getFolderManager().getWorkspaceFolder();
        File logFile = switch (logName.toLowerCase(Locale.ROOT)) {
            case "gradle" -> new File(workspaceFolder, "run/logs/gradle_runserver.log");
            case "debug" -> new File(workspaceFolder, "run/logs/debug.log");
            case "client" -> new File(workspaceFolder, "run/logs/client_run.log");
            default -> new File(workspaceFolder, "run/logs/latest.log");
        };
        if (!logFile.isFile()) {
            throw new FileNotFoundException("Log file not found: " + logFile);
        }

        List<String> tail = tailLog(logFile, lines);
        List<Map<String, Object>> errors = new ArrayList<>();
        for (String line : tail) {
            Map<String, Object> error = categorize(line);
            if (error != null) {
                errors.add(error);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("logFile", logFile.getAbsolutePath());
        result.put("scannedLines", tail.size());
        result.put("errorCount", errors.size());
        result.put("errors", errors);
        return result;
    }

    private static boolean textureExists(TextureHolder textureHolder) {
        for (TextureType type : TextureType.values()) {
            try {
                if (textureHolder.toFile(type).exists()) {
                    return true;
                }
            } catch (Exception ignored) {
                // Texture type resolution is best-effort for diagnostics.
            }
        }
        return false;
    }

    private static List<Field> allFields(Class<?> type) {
        List<Field> fields = new ArrayList<>();
        while (type != null && type != Object.class) {
            fields.addAll(Arrays.asList(type.getDeclaredFields()));
            type = type.getSuperclass();
        }
        return fields;
    }

    private static Map<String, Object> categorize(String line) {
        String category;
        String suggestion;
        if (line.contains("FreeMarker") || line.contains("TemplateException") || line.contains("?interpret")) {
            category = "freemarker";
            suggestion = "A mod element references a missing or invalid field. Regenerate code after fixing the element.";
        } else if (line.contains("InvalidReferenceException") || line.contains("undefined")) {
            category = "missing_reference";
            suggestion = "A template expects a field that is null. Add a default value for that element type.";
        } else if (line.contains("GEValidator") || line.contains("ValidationException")) {
            category = "validation";
            suggestion = "A mod element is missing a required field. Open the element or update its properties.";
        } else if (line.contains("Could not find") || line.contains("missing texture")
                || line.contains("Texture") && line.contains("not found")) {
            category = "missing_texture";
            suggestion = "Import or create the missing texture and regenerate code.";
        } else if (line.contains("recipe") && (line.contains("Parsing") || line.contains("Unknown")
                || line.contains("Invalid"))) {
            category = "recipe";
            suggestion = "Check recipe inputs/outputs reference valid existing items/blocks.";
        } else if (line.contains("java.net") || line.contains("Connection refused")
                || line.contains("RCON") && line.toLowerCase(Locale.ROOT).contains("fail")) {
            category = "network";
            suggestion = "Verify the server is running and RCON is enabled.";
        } else if (line.contains("/ERROR") || line.contains("Exception") || line.contains("Caused by")) {
            category = "general";
            suggestion = "Review the stack trace and the element that triggered it.";
        } else {
            return null;
        }

        Map<String, Object> error = new LinkedHashMap<>();
        error.put("category", category);
        error.put("suggestion", suggestion);
        error.put("line", line);
        return error;
    }

    private static List<String> tailLog(File logFile, int lines) {
        List<String> result = new ArrayList<>();
        try (RandomAccessFile raf = new RandomAccessFile(logFile, "r")) {
            long pos = raf.length() - 1;
            int count = 0;
            StringBuilder builder = new StringBuilder();
            while (pos >= 0 && count < lines) {
                raf.seek(pos);
                int ch = raf.read();
                if (ch == '\n') {
                    if (builder.length() > 0) {
                        result.add(builder.reverse().toString());
                        builder.setLength(0);
                        count++;
                    }
                } else if (ch != '\r') {
                    builder.append((char) ch);
                }
                pos--;
            }
            if (builder.length() > 0) {
                result.add(builder.reverse().toString());
            }
            Collections.reverse(result);
        } catch (Exception ignored) {
            // The caller receives the lines that could be read; missing files are rejected before this point.
        }
        return result;
    }
}
