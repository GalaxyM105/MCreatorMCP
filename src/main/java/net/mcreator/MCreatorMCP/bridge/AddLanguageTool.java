package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class AddLanguageTool extends MCreatorMcpTool<AddLanguageTool.Args> {

    public static class Args {
        @SchemaDescription("Locale to add, such as en_us, pt_br, or zh_cn.")
        public String languageCode;

        @SchemaDescription("Existing locale to copy initial translations from. Defaults to en_us.")
        @Nullable public String copyFrom;
    }

    public AddLanguageTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_add_language";
    }

    @Override public String getDescription() {
        return "Adds a supported localization locale to the workspace selected for MCP use, copying initial keys from an existing locale.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeLocalization.addLanguage(mcreator.getWorkspace(), input.languageCode, input.copyFrom);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to add language: " + e.getMessage());
        }
    }
}
