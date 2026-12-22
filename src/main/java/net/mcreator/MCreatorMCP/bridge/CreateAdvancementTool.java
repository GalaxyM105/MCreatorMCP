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

public class CreateAdvancementTool extends MCreatorMcpTool<CreateAdvancementTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new advancement element")
        public String elementName;
        @SchemaDescription("Human-readable advancement title. Defaults to a readable form of elementName")
        @Nullable public String displayName;
        @SchemaDescription("Human-readable advancement description. Defaults to Complete the advancement")
        @Nullable public String description;
        @SchemaDescription("Concrete item or item-form block used as the advancement icon. Defaults to stone")
        @Nullable public String icon;
        @SchemaDescription("Optional parent advancement: No parent: root, a vanilla advancement path such as story/root, or an existing custom advancement element")
        @Nullable public String parent;
        @SchemaDescription("Optional existing workspace screen texture for a visible root advancement background, without .png. Ignored and therefore rejected for non-root or display-disabled advancements")
        @Nullable public String background;
        @SchemaDescription("Advancement frame type: task, goal, or challenge. Defaults to task")
        @Nullable public String frameType;
        @Nullable public Boolean showToast;
        @Nullable public Boolean announceToChat;
        @Nullable public Boolean hidden;
        @Nullable public Boolean disableDisplay;

        @SchemaDescription("Basic trigger type: custom, tick, item_in_inventory, item_consumed, item_with_duration_used, block_placed, biome_entered, dimension_entered, dimension_left, recipe_crafted, or recipe_unlocked. Defaults to custom")
        @Nullable public String triggerType;
        @SchemaDescription("Concrete item or item-form block for item triggers. Defaults to stone when an item trigger is selected")
        @Nullable public String triggerItem;
        @SchemaDescription("Concrete block for block_placed. Defaults to stone when block_placed is selected")
        @Nullable public String triggerBlock;
        @SchemaDescription("Biome reference for biome_entered. Defaults to plains when biome_entered is selected")
        @Nullable public String triggerBiome;
        @SchemaDescription("Dimension reference for dimension_entered or dimension_left. Defaults to the overworld when a dimension trigger is selected")
        @Nullable public String triggerDimension;
        @SchemaDescription("Existing workspace recipe element for recipe_crafted or recipe_unlocked. Vanilla/external recipe paths are not accepted because they cannot be concretely validated")
        @Nullable public String triggerRecipe;

        @Nullable public Integer rewardXP;
        @SchemaDescription("Optional existing workspace function element executed as a reward")
        @Nullable public String rewardFunction;
        @SchemaDescription("Optional existing workspace loot-table elements granted as rewards")
        @Nullable public List<String> rewardLootTables;
        @SchemaDescription("Optional existing workspace recipe elements unlocked as rewards")
        @Nullable public List<String> rewardRecipes;
    }

    public CreateAdvancementTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_advancement";
    }

    @Override public String getDescription() {
        return "Creates a configurable basic advancement through MCreator's canonical schema-driven element pipeline. It validates generator advancement support, display/icon/background/parent/reward inputs, concrete trigger references, applicable conditional inputs, generated-output collisions, stores and regenerates through canonical generated JSON, verifies generated advancement output, and rolls back atomically on failure. Complex multi-criteria trigger trees, custom JSON trigger predicates, and arbitrary external recipes remain available through focused composition tools.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeAdvancement.createAdvancement(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create advancement");
        } catch (Exception e) {
            return completedError("Failed to create advancement: " + e.getMessage());
        }
    }
}
