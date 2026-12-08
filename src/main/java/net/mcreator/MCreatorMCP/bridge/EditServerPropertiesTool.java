package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class EditServerPropertiesTool extends MCreatorMcpTool<EditServerPropertiesTool.Args> {

    public static class Args {
        @SchemaDescription("Map of server.properties keys to string values. Existing comments and unrelated keys are preserved unless replace is true. Values are not echoed in the result.")
        @Nullable public Map<String, String> properties;
        @SchemaDescription("Replace the whole server.properties instead of merging; defaults to false")
        @Nullable public Boolean replace;
    }

    public EditServerPropertiesTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_edit_server_properties";
    }

    @Override public String getDescription() {
        return "Merges or replaces run/server.properties with key/value validation, comment preservation, duplicate-key cleanup, atomic writes, and secret-safe result metadata.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeProjectConfiguration.editServerProperties(mcreator,
                    input.properties, input.replace);
            return completedObject(result);
        } catch (IllegalArgumentException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to edit server properties: " + e.getMessage());
        }
    }
}
