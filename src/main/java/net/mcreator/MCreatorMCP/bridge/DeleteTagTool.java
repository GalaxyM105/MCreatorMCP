package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.lang.reflect.InvocationTargetException;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class DeleteTagTool extends MCreatorMcpTool<DeleteTagTool.Args> {

    public static class Args {
        @SchemaDescription("Tag type such as BLOCKS, ITEMS, ENTITIES, BIOMES, FUNCTIONS, or another writable upstream tag type.")
        public String tagType;
        @SchemaDescription("Exact tag resource path to delete, for example mod:example_tag or minecraft:example_tag. A path without a namespace defaults to minecraft. If a legacy exact workspace-modID key exists, it is preferred over the canonical mod alias.")
        public String tagResourcePath;
    }

    public DeleteTagTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_delete_tag";
    }

    @Override public String getDescription() {
        return "Deletes an existing workspace tag through MCreator's canonical workspace removal path, including its generated tag file when present. Tags containing generator-managed entries are protected. It does not duplicate the upstream tag create/update tool.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeWorkspaceMetadata.deleteTag(mcreator, input.tagType,
                    input.tagResourcePath);
            return completedObject(result);
        } catch (InvocationTargetException e) {
            return completedError(e.getCause() == null ? e.getMessage() : e.getCause().getMessage());
        } catch (IllegalArgumentException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to delete tag");
        } catch (Exception e) {
            return completedError("Failed to delete tag: " + e.getMessage());
        }
    }
}
