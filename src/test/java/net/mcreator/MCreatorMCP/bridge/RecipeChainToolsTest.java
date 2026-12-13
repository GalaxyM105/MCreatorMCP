package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RecipeChainToolsTest {

    @Test
    void createRecipeChainExposesTypedNonDestructiveMetadata() {
        CreateRecipeChainTool tool = new CreateRecipeChainTool(() -> null);

        assertEquals("mcpext_create_recipe_chain", tool.getName());
        assertTrue(tool.getDescription().contains("canonical schema-driven validation/generation pipeline"));
        assertTrue(tool.getDescription().contains("rolls back all created recipe elements"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void recipeTypeNormalizationAcceptsAliasesAndRejectsUnknownTypes() {
        assertEquals("Crafting", BridgeRecipeChain.normalizeRecipeType("crafting"));
        assertEquals("Smelting", BridgeRecipeChain.normalizeRecipeType("Furnace"));
        assertEquals("Stone cutting", BridgeRecipeChain.normalizeRecipeType("stone_cutting"));
        assertEquals("Campfire cooking", BridgeRecipeChain.normalizeRecipeType("campfire"));
        assertEquals("Smithing", BridgeRecipeChain.normalizeRecipeType("Smithing"));
        assertEquals("Brewing", BridgeRecipeChain.normalizeRecipeType("brewing"));

        assertThrows(IllegalArgumentException.class, () -> BridgeRecipeChain.normalizeRecipeType("crafting_shapeless"));
        assertThrows(IllegalArgumentException.class, () -> BridgeRecipeChain.normalizeRecipeType("unknown"));
        assertThrows(IllegalArgumentException.class, () -> BridgeRecipeChain.normalizeRecipeType(" "));
    }
}
