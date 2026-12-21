package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateAnimatedCreatureTool extends MCreatorMcpTool<CreateAnimatedCreatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase creature/living-entity element name")
        public String creatureName;
        @SchemaDescription("Imported workspace entity texture name, with or without the .png suffix")
        public String texture;
        @SchemaDescription("Built-in model name such as Biped or Spider, or an imported compatible Java model name; Default is accepted as Biped")
        @Nullable public String model;

        @SchemaDescription("Existing canonical Java animation class name to bind. Omit it to generate or import an animation")
        @Nullable public String animationName;
        @SchemaDescription("Path to a .java AnimationDefinition source to import canonically. Mutually exclusive with animationName and animationPreset")
        @Nullable public String animationSourcePath;
        @SchemaDescription("Generated animation preset when no existing/imported animation is supplied: pulse or spin; defaults to pulse")
        @Nullable public String animationPreset;
        @SchemaDescription("Model part targeted by generated animation presets; defaults to a model-appropriate body part. Valid only when generating a new animation")
        @Nullable public String animationTargetPart;
        @SchemaDescription("AnimationDefinition field to bind; optional when the selected animation has exactly one field")
        @Nullable public String subanimation;
        @Nullable public Double speed;
        @SchemaDescription("Whether the animation is walk-controlled for the living entity")
        @Nullable public Boolean walking;
        @Nullable public Double amplitude;
        @SchemaDescription("Optional existing procedure returning logic that controls whether the animation plays")
        @Nullable public String conditionProcedure;
        @SchemaDescription("Boolean entity-data property to create on the creature and use as the animation playback condition")
        @Nullable public String syncedDataCondition;
        @SchemaDescription("Initial value for syncedDataCondition; defaults to false and is valid only when syncedDataCondition is provided")
        @Nullable public Boolean syncedDataConditionInitialValue;

        @SchemaDescription("AI base: (none), Bat, Blaze, Chicken, Cow, Creeper, Enderman, Horse, IronGolem, MagmaCube, Ocelot, Pig, Skeleton, Slime, Spider, Squid, Villager, Witch, Wolf, or Zombie")
        @Nullable public String aiBase;
        @SchemaDescription("Entity behavior type: Mob, Creature, or Raider; raiders require aiBase (none)")
        @Nullable public String mobBehaviourType;
        @SchemaDescription("Creature type: UNDEFINED, UNDEAD, ARTHROPOD, ILLAGER, or WATER")
        @Nullable public String mobCreatureType;
        @SchemaDescription("Whether AI is enabled; cannot be false when AI or ranged settings are provided")
        @Nullable public Boolean hasAI;
        @Nullable public Integer health;
        @Nullable public Integer attackStrength;
        @Nullable public Double attackKnockback;
        @Nullable public Double movementSpeed;
        @Nullable public Integer followRange;
        @SchemaDescription("Whether this entity uses a boss bar; omitting it with boss bar settings enables boss behavior")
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
        @SchemaDescription("Concrete projectile item required for Default item ranged attacks")
        @Nullable public String rangedAttackItem;
        @SchemaDescription("Custom projectile element name, or Default item")
        @Nullable public String rangedItemType;
        @Nullable public Integer rangedAttackInterval;
        @Nullable public Double rangedAttackRadius;
        @SchemaDescription("Blockly AI tasks XML. It must be well formed, use one top-level aitasks_container, and contain only generator-supported AI task blocks")
        @Nullable public String aiTasksXml;
    }

    public CreateAnimatedCreatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_animated_creature";
    }

    @Override public String getDescription() {
        return "Creates an animated living creature through MCreator's canonical schema-driven pipelines in one atomic operation: imports or generates a Java AnimationDefinition when needed, creates the living entity with AI/boss/combat settings, and binds the selected animation with optional walking and procedure/entity-data condition behavior. It validates textures, models, animation references, element names, generator support, and collisions before mutation and rolls back created elements and imported animation files if any step fails.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeAnimatedCreature.createAnimatedCreature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create animated creature: " + e.getMessage());
        }
    }
}
