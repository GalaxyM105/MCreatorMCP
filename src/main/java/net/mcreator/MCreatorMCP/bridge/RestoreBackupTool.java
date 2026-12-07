package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class RestoreBackupTool extends MCreatorMcpTool<RestoreBackupTool.Args> {

    public static class Args {
        @SchemaDescription("Exact checkpoint name, exact hash, partial checkpoint name, or latest. Defaults to latest.")
        @Nullable public String backupName;
    }

    public RestoreBackupTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_restore_backup";
    }

    @Override public String getDescription() {
        return "Restores the workspace selected for MCP use to a local-history checkpoint. This rewrites workspace files to the checkpoint state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBackupHistory.restoreBackup(mcreator.getWorkspace(), input.backupName);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed: " + e.getMessage());
        }
    }
}
