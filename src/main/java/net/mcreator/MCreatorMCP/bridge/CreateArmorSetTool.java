package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateArmorSetTool extends MCreatorMcpTool<CreateArmorSetTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase base name for the armor set; creates <setName>Armor and derived recipe elements")
        public String setName;
        @SchemaDescription("Concrete crafting/repair ingredient as a datalist key, vanilla minecraft: ID, or custom item reference")
        public String material;
        @SchemaDescription("Human-readable base display name. Defaults to a readable form of setName")
        @Nullable public String displayName;
        @SchemaDescription("Armor image maker template: Standard, Chainmail, or Leather. Defaults to Standard")
        @Nullable public String textureTemplate;
        @SchemaDescription("Armor texture accent color as #RRGGBB. Defaults to #6A5ACD")
        @Nullable public String color;
        @SchemaDescription("Lock texture saturation and brightness while colorizing. Defaults to true")
        @Nullable public Boolean lockSaturationBrightness;
        @SchemaDescription("Creative tab datalist key. Defaults to COMBAT")
        @Nullable public String creativeTab;
        @SchemaDescription("Generate shaped crafting recipes for every enabled armor piece. Defaults to true")
        @Nullable public Boolean includeRecipes;

        @Nullable public Boolean enableHelmet;
        @Nullable public Boolean enableBody;
        @Nullable public Boolean enableLeggings;
        @Nullable public Boolean enableBoots;

        @SchemaDescription("Armor durability multiplier stored by MCreator. Defaults to 15")
        @Nullable public Integer maxDamage;
        @Nullable public Integer damageValueHelmet;
        @Nullable public Integer damageValueBody;
        @Nullable public Integer damageValueLeggings;
        @Nullable public Integer damageValueBoots;
        @Nullable public Integer enchantability;
        @Nullable public Double toughness;
        @Nullable public Double knockbackResistance;
        @SchemaDescription("Armor equip sound as a sound datalist key or minecraft: sound ID. Omit for the vanilla generic armor equip sound; pass an empty string for no sound")
        @Nullable public String equipSound;
        @Nullable public String rarity;
        @Nullable public Boolean immuneToFire;
    }

    public CreateArmorSetTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_armor_set";
    }

    @Override public String getDescription() {
        return "Creates a complete configurable armor set through MCreator's canonical schema-driven element pipeline. It generates armor layer/item textures from MCreator's armor image maker, creates one validated armor element with selectable pieces and combat values, optionally creates shaped crafting recipes, verifies generated outputs, and rolls back created elements/textures atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeArmorSet.createArmorSet(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create armor set: " + e.getMessage());
        }
    }
}
