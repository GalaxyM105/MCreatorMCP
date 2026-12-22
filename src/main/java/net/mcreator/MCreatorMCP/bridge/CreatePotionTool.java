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

public class CreatePotionTool extends MCreatorMcpTool<CreatePotionTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new potion element")
        public String elementName;
        @SchemaDescription("Drinkable potion display name. Defaults to Potion of <element name>")
        @Nullable public String potionName;
        @SchemaDescription("Splash potion display name. Defaults to Splash Potion of <element name>")
        @Nullable public String splashName;
        @SchemaDescription("Lingering potion display name. Defaults to Lingering Potion of <element name>")
        @Nullable public String lingeringName;
        @SchemaDescription("Tipped arrow display name. Defaults to Arrow of <element name>")
        @Nullable public String arrowName;
        @SchemaDescription("Effects applied by the potion. At least one entry is required and each effect may appear only once")
        public List<EffectSpec> effects;
    }

    public static class EffectSpec {
        @SchemaDescription("Vanilla or custom potion-effect reference; custom effects accept element names or canonical namespaced registry IDs")
        public String effect;
        @SchemaDescription("Duration in ticks from 1 to 72000. Defaults to 3600; omit when infinite is true")
        @Nullable public Integer duration;
        @SchemaDescription("Whether the effect is infinite. Defaults to false")
        @Nullable public Boolean infinite;
        @SchemaDescription("Effect amplifier from 0 to 255. Defaults to 0")
        @Nullable public Integer amplifier;
        @SchemaDescription("Whether the effect is ambient. Defaults to false")
        @Nullable public Boolean ambient;
        @SchemaDescription("Whether the effect shows particles. Defaults to true")
        @Nullable public Boolean showParticles;
    }

    public CreatePotionTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_potion";
    }

    @Override public String getDescription() {
        return "Creates a configurable basic potion through MCreator's canonical schema-driven element pipeline. It validates generator potion support, display names, vanilla or custom effect references, durations, amplifiers, particle/ambient flags, and generated brewing-output collisions before mutation; stores and regenerates through canonical generated registry/recipe/localization output; verifies the result semantically; and rolls back atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgePotion.createPotion(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create potion");
        } catch (Exception e) {
            return completedError("Failed to create potion: " + e.getMessage());
        }
    }
}
