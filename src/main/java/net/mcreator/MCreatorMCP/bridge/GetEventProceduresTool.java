package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class GetEventProceduresTool extends MCreatorMcpTool<GetEventProceduresTool.Args> {

    public static class Args {
        @SchemaDescription("Exact name of the mod element whose direct procedure-reference fields should be inspected")
        public String elementName;
    }

    public GetEventProceduresTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_get_event_procedures";
    }

    @Override public String getDescription() {
        return "Lists direct procedure-reference event fields on a mod element, including field type, linked procedure, return type, dependencies, fixed fallback value, and whether the referenced procedure exists.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            return completedObject(BridgeProcedureAutomation.getEventProcedures(mcreator, input.elementName));
        } catch (IllegalArgumentException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to list event procedures: " + e.getMessage());
        }
    }
}
