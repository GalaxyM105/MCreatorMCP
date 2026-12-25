package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreatePaintingTool extends MCreatorMcpTool<CreatePaintingTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new painting element")
        public String elementName;
        @SchemaDescription("Optional existing workspace 'other' texture name without .png. Its PNG dimensions must exactly match width x height. If omitted, a deterministic geometric painting texture is generated")
        @Nullable public String texture;
        @SchemaDescription("Painting width in pixels. Must be a multiple of 16 from 16 through 256. Defaults to 16 (one block wide)")
        @Nullable public Integer width;
        @SchemaDescription("Painting height in pixels. Must be a multiple of 16 from 16 through 256. Defaults to 16 (one block high)")
        @Nullable public Integer height;
        @SchemaDescription("Human-readable painting title. Defaults to a readable form of elementName")
        @Nullable public String title;
        @SchemaDescription("Painting author. Defaults to the workspace author, or MCreatorMCP when no workspace author is configured")
        @Nullable public String author;
        @SchemaDescription("Primary generated-texture color as #RRGGBB. Used only when texture is omitted")
        @Nullable public String primaryColor;
        @SchemaDescription("Secondary generated-texture color as #RRGGBB. Used only when texture is omitted")
        @Nullable public String secondaryColor;
    }

    public CreatePaintingTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_painting";
    }

    @Override public String getDescription() {
        return "Creates a configurable basic painting through MCreator's canonical schema-driven element pipeline. It validates generator painting support, dimensions, title/author text, texture existence and exact pixel dimensions, generated-output collisions, creates deterministic geometric art when no texture is supplied, stores and regenerates through canonical generated JSON/tag/localization output, verifies the result semantically, and rolls back atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgePainting.createPainting(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create painting");
        } catch (Exception e) {
            return completedError("Failed to create painting: " + e.getMessage());
        }
    }
}
