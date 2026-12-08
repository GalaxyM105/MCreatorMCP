package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;
import net.mcreator.workspace.elements.VariableType;

import javax.annotation.Nullable;
import java.lang.reflect.InvocationTargetException;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class UpdateVariableTool extends MCreatorMcpTool<UpdateVariableTool.Args> {

    public static class Args {
        @SchemaDescription("Exact name of the existing workspace variable to update.")
        public String variableName;
        @SchemaDescription("Optional replacement variable type supported by the current generator. Changing type resets the initial value unless initialValue is supplied.")
        @Nullable public String variableType;
        @SchemaDescription("Optional replacement variable scope. LOCAL is not valid for workspace variables.")
        @Nullable public VariableType.Scope variableScope;
        @SchemaDescription("Optional replacement initial value. Logic values use true/false, numbers use finite numeric text, directions use direction names, and strings use raw text.")
        @Nullable public String initialValue;
    }

    public UpdateVariableTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_update_variable";
    }

    @Override public String getDescription() {
        return "Updates an existing workspace variable in the workspace selected for MCP use with upstream-compatible type, scope, and initial-value validation. It does not duplicate the upstream variable add/remove tool.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeWorkspaceMetadata.updateVariable(mcreator, input.variableName,
                    input.variableType, input.variableScope, input.initialValue);
            return completedObject(result);
        } catch (InvocationTargetException e) {
            return completedError(e.getCause() == null ? e.getMessage() : e.getCause().getMessage());
        } catch (IllegalArgumentException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to update variable");
        } catch (Exception e) {
            return completedError("Failed to update variable: " + e.getMessage());
        }
    }
}
