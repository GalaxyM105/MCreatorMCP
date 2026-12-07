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


    @Test
    void resourceLocationReplacementRetargetsExactAndGeneratedPathReferences() {
        String input = "name=compat20263:stone sequence=compat20263:blocks/stone model=compat20263:item/stone "
                + "vanilla=minecraft:stone longer=compat20263:stone_bricks nested=compat20263:block/stone_slab";
        String expected = "name=compat20263:dirt sequence=compat20263:blocks/dirt model=compat20263:item/dirt "
                + "vanilla=minecraft:stone longer=compat20263:stone_bricks nested=compat20263:block/stone_slab";
        assertEquals(expected,
                BridgeElementLifecycle.replaceResourceLocations(input, "compat20263", "stone", "dirt"));
    }
}
