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

public class UpdateWorkspaceSettingsTool extends MCreatorMcpTool<UpdateWorkspaceSettingsTool.Args> {

    public static class Args {
        @SchemaDescription("Display name of the mod. Must not be empty when supplied.")
        @Nullable public String modName;
        @SchemaDescription("Mod version. Must be a valid Java module version when supplied.")
        @Nullable public String version;
        @SchemaDescription("Optional mod description. Empty string clears it.")
        @Nullable public String description;
        @SchemaDescription("Optional author. Empty string clears it.")
        @Nullable public String author;
        @SchemaDescription("Optional website URL. Empty string clears it.")
        @Nullable public String websiteURL;
        @SchemaDescription("Optional license. Empty string clears it.")
        @Nullable public String license;
        @SchemaDescription("Optional credits text. Empty string clears it.")
        @Nullable public String credits;
        @SchemaDescription("Optional workspace banner picture name. Empty string clears it.")
        @Nullable public String modPicture;
        @SchemaDescription("Optional workspace icon name. Empty string clears it.")
        @Nullable public String modIcon;
        @SchemaDescription("Optional update JSON URL. Empty string clears it.")
        @Nullable public String updateURL;
        @SchemaDescription("Optional Java package for mod elements. Empty string resets the default package.")
        @Nullable public String modElementsPackage;
        @SchemaDescription("Whether the mod is server-side only.")
        @Nullable public Boolean serverSideOnly;
        @SchemaDescription("Replacement lowercase mod namespaces required by this mod.")
        @Nullable public List<String> requiredMods;
        @SchemaDescription("Replacement lowercase mod namespace dependencies.")
        @Nullable public List<String> dependencies;
        @SchemaDescription("Replacement lowercase mod namespace dependants.")
        @Nullable public List<String> dependants;
        @SchemaDescription("Replacement MCreator API dependency IDs available for the current generator. Prefer enable/disable tools for one API at a time.")
        @Nullable public List<String> mcreatorDependencies;
    }

    public UpdateWorkspaceSettingsTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_update_workspace_settings";
    }

    @Override public String getDescription() {
        return "Updates typed workspace settings in the workspace selected for MCP use using MCreator's canonical settings-change and refactoring flow. Mod ID and generator changes are not supported by this tool.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            BridgeWorkspaceSettings.Patch patch = new BridgeWorkspaceSettings.Patch();
            patch.modName = input.modName;
            patch.version = input.version;
            patch.description = input.description;
            patch.author = input.author;
            patch.websiteURL = input.websiteURL;
            patch.license = input.license;
            patch.credits = input.credits;
            patch.modPicture = input.modPicture;
            patch.modIcon = input.modIcon;
            patch.updateURL = input.updateURL;
            patch.modElementsPackage = input.modElementsPackage;
            patch.serverSideOnly = input.serverSideOnly;
            patch.requiredMods = input.requiredMods;
            patch.dependencies = input.dependencies;
            patch.dependants = input.dependants;
            patch.mcreatorDependencies = input.mcreatorDependencies;
            Map<String, Object> result = BridgeWorkspaceSettings.updateSettings(mcreator, patch);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to update workspace settings: " + e.getMessage());
        }
    }
}
