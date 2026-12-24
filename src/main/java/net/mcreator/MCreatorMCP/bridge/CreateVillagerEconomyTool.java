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

public class CreateVillagerEconomyTool extends MCreatorMcpTool<CreateVillagerEconomyTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase base economy name used to derive default currency, profession, and trade element names")
        public String economyName;
        @SchemaDescription("CamelCase name for the currency item. Defaults to economyName + Currency")
        @Nullable public String currencyItemName;
        @SchemaDescription("Existing workspace item texture used for the currency icon, without .png")
        public String currencyTexture;
        @SchemaDescription("Currency item display name. Defaults to a spaced form of the currency element name")
        @Nullable public String currencyDisplayName;
        @SchemaDescription("Currency rarity: COMMON, UNCOMMON, RARE, or EPIC. Defaults to UNCOMMON")
        @Nullable public String currencyRarity;
        @SchemaDescription("Currency stack size from 1 to 99. Defaults to 64. Currency-alias price counts may not exceed this stack size")
        @Nullable public Integer currencyStackSize;
        @SchemaDescription("CamelCase name for the custom villager profession. Defaults to economyName + Profession")
        @Nullable public String professionName;
        @SchemaDescription("Profession display name. Defaults to a spaced form of the profession element name")
        @Nullable public String professionDisplayName;
        @SchemaDescription("Concrete active-generator-mapped non-tag workstation block. Defaults to minecraft:crafting_table")
        @Nullable public String pointOfInterest;
        @SchemaDescription("Vanilla or custom sound event played when the villager works. Defaults to entity.villager.work_librarian")
        @Nullable public String actionSound;
        @SchemaDescription("Profession hat behavior: None, Partial, or Full. Defaults to Partial")
        @Nullable public String hat;
        @SchemaDescription("Hex RGB color #RRGGBB used for generated profession overlays. Defaults to #8A5A2B")
        @Nullable public String professionColor;
        @SchemaDescription("CamelCase name for the villager-trade element. Defaults to economyName + Trades")
        @Nullable public String tradeElementName;
        @SchemaDescription("Trade entries. At least one entry is required and at least one price/offer must use the reserved currency alias. Use currency, {currency}, or $currency in price1, price2, or offer to reference the created currency item")
        public List<CreateVillagerTradeTool.TradeSpec> trades;
    }

    public CreateVillagerEconomyTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_villager_economy";
    }

    @Override public String getDescription() {
        return "Atomically composes a custom currency item, villager profession, and profession-bound trade table through MCreator's canonical schema-driven element pipeline. It validates generator support, collision-free derived names, currency texture/rarity/stack values, workstation/sound/hat/color inputs, trade references/counts/levels, and generated-output collisions through the composed canonical helpers before each element is stored; resolves the reserved currency alias to the created item; verifies the composed currency-profession-trade wiring semantically; and rolls back created elements plus helper-owned profession texture artifacts atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeVillagerEconomy.createVillagerEconomy(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create villager economy");
        } catch (Exception e) {
            return completedError("Failed to create villager economy: " + e.getMessage());
        }
    }
}
