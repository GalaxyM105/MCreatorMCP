package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class SwitchGeneratorTool extends MCreatorMcpTool<SwitchGeneratorTool.Args> {

    public static class Args {
        @SchemaDescription("Target generator ID, such as neoforge-26.3 or datapack-26.3.x")
        public String generatorName;
        @SchemaDescription("Wait up to 45 seconds for completion (default true). If false or the timeout is reached, poll mcpext_generator_switch_status.")
        @Nullable public Boolean waitForCompletion;
    }

    public SwitchGeneratorTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_switch_generator";
    }

    @Override public String getDescription() {
        return "Switches the selected workspace to another installed generator using MCreator's canonical cleanup, workspace-base setup, Gradle synchronization, cache reload, base generation, full regeneration, and broken-reference scan. This rewrites generator-managed workspace files and may take several minutes; long switches continue in the background and can be polled with mcpext_generator_switch_status.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeGeneratorSwitching.switchGenerator(mcreator, input.generatorName,
                    input.waitForCompletion == null || input.waitForCompletion);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to switch generator: " + e.getMessage());
        }
    }
}
