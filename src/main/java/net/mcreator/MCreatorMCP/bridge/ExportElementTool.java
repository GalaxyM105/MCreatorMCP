package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class ExportElementTool extends MCreatorMcpTool<ExportElementTool.Args> {

    public static class Args {
        @SchemaDescription("Name of the mod element to export")
        public String elementName;
        @SchemaDescription("Output .json path for the canonical MCreator element definition")
        public String outputPath;
        @SchemaDescription("Replace an existing output file (default false)")
        @Nullable public Boolean overwrite;
    }

    public ExportElementTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_export_element";
    }

    @Override public String getDescription() {
        return "Exports one unlocked generated mod element from the workspace selected for MCP use as canonical MCreator generatable-element JSON; code-locked elements are rejected because portable JSON cannot represent manual code edits.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeElementLifecycle.exportElement(mcreator, input.elementName,
                    input.outputPath, input.overwrite != null && input.overwrite);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to export element: " + e.getMessage());
        }
    }
}
