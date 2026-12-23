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

public class CreateVillagerTradeTool extends MCreatorMcpTool<CreateVillagerTradeTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new villager-trade element")
        public String elementName;
        @SchemaDescription("Villager profession: a vanilla profession name or minecraft ID, wandering_trader, or an existing custom villager-profession element/reference. Vanilla names take precedence; use CUSTOM: or a mod-id reference for a same-named custom profession. Defaults to farmer")
        @Nullable public String profession;
        @SchemaDescription("Trade entries. At least one entry is required; up to 64 entries may be defined in one element")
        public List<TradeSpec> trades;
    }

    public static class TradeSpec {
        @SchemaDescription("Primary active-generator-mapped non-tag item or item-form block requested by the villager")
        public String price1;
        @SchemaDescription("Primary price count from 1 to 99. Defaults to 1")
        @Nullable public Integer countPrice1;
        @SchemaDescription("Optional secondary active-generator-mapped non-tag item or item-form block requested by the villager. Omit or use air for no secondary price")
        @Nullable public String price2;
        @SchemaDescription("Secondary price count from 1 to 99. Defaults to 1 when price2 is present; rejected when price2 is omitted")
        @Nullable public Integer countPrice2;
        @SchemaDescription("Active-generator-mapped non-tag item or item-form block offered by the villager")
        public String offer;
        @SchemaDescription("Offered item count from 1 to 99. Defaults to 1")
        @Nullable public Integer countOffer;
        @SchemaDescription("Villager level 1-5. For wandering traders, use 1 for common, 2 for uncommon, or 3 for buying trades. Defaults to 1")
        @Nullable public Integer level;
        @SchemaDescription("Maximum number of uses before the trade is disabled, from 1 to 72000. Defaults to 10")
        @Nullable public Integer maxTrades;
        @SchemaDescription("Villager experience awarded by the trade, from 1 to 72000. Defaults to 5")
        @Nullable public Integer xp;
        @SchemaDescription("Reputation price multiplier from 0 to 1. Defaults to 0.05")
        @Nullable public Double priceMultiplier;
    }

    public CreateVillagerTradeTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_villager_trade";
    }

    @Override public String getDescription() {
        return "Creates configurable villager or wandering-trader trades through MCreator's canonical schema-driven element pipeline. It validates generator support, profession references, active-generator item mappings, levels, counts, experience, price multipliers, and generated-output collisions before mutation; stores and regenerates through canonical trade JSON or legacy trade registration output; verifies the generated result semantically; and rolls back atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeVillagerTrade.createVillagerTrade(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create villager trade");
        } catch (Exception e) {
            return completedError("Failed to create villager trade: " + e.getMessage());
        }
    }
}
