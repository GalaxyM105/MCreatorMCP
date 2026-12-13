package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.util.image.ImageUtils;
import net.mcreator.workspace.Workspace;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.swing.ImageIcon;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Canonical atomic texture-batch creation exposed through MCreator's built-in MCP.
 */
final class BridgeTextureSet {

    private static final int MAX_TEXTURES = 64;
    private static final int MAX_DIMENSION = 4096;
    private static final long MAX_PIXELS = 16_777_216;
    private static final long MAX_SOURCE_BYTES = 16L * 1024 * 1024;
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

    private BridgeTextureSet() {
    }

    static Map<String, Object> createTextureSet(MCreator mcreator,
            List<CreateTextureSetTool.TextureDefinition> textureDefinitions) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (textureDefinitions == null || textureDefinitions.isEmpty())
            throw new IllegalArgumentException("textures must contain at least one texture definition");
        if (textureDefinitions.size() > MAX_TEXTURES)
            throw new IllegalArgumentException("textures must not contain more than " + MAX_TEXTURES + " entries in one atomic batch");

        List<PreparedTexture> preparedTextures = new ArrayList<>();
        BatchState batchState = new BatchState();
        for (int i = 0; i < textureDefinitions.size(); i++) {
            preparedTextures.add(prepareTexture(workspace, textureDefinitions.get(i), i, batchState));
        }

        List<File> createdFiles = new ArrayList<>();
        try {
            for (PreparedTexture prepared : preparedTextures) {
                Files.createDirectories(prepared.textureFile().getParentFile().toPath());
                writeNewFile(prepared.textureFile(), prepared.pngBytes(), createdFiles);
                new ImageIcon(prepared.textureFile().getAbsolutePath()).getImage().flush();
                if (prepared.animated()) {
                    writeNewFile(prepared.mcmetaFile(), prepared.mcmetaJson().getBytes(StandardCharsets.UTF_8), createdFiles);
                }
            }
            BridgeWorkspaceMaintenance.runOnEdt(mcreator::reloadWorkspaceTabContents);
        } catch (Exception e) {
            rollbackCreatedTextures(preparedTextures, createdFiles, e);
            throw e;
        }

        List<Map<String, Object>> textureResults = new ArrayList<>();
        for (PreparedTexture prepared : preparedTextures) {
            Map<String, Object> textureResult = new LinkedHashMap<>();
            textureResult.put("name", prepared.name());
            textureResult.put("type", prepared.type().toString().toLowerCase(Locale.ROOT));
            textureResult.put("textureFile", prepared.textureFile().getAbsolutePath());
            textureResult.put("width", prepared.width());
            textureResult.put("height", prepared.height());
            textureResult.put("animated", prepared.animated());
            if (prepared.animated()) {
                textureResult.put("mcmetaFile", prepared.mcmetaFile().getAbsolutePath());
                textureResult.put("frameCount", prepared.frameCount());
                textureResult.put("frameTime", prepared.frameTime());
                if (prepared.frames() != null)
                    textureResult.put("frames", prepared.frames());
                if (prepared.interpolate() != null)
                    textureResult.put("interpolate", prepared.interpolate());
            }
            textureResult.put("sha256", sha256(prepared.pngBytes()));
            textureResults.add(textureResult);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("created", true);
        result.put("createdCount", textureResults.size());
        result.put("atomicRollback", true);
        result.put("textures", textureResults);
        return result;
    }

    private static PreparedTexture prepareTexture(Workspace workspace,
            CreateTextureSetTool.TextureDefinition definition, int index, BatchState batchState) throws IOException {
        if (definition == null)
            throw new IllegalArgumentException("textures[" + index + "] must not be null");
        String name = validateTextureName(definition.name, index);
        TextureType type = validateTextureType(workspace, definition.type, index);
        File textureFile = workspace.getFolderManager().getTextureFile(name, type);
        File mcmetaFile = new File(textureFile.getParentFile(), textureFile.getName() + ".mcmeta");
        if (!workspace.getFolderManager().isFileInWorkspace(textureFile))
            throw new IllegalArgumentException("textures[" + index + "] texture file is outside the workspace");
        if (textureFile.exists())
            throw new IllegalArgumentException("textures[" + index + "] texture already exists: " + name);
        if (mcmetaFile.exists())
            throw new IllegalArgumentException("textures[" + index + "] animation metadata already exists for: " + name);
        String targetKey = textureFile.getAbsoluteFile().toPath().normalize().toString();
        if (!batchState.targets.add(targetKey))
            throw new IllegalArgumentException("textures[" + index + "] duplicates another output texture in this batch: " + name);

        byte[] pngInput = loadPngInput(definition, index);
        BufferedImage source = decodePng(pngInput, index);

        int outputWidth = definition.width == null ? source.getWidth() : definition.width;
        int outputHeight = definition.height == null ? source.getHeight() : definition.height;
        validateDimensions(outputWidth, outputHeight, "textures[" + index + "] output");
        batchState.outputPixels += (long) outputWidth * outputHeight;
        if (batchState.outputPixels > MAX_PIXELS)
            throw new IllegalArgumentException("textures[" + index + "] batch output dimensions exceed the 16,777,216 total pixel limit");

        BufferedImage output = source;
        if (outputWidth != source.getWidth() || outputHeight != source.getHeight())
            output = ImageUtils.toBufferedImage(ImageUtils.resize(source, outputWidth, outputHeight));

        boolean animated = definition.animated != null && definition.animated;
        Integer frameTime = definition.frameTime;
        List<Integer> frames = definition.frames;
        Boolean interpolate = definition.interpolate;
        if (!animated && (frameTime != null || frames != null || interpolate != null))
            throw new IllegalArgumentException("textures[" + index + "] frameTime, frames, and interpolate are valid only when animated=true");
        int frameCount = 1;
        if (animated) {
            if (frameTime == null)
                frameTime = 1;
            if (frameTime < 1 || frameTime > 10000)
                throw new IllegalArgumentException("textures[" + index + "].frameTime must be between 1 and 10000");
            if (outputHeight % outputWidth != 0)
                throw new IllegalArgumentException("textures[" + index + "] animated textures must use a vertical strip whose height is an exact multiple of its width");
            frameCount = outputHeight / outputWidth;
            if (frameCount < 2)
                throw new IllegalArgumentException("textures[" + index + "] animated textures must contain at least two frames");
            if (frames != null)
                frames = validateFrames(frames, frameCount, index);
        }

        byte[] pngBytes = encodePng(output, index);
        String mcmetaJson = animated ? animationJson(frameTime, frames, interpolate) : null;
        File textureRoot = workspace.getFolderManager().getTexturesFolder(type);
        boolean parentExisted = textureFile.getParentFile().isDirectory();
        return new PreparedTexture(name, type, textureFile, mcmetaFile, textureRoot, parentExisted, pngBytes,
                mcmetaJson, outputWidth, outputHeight, animated, frameCount, frameTime == null ? 1 : frameTime,
                frames, interpolate);
    }

    private static String validateTextureName(@Nullable String rawName, int index) {
        if (rawName == null || rawName.isBlank())
            throw new IllegalArgumentException("textures[" + index + "].name must not be empty");
        String name = rawName.trim();
        if (name.endsWith(".png"))
            name = name.substring(0, name.length() - 4);
        if (name.isEmpty() || name.length() > 128 || !name.matches("[a-z0-9][a-z0-9_./-]*"))
            throw new IllegalArgumentException("textures[" + index + "].name must be a lowercase texture resource path");
        if (name.endsWith("/"))
            throw new IllegalArgumentException("textures[" + index + "].name must not contain empty, '.' or '..' path segments");
        for (String segment : name.split("/")) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment))
                throw new IllegalArgumentException("textures[" + index + "].name must not contain empty, '.' or '..' path segments");
        }
        return name;
    }

    private static TextureType validateTextureType(Workspace workspace, @Nullable String rawType, int index) {
        if (rawType == null || rawType.isBlank())
            throw new IllegalArgumentException("textures[" + index + "].type must not be empty");
        TextureType type = null;
        for (TextureType candidate : TextureType.values()) {
            if (candidate.name().equalsIgnoreCase(rawType.trim()))
                type = candidate;
        }
        if (type == null)
            throw new IllegalArgumentException("textures[" + index + "].type must be block, item, entity, effect, particle, screen, or other");
        if (type == TextureType.ARMOR)
            throw new IllegalArgumentException("textures[" + index + "].type armor is unsupported here because canonical armor textures use separate layer files; use the built-in armor texture tool");
        if (!type.isSupported(workspace) || workspace.getFolderManager().getTexturesFolder(type) == null)
            throw new IllegalArgumentException("textures[" + index + "].type " + type.toString().toLowerCase(Locale.ROOT)
                    + " is not supported by the active generator");
        return type;
    }

    private static byte[] loadPngInput(CreateTextureSetTool.TextureDefinition definition, int index) throws IOException {
        boolean hasSourcePath = definition.sourcePath != null;
        boolean hasBase64 = definition.pngBase64 != null;
        if (hasSourcePath == hasBase64)
            throw new IllegalArgumentException("textures[" + index + "] requires exactly one of sourcePath or pngBase64");
        byte[] bytes;
        if (hasSourcePath) {
            if (definition.sourcePath.isBlank())
                throw new IllegalArgumentException("textures[" + index + "].sourcePath must not be empty");
            File source = new File(definition.sourcePath);
            if (!source.isFile())
                throw new IllegalArgumentException("textures[" + index + "].sourcePath file not found: " + definition.sourcePath);
            if (source.length() > MAX_SOURCE_BYTES)
                throw new IllegalArgumentException("textures[" + index + "].sourcePath PNG exceeds the 16 MiB input limit");
            bytes = Files.readAllBytes(source.toPath());
            if (bytes.length > MAX_SOURCE_BYTES)
                throw new IllegalArgumentException("textures[" + index + "].sourcePath PNG exceeds the 16 MiB input limit");
        } else {
            if (definition.pngBase64.isBlank())
                throw new IllegalArgumentException("textures[" + index + "].pngBase64 must not be empty");
            String base64 = definition.pngBase64.trim();
            if (base64.startsWith("data:")) {
                int comma = base64.indexOf(',');
                if (comma < 0)
                    throw new IllegalArgumentException("textures[" + index + "].pngBase64 data URI is malformed");
                base64 = base64.substring(comma + 1);
            }
            try {
                bytes = Base64.getMimeDecoder().decode(base64);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("textures[" + index + "].pngBase64 is not valid base64", e);
            }
            if (bytes.length > MAX_SOURCE_BYTES)
                throw new IllegalArgumentException("textures[" + index + "].pngBase64 PNG exceeds the 16 MiB input limit");
        }
        if (bytes.length < PNG_SIGNATURE.length)
            throw new IllegalArgumentException("textures[" + index + "] input is not a PNG image");
        for (int i = 0; i < PNG_SIGNATURE.length; i++) {
            if (bytes[i] != PNG_SIGNATURE[i])
                throw new IllegalArgumentException("textures[" + index + "] input is not a PNG image");
        }
        return bytes;
    }

    private static BufferedImage decodePng(byte[] pngInput, int index) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(pngInput))) {
            if (input == null)
                throw new IllegalArgumentException("textures[" + index + "] PNG data could not be decoded");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext())
                throw new IllegalArgumentException("textures[" + index + "] PNG data could not be decoded");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                validateDimensions(width, height, "textures[" + index + "] source");
                BufferedImage image = reader.read(0);
                if (image == null)
                    throw new IllegalArgumentException("textures[" + index + "] PNG data could not be decoded");
                validateDimensions(image.getWidth(), image.getHeight(), "textures[" + index + "] source");
                return image;
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("textures[" + index + "] PNG data could not be decoded", e);
        }
    }

    private static void validateDimensions(int width, int height, String field) {
        if (width < 1 || height < 1 || width > MAX_DIMENSION || height > MAX_DIMENSION)
            throw new IllegalArgumentException(field + " dimensions must be between 1 and " + MAX_DIMENSION + " pixels");
        if ((long) width * height > MAX_PIXELS)
            throw new IllegalArgumentException(field + " dimensions exceed the 16,777,216 pixel limit");
    }

    private static List<Integer> validateFrames(List<Integer> frames, int frameCount, int index) {
        if (frames.isEmpty())
            throw new IllegalArgumentException("textures[" + index + "].frames must not be empty when provided");
        if (frames.size() > 256)
            throw new IllegalArgumentException("textures[" + index + "].frames must not contain more than 256 entries");
        List<Integer> copy = new ArrayList<>();
        for (int i = 0; i < frames.size(); i++) {
            Integer frame = frames.get(i);
            if (frame == null || frame < 0 || frame >= frameCount)
                throw new IllegalArgumentException("textures[" + index + "].frames[" + i + "] must be between 0 and "
                        + (frameCount - 1));
            copy.add(frame);
        }
        return List.copyOf(copy);
    }

    private static byte[] encodePng(BufferedImage image, int index) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", bytes))
            throw new IOException("textures[" + index + "] could not be encoded as PNG");
        return bytes.toByteArray();
    }

    private static String animationJson(int frameTime, @Nullable List<Integer> frames, @Nullable Boolean interpolate) {
        StringBuilder json = new StringBuilder("{\n  \"animation\": {\n    \"frametime\": ").append(frameTime);
        if (interpolate != null)
            json.append(",\n    \"interpolate\": ").append(interpolate);
        if (frames != null) {
            json.append(",\n    \"frames\": [");
            for (int i = 0; i < frames.size(); i++) {
                if (i > 0)
                    json.append(", ");
                json.append(frames.get(i));
            }
            json.append(']');
        }
        return json.append("\n  }\n}\n").toString();
    }

    private static void writeNewFile(File file, byte[] contents, List<File> createdFiles) throws IOException {
        Files.createFile(file.toPath());
        createdFiles.add(file);
        Files.write(file.toPath(), contents, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
    }

    private static void rollbackCreatedTextures(List<PreparedTexture> preparedTextures, List<File> createdFiles,
            Exception failure) {
        for (int i = createdFiles.size() - 1; i >= 0; i--) {
            try {
                Files.deleteIfExists(createdFiles.get(i).toPath());
            } catch (IOException rollbackFailure) {
                failure.addSuppressed(rollbackFailure);
            }
        }
        for (PreparedTexture prepared : preparedTextures) {
            if (!prepared.parentExisted())
                removeEmptyDirectoriesUpTo(prepared.textureFile().getParentFile().toPath(),
                        prepared.textureRoot().toPath(), failure);
        }
    }

    private static void removeEmptyDirectoriesUpTo(Path directory, Path stopAt, Exception failure) {
        Path current = directory;
        while (current != null && !current.equals(stopAt) && current.startsWith(stopAt)) {
            try {
                Files.deleteIfExists(current);
            } catch (DirectoryNotEmptyException e) {
                return;
            } catch (IOException rollbackFailure) {
                failure.addSuppressed(rollbackFailure);
                return;
            }
            current = current.getParent();
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte value : digest)
                hex.append(String.format("%02x", value));
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    private static final class BatchState {
        private final Set<String> targets = new HashSet<>();
        private long outputPixels;
    }

    private record PreparedTexture(String name, TextureType type, File textureFile, File mcmetaFile, File textureRoot,
            boolean parentExisted, byte[] pngBytes, @Nullable String mcmetaJson, int width, int height,
            boolean animated, int frameCount, int frameTime, @Nullable List<Integer> frames,
            @Nullable Boolean interpolate) {
    }
}
