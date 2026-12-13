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
