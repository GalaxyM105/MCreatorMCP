package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.mcreator.io.mcp.protocol.McpSchema;
import net.mcreator.io.mcp.tool.McpTool;
import net.mcreator.io.mcp.tool.ToolResult;

import java.io.File;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class ListRecentWorkspacesTool extends McpTool<ListRecentWorkspacesTool.Args> {

    public static class Args {
    }

    public ListRecentWorkspacesTool() {
        super(Args.class);
    }

    @Override public String getName() {
        return "mcpext_list_recent_workspaces";
    }

    @Override public String getDescription() {
        return "Lists recently opened MCreator workspaces. This is application-level metadata and does not require a selected workspace.";
    }

    @Override public McpSchema.ToolAnnotations getAnnotations() {
        return new McpSchema.ToolAnnotations(null, true, false);
    }

    @Override protected CompletableFuture<ToolResult> call(Args input) {
        File recent = new File(System.getProperty("user.home"), ".mcreator/recentworkspaces");
        if (!recent.isFile()) {
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("workspaceCount", 0);
            empty.put("workspaces", Collections.emptyList());
            return completedObject(empty);
        }
        try {
            Type type = new TypeToken<Map<String, Object>>() {}.getType();
            Map<String, Object> parsed = new Gson().fromJson(Files.readString(recent.toPath()), type);
            Object rawList = parsed == null ? null : parsed.get("list");
            List<?> workspaces = rawList instanceof List<?> list ? list : Collections.emptyList();
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("workspaceCount", workspaces.size());
            result.put("workspaces", workspaces);
            return completedObject(result);
        } catch (Exception e) {
            return completedError("Could not read recent workspaces: " + e.getMessage());
        }
    }
}
