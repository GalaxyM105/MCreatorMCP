package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class SetLocalizationTool extends MCreatorMcpTool<SetLocalizationTool.Args> {

    public static class Args {
        @SchemaDescription("Localization key, such as item.compat20263.compat_stone.")
        public String key;

        @SchemaDescription("Localized text value. An empty string is allowed.")
        public String value;

        @SchemaDescription("Optional existing locale to update. Omit or use en_us for MCreator's canonical default-localization behavior.")
        @Nullable public String language;
    }

    public SetLocalizationTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_set_localization";
    }

    @Override public String getDescription() {
        return "Sets a localization string in the workspace selected for MCP use, using MCreator canonical default-locale propagation unless a specific existing locale is supplied.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeLocalization.setLocalization(mcreator.getWorkspace(), input.key, input.value, input.language);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to set localization: " + e.getMessage());
        }
    }
}
