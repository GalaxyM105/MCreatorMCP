package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class UpdateEventProcedureTool extends MCreatorMcpTool<UpdateEventProcedureTool.Args> {

    public static class Args {
        @SchemaDescription("Exact name of the mod element to update")
        public String elementName;
        @SchemaDescription("Direct procedure-reference field name on that element, such as onRightClickedInAir")
        public String eventType;
        @SchemaDescription("Existing or new procedure element name; omit when clear=true")
        @Nullable public String procedureName;
        @SchemaDescription("Optional replacement procedure Blockly XML; validated and compiled before mutation")
        @Nullable public String xml;
        @SchemaDescription("Create the procedure element when procedureName does not already exist")
        @Nullable public Boolean createIfMissing;
        @SchemaDescription("Clear the event procedure reference instead of attaching one")
        @Nullable public Boolean clear;
    }

    public UpdateEventProcedureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_update_event_procedure";
    }

    @Override public String getDescription() {
        return "Attaches, replaces, or clears a direct event procedure through MCreator's canonical validation/generation pipeline. It validates procedure XML compile notes and return-type compatibility before mutation and rolls back procedure edits if attachment fails.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            return completedObject(BridgeProcedureAutomation.updateEventProcedure(mcreator, input.elementName,
                    input.eventType, input.procedureName, input.xml,
                    input.createIfMissing != null && input.createIfMissing,
                    input.clear != null && input.clear));
        } catch (IllegalArgumentException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to update event procedure: " + e.getMessage());
        }
    }
}
