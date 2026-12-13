package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class ListProcedureTemplatesTool extends MCreatorMcpTool<ListProcedureTemplatesTool.Args> {

    public static class Args {
    }

    public ListProcedureTemplatesTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_list_procedure_templates";
    }

    @Override public String getDescription() {
        return "Lists curated high-level procedure templates, their parameters/defaults, approximate dependencies, required Blockly blocks, and whether the active generator supports those blocks.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            return completedObject(java.util.Map.of("templates", BridgeProcedureAutomation.listProcedureTemplates(mcreator)));
        } catch (Exception e) {
            return completedError("Failed to list procedure templates: " + e.getMessage());
        }
    }
}
