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

public class CreateNaturalSpawnTool extends MCreatorMcpTool<CreateNaturalSpawnTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new living entity element")
        public String elementName;
        @SchemaDescription("Imported workspace entity texture name, with or without the .png suffix")
        public String texture;
        @SchemaDescription("Built-in model name such as Biped or Spider, or an imported compatible Java model name; Default is accepted as Biped. Built-in selections apply MCreator's model hitbox dimensions")
        @Nullable public String model;
        @SchemaDescription("AI base: (none), Bat, Blaze, Chicken, Cow, Creeper, Enderman, Horse, IronGolem, MagmaCube, Ocelot, Pig, Skeleton, Slime, Spider, Squid, Villager, Witch, Wolf, or Zombie. Providing one enables AI")
        @Nullable public String aiBase;
        @Nullable public Integer health;
        @SchemaDescription("Natural spawn weight, 1-1000; higher means more frequent. Vanilla zombies use 95-100, rare mobs 1-10. Default 20")
        @Nullable public Integer weight;
        @SchemaDescription("Minimum group size per spawn attempt, 1-128. Default 4")
        @Nullable public Integer minGroupSize;
        @SchemaDescription("Maximum group size per spawn attempt, 1-128; must be at least minGroupSize. Default 4")
        @Nullable public Integer maxGroupSize;
        @SchemaDescription("Spawn category: monster, creature, ambient, axolotls, undergroundWaterCreature, waterCreature, or waterAmbient. Default monster. The misc category is rejected because Minecraft excludes it from the natural spawn cycle, so the mob would never spawn")
        @Nullable public String spawnType;
        @SchemaDescription("Optional biome restrictions as a list of biome references (vanilla ids such as minecraft:plains or plains, or CUSTOM:<biome element name>). Omit for spawning in any biome")
        @Nullable public List<String> biomes;
        @SchemaDescription("Whether the mob despawns when idle far from players, like vanilla monsters. When omitted, defaults to true for the monster category (persistent mobs are excluded from the mob cap, so a persistent monster would break the spawn cycle through unbounded accumulation) and false for other categories")
        @Nullable public Boolean despawnWhenIdle;
        @SchemaDescription("Whether this mob can appear in monster room (dungeon) spawners. Default false")
        @Nullable public Boolean spawnInDungeons;
    }

    public CreateNaturalSpawnTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override
    public String getName() {
        return "mcpext_create_natural_spawn";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override
    public String getDescription() {
        return "Atomically create a living entity preconfigured for natural world spawning: biome-restricted spawn entries "
                + "with weight and group size, spawn category, idle despawn behavior, and optional dungeon spawner "
                + "inclusion. The generated biome modifier output is verified semantically after creation. All-or-nothing "
                + "with automatic rollback on failure; rejected on generators without living entity support.";
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeNaturalSpawn.createNaturalSpawn(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create natural spawn: " + e.getMessage());
        }
    }
}
