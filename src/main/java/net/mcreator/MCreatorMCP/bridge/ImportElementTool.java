package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class ImportElementTool extends MCreatorMcpTool<ImportElementTool.Args> {

    public static class Args {
        @SchemaDescription("Path to a canonical MCreator element JSON export containing _fv, _type, and definition")
        public String inputPath;
        @SchemaDescription("Optional CamelCase name for the imported element. Defaults to the definition name or file name.")
        @Nullable public String newName;
    }

    public ImportElementTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_import_element";
    }

    @Override public String getDescription() {
        return "Imports one canonical MCreator element JSON export into the workspace selected for MCP use, validates it through MCreator's element UI pipeline, generates it, and rejects duplicate names.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeElementLifecycle.importElement(mcreator, input.inputPath, input.newName);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to import element: " + e.getMessage());
        }
    }
}
