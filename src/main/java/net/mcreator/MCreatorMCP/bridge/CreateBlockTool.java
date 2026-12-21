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

public class CreateBlockTool extends MCreatorMcpTool<CreateBlockTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new block element")
        public String elementName;
        @SchemaDescription("Existing workspace block texture used for every face unless face-specific textures are supplied, without .png")
        public String texture;
        @SchemaDescription("Human-readable block display name. Defaults to a readable form of elementName")
        @Nullable public String displayName;
        @SchemaDescription("Optional existing workspace block texture for the top face, without .png")
        @Nullable public String textureTop;
        @SchemaDescription("Optional existing workspace block texture for the left face, without .png")
        @Nullable public String textureLeft;
        @SchemaDescription("Optional existing workspace block texture for the front face, without .png")
        @Nullable public String textureFront;
        @SchemaDescription("Optional existing workspace block texture for the right face, without .png")
        @Nullable public String textureRight;
        @SchemaDescription("Optional existing workspace block texture for the back face, without .png")
        @Nullable public String textureBack;
        @SchemaDescription("Optional existing workspace block texture for particles, without .png. Defaults to texture")
        @Nullable public String particleTexture;
        @SchemaDescription("Optional existing workspace item texture overriding the generated block item icon, without .png")
        @Nullable public String itemTexture;

        @SchemaDescription("Optional vanilla-shaped block base: Stairs, Slab, Fence, Wall, or Pane. Omit for a normal full cube")
        @Nullable public String blockBase;
        @SchemaDescription("Creative tab datalist key. Defaults to BUILDING_BLOCKS")
        @Nullable public String creativeTab;
        @SchemaDescription("Optional fixed tooltip lines")
        @Nullable public List<String> specialInformation;
        @SchemaDescription("Block rarity: COMMON, UNCOMMON, RARE, or EPIC")
        @Nullable public String rarity;

        @Nullable public Double hardness;
        @Nullable public Double resistance;
        @Nullable public Boolean hasGravity;
        @Nullable public Boolean isWaterloggable;
        @Nullable public Boolean hasBlockItem;
        @Nullable public Integer maxStackSize;
        @Nullable public Boolean immuneToFire;
        @SchemaDescription("Required tool family: Not specified, pickaxe, axe, shovel, or hoe")
        @Nullable public String destroyTool;
        @SchemaDescription("Required vanilla tool tier: NONE, STONE, IRON, or DIAMOND")
        @Nullable public String vanillaToolTier;
        @Nullable public Boolean requiresCorrectTool;
        @SchemaDescription("Optional custom drop item/block reference; omit for the block itself")
        @Nullable public String customDrop;
        @Nullable public Integer dropAmount;
        @Nullable public Integer xpAmountMin;
        @Nullable public Integer xpAmountMax;
        @Nullable public Boolean useLootTableForDrops;

        @SchemaDescription("Fixed emitted light level from 0 to 15")
        @Nullable public Integer luminance;
        @SchemaDescription("Light opacity from 0 to 15. Defaults to 15 for opaque blocks")
        @Nullable public Integer lightOpacity;
        @Nullable public Boolean hasTransparency;
        @SchemaDescription("Transparency type: SOLID, CUTOUT, CUTOUT_MIPPED, or TRANSLUCENT")
        @Nullable public String transparencyType;
        @Nullable public Boolean connectedSides;
        @Nullable public Boolean emissiveRendering;
        @Nullable public Boolean displayFluidOverlay;
        @Nullable public Boolean unbreakable;
        @Nullable public Boolean isReplaceable;
        @Nullable public Boolean isLadder;
        @Nullable public Boolean isNotColidable;

        @SchemaDescription("Step sound datalist key. Defaults to STONE")
        @Nullable public String soundOnStep;
        @SchemaDescription("Map color datalist key. Defaults to DEFAULT")
        @Nullable public String mapColor;
        @SchemaDescription("Note block instrument datalist key. Defaults to harp")
        @Nullable public String noteBlockInstrument;
        @Nullable public Double slipperiness;
        @Nullable public Double speedFactor;
        @Nullable public Double jumpFactor;
        @SchemaDescription("Piston reaction: NORMAL, DESTROY, BLOCK, PUSH_ONLY, or IGNORE")
        @Nullable public String reactionToPushing;
        @Nullable public Boolean ignitedByLava;
        @Nullable public Integer flammability;
        @Nullable public Integer fireSpreadSpeed;
        @Nullable public Integer tickRate;
        @Nullable public Boolean tickRandomly;
        @Nullable public Double enchantPowerBonus;
        @Nullable public Boolean plantsGrowOn;
        @Nullable public Boolean canRedstoneConnect;
    }

    public CreateBlockTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_block";
    }

    @Override public String getDescription() {
        return "Creates a configurable basic block through MCreator's canonical schema-driven element pipeline. It validates existing workspace textures, shaped block bases, physical/visual/drop/redstone properties, registry and generated-output collisions, stores and regenerates through canonical generated JSON, verifies generated outputs, and rolls back atomically on failure. It intentionally focuses on ordinary blocks and common vanilla-shaped bases; inventories, energy/fluid storage, custom geometry binding, world generation, and procedure wiring remain available through focused composition tools.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBlock.createBlock(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create block");
        } catch (Exception e) {
            return completedError("Failed to create block: " + e.getMessage());
        }
    }
}
