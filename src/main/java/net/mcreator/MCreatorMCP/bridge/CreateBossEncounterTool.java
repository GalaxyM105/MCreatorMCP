package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateBossEncounterTool extends MCreatorMcpTool<CreateBossEncounterTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase boss/encounter element name; derived projectile and procedure names use this prefix")
        public String encounterName;
        @SchemaDescription("Imported workspace entity texture name for the boss, with or without the .png suffix")
        public String texture;
        @SchemaDescription("Built-in boss model such as Biped or Spider, or an imported compatible Java model; Default/Biped when omitted")
        @Nullable public String model;
        @SchemaDescription("Optional custom projectile element name; defaults to <encounterName>Bolt")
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

    public CreateBossEncounterTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_boss_encounter";
    }

    @Override public String getDescription() {
        return "Creates an atomic boss encounter through MCreator's canonical schema-driven pipelines: a custom projectile, a ranged boss living entity with boss bar/combat settings, and optional projectile-hit, arrival, and aura command procedures. It validates names, generator support, references, commands, and collisions before mutation and rolls back all created elements if any step fails.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBossEncounter.createBossEncounter(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create boss encounter: " + e.getMessage());
        }
    }
}
