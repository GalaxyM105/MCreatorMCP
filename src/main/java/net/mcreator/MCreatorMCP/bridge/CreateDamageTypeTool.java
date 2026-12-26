package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateDamageTypeTool extends MCreatorMcpTool<CreateDamageTypeTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new damage-type element")
        public String elementName;
        @SchemaDescription("Hunger exhaustion caused by this damage type from 0 through 100. Defaults to 0.1")
        @Nullable public Double exhaustion;
        @SchemaDescription("Damage scaling behavior: never, always, or when_caused_by_living_non_player. Defaults to never")
        @Nullable public String scaling;
        @SchemaDescription("Damage sound/effect variant: hurt, thorns, drowning, burning, poking, or freezing. Defaults to hurt")
        @Nullable public String effects;
        @SchemaDescription("Death message using <player> and optionally <attacker>. Defaults to '<player> died'. Rejected on generators that exclude death-message fields")
        @Nullable public String normalDeathMessage;
        @SchemaDescription("Death message when a held item is involved, using <player>, <attacker>, and optionally <item>. Defaults to '<player> was killed by <attacker> using <item>'. Rejected on generators that exclude death-message fields")
        @Nullable public String itemDeathMessage;
        @SchemaDescription("Death message when escaping a player-caused attack, using <player> and optionally <attacker>. Defaults to '<player> died whilst trying to escape <attacker>'. Rejected on generators that exclude death-message fields")
        @Nullable public String playerDeathMessage;
    }

    public CreateDamageTypeTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_damage_type";
    }

    @Override public String getDescription() {
        return "Creates a configurable basic damage type through MCreator's canonical schema-driven element pipeline. It validates generator damage-type support, exhaustion/scaling/effects values, death-message text and placeholders, resource/localization/output collisions, canonical generated damage-type JSON plus death-message localization output on generators that support those fields; it rejects ignored death-message inputs before mutation on generators that exclude them, and rolls back atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeDamageType.createDamageType(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create damage type");
        } catch (Exception e) {
            return completedError("Failed to create damage type: " + e.getMessage());
        }
    }
}
