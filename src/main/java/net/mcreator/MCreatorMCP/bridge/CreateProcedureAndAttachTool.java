package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateProcedureAndAttachTool extends MCreatorMcpTool<CreateProcedureAndAttachTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new procedure element")
        public String procedureName;
        @SchemaDescription("Exact name of the mod element to update")
        public String elementName;
        @SchemaDescription("Direct procedure-reference field name on that element")
        public String eventType;
        @SchemaDescription("Optional procedure Blockly XML; omit for an empty event-trigger procedure")
        @Nullable public String xml;
    }

    public CreateProcedureAndAttachTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_procedure_and_attach";
    }

    @Override public String getDescription() {
        return "Creates a new canonical procedure element, compiles/validates its Blockly XML, attaches it to a direct event field, regenerates both elements, and removes the new procedure if attachment fails.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            return completedObject(BridgeProcedureAutomation.createProcedureAndAttach(mcreator, input.procedureName,
                    input.elementName, input.eventType, input.xml));
        } catch (IllegalArgumentException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create and attach procedure: " + e.getMessage());
        }
    }
}
