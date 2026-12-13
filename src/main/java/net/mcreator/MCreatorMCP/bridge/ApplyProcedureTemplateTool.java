package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class ApplyProcedureTemplateTool extends MCreatorMcpTool<ApplyProcedureTemplateTool.Args> {

    public static class Args {
        @SchemaDescription("Exact name of the mod element to update")
        public String elementName;
        @SchemaDescription("Direct procedure-reference field name on that element")
        public String eventType;
        @SchemaDescription("Procedure element name; omitted values use a deterministic element/event name")
        @Nullable public String procedureName;
        @SchemaDescription("Template name from mcpext_list_procedure_templates")
        public String templateName;
        @SchemaDescription("Template parameter values such as item, amount, message, command, block, entity, potion, power, sound, volume, or pitch")
        @Nullable public Map<String, String> values;
        @SchemaDescription("Allow replacing XML of an existing procedure with the rendered template")
        @Nullable public Boolean overwriteExisting;
    }

    public ApplyProcedureTemplateTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_apply_procedure_template";
    }

    @Override public String getDescription() {
        return "Renders a curated procedure template with normalized vanilla/custom references, compiles and validates the Blockly XML, creates or updates the procedure canonically, and attaches it to the requested event with rollback on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            return completedObject(BridgeProcedureAutomation.applyProcedureTemplate(mcreator, input.elementName,
                    input.eventType, input.procedureName, input.templateName, input.values,
                    input.overwriteExisting != null && input.overwriteExisting));
        } catch (IllegalArgumentException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to apply procedure template: " + e.getMessage());
        }
    }
}
