package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BridgeElementLifecycleTest {

    @Test
    void localizationTokenReplacementUsesLastRegistryOccurrence() {
        assertEquals("item.minecraft.splash_potion.effect.potion",
                BridgeElementLifecycle.replaceLastOccurrence(
                        "item.minecraft.splash_potion.effect.splash_potion", "splash_potion", "potion"));
        assertEquals("item.testmod.renamed_stone.description_0",
                BridgeElementLifecycle.replaceLastOccurrence(
                        "item.testmod.splash_stone.description_0", "splash_stone", "renamed_stone"));
    }
}
