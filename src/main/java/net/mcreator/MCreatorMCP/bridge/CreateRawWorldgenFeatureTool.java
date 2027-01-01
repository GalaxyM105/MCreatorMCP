package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import java.util.function.Supplier;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class CreateRawWorldgenFeatureTool extends MCreatorMcpTool<CreateRawWorldgenFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("Name for the injected placement, normalized to snake_case file names")
        public String name;
        @SchemaDescription("Vanilla worldgen feature type to inject: monster_room (dungeon with spawner and loot chests), fossil_coal, fossil_diamonds, or ice_spike. These types are not templated by the generator; the placed feature references the vanilla feature directly")
        public String featureType;
        @SchemaDescription("Placement count per chunk (mutually exclusive with rarity). Defaults to the vanilla value for the type: monster_room 10, ice_spike 3")
        @Nullable public Integer count;
        @SchemaDescription("Rarity filter chance, 1 in N chunks (mutually exclusive with count). Defaults to the vanilla value for the type: fossils 64")
        @Nullable public Integer rarity;
        @SchemaDescription("Minimum absolute placement height. Default 0. Forces height-range placement; omitting both heights uses the vanilla per-type height behavior (uniform up to below-top 0, or the motion-blocking heightmap for ice spikes)")
        @Nullable public Integer minHeight;
        @SchemaDescription("Maximum absolute placement height. Default below-top 0")
        @Nullable public Integer maxHeight;
        @SchemaDescription("Optional biome restrictions as a list of biome references (vanilla ids such as minecraft:plains or plains, or CUSTOM:<biome element name>). Omit for generation in any biome")
        @Nullable public List<String> biomes;
    }

    public CreateRawWorldgenFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override
    public String getName() {
        return "mcpext_create_raw_worldgen_feature";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override
    public String getDescription() {
        return "Inject a canonical vanilla worldgen feature the generator does not template (monster room dungeons, "
                + "coal/diamond fossils, ice spikes) into biomes through a mod-namespace placed feature with controlled "
                + "count/rarity/height plus a NeoForge biome modifier attachment. The written outputs are verified "
                + "semantically after writing. All-or-nothing with automatic rollback on failure; rejected on non-NeoForge generators "
                + "without NeoForge biome modifier support.";
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeRawWorldgen.createRawWorldgenFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create raw worldgen feature: " + e.getMessage());
        }
    }
}
