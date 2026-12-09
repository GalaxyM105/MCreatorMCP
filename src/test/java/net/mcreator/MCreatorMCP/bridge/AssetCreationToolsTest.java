package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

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
}
