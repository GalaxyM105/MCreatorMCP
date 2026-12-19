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

public class CreateBossArenaTool extends MCreatorMcpTool<CreateBossArenaTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase arena structure element name; the default boss name is <arenaName>Boss")
        public String arenaName;
        @SchemaDescription("Imported workspace entity texture name for the boss, with or without the .png suffix")
        public String texture;
        @SchemaDescription("Optional CamelCase boss element name; defaults to <arenaName>Boss")
        @Nullable public String bossName;
        @SchemaDescription("Built-in boss model such as Biped or Spider, or an imported compatible Java model; Default/Biped when omitted")
        @Nullable public String model;
        @SchemaDescription("Odd arena width/depth in blocks from 9 through 41; defaults to 21")
        @Nullable public Integer arenaSize;
        @SchemaDescription("Concrete arena floor block; defaults to minecraft:blackstone")
        @Nullable public String floorBlock;
        @SchemaDescription("Concrete arena perimeter wall block; defaults to minecraft:obsidian")
        @Nullable public String wallBlock;
        @SchemaDescription("Concrete arena corner pillar block; defaults to minecraft:crying_obsidian")
        @Nullable public String pillarBlock;
        @SchemaDescription("Concrete arena wall light block; defaults to minecraft:glowstone")
        @Nullable public String lightBlock;
        @SchemaDescription("Whether the generated arena structure NBT embeds the boss at its center; defaults to true")
        @Nullable public Boolean includeBossInStructure;
        @SchemaDescription("Biome references or biome tags where the arena generates; defaults to #minecraft:is_overworld")
        @Nullable public List<String> biomes;
        @Nullable public Integer spacing;
        @Nullable public Integer separation;
        @Nullable public String generationStep;
        @Nullable public String surfaceDetectionType;
        @Nullable public String terrainAdaptation;
        @Nullable public String projection;
        @Nullable public Integer maxDistanceFromCenter;

        @SchemaDescription("Optional custom projectile element name; defaults to <bossName>Bolt")
        @Nullable public String projectileName;
        @SchemaDescription("Concrete projectile item or item-form block reference; defaults to minecraft:fire_charge")
        @Nullable public String projectileItem;
        @Nullable public Boolean projectileShowParticles;
        @Nullable public Boolean projectileIgniteFire;
        @Nullable public Boolean projectileDisableGravity;
        @Nullable public Double projectilePower;
        @Nullable public Double projectileDamage;
        @Nullable public Integer projectileKnockback;

        @SchemaDescription("AI base for the boss; defaults to Zombie. Bat is rejected because bats cannot acquire attack targets")
        @Nullable public String aiBase;
        @SchemaDescription("Creature type: UNDEFINED, UNDEAD, ARTHROPOD, ILLAGER, or WATER; defaults to UNDEAD")
        @Nullable public String mobCreatureType;
        @Nullable public Integer health;
        @Nullable public Integer attackStrength;
        @Nullable public Double attackKnockback;
        @Nullable public Double movementSpeed;
        @Nullable public Integer followRange;
        @SchemaDescription("Boss bar color: PINK, BLUE, RED, GREEN, YELLOW, PURPLE, or WHITE; defaults to PURPLE")
        @Nullable public String bossBarColor;
        @SchemaDescription("Boss bar segmentation: PROGRESS, NOTCHED_6, NOTCHED_10, NOTCHED_12, or NOTCHED_20; defaults to NOTCHED_10")
        @Nullable public String bossBarType;
        @Nullable public Double knockbackResistance;
        @Nullable public Double armorBaseValue;
        @Nullable public Integer trackingRange;
        @Nullable public Integer xpAmount;
        @Nullable public Integer rangedAttackInterval;
        @Nullable public Double rangedAttackRadius;

        @SchemaDescription("Optional server command run when the projectile hits an entity; omit for no hit procedure")
        @Nullable public String projectileHitCommand;
        @SchemaDescription("Server command run at the boss when it initially spawns. Defaults to a soul-fire particle burst; pass an empty string to disable")
        @Nullable public String arrivalCommand;
        @SchemaDescription("Server command run at the boss every tick. Defaults to a small flame aura; pass an empty string to disable")
        @Nullable public String auraCommand;
    }

    public CreateBossArenaTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_boss_arena";
    }

    @Override public String getDescription() {
        return "Creates an atomic boss arena through MCreator's canonical schema-driven pipelines: it generates a modern structure NBT arena, optionally embeds the boss entity in that structure, creates the ranged boss encounter, and registers world generation for the arena. It validates names, generator support, arena blocks, commands, references, generation settings, and collisions before mutation with atomic rollback of created elements if any step fails.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBossArena.createBossArena(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create boss arena: " + e.getMessage());
        }
    }
}
