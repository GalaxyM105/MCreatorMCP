package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateKeybindTool extends MCreatorMcpTool<CreateKeybindTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new key binding element")
        public String elementName;
        @SchemaDescription("Keybuttons datalist key such as G, R, SPACE, ENTER, F5, MOUSELEFT, MOUSERIGHT, or MOUSEMIDDLE; input is case-insensitive")
        public String triggerKey;
        @SchemaDescription("Human-readable controls-menu label. Defaults to a readable form of elementName")
        @Nullable public String keyBindingName;
        @SchemaDescription("Built-in controls category (movement, misc, multiplayer, gameplay, inventory, creative, spectator, debug) or a lowercase custom category using letters, digits, and underscores. Defaults to misc")
        @Nullable public String category;
        @SchemaDescription("Optional existing non-returning procedure element to run when the key is pressed. It may use x/y/z/world/entity dependencies")
        @Nullable public String onKeyPressed;
        @SchemaDescription("Optional existing non-returning procedure element to run when the key is released. It may use x/y/z/world/entity/pressedms dependencies")
        @Nullable public String onKeyReleased;
        @SchemaDescription("Optional single server command to run at the player position when the key is pressed. The helper creates a canonical execute-command procedure automatically; cannot combine with onKeyPressed")
        @Nullable public String pressCommand;
        @SchemaDescription("Optional single server command to run at the player position when the key is released. The helper creates a canonical execute-command procedure automatically; cannot combine with onKeyReleased")
        @Nullable public String releaseCommand;
        @SchemaDescription("Optional CamelCase procedure element name used for pressCommand. Defaults to <elementName>Press")
        @Nullable public String pressProcedureName;
        @SchemaDescription("Optional CamelCase procedure element name used for releaseCommand. Defaults to <elementName>Release")
        @Nullable public String releaseProcedureName;
    }

    public CreateKeybindTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_keybind";
    }

    @Override public String getDescription() {
        return "Creates a configurable key binding through MCreator's canonical schema-driven element pipeline. It validates generator support, trigger-key datalist mappings, built-in or Java-safe custom categories, existing procedure return/dependency compatibility, command/procedure input exclusivity, generated procedure-name collisions, and generated-output collisions before mutation. Optional press/release server commands are compiled into canonical execute-command procedure elements. The helper stores and regenerates through canonical generated JSON, verifies element, shared key-mapping registration, localization, and generated outputs, and rolls back all created elements atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeKeybind.createKeybind(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create key binding");
        } catch (Exception e) {
            return completedError("Failed to create key binding: " + e.getMessage());
        }
    }
}
