package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class DeleteModelTool extends MCreatorMcpTool<DeleteModelTool.Args> {

    public static class Args {
        @SchemaDescription("Exact canonical model resource or Java class name. A matching .json, .obj, .java, .geo.json, or .mcm suffix may be included")
        public String modelName;
        @SchemaDescription("Optional model type used to disambiguate duplicate resource names: json, obj, java, bedrock, or mcreator")
        @Nullable public String modelType;
        @SchemaDescription("Delete even when canonical/conservative references or user-modified generated model copies are found. Omitted/false rejects deletion before mutation")
        @Nullable public Boolean force;
    }

    public DeleteModelTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_delete_model";
    }

    @Override public String getDescription() {
        return "Deletes a workspace model through canonical model-resource resolution after validating the complete resource file set, including OBJ MTL, texture-mapping companions, and exact generator-declared model copies, plus writability, canonical element usages, serialized references, and generated/locked-source references. Referenced models or user-modified generated JSON, OBJ, Java, or Bedrock copies are rejected unless force=true, and byte snapshots of the complete resource set are restored if deletion fails.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeAssetLifecycle.deleteModel(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to delete model: " + e.getMessage());
        }
    }
}
