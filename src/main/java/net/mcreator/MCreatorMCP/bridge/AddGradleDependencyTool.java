package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class AddGradleDependencyTool extends MCreatorMcpTool<AddGradleDependencyTool.Args> {

    public static class Args {
        @SchemaDescription("Gradle configuration name such as implementation, compileOnly, runtimeOnly, or testImplementation")
        public String configuration;
        @SchemaDescription("Maven dependency coordinates in group:artifact:version form; an existing dependency with the same group and artifact is updated")
        public String dependency;
        @SchemaDescription("Legacy compatibility flag. true is rejected; enable MCreator mod APIs explicitly with mcpext_enable_mod_api before adding their dependencies")
        @Nullable public Boolean mcreatorDependency;
    }

    public AddGradleDependencyTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_add_gradle_dependency";
    }

    @Override public String getDescription() {
        return "Adds or updates a Maven dependency line in the workspace build.gradle with coordinate validation, multi-block duplicate detection, atomic file writing, and no Groovy string interpolation pitfalls.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeProjectConfiguration.addGradleDependency(mcreator,
                    input.configuration, input.dependency, input.mcreatorDependency);
            return completedObject(result);
        } catch (IllegalArgumentException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to add Gradle dependency: " + e.getMessage());
        }
    }
}
