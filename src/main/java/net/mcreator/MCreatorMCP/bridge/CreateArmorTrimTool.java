package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateArmorTrimTool extends MCreatorMcpTool<CreateArmorTrimTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new armor-trim element")
        public String elementName;
        @SchemaDescription("Human-readable trim pattern name. Defaults to a readable form of elementName")
        @Nullable public String name;
        @SchemaDescription("Smithing-template item consumed when applying this trim. Accepts a vanilla minecraft: ID, datalist key, or workspace custom item/block reference. Defaults to minecraft:paper; vanilla armor-trim templates are rejected to avoid recipe conflicts")
        @Nullable public String item;
        @SchemaDescription("Optional workspace armor texture base name without .png and without _layer_1/_layer_2. Both layer PNGs must exist and be exactly 64x32. If omitted, deterministic transparent grayscale trim layers are generated")
        @Nullable public String armorTextureFile;
    }

    public CreateArmorTrimTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_armor_trim";
    }

    @Override public String getDescription() {
        return "Creates a configurable basic armor trim through MCreator's canonical schema-driven element pipeline. It validates generator armor-trim support, display text, concrete smithing-template item choice, armor layer texture existence and exact 64x32 dimensions, vanilla/existing smithing-template conflicts, localization and generated-output collisions, creates deterministic transparent grayscale trim layers when no texture is supplied, stores and regenerates through canonical trim-pattern, smithing-recipe, trim-palette and localization output, verifies copied humanoid/leggings textures semantically, and rolls back atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeArmorTrim.createArmorTrim(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create armor trim");
        } catch (Exception e) {
            return completedError("Failed to create armor trim: " + e.getMessage());
        }
    }
}
