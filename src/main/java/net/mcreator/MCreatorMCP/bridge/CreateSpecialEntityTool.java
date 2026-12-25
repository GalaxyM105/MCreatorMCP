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

public class CreateSpecialEntityTool extends MCreatorMcpTool<CreateSpecialEntityTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new special entity element")
        public String elementName;
        @SchemaDescription("Special entity type: Boat, ChestBoat, Raft, or ChestRaft. Defaults to Boat, or is inferred from element names ending in Chest Boat/Raft or Raft")
        @Nullable public String entityType;
        @SchemaDescription("Human-readable entity/item display name. Defaults to a readable form of elementName, using MCreator's boat-with-chest wording for chest variants")
        @Nullable public String displayName;
        @SchemaDescription("Optional existing workspace entity texture without .png. Boat/Raft textures must be 128x64 pixels; ChestBoat/ChestRaft textures must be 128x128 pixels. If omitted, a deterministic colored texture is generated")
        @Nullable public String entityTexture;
        @SchemaDescription("Optional existing square workspace item texture without .png. If omitted, a deterministic boat item icon is generated")
        @Nullable public String itemTexture;
        @SchemaDescription("Primary generated-texture color as #RRGGBB. Used only when either texture is generated")
        @Nullable public String primaryColor;
        @SchemaDescription("Secondary generated-texture accent color as #RRGGBB. Used only when either texture is generated")
        @Nullable public String secondaryColor;
        @SchemaDescription("Optional single creative tab key. Defaults to TOOLS; mutually exclusive with creativeTabs")
        @Nullable public String creativeTab;
        @SchemaDescription("Optional creative tab keys, up to 16 entries. Use an empty array for no tab; mutually exclusive with creativeTab")
        @Nullable public List<String> creativeTabs;
        @SchemaDescription("Rarity: COMMON, UNCOMMON, RARE, or EPIC. Defaults to COMMON")
        @Nullable public String rarity;
        @SchemaDescription("Optional existing non-returning procedure element run every boat tick. It may require x/y/z/world/entity dependencies")
        @Nullable public String onTickUpdate;
        @SchemaDescription("Optional existing non-returning procedure element run when a player collides with the boat. It may require x/y/z/world/entity/sourceentity dependencies")
        @Nullable public String onPlayerCollidesWith;
    }

    public CreateSpecialEntityTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_special_entity";
    }

    @Override public String getDescription() {
        return "Creates a configurable canonical boat, chest boat, raft, or chest raft through MCreator's schema-driven special-entity pipeline. It validates generator support, entity type, display text, rarity, creative tabs, exact entity/item texture requirements, procedure dependencies, registry/output/texture-copy collisions, optionally generates deterministic textures, stores and regenerates through canonical generated JSON/tag/localization output, verifies element and shared registration output semantically, and rolls back atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeSpecialEntity.createSpecialEntity(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create special entity");
        } catch (Exception e) {
            return completedError("Failed to create special entity: " + e.getMessage());
        }
    }
}
