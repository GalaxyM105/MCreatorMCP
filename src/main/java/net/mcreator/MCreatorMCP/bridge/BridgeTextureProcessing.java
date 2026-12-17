package net.mcreator.MCreatorMCP.bridge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.mcreator.generator.GeneratorFlavor;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.util.image.ImageUtils;
import net.mcreator.workspace.Workspace;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Canonical in-place texture processing and animation-metadata generation.
 */
final class BridgeTextureProcessing {

    private static final int MAX_DIMENSION = 4096;
    private static final long MAX_PIXELS = 16_777_216;
    private static final long MAX_SOURCE_BYTES = 16L * 1024 * 1024;
    private static final long MAX_MCMETA_BYTES = 64 * 1024;
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private BridgeTextureProcessing() {
    }

    static Map<String, Object> processTexture(MCreator mcreator, ProcessTextureTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        TextureAsset asset = loadTextureAsset(mcreator.getWorkspace(), input.textureName, input.textureType);
        ProcessedImage processed = applyOperations(asset.image(), input.operations);
        if (asset.mcmetaRelevant())
            validateExistingMcmeta(asset.mcmetaBytes(), processed.width(), processed.height());
        byte[] outputBytes = encodePng(processed.image());

        boolean changed = !Arrays.equals(asset.pngBytes(), outputBytes);
        boolean written = false;
        try {
            if (changed)
                written = replaceFileAndVerify(asset.textureFile(), asset.pngBytes(), outputBytes);
            BridgeWorkspaceMaintenance.runOnEdt(mcreator::reloadWorkspaceTabContents);
        } catch (Exception e) {
            if (written)
                restoreFile(asset.textureFile(), asset.pngBytes(), e);
            throw e;
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("processed", true);
        result.put("changed", changed);
        result.put("atomicRollback", true);
        result.put("textureName", asset.name());
        result.put("textureType", asset.type().getID());
        result.put("textureFile", asset.textureFile().getAbsolutePath());
        result.put("originalWidth", asset.width());
        result.put("originalHeight", asset.height());
        result.put("width", processed.width());
        result.put("height", processed.height());
        result.put("operations", processed.operations());
        result.put("mcmetaPreserved", asset.mcmetaBytes() != null);
        result.put("sha256", sha256(outputBytes));
        return result;
    }

    static Map<String, Object> generateMcmeta(MCreator mcreator, GenerateMcmetaTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        TextureAsset asset = loadTextureAsset(mcreator.getWorkspace(), input.textureName, input.textureType);
        if (!asset.mcmetaRelevant())
            throw new IllegalArgumentException(".png.mcmeta animation metadata is not supported by the active addon generator");
        AnimationPlan plan = prepareAnimation(asset.width(), asset.height(), input);
        byte[] outputBytes = animationJson(plan).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        boolean existed = asset.mcmetaBytes() != null;
        boolean changed = !existed || !Arrays.equals(asset.mcmetaBytes(), outputBytes);

        boolean written = false;
        try {
            if (changed)
                written = replaceFileAndVerify(asset.mcmetaFile(), asset.mcmetaBytes(), outputBytes);
            BridgeWorkspaceMaintenance.runOnEdt(mcreator::reloadWorkspaceTabContents);
        } catch (Exception e) {
            if (written)
                restoreFile(asset.mcmetaFile(), asset.mcmetaBytes(), e);
            throw e;
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("generated", true);
        result.put("created", !existed);
        result.put("updated", existed);
        result.put("changed", changed);
        result.put("atomicRollback", true);
        result.put("textureName", asset.name());
        result.put("textureType", asset.type().getID());
        result.put("textureFile", asset.textureFile().getAbsolutePath());
        result.put("mcmetaFile", asset.mcmetaFile().getAbsolutePath());
        result.put("textureWidth", asset.width());
        result.put("textureHeight", asset.height());
        result.put("frameWidth", plan.frameWidth());
        result.put("frameHeight", plan.frameHeight());
        result.put("frameCount", plan.frameCount());
        result.put("frameTime", plan.frameTime());
        if (plan.frames() != null)
            result.put("frames", plan.frames());
        if (input.interpolate != null)
            result.put("interpolate", input.interpolate);
        result.put("sha256", sha256(outputBytes));
        return result;
    }

    private static TextureAsset loadTextureAsset(Workspace workspace, String rawName, String rawType) throws IOException {
        if (workspace == null)
            throw new IllegalStateException("No workspace is currently open");
        String name = validateTextureName(rawName);
        TextureType type = validateTextureType(workspace, rawType);
        File textureFile = workspace.getFolderManager().getTextureFile(name, type);
        if (!workspace.getFolderManager().isFileInWorkspace(textureFile))
            throw new IllegalArgumentException("texture file is outside the workspace");
        if (!textureFile.isFile())
            throw new IllegalArgumentException("Texture not found: " + textureFile.getAbsolutePath());
        if (!textureFile.canRead())
            throw new IllegalArgumentException("Texture is not readable: " + textureFile.getAbsolutePath());
        if (!Files.isWritable(textureFile.toPath()))
            throw new IllegalArgumentException("Texture is not writable: " + textureFile.getAbsolutePath());
        if (textureFile.length() > MAX_SOURCE_BYTES)
            throw new IllegalArgumentException("Texture PNG exceeds the 16 MiB input limit");
        byte[] pngBytes = Files.readAllBytes(textureFile.toPath());
        if (pngBytes.length > MAX_SOURCE_BYTES)
            throw new IllegalArgumentException("Texture PNG exceeds the 16 MiB input limit");
        requirePngSignature(pngBytes);
        validateEmbeddedPngDimensions(pngBytes);
        BufferedImage image = decodePng(pngBytes);
        validateDimensions(image.getWidth(), image.getHeight(), "source texture");

        File mcmetaFile = new File(textureFile.getParentFile(), textureFile.getName() + ".mcmeta");
        byte[] mcmetaBytes = null;
        if (mcmetaFile.exists()) {
            if (!mcmetaFile.isFile())
                throw new IllegalArgumentException("Animation metadata path is not a regular file: " + mcmetaFile.getAbsolutePath());
            if (!mcmetaFile.canRead())
                throw new IllegalArgumentException("Animation metadata is not readable: " + mcmetaFile.getAbsolutePath());
            if (!Files.isWritable(mcmetaFile.toPath()))
                throw new IllegalArgumentException("Animation metadata is not writable: " + mcmetaFile.getAbsolutePath());
            if (mcmetaFile.length() > MAX_MCMETA_BYTES)
                throw new IllegalArgumentException("Animation metadata exceeds the 64 KiB input limit");
            mcmetaBytes = Files.readAllBytes(mcmetaFile.toPath());
            if (mcmetaBytes.length > MAX_MCMETA_BYTES)
                throw new IllegalArgumentException("Animation metadata exceeds the 64 KiB input limit");
        } else if (!Files.isWritable(textureFile.getParentFile().toPath())) {
            throw new IllegalArgumentException("Texture folder is not writable: " + textureFile.getParentFile().getAbsolutePath());
        }
        boolean mcmetaRelevant = workspace.getGeneratorConfiguration().getGeneratorFlavor() != GeneratorFlavor.ADDON;
        return new TextureAsset(name, type, textureFile, mcmetaFile, pngBytes, mcmetaBytes, image,
                image.getWidth(), image.getHeight(), mcmetaRelevant);
    }

    private static String validateTextureName(@Nullable String rawName) {
        if (rawName == null || rawName.isBlank())
            throw new IllegalArgumentException("textureName must not be empty");
        String name = rawName.trim();
        if (name.endsWith(".png"))
            name = name.substring(0, name.length() - 4);
        if (name.isEmpty() || name.length() > 128 || !name.matches("[a-z0-9][a-z0-9_.-]*"))
            throw new IllegalArgumentException("textureName must be a lowercase flat texture resource name");
        return name;
    }

    private static TextureType validateTextureType(Workspace workspace, @Nullable String rawType) {
        if (rawType == null || rawType.isBlank())
            throw new IllegalArgumentException("textureType must not be empty");
        TextureType type = null;
        for (TextureType candidate : TextureType.values()) {
            if (candidate.name().equalsIgnoreCase(rawType.trim()))
                type = candidate;
        }
        if (type == null)
            throw new IllegalArgumentException("textureType must be block, item, entity, effect, particle, screen, or other");
        if (type == TextureType.ARMOR)
            throw new IllegalArgumentException("textureType armor is unsupported because canonical armor textures use separate layer files");
        if (!type.isSupported(workspace) || workspace.getFolderManager().getTexturesFolder(type) == null)
            throw new IllegalArgumentException("textureType " + type.getID() + " is not supported by the active generator");
        return type;
    }

    private static ProcessedImage applyOperations(BufferedImage source, @Nullable ProcessTextureTool.Operations operations) {
        if (operations == null)
            throw new IllegalArgumentException("operations must not be null");
        BufferedImage image = source;
        List<String> applied = new ArrayList<>();

        if (operations.resize != null) {
            int width = operations.resize.width == null ? image.getWidth() : operations.resize.width;
            int height = operations.resize.height == null ? image.getHeight() : operations.resize.height;
            if (operations.resize.width == null && operations.resize.height == null)
                throw new IllegalArgumentException("operations.resize requires at least one of width or height");
            validateDimensions(width, height, "operations.resize output");
            if (width != image.getWidth() || height != image.getHeight())
                image = ImageUtils.toBufferedImage(ImageUtils.resize(image, width, height));
            applied.add("resize");
        }

        if (operations.pad != null) {
            int top = valueOrZero(operations.pad.top, "operations.pad.top");
            int bottom = valueOrZero(operations.pad.bottom, "operations.pad.bottom");
            int left = valueOrZero(operations.pad.left, "operations.pad.left");
            int right = valueOrZero(operations.pad.right, "operations.pad.right");
            if (top == 0 && bottom == 0 && left == 0 && right == 0)
                throw new IllegalArgumentException("operations.pad requires at least one positive side");
            int width = image.getWidth() + left + right;
            int height = image.getHeight() + top + bottom;
            validateDimensions(width, height, "operations.pad output");
            BufferedImage padded = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = padded.createGraphics();
            try {
                graphics.setColor(new Color(0, 0, 0, 0));
                graphics.fillRect(0, 0, width, height);
                graphics.drawImage(image, left, top, null);
            } finally {
                graphics.dispose();
            }
            image = padded;
            applied.add("pad");
        }

        if (operations.recolor != null) {
            Color tint = parseColor(operations.recolor.color == null ? "#FFFFFF" : operations.recolor.color);
            double opacity = operations.recolor.opacity == null ? 0.5 : operations.recolor.opacity;
            if (!Double.isFinite(opacity) || opacity < 0.0 || opacity > 1.0)
                throw new IllegalArgumentException("operations.recolor.opacity must be finite and between 0 and 1");
            BufferedImage tinted = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = tinted.createGraphics();
            try {
                graphics.drawImage(image, 0, 0, null);
                graphics.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) opacity));
                graphics.setColor(tint);
                graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            } finally {
                graphics.dispose();
            }
            image = tinted;
            applied.add("recolor");
        }

        if (operations.rotate != null) {
            double degrees = operations.rotate;
            if (!Double.isFinite(degrees) || degrees < -360.0 || degrees > 360.0)
                throw new IllegalArgumentException("operations.rotate must be finite and between -360 and 360 degrees");
            int width = image.getWidth();
            int height = image.getHeight();
            BufferedImage rotated = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = rotated.createGraphics();
            try {
                graphics.setColor(new Color(0, 0, 0, 0));
                graphics.fillRect(0, 0, width, height);
                AffineTransform transform = new AffineTransform();
                transform.rotate(Math.toRadians(degrees), width / 2.0, height / 2.0);
                graphics.drawImage(image, transform, null);
            } finally {
                graphics.dispose();
            }
            image = rotated;
            applied.add("rotate");
        }

        if (applied.isEmpty())
            throw new IllegalArgumentException("operations must include at least one of resize, pad, recolor, or rotate");
        validateDimensions(image.getWidth(), image.getHeight(), "processed texture");
        return new ProcessedImage(image, image.getWidth(), image.getHeight(), List.copyOf(applied));
    }

    private static int valueOrZero(@Nullable Integer value, String field) {
        int result = value == null ? 0 : value;
        if (result < 0 || result > MAX_DIMENSION)
            throw new IllegalArgumentException(field + " must be between 0 and " + MAX_DIMENSION);
        return result;
    }

    private static Color parseColor(String raw) {
        String color = raw == null ? "" : raw.trim();
        if (color.startsWith("#"))
            color = color.substring(1);
        try {
            if (color.length() == 6)
                return new Color(Integer.parseInt(color, 16));
            if (color.length() == 8)
                return new Color((int) Long.parseLong(color, 16), true);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("operations.recolor.color must use hexadecimal RGB digits", e);
        }
        throw new IllegalArgumentException("operations.recolor.color must use #RRGGBB or #AARRGGBB");
    }

    private static AnimationPlan prepareAnimation(int textureWidth, int textureHeight, GenerateMcmetaTool.Args input) {
        int frameTime = input.frameTime == null ? 1 : input.frameTime;
        if (frameTime < 1 || frameTime > 10000)
            throw new IllegalArgumentException("frameTime must be between 1 and 10000");
        int frameWidth = input.width == null ? textureWidth : input.width;
        int frameHeight = input.height == null ? textureWidth : input.height;
        if (frameWidth < 1 || frameWidth > MAX_DIMENSION || frameHeight < 1 || frameHeight > MAX_DIMENSION)
            throw new IllegalArgumentException("animation frame dimensions must be between 1 and " + MAX_DIMENSION + " pixels");
        if (frameWidth > textureWidth || textureWidth % frameWidth != 0)
            throw new IllegalArgumentException("texture width must be an exact multiple of the animation frame width");
        if (frameHeight > textureHeight || textureHeight % frameHeight != 0)
            throw new IllegalArgumentException("texture height must be an exact multiple of the animation frame height");
        int frameCount = textureHeight / frameHeight;
        if (frameCount < 2)
            throw new IllegalArgumentException("animated textures must contain at least two vertical frames");
        List<Integer> frames = input.frames == null ? null : validateFrames(input.frames, frameCount);
        return new AnimationPlan(frameTime, input.interpolate, frameWidth, frameHeight, frameCount, frames,
                input.width != null, input.height != null);
    }

    private static List<Integer> validateFrames(List<Integer> frames, int frameCount) {
        if (frames.isEmpty())
            throw new IllegalArgumentException("frames must not be empty when provided");
        if (frames.size() > 256)
            throw new IllegalArgumentException("frames must not contain more than 256 entries");
        List<Integer> copy = new ArrayList<>();
        for (int i = 0; i < frames.size(); i++) {
            Integer frame = frames.get(i);
            if (frame == null || frame < 0 || frame >= frameCount)
                throw new IllegalArgumentException("frames[" + i + "] must be between 0 and " + (frameCount - 1));
            copy.add(frame);
        }
        return List.copyOf(copy);
    }

    private static void validateExistingMcmeta(@Nullable byte[] mcmetaBytes, int textureWidth, int textureHeight) {
        if (mcmetaBytes == null)
            return;
        JsonNode root;
        try {
            root = MAPPER.readTree(mcmetaBytes);
        } catch (Exception e) {
            throw new IllegalArgumentException("Existing animation metadata is not valid JSON; repair it or replace it with mcpext_generate_mcmeta", e);
        }
        if (root == null || !root.isObject())
            throw new IllegalArgumentException("Existing animation metadata root must be a JSON object");
        JsonNode animation = root.get("animation");
        if (animation == null)
            return;
        if (!animation.isObject())
            throw new IllegalArgumentException("Existing animation metadata field 'animation' must be an object");

        int frameWidth = readPositiveInt(animation, "width", textureWidth);
        int frameHeight = readPositiveInt(animation, "height", textureWidth);
        readPositiveInt(animation, "frametime", 1);
        if (frameWidth > textureWidth || textureWidth % frameWidth != 0)
            throw new IllegalArgumentException("Processed texture width is incompatible with existing animation frame width");
        if (frameHeight > textureHeight || textureHeight % frameHeight != 0)
            throw new IllegalArgumentException("Processed texture height is incompatible with existing animation frame height");
        int frameCount = textureHeight / frameHeight;
        if (frameCount < 2)
            throw new IllegalArgumentException("Processed texture would leave fewer than two animation frames");
        JsonNode interpolate = animation.get("interpolate");
        if (interpolate != null && !interpolate.isBoolean())
            throw new IllegalArgumentException("Existing animation metadata field 'interpolate' must be boolean");
        JsonNode frames = animation.get("frames");
        if (frames != null) {
            if (!frames.isArray() || frames.isEmpty() || frames.size() > 256)
                throw new IllegalArgumentException("Existing animation metadata frames must be a non-empty array of at most 256 entries");
            for (int i = 0; i < frames.size(); i++) {
                JsonNode frame = frames.get(i);
                int index;
                if (frame.isIntegralNumber()) {
                    index = frame.intValue();
                } else if (frame.isObject() && frame.get("index") != null && frame.get("index").isIntegralNumber()) {
                    index = frame.get("index").intValue();
                    JsonNode time = frame.get("time");
                    if (time != null && (!time.isIntegralNumber() || time.intValue() < 1 || time.intValue() > 10000))
                        throw new IllegalArgumentException("Existing animation frame time at index " + i + " must be between 1 and 10000");
                } else {
                    throw new IllegalArgumentException("Existing animation frame at index " + i + " must be an integer or object with integer index");
                }
                if (index < 0 || index >= frameCount)
                    throw new IllegalArgumentException("Existing animation frame index " + index + " is outside the processed texture frame range");
            }
        }
    }

    private static int readPositiveInt(JsonNode object, String field, int defaultValue) {
        JsonNode value = object.get(field);
        if (value == null)
            return defaultValue;
        if (!value.isIntegralNumber() || value.intValue() < 1 || value.intValue() > 10000)
            throw new IllegalArgumentException("Existing animation metadata field '" + field + "' must be an integer between 1 and 10000");
        return value.intValue();
    }

    private static String animationJson(AnimationPlan plan) {
        StringBuilder json = new StringBuilder("{\n  \"animation\": {\n    \"frametime\": ").append(plan.frameTime());
        if (plan.interpolate() != null)
            json.append(",\n    \"interpolate\": ").append(plan.interpolate());
        if (plan.explicitWidth())
            json.append(",\n    \"width\": ").append(plan.frameWidth());
        if (plan.explicitHeight() || plan.explicitWidth())
            json.append(",\n    \"height\": ").append(plan.frameHeight());
        if (plan.frames() != null) {
            json.append(",\n    \"frames\": [");
            for (int i = 0; i < plan.frames().size(); i++) {
                if (i > 0)
                    json.append(", ");
                json.append(plan.frames().get(i));
            }
            json.append(']');
        }
        return json.append("\n  }\n}\n").toString();
    }

    private static void requirePngSignature(byte[] bytes) {
        if (bytes.length < PNG_SIGNATURE.length)
            throw new IllegalArgumentException("Texture input is not a PNG image");
        for (int i = 0; i < PNG_SIGNATURE.length; i++) {
            if (bytes[i] != PNG_SIGNATURE[i])
                throw new IllegalArgumentException("Texture input is not a PNG image");
        }
    }

    private static void validateEmbeddedPngDimensions(byte[] bytes) {
        if (bytes.length < 24 || bytes[12] != 'I' || bytes[13] != 'H' || bytes[14] != 'D' || bytes[15] != 'R')
            throw new IllegalArgumentException("Texture PNG data could not be decoded");
        long width = ((long) (bytes[16] & 0xff) << 24) | ((long) (bytes[17] & 0xff) << 16)
                | ((long) (bytes[18] & 0xff) << 8) | (bytes[19] & 0xff);
        long height = ((long) (bytes[20] & 0xff) << 24) | ((long) (bytes[21] & 0xff) << 16)
                | ((long) (bytes[22] & 0xff) << 8) | (bytes[23] & 0xff);
        if (width < 1 || height < 1 || width > MAX_DIMENSION || height > MAX_DIMENSION)
            throw new IllegalArgumentException("source texture dimensions must be between 1 and " + MAX_DIMENSION + " pixels");
        if (width * height > MAX_PIXELS)
            throw new IllegalArgumentException("source texture dimensions exceed the 16,777,216 pixel limit");
    }

    private static BufferedImage decodePng(byte[] pngInput) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(pngInput))) {
            if (input == null)
                throw new IllegalArgumentException("Texture PNG data could not be decoded");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext())
                throw new IllegalArgumentException("Texture PNG data could not be decoded");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                BufferedImage image = reader.read(0);
                if (image == null)
                    throw new IllegalArgumentException("Texture PNG data could not be decoded");
                return image;
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Texture PNG data could not be decoded", e);
        }
    }

    private static void validateDimensions(int width, int height, String field) {
        if (width < 1 || height < 1 || width > MAX_DIMENSION || height > MAX_DIMENSION)
            throw new IllegalArgumentException(field + " dimensions must be between 1 and " + MAX_DIMENSION + " pixels");
        if ((long) width * height > MAX_PIXELS)
            throw new IllegalArgumentException(field + " dimensions exceed the 16,777,216 pixel limit");
    }

    private static byte[] encodePng(BufferedImage image) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", bytes))
            throw new IOException("Processed texture could not be encoded as PNG");
        return bytes.toByteArray();
    }

    private static boolean replaceFileAndVerify(File file, @Nullable byte[] originalBytes, byte[] outputBytes) throws IOException {
        Path target = file.toPath();
        Path parent = target.getParent();
        if (!Files.isWritable(parent))
            throw new IllegalArgumentException("Output folder is not writable: " + parent);
        Path temporary = Files.createTempFile(parent, file.getName(), ".tmp");
        boolean moveAttempted = false;
        boolean moved = false;
        try {
            Files.write(temporary, outputBytes);
            moveAttempted = true;
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
            moved = true;
            if (!Arrays.equals(Files.readAllBytes(target), outputBytes))
                throw new IOException("Written file bytes did not verify: " + file.getAbsolutePath());
            return true;
        } catch (IOException | RuntimeException e) {
            try {
                if (!moved)
                    Files.deleteIfExists(temporary);
            } catch (IOException cleanupFailure) {
                e.addSuppressed(cleanupFailure);
            }
            if (moveAttempted)
                restoreFile(file, originalBytes, e);
            throw e;
        }
    }

    private static void restoreFile(File file, @Nullable byte[] originalBytes, Exception failure) {
        try {
            if (originalBytes == null) {
                Files.deleteIfExists(file.toPath());
            } else {
                Path target = file.toPath();
                Path temporary = Files.createTempFile(target.getParent(), file.getName(), ".restore");
                try {
                    Files.write(temporary, originalBytes);
                    try {
                        Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                    } catch (AtomicMoveNotSupportedException e) {
                        Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                } finally {
                    Files.deleteIfExists(temporary);
                }
            }
        } catch (IOException rollbackFailure) {
            failure.addSuppressed(rollbackFailure);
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

    private record TextureAsset(String name, TextureType type, File textureFile, File mcmetaFile, byte[] pngBytes,
            @Nullable byte[] mcmetaBytes, BufferedImage image, int width, int height, boolean mcmetaRelevant) {
    }

    private record ProcessedImage(BufferedImage image, int width, int height, List<String> operations) {
    }

    private record AnimationPlan(int frameTime, @Nullable Boolean interpolate, int frameWidth, int frameHeight,
            int frameCount, @Nullable List<Integer> frames, boolean explicitWidth, boolean explicitHeight) {
    }
}
