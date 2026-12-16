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

public class CreateMcfunctionTool extends MCreatorMcpTool<CreateMcfunctionTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new function element")
        public String elementName;
        @SchemaDescription("Optional lowercase function resource path without namespace or .mcfunction. May contain '/' subfolders; defaults to the snake_case element name")
        @Nullable public String functionName;
        @SchemaDescription("Command lines without leading '/'. Blank lines and comments are allowed, but at least one executable command line is required")
        public List<String> commands;
    }

    public CreateMcfunctionTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_mcfunction";
    }

    @Override public String getDescription() {
        return "Creates a Minecraft function through MCreator's canonical Function element and schema-driven validation/generation pipeline. It validates the resource path, command lines, generator support, element/resource collisions, stale output collisions, canonical generated output, and rolls the new element back if creation or verification fails.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeMcfunction.createMcfunction(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create mcfunction");
        } catch (Exception e) {
            return completedError("Failed to create mcfunction: " + e.getMessage());
        }
    }
}
