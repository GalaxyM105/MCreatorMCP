package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateAIBehaviorTool extends MCreatorMcpTool<CreateAIBehaviorTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new living entity element")
        public String elementName;
        @SchemaDescription("Imported workspace entity texture name, with or without the .png suffix")
        public String texture;
        @SchemaDescription("Built-in model name such as Biped or Spider, or an imported compatible Java model name; Default is accepted as Biped. Built-in selections apply MCreator's model hitbox dimensions")
        @Nullable public String model;
        @SchemaDescription("AI base: (none), Bat, Blaze, Chicken, Cow, Creeper, Enderman, Horse, IronGolem, MagmaCube, Ocelot, Pig, Skeleton, Slime, Spider, Squid, Villager, Witch, Wolf, or Zombie")
        @Nullable public String aiBase;
        @SchemaDescription("Entity behavior type: Mob, Creature, or Raider; raiders require aiBase (none)")
        @Nullable public String mobBehaviourType;
        @SchemaDescription("Creature type: UNDEFINED, UNDEAD, ARTHROPOD, ILLAGER, or WATER")
        @Nullable public String mobCreatureType;
        @SchemaDescription("Whether AI is enabled; cannot be false when AI or ranged settings are provided, or on breedable entities")
        @Nullable public Boolean hasAI;
        @Nullable public Integer health;
        @Nullable public Integer attackStrength;
        @Nullable public Double attackKnockback;
        @Nullable public Double movementSpeed;
        @Nullable public Integer followRange;
        @SchemaDescription("Whether this entity uses a boss bar; omitting it with boss bar settings enables boss behavior. Boss bars require AI enabled because progress updates run during AI server steps")
        @Nullable public Boolean isBoss;
        @SchemaDescription("Boss bar color: PINK, BLUE, RED, GREEN, YELLOW, PURPLE, or WHITE")
        @Nullable public String bossBarColor;
        @SchemaDescription("Boss bar segmentation: PROGRESS, NOTCHED_6, NOTCHED_10, NOTCHED_12, or NOTCHED_20")
        @Nullable public String bossBarType;
        @Nullable public Double knockbackResistance;
        @Nullable public Double armorBaseValue;
        @Nullable public Integer trackingRange;
        @Nullable public Integer xpAmount;
        @Nullable public Boolean immuneToFire;
        @Nullable public Boolean immuneToArrows;
        @Nullable public Boolean immuneToFallDamage;
        @Nullable public Boolean immuneToCactus;
        @Nullable public Boolean immuneToDrowning;
        @Nullable public Boolean immuneToLightning;
        @Nullable public Boolean immuneToPotions;
        @Nullable public Boolean immuneToPlayer;
        @Nullable public Boolean immuneToExplosion;
        @Nullable public Boolean immuneToTrident;
        @Nullable public Boolean immuneToAnvil;
        @Nullable public Boolean immuneToWither;
        @Nullable public Boolean immuneToDragonBreath;
        @SchemaDescription("Whether the entity uses ranged attacks; omitting it with ranged settings enables ranged behavior")
        @Nullable public Boolean ranged;
        @SchemaDescription("Concrete projectile item required for Default item ranged attacks, as a datalist key, vanilla minecraft: ID, or custom item/block element reference")
        @Nullable public String rangedAttackItem;
        @SchemaDescription("Custom projectile element name, or Default item")
        @Nullable public String rangedItemType;
        @Nullable public Integer rangedAttackInterval;
        @Nullable public Double rangedAttackRadius;
        @SchemaDescription("Blockly AI tasks XML. It must be well formed, use one top-level aitasks_container, and contain only generator-supported AI task blocks")
        @Nullable public String aiTasksXml;
    }

    public CreateAIBehaviorTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_ai_behavior";
    }

    @Override public String getDescription() {
        return "Creates a living entity preconfigured for AI behavior through MCreator's canonical schema-driven element pipeline. It validates entity texture/model references, editor-enforced AI combinations, AI base compatibility, combat ranges, ranged projectile settings, entity-registry collisions, and Blockly XML before storing and generating the element.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            BridgeAIBehavior.Spec spec = new BridgeAIBehavior.Spec();
            spec.texture = input.texture;
            spec.model = input.model;
            spec.aiBase = input.aiBase;
            spec.mobBehaviourType = input.mobBehaviourType;
            spec.mobCreatureType = input.mobCreatureType;
            spec.hasAI = input.hasAI;
            spec.health = input.health;
            spec.attackStrength = input.attackStrength;
            spec.attackKnockback = input.attackKnockback;
            spec.movementSpeed = input.movementSpeed;
            spec.followRange = input.followRange;
            spec.isBoss = input.isBoss;
            spec.bossBarColor = input.bossBarColor;
            spec.bossBarType = input.bossBarType;
            spec.knockbackResistance = input.knockbackResistance;
            spec.armorBaseValue = input.armorBaseValue;
            spec.trackingRange = input.trackingRange;
            spec.xpAmount = input.xpAmount;
            spec.immuneToFire = input.immuneToFire;
            spec.immuneToArrows = input.immuneToArrows;
            spec.immuneToFallDamage = input.immuneToFallDamage;
            spec.immuneToCactus = input.immuneToCactus;
            spec.immuneToDrowning = input.immuneToDrowning;
            spec.immuneToLightning = input.immuneToLightning;
            spec.immuneToPotions = input.immuneToPotions;
            spec.immuneToPlayer = input.immuneToPlayer;
            spec.immuneToExplosion = input.immuneToExplosion;
            spec.immuneToTrident = input.immuneToTrident;
            spec.immuneToAnvil = input.immuneToAnvil;
            spec.immuneToWither = input.immuneToWither;
            spec.immuneToDragonBreath = input.immuneToDragonBreath;
            spec.ranged = input.ranged;
            spec.rangedAttackItem = input.rangedAttackItem;
            spec.rangedItemType = input.rangedItemType;
            spec.rangedAttackInterval = input.rangedAttackInterval;
            spec.rangedAttackRadius = input.rangedAttackRadius;
            spec.aiTasksXml = input.aiTasksXml;
            Map<String, Object> result = BridgeAIBehavior.createAIBehavior(mcreator, input.elementName, spec);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create AI behavior: " + e.getMessage());
        }
    }
}
