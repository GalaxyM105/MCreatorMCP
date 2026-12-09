package net.mcreator.MCreatorMCP.bridge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import net.mcreator.java.JavaConventions;
import net.mcreator.plugin.PluginLoader;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Higher-level project file/configuration operations that are safer than generic text editing.
 */
final class BridgeProjectConfiguration {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern CONFIGURATION_NAME = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");
    private static final Pattern MAVEN_PART = Pattern.compile("[A-Za-z0-9_.\\-]+");
    private static final Pattern SERVER_PROPERTY_KEY = Pattern.compile("[A-Za-z0-9_.-]+");
    private static final Set<String> GROOVY_RESERVED_WORDS = Set.of("as", "assert", "break", "case", "catch", "class",
            "const", "continue", "def", "default", "do", "else", "enum", "extends", "false", "final", "finally",
            "for", "goto", "if", "implements", "import", "in", "instanceof", "interface", "new", "null", "package",
            "return", "super", "switch", "this", "throw", "throws", "trait", "transient", "true", "try", "while");
    private static final String AT_START_MARKER = "# Start of user code block custom ATs";
    private static final String AT_END_MARKER = "# End of user code block custom ATs";

    private BridgeProjectConfiguration() {
    }

    static Map<String, Object> addGradleDependency(MCreator mcreator, String configurationInput,
            String dependencyInput, @Nullable Boolean mcreatorDependency) throws IOException {
        if (Boolean.TRUE.equals(mcreatorDependency)) {
            throw new IllegalArgumentException(
                    "mcreatorDependency is not supported by this typed tool; enable the API with mcpext_enable_mod_api first, then add its Gradle dependency");
        }
        String configuration = validateConfiguration(configurationInput);
        String dependency = validateMavenDependency(dependencyInput);
        Workspace workspace = mcreator.getWorkspace();
        File buildGradle = new File(workspace.getWorkspaceFolder(), "build.gradle");
        if (!buildGradle.isFile()) {
            throw new IllegalArgumentException("build.gradle not found in workspace");
        }

        String content = Files.readString(buildGradle.toPath(), StandardCharsets.UTF_8);
        String dependencyLine = configuration + " '" + dependency + "'";
        String action;
        String updated = content;
        List<int[]> blocks = findDependenciesBlocks(content);
        if (blocks.isEmpty()) {
            updated = content + (content.endsWith("\n") ? "" : "\n") + "\ndependencies {\n    " + dependencyLine + "\n}\n";
            action = "inserted";
        } else {
            int[] insertionBlock = blocks.get(0);
            String searchableContent = maskGroovyConstraintsBlocks(maskGroovyComments(content));
            Pattern linePattern = Pattern.compile("(?m)^([\\t ]*)" + Pattern.quote(configuration)
                    + "(?:[\\t ]+|[\\t ]*\\()[\\t ]*['\"]([^'\"]+)['\"]\\)?([\\t ]*(?://.*)?\\r?)$");
            String wantedKey = mavenArtifactKey(dependency);
            int replaceStart = -1;
            int replaceEnd = -1;
            String indent = "    ";
            String oldDependency = null;
            String suffix = "";
            for (int[] block : blocks) {
                Matcher matcher = linePattern.matcher(searchableContent);
                matcher.region(block[0], block[1]);
                while (matcher.find()) {
                    String candidate = matcher.group(2);
                    if (wantedKey.equals(mavenArtifactKey(candidate))) {
                        replaceStart = matcher.start();
                        replaceEnd = matcher.end();
                        indent = content.substring(matcher.start(1), matcher.end(1));
                        oldDependency = candidate;
                        suffix = content.substring(matcher.start(3), matcher.end(3));
                        break;
                    }
                }
                if (replaceStart >= 0) {
                    break;
                }
            }
            if (replaceStart >= 0) {
                if (dependency.equals(oldDependency)) {
                    action = "already-present";
                } else {
                    String replacement = indent + dependencyLine + suffix;
                    updated = content.substring(0, replaceStart) + replacement + content.substring(replaceEnd);
                    action = "updated";
                }
            } else {
                Pattern unsupportedNotation = Pattern.compile("(?s)(?<![A-Za-z0-9_$])" + Pattern.quote(configuration)
                        + "(?![A-Za-z0-9_$])\\s*(?:\\(\\s*|\\s+)['\"]" + Pattern.quote(wantedKey + ":"));
                for (int[] block : blocks) {
                    String blockContent = searchableContent.substring(block[0], block[1]);
                    if (unsupportedNotation.matcher(blockContent).find()) {
                        throw new IllegalArgumentException("Dependency " + wantedKey
                                + " already exists in build.gradle using unsupported Gradle notation; edit it manually or simplify the existing dependency line");
                    }
                }
                int insertionPoint = insertionBlock[2] + 1;
                String continuationSeparator = insertionPoint < content.length()
                        && (content.charAt(insertionPoint) == '\n' || content.charAt(insertionPoint) == '\r') ? "" : "\n";
                updated = content.substring(0, insertionPoint) + "\n    " + dependencyLine + continuationSeparator
                        + content.substring(insertionPoint);
                action = "inserted";
            }
        }

        if (!updated.equals(content)) {
            writeAtomically(buildGradle, updated);
            workspace.getHistoryManager().checkpoint("manual");
        }

        Map<String, Object> result = baseResult(buildGradle);
        result.put("action", action);
        result.put("configuration", configuration);
        result.put("dependency", dependency);
        result.put("dependencyLine", dependencyLine);
        result.put("changed", !updated.equals(content));
        return result;
    }

    static Map<String, Object> editAccessTransformer(MCreator mcreator, List<String> entries,
            @Nullable Boolean replace) throws IOException {
        List<String> validated = validateAccessTransformerEntries(entries);
        File file = new File(new File(mcreator.getWorkspace().getWorkspaceFolder(), "src/main/resources/META-INF"),
                "accesstransformer.cfg");
        boolean replacing = Boolean.TRUE.equals(replace);
        String startMarker = AT_START_MARKER;
        String endMarker = AT_END_MARKER;
        List<String> lines = file.isFile() ? new ArrayList<>(Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) :
                new ArrayList<>();
        int startIndex = indexOfLine(lines, startMarker);
        int endIndex = indexOfLine(lines, endMarker);
        if (startIndex < 0 || endIndex <= startIndex) {
            if (!lines.isEmpty() && !lines.get(lines.size() - 1).isBlank()) lines.add("");
            lines.add(startMarker);
            lines.add(endMarker);
            startIndex = lines.size() - 2;
            endIndex = lines.size() - 1;
        }

        Set<String> existingEntries = new LinkedHashSet<>();
        for (int lineIndex = 0; lineIndex < lines.size(); lineIndex++) {
            if (replacing && lineIndex > startIndex && lineIndex < endIndex) {
                continue;
            }
            String trimmed = lines.get(lineIndex).trim();
            if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                existingEntries.add(trimmed);
            }
        }

        List<String> customLines = new ArrayList<>(lines.subList(startIndex + 1, endIndex));
        if (replacing) {
            customLines.clear();
        }
        int added = 0;
        int duplicates = 0;
        for (String entry : validated) {
            String trimmed = entry.trim();
            if (!trimmed.startsWith("#") && existingEntries.contains(trimmed)) {
                duplicates++;
                continue;
            }
            customLines.add(trimmed);
            if (!trimmed.startsWith("#")) {
                existingEntries.add(trimmed);
            }
            added++;
        }

        List<String> outputLines = new ArrayList<>();
        outputLines.addAll(lines.subList(0, startIndex + 1));
        outputLines.addAll(customLines);
        outputLines.addAll(lines.subList(endIndex, lines.size()));
        String content = String.join("\n", outputLines) + (outputLines.isEmpty() ? "" : "\n");
        String oldContent = file.isFile() ? Files.readString(file.toPath(), StandardCharsets.UTF_8) : null;
        if (!content.equals(oldContent)) {
            writeAtomically(file, content);
            mcreator.getWorkspace().getHistoryManager().checkpoint("manual");
        }

        Map<String, Object> result = baseResult(file);
        result.put("changed", !content.equals(oldContent));
        result.put("replace", replacing);
        result.put("replaceScope", replacing ? "custom-user-code-block" : "none");
        result.put("addedEntries", added);
        result.put("duplicateEntriesSkipped", duplicates);
        result.put("entryCount", existingEntries.size());
        result.put("regenerationSafe", true);
        return result;
    }

    private static int indexOfLine(List<String> lines, String exact) {
        for (int i = 0; i < lines.size(); i++) {
            if (exact.equals(lines.get(i).trim())) return i;
        }
        return -1;
    }

    static Map<String, Object> editServerProperties(MCreator mcreator, @Nullable Map<String, String> properties,
            @Nullable Boolean replace) throws IOException {
        Map<String, String> validated = validateServerProperties(properties);
        if (validated.isEmpty() && !Boolean.TRUE.equals(replace)) {
            throw new IllegalArgumentException("properties must contain at least one entry unless replace=true");
        }
        File file = new File(mcreator.getWorkspace().getWorkspaceFolder(), "run/server.properties");
        boolean replacing = Boolean.TRUE.equals(replace);
        List<String> outputLines = new ArrayList<>();
        List<String> updatedKeys = new ArrayList<>();
        List<String> addedKeys = new ArrayList<>();
        int removedDuplicateLines = 0;
        int removedContinuationLines = 0;

        if (!replacing && file.isFile()) {
            outputLines.addAll(Files.readAllLines(file.toPath(), StandardCharsets.UTF_8));
        }
        if (replacing) {
            outputLines.add("# MCreatorMCP Extension generated server.properties");
        }

        if (!replacing && !outputLines.isEmpty()) {
            Set<String> seenUpdatedKeys = new LinkedHashSet<>();
            boolean inContinuation = false;
            for (int i = 0; i < outputLines.size(); i++) {
                String line = outputLines.get(i);
                if (inContinuation) {
                    inContinuation = hasPropertyContinuation(line);
                    continue;
                }
                String key = serverPropertyKey(line);
                if (key != null && validated.containsKey(key)) {
                    int logicalEnd = logicalPropertyEnd(outputLines, i);
                    if (seenUpdatedKeys.add(key)) {
                        outputLines.set(i, escapePropertyKey(key) + "=" + escapePropertyValue(validated.get(key)));
                        updatedKeys.add(key);
                        for (int continuation = i + 1; continuation <= logicalEnd; continuation++) {
                            outputLines.remove(i + 1);
                            removedContinuationLines++;
                        }
                    } else {
                        for (int removed = i; removed <= logicalEnd; removed++) {
                            outputLines.remove(i);
                            if (removed > i) {
                                removedContinuationLines++;
                            }
                        }
                        i--;
                        removedDuplicateLines++;
                    }
                } else {
                    inContinuation = key != null && hasPropertyContinuation(line);
                }
            }
        }

        for (Map.Entry<String, String> entry : validated.entrySet()) {
            if (!updatedKeys.contains(entry.getKey())) {
                outputLines.add(escapePropertyKey(entry.getKey()) + "=" + escapePropertyValue(entry.getValue()));
                addedKeys.add(entry.getKey());
            }
        }

        String content = String.join("\n", outputLines) + (outputLines.isEmpty() ? "" : "\n");
        String oldContent = file.isFile() ? Files.readString(file.toPath(), StandardCharsets.UTF_8) : null;
        if (!content.equals(oldContent)) {
            writeAtomically(file, content);
            mcreator.getWorkspace().getHistoryManager().checkpoint("manual");
        }

        Map<String, Object> result = baseResult(file);
        result.put("changed", !content.equals(oldContent));
        result.put("replace", replacing);
        result.put("updatedKeys", updatedKeys);
        result.put("addedKeys", addedKeys);
        result.put("removedDuplicateLines", removedDuplicateLines);
        result.put("removedContinuationLines", removedContinuationLines);
        return result;
    }

    static Map<String, Object> addMixinStub(MCreator mcreator, String classNameInput, String targetClassInput,
            @Nullable String code, @Nullable Boolean overwrite) throws IOException {
        String className = validateJavaTypeName(classNameInput, "className");
        String targetClass = validateQualifiedJavaType(targetClassInput, "targetClass");
        Workspace workspace = mcreator.getWorkspace();
        String basePackage = workspace.getWorkspaceSettings().getModElementsPackage();
        String mixinPackage = basePackage + ".mixin";
        File mixinFile = new File(workspace.getWorkspaceFolder(),
                "src/main/java/" + mixinPackage.replace('.', '/') + "/" + className + ".java");
        if (mixinFile.isFile() && !Boolean.TRUE.equals(overwrite)) {
            throw new IllegalArgumentException(
                    "Mixin class already exists: " + className + "; set overwrite=true to replace it");
        }

        String mixinConfigName = workspace.getWorkspaceSettings().getModID() + ".mcpext.mixins.json";
        File mixinConfig = new File(workspace.getWorkspaceFolder(), "src/main/resources/" + mixinConfigName);
        File modsToml = new File(workspace.getWorkspaceFolder(), "src/main/resources/META-INF/neoforge.mods.toml");
        if (!modsToml.isFile()) {
            throw new IllegalArgumentException("META-INF/neoforge.mods.toml not found; regenerate the workspace first");
        }

        String body = code == null ? "" : code;
        String stub = "package " + mixinPackage + ";\n\n"
                + "import org.spongepowered.asm.mixin.Mixin;\n"
                + "import org.spongepowered.asm.mixin.injection.At;\n"
                + "import org.spongepowered.asm.mixin.injection.Inject;\n"
                + "import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;\n\n"
                + "@Mixin(" + targetClass + ".class)\n"
                + "public class " + className + " {\n"
                + body
                + (body.isEmpty() || body.endsWith("\n") ? "" : "\n")
                + "}\n";

        String oldMixin = readIfExists(mixinFile);
        String oldConfig = readIfExists(mixinConfig);
        String oldModsToml = readIfExists(modsToml);
        String compatibilityLevel = defaultMixinCompatibilityLevel(workspace);
        String newConfig = updatedMixinConfig(oldConfig, mixinPackage, className, mixinConfigName, compatibilityLevel);
        String newModsToml = oldModsToml;
        boolean tomlChanged = false;
        Pattern existingConfigPattern = Pattern.compile("(?m)^[ \\t]*config[ \\t]*=[ \\t]*['\"]"
                + Pattern.quote(mixinConfigName) + "['\"]");
        if (!existingConfigPattern.matcher(oldModsToml).find()) {
            newModsToml = insertCustomMixinConfig(oldModsToml, mixinConfigName);
            tomlChanged = true;
        }

        Map<File, String> originals = new LinkedHashMap<>();
        originals.put(mixinFile, oldMixin);
        originals.put(mixinConfig, oldConfig);
        originals.put(modsToml, oldModsToml);
        try {
            writeAtomically(mixinFile, stub);
            writeAtomically(mixinConfig, newConfig);
            if (tomlChanged) {
                writeAtomically(modsToml, newModsToml);
            }
        } catch (IOException | RuntimeException e) {
            restoreFiles(originals);
            throw e;
        }
        workspace.getHistoryManager().checkpoint("manual");

        Map<String, Object> result = baseResult(mixinFile);
        result.put("className", className);
        result.put("targetClass", targetClass);
        result.put("overwritten", oldMixin != null);
        result.put("mixinConfigPath", mixinConfig.getPath());
        result.put("mixinConfigRegistered", true);
        result.put("modsTomlChanged", tomlChanged);
        result.put("customCodeIncluded", !body.isBlank());
        return result;
    }

    private static String validateConfiguration(String input) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("configuration must not be empty");
        }
        String value = input.trim();
        if (!CONFIGURATION_NAME.matcher(value).matches() || JavaConventions.isStringReservedJavaWord(value) || GROOVY_RESERVED_WORDS.contains(value)) {
            throw new IllegalArgumentException("configuration must be a Gradle configuration name: " + input);
        }
        return value;
    }

    private static String validateMavenDependency(String input) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("dependency must not be empty");
        }
        String value = input.trim();
        if (value.chars().anyMatch(Character::isISOControl)
                || value.contains("'") || value.contains("\"") || value.contains("\\") || value.contains("$")
                || value.contains(" ")) {
            throw new IllegalArgumentException("dependency contains unsupported characters: " + input);
        }
        String[] parts = value.split(":", -1);
        if (parts.length < 3 || parts.length > 5) {
            throw new IllegalArgumentException("dependency must use Maven coordinates group:artifact:version");
        }
        for (int i = 0; i < 2; i++) {
            if (!MAVEN_PART.matcher(parts[i]).matches()) {
                throw new IllegalArgumentException("dependency group/artifact is invalid: " + input);
            }
        }
        for (int i = 2; i < parts.length; i++) {
            if (parts[i].isEmpty() || parts[i].chars().anyMatch(Character::isWhitespace)) {
                throw new IllegalArgumentException("dependency version/classifier parts must not be empty: " + input);
            }
        }
        return value;
    }

    private static String mavenArtifactKey(String dependency) {
        String[] parts = dependency.split(":", -1);
        return parts.length >= 2 ? parts[0] + ":" + parts[1] : dependency;
    }

    private static List<int[]> findDependenciesBlocks(String content) {
        List<int[]> blocks = new ArrayList<>();
        List<Integer> buildscriptDepths = new ArrayList<>();
        int depth = 0;
        int activeDependencyStart = -1;
        int activeDependencyBrace = -1;
        int activeDependencyDepth = -1;
        int i = 0;
        while (i < content.length()) {
            char c = content.charAt(i);
            if (c == '/' && i + 1 < content.length() && content.charAt(i + 1) == '/') {
                int newline = content.indexOf('\n', i + 2);
                i = newline < 0 ? content.length() : newline + 1;
                continue;
            }
            if (c == '/' && i + 1 < content.length() && content.charAt(i + 1) == '*') {
                int end = content.indexOf("*/", i + 2);
                if (end < 0) {
                    throw new IllegalArgumentException("build.gradle has an unterminated block comment");
                }
                i = end + 2;
                continue;
            }
            if (c == '\'' || c == '"') {
                i = skipGroovyString(content, i);
                continue;
            }
            if (startsBlockKeyword(content, i, "buildscript")) {
                int brace = braceAfterKeyword(content, i, "buildscript");
                if (brace >= 0) {
                    depth++;
                    buildscriptDepths.add(depth);
                    i = brace + 1;
                    continue;
                }
            }
            if (startsBlockKeyword(content, i, "dependencies")) {
                int brace = braceAfterKeyword(content, i, "dependencies");
                if (brace >= 0) {
                    boolean insideBuildscript = false;
                    for (int buildscriptDepth : buildscriptDepths) {
                        if (depth >= buildscriptDepth) {
                            insideBuildscript = true;
                            break;
                        }
                    }
                    depth++;
                    if (!insideBuildscript && activeDependencyDepth < 0) {
                        activeDependencyStart = brace + 1;
                        activeDependencyBrace = brace;
                        activeDependencyDepth = depth;
                    }
                    i = brace + 1;
                    continue;
                }
            }
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                if (activeDependencyDepth == depth) {
                    blocks.add(new int[] { activeDependencyStart, i, activeDependencyBrace });
                    activeDependencyStart = -1;
                    activeDependencyBrace = -1;
                    activeDependencyDepth = -1;
                }
                buildscriptDepths.remove(Integer.valueOf(depth));
                depth--;
            }
            i++;
        }
        if (activeDependencyDepth >= 0 || depth != 0) {
            throw new IllegalArgumentException("build.gradle has an unterminated dependencies block");
        }
        return blocks;
    }

    private static boolean startsBlockKeyword(String content, int index, String keyword) {
        return index < content.length() && content.charAt(index) == keyword.charAt(0)
                && content.startsWith(keyword, index)
                && (index == 0 || !Character.isJavaIdentifierPart(content.charAt(index - 1)))
                && index + keyword.length() < content.length()
                && !Character.isJavaIdentifierPart(content.charAt(index + keyword.length()));
    }

    private static int braceAfterKeyword(String content, int index, String keyword) {
        int cursor = index + keyword.length();
        while (cursor < content.length() && Character.isWhitespace(content.charAt(cursor))) cursor++;
        return cursor < content.length() && content.charAt(cursor) == '{' ? cursor : -1;
    }

    private static String maskGroovyConstraintsBlocks(String content) {
        char[] masked = content.toCharArray();
        int i = 0;
        while (i < content.length()) {
            char c = content.charAt(i);
            if (c == '\'' || c == '"') {
                i = skipGroovyString(content, i);
                continue;
            }
            if (startsBlockKeyword(content, i, "constraints")) {
                int brace = braceAfterKeyword(content, i, "constraints");
                if (brace >= 0) {
                    int end = findGroovyBlockEnd(content, brace);
                    for (int j = i; j <= end; j++) {
                        if (masked[j] != '\n' && masked[j] != '\r') masked[j] = ' ';
                    }
                    i = end + 1;
                    continue;
                }
            }
            i++;
        }
        return new String(masked);
    }

    private static int findGroovyBlockEnd(String content, int openBrace) {
        int depth = 0;
        int i = openBrace;
        while (i < content.length()) {
            char c = content.charAt(i);
            if (c == '\'' || c == '"') {
                i = skipGroovyString(content, i);
                continue;
            }
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
            i++;
        }
        throw new IllegalArgumentException("build.gradle has an unterminated constraints block");
    }

    static String maskGroovyComments(String content) {
        char[] masked = content.toCharArray();
        int i = 0;
        while (i < content.length()) {
            char c = content.charAt(i);
            if (c == '/' && i + 1 < content.length() && content.charAt(i + 1) == '/') {
                int newline = content.indexOf('\n', i + 2);
                int end = newline < 0 ? content.length() : newline;
                for (int j = i; j < end; j++) masked[j] = ' ';
                i = newline < 0 ? content.length() : newline + 1;
                continue;
            }
            if (c == '/' && i + 1 < content.length() && content.charAt(i + 1) == '*') {
                int end = content.indexOf("*/", i + 2);
                if (end < 0) {
                    throw new IllegalArgumentException("build.gradle has an unterminated block comment");
                }
                for (int j = i; j < end + 2; j++) {
                    if (masked[j] != '\n' && masked[j] != '\r') masked[j] = ' ';
                }
                i = end + 2;
                continue;
            }
            if (c == '\'' || c == '"') {
                i = skipGroovyString(content, i);
                continue;
            }
            i++;
        }
        return new String(masked);
    }

    private static int skipGroovyString(String content, int quoteStart) {
        char quote = content.charAt(quoteStart);
        boolean triple = quoteStart + 2 < content.length() && content.charAt(quoteStart + 1) == quote
                && content.charAt(quoteStart + 2) == quote;
        int i = quoteStart + (triple ? 3 : 1);
        while (i < content.length()) {
            if (content.charAt(i) == '\\') {
                i += 2;
                continue;
            }
            if (quote == '"' && content.charAt(i) == '$' && i + 1 < content.length()
                    && content.charAt(i + 1) == '{') {
                i = skipGroovyInterpolation(content, i + 2);
                continue;
            }
            if (triple) {
                if (i + 2 < content.length() && content.charAt(i) == quote && content.charAt(i + 1) == quote
                        && content.charAt(i + 2) == quote) {
                    return i + 3;
                }
            } else if (content.charAt(i) == quote) {
                return i + 1;
            }
            i++;
        }
        throw new IllegalArgumentException("build.gradle has an unterminated string literal");
    }

    private static int skipGroovyInterpolation(String content, int expressionStart) {
        int depth = 1;
        int i = expressionStart;
        while (i < content.length()) {
            char c = content.charAt(i);
            if (c == '\'' || c == '"') {
                i = skipGroovyString(content, i);
                continue;
            }
            if (c == '/' && i + 1 < content.length() && content.charAt(i + 1) == '/') {
                int newline = content.indexOf('\n', i + 2);
                i = newline < 0 ? content.length() : newline + 1;
                continue;
            }
            if (c == '/' && i + 1 < content.length() && content.charAt(i + 1) == '*') {
                int end = content.indexOf("*/", i + 2);
                if (end < 0)
                    throw new IllegalArgumentException("build.gradle has an unterminated block comment");
                i = end + 2;
                continue;
            }
            if (c == '$' && i + 1 < content.length() && content.charAt(i + 1) == '/'
                    && isSlashyStringStart(content, expressionStart, i)) {
                i = skipDollarSlashyGroovyString(content, i);
                continue;
            }
            if (c == '/' && isSlashyStringStart(content, expressionStart, i)) {
                i = skipSlashyGroovyString(content, i);
                continue;
            }
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) return i + 1;
            }
            i++;
        }
        throw new IllegalArgumentException("build.gradle has an unterminated GString interpolation");
    }

    private static boolean isSlashyStringStart(String content, int expressionStart, int slashIndex) {
        int cursor = slashIndex - 1;
        while (cursor >= expressionStart && Character.isWhitespace(content.charAt(cursor))) cursor--;
        if (cursor < expressionStart) return true;
        char previous = content.charAt(cursor);
        if ((previous == '+' || previous == '-') && cursor - 1 >= expressionStart
                && content.charAt(cursor - 1) == previous)
            return false;
        return "([{=,:!&|?+-*~;<>^%".indexOf(previous) >= 0;
    }

    private static int skipSlashyGroovyString(String content, int slashStart) {
        boolean inCharacterClass = false;
        int i = slashStart + 1;
        while (i < content.length()) {
            char c = content.charAt(i);
            if (c == '\\') {
                i += 2;
                continue;
            }
            if (c == '[' && !inCharacterClass) {
                inCharacterClass = true;
            } else if (c == ']' && inCharacterClass) {
                inCharacterClass = false;
            } else if (c == '/' && !inCharacterClass) {
                return i + 1;
            }
            i++;
        }
        throw new IllegalArgumentException("build.gradle has an unterminated slashy string literal");
    }

    private static int skipDollarSlashyGroovyString(String content, int dollarStart) {
        int i = dollarStart + 2;
        while (i < content.length()) {
            char c = content.charAt(i);
            if (c == '/' && i + 1 < content.length() && content.charAt(i + 1) == '$') {
                return i + 2;
            }
            if (c == '$') {
                i += 2;
                continue;
            }
            i++;
        }
        throw new IllegalArgumentException("build.gradle has an unterminated dollar-slashy string literal");
    }

    private static List<String> validateAccessTransformerEntries(List<String> entries) {
        if (entries == null || entries.isEmpty()) {
            throw new IllegalArgumentException("entries must contain at least one access transformer line");
        }
        List<String> result = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            String entry = entries.get(i);
            if (entry == null || entry.isBlank()) {
                throw new IllegalArgumentException("entries[" + i + "] must not be empty");
            }
            if (entry.chars().anyMatch(Character::isISOControl)) {
                throw new IllegalArgumentException("entries[" + i + "] contains control characters");
            }
            String trimmed = entry.trim();
            if (AT_START_MARKER.equals(trimmed) || AT_END_MARKER.equals(trimmed)) {
                throw new IllegalArgumentException("entries[" + i + "] must not contain access transformer user-block markers");
            }
            if (!trimmed.startsWith("#")) {
                String[] parts = trimmed.split("\\s+");
                boolean malformed = parts.length < 2
                        || !parts[0].matches("public|protected|private|default|public-f|protected-f|private-f|default-f")
                        || !isValidAccessTransformerOwner(parts[1]);
                boolean trailingComment = false;
                for (int partIndex = 2; !malformed && partIndex < parts.length; partIndex++) {
                    if (parts[partIndex].startsWith("#")) {
                        trailingComment = true;
                    } else if (!trailingComment && partIndex > 2) {
                        malformed = true;
                    }
                }
                if (malformed) {
                    throw new IllegalArgumentException("entries[" + i + "] is not a valid access transformer line: " + entry);
                }
            }
            result.add(trimmed);
        }
        return result;
    }


    private static boolean isValidAccessTransformerOwner(String owner) {
        if (owner.indexOf('/') >= 0) {
            String[] segments = owner.split("/", -1);
            if (segments.length < 2) return false;
            for (String segment : segments) {
                if (!JavaConventions.isValidJavaIdentifier(segment)) return false;
            }
            return true;
        }
        if (owner.indexOf('.') < 0) return false;
        String[] segments = owner.split("\\.", -1);
        if (segments.length < 2) return false;
        for (String segment : segments) {
            if (!JavaConventions.isValidJavaIdentifier(segment)) return false;
        }
        return true;
    }

    private static Map<String, String> validateServerProperties(@Nullable Map<String, String> properties) {
        Map<String, String> result = new LinkedHashMap<>();
        if (properties == null) {
            return result;
        }
        for (Map.Entry<String, String> entry : properties.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (key == null || !SERVER_PROPERTY_KEY.matcher(key).matches()) {
                throw new IllegalArgumentException("server.properties key is invalid: " + key);
            }
            if (value == null) {
                throw new IllegalArgumentException("server.properties value must not be null for key: " + key);
            }
            if (value.chars().anyMatch(c -> c == '\n' || c == '\r' || c == 0)) {
                throw new IllegalArgumentException("server.properties value contains a line break or NUL for key: " + key);
            }
            result.put(key, value);
        }
        return result;
    }

    @Nullable private static String serverPropertyKey(String line) {
        String trimmed = line.trim();
        if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("!")) {
            return null;
        }
        int keyStart = 0;
        while (keyStart < line.length() && Character.isWhitespace(line.charAt(keyStart))) keyStart++;
        int separator = -1;
        for (int i = keyStart; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '=' || c == ':' || Character.isWhitespace(c)) {
                separator = i;
                break;
            }
        }
        if (separator < 0) {
            return line.substring(keyStart).trim();
        }
        return line.substring(keyStart, separator).trim();
    }

    private static int logicalPropertyEnd(List<String> lines, int start) {
        int end = start;
        while (hasPropertyContinuation(lines.get(end)) && end + 1 < lines.size()) {
            end++;
        }
        return end;
    }

    private static boolean hasPropertyContinuation(String line) {
        int trailingBackslashes = 0;
        for (int i = line.length() - 1; i >= 0 && line.charAt(i) == '\\'; i--) {
            trailingBackslashes++;
        }
        return trailingBackslashes % 2 == 1;
    }

    private static String escapePropertyKey(String key) {
        return key.replace("\\", "\\\\").replace("=", "\\=").replace(":", "\\:");
    }

    private static String escapePropertyValue(String value) {
        StringBuilder escaped = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\') {
                escaped.append("\\\\");
            } else if (c == '\t') {
                escaped.append("\\t");
            } else if (c > 0x7e) {
                escaped.append(String.format("\\u%04x", (int) c));
            } else {
                escaped.append(c);
            }
        }
        if (!escaped.isEmpty() && escaped.charAt(0) == ' ') {
            escaped.insert(0, "\\");
        }
        return escaped.toString();
    }

    private static String validateJavaTypeName(String input, String field) {
        if (input == null || input.isBlank() || !JavaConventions.isValidJavaIdentifier(input.trim())
                || JavaConventions.isStringReservedJavaWord(input.trim())) {
            throw new IllegalArgumentException(field + " must be a valid Java class name: " + input);
        }
        return input.trim();
    }

    private static String validateQualifiedJavaType(String input, String field) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException(field + " must not be empty");
        }
        String value = input.trim();
        if (value.contains("$")) {
            throw new IllegalArgumentException(field + " must use canonical nested-class names with dots instead of '$': " + input);
        }
        String[] parts = value.split("\\.", -1);
        if (parts.length < 2) {
            throw new IllegalArgumentException(field + " must be a fully qualified Java class name: " + input);
        }
        for (String part : parts) {
            if (!JavaConventions.isValidJavaIdentifier(part) || JavaConventions.isStringReservedJavaWord(part)) {
                throw new IllegalArgumentException(field + " must be a fully qualified Java class name: " + input);
            }
        }
        return value;
    }

    private static String updatedMixinConfig(@Nullable String oldContent, String mixinPackage, String className,
            String mixinConfigName, String compatibilityLevel) throws IOException {
        ObjectNode root;
        if (oldContent == null || oldContent.isBlank()) {
            root = MAPPER.createObjectNode();
            root.put("required", true);
            root.put("package", mixinPackage);
            root.put("compatibilityLevel", compatibilityLevel);
            root.putArray("client");
            ObjectNode injectors = root.putObject("injectors");
            injectors.put("defaultRequire", 1);
            root.put("minVersion", "0.8.4");
        } else {
            JsonNode parsed = MAPPER.readTree(oldContent);
            if (!parsed.isObject()) {
                throw new IllegalArgumentException(mixinConfigName + " is not a JSON object");
            }
            root = (ObjectNode) parsed;
            JsonNode packageNode = root.get("package");
            if (packageNode != null && !packageNode.isTextual()) {
                throw new IllegalArgumentException(mixinConfigName + " field package is not a string");
            }
            if (packageNode != null && !mixinPackage.equals(packageNode.asText())) {
                throw new IllegalArgumentException(mixinConfigName + " uses a different mixin package: "
                        + packageNode.asText());
            }
            root.put("package", mixinPackage);
        }
        ensureMixinConfigDefaults(root, mixinConfigName, compatibilityLevel);
        JsonNode mixinsNode = root.get("mixins");
        ArrayNode mixins;
        if (mixinsNode == null || mixinsNode.isNull()) {
            mixins = root.putArray("mixins");
        } else if (mixinsNode.isArray()) {
            mixins = (ArrayNode) mixinsNode;
        } else {
            throw new IllegalArgumentException(mixinConfigName + " field mixins is not an array");
        }
        boolean present = false;
        for (JsonNode mixin : mixins) {
            if (!mixin.isTextual()) {
                throw new IllegalArgumentException(mixinConfigName + " field mixins contains a non-string entry");
            }
            if (className.equals(mixin.asText())) {
                present = true;
                break;
            }
        }
        if (!present) {
            mixins.add(className);
        }
        return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(root) + "\n";
    }



    private static String defaultMixinCompatibilityLevel(Workspace workspace) {
        String javaVersion = System.getProperty("java.specification.version", "25").split("\\.")[0];
        String fallback = "JAVA_" + javaVersion;
        String generatorName = workspace.getWorkspaceSettings().getCurrentGenerator();
        if (generatorName == null || generatorName.isBlank()) {
            return fallback;
        }
        try (InputStream stream = PluginLoader.INSTANCE.getResourceAsStream(
                generatorName + "/templates/modbase/mixin.json.ftl")) {
            if (stream == null) {
                return fallback;
            }
            String template = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            Matcher matcher = Pattern.compile("\"compatibilityLevel\"\\s*:\\s*\"([^\"]+)\"").matcher(template);
            return matcher.find() ? matcher.group(1) : fallback;
        } catch (IOException | RuntimeException e) {
            return fallback;
        }
    }

    private static void ensureMixinConfigDefaults(ObjectNode root, String mixinConfigName, String compatibilityLevel) {
        if (!root.hasNonNull("required")) {
            root.put("required", true);
        } else if (!root.get("required").isBoolean()) {
            throw new IllegalArgumentException(mixinConfigName + " field required is not a boolean");
        }
        if (!root.hasNonNull("compatibilityLevel")) {
            root.put("compatibilityLevel", compatibilityLevel);
        } else if (!root.get("compatibilityLevel").isTextual()) {
            throw new IllegalArgumentException(mixinConfigName + " field compatibilityLevel is not a string");
        }
        JsonNode client = root.get("client");
        if (client == null || client.isNull()) {
            root.putArray("client");
        } else if (!client.isArray()) {
            throw new IllegalArgumentException(mixinConfigName + " field client is not an array");
        } else {
            for (JsonNode clientMixin : client) {
                if (!clientMixin.isTextual()) {
                    throw new IllegalArgumentException(mixinConfigName + " field client contains a non-string entry");
                }
            }
        }
        JsonNode injectors = root.get("injectors");
        if (injectors == null || injectors.isNull()) {
            root.putObject("injectors").put("defaultRequire", 1);
        } else if (!injectors.isObject()) {
            throw new IllegalArgumentException(mixinConfigName + " field injectors is not an object");
        } else if (!injectors.hasNonNull("defaultRequire")) {
            ((ObjectNode) injectors).put("defaultRequire", 1);
        } else if (!injectors.get("defaultRequire").isNumber()) {
            throw new IllegalArgumentException(mixinConfigName + " field injectors.defaultRequire is not a number");
        }
        if (!root.hasNonNull("minVersion")) {
            root.put("minVersion", "0.8.4");
        } else if (!root.get("minVersion").isTextual()) {
            throw new IllegalArgumentException(mixinConfigName + " field minVersion is not a string");
        }
    }

    private static String insertCustomMixinConfig(String modsToml, String mixinConfigName) {
        String start = "# Start of user code block custom mixins";
        String end = "# End of user code block custom mixins";
        int startIndex = modsToml.indexOf(start);
        int endIndex = modsToml.indexOf(end);
        if (startIndex < 0 || endIndex < startIndex) {
            throw new IllegalArgumentException("neoforge.mods.toml does not contain the custom mixins user code block");
        }
        int insertionPoint = startIndex + start.length();
        String insertion = "\n[[mixins]]\n    config = \"" + mixinConfigName + "\"\n";
        return modsToml.substring(0, insertionPoint) + insertion + modsToml.substring(insertionPoint);
    }

    private static Map<String, Object> baseResult(File file) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("path", file.getPath());
        return result;
    }

    @Nullable private static String readIfExists(File file) throws IOException {
        return file.isFile() ? Files.readString(file.toPath(), StandardCharsets.UTF_8) : null;
    }

    private static void writeAtomically(File file, String content) throws IOException {
        File parent = file.getParentFile();
        if (parent != null) {
            Files.createDirectories(parent.toPath());
        }
        Path directory = parent == null ? file.toPath().toAbsolutePath().getParent() : parent.toPath();
        if (directory == null) {
            throw new IOException("Cannot determine parent directory for " + file);
        }
        Path temporary = Files.createTempFile(directory, file.getName(), ".tmp");
        Files.writeString(temporary, content, StandardCharsets.UTF_8);
        try {
            Files.move(temporary, file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException atomicMoveFailure) {
            Files.move(temporary, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void restoreFiles(Map<File, String> originals) {
        for (Map.Entry<File, String> entry : originals.entrySet()) {
            try {
                if (entry.getValue() == null) {
                    Files.deleteIfExists(entry.getKey().toPath());
                } else {
                    writeAtomically(entry.getKey(), entry.getValue());
                }
            } catch (IOException ignored) {
            }
        }
    }
}
