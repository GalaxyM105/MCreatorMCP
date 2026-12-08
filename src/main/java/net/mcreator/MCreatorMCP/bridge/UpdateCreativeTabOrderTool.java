package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.lang.reflect.InvocationTargetException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class UpdateCreativeTabOrderTool extends MCreatorMcpTool<UpdateCreativeTabOrderTool.Args> {

    public static class Args {
        @SchemaDescription("Custom creative tab element name. CUSTOM: prefixes are accepted but not required.")
        public String tabName;
        @SchemaDescription("Replacement ordered element names for this tab. Every element must already be assigned to the tab in its element definition. A nonempty order must include every assigned element that produces creative-tab items. An empty array clears the ordering override.")
        public List<String> elementNames;
    }

    public UpdateCreativeTabOrderTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_update_creative_tab_order";
    }

    @Override public String getDescription() {
        return "Sets or clears the explicit element ordering override for a custom creative tab using MCreator's canonical CreativeTabsOrder semantics. Element tab membership must be changed with the canonical mod element definition editor first.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeWorkspaceMetadata.updateCreativeTabOrder(mcreator, input.tabName,
                    input.elementNames);
            return completedObject(result);
        } catch (InvocationTargetException e) {
            return completedError(e.getCause() == null ? e.getMessage() : e.getCause().getMessage());
        } catch (IllegalArgumentException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to update creative tab order");
        } catch (Exception e) {
            return completedError("Failed to update creative tab order: " + e.getMessage());
        }
    }
}
