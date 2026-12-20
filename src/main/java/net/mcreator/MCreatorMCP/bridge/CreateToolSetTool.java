package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateToolSetTool extends MCreatorMcpTool<CreateToolSetTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase base name for the tool set; creates <setName>Sword/Pickaxe/Axe/Shovel/Hoe and derived recipe elements")
        public String setName;
        @SchemaDescription("Concrete crafting/repair ingredient as a datalist key, vanilla minecraft: ID, or custom item reference")
        public String material;
        @SchemaDescription("Human-readable base display name. Defaults to a readable form of setName")
        @Nullable public String displayName;
        @SchemaDescription("Procedural item-icon accent color as #RRGGBB. Defaults to #6A5ACD")
        @Nullable public String color;
        @SchemaDescription("Creative tab datalist key. Defaults to TOOLS")
        @Nullable public String creativeTab;
        @SchemaDescription("Generate shaped crafting recipes for every enabled tool. Defaults to true")
        @Nullable public Boolean includeRecipes;

        @Nullable public Boolean enableSword;
        @Nullable public Boolean enablePickaxe;
        @Nullable public Boolean enableAxe;
        @Nullable public Boolean enableShovel;
        @Nullable public Boolean enableHoe;

        @SchemaDescription("Tool durability uses. Defaults to 450")
        @Nullable public Integer usageCount;
        @SchemaDescription("Tool mining efficiency. Defaults to 6.0")
        @Nullable public Double efficiency;
        @Nullable public Integer enchantability;
        @SchemaDescription("Harvest tier: WOOD, STONE, IRON, DIAMOND, GOLD, or NETHERITE. Defaults to IRON")
        @Nullable public String blockDropsTier;
        @Nullable public String rarity;
        @Nullable public Boolean immuneToFire;

        @Nullable public Double damageVsEntitySword;
        @Nullable public Double damageVsEntityPickaxe;
        @Nullable public Double damageVsEntityAxe;
        @Nullable public Double damageVsEntityShovel;
        @Nullable public Double damageVsEntityHoe;
        @Nullable public Double attackSpeedSword;
        @Nullable public Double attackSpeedPickaxe;
        @Nullable public Double attackSpeedAxe;
        @Nullable public Double attackSpeedShovel;
        @Nullable public Double attackSpeedHoe;
    }

    public CreateToolSetTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_tool_set";
    }

    @Override public String getDescription() {
        return "Creates a complete configurable tool and weapon progression set through MCreator's canonical schema-driven element pipeline. It procedurally generates distinct item icons, creates validated sword/pickaxe/axe/shovel/hoe tool elements with combat and harvest values, optionally creates shaped crafting recipes, verifies generated outputs, and rolls back created elements/textures atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeToolSet.createToolSet(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create tool set: " + e.getMessage());
        }
    }
}
