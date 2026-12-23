package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateVillagerProfessionTool extends MCreatorMcpTool<CreateVillagerProfessionTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new villager-profession element")
        public String elementName;
        @SchemaDescription("Display name shown for the profession. Defaults to a spaced form of elementName")
        @Nullable public String displayName;
        @SchemaDescription("Concrete active-generator-mapped non-tag block used as the workstation/point of interest. Defaults to minecraft:crafting_table")
        @Nullable public String pointOfInterest;
        @SchemaDescription("Vanilla or custom sound event played when the villager works. Defaults to entity.villager.work_librarian")
        @Nullable public String actionSound;
        @SchemaDescription("Profession hat behavior: None, Partial, or Full. Defaults to Partial")
        @Nullable public String hat;
        @SchemaDescription("Optional existing 64x64 workspace entity texture for the normal profession overlay, with or without .png. When omitted, a recolored vanilla-style overlay is generated")
        @Nullable public String professionTexture;
        @SchemaDescription("Optional existing 64x64 workspace entity texture for the zombified profession overlay, with or without .png. When omitted, a recolored vanilla-style overlay is generated")
        @Nullable public String zombifiedProfessionTexture;
        @SchemaDescription("Hex RGB color #RRGGBB used for generated profession overlays. Defaults to #8A5A2B; rejected when both textures are supplied")
        @Nullable public String color;
    }

    public CreateVillagerProfessionTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_villager_profession";
    }

    @Override public String getDescription() {
        return "Creates a configurable custom villager profession through MCreator's canonical schema-driven element pipeline. It validates generator support, workstation blocks, sound references, hats, textures, point-of-interest uniqueness, and generated-output collisions before mutation; can generate recolored vanilla-style normal and zombified profession overlays; stores and regenerates canonically; verifies registration, trade sets, tags, textures, and localization semantically; and rolls back atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeVillagerProfession.createVillagerProfession(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create villager profession");
        } catch (Exception e) {
            return completedError("Failed to create villager profession: " + e.getMessage());
        }
    }
}
