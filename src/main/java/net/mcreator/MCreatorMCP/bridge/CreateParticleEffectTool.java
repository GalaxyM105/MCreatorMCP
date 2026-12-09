package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateParticleEffectTool extends MCreatorMcpTool<CreateParticleEffectTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new particle element")
        public String elementName;
        @SchemaDescription("Imported workspace particle texture name, with or without the .png suffix")
        public String texture;

        @SchemaDescription("Whether the texture is an animated vertical strip")
        @Nullable public Boolean animate;
        @Nullable public Integer frameDuration;
        @Nullable public Double width;
        @Nullable public Double height;
        @SchemaDescription("Fixed visual scale from 0.1 to 4096; use either scale or scaleProcedure")
        @Nullable public Double scale;
        @SchemaDescription("Optional existing number-returning procedure controlling visual scale")
        @Nullable public String scaleProcedure;
        @Nullable public Boolean fixedScale;
        @Nullable public Double speedFactor;
        @Nullable public Double gravity;
        @Nullable public Integer maxAge;
        @Nullable public Integer maxAgeDiff;
        @Nullable public Double angularVelocity;
        @Nullable public Double angularAcceleration;
        @Nullable public Boolean canCollide;
        @Nullable public Boolean alwaysShow;
        @Nullable public Boolean emissiveRendering;
        @SchemaDescription("Optional existing vector-returning procedure controlling particle rotation")
        @Nullable public String rotationProvider;
        @SchemaDescription("Particle render type: OPAQUE or TRANSLUCENT")
        @Nullable public String renderType;
        @SchemaDescription("Optional existing logic-returning procedure that adds an expiry condition")
        @Nullable public String additionalExpiryCondition;
    }

    public CreateParticleEffectTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_particle_effect";
    }

    @Override public String getDescription() {
        return "Creates a particle effect through MCreator's canonical schema-driven element pipeline. It validates the imported particle texture, numeric ranges, render type, and procedure return/dependency context before storing and generating the element.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeAssetCreation.createParticleEffect(mcreator, input.elementName,
                    input.texture, input.animate, input.frameDuration, input.width, input.height, input.scale,
                    input.scaleProcedure, input.fixedScale, input.speedFactor, input.gravity, input.maxAge,
                    input.maxAgeDiff, input.angularVelocity, input.angularAcceleration, input.canCollide,
                    input.alwaysShow, input.emissiveRendering, input.rotationProvider, input.renderType,
                    input.additionalExpiryCondition);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create particle effect: " + e.getMessage());
        }
    }
}
