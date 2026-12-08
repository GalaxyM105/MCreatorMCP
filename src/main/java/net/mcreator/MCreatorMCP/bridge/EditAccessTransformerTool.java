package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class EditAccessTransformerTool extends MCreatorMcpTool<EditAccessTransformerTool.Args> {

    public static class Args {
        @SchemaDescription("Access transformer lines to write inside MCreator's custom ATs user code block. Comments starting with # are preserved; duplicate non-comment entries are skipped when appending.")
        public List<String> entries;
        @SchemaDescription("Replace only the custom ATs user code block instead of appending missing entries, preserving generated access transformers outside that block; defaults to false")
        @Nullable public Boolean replace;
    }

    public EditAccessTransformerTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_edit_access_transformer";
    }

    @Override public String getDescription() {
        return "Edits src/main/resources/META-INF/accesstransformer.cfg inside MCreator's regeneration-safe custom ATs user code block with entry validation, duplicate skipping, comment preservation, and atomic writes.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeProjectConfiguration.editAccessTransformer(mcreator,
                    input.entries, input.replace);
            return completedObject(result);
        } catch (IllegalArgumentException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to edit access transformer: " + e.getMessage());
        }
    }
}
