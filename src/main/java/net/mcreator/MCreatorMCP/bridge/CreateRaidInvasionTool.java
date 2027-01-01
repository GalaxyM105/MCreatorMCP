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

public class CreateRaidInvasionTool extends MCreatorMcpTool<CreateRaidInvasionTool.Args> {

    public static class Args {
        @SchemaDescription("Name for the invasion, normalized to snake_case function/element names")
        public String name;
        @SchemaDescription("Wave mob entity references: vanilla ids (minecraft:zombie or zombie) or CUSTOM:<living entity element name>. Multiple entries cycle within each wave")
        public List<String> mobs;
        @SchemaDescription("Number of waves, 1-8. Default 3")
        @Nullable public Integer waves;
        @SchemaDescription("Mobs in the first wave, 1-16. Default 2")
        @Nullable public Integer baseCount;
        @SchemaDescription("Additional mobs per wave after the first, 0-8. Default 1")
        @Nullable public Integer scalePerWave;
    }

    public CreateRaidInvasionTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override
    public String getName() {
        return "mcpext_create_raid_invasion";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override
    public String getDescription() {
        return "Create a raid/wave invasion event as canonical mcfunction elements: a start function that initializes "
                + "the wave counter and spawns the first wave around the executor, plus a self-rescheduling check "
                + "function that detects wave clears (no tagged wave mobs remaining), escalates with a larger wave, "
                + "and announces victory after the final wave. Wave size grows by scalePerWave each wave; multiple mob "
                + "entries cycle within each wave. The mechanic is pure datapack mcfunction logic composed through the "
                + "canonical function element pipeline. All-or-nothing with automatic rollback across both elements.";
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeRaidInvasion.createRaidInvasion(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create raid invasion: " + e.getMessage());
        }
    }
}
