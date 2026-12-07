package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.McpSchema;
import net.mcreator.io.mcp.tool.McpTool;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Read-only bridge health/metadata tool registered into MCreator's built-in MCP server.
 */
public class ExtensionInfoTool extends McpTool<ExtensionInfoTool.Args> {

    public static class Args {
    }

    private final Supplier<MCreator> currentMCreator;
    private final String extensionVersion;
    private final Supplier<Integer> legacyHttpPort;

    public ExtensionInfoTool(Supplier<MCreator> currentMCreator, String extensionVersion,
            Supplier<Integer> legacyHttpPort) {
        super(Args.class);
        this.currentMCreator = currentMCreator;
        this.extensionVersion = extensionVersion;
        this.legacyHttpPort = legacyHttpPort;
    }

    @Override public String getName() {
        return "mcpext_extension_info";
    }

    @Override public String getDescription() {
        return "Reports MCreatorMCP Extension bridge status, including whether MCreator has a workspace selected for built-in MCP use.";
    }

    @Override public McpSchema.ToolAnnotations getAnnotations() {
        return new McpSchema.ToolAnnotations(null, true, false);
    }

    @Override protected CompletableFuture<ToolResult> call(Args input) {
        MCreator selected = currentMCreator.get();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("extension", "MCreatorMCP Extension");
        result.put("extensionVersion", extensionVersion);
        result.put("bridgeEndpoint", "builtin-mcp");
        result.put("legacyHttpEndpoint", "http://localhost:" + legacyHttpPort.get() + "/mcp");
        result.put("workspaceSelected", selected != null);
        if (selected != null) {
            result.put("workspaceName", selected.getWorkspace().getWorkspaceSettings().getModName());
            result.put("workspaceModId", selected.getWorkspace().getWorkspaceSettings().getModID());
            result.put("elementCount", selected.getWorkspace().getModElements().size());
        }
        return completedObject(result);
    }
}
