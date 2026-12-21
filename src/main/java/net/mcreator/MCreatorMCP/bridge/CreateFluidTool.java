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

public class CreateFluidTool extends MCreatorMcpTool<CreateFluidTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new fluid element")
        public String elementName;
        @SchemaDescription("Human-readable fluid display name. Defaults to a readable form of elementName")
        @Nullable public String displayName;
        @SchemaDescription("Human-readable bucket display name. Defaults to '<displayName> Bucket'")
        @Nullable public String bucketDisplayName;
        @SchemaDescription("Fluid behavior family: WATER or LAVA. Defaults to WATER")
        @Nullable public String fluidType;
        @SchemaDescription("Procedural fluid/bucket accent color as #RRGGBB. Defaults to blue for WATER or orange for LAVA")
        @Nullable public String color;

        @SchemaDescription("Optional existing workspace block texture for the still fluid, without .png. If omitted, an animated procedural texture is generated")
        @Nullable public String stillTexture;
        @SchemaDescription("Optional existing workspace block texture for the flowing fluid, without .png. If omitted, an animated procedural texture is generated")
        @Nullable public String flowingTexture;
        @SchemaDescription("Optional existing workspace item texture for the bucket, without .png. If omitted, a procedural bucket texture is generated")
        @Nullable public String bucketTexture;
        @SchemaDescription("Optional existing workspace misc/overlay texture shown while submerged, without .png")
        @Nullable public String renderOverlayTexture;

        @SchemaDescription("Generate a placeable bucket item. Defaults to true")
        @Nullable public Boolean generateBucket;
        @SchemaDescription("Creative tab datalist key for the bucket. Defaults to TOOLS")
        @Nullable public String creativeTab;
        @SchemaDescription("Optional bucket emptying sound as a datalist key or minecraft: ID")
        @Nullable public String emptySound;
        @SchemaDescription("Bucket and fluid rarity: COMMON, UNCOMMON, RARE, or EPIC")
        @Nullable public String rarity;
        @SchemaDescription("Optional fixed bucket tooltip lines")
        @Nullable public List<String> specialInformation;

        @SchemaDescription("Fluid tint type: No tint, Grass, Foliage, Dry foliage, Birch foliage, Spruce foliage, Default foliage, Water, Sky, Fog, or Water fog")
        @Nullable public String tintType;
        @Nullable public Boolean hasFog;
        @SchemaDescription("Fog color as #RRGGBB. Defaults to color")
        @Nullable public String fogColor;
        @Nullable public Double fogStartDistance;
        @Nullable public Double fogEndDistance;
        @SchemaDescription("Optional number-returning procedure overriding fogStartDistance")
        @Nullable public String fogStartProcedure;
        @SchemaDescription("Optional number-returning procedure overriding fogEndDistance")
        @Nullable public String fogEndProcedure;

        @Nullable public Boolean canMultiply;
        @Nullable public Integer flowRate;
        @Nullable public Integer levelDecrease;
        @Nullable public Integer slopeFindDistance;
        @Nullable public Double flowStrength;
        @Nullable public Boolean spawnParticles;
        @SchemaDescription("Drip particle as a datalist key or minecraft: ID. Defaults to DRIP_WATER or DRIP_LAVA according to fluidType")
        @Nullable public String dripParticle;
        @Nullable public Integer luminosity;
        @Nullable public Integer density;
        @Nullable public Integer viscosity;
        @Nullable public Integer temperature;

        @Nullable public Double resistance;
        @Nullable public Integer luminance;
        @Nullable public Integer lightOpacity;
        @Nullable public Boolean emissiveRendering;
        @Nullable public Integer tickRate;
        @Nullable public Boolean ignitedByLava;
        @Nullable public Integer flammability;
        @Nullable public Integer fireSpreadSpeed;
        @SchemaDescription("Optional map color datalist key. Defaults to the generator's fluid-type default")
        @Nullable public String mapColor;

        @SchemaDescription("Optional void procedure run when the fluid block is added")
        @Nullable public String onBlockAdded;
        @SchemaDescription("Optional void procedure run when a neighboring block changes")
        @Nullable public String onNeighbourChanges;
        @SchemaDescription("Optional void procedure run on scheduled fluid block ticks")
        @Nullable public String onTickUpdate;
        @SchemaDescription("Optional void procedure run when an entity collides with the fluid")
        @Nullable public String onEntityCollides;
        @SchemaDescription("Optional client-side void procedure run on random display ticks")
        @Nullable public String onRandomUpdateEvent;
        @SchemaDescription("Optional void procedure run when the fluid is destroyed by an explosion")
        @Nullable public String onDestroyedByExplosion;
        @SchemaDescription("Optional logic-returning procedure controlling whether the fluid may flow")
        @Nullable public String flowCondition;
        @SchemaDescription("Optional void procedure run before the fluid replaces a block")
        @Nullable public String beforeReplacingBlock;
    }

    public CreateFluidTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_fluid";
    }

    @Override public String getDescription() {
        return "Creates a complete configurable custom fluid through MCreator's canonical schema-driven element pipeline. It procedurally generates animated still/flowing fluid textures and a bucket icon when textures are not supplied, validates fluid physics, visuals, fog, particles, sounds, procedure hooks, registry/texture/generated-output collisions, verifies generated code and JSON outputs, and rolls back the element and owned textures atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeFluid.createFluid(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create custom fluid: " + e.getMessage());
        }
    }
}
