package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Typed single-element validation tool exposed through MCreator's built-in MCP server.
 */
public class ValidateElementTool extends MCreatorMcpTool<ValidateElementTool.Args> {

    public static class Args {
        @SchemaDescription("Exact name of the mod element to validate.")
        public String elementName;
    }

    public ValidateElementTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_validate_element";
    }

    @Override public String getDescription() {
        return "Validates one mod element in the workspace selected for MCP use, applies MCreator safe automatic corrections where available, and returns structured warnings.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeDiagnostics.validateElement(mcreator.getWorkspace(), input.elementName);
            return completedObject(result);
        } catch (IllegalArgumentException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to validate element: " + e.getMessage());
        }
    }
}
