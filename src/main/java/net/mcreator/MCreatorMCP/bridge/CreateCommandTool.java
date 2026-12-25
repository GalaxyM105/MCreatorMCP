package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateCommandTool extends MCreatorMcpTool<CreateCommandTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new command element")
        public String elementName;
        @SchemaDescription("Lowercase Brigadier command literal using letters, digits, and underscores. Defaults to the snake_case element name")
        @Nullable public String commandName;
        @SchemaDescription("Command availability type: STANDARD, CLIENTSIDE, SINGLEPLAYER_ONLY, or MULTIPLAYER_ONLY. Defaults to STANDARD")
        @Nullable public String type;
        @SchemaDescription("Permission requirement: No requirement or a numeric level 0 through 4. Defaults to MCreator's restrictive level 4")
        @Nullable public String permissionLevel;
        @SchemaDescription("Optional existing non-returning procedure element to execute. It may use x/y/z/world/entity/arguments dependencies")
        @Nullable public String procedure;
        @SchemaDescription("Optional single server command to execute at the command source position. The helper creates a canonical execute-command procedure automatically; cannot combine with procedure")
        @Nullable public String actionCommand;
        @SchemaDescription("Optional CamelCase procedure element name used for actionCommand. Defaults to <elementName>Action")
        @Nullable public String procedureName;
    }

    public CreateCommandTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_command";
    }

    @Override public String getDescription() {
        return "Creates a configurable basic custom command through MCreator's canonical schema-driven element pipeline. It validates generator command/procedure support, lowercase command-literal and workspace command collisions, availability type, permission level, existing procedure return/dependency compatibility, action/procedure input exclusivity, generated procedure-name collisions, and generated-output collisions before mutation. An optional actionCommand is compiled into a canonical execute-command procedure. The helper stores and regenerates through canonical generated JSON, verifies generated command/procedure Java output semantically, and rolls back all created elements atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeCommand.createCommand(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create command");
        } catch (Exception e) {
            return completedError("Failed to create command: " + e.getMessage());
        }
    }
}
