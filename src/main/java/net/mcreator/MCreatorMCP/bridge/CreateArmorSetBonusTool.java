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

public class CreateArmorSetBonusTool extends MCreatorMcpTool<CreateArmorSetBonusTool.Args> {

    public static class Args {
        @SchemaDescription("Exact name of the existing armor element whose enabled pieces form the set")
        public String armorElementName;
        @SchemaDescription("Procedure element name. Defaults to <armorElementName>SetBonusProcedure")
        @Nullable public String procedureName;
        @SchemaDescription("Armor pieces required for the bonus: helmet, body, leggings, boots. Defaults to every piece enabled on the armor element")
        @Nullable public List<String> requiredPieces;
        @SchemaDescription("Piece whose armor-tick event runs the bonus: auto, helmet, body, leggings, or boots. Auto uses the first required piece in armor order")
        @Nullable public String anchorPiece;

        @SchemaDescription("Whether to apply a potion effect while the full required set is worn. Active effects are upgraded to the configured strength; continuous effects are refreshed near expiry while countdown-driven effects expire naturally before reapplication. Defaults to true")
        @Nullable public Boolean applyPotionEffect;
        @SchemaDescription("Potion effect datalist key, minecraft: ID, or CUSTOM:<potionEffectElement>. Defaults to minecraft:regeneration")
        @Nullable public String potionEffect;
        @SchemaDescription("Potion effect amplifier from 0 to 255. Defaults to 0")
        @Nullable public Integer effectAmplifier;
        @SchemaDescription("Potion effect duration in ticks from 1 to 1000000. Defaults to 60 so the bonus expires shortly after the set is removed")
        @Nullable public Integer effectDurationTicks;
        @SchemaDescription("Effect refresh mode: auto, continuous, or natural-expiry. Auto lets countdown-driven vanilla effects (regeneration, poison, wither, raid omen) reach their final tick before reapplication and keeps other effects continuous. Defaults to auto")
        @Nullable public String effectRefreshMode;

        @SchemaDescription("Whether to spawn particles at the wearer while the full required set is worn. Defaults to true")
        @Nullable public Boolean spawnParticles;
        @SchemaDescription("Particle datalist key, minecraft: ID, or CUSTOM:<particleElement>. Defaults to FLAME")
        @Nullable public String particle;
        @SchemaDescription("Particle x spread from 0 to 1000. Defaults to 0.25")
        @Nullable public Double particleXSpread;
        @SchemaDescription("Particle y spread from 0 to 1000. Defaults to 0.5")
        @Nullable public Double particleYSpread;
        @SchemaDescription("Particle z spread from 0 to 1000. Defaults to 0.25")
        @Nullable public Double particleZSpread;
        @SchemaDescription("Particle speed multiplier from 0 to 1000. Defaults to 0.02")
        @Nullable public Double particleSpeed;
        @SchemaDescription("Particles spawned per successful armor tick from 1 to 100. Defaults to 3")
        @Nullable public Integer particleCount;
    }

    public CreateArmorSetBonusTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_armor_set_bonus";
    }

    @Override public String getDescription() {
        return "Creates a canonical full-armor-set bonus procedure for an existing armor element. The helper validates enabled/required pieces, the selected armor-tick anchor, effect and particle references, procedure-name collisions, and existing event attachments before mutation; compiles Blockly that checks every required armor slot, upgrades weaker matching effects, keeps continuous effects from expiring, and lets countdown-driven effects reach their natural final tick before reapplication; canonically creates and attaches the procedure; regenerates the armor and procedure; and rolls back procedure creation if attachment or validation fails.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeArmorSetBonus.createArmorSetBonus(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create armor-set bonus: " + e.getMessage());
        }
    }
}
