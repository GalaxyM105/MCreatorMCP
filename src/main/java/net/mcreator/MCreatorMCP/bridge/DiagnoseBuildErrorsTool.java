package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.io.FileNotFoundException;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Typed log diagnostics tool exposed through MCreator's built-in MCP server.
 */
public class DiagnoseBuildErrorsTool extends MCreatorMcpTool<DiagnoseBuildErrorsTool.Args> {

    public static class Args {
        public enum LogName {
            LATEST, DEBUG, GRADLE, CLIENT
        }

        @SchemaDescription("Workspace run log to scan. Defaults to LATEST.")
        @Nullable public LogName logName;

        @SchemaDescription("Number of log lines to scan, from 1 to 1000. Defaults to 200.")
        @Nullable public Integer lines;
    }

    public DiagnoseBuildErrorsTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_diagnose_build_errors";
    }

    @Override public String getDescription() {
        return "Scans a recent workspace run/build log and returns categorized errors with suggested fixes for the workspace selected for MCP use.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        String logName = input.logName == null ? "latest" : input.logName.name().toLowerCase(Locale.ROOT);
        int lines = input.lines == null ? 200 : Math.max(1, Math.min(1000, input.lines));
        try {
            Map<String, Object> result = BridgeDiagnostics.diagnoseBuildErrors(
                    mcreator.getWorkspace(), logName, lines);
            return completedObject(result);
        } catch (FileNotFoundException e) {
            return completedError(e.getMessage());
        }
    }
}
