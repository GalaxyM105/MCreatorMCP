package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class AddMixinStubTool extends MCreatorMcpTool<AddMixinStubTool.Args> {

    public static class Args {
        @SchemaDescription("Java class name for the mixin stub, without package or .java suffix")
        public String className;
        @SchemaDescription("Fully qualified Java target class used in @Mixin, for example net.minecraft.world.item.Item; nested classes must use canonical dot names rather than binary $ names")
        public String targetClass;
        @SchemaDescription("Optional Java members/injection methods to place inside the generated mixin class body")
        @Nullable public String code;
        @SchemaDescription("Replace an existing mixin class with the same name; defaults to false")
        @Nullable public Boolean overwrite;
    }

    public AddMixinStubTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_add_mixin_stub";
    }

    @Override public String getDescription() {
        return "Creates a validated Mixin class stub, registers it in a generator-independent mixin config, and declares that config in the neoforge.mods.toml custom mixins user block without overwriting existing files unless requested.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeProjectConfiguration.addMixinStub(mcreator,
                    input.className, input.targetClass, input.code, input.overwrite);
            return completedObject(result);
        } catch (IllegalArgumentException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to add Mixin stub: " + e.getMessage());
        }
    }
}
