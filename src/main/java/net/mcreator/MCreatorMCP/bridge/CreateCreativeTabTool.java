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

public class CreateCreativeTabTool extends MCreatorMcpTool<CreateCreativeTabTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new creative tab element")
        public String elementName;
        @SchemaDescription("Display name shown in the creative inventory. Defaults to the element name split into words")
        @Nullable public String displayName;
        @SchemaDescription("Concrete item or item-form block used as the tab icon. Accepts datalist keys, vanilla minecraft IDs, or workspace custom item/block elements. Defaults to Blocks.STONE#0")
        @Nullable public String icon;
        @SchemaDescription("Whether the tab includes a search bar. Defaults to false")
        @Nullable public Boolean showSearch;
        @SchemaDescription("Whether the tab hides its title. Defaults to false")
        @Nullable public Boolean hideTitle;
        @SchemaDescription("Optional existing item-producing block/item elements to assign to this tab in the supplied order, up to 32 entries")
        @Nullable public List<String> initialElements;
    }

    public CreateCreativeTabTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_creative_tab";
    }

    @Override public String getDescription() {
        return "Creates a configurable custom creative inventory tab through MCreator's canonical schema-driven element pipeline. It validates generator tab support, collision-free element names, display text, concrete generator-supported icon references, initial content element compatibility, generated localization collisions, and stale creative-tab ordering metadata before mutation. The helper stores the tab through canonical generated JSON, optionally assigns existing item-producing elements canonically in the supplied order, verifies localization/shared creative-tab registration output semantically when initial contents make the tab registered, and rolls back created or modified state atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeCreativeTab.createCreativeTab(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create creative tab");
        } catch (Exception e) {
            return completedError("Failed to create creative tab: " + e.getMessage());
        }
    }
}
