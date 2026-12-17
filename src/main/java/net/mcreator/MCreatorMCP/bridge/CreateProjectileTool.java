package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateProjectileTool extends MCreatorMcpTool<CreateProjectileTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new projectile element")
        public String elementName;
        @SchemaDescription("Concrete projectile item or item-form block reference: datalist key, vanilla minecraft: ID, or custom item/block element")
        public String projectileItem;

        @SchemaDescription("Enable critical-hit particle visuals")
        @Nullable public Boolean showParticles;
        @SchemaDescription("Projectile launch sound as a sound datalist key or minecraft: sound ID. Omit for entity.arrow.shoot; pass an empty string for no sound")
        @Nullable public String actionSound;
        @Nullable public Boolean igniteFire;
        @Nullable public Boolean disableGravity;
        @SchemaDescription("Keep the projectile alive after it embeds in a block instead of discarding it")
        @Nullable public Boolean disableDiscarding;
        @Nullable public Double power;
        @Nullable public Double damage;
        @Nullable public Integer knockback;

        @SchemaDescription("Default for the vanilla thrown-item renderer, or an imported generator-compatible JAVA entity model class name")
        @Nullable public String entityModel;
        @SchemaDescription("Existing workspace entity texture required when entityModel is a custom JAVA model, with or without .png")
        @Nullable public String customModelTexture;
        @Nullable public Double modelWidth;
        @Nullable public Double modelHeight;

        @SchemaDescription("Optional existing non-returning procedure run when the projectile hits a block")
        @Nullable public String onHitsBlock;
        @SchemaDescription("Optional existing non-returning procedure run when a player touches the projectile")
        @Nullable public String onHitsPlayer;
        @SchemaDescription("Optional existing non-returning procedure run when the projectile hits an entity")
        @Nullable public String onHitsEntity;
        @SchemaDescription("Optional existing non-returning procedure run every flying tick")
        @Nullable public String onFlyingTick;
    }

    public CreateProjectileTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_projectile";
    }

    @Override public String getDescription() {
        return "Creates a projectile through MCreator's canonical schema-driven element pipeline. It validates concrete item references, generator/entity-registry support, numeric ranges, JAVA custom-model and entity-texture requirements, and non-returning trigger procedures with event dependency context before storing, generating, and checkpointing the element with rollback.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeProjectile.createProjectile(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create projectile: " + e.getMessage());
        }
    }
}
