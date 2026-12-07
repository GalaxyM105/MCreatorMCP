package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.McpSchema;
import net.mcreator.io.mcp.tool.McpTool;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.plugin.Plugin;
import net.mcreator.plugin.PluginLoader;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class ListInstalledPluginsTool extends McpTool<ListInstalledPluginsTool.Args> {

    public static class Args {
    }

    public ListInstalledPluginsTool() {
        super(Args.class);
    }

    @Override public String getName() {
        return "mcpext_list_installed_plugins";
    }

    @Override public String getDescription() {
        return "Lists installed MCreator plugins with IDs, versions, and metadata. This is application-level metadata and does not require a selected workspace.";
    }

    @Override public McpSchema.ToolAnnotations getAnnotations() {
        return new McpSchema.ToolAnnotations(null, true, false);
    }

    @Override protected CompletableFuture<ToolResult> call(Args input) {
        try {
            List<Map<String, Object>> plugins = new ArrayList<>();
            for (Plugin plugin : PluginLoader.INSTANCE.getPlugins()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", plugin.getID());
                item.put("builtin", plugin.isBuiltin());
                item.put("version", plugin.getPluginVersion());
                if (plugin.getInfo() != null) {
                    item.put("name", plugin.getInfo().getName());
                    item.put("author", plugin.getInfo().getAuthor());
                    item.put("description", plugin.getInfo().getDescription());
                }
                plugins.add(item);
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("pluginCount", plugins.size());
            result.put("plugins", plugins);
            return completedObject(result);
        } catch (Exception e) {
            return completedError("Failed to list installed plugins: " + e.getMessage());
        }
    }
}
