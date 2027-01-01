package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import java.util.function.Supplier;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class CreateCarverTool extends MCreatorMcpTool<CreateCarverTool.Args> {

    public static class Args {
        @SchemaDescription("Name for the injected carver, normalized to snake_case file names")
        public String name;
        @SchemaDescription("Canonical carver type: cave (tunnels and rooms underground) or canyon (surface-visible ravines). The configuration shape matches the exact vanilla codec fields verified against 26.3 datapack data")
        public String carverType;
        @SchemaDescription("Carving probability per chunk in (0, 1]. Defaults to the vanilla value for the type: cave 0.15, canyon 0.01. Values far above vanilla create visibly dense carving for showcase scenes")
        @Nullable public Double probability;
        @SchemaDescription("Minimum carving height. Defaults to the vanilla bound: cave above-bottom 8, canyon absolute 10")
        @Nullable public Integer minY;
        @SchemaDescription("Maximum carving height. Defaults to the vanilla bound: cave absolute 180, canyon absolute 67")
        @Nullable public Integer maxY;
        @SchemaDescription("Optional biome restrictions as a list of biome references (vanilla ids such as minecraft:plains or plains, or CUSTOM:<biome element name>). Omit for carving in any biome")
        @Nullable public List<String> biomes;
    }

    public CreateCarverTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override
    public String getName() {
        return "mcpext_create_carver";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override
    public String getDescription() {
        return "Inject a canonical carver (cave tunnels/rooms or surface-visible canyons/ravines) into biomes through "
                + "a mod-namespace configured carver with controlled probability and height range plus a NeoForge "
                + "add_carvers biome modifier attachment. Configuration follows the exact vanilla codec shape. Written "
                + "outputs are verified semantically after writing. All-or-nothing with automatic rollback on failure; "
                + "rejected on non-NeoForge generators without NeoForge biome modifier support.";
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeCarver.createCarver(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create carver: " + e.getMessage());
        }
    }
}
