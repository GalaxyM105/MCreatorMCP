package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateItemExtensionTool extends MCreatorMcpTool<CreateItemExtensionTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new item extension element")
        public String elementName;
        @SchemaDescription("Concrete item or item-form block to extend, as a datalist key, vanilla minecraft: ID, or custom item/block element reference")
        public String item;

        @SchemaDescription("Whether the item can be used as furnace fuel. Omitting it while fuel settings are provided enables fuel behavior")
        @Nullable public Boolean enableFuel;
        @SchemaDescription("Fixed fuel burn time in ticks from 1 to 2147483647; defaults to 1600. Cannot be combined with fuelPowerProcedure")
        @Nullable public Integer fuelBurnTime;
        @SchemaDescription("Optional existing number-returning procedure controlling fuel burn time. It may depend only on itemstack")
        @Nullable public String fuelPowerProcedure;
        @SchemaDescription("Optional existing logic-returning procedure controlling whether the item acts as fuel. It may depend only on itemstack")
        @Nullable public String fuelSuccessCondition;

        @SchemaDescription("Composter layer chance from 0 to 1; 0 disables composting")
        @Nullable public Double compostLayerChance;

        @SchemaDescription("Whether to register custom dispenser behavior. Omitting it while dispenser procedure settings are provided enables dispenser behavior")
        @Nullable public Boolean hasDispenseBehavior;
        @SchemaDescription("Optional existing logic-returning procedure controlling dispenser success. It may depend only on x, y, z, world, itemstack, and direction")
        @Nullable public String dispenseSuccessCondition;
        @SchemaDescription("Optional existing itemstack-returning or non-returning procedure controlling dispenser output. It may depend only on x, y, z, world, itemstack, direction, and success")
        @Nullable public String dispenseResultItemstack;
    }

    public CreateItemExtensionTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_item_extension";
    }

    @Override public String getDescription() {
        return "Creates an item extension through MCreator's canonical schema-driven element pipeline. It validates generator support, concrete item references, fixed or procedure-driven fuel behavior, composting chance, existing dispenser-procedure return/dependency compatibility, generated-output collisions, and shared registration collisions before mutation. The helper stores and regenerates through canonical generated JSON, verifies provider and shared fuel/compost/dispenser outputs semantically, and rolls back created state atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeItemExtension.createItemExtension(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create item extension: " + e.getMessage());
        }
    }
}
