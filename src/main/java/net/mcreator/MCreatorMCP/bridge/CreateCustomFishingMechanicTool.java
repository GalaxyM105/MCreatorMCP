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

public class CreateCustomFishingMechanicTool extends MCreatorMcpTool<CreateCustomFishingMechanicTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase Java-safe mechanic name used as the prefix for generated registration and rod item classes")
        public String mechanicName;
        @SchemaDescription("Optional lowercase item registry name for the rod; defaults to mechanicName converted to snake_case")
        @Nullable public String rodName;
        @SchemaDescription("Optional item display name shown in inventory and creative tabs; defaults to mechanicName split into words")
        @Nullable public String displayName;
        @SchemaDescription("Target fluid as a vanilla/custom fluid reference such as minecraft:lava or LAVA, or a fluid tag as #namespace:path. Defaults to #minecraft:lava")
        @Nullable public String targetFluid;
        @SchemaDescription("Optional catch entries used to generate a fishing loot table. Mutually exclusive with lootTable")
        @Nullable public List<CatchEntry> catches;
        @SchemaDescription("Optional existing loot-table identifier. Bare paths use the workspace modid; defaults to minecraft:gameplay/fishing when catches are omitted")
        @Nullable public String lootTable;
        @SchemaDescription("Ticks before a fish starts approaching: minimum 1 to 20000, default vanilla 100")
        @Nullable public Integer waitTimeMin;
        @SchemaDescription("Ticks before a fish starts approaching: maximum 1 to 20000, default vanilla 600")
        @Nullable public Integer waitTimeMax;
        @SchemaDescription("Fish approach time minimum in ticks from 1 to 2000, default vanilla 20")
        @Nullable public Integer fishApproachMin;
        @SchemaDescription("Fish approach time maximum in ticks from 1 to 2000, default vanilla 80")
        @Nullable public Integer fishApproachMax;
        @SchemaDescription("Bite window minimum in ticks from 1 to 2000, default vanilla 20")
        @Nullable public Integer biteWindowMin;
        @SchemaDescription("Bite window maximum in ticks from 1 to 2000, default vanilla 40")
        @Nullable public Integer biteWindowMax;
        @SchemaDescription("Multiplier for hooked-entity reel pull strength from 0.05 to 5, default 1")
        @Nullable public Double reelPullMultiplier;
        @SchemaDescription("Rod durability from 1 to 100000, default vanilla-like 64")
        @Nullable public Integer durability;
        @SchemaDescription("Rod enchantability from 0 to 100, default 1; vanilla fishing enchantments affect cast timing and luck")
        @Nullable public Integer enchantability;
        @SchemaDescription("Optional initial enchantment entries applied to each new rod once it reaches a server inventory; use vanilla/custom enchantment references")
        @Nullable public List<EnchantmentEntry> enchantments;
        @SchemaDescription("Whether the rod is fire resistant. Defaults to true for lava fishing")
        @Nullable public Boolean fireResistant;
        @SchemaDescription("Rod rarity: COMMON, UNCOMMON, RARE, or EPIC. Defaults to COMMON")
        @Nullable public String rarity;
        @SchemaDescription("Creative tab: TOOLS, COMBAT, FOOD, INGREDIENTS, or NONE. Defaults to TOOLS")
        @Nullable public String creativeTab;
        @SchemaDescription("Optional cast sound as a vanilla/custom sound reference, for example minecraft:entity.fishing_bobber.throw")
        @Nullable public String castSound;
        @SchemaDescription("Optional retrieve sound as a vanilla/custom sound reference")
        @Nullable public String retrieveSound;
        @SchemaDescription("Optional bite/splash sound as a vanilla/custom sound reference, for example minecraft:block.lava.pop")
        @Nullable public String biteSound;
        @SchemaDescription("Optional fish-tracking particle as a vanilla/custom particle reference, for example minecraft:flame or FLAME")
        @Nullable public String trackingParticle;
        @SchemaDescription("Optional bubble particle as a vanilla/custom particle reference")
        @Nullable public String bubbleParticle;
        @SchemaDescription("Optional splash/tease particle as a vanilla/custom particle reference")
        @Nullable public String splashParticle;
        @SchemaDescription("Optional existing workspace item texture name for the rod, with or without .png. Omit it to reuse the vanilla fishing-rod model")
        @Nullable public String texture;
        @SchemaDescription("Optional existing workspace item texture name for the cast rod; defaults to texture when a custom texture is supplied")
        @Nullable public String castTexture;
        @SchemaDescription("Replace files belonging to an existing generated mechanic with the same names (default false). Unmanaged Java sources are never overwritten")
        @Nullable public Boolean overwrite;
    }

    public static class CatchEntry {
        @SchemaDescription("Concrete caught item or item-form block. Accepts vanilla minecraft: IDs, datalist keys, or custom workspace item/block references; tags and air are rejected")
        public String item;
        @SchemaDescription("Loot entry weight from 1 to 1000, default 1")
        @Nullable public Integer weight;
        @SchemaDescription("Stack count from 1 to 99, default 1")
        @Nullable public Integer count;
    }

    public static class EnchantmentEntry {
        @SchemaDescription("Vanilla or custom enchantment reference, for example minecraft:lure or LURE")
        public String enchantment;
        @SchemaDescription("Enchantment level from 1 to 255, default 1")
        @Nullable public Integer level;
    }

    public CreateCustomFishingMechanicTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_custom_fishing_mechanic";
    }

    @Override public String getDescription() {
        return "Creates a high-level custom fishing mechanic for the NeoForge 26.3 Java generator. It validates the target fluid or fluid tag, catches/loot table, bobber/bite/reel timing, display name, durability, enchantability/initial enchantments, sounds, particles, textures, and collisions; internally generates managed custom rod/hook runtime Java, mixin registration, item assets, and optional catch loot; and rolls back all files if mutation fails.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeCustomFishing.createCustomFishingMechanic(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create custom fishing mechanic: " + e.getMessage());
        }
    }
}
