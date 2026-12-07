package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class GetLocalizationsTool extends MCreatorMcpTool<GetLocalizationsTool.Args> {

    public static class Args {
        @SchemaDescription("Optional locale such as en_us. Omit to return all workspace localizations.")
        @Nullable public String language;
    }

    public GetLocalizationsTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_get_localizations";
    }

    @Override public String getDescription() {
        return "Reads workspace localization strings for one locale or all locales in the workspace selected for MCP use.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return true;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeLocalization.getLocalizations(mcreator.getWorkspace(), input.language);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to get localizations: " + e.getMessage());
        }
    }
}
