package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateRecipeChainTool extends MCreatorMcpTool<CreateRecipeChainTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase prefix used for generated step element names, producing <prefix>Step1, <prefix>Step2, ... unless a step supplies elementName")
        public String recipeName;
        @SchemaDescription("Ordered recipe steps. Every step after the first must use the previous step's output in at least one input slot, so the chain forms a real processing sequence")
        public List<RecipeStep> recipes;
    }

    public static class RecipeStep {
        @SchemaDescription("Optional CamelCase mod-element name overriding the generated <prefix>StepN name")
        @Nullable public String elementName;
        @SchemaDescription("Canonical recipe type: Crafting, Smelting, Blasting, Smoking, Stone cutting, Campfire cooking, Smithing, or Brewing")
        public String recipeType;
        @SchemaDescription("Ordered input references. Cooking and stone cutting use exactly one; Smithing uses [base, addition]; Brewing uses [input, reagent]; shapeless Crafting uses one to nine ingredients. References may be datalist keys, vanilla minecraft: IDs, CUSTOM: item/block references, or TAG:namespace:path where the recipe type accepts tags. Brewing input/output also accept POTION:<potion>")
        @Nullable public List<String> inputs;
        @SchemaDescription("Nine row-major shaped crafting grid slots. Required for shaped Crafting and invalid for all other recipe types; null or empty strings are empty slots")
        @Nullable public List<String> craftingGrid;
        @SchemaDescription("Recipe output reference. Outputs must be concrete items or item-form blocks, never tags; Brewing outputs may also be POTION:<potion>")
        public String output;
        @SchemaDescription("Output stack count from 1 to 99. Only Crafting and Stone cutting support this value in MCreator's recipe editor/generator")
        @Nullable public Integer outputCount;
        @SchemaDescription("Whether a Crafting recipe is shapeless. Invalid for non-Crafting recipe types")
        @Nullable public Boolean shapeless;
        @SchemaDescription("Optional Smithing template input reference")
        @Nullable public String smithingTemplate;
        @SchemaDescription("Optional recipe group for Crafting and cooking recipes")
        @Nullable public String group;
        @SchemaDescription("Crafting book category: MISC, BUILDING, REDSTONE, or EQUIPMENT")
        @Nullable public String craftingBookCategory;
        @SchemaDescription("Cooking book category: MISC, FOOD, or BLOCKS")
        @Nullable public String cookingBookCategory;
        @SchemaDescription("Cooking experience reward from 0 to 256")
        @Nullable public Double xpReward;
        @SchemaDescription("Cooking time in ticks from 0 to 1000000")
        @Nullable public Integer cookingTime;
        @SchemaDescription("Optional unlocking item/tag references for recipe advancement generation. Brewing does not generate unlock advancements")
        @Nullable public List<String> unlockingItems;
        @SchemaDescription("Optional recipe namespace for non-Brewing JSON recipes; 'mod' resolves to the workspace mod ID")
        @Nullable public String namespace;
        @SchemaDescription("Optional lowercase recipe resource path for non-Brewing JSON recipes; defaults to the element registry name")
        @Nullable public String registryName;
    }

    public CreateRecipeChainTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_recipe_chain";
    }

    @Override public String getDescription() {
        return "Creates an ordered chain of linked recipes through MCreator's canonical schema-driven validation/generation pipeline. The helper strictly validates recipe types, item/block/tag/potion references, adjacent chain linkage, output counts, categories, numeric ranges, and per-type fields before mutation, then rolls back all created recipe elements if any step fails.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeRecipeChain.createRecipeChain(mcreator, input.recipeName,
                    input.recipes);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create recipe chain: " + e.getMessage());
        }
    }
}
