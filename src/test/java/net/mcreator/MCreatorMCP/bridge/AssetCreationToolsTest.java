package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.util.image.ImageUtils;
import net.mcreator.util.image.TiledImageUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import javax.swing.ImageIcon;
import java.awt.image.BufferedImage;
import java.lang.reflect.Method;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class AssetCreationToolsTest {

    @Test
    void createParticleEffectExposesTypedNonDestructiveMetadata() {
        CreateParticleEffectTool tool = new CreateParticleEffectTool(() -> null);

        assertEquals("mcpext_create_particle_effect", tool.getName());
        assertTrue(tool.getDescription().contains("canonical schema-driven element pipeline"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void createSoundEventExposesTypedNonDestructiveMetadata() {
        CreateSoundEventTool tool = new CreateSoundEventTool(() -> null);

        assertEquals("mcpext_create_sound_event", tool.getName());
        assertTrue(tool.getDescription().contains("canonical SoundElement behavior"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void soundResourceNameValidationMatchesUpstreamShape() {
        assertDoesNotThrow(() -> BridgeAssetCreation.validateSoundResourceName("bridge_tone"));
        assertDoesNotThrow(() -> BridgeAssetCreation.validateSoundResourceName("ambient/bridge-tone.v2"));

        assertThrows(IllegalArgumentException.class,
                () -> BridgeAssetCreation.validateSoundResourceName("Bridge Tone"));
        assertThrows(IllegalArgumentException.class,
                () -> BridgeAssetCreation.validateSoundResourceName("1bridge"));
        assertThrows(IllegalArgumentException.class,
                () -> BridgeAssetCreation.validateSoundResourceName("_bridge"));
        assertThrows(IllegalArgumentException.class,
                () -> BridgeAssetCreation.validateSoundResourceName("bridge tone"));
        assertThrows(IllegalArgumentException.class,
                () -> BridgeAssetCreation.validateSoundResourceName("a".repeat(65)));
    }

    @Test
    void createProjectileExposesTypedNonDestructiveMetadata() throws Exception {
        CreateProjectileTool tool = new CreateProjectileTool(() -> null);

        assertEquals("mcpext_create_projectile", tool.getName());
        assertTrue(tool.getDescription().contains("canonical schema-driven element pipeline"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertNotNull(CreateProjectileTool.Args.class.getField("elementName"));
        assertNotNull(CreateProjectileTool.Args.class.getField("projectileItem"));
        assertNotNull(CreateProjectileTool.Args.class.getField("entityModel"));
        assertNotNull(CreateProjectileTool.Args.class.getField("customModelTexture"));
        assertNotNull(CreateProjectileTool.Args.class.getField("onFlyingTick"));
    }

    @Test
    void createTextureSetExposesTypedNonDestructiveMetadata() {
        CreateTextureSetTool tool = new CreateTextureSetTool(() -> null);

        assertEquals("mcpext_create_texture_set", tool.getName());
        assertTrue(tool.getDescription().contains("canonical texture folders"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void textureNameValidationRejectsTraversalAndAcceptsPngSuffix() throws Exception {
        Method validateName = BridgeTextureSet.class.getDeclaredMethod("validateTextureName", String.class, int.class);
        validateName.setAccessible(true);

        assertEquals("test_texture", validateName.invoke(null, "test_texture.png", 0));
        assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> validateName.invoke(null, "../outside", 0));
        assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> validateName.invoke(null, "nested/texture", 0));
        assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> validateName.invoke(null, "nested/", 0));
        assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> validateName.invoke(null, "Uppercase", 0));
    }


    @Test
    void textureRollbackDoesNotDeletePreExistingFiles() throws Exception {
        java.nio.file.Path textureRoot = tempDir.resolve("textures");
        java.nio.file.Files.createDirectories(textureRoot);
        java.nio.file.Path conflictingFile = textureRoot.resolve("block");
        java.nio.file.Files.writeString(conflictingFile, "pre-existing");

        Method cleanup = BridgeTextureSet.class.getDeclaredMethod("removeEmptyDirectoriesUpTo", java.nio.file.Path.class,
                java.nio.file.Path.class, Exception.class);
        cleanup.setAccessible(true);
        cleanup.invoke(null, conflictingFile, textureRoot, new Exception("probe"));

        assertTrue(java.nio.file.Files.isRegularFile(conflictingFile));
        assertEquals("pre-existing", java.nio.file.Files.readString(conflictingFile));
    }

    @Test
    void animationMetadataUsesCanonicalVanillaShape() throws Exception {
        Method animationJson = BridgeTextureSet.class.getDeclaredMethod("animationJson", int.class,
                java.util.List.class, Boolean.class);
        animationJson.setAccessible(true);

        String json = (String) animationJson.invoke(null, 3, java.util.List.of(0, 2, 1), true);
        assertTrue(json.contains("\"frametime\": 3"));
        assertTrue(json.contains("\"interpolate\": true"));
        assertTrue(json.contains("\"frames\": [0, 2, 1]"));
    }

    @Test
    void animationFrameValidationRejectsMissingFrames() throws Exception {
        Method validateFrames = BridgeTextureSet.class.getDeclaredMethod("validateFrames", java.util.List.class,
                int.class, int.class);
        validateFrames.setAccessible(true);

        assertEquals(java.util.List.of(0, 1), validateFrames.invoke(null, java.util.List.of(0, 1), 2, 0));
        assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> validateFrames.invoke(null, java.util.List.of(0, 2), 2, 0));
        assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> validateFrames.invoke(null, java.util.List.of(), 2, 0));
    }


    @Test
    void processTextureExposesTypedDestructiveMetadata() throws Exception {
        ProcessTextureTool tool = new ProcessTextureTool(() -> null);

        assertEquals("mcpext_process_texture", tool.getName());
        assertTrue(tool.getDescription().contains("canonical texture folders"));
        assertTrue(tool.getDescription().contains("restores the original texture"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
        assertNotNull(ProcessTextureTool.Args.class.getField("textureName"));
        assertNotNull(ProcessTextureTool.Args.class.getField("textureType"));
        assertNotNull(ProcessTextureTool.Args.class.getField("operations"));
    }

    @Test
    void generateMcmetaExposesTypedDestructiveMetadata() throws Exception {
        GenerateMcmetaTool tool = new GenerateMcmetaTool(() -> null);

        assertEquals("mcpext_generate_mcmeta", tool.getName());
        assertTrue(tool.getDescription().contains("canonical .png.mcmeta"));
        assertTrue(tool.getDescription().contains("restores the prior metadata"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
        assertNotNull(GenerateMcmetaTool.Args.class.getField("textureName"));
        assertNotNull(GenerateMcmetaTool.Args.class.getField("textureType"));
        assertNotNull(GenerateMcmetaTool.Args.class.getField("frameTime"));
        assertNotNull(GenerateMcmetaTool.Args.class.getField("frames"));
    }

    @Test
    void textureProcessingColorValidationIsStrict() throws Exception {
        Method parseColor = BridgeTextureProcessing.class.getDeclaredMethod("parseColor", String.class);
        parseColor.setAccessible(true);

        assertEquals(0x112233, ((java.awt.Color) parseColor.invoke(null, "#112233")).getRGB() & 0xffffff);
        assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> parseColor.invoke(null, "not-a-color"));
        assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> parseColor.invoke(null, "#12345"));
    }

    @Test
    void generatedMcmetaUsesCanonicalVanillaShape() throws Exception {
        Method prepareAnimation = BridgeTextureProcessing.class.getDeclaredMethod("prepareAnimation", int.class,
                int.class, GenerateMcmetaTool.Args.class);
        prepareAnimation.setAccessible(true);
        GenerateMcmetaTool.Args args = new GenerateMcmetaTool.Args();
        args.frameTime = 3;
        args.interpolate = true;
        args.width = 16;
        args.height = 32;
        args.frames = java.util.List.of(0, 1, 0);
        Object plan = prepareAnimation.invoke(null, 16, 64, args);
        Method animationJson = BridgeTextureProcessing.class.getDeclaredMethod("animationJson", plan.getClass());
        animationJson.setAccessible(true);

        String json = (String) animationJson.invoke(null, plan);
        assertTrue(json.contains("\"frametime\": 3"));
        assertTrue(json.contains("\"interpolate\": true"));
        assertTrue(json.contains("\"width\": 16"));
        assertTrue(json.contains("\"height\": 32"));
        assertTrue(json.contains("\"frames\": [0, 1, 0]"));
    }

    @TempDir
    Path tempDir;

    @Test
    void particleTileComparisonUsesMcreatorImagePipeline() throws Exception {
        BufferedImage sourceImage = new BufferedImage(8, 16, BufferedImage.TYPE_BYTE_GRAY);
        for (int y = 0; y < sourceImage.getHeight(); y++) {
            for (int x = 0; x < sourceImage.getWidth(); x++)
                sourceImage.getRaster().setSample(x, y, 0, 37 + ((x + y * 8) % 173));
        }
        java.io.File source = tempDir.resolve("gray_particle.png").toFile();
        ImageIO.write(sourceImage, "png", source);

        ImageIcon original = new ImageIcon(source.getAbsolutePath());
        TiledImageUtils tiledImage = new TiledImageUtils(ImageUtils.toBufferedImage(original.getImage()), 8, 8);
        java.io.File generatedTile = tempDir.resolve("gray_particle_2.png").toFile();
        ImageIO.write(ImageUtils.toBufferedImage(tiledImage.getIcon(1, 2).getImage()), "png", generatedTile);

        Method equivalent = BridgeAssetCreation.class.getDeclaredMethod("isGeneratedOutputEquivalent", java.io.File.class,
                java.io.File.class, int.class);
        equivalent.setAccessible(true);
        assertTrue((Boolean) equivalent.invoke(null, generatedTile, source, 2));

        BufferedImage differentTile = ImageUtils.toBufferedImage(tiledImage.getIcon(1, 2).getImage());
        differentTile.setRGB(0, 0, differentTile.getRGB(0, 0) ^ 0x000000ff);
        java.io.File differentOutput = tempDir.resolve("different_particle_2.png").toFile();
        ImageIO.write(differentTile, "png", differentOutput);
        assertFalse((Boolean) equivalent.invoke(null, differentOutput, source, 2));
    }

}
