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

public class CreateEnchantmentTool extends MCreatorMcpTool<CreateEnchantmentTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new enchantment element")
        public String elementName;
        @SchemaDescription("Human-readable enchantment name. Defaults to a readable form of elementName")
        @Nullable public String displayName;
        @SchemaDescription("Enchantment weight/rarity from 1-1024. Defaults to 10")
        @Nullable public Integer weight;
        @SchemaDescription("Anvil cost from 1-1024. Defaults to 1")
        @Nullable public Integer anvilCost;
        @SchemaDescription("Maximum enchantment level from 1-255. Defaults to 4")
        @Nullable public Integer maxLevel;
        @SchemaDescription("Supported equipment slot: any, mainhand, offhand, hand, feet, legs, chest, head, armor, body, or saddle when supported by the active generator. Defaults to any")
        @Nullable public String supportedSlots;
        @SchemaDescription("Damage-protection modifier per level from 0-1024. Defaults to 0 for no protection effect")
        @Nullable public Integer damageModifier;
        @SchemaDescription("Supported item or item-tag references. Use one tag such as TAG:minecraft:enchantable/sharp_weapon or one or more concrete non-wildcard items. Defaults to TAG:minecraft:enchantable/sharp_weapon")
        @Nullable public List<String> supportedItems;
        @SchemaDescription("Optional incompatible vanilla/custom enchantment or enchantment-tag references")
        @Nullable public List<String> incompatibleEnchantments;
        @Nullable public Boolean treasure;
        @Nullable public Boolean curse;
        @Nullable public Boolean generateInLootTables;
        @Nullable public Boolean villagerTrade;
    }

    public CreateEnchantmentTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_enchantment";
    }

    @Override public String getDescription() {
        return "Creates a configurable basic enchantment through MCreator's canonical schema-driven element pipeline. It validates generator enchantment support, display/rarity/level/slot/anvil/damage values, supported item or single-tag inputs, incompatible enchantment references, generated-output collisions, stores and regenerates through canonical generated JSON, verifies generated enchantment output, and rolls back atomically on failure. Complex custom enchantment effect trees and procedure-driven behavior remain available through focused composition tools.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeEnchantment.createEnchantment(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create enchantment");
        } catch (Exception e) {
            return completedError("Failed to create enchantment: " + e.getMessage());
        }
    }
}
