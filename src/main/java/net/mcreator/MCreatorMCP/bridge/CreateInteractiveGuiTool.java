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

public class CreateInteractiveGuiTool extends MCreatorMcpTool<CreateInteractiveGuiTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new GUI element")
        public String elementName;

        @SchemaDescription("Optional quick centered label text used when no explicit labels are supplied; if omitted and no interactive components are supplied, elementName becomes a default label")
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
        @SchemaDescription("Optional image components. texture is required and must reference an imported screen texture.")
        @Nullable public List<BridgeGuiCreation.ImageSpec> images;
        @SchemaDescription("Optional button components. Entries support text, x, y, width, height, undecorated, name, onClick, and displayCondition.")
        @Nullable public List<BridgeGuiCreation.ButtonSpec> buttons;
        @SchemaDescription("Optional image-button components. texture is required; hoveredTexture defaults to texture.")
        @Nullable public List<BridgeGuiCreation.ImageButtonSpec> imageButtons;
        @SchemaDescription("Optional input slots. IDs are assigned automatically when omitted and are shared with output slots. disablePickup/disablePlacement accept true, false, or an existing logic-procedure element name. inputLimit accepts vanilla IDs, item/block custom elements, exact multi-item suffixes such as CUSTOM:MyArmor.helmet, or TAG references; blocks without item forms are rejected. inputLimit cannot be combined with a non-false disablePlacement procedure because the generated procedure branch replaces the item filter.")
        @Nullable public List<BridgeGuiCreation.InputSlotSpec> inputSlots;
        @SchemaDescription("Optional output slots. IDs are assigned automatically when omitted and are shared with input slots.")
        @Nullable public List<BridgeGuiCreation.OutputSlotSpec> outputSlots;
        @SchemaDescription("Optional text-field components. Entries support name, x, y, width, height, and placeholder.")
        @Nullable public List<BridgeGuiCreation.TextFieldSpec> textFields;
        @SchemaDescription("Optional checkbox components. isCheckedProcedure must be an existing logic-returning procedure element when supplied.")
        @Nullable public List<BridgeGuiCreation.CheckboxSpec> checkboxes;

        @SchemaDescription("GUI width in generated screen pixels, 0-512; defaults to 176")
        @Nullable public Integer width;
        @SchemaDescription("GUI height in generated screen pixels, 0-512; defaults to 166")
        @Nullable public Integer height;
        @SchemaDescription("GUI type: 0 without slots or 1 with slots. Defaults to 1 when slots are supplied, otherwise 0.")
        @Nullable public Integer type;
        @SchemaDescription("Render the generated GUI background layer; creation is rejected instead of overwriting a preexisting screen texture with the same name")
        @Nullable public Boolean renderBgLayer;
        @Nullable public Boolean doesPauseGame;
        @Nullable public Integer inventoryOffsetX;
        @Nullable public Integer inventoryOffsetY;
        @SchemaDescription("Optional existing procedure element run when the GUI opens")
        @Nullable public String onOpen;
        @SchemaDescription("Optional existing procedure element run every GUI tick")
        @Nullable public String onTick;
        @SchemaDescription("Optional existing procedure element run when the GUI closes")
        @Nullable public String onClosed;
    }

    public CreateInteractiveGuiTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_interactive_gui";
    }

    @Override public String getDescription() {
        return "Creates an interactive container GUI through MCreator's canonical schema-driven element pipeline. It simplifies labels, images, buttons, image buttons, input/output slots, text fields, checkboxes, and GUI lifecycle procedures while preserving canonical validation and code generation.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeGuiCreation.createInteractiveGui(mcreator, input.elementName, input.text,
                    input.x, input.y, input.anchor, input.color, input.shadow, input.center, input.labels, input.images, input.buttons,
                    input.imageButtons, input.inputSlots, input.outputSlots, input.textFields, input.checkboxes,
                    input.width, input.height, input.type, input.renderBgLayer, input.doesPauseGame,
                    input.inventoryOffsetX, input.inventoryOffsetY, input.onOpen, input.onTick, input.onClosed);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create interactive GUI: " + e.getMessage());
        }
    }
}
