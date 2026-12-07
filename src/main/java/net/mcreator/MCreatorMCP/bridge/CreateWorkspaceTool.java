package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.McpSchema;
import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.McpTool;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.MCreatorApplication;

import javax.annotation.Nullable;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateWorkspaceTool extends McpTool<CreateWorkspaceTool.Args> {

    private final Supplier<MCreatorApplication> application;
    private final Supplier<MCreator> currentMCreator;

    public static class Args {
        @SchemaDescription("Empty or new folder where the workspace should be created")
        public String workspaceFolder;
        @SchemaDescription("Mod ID: 2-32 characters, starts with a letter, and uses lowercase letters, numbers, and underscores")
        public String modid;
        @SchemaDescription("Display name of the mod (defaults to modid when omitted)")
        @Nullable public String modName;
        @SchemaDescription("Generator ID from mcpext_list_generators (defaults to the recommended NeoForge generator)")
        @Nullable public String generator;
        @SchemaDescription("Java package for mod elements (defaults to net.mcreator.<modid>)")
        @Nullable public String packageName;
        @SchemaDescription("Mod version (default 1.0.0)")
        @Nullable public String version;
        @SchemaDescription("Optional author")
        @Nullable public String author;
        @SchemaDescription("Optional description")
        @Nullable public String description;
        @SchemaDescription("Open the workspace after creation (default true). Opening does not override the user's explicit built-in MCP workspace selection.")
        @Nullable public Boolean openWorkspace;
    }

    public CreateWorkspaceTool(Supplier<MCreatorApplication> application, Supplier<MCreator> currentMCreator) {
        super(Args.class);
        this.application = application;
        this.currentMCreator = currentMCreator;
    }

    @Override public String getName() {
        return "mcpext_create_workspace";
    }

    @Override public String getDescription() {
        return "Creates a new empty MCreator workspace on disk using typed validation and MCreator's canonical workspace model. This is an application-level tool and does not require a selected workspace.";
    }

    @Override public McpSchema.ToolAnnotations getAnnotations() {
        return new McpSchema.ToolAnnotations(null, false, false);
    }

    @Override protected CompletableFuture<ToolResult> call(Args input) {
        try {
            String modName = input.modName == null || input.modName.isBlank() ? input.modid : input.modName;
            String version = input.version == null || input.version.isBlank() ? "1.0.0" : input.version;
            return completedObject(BridgeWorkspaceLifecycle.createWorkspace(application.get(), currentMCreator,
                    input.workspaceFolder, input.modid, modName, input.generator, input.packageName, version,
                    input.author, input.description, input.openWorkspace == null || input.openWorkspace));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create workspace: " + e.getMessage());
        }
    }
}
