package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.McpSchema;
import net.mcreator.io.mcp.tool.McpTool;
import net.mcreator.io.mcp.tool.ToolResult;

import java.util.concurrent.CompletableFuture;

public class GeneratorSwitchStatusTool extends McpTool<GeneratorSwitchStatusTool.Args> {

    public static class Args {
    }

    public GeneratorSwitchStatusTool() {
        super(Args.class);
    }

    @Override public String getName() {
        return "mcpext_generator_switch_status";
    }

    @Override public String getDescription() {
        return "Returns the current or most recent mcpext_switch_generator operation status, including stage, completion, final result, and error details when available. Unlike workspace mutation tools, this remains callable while generator setup is running.";
    }

    @Override public McpSchema.ToolAnnotations getAnnotations() {
        return new McpSchema.ToolAnnotations(null, true, null);
    }

    @Override protected CompletableFuture<ToolResult> call(Args input) {
        return completedObject(BridgeGeneratorSwitching.getStatus());
    }
}
