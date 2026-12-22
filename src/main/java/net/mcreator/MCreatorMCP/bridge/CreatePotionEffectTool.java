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

public class CreatePotionEffectTool extends MCreatorMcpTool<CreatePotionEffectTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new potion-effect element")
        public String elementName;
        @SchemaDescription("Human-readable effect name. Defaults to a readable form of elementName")
        @Nullable public String displayName;
        @SchemaDescription("Existing workspace effect-icon texture without .png. Defaults to the element registry name and must already exist, normally created first with mcpext_create_texture_set. A different existing texture is copied by canonical generation to the element's registry-named effect icon; creation is rejected if that target already exists")
        @Nullable public String iconTexture;
        @SchemaDescription("Opaque effect color as #RRGGBB. Defaults to #4CCB8A")
        @Nullable public String color;
        @SchemaDescription("Optional vanilla or custom particle reference used instead of the default colored effect particles. Rejected for instant effects because the generator does not use it there")
        @Nullable public String particle;
        @SchemaDescription("Optional vanilla or custom sound played when the effect is applied")
        @Nullable public String onAddedSound;
        @Nullable public Boolean instant;
        @SchemaDescription("Effect category: BENEFICIAL, HARMFUL, or NEUTRAL. Defaults to NEUTRAL")
        @Nullable public String category;
        @Nullable public Boolean renderInInventory;
        @Nullable public Boolean renderInHUD;
        @Nullable public Boolean curedByHoney;
        @SchemaDescription("Optional attribute modifiers applied per effect amplifier level. Each attribute may appear only once")
        @Nullable public List<AttributeModifierSpec> attributeModifiers;
    }

    public static class AttributeModifierSpec {
        @SchemaDescription("Vanilla attribute reference such as MOVEMENT_SPEED or minecraft:movement_speed")
        public String attribute;
        @SchemaDescription("Modifier amount per amplifier level from -1024 to 1024")
        public Double amount;
        @SchemaDescription("Attribute operation: ADD_VALUE, ADD_MULTIPLIED_BASE, or ADD_MULTIPLIED_TOTAL. Defaults to ADD_VALUE")
        @Nullable public String operation;
    }

    public CreatePotionEffectTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_potion_effect";
    }

    @Override public String getDescription() {
        return "Creates a configurable basic potion effect through MCreator's canonical schema-driven element pipeline. It validates generator potion-effect support, display/color/category/render/honey/icon inputs, particle and sound references, attribute modifiers, generated-output collisions, stores and regenerates through canonical generated Java/localization output, verifies the result semantically, and rolls back atomically on failure. Complex procedure-driven effect behavior remains available through focused composition tools.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgePotionEffect.createPotionEffect(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create potion effect");
        } catch (Exception e) {
            return completedError("Failed to create potion effect: " + e.getMessage());
        }
    }
}
