package net.mcreator.MCreatorMCP.bridge;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import net.mcreator.generator.GeneratorFlavor;
import net.mcreator.generator.GeneratorUtils;
import net.mcreator.plugin.PluginLoader;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class BridgeBedrockBehaviorJson {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper(
            JsonFactory.builder().enable(com.fasterxml.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION).build());
    private static final Pattern NAMESPACE_PATTERN = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern FILE_NAME_PATTERN = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern COMPONENT_KEY_PATTERN = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_.-]+");
    private static final Set<String> MENU_CATEGORIES = Set.of("construction", "equipment", "items", "nature", "none");
    private static final int MAX_COMPONENTS_JSON_CHARS = 262_144;

    private BridgeBedrockBehaviorJson() {
    }

    static Map<String, Object> createBehaviorJson(Workspace workspace, CreateBedrockBehaviorJsonTool.Args input)
            throws IOException {
        if (workspace == null)
            throw new IllegalStateException("No workspace is currently open");
        if (input == null)
            throw new IllegalArgumentException("Input arguments are required");
        if (workspace.getGeneratorConfiguration().getGeneratorFlavor() != GeneratorFlavor.ADDON)
            throw new IllegalArgumentException("The active generator is not a Bedrock addon generator");

        String elementType = normalizeElementType(input.elementType);
        String identifier = normalizeIdentifier(input.identifier, workspace.getWorkspaceSettings().getModID());
        String pathName = identifier.substring(identifier.indexOf(':') + 1);
        boolean overwrite = input.overwrite != null && input.overwrite;

        ObjectNode components = parseComponents(input.componentsJson);
        validateTypeSpecificInputs(elementType, input);
        validateCanonicalElementCollision(workspace, elementType, pathName);

        File behaviorRoot = GeneratorUtils.getSourceRoot(workspace, workspace.getGeneratorConfiguration());
        BridgeExportPackaging.validateBedrockAddonPackState(workspace);
        requireCanonicalBehaviorRoot(behaviorRoot);
        Path behaviorRootPath = behaviorRoot.toPath().toAbsolutePath().normalize();
        Path typeDirectoryPath = behaviorRootPath.resolve(directoryName(elementType)).normalize();
        if (!typeDirectoryPath.startsWith(behaviorRootPath))
            throw new IllegalStateException("Behavior output directory escapes the canonical behavior pack");
        Path targetPath = typeDirectoryPath.resolve(pathName + ".json").normalize();
        if (!targetPath.getParent().equals(typeDirectoryPath))
            throw new IllegalArgumentException("identifier path must not contain nested directories");

        String formatVersion = formatVersion(workspace, elementType);
        byte[] outputBytes = renderBehaviorJson(elementType, identifier, components, input, formatVersion)
                .getBytes(StandardCharsets.UTF_8);
        boolean existed = Files.exists(targetPath);
        byte[] previousBytes = null;
        boolean createdTypeDirectory = false;
        boolean moved = false;
        Path temporary = null;
        try {
            if (Files.exists(typeDirectoryPath)) {
                if (!Files.isDirectory(typeDirectoryPath) || Files.isSymbolicLink(typeDirectoryPath))
                    throw new IllegalStateException("Bedrock behavior output path is not a canonical directory: "
                            + typeDirectoryPath);
            } else {
                Files.createDirectory(typeDirectoryPath);
                createdTypeDirectory = true;
            }

            if (existed) {
                if (!Files.isRegularFile(targetPath) || Files.isSymbolicLink(targetPath))
                    throw new IllegalStateException("Existing Bedrock behavior output is not a regular file: "
                            + targetPath);
                if (!overwrite)
                    throw new IllegalArgumentException("Bedrock behavior JSON already exists: "
                            + workspaceRelativePath(workspace, targetPath) + ". Use overwrite=true to replace it");
                previousBytes = Files.readAllBytes(targetPath);
            }

            temporary = Files.createTempFile(typeDirectoryPath, "bedrock-" + pathName + "-", ".json.tmp");
            Files.write(temporary, outputBytes);
            moveIntoPlace(temporary, targetPath, overwrite);
            moved = true;

            if (!Arrays.equals(Files.readAllBytes(targetPath), outputBytes))
                throw new IOException("Written Bedrock behavior JSON did not match the validated output");

            workspace.markDirty();
            workspace.getHistoryManager().checkpoint("manual");

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("elementType", elementType);
            result.put("identifier", identifier);
            result.put("created", !existed);
            result.put("overwritten", existed);
            result.put("path", targetPath.toAbsolutePath().toString());
            result.put("workspaceRelativePath", workspaceRelativePath(workspace, targetPath));
            result.put("sizeBytes", Files.size(targetPath));
            result.put("sha256", sha256(targetPath));
            result.put("componentCount", components.size());
            result.put("formatVersion", formatVersion);
            result.put("behaviorPackRoot", behaviorRoot.getAbsolutePath());
            return result;
        } catch (IOException | RuntimeException e) {
            if (moved)
                restoreTarget(targetPath, previousBytes, existed);
            if (createdTypeDirectory)
                deleteEmptyDirectoryQuietly(typeDirectoryPath);
            throw e;
        } finally {
            if (temporary != null)
                Files.deleteIfExists(temporary);
        }
    }

    private static String normalizeElementType(String elementType) {
        if (elementType == null || elementType.isBlank())
            throw new IllegalArgumentException("elementType is required");
        String normalized = elementType.trim().toLowerCase(Locale.ROOT);
        if (!normalized.equals("item") && !normalized.equals("block") && !normalized.equals("entity"))
            throw new IllegalArgumentException("elementType must be item, block, or entity");
        return normalized;
    }

    private static String normalizeIdentifier(String rawIdentifier, String modid) {
        if (rawIdentifier == null || rawIdentifier.isBlank())
            throw new IllegalArgumentException("identifier is required");
        if (modid == null || modid.isBlank())
            throw new IllegalStateException("Workspace modid is empty");
        String identifier = rawIdentifier.trim();
        if (identifier.chars().anyMatch(ch -> ch < 0x20 || ch == 0x7f || Character.isWhitespace(ch)))
            throw new IllegalArgumentException("identifier must not contain whitespace or control characters");
        if (identifier.indexOf(':') < 0)
            identifier = modid + ":" + identifier;
        if (identifier.indexOf(':') != identifier.lastIndexOf(':'))
            throw new IllegalArgumentException("identifier must contain at most one namespace separator");
        String[] parts = identifier.split(":", -1);
        if (parts.length != 2 || parts[0].isEmpty() || parts[1].isEmpty())
            throw new IllegalArgumentException("identifier must use the form namespace:name");
        if (!parts[0].equals(modid))
            throw new IllegalArgumentException("identifier namespace must match the workspace modid '" + modid + "'");
        if (!NAMESPACE_PATTERN.matcher(parts[0]).matches() || !FILE_NAME_PATTERN.matcher(parts[1]).matches())
            throw new IllegalArgumentException("identifier must use lowercase letters, digits, '_', '.', or '-'");
        if (parts[1].startsWith(".") || parts[1].endsWith(".") || parts[1].contains(".."))
            throw new IllegalArgumentException("identifier name must not be hidden, empty, or contain '..'");
        if (identifier.length() > 128)
            throw new IllegalArgumentException("identifier must be at most 128 characters");
        return identifier;
    }

    private static ObjectNode parseComponents(String componentsJson) {
        if (componentsJson == null || componentsJson.isBlank())
            return OBJECT_MAPPER.createObjectNode();
        if (componentsJson.length() > MAX_COMPONENTS_JSON_CHARS)
            throw new IllegalArgumentException("componentsJson must be at most " + MAX_COMPONENTS_JSON_CHARS + " characters");
        validateLexicalDepth(componentsJson);
        final JsonNode parsed;
        try (com.fasterxml.jackson.core.JsonParser parser = OBJECT_MAPPER.createParser(componentsJson)) {
            parsed = OBJECT_MAPPER.readTree(parser);
            if (parser.nextToken() != null)
                throw new IllegalArgumentException("componentsJson has trailing content after the JSON object");
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("componentsJson is not valid JSON: " + e.getMessage());
        }
        if (parsed == null || !parsed.isObject())
            throw new IllegalArgumentException("componentsJson must be a JSON object");
        ObjectNode components = (ObjectNode) parsed;
        Iterator<String> names = components.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (!COMPONENT_KEY_PATTERN.matcher(name).matches())
                throw new IllegalArgumentException("Bedrock component keys must be lowercase namespaced identifiers: " + name);
            if (name.chars().anyMatch(ch -> ch < 0x20 || ch == 0x7f))
                throw new IllegalArgumentException("Bedrock component keys must not contain control characters");
            validateJsonValue(components.get(name), name, 1);
        }
        return components;
    }


    private static void validateLexicalDepth(String json) {
        boolean inString = false;
        boolean escaped = false;
        int depth = 0;
        for (int i = 0; i < json.length(); i++) {
            char ch = json.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (ch == '\\') {
                    escaped = true;
                } else if (ch == '"') {
                    inString = false;
                }
                continue;
            }
            if (ch == '"') {
                inString = true;
            } else if (ch == '{' || ch == '[') {
                depth++;
                if (depth > 64)
                    throw new IllegalArgumentException("componentsJson exceeds the maximum nesting depth of 64");
            } else if (ch == '}' || ch == ']') {
                depth--;
            }
        }
    }

    private static void validateJsonValue(JsonNode node, String path, int depth) {
        if (depth > 64)
            throw new IllegalArgumentException("componentsJson exceeds the maximum nesting depth of 64 at " + path);
        if (node == null || node.isNull())
            throw new IllegalArgumentException("componentsJson must not contain null values: " + path);
        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                validateJsonValue(field.getValue(), path + "." + field.getKey(), depth + 1);
            }
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++)
                validateJsonValue(node.get(i), path + "[" + i + "]", depth + 1);
        }
    }

    private static void validateTypeSpecificInputs(String elementType, CreateBedrockBehaviorJsonTool.Args input) {
        if (input.menuCategory != null && !input.menuCategory.isBlank()) {
            if (elementType.equals("entity"))
                throw new IllegalArgumentException("menuCategory is valid only for item and block behavior JSON");
            String category = input.menuCategory.trim().toLowerCase(Locale.ROOT);
            if (!MENU_CATEGORIES.contains(category))
                throw new IllegalArgumentException("menuCategory must be one of: construction, equipment, items, nature, none");
        }
        if (!elementType.equals("entity") && (input.spawnable != null || input.summonable != null))
            throw new IllegalArgumentException("spawnable and summonable are valid only for entity behavior JSON");
    }


    private static void validateCanonicalElementCollision(Workspace workspace, String elementType, String pathName) {
        String canonicalType = switch (elementType) {
        case "item" -> "beitem";
        case "block" -> "beblock";
        case "entity" -> "beentity";
        default -> throw new IllegalArgumentException("Unsupported elementType: " + elementType);
        };
        for (ModElement element : workspace.getModElements()) {
            if (canonicalType.equals(element.getType().getRegistryName()) && pathName.equals(element.getRegistryName()))
                throw new IllegalArgumentException("identifier '" + workspace.getWorkspaceSettings().getModID() + ":" + pathName
                        + "' belongs to canonical " + elementType + " element '" + element.getName()
                        + "'; edit that element instead of overwriting its generated behavior JSON");
        }
    }

    private static String renderBehaviorJson(String elementType, String identifier, ObjectNode components,
            CreateBedrockBehaviorJsonTool.Args input, String formatVersion) throws IOException {
        ObjectNode root = OBJECT_MAPPER.createObjectNode();
        root.put("format_version", formatVersion);
        ObjectNode definition = root.putObject("minecraft:" + elementType);
        ObjectNode description = definition.putObject("description");
        description.put("identifier", identifier);
        if (!elementType.equals("entity") && input.menuCategory != null && !input.menuCategory.isBlank()) {
            ObjectNode menuCategory = description.putObject("menu_category");
            menuCategory.put("category", input.menuCategory.trim().toLowerCase(Locale.ROOT));
        } else if (elementType.equals("item")) {
            // Bedrock Dedicated Server 1.26 empirically never registers an item whose
            // description lacks menu_category: the JSON loads schema-clean yet the
            // identifier is a syntax error in every command context. Blocks and entities
            // register fine without one. Default the category so omitted input still
            // produces a functional item; an explicit value (including "none") wins.
            ObjectNode menuCategory = description.putObject("menu_category");
            menuCategory.put("category", "items");
        }
        if (elementType.equals("entity")) {
            description.put("is_spawnable", input.spawnable == null || input.spawnable);
            description.put("is_summonable", input.summonable == null || input.summonable);
            description.put("is_experimental", false);
        }
        if (elementType.equals("entity"))
            definition.putObject("component_groups");
        definition.set("components", components);
        if (elementType.equals("entity"))
            definition.putObject("events");
        return OBJECT_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(root) + "\n";
    }

    private static String formatVersion(Workspace workspace, String elementType) throws IOException {
        String templateName = switch (elementType) {
        case "item" -> "templates/item.json.ftl";
        case "block" -> "templates/block/block.json.ftl";
        case "entity" -> "templates/entity/entity.json.ftl";
        default -> throw new IllegalArgumentException("Unsupported elementType: " + elementType);
        };
        String templatePath = workspace.getGeneratorConfiguration().getGeneratorName() + "/" + templateName;
        try (InputStream input = PluginLoader.INSTANCE.getResourceAsStream(templatePath)) {
            if (input == null)
                throw new IllegalStateException("Canonical Bedrock behavior template is missing: " + templatePath);
            String contents = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            Matcher matcher = Pattern.compile("\"format_version\"\\s*:\\s*\"([^\"]+)\"").matcher(contents);
            if (!matcher.find())
                throw new IllegalStateException("Canonical Bedrock behavior template has no format_version: " + templatePath);
            String version = matcher.group(1);
            if (!Pattern.matches("\\d+\\.\\d+\\.\\d+", version))
                throw new IllegalStateException("Canonical Bedrock behavior template has an invalid format_version '"
                        + version + "': " + templatePath);
            return version;
        }
    }

    private static String directoryName(String elementType) {
        return switch (elementType) {
        case "item" -> "items";
        case "block" -> "blocks";
        case "entity" -> "entities";
        default -> throw new IllegalArgumentException("Unsupported elementType: " + elementType);
        };
    }

    private static void requireCanonicalBehaviorRoot(File behaviorRoot) {
        if (!behaviorRoot.isDirectory())
            throw new IllegalStateException("Canonical Bedrock behavior pack source is missing; regenerate the workspace first: "
                    + behaviorRoot.getAbsolutePath());
        if (Files.isSymbolicLink(behaviorRoot.toPath()))
            throw new IllegalStateException("Canonical Bedrock behavior pack source must not be a symbolic link");
        if (!new File(behaviorRoot, "manifest.json").isFile())
            throw new IllegalStateException("Canonical Bedrock behavior pack manifest is missing; regenerate the workspace first: "
                    + new File(behaviorRoot, "manifest.json").getAbsolutePath());
    }

    private static String workspaceRelativePath(Workspace workspace, Path path) {
        Path workspaceRoot = workspace.getFolderManager().getWorkspaceFolder().toPath().toAbsolutePath().normalize();
        Path normalized = path.toAbsolutePath().normalize();
        if (!normalized.startsWith(workspaceRoot))
            throw new IllegalStateException("Behavior output is outside the workspace folder: " + normalized);
        return workspaceRoot.relativize(normalized).toString().replace(File.separatorChar, '/');
    }

    private static void restoreTarget(Path targetPath, byte[] previousBytes, boolean existed) {
        try {
            if (!existed) {
                Files.deleteIfExists(targetPath);
                return;
            }
            Path restoreTemporary = Files.createTempFile(targetPath.getParent(), targetPath.getFileName() + "-restore",
                    ".tmp");
            try {
                Files.write(restoreTemporary, previousBytes);
                moveIntoPlace(restoreTemporary, targetPath, true);
            } finally {
                Files.deleteIfExists(restoreTemporary);
            }
        } catch (IOException ignored) {
            // Best-effort rollback only; the original exception remains authoritative.
        }
    }

    private static void deleteEmptyDirectoryQuietly(Path directory) {
        try {
            Files.deleteIfExists(directory);
        } catch (IOException ignored) {
            // The directory may contain pre-existing or concurrently created files.
        }
    }

    private static void moveIntoPlace(Path temporary, Path output, boolean overwrite) throws IOException {
        if (!overwrite) {
            Files.move(temporary, output);
            return;
        }
        try {
            Files.move(temporary, output, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(temporary, output, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String sha256(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = Files.newInputStream(file)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) digest.update(buffer, 0, read);
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
