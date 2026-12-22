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

public class CreatePlantTool extends MCreatorMcpTool<CreatePlantTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new plant element")
        public String elementName;
        @SchemaDescription("Existing workspace block texture used for the plant, without .png")
        public String texture;
        @SchemaDescription("Human-readable plant display name. Defaults to a readable form of elementName")
        @Nullable public String displayName;
        @SchemaDescription("Optional existing workspace block texture for the lower half of a double plant, without .png. Defaults to texture")
        @Nullable public String textureBottom;
        @SchemaDescription("Optional existing workspace item texture overriding the generated plant item icon, without .png")
        @Nullable public String itemTexture;
        @SchemaDescription("Optional existing workspace block texture for particles, without .png. Defaults to texture")
        @Nullable public String particleTexture;

        @SchemaDescription("Plant type: normal, double, or growapable. Saplings are intentionally outside this basic helper")
        @Nullable public String plantType;
        @SchemaDescription("Built-in plant model shape: cross or crop. Double plants always use cross. Crop block models are untinted, so non-default tintType requires isItemTinted=true")
        @Nullable public String modelShape;
        @SchemaDescription("Tint type: No tint, Grass, Foliage, Dry foliage, Birch foliage, Spruce foliage, Default foliage, Water, Sky, Fog, or Water fog")
        @Nullable public String tintType;
        @Nullable public Boolean isItemTinted;
        @SchemaDescription("Suspicious stew effect datalist key for normal plants. Defaults to SPEED")
        @Nullable public String suspiciousStewEffect;
        @SchemaDescription("Suspicious stew effect duration for normal plants, from 0 to 100000. Defaults to 100")
        @Nullable public Integer suspiciousStewDuration;
        @SchemaDescription("Maximum growapable plant height from 1 to 14")
        @Nullable public Integer growapableMaxHeight;

        @SchemaDescription("Creative tab datalist key. Defaults to DECORATIONS")
        @Nullable public String creativeTab;
        @SchemaDescription("Optional fixed tooltip lines")
        @Nullable public List<String> specialInformation;
        @SchemaDescription("Plant item rarity: COMMON, UNCOMMON, RARE, or EPIC")
        @Nullable public String rarity;
        @Nullable public Boolean hasBlockItem;
        @Nullable public Integer maxStackSize;
        @Nullable public Boolean immuneToFire;

        @Nullable public Double hardness;
        @Nullable public Double resistance;
        @SchemaDescription("Fixed emitted light level from 0 to 15")
        @Nullable public Integer luminance;
        @Nullable public Boolean unbreakable;
        @Nullable public Boolean forceTicking;
        @Nullable public Boolean emissiveRendering;
        @Nullable public Boolean isSolid;
        @Nullable public Boolean isWaterloggable;
        @Nullable public Boolean isReplaceable;
        @Nullable public Boolean ignitedByLava;
        @SchemaDescription("Flammability from 0 to 1024. Defaults to the canonical plant editor value 100")
        @Nullable public Integer flammability;
        @SchemaDescription("Fire spread speed from 0 to 1024. Defaults to the canonical plant editor value 60")
        @Nullable public Integer fireSpreadSpeed;
        @Nullable public Double jumpFactor;
        @Nullable public Double speedFactor;
        @SchemaDescription("Plant placement emulation used when canBePlacedOn is empty: Plains, Desert, Beach, Cave, Water, Nether, or Crop")
        @Nullable public String placementType;
        @SchemaDescription("Optional concrete blocks this plant can be placed on; overrides placementType")
        @Nullable public List<String> canBePlacedOn;

        @SchemaDescription("Step sound datalist key. Defaults to PLANT")
        @Nullable public String soundOnStep;
        @SchemaDescription("Map color datalist key. Defaults to DEFAULT")
        @Nullable public String mapColor;
        @SchemaDescription("AI path node type datalist key. Defaults to DEFAULT")
        @Nullable public String aiPathNodeType;
        @SchemaDescription("Plant model offset: XZ, XYZ, or NONE. Defaults to XZ for normal/double plants and NONE for growapable plants")
        @Nullable public String offsetType;

        @SchemaDescription("Optional custom drop item/block reference; omit for the plant item itself")
        @Nullable public String customDrop;
        @Nullable public Integer dropAmount;
        @Nullable public Integer xpAmountMin;
        @Nullable public Integer xpAmountMax;
        @Nullable public Boolean useLootTableForDrops;

        @Nullable public Boolean generateFeature;
        @SchemaDescription("Optional individual biome references restricting plant world generation")
        @Nullable public List<String> restrictionBiomes;
        @SchemaDescription("World generation type: Flower or Grass. Rejected for growapable plants because canonical growapable world generation ignores it")
        @Nullable public String generationType;
        @Nullable public Integer frequencyOnChunks;
        @Nullable public Integer patchSize;
        @Nullable public Boolean generateAtAnyHeight;
    }

    public CreatePlantTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_plant";
    }

    @Override public String getDescription() {
        return "Creates a configurable basic plant through MCreator's canonical schema-driven element pipeline. It validates generator plant support, existing workspace textures, normal/double/growapable plant applicability, visual/physical/item/drop/placement/world-generation inputs, concrete references, registry and generated-output collisions, stores and regenerates through canonical generated JSON, verifies generated outputs, and rolls back atomically on failure. Sapling tree growth, custom geometry binding, tile entities, bonemeal behavior, and procedure wiring intentionally remain available through focused composition tools.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgePlant.createPlant(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create plant");
        } catch (Exception e) {
            return completedError("Failed to create plant: " + e.getMessage());
        }
    }
}
