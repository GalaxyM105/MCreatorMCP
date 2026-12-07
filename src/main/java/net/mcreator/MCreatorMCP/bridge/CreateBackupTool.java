package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateBackupTool extends MCreatorMcpTool<CreateBackupTool.Args> {

    public static class Args {
        @SchemaDescription("Human-readable backup label. Omit for a timestamped MCP backup label.")
        @Nullable public String backupName;
    }

    public CreateBackupTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_backup";
    }

    @Override public String getDescription() {
        return "Creates a synchronous local-history backup checkpoint for the workspace selected for MCP use.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBackupHistory.createBackup(mcreator.getWorkspace(), input.backupName);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed: " + e.getMessage());
        }
    }
}
