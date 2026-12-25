package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateBannerPatternTool extends MCreatorMcpTool<CreateBannerPatternTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new banner-pattern element")
        public String elementName;
        @SchemaDescription("Human-readable pattern name shown by looms and banner/shield descriptions. Defaults to a readable form of elementName")
        @Nullable public String name;
        @SchemaDescription("Optional existing workspace 'other' texture name without .png for the banner pattern. Must be exactly 64x64. If omitted, shieldTexture is reused when supplied; otherwise deterministic transparent geometric art is generated")
        @Nullable public String texture;
        @SchemaDescription("Optional existing workspace 'other' texture name without .png for the shield pattern. Must be exactly 64x64. If omitted, texture is reused when supplied; otherwise coordinated deterministic art is generated")
        @Nullable public String shieldTexture;
        @SchemaDescription("Whether the pattern requires a banner-pattern item instead of appearing in the loom by default. Defaults to false. This helper creates only the pattern; use an item helper/composition to create a custom pattern item when true")
        @Nullable public Boolean requireItem;
    }

    public CreateBannerPatternTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_banner_pattern";
    }

    @Override public String getDescription() {
        return "Creates a configurable basic banner pattern through MCreator's canonical schema-driven element pipeline. It validates generator banner-pattern/texture support, display text, exact 64x64 banner and shield texture dimensions, canonical entity-texture and generated-output collisions, creates deterministic transparent geometric art when textures are omitted, stores and regenerates through canonical generated JSON/tag/localization output, verifies the result semantically, and rolls back element state plus newly created texture artifacts atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBannerPattern.createBannerPattern(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create banner pattern");
        } catch (Exception e) {
            return completedError("Failed to create banner pattern: " + e.getMessage());
        }
    }
}
