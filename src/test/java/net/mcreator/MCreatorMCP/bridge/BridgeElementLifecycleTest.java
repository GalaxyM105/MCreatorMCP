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
    void resourceLocationMappingsComeFromTargetGeneratedOutput() {
        String duplicateGenerated = "name=compat20263:dirt sequence=compat20263:blocks/dirt "
                + "model=compat20263:item/dirt portal=compat20263:dirt_portal texture=compat20263:block/stone";
        var replacements = BridgeElementLifecycle.inferResourceLocationReplacements(
                duplicateGenerated, "compat20263", "stone", "dirt");

        String input = "name=compat20263:stone sequence=compat20263:blocks/stone model=compat20263:item/stone "
                + "portal=compat20263:stone_portal texture=compat20263:block/stone longer=compat20263:stone_bricks";
        String expected = "name=compat20263:dirt sequence=compat20263:blocks/dirt model=compat20263:item/dirt "
                + "portal=compat20263:dirt_portal texture=compat20263:block/stone longer=compat20263:stone_bricks";
        assertEquals(expected, BridgeElementLifecycle.replaceResourceLocationLiterals(input, replacements));
    }


    @Test
    void qualifiedRegistryConstantsRetargetWithoutTouchingVanillaConstants() {
        String input = "event.registerItem(extension, Compat20263ModItems.STONE.get()); "
                + "boolean vanilla = state.is(Blocks.STONE); "
                + "import static-compat20263:";
        assertEquals("event.registerItem(extension, Compat20263ModItems.DIRT.get()); "
                        + "boolean vanilla = state.is(Blocks.STONE); "
                        + "import static-compat20263:",
                BridgeElementLifecycle.replaceQualifiedRegistryConstants(input, "Compat20263Mod", "STONE", "DIRT"));
    }
}
