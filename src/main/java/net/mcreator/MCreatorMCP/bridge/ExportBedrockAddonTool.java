package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class ExportBedrockAddonTool extends MCreatorMcpTool<ExportBedrockAddonTool.Args> {

    public static class Args {
        @SchemaDescription("Output .mcaddon path outside the workspace folder")
        public String outputPath;
        @SchemaDescription("Replace an existing output Bedrock addon archive (default false)")
        @Nullable public Boolean overwrite;
    }

    public ExportBedrockAddonTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_export_bedrock_addon";
    }

    @Override public String getDescription() {
        return "Exports a Bedrock addon workspace as a validated .mcaddon containing nested canonical resource-pack and behavior-pack .mcpack archives. Validates addon-generator support, distinct canonical pack roots, manifest structure/module types/versions, and the behavior pack's dependency on the resource pack before writing atomically.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeExportPackaging.exportBedrockAddon(mcreator.getWorkspace(),
                    input.outputPath, input.overwrite != null && input.overwrite);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to export Bedrock addon: " + e.getMessage());
        }
    }
}
