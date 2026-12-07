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

public class SearchAndReplaceTool extends MCreatorMcpTool<SearchAndReplaceTool.Args> {

    public static class Args {
        @SchemaDescription("Literal text or regular expression to find. Must not be empty.")
        public String search;
        @SchemaDescription("Replacement text. May be empty. Regex replacements support Java Matcher group references such as $1.")
        public String replacement;
        @SchemaDescription("Treat search as a Java regular expression (default false).")
        @Nullable public Boolean useRegex;
        @SchemaDescription("Also replace matches in localization values, without changing localization keys (default false).")
        @Nullable public Boolean localizations;
        @SchemaDescription("Optional exact element names to scan. Omit to scan all generatable elements.")
        @Nullable public List<String> elementNames;
        @SchemaDescription("Preview matches without changing elements or localizations (default false).")
        @Nullable public Boolean dryRun;
    }

    public SearchAndReplaceTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_search_and_replace";
    }

    @Override public String getDescription() {
        return "Safely searches and replaces text in generatable element definitions and optionally localization values using canonical UI validation/generation with per-element rollback. Identity fields, XML-serialized Blockly fields, unsupported custom elements, and locked elements are protected.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBatchLifecycle.searchAndReplace(mcreator, input.search,
                    input.replacement, Boolean.TRUE.equals(input.useRegex), Boolean.TRUE.equals(input.localizations),
                    input.elementNames, Boolean.TRUE.equals(input.dryRun));
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to search and replace: " + e.getMessage());
        }
    }
}
