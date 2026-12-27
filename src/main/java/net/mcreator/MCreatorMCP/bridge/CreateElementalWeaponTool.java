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

public class CreateElementalWeaponTool extends MCreatorMcpTool<CreateElementalWeaponTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new sword weapon element")
        public String elementName;
        @SchemaDescription("Existing workspace item texture used for the weapon icon, without .png")
        public String texture;
        @SchemaDescription("Human-readable weapon display name. Defaults to a readable form of elementName")
        @Nullable public String displayName;
        @SchemaDescription("Optional existing workspace item texture used for inventory/GUI rendering, without .png")
        @Nullable public String guiTexture;
        @SchemaDescription("Elemental behavior: fire, ice, or lightning. Defaults to fire")
        @Nullable public String element;
        @SchemaDescription("Optional CamelCase name for the composed custom damage type. Defaults to elementName plus Damage")
        @Nullable public String damageTypeName;
        @SchemaDescription("Optional CamelCase name for the composed on-hit procedure. Defaults to elementName plus OnHitProcedure")
        @Nullable public String procedureName;

        @SchemaDescription("Additional custom elemental damage dealt on hit. Must be greater than zero; defaults to 2")
        @Nullable public Double effectDamage;
        @SchemaDescription("Fire affinity only: target ignition seconds from 1 through 30. Defaults to 4")
        @Nullable public Integer fireSeconds;
        @SchemaDescription("Ice affinity only: target frozen ticks from 1 through 600. Defaults to 100")
        @Nullable public Integer frozenTicks;
        @SchemaDescription("Lightning affinity only: true for a visual-only lightning bolt, false for a real lightning strike. Defaults to true")
        @Nullable public Boolean visualOnlyLightning;
        @SchemaDescription("Whether to spawn elemental particles at the hit entity. Defaults to true")
        @Nullable public Boolean spawnParticles;
        @SchemaDescription("Particle datalist key or CUSTOM:<particleElement>. Defaults to FLAME for fire, SNOWFLAKE for ice, or ELECTRIC_SPARK for lightning")
        @Nullable public String particle;
        @SchemaDescription("Particle count per hit from 1 through 100. Defaults to 12")
        @Nullable public Integer particleCount;
        @SchemaDescription("Particle X spread. Defaults to 0.35")
        @Nullable public Double particleXSpread;
        @SchemaDescription("Particle Y spread. Defaults to 0.6")
        @Nullable public Double particleYSpread;
        @SchemaDescription("Particle Z spread. Defaults to 0.35")
        @Nullable public Double particleZSpread;
        @SchemaDescription("Particle speed. Defaults to 0.03")
        @Nullable public Double particleSpeed;

        @SchemaDescription("Tool rarity: COMMON, UNCOMMON, RARE, or EPIC")
        @Nullable public String rarity;
        @SchemaDescription("Creative tab datalist key. Defaults to TOOLS")
        @Nullable public String creativeTab;
        @SchemaDescription("Optional fixed tooltip lines")
        @Nullable public List<String> specialInformation;
        @SchemaDescription("Durability damage count. Zero creates an unbreakable weapon; defaults to 450")
        @Nullable public Integer usageCount;
        @SchemaDescription("Melee damage value before vanilla sword adjustments; defaults to 5")
        @Nullable public Double damageVsEntity;
        @SchemaDescription("Attack speed value, where vanilla swords are 1.6")
        @Nullable public Double attackSpeed;
        @SchemaDescription("Enchantability value. Defaults to 10")
        @Nullable public Integer enchantability;
        @SchemaDescription("Whether the weapon item entity is immune to fire")
        @Nullable public Boolean immuneToFire;

        @SchemaDescription("Optional custom normal death message using <player> and optionally <attacker>")
        @Nullable public String normalDeathMessage;
        @SchemaDescription("Optional custom item death message using <player>, <attacker>, and optionally <item>")
        @Nullable public String itemDeathMessage;
        @SchemaDescription("Optional custom player death message using <player> and optionally <attacker>")
        @Nullable public String playerDeathMessage;
    }

    public CreateElementalWeaponTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_elemental_weapon";
    }

    @Override public String getDescription() {
        return "Creates a canonical elemental sword composition through MCreator's schema-driven generated-JSON pipeline. It composes the merged basic-tool and damage-type helpers with a typed on-hit procedure that deals additional custom elemental damage, ignites or freezes the target or strikes lightning, and spawns server-side particles. The helper validates generator support, textures, elemental conditional inputs, collisions, vanilla damage sound/effect wiring, canonical procedure dependencies, and generated Java/JSON output before completing; it rolls back all composed elements atomically on failure. Recipes, repair ingredients, custom geometry, and unrelated procedure wiring remain composition scope.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeElementalWeapon.createElementalWeapon(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create elemental weapon: " + e.getMessage());
        }
    }
}
