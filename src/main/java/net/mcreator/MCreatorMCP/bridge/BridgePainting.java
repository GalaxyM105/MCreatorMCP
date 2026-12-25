package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.types.Painting;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorUtils;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class BridgePainting {

    private static final int MIN_SIZE = 16;
    private static final int MAX_SIZE = 256;
    private static final String DEFAULT_PRIMARY = "#6D3FD1";
    private static final String DEFAULT_SECONDARY = "#E7B93E";

    private BridgePainting() {
    }

    static Map<String, Object> createPainting(MCreator mcreator, CreatePaintingTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.PAINTING))
            throw new IllegalArgumentException("The active generator does not support painting elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName,
                ModElementType.PAINTING);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.PAINTING);
        Preflight preflight = preflight(workspace, input, elementName, modElement.getRegistryName());
        Painting painting = buildPainting(workspace, modElement, preflight);
        List<GeneratorFile> preview = previewGeneratedOutputs(mcreator, painting);
        validateExpectedOutputs(modElement, preview);

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("title", painting.title);
        extra.put("author", painting.author);
        extra.put("width", painting.width);
        extra.put("height", painting.height);
        extra.put("widthBlocks", painting.width / 16);
        extra.put("heightBlocks", painting.height / 16);
        extra.put("texture", preflight.texture().textureName());
        extra.put("generatedTexture", preflight.texture().generated());
        extra.put("paintingTexture", displayWorkspacePath(workspace, preflight.texture().targetFile()));
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));

        Map<String, Object> creationResult;
        try {
            writeGeneratedSourceTexture(preflight.texture());
            creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, painting, extra,
                    createdElements);
            copyPaintingTexture(preflight.texture());
            verifyGeneratedOutputs(preview);
            verifyManagedPaintingOutputs(mcreator, modElement, painting, preflight.texture(), preview);
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            try {
                cleanupTextureArtifacts(preflight.texture());
            } catch (IOException cleanupFailure) {
                e.addSuppressed(cleanupFailure);
            }
            throw new IllegalStateException("Basic painting creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        String paintingId = workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName();
        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll(creationResult);
        result.put("atomicRollback", true);
        result.put("paintingVariant", paintingId);
        result.put("entitySelector", "@e[type=minecraft:painting,nbt={variant:\"" + paintingId + "\"}]");
        return result;
    }

    private record TexturePlan(String textureName, File sourceFile, File targetFile, boolean generated,
            byte[] sourceBytes, boolean sourceExisted, boolean targetExisted, boolean sameFile) {
    }

    private record Preflight(String title, String author, int width, int height, TexturePlan texture) {
    }

    private static Preflight preflight(Workspace workspace, CreatePaintingTool.Args input, String elementName,
            String registryName) throws IOException {
        int width = input.width == null ? 16 : input.width;
        int height = input.height == null ? 16 : input.height;
        validateDimension("width", width);
        validateDimension("height", height);

        String title = input.title == null || input.title.isBlank() ? displayName(elementName) : input.title.trim();
        validateText("title", title, 256);
        String workspaceAuthor = workspace.getWorkspaceSettings().getAuthor();
        String author = input.author == null || input.author.isBlank()
                ? (workspaceAuthor == null || workspaceAuthor.isBlank() ? "MCreatorMCP" : workspaceAuthor.trim())
                : input.author.trim();
        validateText("author", author, 256);

        if (!TextureType.OTHER.isSupported(workspace) || workspace.getFolderManager().getTexturesFolder(TextureType.OTHER) == null)
            throw new IllegalArgumentException("The active generator does not support painting textures");
        TexturePlan texture;
        if (input.texture == null || input.texture.isBlank()) {
            Color primary = parseColor(input.primaryColor == null || input.primaryColor.isBlank()
                    ? DEFAULT_PRIMARY : input.primaryColor, "primaryColor");
            Color secondary = parseColor(input.secondaryColor == null || input.secondaryColor.isBlank()
                    ? DEFAULT_SECONDARY : input.secondaryColor, "secondaryColor");
            byte[] png = renderPainting(width, height, primary, secondary, registryName);
            String textureName = registryName + "_generated";
            File source = textureFile(workspace, textureName);
            validateInsideWorkspace(workspace, source, "generated painting texture");
            boolean sourceExisted = source.isFile();
            if (sourceExisted && !Arrays.equals(Files.readAllBytes(source.toPath()), png))
                throw new IllegalArgumentException("Generated painting source texture already exists and would be overwritten: "
                        + displayWorkspacePath(workspace, source));
            texture = texturePlan(workspace, textureName, source, true, png, sourceExisted, registryName);
        } else {
            if (input.primaryColor != null && !input.primaryColor.isBlank())
                throw new IllegalArgumentException("primaryColor is used only when texture is omitted");
            if (input.secondaryColor != null && !input.secondaryColor.isBlank())
                throw new IllegalArgumentException("secondaryColor is used only when texture is omitted");
            String textureName = normalizeTextureName(input.texture);
            File source = textureFile(workspace, textureName);
            validateInsideWorkspace(workspace, source, "texture");
            if (!source.isFile())
                throw new IllegalArgumentException("texture does not exist in workspace other textures: " + input.texture);
            byte[] png = Files.readAllBytes(source.toPath());
            validateImageDimensions(source, png, width, height, "texture");
            texture = texturePlan(workspace, textureName, source, false, png, true, registryName);
        }
        return new Preflight(title, author, width, height, texture);
    }

    private static TexturePlan texturePlan(Workspace workspace, String textureName, File source, boolean generated,
            byte[] sourceBytes, boolean sourceExisted, String registryName) throws IOException {
        File target = new File(workspace.getFolderManager().getTexturesFolder(TextureType.OTHER),
                "painting/" + registryName + ".png");
        validateInsideWorkspace(workspace, target, "canonical painting texture");
        boolean sameFile = sameFile(source, target);
        boolean targetExisted = target.isFile();
        if (!sameFile && targetExisted && !Arrays.equals(Files.readAllBytes(target.toPath()), sourceBytes))
            throw new IllegalArgumentException("canonical painting texture target already exists and would be overwritten: "
                    + displayWorkspacePath(workspace, target));
        return new TexturePlan(textureName, source, target, generated, sourceBytes, sourceExisted, targetExisted,
                sameFile);
    }

    private static Painting buildPainting(Workspace workspace, ModElement modElement, Preflight preflight) {
        Painting painting = new Painting(modElement);
        painting.texture = new TextureHolder(workspace, preflight.texture().textureName());
        painting.width = preflight.width();
        painting.height = preflight.height();
        painting.title = preflight.title();
        painting.author = preflight.author();
        return painting;
    }

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, Painting painting) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, painting,
                "basic painting");
        if (files.isEmpty())
            throw new IllegalArgumentException("The active generator emits no output for basic painting elements");
        BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), files, "basic painting");
        return files;
    }

    private static void validateExpectedOutputs(ModElement modElement, List<GeneratorFile> preview) {
        boolean variantJson = false;
        for (GeneratorFile file : preview) {
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && file.getFile().getParentFile() != null
                    && "painting_variant".equals(file.getFile().getParentFile().getName()))
                variantJson = true;
        }
        if (!variantJson)
            throw new IllegalArgumentException("The active generator does not emit the expected painting-variant JSON output");
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Basic painting generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Basic painting generated-output verification failed; generated content differs from canonical generation preview: "
                        + target.getAbsolutePath());
        }
    }

    private static boolean generatedContentsEqual(GeneratorFile file, String actual) {
        String expected = file.contents();
        if (expected.equals(actual))
            return true;
        if (file.writer() != GeneratorFile.Writer.JSON)
            return false;
        try {
            return normalizedJson(JsonParser.parseString(expected)).equals(normalizedJson(JsonParser.parseString(actual)));
        } catch (Exception e) {
            return false;
        }
    }

    private static JsonElement normalizedJson(JsonElement element) {
        if (element == null || element.isJsonNull())
            return element;
        if (element.isJsonObject()) {
            JsonObject result = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet())
                result.add(entry.getKey(), normalizedJson(entry.getValue()));
            return result;
        }
        if (element.isJsonArray()) {
            JsonArray result = new JsonArray();
            for (JsonElement child : element.getAsJsonArray())
                result.add(normalizedJson(child));
            return result;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber())
            return new JsonPrimitive(element.getAsBigDecimal().stripTrailingZeros());
        return element;
    }

    private static void verifyManagedPaintingOutputs(MCreator mcreator, ModElement modElement, Painting painting,
            TexturePlan texture, List<GeneratorFile> preview) throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        String modid = workspace.getWorkspaceSettings().getModID();
        File variantJson = null;
        for (GeneratorFile file : preview) {
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName()))
                variantJson = file.getFile();
        }
        if (variantJson == null || !variantJson.isFile())
            throw new IllegalStateException("Basic painting generated-output verification failed; missing painting-variant JSON");
        try {
            JsonObject variant = JsonParser.parseString(Files.readString(variantJson.toPath())).getAsJsonObject();
            if (!variant.has("asset_id") || !(modid + ":" + modElement.getRegistryName())
                    .equals(variant.get("asset_id").getAsString()))
                throw new IllegalStateException("Basic painting generated-output verification failed; painting asset id does not match the canonical definition");
            if (!variant.has("width") || variant.get("width").getAsInt() != painting.width / 16
                    || !variant.has("height") || variant.get("height").getAsInt() != painting.height / 16)
                throw new IllegalStateException("Basic painting generated-output verification failed; painting dimensions do not match the canonical definition");
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Basic painting generated-output verification failed; painting-variant JSON is invalid", e);
        }
        verifyLocalization(workspace, modElement, painting);
        verifyPlaceableTag(workspace, modElement);
        verifyPaintingTexture(texture);
    }

    private static void verifyLocalization(Workspace workspace, ModElement modElement, Painting painting)
            throws IOException {
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Basic painting generated-output verification failed; the active generator has no resource root");
        String modid = workspace.getWorkspaceSettings().getModID();
        File langFile = new File(resourceRoot, "assets/" + modid + "/lang/en_us.json");
        if (!langFile.isFile())
            throw new IllegalStateException("Basic painting generated-output verification failed; missing localization file");
        String titleKey = "painting." + modid + "." + modElement.getRegistryName() + ".title";
        String authorKey = "painting." + modid + "." + modElement.getRegistryName() + ".author";
        try {
            JsonObject lang = JsonParser.parseString(Files.readString(langFile.toPath())).getAsJsonObject();
            if (!lang.has(titleKey) || !painting.title.equals(lang.get(titleKey).getAsString()))
                throw new IllegalStateException("Basic painting generated-output verification failed; missing or mismatched painting title localization");
            if (!lang.has(authorKey) || !painting.author.equals(lang.get(authorKey).getAsString()))
                throw new IllegalStateException("Basic painting generated-output verification failed; missing or mismatched painting author localization");
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Basic painting generated-output verification failed; localization file is invalid", e);
        }
    }

    private static void verifyPlaceableTag(Workspace workspace, ModElement modElement) throws IOException {
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Basic painting generated-output verification failed; the active generator has no resource root");
        File tagFile = new File(resourceRoot, "data/minecraft/tags/painting_variant/placeable.json");
        if (!tagFile.isFile())
            throw new IllegalStateException("Basic painting generated-output verification failed; missing vanilla placeable painting-variant tag");
        String id = workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName();
        try {
            JsonObject tag = JsonParser.parseString(Files.readString(tagFile.toPath())).getAsJsonObject();
            JsonArray values = tag.has("values") && tag.get("values").isJsonArray() ? tag.getAsJsonArray("values") : null;
            if (values == null)
                throw new IllegalStateException("Basic painting generated-output verification failed; placeable tag has no values array");
            boolean found = false;
            for (JsonElement value : values) {
                if (value.isJsonPrimitive() && id.equals(value.getAsString()))
                    found = true;
                if (value.isJsonObject() && value.getAsJsonObject().has("id")
                        && id.equals(value.getAsJsonObject().get("id").getAsString()))
                    found = true;
            }
            if (!found)
                throw new IllegalStateException("Basic painting generated-output verification failed; painting variant is not present in the vanilla placeable tag");
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Basic painting generated-output verification failed; placeable tag is invalid", e);
        }
    }

    private static void verifyPaintingTexture(TexturePlan texture) throws IOException {
        if (!texture.targetFile().isFile())
            throw new IllegalStateException("Basic painting generated-output verification failed; missing painting texture: "
                    + texture.targetFile().getAbsolutePath());
        if (!Arrays.equals(Files.readAllBytes(texture.targetFile().toPath()), texture.sourceBytes()))
            throw new IllegalStateException("Basic painting generated-output verification failed; painting texture does not match the canonical source texture");
    }

    private static void copyPaintingTexture(TexturePlan texture) throws IOException {
        if (texture.sameFile())
            return;
        File parent = texture.targetFile().getParentFile();
        if (parent != null)
            Files.createDirectories(parent.toPath());
        if (texture.targetFile().isFile()) {
            if (!Arrays.equals(Files.readAllBytes(texture.targetFile().toPath()), texture.sourceBytes()))
                throw new IllegalStateException("Basic painting texture verification failed; canonical texture target changed concurrently: "
                        + texture.targetFile().getAbsolutePath());
            return;
        }
        writeBytesAtomically(texture.targetFile().toPath(), texture.sourceBytes());
    }

    private static void writeGeneratedSourceTexture(TexturePlan texture) throws IOException {
        if (!texture.generated() || texture.sourceExisted())
            return;
        File parent = texture.sourceFile().getParentFile();
        if (parent != null)
            Files.createDirectories(parent.toPath());
        writeBytesAtomically(texture.sourceFile().toPath(), texture.sourceBytes());
    }

    private static void writeBytesAtomically(java.nio.file.Path target, byte[] bytes) throws IOException {
        java.nio.file.Path parent = target.getParent();
        if (parent != null)
            Files.createDirectories(parent);
        java.nio.file.Path temp = Files.createTempFile(parent, target.getFileName().toString(), ".tmp");
        try {
            Files.write(temp, bytes);
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static void cleanupTextureArtifacts(TexturePlan texture) throws IOException {
        if (!texture.sameFile() && !texture.targetExisted() && texture.targetFile().isFile()
                && Arrays.equals(Files.readAllBytes(texture.targetFile().toPath()), texture.sourceBytes()))
            Files.deleteIfExists(texture.targetFile().toPath());
        if (texture.generated() && !texture.sourceExisted() && texture.sourceFile().isFile()
                && Arrays.equals(Files.readAllBytes(texture.sourceFile().toPath()), texture.sourceBytes()))
            Files.deleteIfExists(texture.sourceFile().toPath());
    }

    private static byte[] renderPainting(int width, int height, Color primary, Color secondary, String registryName)
            throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        int seed = registryName.hashCode();
        Color dark = scale(primary, 0.45);
        Color mid = scale(primary, 0.82);
        Color light = scale(primary, 1.22);
        Color accent = scale(secondary, 1.05);
        int cell = Math.max(2, Math.min(width, height) / 8);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int noise = Math.abs((x * 31 + y * 17 + seed) % 13);
                Color color = noise < 4 ? dark : noise < 8 ? mid : primary;
                if ((x / cell + y / cell) % 2 == 0)
                    color = scale(color, 0.88);
                image.setRGB(x, y, color.getRGB());
            }
        }
        Graphics2D graphics = image.createGraphics();
        int border = Math.max(1, Math.min(width, height) / 16);
        graphics.setColor(accent);
        for (int i = 0; i < border; i++)
            graphics.drawRect(i, i, width - 1 - i * 2, height - 1 - i * 2);
        graphics.setColor(light);
        int cx = width / 2;
        int cy = height / 2;
        int radiusX = Math.max(2, width / 4);
        int radiusY = Math.max(2, height / 4);
        for (int y = Math.max(border, cy - radiusY); y < Math.min(height - border, cy + radiusY); y++) {
            for (int x = Math.max(border, cx - radiusX); x < Math.min(width - border, cx + radiusX); x++) {
                double dx = (x - cx) / (double) radiusX;
                double dy = (y - cy) / (double) radiusY;
                if (Math.abs(dx) + Math.abs(dy) < 0.9)
                    image.setRGB(x, y, light.getRGB());
            }
        }
        graphics.setColor(accent);
        graphics.drawLine(cx, Math.max(border, cy - radiusY), cx, Math.min(height - border - 1, cy + radiusY));
        graphics.drawLine(Math.max(border, cx - radiusX), cy, Math.min(width - border - 1, cx + radiusX), cy);
        graphics.dispose();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", output))
            throw new IOException("No PNG writer available for generated painting texture");
        return output.toByteArray();
    }

    private static Color scale(Color color, double factor) {
        return new Color(Math.min(255, (int) Math.round(color.getRed() * factor)),
                Math.min(255, (int) Math.round(color.getGreen() * factor)),
                Math.min(255, (int) Math.round(color.getBlue() * factor)));
    }

    private static void validateImageDimensions(File file, byte[] png, int width, int height, String field) {
        try {
            BufferedImage image = ImageIO.read(file);
            if (image == null || image.getWidth() != width || image.getHeight() != height)
                throw new IllegalArgumentException(field + " PNG dimensions must exactly match width x height ("
                        + width + "x" + height + "): " + file.getName());
        } catch (IOException e) {
            throw new IllegalArgumentException(field + " is not a readable PNG image: " + file.getName(), e);
        }
    }

    private static File textureFile(Workspace workspace, String textureName) {
        return workspace.getFolderManager().getTextureFile(textureName, TextureType.OTHER);
    }

    private static void validateInsideWorkspace(Workspace workspace, File file, String label) {
        if (!workspace.getFolderManager().isFileInWorkspace(file))
            throw new IllegalArgumentException(label + " resolves outside the workspace: " + file.getAbsolutePath());
    }

    private static String normalizeTextureName(String input) {
        String value = input.trim();
        if (value.endsWith(".png"))
            value = value.substring(0, value.length() - 4);
        if (value.isEmpty() || value.contains("/") || value.contains("\\") || value.contains(":"))
            throw new IllegalArgumentException("texture must be a simple workspace other texture name without .png: " + input);
        return value;
    }

    private static void validateDimension(String field, int value) {
        if (value < MIN_SIZE || value > MAX_SIZE || value % 16 != 0)
            throw new IllegalArgumentException(field + " must be a multiple of 16 from " + MIN_SIZE + " through "
                    + MAX_SIZE + " pixels");
    }

    private static Color parseColor(String input, String field) {
        String value = input.trim();
        if (value.startsWith("#"))
            value = value.substring(1);
        if (!value.matches("[0-9a-fA-F]{6}"))
            throw new IllegalArgumentException(field + " must be an opaque hex color in #RRGGBB form");
        return new Color(Integer.parseInt(value, 16));
    }

    private static String displayName(String elementName) {
        return elementName.trim().replaceAll("(?<!^)(?=[A-Z])", " ");
    }

    private static void validateText(String field, String value, int maxLength) {
        if (value.isEmpty() || value.length() > maxLength)
            throw new IllegalArgumentException(field + " must be 1-" + maxLength + " characters");
        if (value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0)
            throw new IllegalArgumentException(field + " must be a single line");
    }

    private static boolean sameFile(File first, File second) {
        try {
            return first.getCanonicalFile().equals(second.getCanonicalFile());
        } catch (IOException e) {
            return first.toPath().toAbsolutePath().normalize().equals(second.toPath().toAbsolutePath().normalize());
        }
    }

    private static List<String> workspaceRelativePaths(Workspace workspace, List<GeneratorFile> files) {
        List<String> result = new ArrayList<>();
        for (GeneratorFile file : files)
            result.add(displayWorkspacePath(workspace, file.getFile()));
        return result;
    }

    private static String displayWorkspacePath(Workspace workspace, File file) {
        String workspaceRoot = workspace.getWorkspaceFolder().toPath().toAbsolutePath().normalize().toString();
        String path = file.toPath().toAbsolutePath().normalize().toString();
        if (path.startsWith(workspaceRoot + File.separator))
            return path.substring(workspaceRoot.length() + 1).replace(File.separatorChar, '/');
        return path.replace(File.separatorChar, '/');
    }
}
