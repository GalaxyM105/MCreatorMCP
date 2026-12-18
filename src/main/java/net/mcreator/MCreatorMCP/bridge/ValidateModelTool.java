package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class ValidateModelTool extends MCreatorMcpTool<ValidateModelTool.Args> {

    public static class Args {
        @SchemaDescription("Path to a .json or .obj model file. Relative paths are resolved inside the selected workspace")
        public String sourcePath;
    }

    public ValidateModelTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_validate_model";
    }

    @Override public String getDescription() {
        return "Read-only canonical validation of a JSON or Wavefront OBJ model source. JSON validation checks document structure, parent/resource-location syntax, texture variables and aliases, cuboid bounds, rotations, face directions, UVs, texture references, cullface, and tint indexes. OBJ validation uses the canonical strict Wavefront parser and separately reports simple-cuboid conversion compatibility without modifying the workspace.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return true;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeAssetInspection.validateModel(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to validate model: " + e.getMessage());
        }
    }
}
