package net.mcreator.MCreatorMCP;

import net.mcreator.MCreatorMCP.bridge.AddGradleDependencyTool;
import net.mcreator.MCreatorMCP.bridge.AddLanguageTool;
import net.mcreator.MCreatorMCP.bridge.AddMixinStubTool;
import net.mcreator.MCreatorMCP.bridge.CloneElementTool;
import net.mcreator.MCreatorMCP.bridge.CloneElementsTool;
import net.mcreator.MCreatorMCP.bridge.DisableModAPITool;
import net.mcreator.MCreatorMCP.bridge.EnableModAPITool;
import net.mcreator.MCreatorMCP.bridge.CompareElementVersionsTool;
import net.mcreator.MCreatorMCP.bridge.GeneratorSwitchStatusTool;
import net.mcreator.MCreatorMCP.bridge.GetEventProceduresTool;
import net.mcreator.MCreatorMCP.bridge.GetLocalizationsTool;
import net.mcreator.MCreatorMCP.bridge.ApplyProcedureTemplateTool;
import net.mcreator.MCreatorMCP.bridge.CreateAIBehaviorTool;
import net.mcreator.MCreatorMCP.bridge.CreateNaturalSpawnTool;
import net.mcreator.MCreatorMCP.bridge.CreateRawWorldgenFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateCarverTool;
import net.mcreator.MCreatorMCP.bridge.CreateRaidInvasionTool;
import net.mcreator.MCreatorMCP.bridge.CreateAdvancementTool;
import net.mcreator.MCreatorMCP.bridge.CreateAnimatedCreatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateArmorSetTool;
import net.mcreator.MCreatorMCP.bridge.CreateAttributeTool;
import net.mcreator.MCreatorMCP.bridge.CreateArmorSetBonusTool;
import net.mcreator.MCreatorMCP.bridge.CreateToolSetTool;
import net.mcreator.MCreatorMCP.bridge.CreateToolTool;
import net.mcreator.MCreatorMCP.bridge.BindAnimationTool;
import net.mcreator.MCreatorMCP.bridge.BindCustomModelTool;
import net.mcreator.MCreatorMCP.bridge.CreateArmorTrimTool;
import net.mcreator.MCreatorMCP.bridge.CreateCommandTool;
import net.mcreator.MCreatorMCP.bridge.CreateCreativeTabTool;
import net.mcreator.MCreatorMCP.bridge.CreateDamageTypeTool;
import net.mcreator.MCreatorMCP.bridge.CreateDeltaFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateGameRuleTool;
import net.mcreator.MCreatorMCP.bridge.CreateGeodeFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateHugeFungusFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateBackupTool;
import net.mcreator.MCreatorMCP.bridge.CreateBannerPatternTool;
import net.mcreator.MCreatorMCP.bridge.CreateBedrockBehaviorJsonTool;
import net.mcreator.MCreatorMCP.bridge.CreateBiomeTool;
import net.mcreator.MCreatorMCP.bridge.CreateBlockTool;
import net.mcreator.MCreatorMCP.bridge.CreateBlockFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateBossArenaTool;
import net.mcreator.MCreatorMCP.bridge.CreateBossEncounterTool;
import net.mcreator.MCreatorMCP.bridge.CreateElementalWeaponTool;
import net.mcreator.MCreatorMCP.bridge.CreateDimensionTool;
import net.mcreator.MCreatorMCP.bridge.CreateDimensionRealmTool;
import net.mcreator.MCreatorMCP.bridge.CreateCustomFishingMechanicTool;
import net.mcreator.MCreatorMCP.bridge.CreateFluidTool;
import net.mcreator.MCreatorMCP.bridge.CreateHudOverlayTool;
import net.mcreator.MCreatorMCP.bridge.CreateInteractiveGuiTool;
import net.mcreator.MCreatorMCP.bridge.CreateItemTool;
import net.mcreator.MCreatorMCP.bridge.CreateItemExtensionTool;
import net.mcreator.MCreatorMCP.bridge.CreateJsonModelTool;
import net.mcreator.MCreatorMCP.bridge.CreateKeybindTool;
import net.mcreator.MCreatorMCP.bridge.CreateLakeFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateSpringFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateBlockColumnFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateVegetationPatchFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateCherryTreeFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateMangroveTreeFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreatePineTreeFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateAzaleaTreeFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateBambooFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateForestRockFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateSeagrassFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateUnderwaterMagmaFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateBlockPileFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateWaterloggedVegetationPatchFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateNoOpFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateSpruceTreeFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateDiskFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateReplaceSphereFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateRootSystemFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateHugeMushroomFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateLootTableTool;
import net.mcreator.MCreatorMCP.bridge.CreateMcfunctionTool;
import net.mcreator.MCreatorMCP.bridge.CreateMusicDiscTool;
import net.mcreator.MCreatorMCP.bridge.ConvertBlockbenchModelTool;
import net.mcreator.MCreatorMCP.bridge.ConvertObjModelTool;
import net.mcreator.MCreatorMCP.bridge.CreateOreFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateOreMaterialTool;
import net.mcreator.MCreatorMCP.bridge.CreateMaterialProgressionTool;
import net.mcreator.MCreatorMCP.bridge.CreatePaintingTool;
import net.mcreator.MCreatorMCP.bridge.CreateParticleEffectTool;
import net.mcreator.MCreatorMCP.bridge.CreatePlantTool;
import net.mcreator.MCreatorMCP.bridge.CreatePotionEffectTool;
import net.mcreator.MCreatorMCP.bridge.CreatePotionTool;
import net.mcreator.MCreatorMCP.bridge.CreateProcedureAndAttachTool;
import net.mcreator.MCreatorMCP.bridge.CreateProjectileTool;
import net.mcreator.MCreatorMCP.bridge.CreateProjectileWandTool;
import net.mcreator.MCreatorMCP.bridge.CreateRandomPatchFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateRecipeChainTool;
import net.mcreator.MCreatorMCP.bridge.CreateSoundEventTool;
import net.mcreator.MCreatorMCP.bridge.CreateSpecialEntityTool;
import net.mcreator.MCreatorMCP.bridge.CreateStructureTool;
import net.mcreator.MCreatorMCP.bridge.CreateTextureSetTool;
import net.mcreator.MCreatorMCP.bridge.CreateTreasureStructureTool;
import net.mcreator.MCreatorMCP.bridge.CreateTreeFeatureTool;
import net.mcreator.MCreatorMCP.bridge.CreateVillagerEconomyTool;
import net.mcreator.MCreatorMCP.bridge.CreateVillagerProfessionTool;
import net.mcreator.MCreatorMCP.bridge.CreateVillagerTradeTool;
import net.mcreator.MCreatorMCP.bridge.CreateWorkspaceTool;
import net.mcreator.MCreatorMCP.bridge.DeleteAnimationTool;
import net.mcreator.MCreatorMCP.bridge.DeleteElementsTool;
import net.mcreator.MCreatorMCP.bridge.DeleteModelTool;
import net.mcreator.MCreatorMCP.bridge.DeleteSoundEventTool;
import net.mcreator.MCreatorMCP.bridge.DeleteTextureTool;
import net.mcreator.MCreatorMCP.bridge.DeleteTagTool;
import net.mcreator.MCreatorMCP.bridge.CreateElementFolderTool;
import net.mcreator.MCreatorMCP.bridge.CreateEnchantmentTool;
import net.mcreator.MCreatorMCP.bridge.DiagnoseBuildErrorsTool;
import net.mcreator.MCreatorMCP.bridge.EditAccessTransformerTool;
import net.mcreator.MCreatorMCP.bridge.EditServerPropertiesTool;
import net.mcreator.MCreatorMCP.bridge.ExtensionInfoTool;
import net.mcreator.MCreatorMCP.bridge.ListAnimationsTool;
import net.mcreator.MCreatorMCP.bridge.ListBackupsTool;
import net.mcreator.MCreatorMCP.bridge.ListProcedureTemplatesTool;
import net.mcreator.MCreatorMCP.bridge.ListCreativeTabsTool;
import net.mcreator.MCreatorMCP.bridge.ListInstalledPluginsTool;
import net.mcreator.MCreatorMCP.bridge.ListModAPIsTool;
import net.mcreator.MCreatorMCP.bridge.ListRecentWorkspacesTool;
import net.mcreator.MCreatorMCP.bridge.ListElementFoldersTool;
import net.mcreator.MCreatorMCP.bridge.ListGeneratorsTool;
import net.mcreator.MCreatorMCP.bridge.MoveElementsToFolderTool;
import net.mcreator.MCreatorMCP.bridge.OpenWorkspaceTool;
import net.mcreator.MCreatorMCP.bridge.ProcessTextureTool;
import net.mcreator.MCreatorMCP.bridge.ExportBehaviorPackTool;
import net.mcreator.MCreatorMCP.bridge.ExportBedrockAddonTool;
import net.mcreator.MCreatorMCP.bridge.ExportElementTool;
import net.mcreator.MCreatorMCP.bridge.ExportModrinthTool;
import net.mcreator.MCreatorMCP.bridge.ExportResourcePackTool;
import net.mcreator.MCreatorMCP.bridge.ExportWorkspaceTool;
import net.mcreator.MCreatorMCP.bridge.GenerateMcmetaTool;
import net.mcreator.MCreatorMCP.bridge.GetAssetMetadataTool;
import net.mcreator.MCreatorMCP.bridge.ImportAnimationTool;
import net.mcreator.MCreatorMCP.bridge.ImportElementTool;
import net.mcreator.MCreatorMCP.bridge.ImportWorkspaceTool;
import net.mcreator.MCreatorMCP.bridge.RenameElementTool;
import net.mcreator.MCreatorMCP.bridge.RenameElementsTool;
import net.mcreator.MCreatorMCP.bridge.RegenerateCodeTool;
import net.mcreator.MCreatorMCP.bridge.RestoreBackupTool;
import net.mcreator.MCreatorMCP.bridge.SearchAndReplaceTool;
import net.mcreator.MCreatorMCP.bridge.SetLocalizationTool;
import net.mcreator.MCreatorMCP.bridge.SwitchGeneratorTool;
import net.mcreator.MCreatorMCP.bridge.UpdateAIBehaviorTool;
import net.mcreator.MCreatorMCP.bridge.UpdateEventProcedureTool;
import net.mcreator.MCreatorMCP.bridge.UpdateCreativeTabOrderTool;
import net.mcreator.MCreatorMCP.bridge.UpdateVariableTool;
import net.mcreator.MCreatorMCP.bridge.UpdateWorkspaceSettingsTool;
import net.mcreator.MCreatorMCP.bridge.ValidateElementTool;
import net.mcreator.MCreatorMCP.bridge.ValidateModelTool;
import net.mcreator.MCreatorMCP.bridge.ValidateWorkspaceTool;
import net.mcreator.MCreatorMCP.mcp.McpServer;
import net.mcreator.MCreatorMCP.mcp.McpHttpTransport;
import net.mcreator.MCreatorMCP.mcp.McpStdioTransport;
import net.mcreator.plugin.JavaPlugin;
import net.mcreator.plugin.Plugin;
import net.mcreator.plugin.events.ApplicationLoadedEvent;
import net.mcreator.plugin.events.MCreatorMcpLoadedEvent;
import net.mcreator.plugin.events.workspace.MCreatorLoadedEvent;
import net.mcreator.ui.MCreatorApplication;
import net.mcreator.ui.action.BasicAction;
import net.mcreator.ui.init.L10N;
import net.mcreator.ui.init.UIRES;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.swing.*;
import java.io.IOException;
import java.net.ServerSocket;

/**
 * MCreator plugin entry point and owner of the embedded MCP server lifecycle.
 *
 * <p>The class has two distinct startup modes. At application startup it exposes
 * only workspace-opening tools, so a client can ask MCreator to open or create a
 * project. After a workspace window loads, it re-registers the full tool set
 * against that window's workspace. Listeners are deliberately dispatched with
 * {@link SwingUtilities#invokeLater(Runnable)} because MCreator window and menu
 * state is Swing-owned.</p>
 */
public class MCreatorMCP extends JavaPlugin {

    private static final Logger LOG = LogManager.getLogger("MCreatorMCP");
    
    private McpServer mcpServer;
    private McpHttpTransport httpTransport;
    private McpStdioTransport stdioTransport;
    private MCPToolsService toolsService;
    private volatile int currentHttpPort = 5175;
    private volatile MCreatorApplication application;

    public MCreatorMCP(Plugin plugin) {
        super(plugin);

        // Initialize MCP server
        mcpServer = new McpServer("MCreator MCP Server", "2.0.0");
        toolsService = new MCPToolsService();

        addListener(ApplicationLoadedEvent.class, event -> SwingUtilities.invokeLater(() -> {
            application = event.getMCreatorApplication();
            mcpServer.setMCreatorApplication(application);
            startNoWorkspaceMCPServer();
        }));

        addListener(MCreatorMcpLoadedEvent.class, event -> {
            event.registerTool(new ExtensionInfoTool(event.getMCreatorMcp().currentMCreator(),
                    plugin.getInfo().getVersion(), () -> currentHttpPort));
            event.registerTool(new ValidateWorkspaceTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ValidateElementTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new RegenerateCodeTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new DiagnoseBuildErrorsTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ListElementFoldersTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateElementFolderTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new MoveElementsToFolderTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateArmorTrimTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateAttributeTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateCommandTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateCreativeTabTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateDamageTypeTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateElementalWeaponTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateGameRuleTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateSpecialEntityTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateBackupTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateBannerPatternTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ListBackupsTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new RestoreBackupTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CompareElementVersionsTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new GetLocalizationsTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new AddLanguageTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new SetLocalizationTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new UpdateWorkspaceSettingsTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ListModAPIsTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new EnableModAPITool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new DisableModAPITool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new UpdateVariableTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new DeleteTagTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ListCreativeTabsTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new UpdateCreativeTabOrderTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateHudOverlayTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateInteractiveGuiTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreatePaintingTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateParticleEffectTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateSoundEventTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateProjectileTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateProjectileWandTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateArmorSetTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateArmorSetBonusTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateToolTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateToolSetTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateFluidTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateBlockTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateItemTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateItemExtensionTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateMusicDiscTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreatePlantTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateAdvancementTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateEnchantmentTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreatePotionEffectTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreatePotionTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateKeybindTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateLootTableTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateVillagerProfessionTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateVillagerEconomyTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateVillagerTradeTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateBiomeTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateDimensionTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateDimensionRealmTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateOreFeatureTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateOreMaterialTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateMaterialProgressionTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateBlockFeatureTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateTreeFeatureTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateRandomPatchFeatureTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateGeodeFeatureTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateLakeFeatureTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateSpringFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateHugeMushroomFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateBlockColumnFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateCherryTreeFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateMangroveTreeFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateSpruceTreeFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreatePineTreeFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateAzaleaTreeFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateBambooFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateForestRockFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateSeagrassFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateUnderwaterMagmaFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateBlockPileFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateWaterloggedVegetationPatchFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateNoOpFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateVegetationPatchFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateDiskFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateReplaceSphereFeatureTool(event.getMCreatorMcp().currentMCreator()));
        event.registerTool(new CreateRootSystemFeatureTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateDeltaFeatureTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateHugeFungusFeatureTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateStructureTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateTreasureStructureTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateTextureSetTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ProcessTextureTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new DeleteTextureTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new DeleteModelTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new DeleteAnimationTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new DeleteSoundEventTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new GenerateMcmetaTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new GetAssetMetadataTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ValidateModelTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateJsonModelTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ConvertBlockbenchModelTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ConvertObjModelTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateMcfunctionTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new BindCustomModelTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ListAnimationsTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ImportAnimationTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new BindAnimationTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateAnimatedCreatureTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateAIBehaviorTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateNaturalSpawnTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateRawWorldgenFeatureTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateCarverTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateRaidInvasionTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new UpdateAIBehaviorTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new GetEventProceduresTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new UpdateEventProcedureTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateProcedureAndAttachTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ListProcedureTemplatesTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ApplyProcedureTemplateTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateRecipeChainTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateCustomFishingMechanicTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateBossEncounterTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateBossArenaTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new AddGradleDependencyTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new EditAccessTransformerTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new EditServerPropertiesTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new AddMixinStubTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ListInstalledPluginsTool());
            event.registerTool(new ListRecentWorkspacesTool());
            event.registerTool(new ListGeneratorsTool());
            event.registerTool(new SwitchGeneratorTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new GeneratorSwitchStatusTool());
            event.registerTool(new CreateWorkspaceTool(() -> application, event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new OpenWorkspaceTool(() -> application, event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ExportWorkspaceTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ImportWorkspaceTool(() -> application, event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ExportResourcePackTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ExportBehaviorPackTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CreateBedrockBehaviorJsonTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ExportBedrockAddonTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ExportModrinthTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CloneElementTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new RenameElementTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ExportElementTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new ImportElementTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new CloneElementsTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new RenameElementsTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new DeleteElementsTool(event.getMCreatorMcp().currentMCreator()));
            event.registerTool(new SearchAndReplaceTool(event.getMCreatorMcp().currentMCreator()));
            LOG.info("Registered MCreatorMCP Extension tools with built-in MCP");
        });

        addListener(MCreatorLoadedEvent.class, event -> SwingUtilities.invokeLater(() -> {
            // Start MCP server
            startMCPServer(event);

            // Create demo action (keep existing functionality)
            BasicAction demoAction = new BasicAction(event.getMCreator().getActionRegistry(),
                    L10N.t("plugin.demojava.menu.button"),
                    e -> event.getMCreator().getActionRegistry().buildWorkspace.doAction());
            demoAction.setIcon(UIRES.get("16px.play"));

            // Create MCP status action
            BasicAction mcpStatusAction = new BasicAction(event.getMCreator().getActionRegistry(),
                    "MCP Server Status",
                    e -> showMCPStatus());
            mcpStatusAction.setIcon(UIRES.get("16px.info"));

            // Create MCP restart action
            BasicAction mcpRestartAction = new BasicAction(event.getMCreator().getActionRegistry(),
                    "Restart MCP Server",
                    e -> restartMCPServer(event));
            mcpRestartAction.setIcon(UIRES.get("16px.reset"));

            // Build menu
            JMenu menu = new JMenu(L10N.t("plugin.demojava.menu.main"));
            menu.add(demoAction);
            menu.addSeparator();
            menu.add(mcpStatusAction);
            menu.add(mcpRestartAction);

            event.getMCreator().getMainMenuBar().add(menu);
            event.getMCreator().getToolBar().addToRightToolbar(demoAction);
        }));

        LOG.info("MCreator MCP Plugin loaded - ready to start MCP server");
    }

    /**
     * Starts the server before any workspace is loaded.
     *
     * <p>Only discovery/open/create workspace tools are registered in this mode;
     * project-editing tools require a concrete {@code MCreator} instance and are
     * added later by {@link #startMCPServer(MCreatorLoadedEvent)}.</p>
     */
    private void startNoWorkspaceMCPServer() {
        try {
            stopMCPServer();

            int httpPort = findFreePort(5175);
            currentHttpPort = httpPort;

            mcpServer.clearTools();
            mcpServer.setWorkspace(null);

            // Register only workspace-opening tools before a workspace is loaded
            toolsService.registerNoWorkspaceTools(mcpServer);

            httpTransport = new McpHttpTransport(mcpServer, httpPort);
            httpTransport.start();

            stdioTransport = new McpStdioTransport(mcpServer);
            stdioTransport.start();

            LOG.info("MCP server started (no workspace)");
        } catch (IOException e) {
            LOG.error("Failed to start MCP server", e);
            showErrorDialog("MCP Server Startup Failed",
                "Failed to start MCP server: " + e.getMessage());
        }
    }

    /**
     * Rebinds the MCP server to a newly loaded workspace window.
     *
     * <p>The method stops both transports, swaps in the event workspace, clears
     * the no-workspace tool registry, and registers the complete tool catalog.
     * Rebinding instead of keeping stale handlers prevents requests from editing
     * a previously closed or different workspace.</p>
     */
    private void startMCPServer(MCreatorLoadedEvent event) {
        try {
            // Stop existing server if running
            stopMCPServer();

            // Find free port for HTTP transport
            int httpPort = findFreePort(5175);
            currentHttpPort = httpPort;

            // Set workspace in MCP server
            mcpServer.setWorkspace(event.getMCreator().getWorkspace());

            // Clear previous tool registry and register full tool set
            mcpServer.clearTools();

            // Register tools with MCP server
            toolsService.registerTools(mcpServer, event.getMCreator());

            // Start HTTP transport
            httpTransport = new McpHttpTransport(mcpServer, httpPort);
            httpTransport.start();

            // Start stdio transport for traditional MCP clients
            stdioTransport = new McpStdioTransport(mcpServer);
            stdioTransport.start();

            LOG.info("MCP server started successfully");
            // Do not open a modal here. Workspace open/create restarts this server,
            // and a modal dialog blocks MCreator's EDT and unattended MCP automation.
            // Users can still request the same information through the MCP Status menu action.
            LOG.info("MCP endpoints: HTTP=http://localhost:{}/mcp SSE=http://localhost:{}/mcp/sse Health=http://localhost:{}/health",
                    httpPort, httpPort, httpPort);

        } catch (IOException e) {
            LOG.error("Failed to start MCP server", e);
            showErrorDialog("MCP Server Startup Failed", 
                "Failed to start MCP server: " + e.getMessage());
        }
    }

    private void stopMCPServer() {
        if (httpTransport != null) {
            LOG.info("Stopping MCP HTTP transport...");
            httpTransport.stop();
            httpTransport = null;
        }

        if (stdioTransport != null) {
            LOG.info("Stopping MCP stdio transport...");
            stdioTransport.stop();
            stdioTransport = null;
        }

        LOG.info("MCP server stopped");
    }

    private void restartMCPServer(MCreatorLoadedEvent event) {
        LOG.info("Restarting MCP server...");
        stopMCPServer();
        
        // Small delay to ensure cleanup
        SwingUtilities.invokeLater(() -> {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            startMCPServer(event);
        });
    }

    private void showMCPStatus() {
        String status;
        
        if (mcpServer != null && mcpServer.isInitialized()) {
            status = "MCP Server Status: RUNNING\n" +
                    "HTTP Endpoint: http://localhost:" + currentHttpPort + "/mcp\n" +
                    "SSE Endpoint: http://localhost:" + currentHttpPort + "/mcp/sse\n" +
                    "Health Check: http://localhost:" + currentHttpPort + "/health\n" +
                    "Stdio: Available\n" +
                    "Workspace: " + (mcpServer.getWorkspace() != null ? "Loaded" : "None");
        } else {
            status = "MCP Server Status: NOT RUNNING";
        }

        showInfoDialog("MCP Server Status", status);
    }

    private void showErrorDialog(String title, String message) {
        SwingUtilities.invokeLater(() -> 
            JOptionPane.showMessageDialog(null, message, title, JOptionPane.ERROR_MESSAGE));
    }

    private void showInfoDialog(String title, String message) {
        SwingUtilities.invokeLater(() -> 
            JOptionPane.showMessageDialog(null, message, title, JOptionPane.INFORMATION_MESSAGE));
    }

    /**
     * Find a free port, starting with the preferred port
     * @param preferredPort The port to try first
     * @return A free port number
     */
    private static int findFreePort(int preferredPort) {
        // Try preferred port first
        try (ServerSocket s = new ServerSocket(preferredPort)) {
            return preferredPort;
        } catch (IOException ignored) {
            // Preferred port is busy, find any free port
        }
        
        // Find any free port
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        } catch (IOException e) {
            throw new RuntimeException("No free port available", e);
        }
    }
}
