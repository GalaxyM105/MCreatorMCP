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

public class CreateHudOverlayTool extends MCreatorMcpTool<CreateHudOverlayTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new overlay element")
        public String elementName;

        @SchemaDescription("Optional quick centered label text used when no explicit labels are supplied")
        @Nullable public String text;
        @Nullable public Integer x;
        @Nullable public Integer y;
        @SchemaDescription("Optional anchor for the quick label, such as TOP_CENTER or BOTTOM_RIGHT")
        @Nullable public String anchor;
        @SchemaDescription("Optional quick label color as #RRGGBB, #AARRGGBB, 0xRRGGBB, or integer RGB")
        @Nullable public String color;
        @Nullable public Boolean shadow;
        @Nullable public Boolean center;

        @SchemaDescription("Optional label components. Entries support text, x, y, anchor, color, shadow, center, name, and displayCondition.")
        @Nullable public List<BridgeGuiCreation.LabelSpec> labels;
        @SchemaDescription("Optional screen-image components. texture is required and must reference an imported screen texture; entries also support x, y, anchor, use1Xscale, center, and displayCondition.")
        @Nullable public List<BridgeGuiCreation.ImageSpec> images;

        @SchemaDescription("Optional screen texture used as the overlay base texture")
        @Nullable public String baseTexture;
        @SchemaDescription("Optional render priority: NORMAL, HIGH, HIGHEST, LOW, or LOWEST")
        @Nullable public String priority;
        @SchemaDescription("Optional overlay target screen; defaults to Ingame")
        @Nullable public String overlayTarget;
        @SchemaDescription("Optional existing logic-returning procedure element controlling whether the overlay displays")
        @Nullable public String displayCondition;
    }

    public CreateHudOverlayTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_hud_overlay";
    }

    @Override public String getDescription() {
        return "Creates a visible HUD overlay through MCreator's canonical schema-driven element pipeline. Simple calls produce a useful centered label; explicit label and image components can use imported screen textures, anchors, colors, and existing logic-returning display procedures.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeGuiCreation.createHudOverlay(mcreator, input.elementName, input.text,
                    input.x, input.y, input.anchor, input.color, input.shadow, input.center, input.labels, input.images,
                    input.baseTexture, input.priority, input.overlayTarget, input.displayCondition);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create HUD overlay: " + e.getMessage());
        }
    }
}
