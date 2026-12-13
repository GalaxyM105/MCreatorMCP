package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class UpdateAIBehaviorTool extends MCreatorMcpTool<UpdateAIBehaviorTool.Args> {

    public static class Args {
        @SchemaDescription("Exact name of the existing living entity element")
        public String elementName;
        @SchemaDescription("Optional replacement imported workspace entity texture name, with or without the .png suffix")
        @Nullable public String texture;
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

    public UpdateAIBehaviorTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_update_ai_behavior";
    }

    @Override public String getDescription() {
        return "Updates AI, combat, texture/model, and ranged settings on an existing living entity through MCreator's canonical validation/generation pipeline, reverting the original definition if validation or generation fails.";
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
            spec.ranged = input.ranged;
            spec.rangedAttackItem = input.rangedAttackItem;
            spec.rangedItemType = input.rangedItemType;
            spec.rangedAttackInterval = input.rangedAttackInterval;
            spec.rangedAttackRadius = input.rangedAttackRadius;
            spec.aiTasksXml = input.aiTasksXml;
            Map<String, Object> result = BridgeAIBehavior.updateAIBehavior(mcreator, input.elementName, spec);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to update AI behavior: " + e.getMessage());
        }
    }
}
