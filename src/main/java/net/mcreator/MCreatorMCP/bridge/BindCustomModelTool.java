package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class BindCustomModelTool extends MCreatorMcpTool<BindCustomModelTool.Args> {

    public static class Args {
        @SchemaDescription("Existing Block or Item mod element to bind to the model. The element must be unlocked; generator-owned block bases that ignore custom render types are rejected")
        public String elementName;
        @SchemaDescription("Existing canonical model name in the workspace models folder. JSON/OBJ names are lowercase flat resource names without '/' and may omit or include the matching file extension; JAVA names are canonical imported Java model class names and may omit or include .java")
        public String modelName;
        @SchemaDescription("Model type: json, obj, or java. Defaults to json")
        @Nullable public String modelType;
        @SchemaDescription("Texture mapping name for JSON/OBJ models. Defaults to default and must exist in the canonical .textures mapping file; not valid for JAVA models")
        @Nullable public String textureMapping;
    }

    public BindCustomModelTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_bind_custom_model";
    }

    @Override public String getDescription() {
        return "Binds an existing canonical JSON, OBJ, or Java workspace model to an unlocked block or item through the generated-JSON validation/update pipeline. It validates generator model support, canonical model/mapping existence and compatibility, texture references, render targets, and reserved item particle mappings before mutation, then uses canonical render types and checkpointed rollback. It does not import or copy model files; use canonical model import/creation tools for asset creation.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeCustomModelBinding.bindCustomModel(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to bind custom model");
        } catch (Exception e) {
            return completedError("Failed to bind custom model: " + e.getMessage());
        }
    }
}
