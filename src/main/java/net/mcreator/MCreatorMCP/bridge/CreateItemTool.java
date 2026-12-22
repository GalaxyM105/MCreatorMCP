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

public class CreateItemTool extends MCreatorMcpTool<CreateItemTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new item element")
        public String elementName;
        @SchemaDescription("Existing workspace item texture used for the item icon, without .png")
        public String texture;
        @SchemaDescription("Human-readable item display name. Defaults to a readable form of elementName")
        @Nullable public String displayName;
        @SchemaDescription("Optional existing workspace item texture used for inventory/GUI rendering, without .png")
        @Nullable public String guiTexture;
        @SchemaDescription("Built-in item model shape: Normal or Tool. Custom geometry can be attached afterward with mcpext_bind_custom_model")
        @Nullable public String modelType;
        @SchemaDescription("Creative tab datalist key. Defaults to MATERIALS for Normal items and TOOLS for Tool items")
        @Nullable public String creativeTab;
        @SchemaDescription("Optional fixed tooltip lines")
        @Nullable public List<String> specialInformation;
        @SchemaDescription("Item rarity: COMMON, UNCOMMON, RARE, or EPIC")
        @Nullable public String rarity;

        @Nullable public Integer stackSize;
        @Nullable public Integer enchantability;
        @SchemaDescription("Use duration in ticks. Food defaults to 32; ordinary items default to 0")
        @Nullable public Integer useDuration;
        @SchemaDescription("Tool type speed value used by vanilla item behavior")
        @Nullable public Double toolType;
        @SchemaDescription("Durability damage count; values above zero require stackSize=1")
        @Nullable public Integer damageCount;
        @SchemaDescription("Optional concrete item/block remainder reference after crafting; requires stayInGridWhenCrafting=true and cannot combine with damageOnCrafting")
        @Nullable public String recipeRemainder;
        @Nullable public Boolean destroyAnyBlock;
        @Nullable public Boolean immuneToFire;
        @Nullable public Boolean isPiglinCurrency;
        @SchemaDescription("Optional repair ingredient item/block/tag references; requires damageCount above zero")
        @Nullable public List<String> repairItems;
        @SchemaDescription("Reuse an existing completely empty canonical repair tag for this item; default false protects user-created empty tags, and non-empty or configured tags are never overwritten")
        @Nullable public Boolean reuseEmptyRepairTag;
        @Nullable public Boolean stayInGridWhenCrafting;
        @SchemaDescription("Consume durability instead of the item when crafting; requires stayInGridWhenCrafting=true and damageCount above zero, and cannot combine with recipeRemainder")
        @Nullable public Boolean damageOnCrafting;

        @Nullable public Boolean enableMeleeDamage;
        @Nullable public Double damageVsEntity;
        @Nullable public Double attackSpeed;

        @Nullable public Boolean isFood;
        @Nullable public Integer nutritionalValue;
        @Nullable public Double saturation;
        @SchemaDescription("Optional item/block reference produced after eating")
        @Nullable public String eatResultItem;
        @Nullable public Boolean isMeat;
        @Nullable public Boolean isAlwaysEdible;
        @SchemaDescription("Item use animation datalist key. Food defaults to eat; ordinary items default to none, and non-none ordinary-item animations require positive useDuration")
        @Nullable public String useAnimation;
    }

    public CreateItemTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_item";
    }

    @Override public String getDescription() {
        return "Creates a configurable basic item through MCreator's canonical schema-driven element pipeline. It validates existing workspace item textures, built-in Normal/Tool models, stack/durability/melee/crafting/food values, crafting-remainder applicability and exclusivity, ordinary-item use-animation applicability, concrete non-tag remainder/eat-result references, concrete or tag repair references, registry and generated-output collisions, stores and regenerates through canonical generated JSON, verifies generated outputs, and rolls back atomically on failure. It intentionally focuses on ordinary visible items; ranged behavior, inventories/GUI binding, music discs, custom geometry binding, animations, attributes, and procedure wiring remain available through focused composition tools.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeItem.createItem(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create item");
        } catch (Exception e) {
            return completedError("Failed to create item: " + e.getMessage());
        }
    }
}
