package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CompareElementVersionsTool extends MCreatorMcpTool<CompareElementVersionsTool.Args> {

    public static class Args {
        @SchemaDescription("Exact mod element name to compare.")
        public String elementName;

        @SchemaDescription("First version: current, latest, exact checkpoint hash, exact checkpoint name, or partial checkpoint name. Defaults to current.")
        @Nullable public String version1;

        @SchemaDescription("Second version: current, latest, exact checkpoint hash, exact checkpoint name, or partial checkpoint name. Defaults to latest local-history checkpoint.")
        @Nullable public String version2;
    }

    public CompareElementVersionsTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_compare_element_versions";
    }

    @Override public String getDescription() {
        return "Compares one mod element, including workspace metadata and its stored element definition, between current state and local-history checkpoints.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return true;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBackupHistory.compareElementVersions(mcreator.getWorkspace(), input.elementName, input.version1, input.version2);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed: " + e.getMessage());
        }
    }
}
