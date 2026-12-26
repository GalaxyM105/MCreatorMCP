package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateGameRuleTool extends MCreatorMcpTool<CreateGameRuleTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new game-rule element")
        public String elementName;
        @SchemaDescription("Display name shown for the game rule. Defaults to a readable form of elementName")
        @Nullable public String displayName;
        @SchemaDescription("Non-empty game-rule description shown in the game-rule UI. Defaults to displayName")
        @Nullable public String description;
        @SchemaDescription("Game-rule category: PLAYER, UPDATES, CHAT, DROPS, MISC, MOBS, or SPAWNING. Defaults to MISC")
        @Nullable public String category;
        @SchemaDescription("Game-rule type: Logic or Number. Defaults to Number unless exactly one matching defaultValue input is supplied")
        @Nullable public String type;
        @SchemaDescription("Default boolean value for a Logic game rule. Cannot be combined with defaultValueNumber")
        @Nullable public Boolean defaultValueLogic;
        @SchemaDescription("Default integer value for a Number game rule. Cannot be combined with defaultValueLogic")
        @Nullable public Integer defaultValueNumber;
    }

    public CreateGameRuleTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_game_rule";
    }

    @Override public String getDescription() {
        return "Creates a configurable boolean or integer game rule through MCreator's canonical schema-driven element pipeline. It validates generator game-rule support, canonical type/category/default values, resource/localization/shared-output collisions, canonical generated game-rule registration and localization output before completion, and rolls back atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeGameRule.createGameRule(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create game rule");
        } catch (Exception e) {
            return completedError("Failed to create game rule: " + e.getMessage());
        }
    }
}
