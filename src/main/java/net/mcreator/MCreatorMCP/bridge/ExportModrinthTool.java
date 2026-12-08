package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class ExportModrinthTool extends MCreatorMcpTool<ExportModrinthTool.Args> {

    public static class Args {
        @SchemaDescription("Output .mrpack path outside the workspace folder")
        public String outputPath;
        @SchemaDescription("Optional modpack summary, at most 256 characters")
        @Nullable public String summary;
        @SchemaDescription("Replace an existing output .mrpack (default false)")
        @Nullable public Boolean overwrite;
    }

    public ExportModrinthTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_export_modrinth";
    }

    @Override public String getDescription() {
        return "Exports the latest built mod JAR as a Modrinth-compatible .mrpack with validated metadata, loader/Minecraft dependencies, atomic output replacement, and checksums.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeExportPackaging.exportModrinth(mcreator.getWorkspace(),
                    input.outputPath, input.summary, input.overwrite != null && input.overwrite);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to export Modrinth pack: " + e.getMessage());
        }
    }
}
