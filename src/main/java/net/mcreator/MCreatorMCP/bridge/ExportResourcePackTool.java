package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class ExportResourcePackTool extends MCreatorMcpTool<ExportResourcePackTool.Args> {

    public static class Args {
        @SchemaDescription("Output .zip path outside the workspace folder")
        public String outputPath;
        @SchemaDescription("Replace an existing output ZIP (default false)")
        @Nullable public Boolean overwrite;
    }

    public ExportResourcePackTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_export_resource_pack";
    }

    @Override public String getDescription() {
        return "Exports the selected workspace's generated resource-pack content as a validated ZIP. Java mod workspaces include pack metadata and assets; pure resource-pack and Bedrock addon generators export their canonical resource-pack roots.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeExportPackaging.exportResourcePack(mcreator.getWorkspace(),
                    input.outputPath, input.overwrite != null && input.overwrite);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to export resource pack: " + e.getMessage());
        }
    }
}
