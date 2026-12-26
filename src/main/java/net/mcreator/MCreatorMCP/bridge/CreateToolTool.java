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

public class CreateToolTool extends MCreatorMcpTool<CreateToolTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new tool element")
        public String elementName;
        @SchemaDescription("Existing workspace item texture used for the tool icon, without .png")
        public String texture;
        @SchemaDescription("Human-readable tool display name. Defaults to a readable form of elementName")
        @Nullable public String displayName;
        @SchemaDescription("Optional existing workspace item texture used for inventory/GUI rendering, without .png")
        @Nullable public String guiTexture;
        @SchemaDescription("Tool type: Sword, Pickaxe, Axe, Shovel, Hoe, or MultiTool. Spade is accepted as an alias for Shovel")
        @Nullable public String toolType;
        @SchemaDescription("Creative tab datalist key. Defaults to TOOLS")
        @Nullable public String creativeTab;
        @SchemaDescription("Optional fixed tooltip lines")
        @Nullable public List<String> specialInformation;
        @SchemaDescription("Tool rarity: COMMON, UNCOMMON, RARE, or EPIC")
        @Nullable public String rarity;

        @SchemaDescription("Durability damage count. Zero creates an unbreakable tool")
        @Nullable public Integer usageCount;
        @SchemaDescription("Mining efficiency for Pickaxe, Axe, Shovel, Hoe, and MultiTool")
        @Nullable public Double efficiency;
        @SchemaDescription("Attack speed value, where vanilla swords are 1.6")
        @Nullable public Double attackSpeed;
        @Nullable public Integer enchantability;
        @SchemaDescription("Melee damage value before vanilla type-specific adjustments")
        @Nullable public Double damageVsEntity;
        @SchemaDescription("Harvest tier: WOOD, STONE, IRON, DIAMOND, GOLD, or NETHERITE")
        @Nullable public String blockDropsTier;
        @Nullable public Boolean immuneToFire;

        @SchemaDescription("Optional repair ingredient item/block/tag references. Item and block references must be concrete; tags use TAG:namespace:path")
        @Nullable public List<String> repairItems;
        @SchemaDescription("Reuse an existing completely empty canonical repair tag for this tool; default false protects user-created empty tags, and non-empty or configured tags are never overwritten")
        @Nullable public Boolean reuseEmptyRepairTag;
        @SchemaDescription("Keep the tool in the crafting grid after crafting")
        @Nullable public Boolean stayInGridWhenCrafting;
        @SchemaDescription("Consume durability instead of the tool when crafting; requires stayInGridWhenCrafting=true and usageCount above zero")
        @Nullable public Boolean damageOnCrafting;
    }

    public CreateToolTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_tool";
    }

    @Override public String getDescription() {
        return "Creates a configurable basic tool through MCreator's canonical schema-driven element pipeline. It validates existing workspace item textures, tool type, creative tab, rarity, durability, mining/combat values, repair references, crafting-remainder behavior, item-registry/repair-tag/generated-output collisions, stores and regenerates through canonical generated JSON, verifies generated Java/model/item-definition and managed tool/repair tags semantically, and rolls back atomically on failure. It intentionally focuses on ordinary Sword, Pickaxe, Axe, Shovel, Hoe, and MultiTool items; recipes, custom geometry, attributes, and procedure wiring remain available through focused composition tools.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBasicTool.createTool(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create basic tool: " + e.getMessage());
        }
    }
}
