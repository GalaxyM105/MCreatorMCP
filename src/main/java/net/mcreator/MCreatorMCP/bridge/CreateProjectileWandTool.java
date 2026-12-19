package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateProjectileWandTool extends MCreatorMcpTool<CreateProjectileWandTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new ranged wand item element")
        public String wandName;
        @SchemaDescription("Human-readable wand display name. Defaults to wandName")
        @Nullable public String displayName;
        @SchemaDescription("Existing workspace item texture for the wand, with or without .png")
        public String wandTexture;
        @SchemaDescription("Optional CamelCase projectile element name. Defaults to <wandName>Bolt")
        @Nullable public String projectileName;

        @SchemaDescription("Creative tab datalist key for the wand. Defaults to TOOLS")
        @Nullable public String creativeTab;
        @Nullable public String rarity;
        @Nullable public Integer stackSize;
        @SchemaDescription("Durability. Zero means the wand is not damageable")
        @Nullable public Integer damageCount;
        @Nullable public Integer enchantability;
        @Nullable public Boolean immuneToFire;
        @SchemaDescription("Item use animation datalist key. Defaults to bow")
        @Nullable public String useAnimation;
        @SchemaDescription("Use duration in ticks. Defaults to 20, or 72000 for charged shots; charged shots require at least 4 ticks")
        @Nullable public Integer useDuration;
        @SchemaDescription("Shoot once immediately when use starts. Defaults to true; cannot be combined with rangedItemChargesPower")
        @Nullable public Boolean shootConstantly;
        @Nullable public Boolean rangedItemChargesPower;
        @SchemaDescription("Bypass ammunition inventory checks. Defaults to true so the wand is self-contained")
        @Nullable public Boolean projectileDisableAmmoCheck;

        @SchemaDescription("Concrete projectile item or item-form block reference. Defaults to minecraft:fire_charge")
        @Nullable public String projectileItem;
        @Nullable public Boolean projectileShowParticles;
        @SchemaDescription("Projectile launch sound as a sound datalist key or minecraft: sound ID. Omit for entity.arrow.shoot; pass an empty string for no sound")
        @Nullable public String projectileActionSound;
        @Nullable public Boolean projectileIgniteFire;
        @Nullable public Boolean projectileDisableGravity;
        @Nullable public Boolean projectileDisableDiscarding;
        @Nullable public Double projectilePower;
        @Nullable public Double projectileDamage;
        @Nullable public Integer projectileKnockback;

        @SchemaDescription("Optional server command run when the wand fires. Pass an empty string to disable")
        @Nullable public String castCommand;
        @SchemaDescription("Optional server command run when the projectile hits a block or entity. Defaults to a compact flame impact particle command; pass an empty string to disable")
        @Nullable public String impactCommand;
        @SchemaDescription("Optional server command run every projectile flying tick. Defaults to a one-particle end-rod trail command; pass an empty string to disable")
        @Nullable public String flyingCommand;
    }

    public CreateProjectileWandTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_projectile_wand";
    }

    @Override public String getDescription() {
        return "Creates a complete projectile-ability wand through MCreator's canonical schema-driven element pipeline. It atomically creates a validated projectile, a ranged item that shoots it without hand-authored Java, and optional cast/impact/trail command procedures, with generator preflights, generated-output overwrite protection, validation, checkpointing, and rollback.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeProjectileWand.createProjectileWand(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create projectile wand: " + e.getMessage());
        }
    }
}
