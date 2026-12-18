package net.mcreator.MCreatorMCP.bridge;

import com.fasterxml.jackson.databind.ObjectMapper;
import freemarker.template.Template;
import net.mcreator.generator.Generator;
import net.mcreator.generator.GeneratorConfiguration;
import net.mcreator.generator.GeneratorFlavor;
import net.mcreator.generator.GeneratorUtils;
import net.mcreator.generator.template.InlineTemplatesHandler;
import net.mcreator.plugin.PluginLoader;
import net.mcreator.workspace.Workspace;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

final class BridgeExportPackaging {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private BridgeExportPackaging() {
    }

    static Map<String, Object> exportResourcePack(Workspace workspace, String outputPathValue, boolean overwrite)
            throws IOException {
        File output = validateArchiveOutput(workspace, outputPathValue, ".zip", overwrite);
        GeneratorConfiguration configuration = workspace.getGeneratorConfiguration();
        GeneratorFlavor flavor = configuration.getGeneratorFlavor();
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, configuration);
        requireDirectory(resourceRoot, "resource pack source");

        Predicate<Path> include;
        String format;
        byte[] resourceMetadataOverride = null;
        if (flavor == GeneratorFlavor.ADDON) {
            requireFile(new File(resourceRoot, "manifest.json"), "Bedrock resource-pack manifest");
            include = path -> true;
            format = "bedrock-resource-pack";
        } else if (flavor == GeneratorFlavor.RESOURCEPACK) {
            requireFile(new File(resourceRoot, "pack.mcmeta"), "Java resource-pack metadata");
            include = path -> true;
            format = "java-resource-pack";
        } else {
            requireFile(new File(resourceRoot, "pack.mcmeta"), "Java resource-pack metadata");
            resourceMetadataOverride = renderCompatibleResourcePackMetadata(workspace).getBytes(StandardCharsets.UTF_8);
            include = path -> {
                String relative = resourceRoot.toPath().relativize(path).toString().replace(File.separatorChar, '/');
                return relative.equals("pack.png") || relative.startsWith("assets/");
            };
            format = "java-resource-pack";
        }

        int entryCount = writeZipAtomically(resourceRoot.toPath(), include, output.toPath(), overwrite,
                resourceMetadataOverride);
        if (entryCount == 0)
            throw new IllegalStateException("No generated resource-pack files were found; regenerate the workspace first");

        Map<String, Object> result = baseResult(output, format, entryCount);
        result.put("sourceRoot", resourceRoot.getAbsolutePath());
        return result;
    }

    static Map<String, Object> exportBehaviorPack(Workspace workspace, String outputPathValue, boolean overwrite)
            throws IOException {
        File output = validateArchiveOutput(workspace, outputPathValue, ".zip", overwrite);
        GeneratorConfiguration configuration = workspace.getGeneratorConfiguration();
        GeneratorFlavor flavor = configuration.getGeneratorFlavor();
        File behaviorRoot;
        Predicate<Path> include;
        String format;
        if (flavor == GeneratorFlavor.ADDON) {
            behaviorRoot = GeneratorUtils.getSourceRoot(workspace, configuration);
            requireDirectory(behaviorRoot, "Bedrock behavior-pack source");
            requireFile(new File(behaviorRoot, "manifest.json"), "Bedrock behavior-pack manifest");
            include = path -> true;
            format = "bedrock-behavior-pack";
        } else {
            behaviorRoot = GeneratorUtils.getResourceRoot(workspace, configuration);
            requireDirectory(behaviorRoot, "Java data-pack source");
            requireFile(new File(behaviorRoot, "pack.mcmeta"), "Java data-pack metadata");
            File dataRoot = new File(behaviorRoot, "data");
            requireDirectory(dataRoot, "generated data resources");
            include = path -> {
                String relative = behaviorRoot.toPath().relativize(path).toString().replace(File.separatorChar, '/');
                return relative.equals("pack.mcmeta") || relative.equals("pack.png") || relative.startsWith("data/");
            };
            format = "java-data-pack";
        }

        int entryCount = writeZipAtomically(behaviorRoot.toPath(), include, output.toPath(), overwrite, null);
        if (entryCount == 0)
            throw new IllegalStateException("No generated behavior/data-pack files were found; regenerate the workspace first");

        Map<String, Object> result = baseResult(output, format, entryCount);
        result.put("sourceRoot", behaviorRoot.getAbsolutePath());
        return result;
    }

    static Map<String, Object> exportBedrockAddon(Workspace workspace, String outputPathValue, boolean overwrite)
            throws IOException {
        BedrockAddonPackState packState = validateBedrockAddonPackState(workspace);
        File resourceRoot = packState.resourceRoot;
        File behaviorRoot = packState.behaviorRoot;
        BedrockManifest resourceManifest = packState.resourceManifest;
        BedrockManifest behaviorManifest = packState.behaviorManifest;
        File output = validateArchiveOutput(workspace, outputPathValue, ".mcaddon", overwrite);

        Path parent = output.getParentFile().toPath();
        if (parent == null)
            throw new IllegalArgumentException("outputPath must have a parent directory");
        String resourcePackName = resourceRoot.getName() + ".mcpack";
        String behaviorPackName = behaviorRoot.getName() + ".mcpack";
        Path staging = null;
        Path outerTemporary = null;
        boolean completed = false;
        try {
            staging = Files.createTempDirectory(parent, output.getName() + ".packs");
            Path resourcePack = staging.resolve(resourcePackName);
            Path behaviorPack = staging.resolve(behaviorPackName);
            int resourcePackEntryCount = writeZipAtomically(resourceRoot.toPath(), path -> true, resourcePack, false,
                    null);
            int behaviorPackEntryCount = writeZipAtomically(behaviorRoot.toPath(), path -> true, behaviorPack, false,
                    null);

            outerTemporary = Files.createTempFile(parent, output.getName(), ".tmp");
            try (OutputStream outputStream = Files.newOutputStream(outerTemporary);
                    ZipOutputStream zip = new ZipOutputStream(outputStream)) {
                zip.putNextEntry(new ZipEntry(resourcePackName));
                Files.copy(resourcePack, zip);
                zip.closeEntry();
                zip.putNextEntry(new ZipEntry(behaviorPackName));
                Files.copy(behaviorPack, zip);
                zip.closeEntry();
            }
            moveIntoPlace(outerTemporary, output.toPath(), overwrite);
            completed = true;

            Map<String, Object> result = baseResult(output, "bedrock-addon", 2);
            result.put("packCount", 2);
            result.put("sourceFileCount", resourcePackEntryCount + behaviorPackEntryCount);
            result.put("resourcePackName", resourceRoot.getName());
            result.put("behaviorPackName", behaviorRoot.getName());
            result.put("resourcePackEntry", resourcePackName);
            result.put("behaviorPackEntry", behaviorPackName);
            result.put("resourcePackEntryCount", resourcePackEntryCount);
            result.put("behaviorPackEntryCount", behaviorPackEntryCount);
            result.put("resourcePackUuid", resourceManifest.uuid());
            result.put("behaviorPackUuid", behaviorManifest.uuid());
            return result;
        } finally {
            if (!completed && outerTemporary != null)
                Files.deleteIfExists(outerTemporary);
            if (staging != null)
                deleteTreeQuietly(staging);
        }
    }


    static BedrockAddonPackState validateBedrockAddonPackState(Workspace workspace) throws IOException {
        if (workspace == null)
            throw new IllegalStateException("No workspace is currently open");
        if (workspace.getGeneratorConfiguration().getGeneratorFlavor() != GeneratorFlavor.ADDON)
            throw new IllegalArgumentException("The active generator is not a Bedrock addon generator");

        GeneratorConfiguration configuration = workspace.getGeneratorConfiguration();
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, configuration);
        File behaviorRoot = GeneratorUtils.getSourceRoot(workspace, configuration);
        requireDirectory(resourceRoot, "Bedrock resource-pack source");
        requireDirectory(behaviorRoot, "Bedrock behavior-pack source");
        File resourceManifestFile = new File(resourceRoot, "manifest.json");
        File behaviorManifestFile = new File(behaviorRoot, "manifest.json");
        requireFile(resourceManifestFile, "Bedrock resource-pack manifest");
        requireFile(behaviorManifestFile, "Bedrock behavior-pack manifest");
        if (resourceRoot.getCanonicalFile().equals(behaviorRoot.getCanonicalFile()))
            throw new IllegalStateException("Bedrock resource and behavior pack roots must be distinct");
        if (resourceRoot.getName().equals(behaviorRoot.getName()))
            throw new IllegalStateException("Bedrock resource and behavior pack root names must be distinct");
        requireNoSymbolicLinks(resourceRoot.toPath(), "resource");
        requireNoSymbolicLinks(behaviorRoot.toPath(), "behavior");

        BedrockManifest resourceManifest = readBedrockManifest(resourceManifestFile, "resources", "resource");
        BedrockManifest behaviorManifest = readBedrockManifest(behaviorManifestFile, "data", "behavior");
        validateBedrockPackLinkage(resourceManifest, behaviorManifest);
        return new BedrockAddonPackState(resourceRoot, behaviorRoot, resourceManifest, behaviorManifest);
    }

    static final class BedrockAddonPackState {
        final File resourceRoot;
        final File behaviorRoot;
        final BedrockManifest resourceManifest;
        final BedrockManifest behaviorManifest;

        BedrockAddonPackState(File resourceRoot, File behaviorRoot, BedrockManifest resourceManifest,
                BedrockManifest behaviorManifest) {
            this.resourceRoot = resourceRoot;
            this.behaviorRoot = behaviorRoot;
            this.resourceManifest = resourceManifest;
            this.behaviorManifest = behaviorManifest;
        }
    }

    private static void requireNoSymbolicLinks(Path root, String label) throws IOException {
        if (Files.isSymbolicLink(root))
            throw new IllegalStateException("Bedrock " + label + "-pack source root must not be a symbolic link");
        try (Stream<Path> stream = Files.walk(root)) {
            stream.filter(Files::isSymbolicLink).findFirst().ifPresent(path -> {
                throw new IllegalStateException("Bedrock " + label + "-pack source must not contain symbolic links: "
                        + root.relativize(path).toString().replace(File.separatorChar, '/'));
            });
        }
    }

    private record BedrockManifest(String uuid, List<Integer> version, List<BedrockDependency> dependencies) {
    }

    private record BedrockDependency(String uuid, List<Integer> version) {
    }

    private static BedrockManifest readBedrockManifest(File manifestFile, String expectedModuleType, String label)
            throws IOException {
        final com.fasterxml.jackson.databind.JsonNode root;
        try (com.fasterxml.jackson.core.JsonParser parser = OBJECT_MAPPER.createParser(manifestFile)) {
            root = OBJECT_MAPPER.readTree(parser);
            if (parser.nextToken() != null)
                throw new IllegalStateException("Bedrock " + label + "-pack manifest has trailing JSON content: "
                        + manifestFile.getAbsolutePath());
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Bedrock " + label + "-pack manifest is not valid JSON: "
                    + manifestFile.getAbsolutePath());
        }
        if (root == null || !root.isObject())
            throw new IllegalStateException("Bedrock " + label + "-pack manifest root must be an object");
        if (!root.path("format_version").isInt() || root.path("format_version").asInt() != 2)
            throw new IllegalStateException("Bedrock " + label + "-pack manifest format_version must be 2");
        com.fasterxml.jackson.databind.JsonNode header = root.path("header");
        if (!header.isObject())
            throw new IllegalStateException("Bedrock " + label + "-pack manifest must define a header object");
        if (!header.path("name").isTextual() || header.path("name").asText().isBlank())
            throw new IllegalStateException("Bedrock " + label + "-pack header must define a non-empty name");
        String uuid = header.path("uuid").asText(null);
        validateBedrockUuid(uuid, label + "-pack header");
        java.util.Set<java.util.UUID> manifestUuids = new java.util.HashSet<>();
        manifestUuids.add(java.util.UUID.fromString(uuid));
        List<Integer> version = readBedrockVersion(header.path("version"), label + "-pack header");
        readBedrockVersion(header.path("min_engine_version"), label + "-pack minimum engine");
        com.fasterxml.jackson.databind.JsonNode modules = root.path("modules");
        if (!modules.isArray() || modules.isEmpty())
            throw new IllegalStateException("Bedrock " + label + "-pack manifest must define at least one module");
        boolean moduleFound = false;
        for (com.fasterxml.jackson.databind.JsonNode module : modules) {
            if (!module.isObject())
                throw new IllegalStateException("Bedrock " + label + "-pack modules must be objects");
            readBedrockVersion(module.path("version"), label + "-pack module");
            String moduleUuid = module.path("uuid").asText(null);
            validateBedrockUuid(moduleUuid, label + "-pack module");
            if (!manifestUuids.add(java.util.UUID.fromString(moduleUuid)))
                throw new IllegalStateException("Bedrock " + label
                        + "-pack manifest UUIDs must be distinct across the header and modules");
            if ("script".equals(module.path("type").asText())
                    && (!"javascript".equals(module.path("language").asText())
                    || module.path("entry").asText("").isBlank()))
                throw new IllegalStateException("Bedrock " + label
                        + "-pack script module must use javascript language and define an entry");
            if (expectedModuleType.equals(module.path("type").asText()))
                moduleFound = true;
        }
        if (!moduleFound)
            throw new IllegalStateException("Bedrock " + label + "-pack manifest must contain a "
                    + expectedModuleType + " module");
        List<BedrockDependency> dependencies = new java.util.ArrayList<>();
        com.fasterxml.jackson.databind.JsonNode dependenciesNode = root.path("dependencies");
        if (!dependenciesNode.isMissingNode() && !dependenciesNode.isNull() && !dependenciesNode.isArray())
            throw new IllegalStateException("Bedrock " + label + "-pack dependencies must be an array");
        if (dependenciesNode.isArray()) {
            for (com.fasterxml.jackson.databind.JsonNode dependency : dependenciesNode) {
                if (!dependency.isObject())
                    throw new IllegalStateException("Bedrock " + label + "-pack dependencies must be objects");
                if (dependency.hasNonNull("module_name")) {
                    if (!dependency.path("module_name").isTextual() || dependency.path("module_name").asText().isBlank()
                            || !dependency.path("version").isTextual() || dependency.path("version").asText().isBlank())
                        throw new IllegalStateException("Bedrock " + label
                                + "-pack module dependency must define module_name and version strings");
                    continue;
                }
                String dependencyUuid = dependency.path("uuid").asText(null);
                validateBedrockUuid(dependencyUuid, label + "-pack dependency");
                dependencies.add(new BedrockDependency(dependencyUuid,
                        readBedrockVersion(dependency.path("version"), label + "-pack dependency")));
            }
        }
        if ("data".equals(expectedModuleType) && dependencies.isEmpty())
            throw new IllegalStateException("Bedrock behavior-pack manifest must declare its resource-pack dependency");
        return new BedrockManifest(uuid, version, List.copyOf(dependencies));
    }


    private static void validateBedrockUuid(String uuid, String label) {
        if (uuid == null || uuid.isBlank())
            throw new IllegalStateException("Bedrock " + label + " must define a uuid");
        try {
            java.util.UUID.fromString(uuid);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Bedrock " + label + " uuid is not a valid UUID");
        }
    }

    private static List<Integer> readBedrockVersion(com.fasterxml.jackson.databind.JsonNode version, String label) {
        if (!version.isArray() || version.size() != 3)
            throw new IllegalStateException("Bedrock " + label + " version must contain exactly three numbers");
        List<Integer> result = new java.util.ArrayList<>();
        for (int i = 0; i < 3; i++) {
            if (!version.path(i).isInt() || version.path(i).asInt() < 0)
                throw new IllegalStateException("Bedrock " + label + " version must contain non-negative integers");
            result.add(version.path(i).asInt());
        }
        return List.copyOf(result);
    }

    private static void validateBedrockPackLinkage(BedrockManifest resourceManifest, BedrockManifest behaviorManifest) {
        if (resourceManifest.uuid().equals(behaviorManifest.uuid()))
            throw new IllegalStateException("Bedrock resource and behavior pack manifests must use distinct header UUIDs");
        boolean linked = false;
        for (BedrockDependency dependency : behaviorManifest.dependencies()) {
            if (dependency.uuid().equals(resourceManifest.uuid()) && dependency.version().equals(resourceManifest.version())) {
                linked = true;
                break;
            }
        }
        if (!linked)
            throw new IllegalStateException("Bedrock behavior-pack manifest does not depend on the canonical resource-pack UUID/version");
    }

    private static void deleteTreeQuietly(Path root) {
        try (Stream<Path> stream = Files.walk(root)) {
            stream.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Best-effort cleanup only; the export failure or result is already determined.
                }
            });
        } catch (IOException ignored) {
            // Best-effort cleanup only.
        }
    }

    static Map<String, Object> exportModrinth(Workspace workspace, String outputPathValue, String summary,
            boolean overwrite) throws IOException {
        File output = validateArchiveOutput(workspace, outputPathValue, ".mrpack", overwrite);
        if (summary != null) {
            if (summary.isBlank() || summary.length() > 256 || summary.chars().anyMatch(Character::isISOControl))
                throw new IllegalArgumentException("summary must be 1-256 characters and must not contain control characters");
        }

        String versionId = workspace.getWorkspaceSettings().getVersion();
        String modName = workspace.getWorkspaceSettings().getModName();
        if (versionId == null || versionId.isBlank())
            throw new IllegalStateException("Workspace version is empty; set it before exporting a Modrinth pack");
        if (modName == null || modName.isBlank())
            throw new IllegalStateException("Workspace mod name is empty; set it before exporting a Modrinth pack");

        File jar = findBuiltModJar(workspace);
        GeneratorFlavor flavor = workspace.getGeneratorConfiguration().getGeneratorFlavor();
        String loader = modrinthLoaderKey(flavor);
        String loaderVersion = loader == null ? null : resolveModrinthLoaderVersion(workspace, flavor);

        Map<String, Object> index = new LinkedHashMap<>();
        index.put("formatVersion", 1);
        index.put("game", "minecraft");
        index.put("versionId", versionId);
        index.put("name", modName);
        index.put("summary", summary == null ? "MCreatorMCP generated modpack" : summary);
        index.put("files", List.of());
        Map<String, Object> dependencies = new LinkedHashMap<>();
        dependencies.put("minecraft", workspace.getGenerator().getGeneratorMinecraftVersion());
        if (loader != null)
            dependencies.put(loader, loaderVersion);
        index.put("dependencies", dependencies);

        Path parent = output.getParentFile().toPath();
        Path temporary = Files.createTempFile(parent, output.getName(), ".tmp");
        boolean completed = false;
        try {
            try (OutputStream outputStream = Files.newOutputStream(temporary);
                    ZipOutputStream zip = new ZipOutputStream(outputStream)) {
                zip.putNextEntry(new ZipEntry("modrinth.index.json"));
                zip.write(OBJECT_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsBytes(index));
                zip.closeEntry();

                zip.putNextEntry(new ZipEntry("overrides/mods/" + jar.getName()));
                Files.copy(jar.toPath(), zip);
                zip.closeEntry();
            }
            moveIntoPlace(temporary, output.toPath(), overwrite);
            completed = true;
        } finally {
            if (!completed) Files.deleteIfExists(temporary);
        }

        Map<String, Object> result = baseResult(output, "modrinth-modpack", 2);
        result.put("jarName", jar.getName());
        result.put("jarSizeBytes", jar.length());
        result.put("jarSha256", sha256(jar.toPath()));
        if (loader != null) result.put("loader", loader);
        result.put("minecraftVersion", workspace.getGenerator().getGeneratorMinecraftVersion());
        return result;
    }

    private static String modrinthLoaderKey(GeneratorFlavor flavor) {
        return switch (flavor) {
            case FORGE -> "forge";
            case NEOFORGE -> "neoforge";
            case FABRIC -> "fabric-loader";
            case QUILT -> "quilt-loader";
            default -> null;
        };
    }

    private static String resolveModrinthLoaderVersion(Workspace workspace, GeneratorFlavor flavor) throws IOException {
        if (flavor == GeneratorFlavor.FORGE || flavor == GeneratorFlavor.NEOFORGE) {
            String version = workspace.getGeneratorConfiguration().getGeneratorBuildFileVersion();
            if (version != null && !version.isBlank()) return version;
            throw new IllegalStateException("Workspace generator does not expose a " + flavor.name().toLowerCase() + " loader version");
        }

        String moduleNotation = flavor == GeneratorFlavor.FABRIC
                ? "net.fabricmc:fabric-loader"
                : "org.quiltmc:quilt-loader";
        String version = readLoaderDependencyVersion(workspace, moduleNotation);
        if (version != null && !version.isBlank()) return version;

        String[] catalogKeys = flavor == GeneratorFlavor.FABRIC
                ? new String[] { "fabric_loader", "fabric-loader", "fabric.loader", "loader" }
                : new String[] { "quilt_loader", "quilt-loader", "quilt.loader", "loader" };
        version = readVersionCatalogVersion(workspace, catalogKeys);
        if (version != null && !version.isBlank()) return version;

        String[] keys = flavor == GeneratorFlavor.FABRIC
                ? new String[] { "fabric_loader_version", "loader_version" }
                : new String[] { "quilt_loader_version", "loader_version" };
        for (String key : keys) {
            version = readGradleProperty(workspace, key);
            if (version != null && !version.isBlank()) return version;
        }
        throw new IllegalStateException("Workspace Gradle files do not expose a " + flavor.name().toLowerCase()
                + " loader version; export would write incorrect Modrinth dependency metadata");
    }

    private static String readLoaderDependencyVersion(Workspace workspace, String moduleNotation) throws IOException {
        File buildFile = new File(workspace.getFolderManager().getWorkspaceFolder(), "build.gradle");
        if (!buildFile.isFile()) return null;
        return extractLoaderDependencyVersion(Files.readString(buildFile.toPath()), moduleNotation);
    }

    static String extractLoaderDependencyVersion(String buildScript, String moduleNotation) {
        Pattern pattern = Pattern.compile(Pattern.quote(moduleNotation) + ":([0-9][A-Za-z0-9._+-]*)");
        String uncommentedBuildScript = BridgeProjectConfiguration.maskGroovyComments(buildScript);
        for (String line : uncommentedBuildScript.split("\\R")) {
            String trimmed = line.strip();
            if (trimmed.startsWith("//") || trimmed.startsWith("/*") || trimmed.startsWith("*")) continue;
            java.util.regex.Matcher matcher = pattern.matcher(trimmed);
            if (matcher.find()) return matcher.group(1);
        }
        return null;
    }

    private static String readVersionCatalogVersion(Workspace workspace, String... keys) throws IOException {
        File catalogFile = new File(workspace.getFolderManager().getWorkspaceFolder(), "gradle/libs.versions.toml");
        if (!catalogFile.isFile()) return null;
        return extractVersionCatalogVersion(Files.readString(catalogFile.toPath()), keys);
    }

    static String extractVersionCatalogVersion(String catalog, String... keys) {
        Map<String, String> versions = new LinkedHashMap<>();
        boolean inVersions = false;
        for (String line : catalog.split("\\R")) {
            String trimmed = line.strip();
            int comment = trimmed.indexOf('#');
            if (comment >= 0) trimmed = trimmed.substring(0, comment).strip();
            if (trimmed.isEmpty()) continue;
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                inVersions = trimmed.equals("[versions]");
                continue;
            }
            if (!inVersions) continue;
            int equals = trimmed.indexOf('=');
            if (equals < 0) continue;
            String key = trimmed.substring(0, equals).strip().replace("\"", "").replace("'", "");
            String value = trimmed.substring(equals + 1).strip().replace("\"", "").replace("'", "");
            versions.putIfAbsent(key, value);
        }
        for (String expected : keys) {
            String value = versions.get(expected);
            if (value != null && !value.isBlank()) return value;
        }
        return null;
    }

    private static String readGradleProperty(Workspace workspace, String key) throws IOException {
        File propertiesFile = new File(workspace.getFolderManager().getWorkspaceFolder(), "gradle.properties");
        if (!propertiesFile.isFile()) return null;
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(propertiesFile.toPath())) {
            properties.load(input);
        }
        return properties.getProperty(key);
    }

    private static File validateArchiveOutput(Workspace workspace, String outputPathValue, String extension,
            boolean overwrite) {
        if (outputPathValue == null || outputPathValue.isBlank())
            throw new IllegalArgumentException("outputPath must not be empty");
        File output = new File(outputPathValue).getAbsoluteFile();
        if (!output.getName().endsWith(extension))
            throw new IllegalArgumentException("outputPath must end with " + extension);
        try {
            File workspaceFolder = workspace.getFolderManager().getWorkspaceFolder().getCanonicalFile();
            File canonicalOutput = output.getCanonicalFile();
            if (canonicalOutput.equals(workspaceFolder)
                    || canonicalOutput.getPath().startsWith(workspaceFolder.getPath() + File.separator))
                throw new IllegalArgumentException("outputPath must be outside the workspace folder");
        } catch (IOException e) {
            throw new IllegalArgumentException("outputPath could not be resolved: " + e.getMessage());
        }
        if (output.isDirectory())
            throw new IllegalArgumentException("outputPath is a directory: " + output);
        if (output.exists() && !overwrite)
            throw new IllegalArgumentException("outputPath already exists; pass overwrite=true to replace it");
        File parent = output.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs())
            throw new IllegalArgumentException("Could not create output directory: " + parent);
        return output;
    }

    private static void requireDirectory(File directory, String description) {
        if (directory == null || !directory.isDirectory())
            throw new IllegalStateException("No " + description + " directory was found; regenerate the workspace first");
    }

    private static void requireFile(File file, String description) {
        if (!file.isFile())
            throw new IllegalStateException("No " + description + " was found; regenerate the workspace first");
    }

    private static int writeZipAtomically(Path sourceRoot, Predicate<Path> include, Path output, boolean overwrite,
            byte[] resourceMetadataOverride) throws IOException {
        Path parent = output.getParent();
        if (parent == null) throw new IllegalArgumentException("outputPath must have a parent directory");
        Path temporary = Files.createTempFile(parent, output.getFileName().toString(), ".tmp");
        boolean completed = false;
        int entryCount = 0;
        try {
            try (OutputStream outputStream = Files.newOutputStream(temporary);
                    ZipOutputStream zip = new ZipOutputStream(outputStream)) {
                List<Path> files;
                try (Stream<Path> stream = Files.walk(sourceRoot)) {
                    files = stream.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)).filter(include)
                            .sorted(Comparator.comparing(Path::toString)).toList();
                }
                for (Path file : files) {
                    String entryName = sourceRoot.relativize(file).toString().replace(File.separatorChar, '/');
                    zip.putNextEntry(new ZipEntry(entryName));
                    Files.copy(file, zip);
                    zip.closeEntry();
                    entryCount++;
                }
                if (resourceMetadataOverride != null) {
                    zip.putNextEntry(new ZipEntry("pack.mcmeta"));
                    zip.write(resourceMetadataOverride);
                    zip.closeEntry();
                    entryCount++;
                }
            }
            if (entryCount > 0) {
                moveIntoPlace(temporary, output, overwrite);
                completed = true;
            }
        } finally {
            if (!completed) Files.deleteIfExists(temporary);
        }
        return entryCount;
    }

    private static String renderCompatibleResourcePackMetadata(Workspace workspace) throws IOException {
        GeneratorConfiguration current = workspace.getGeneratorConfiguration();
        GeneratorConfiguration exactMinecraftMatch = null;
        GeneratorConfiguration exactBuildMatch = null;
        GeneratorConfiguration compatibleWildcardMatch = null;
        for (GeneratorConfiguration configuration : Generator.GENERATOR_CACHE.values().stream().sorted().toList()) {
            if (configuration.getGeneratorFlavor() != GeneratorFlavor.RESOURCEPACK) continue;
            if (exactMinecraftMatch == null && configuration.getGeneratorMinecraftVersion()
                    .equals(current.getGeneratorMinecraftVersion()))
                exactMinecraftMatch = configuration;
            if (exactBuildMatch == null && equalNonBlank(configuration.getGeneratorBuildFileVersion(),
                    current.getGeneratorBuildFileVersion()))
                exactBuildMatch = configuration;
            if (compatibleWildcardMatch == null && !configuration.getGeneratorMinecraftVersion()
                    .equals(current.getGeneratorMinecraftVersion())
                    && compatibleMinecraftVersion(configuration.getGeneratorMinecraftVersion(),
                            current.getGeneratorMinecraftVersion())
                    && wildcardDataPackFormatMatches(workspace, configuration))
                compatibleWildcardMatch = configuration;
        }
        GeneratorConfiguration candidate = exactMinecraftMatch != null ? exactMinecraftMatch
                : exactBuildMatch != null ? exactBuildMatch : compatibleWildcardMatch;
        if (candidate == null)
            throw new IllegalStateException("No resource-pack generator compatible with "
                    + current.getGeneratorName() + " is installed; cannot write correct resource-pack metadata");

        String templatePath = candidate.getGeneratorName() + "/templates/pack.mcmeta.ftl";
        try (InputStream input = PluginLoader.INSTANCE.getResourceAsStream(templatePath)) {
            if (input == null)
                throw new IllegalStateException("Compatible resource-pack generator has no pack.mcmeta template: "
                        + candidate.getGeneratorName());
            String contents = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            Template template = InlineTemplatesHandler.getTemplate(contents);
            StringWriter writer = new StringWriter();
            template.process(workspace.getGenerator().getBaseDataModelProvider().provide(), writer,
                    InlineTemplatesHandler.getConfiguration().getObjectWrapper());
            return writer.toString();
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to render resource-pack metadata from "
                    + candidate.getGeneratorName() + ": " + e.getMessage(), e);
        }
    }

    private static boolean wildcardDataPackFormatMatches(Workspace workspace,
            GeneratorConfiguration resourcepackCandidate) throws IOException {
        File metadataFile = new File(GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration()),
                "pack.mcmeta");
        double[] targetRange = extractPackFormatRange(Files.readString(metadataFile.toPath()));
        double[] candidateDataRange = siblingDataPackFormatRange(resourcepackCandidate);
        return targetRange != null && candidateDataRange != null
                && packFormatRangesOverlap(targetRange, candidateDataRange);
    }

    private static double[] siblingDataPackFormatRange(GeneratorConfiguration resourcepackCandidate) throws IOException {
        String resourcepackName = resourcepackCandidate.getGeneratorName();
        if (!resourcepackName.startsWith("resourcepack-")) return null;
        GeneratorConfiguration datapackConfiguration = Generator.GENERATOR_CACHE
                .get("datapack-" + resourcepackName.substring("resourcepack-".length()));
        if (datapackConfiguration == null) return null;
        String templatePath = datapackConfiguration.getGeneratorName() + "/templates/pack.mcmeta.ftl";
        try (InputStream input = PluginLoader.INSTANCE.getResourceAsStream(templatePath)) {
            if (input == null) return null;
            return extractPackFormatRange(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    static double[] extractPackFormatRange(String metadata) {
        String packObject = extractPackObject(metadata);
        if (packObject == null) return null;
        Double minimum = extractPackFormatValue(packObject, "min_format", false);
        Double maximum = extractPackFormatValue(packObject, "max_format", true);
        if (minimum != null && maximum != null) {
            return new double[] { minimum, maximum };
        }
        Double packFormat = extractPackFormatValue(packObject, "pack_format", false);
        if (packFormat != null) {
            return new double[] { packFormat, packFormat };
        }
        return null;
    }

    private static String extractPackObject(String metadata) {
        int depth = 0;
        for (int i = 0; i < metadata.length(); i++) {
            char c = metadata.charAt(i);
            if (c == '"') {
                int stringEnd = skipJsonString(metadata, i);
                if (depth == 1 && stringEnd < metadata.length()) {
                    int colon = stringEnd + 1;
                    while (colon < metadata.length() && Character.isWhitespace(metadata.charAt(colon))) colon++;
                    if (colon < metadata.length() && metadata.charAt(colon) == ':'
                            && "pack".equals(metadata.substring(i + 1, stringEnd))) {
                        int valueStart = colon + 1;
                        while (valueStart < metadata.length() && Character.isWhitespace(metadata.charAt(valueStart)))
                            valueStart++;
                        if (valueStart < metadata.length() && metadata.charAt(valueStart) == '{')
                            return extractObjectAt(metadata, valueStart);
                    }
                }
                i = stringEnd;
                continue;
            }
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
            }
        }
        return null;
    }

    private static String extractObjectAt(String metadata, int objectStart) {
        int depth = 0;
        for (int i = objectStart; i < metadata.length(); i++) {
            char c = metadata.charAt(i);
            if (c == '"') {
                i = skipJsonString(metadata, i);
                continue;
            }
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) return metadata.substring(objectStart, i + 1);
            }
        }
        return null;
    }

    private static int skipJsonString(String content, int quoteStart) {
        for (int i = quoteStart + 1; i < content.length(); i++) {
            if (content.charAt(i) == '\\') {
                i++;
            } else if (content.charAt(i) == '"') {
                return i;
            }
        }
        return content.length();
    }

    private static Double extractPackFormatValue(String packObject, String key, boolean upperBound) {
        int depth = 0;
        for (int i = 0; i < packObject.length(); i++) {
            char c = packObject.charAt(i);
            if (c == '"') {
                int stringEnd = skipJsonString(packObject, i);
                if (depth == 1 && stringEnd < packObject.length()) {
                    int colon = stringEnd + 1;
                    while (colon < packObject.length() && Character.isWhitespace(packObject.charAt(colon))) colon++;
                    if (colon < packObject.length() && packObject.charAt(colon) == ':'
                            && key.equals(packObject.substring(i + 1, stringEnd))) {
                        int valueStart = colon + 1;
                        while (valueStart < packObject.length() && Character.isWhitespace(packObject.charAt(valueStart)))
                            valueStart++;
                        Matcher matcher = Pattern.compile("\\[[^\\]]+\\]|[0-9]+(?:\\.[0-9]+)?")
                                .matcher(packObject).region(valueStart, packObject.length());
                        return matcher.lookingAt() ? parsePackFormatVersion(matcher.group(), upperBound) : null;
                    }
                }
                i = stringEnd;
                continue;
            }
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
            }
        }
        return null;
    }

    private static Double parsePackFormatVersion(String token, boolean upperBound) {
        token = token.strip();
        int major;
        int minor;
        if (token.startsWith("[")) {
            String[] parts = token.substring(1, token.length() - 1).split(",", -1);
            if (parts.length < 1 || parts.length > 2) return null;
            try {
                major = Integer.parseInt(parts[0].strip());
                minor = parts.length == 2 ? Integer.parseInt(parts[1].strip()) : 0;
            } catch (NumberFormatException e) {
                return null;
            }
        } else if (token.matches("[0-9]+(?:\\.[0-9]+)?")) {
            try {
                int decimal = token.indexOf('.');
                major = Integer.parseInt(decimal < 0 ? token : token.substring(0, decimal));
            } catch (NumberFormatException e) {
                return null;
            }
            // Minecraft's codec reads numeric bounds as integers and reserves minor versions for array form.
            minor = upperBound ? Integer.MAX_VALUE : 0;
        } else {
            return null;
        }
        if (major < 0 || minor < 0 || major > 1_000_000) return null;
        return major * 4_000_000_000.0 + minor;
    }

    static boolean packFormatRangesOverlap(double[] first, double[] second) {
        return first[0] <= second[1] && second[0] <= first[1];
    }

    static boolean compatibleMinecraftVersion(String resourcepackVersion, String modVersion) {
        if (resourcepackVersion == null || resourcepackVersion.isBlank() || modVersion == null || modVersion.isBlank())
            return false;
        if (resourcepackVersion.equals(modVersion)) return true;
        if (resourcepackVersion.endsWith(".x")) {
            String prefix = resourcepackVersion.substring(0, resourcepackVersion.length() - 2);
            if (modVersion.equals(prefix) || modVersion.startsWith(prefix + ".")) return true;
        }
        if (modVersion.endsWith(".x")) {
            String prefix = modVersion.substring(0, modVersion.length() - 2);
            return resourcepackVersion.equals(prefix) || resourcepackVersion.startsWith(prefix + ".");
        }
        return false;
    }

    private static boolean equalNonBlank(String left, String right) {
        return left != null && !left.isBlank() && left.equals(right);
    }

    private static void moveIntoPlace(Path temporary, Path output, boolean overwrite) throws IOException {
        if (!overwrite) {
            // Do not use ATOMIC_MOVE here: POSIX atomic rename may replace an existing destination even
            // when REPLACE_EXISTING is absent, while the plain move contract fails closed in that case.
            Files.move(temporary, output);
            return;
        }
        try {
            Files.move(temporary, output, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(temporary, output, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static Map<String, Object> baseResult(File output, String format, int entryCount) throws IOException {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("exported", true);
        result.put("format", format);
        result.put("outputPath", output.getAbsolutePath());
        result.put("sizeBytes", output.length());
        result.put("sha256", sha256(output.toPath()));
        result.put("entryCount", entryCount);
        return result;
    }

    private static File findBuiltModJar(Workspace workspace) {
        File libsDir = new File(workspace.getFolderManager().getWorkspaceFolder(), "build/libs");
        if (!libsDir.isDirectory())
            throw new IllegalStateException("No built JAR found. Build the workspace first");

        String expectedName = workspace.getWorkspaceSettings().getModID() + "-"
                + workspace.getWorkspaceSettings().getVersion() + ".jar";
        File expected = new File(libsDir, expectedName);
        if (expected.isFile() && expected.length() > 0) return expected;

        File[] jars = libsDir.listFiles(file -> file.isFile() && file.getName().endsWith(".jar")
                && !file.getName().endsWith("-sources.jar") && !file.getName().endsWith("-javadoc.jar"));
        if (jars == null || jars.length == 0)
            throw new IllegalStateException("No built JAR found. Build the workspace first");
        File newest = jars[0];
        for (File jar : jars) {
            if (jar.lastModified() > newest.lastModified()) newest = jar;
        }
        if (newest.length() == 0)
            throw new IllegalStateException("Built JAR is empty; rebuild the workspace");
        return newest;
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
