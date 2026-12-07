package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.McpSchema;
import net.mcreator.io.mcp.tool.McpTool;
import net.mcreator.io.mcp.tool.ToolResult;

import java.util.concurrent.CompletableFuture;

public class ListGeneratorsTool extends McpTool<ListGeneratorsTool.Args> {

    public static class Args {
    }

    public ListGeneratorsTool() {
        super(Args.class);
    }

    @Override public String getName() {
        return "mcpext_list_generators";
    }

    @Override public String getDescription() {
        return "Lists generator configurations installed in this MCreator application. This is application-level metadata and does not require a selected workspace.";
    }

    @Override public McpSchema.ToolAnnotations getAnnotations() {
        return new McpSchema.ToolAnnotations(null, true, false);
    }

    @Override protected CompletableFuture<ToolResult> call(Args input) {
        try {
            return completedObject(BridgeWorkspaceLifecycle.listGenerators());
        } catch (Exception e) {
            return completedError("Failed to list generators: " + e.getMessage());
        }
    }
}
