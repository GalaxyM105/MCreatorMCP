package net.mcreator.MCreatorMCP;

import net.mcreator.MCreatorMCP.mcp.McpElementPropertyApplier;
import net.mcreator.MCreatorMCP.mcp.McpServer;
import net.mcreator.MCreatorMCP.mcp.McpTypes;
import net.mcreator.element.GeneratableElement;
import net.mcreator.element.ModElementType;
import net.mcreator.element.ModElementTypeLoader;
import net.mcreator.element.parts.*;
import net.mcreator.element.parts.procedure.NumberProcedure;
import net.mcreator.element.parts.procedure.Procedure;
import net.mcreator.element.types.*;
import net.mcreator.element.types.interfaces.LimitedOptions;
import net.mcreator.element.types.interfaces.Numeric;
import net.mcreator.element.util.GEValidator;
import net.mcreator.generator.Generator;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.template.TemplateGeneratorException;
import net.mcreator.generator.mapping.MappableElement;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.MCreatorApplication;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.settings.WorkspaceSettings;

import javax.swing.*;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.references.TextureReference;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.*;
import java.util.LinkedHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import javax.imageio.ImageIO;

/**
 * Central registry and implementation for workspace-level MCP tools.
 *
 * <p>This service owns the operations that need the core MCreator object most
 * directly: opening/creating workspaces, creating mod elements, importing
 * models/textures, regenerating code, building, and inspecting workspace state.
 * Large feature areas are delegated to {@code McpAdvancedToolsService},
 * {@code McpLifecycleToolsService}, {@code McpPublishingAndVerificationService},
 * and {@code McpExtraToolsService} at the end of {@link #registerTools}.</p>
 *
 * <p>Many methods run on Swing's Event Dispatch Thread (EDT). That is required
 * because MCreator workspaces are UI-backed Swing objects, not plain immutable
 * data models.</p>
 */
public class MCPToolsService {

    private static final Logger LOG = LogManager.getLogger("MCP-Tools");
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Registers the full MCP tool catalog for an already-open workspace.
     *
     * <p>The method first registers workspace-opening tools, then core workspace
     * and element tools, then dynamically creates one {@code create<Type>} tool
     * for every MCreator element type. Finally it constructs the specialized
     * services. Because registration replaces same-named definitions, calling
     * this after {@link #registerNoWorkspaceTools} is safe and idempotent.</p>
     *
     * @param mcpServer protocol server that owns schemas and handlers
     * @param mcreator UI/workspace instance all project operations will use
     */
    public void registerTools(McpServer mcpServer, MCreator mcreator) {
        LOG.info("Registering MCreator tools with MCP server");

        // Workspace opening tools are always available, even when a workspace is loaded
        registerNoWorkspaceTools(mcpServer);

        // Workspace management
        mcpServer.registerTool("buildWorkspace", "Build the current MCreator workspace",
                objectSchema(), params -> executeBuildWorkspace(mcreator));
        mcpServer.registerTool("getWorkspaceInfo", "Get detailed workspace information",
                objectSchema(), params -> getWorkspaceInfo(mcreator));
        mcpServer.registerTool("getWorkspaceSettings", "Get all workspace settings",
                objectSchema(), params -> getWorkspaceSettings(mcreator));
        mcpServer.registerTool("updateWorkspaceSettings", "Update workspace settings",
                objectSchema(props("settings", objectPropSchema("Map of setting names to values")), "settings"),
                params -> updateWorkspaceSettings(mcreator, params));
        mcpServer.registerTool("regenerateCode", "Regenerate code without building",
                objectSchema(), params -> executeRegenerateCode(mcreator));

        // Element discovery
        mcpServer.registerTool("listModElements", "List mod elements with optional filtering",
                objectSchema(props("elementType", stringSchema("Filter by element type")),
                        "elementType"),
                params -> listModElements(mcreator, params));
        mcpServer.registerTool("listModElementTypes", "List all available element types",
                objectSchema(), params -> listModElementTypes(mcreator));
        mcpServer.registerTool("getElementProperties", "Get all properties of a mod element as JSON",
                objectSchema(props("elementName", stringSchema("Name of the element")), "elementName"),
                params -> getElementProperties(mcreator, params));
        mcpServer.registerTool("searchElements", "Search mod elements by name or type",
                objectSchema(props("query", stringSchema("Search string")), "query"),
                params -> searchElements(mcreator, params));
        mcpServer.registerTool("deleteElement", "Delete mod element",
                objectSchema(props("elementName", stringSchema("Name of element to delete")), "elementName"),
                params -> deleteElement(mcreator, params));
        mcpServer.registerTool("validateElement", "Validate a mod element for missing textures or references",
                objectSchema(props("elementName", stringSchema("Name of element to validate")), "elementName"),
                params -> validateElement(mcreator, params));
        mcpServer.registerTool("validateWorkspace", "Validate the entire workspace",
                objectSchema(), params -> validateWorkspace(mcreator));

        // Generic element creation
        mcpServer.registerTool("createElement", "Create a customized mod element",
                objectSchema(props(
                        "elementType", stringSchema("Type of element to create"),
                        "elementName", stringSchema("Name of the new element"),
                        "properties", objectPropSchema("Element-specific customization properties")
                ), "elementType", "elementName"),
                params -> createElement(mcreator, params));

        // Beginner-friendly overlay creation. This helper hides MCreator's raw
        // GUIComponent serialization while still producing ordinary Overlay elements.
        mcpServer.registerTool("createHudOverlay", "Create a visible in-game HUD overlay with simple labels and screen images",
                objectSchema(props(
                        "elementName", stringSchema("Name of the new overlay element"),
                        "text", stringSchema("Convenience text for one centered HUD label"),
                        "x", integerSchema("Label X position in MCreator's 427x240 design grid"),
                        "y", integerSchema("Label Y position in MCreator's 427x240 design grid"),
                        "anchor", stringSchema("Anchor point such as TOP_LEFT, TOP_CENTER, CENTER, or BOTTOM_RIGHT"),
                        "color", stringSchema("Label color as #RRGGBB, 0xRRGGBB, or a decimal RGB integer"),
                        "shadow", booleanSchema("Draw the convenience label with a shadow"),
                        "labels", arraySchema("List of label objects: text, x, y, anchor, color, shadow, center, optional condition/name", "object"),
                        "images", arraySchema("List of image objects: texture, x, y, anchor, use1Xscale, center, optional condition", "object"),
                        "baseTexture", stringSchema("Optional fullscreen screen texture for the overlay"),
                        "priority", stringSchema("Overlay render priority (default NORMAL)"),
                        "overlayTarget", stringSchema("Overlay target screen (default Ingame)"),
                        "displayCondition", stringSchema("Optional procedure element controlling whether the whole overlay renders")
                ), "elementName"),
                params -> createHudOverlay(mcreator, params));

        // Beginner-friendly interactive GUI creation. This helper hides the raw
        // GUIComponent constructors for common container-screen widgets while
        // still producing an ordinary MCreator GUI element.
        mcpServer.registerTool("createInteractiveGui", "Create an interactive container GUI with labels, images, buttons, slots, text fields, and checkboxes",
                objectSchema(props(
                        "elementName", stringSchema("Name of the new GUI element"),
                        "text", stringSchema("Convenience title text for one centered GUI label"),
                        "x", integerSchema("Title X position in MCreator's 427x240 design grid"),
                        "y", integerSchema("Title Y position in MCreator's 427x240 design grid"),
                        "color", stringSchema("Title color as #RRGGBB, 0xRRGGBB, or a decimal RGB integer"),
                        "shadow", booleanSchema("Draw the convenience title with a shadow"),
                        "width", integerSchema("GUI width in generated screen pixels (default 176)"),
                        "height", integerSchema("GUI height in generated screen pixels (default 166)"),
                        "inventory", booleanSchema("Use an inventory/container GUI type; defaults to true when slots are supplied"),
                        "type", integerSchema("Advanced MCreator GUI type override (0 without player inventory, 1 with inventory)"),
                        "renderBgLayer", booleanSchema("Render the generated GUI background texture"),
                        "doesPauseGame", booleanSchema("Pause single-player game while this GUI is open"),
                        "inventoryOffsetX", integerSchema("Player inventory X offset"),
                        "inventoryOffsetY", integerSchema("Player inventory Y offset"),
                        "labels", arraySchema("List of label objects: text, x, y, anchor, color, shadow, center, optional condition/name", "object"),
                        "images", arraySchema("List of image objects: texture, x, y, anchor, use1Xscale, center, optional condition", "object"),
                        "buttons", arraySchema("List of button objects: text, x, y, width, height, onClick procedure, optional name/display condition", "object"),
                        "imageButtons", arraySchema("List of image button objects: texture, hoveredTexture, x, y, onClick procedure, optional name/display condition", "object"),
                        "inputSlots", arraySchema("List of input slot objects: optional id, x, y, color, inputLimit item, event procedure names", "object"),
                        "outputSlots", arraySchema("List of output slot objects: optional id, x, y, color, event procedure names", "object"),
                        "textFields", arraySchema("List of text field objects: name, x, y, width, height, placeholder", "object"),
                        "checkboxes", arraySchema("List of checkbox objects: text, x, y, optional name and checked procedure element name", "object"),
                        "onOpen", stringSchema("Optional procedure element run when the GUI opens"),
                        "onTick", stringSchema("Optional procedure element run every GUI tick"),
                        "onClosed", stringSchema("Optional procedure element run when the GUI closes")
                ), "elementName"),
                params -> createInteractiveGui(mcreator, params));

        // Per-type creation shortcuts
        for (ModElementType type : ModElementTypeLoader.getAllModElementTypes()) {
            String typeName = type.getRegistryName();
            String toolName = "create" + capitalize(typeName);
            String displayName = type.getReadableName();
            mcpServer.registerTool(toolName, "Create a " + displayName + " mod element",
                    objectSchema(props(
                            "elementName", stringSchema("Name of the new " + displayName),
                            "properties", objectPropSchema("Customization properties for the " + displayName)
                    ), "elementName"),
                    params -> createTypedElement(mcreator, typeName, params));
        }

        // Bedrock alias tools
        mcpServer.registerTool("createBedrockItem", "Create a Bedrock item",
                objectSchema(props("elementName", stringSchema("Name of the Bedrock item"),
                        "properties", objectPropSchema("Customization properties")), "elementName"),
                params -> createTypedElement(mcreator, "beitem", params));
        mcpServer.registerTool("createBedrockBlock", "Create a Bedrock block",
                objectSchema(props("elementName", stringSchema("Name of the Bedrock block"),
                        "properties", objectPropSchema("Customization properties")), "elementName"),
                params -> createTypedElement(mcreator, "beblock", params));
        mcpServer.registerTool("createBedrockEntity", "Create a Bedrock entity",
                objectSchema(props("elementName", stringSchema("Name of the Bedrock entity"),
                        "properties", objectPropSchema("Customization properties")), "elementName"),
                params -> createTypedElement(mcreator, "beentity", params));

        // Data-pack style helpers
        mcpServer.registerTool("registerLootTable", "Create a loot table element",
                objectSchema(props("elementName", stringSchema("Name of the loot table"),
                        "properties", objectPropSchema("Loot table properties")), "elementName"),
                params -> createTypedElement(mcreator, "loottable", params));
        mcpServer.registerTool("registerAdvancement", "Create an advancement element",
                objectSchema(props("elementName", stringSchema("Name of the advancement"),
                        "properties", objectPropSchema("Advancement properties")), "elementName"),
                params -> createTypedElement(mcreator, "achievement", params));
        mcpServer.registerTool("registerFunction", "Create a function element",
                objectSchema(props("elementName", stringSchema("Name of the function"),
                        "properties", objectPropSchema("Function properties")), "elementName"),
                params -> createTypedElement(mcreator, "function", params));

        // Asset management
        mcpServer.registerTool("listTexturesByType", "List textures in the workspace",
                objectSchema(props("type", stringSchema("Texture type: BLOCK, ITEM, ENTITY, etc."))),
                params -> listTexturesByType(mcreator, params));
        mcpServer.registerTool("importTexture", "Import a texture into the workspace",
                objectSchema(props(
                        "textureName", stringSchema("Name for the texture"),
                        "sourcePath", stringSchema("Source file path or base64 data URI"),
                        "textureType", stringSchema("Texture type: BLOCK, ITEM, ENTITY, etc."),
                        "width", stringSchema("Optional target width"),
                        "height", stringSchema("Optional target height"),
                        "animation", stringSchema("Generate .mcmeta animation file (true/false)"),
                        "frameTime", stringSchema("Animation frame time in ticks")
                ), "textureName", "sourcePath", "textureType"),
                params -> importTexture(mcreator, params));
        mcpServer.registerTool("deleteTexture", "Delete a texture from the workspace",
                objectSchema(props(
                        "textureName", stringSchema("Texture name"),
                        "textureType", stringSchema("Texture type: BLOCK, ITEM, ENTITY, etc.")
                ), "textureName", "textureType"),
                params -> deleteTexture(mcreator, params));
        mcpServer.registerTool("listModels", "List custom models in the workspace",
                objectSchema(), params -> listModels(mcreator));
        mcpServer.registerTool("listAnimations", "List Java model animations in the workspace",
                objectSchema(), params -> listAnimations(mcreator));
        mcpServer.registerTool("importAnimation", "Import a Java model animation into the workspace",
                objectSchema(props(
                        "sourcePath", stringSchema("Source .java animation file"),
                        "overwrite", booleanSchema("Replace an existing animation with the same class name")
                ), "sourcePath"),
                params -> importAnimation(mcreator, params));
        mcpServer.registerTool("deleteAnimation", "Delete a Java model animation from the workspace",
                objectSchema(props("animationName", stringSchema("Animation class/file name")), "animationName"),
                params -> deleteAnimation(mcreator, params));
        mcpServer.registerTool("importModel", "Import a model into the workspace",
                objectSchema(props(
                        "modelName", stringSchema("Name for the model"),
                        "sourcePath", stringSchema("Source file path")
                ), "modelName", "sourcePath"),
                params -> importModel(mcreator, params));
        mcpServer.registerTool("deleteModel", "Delete a model from the workspace",
                objectSchema(props("modelName", stringSchema("Model name")), "modelName"),
                params -> deleteModel(mcreator, params));
        mcpServer.registerTool("getAssetMetadata", "Get metadata for an asset",
                objectSchema(props(
                        "assetName", stringSchema("Asset name"),
                        "assetType", stringSchema("Asset type: texture, model")
                ), "assetName", "assetType"),
                params -> getAssetMetadata(mcreator, params));

        // Workspace variables
        mcpServer.registerTool("listWorkspaceVariables", "List all mod variables in the workspace",
                objectSchema(), params -> listWorkspaceVariables(mcreator));
        mcpServer.registerTool("createVariable", "Create a workspace variable",
                objectSchema(props(
                        "variableName", stringSchema("Variable name"),
                        "variableType", stringSchema("Variable type"),
                        "scope", stringSchema("Variable scope"),
                        "defaultValue", objectPropSchema("Default value")
                ), "variableName", "variableType", "scope"),
                params -> createVariable(mcreator, params));
        mcpServer.registerTool("updateVariable", "Update an existing workspace variable",
                objectSchema(props(
                        "variableName", stringSchema("Variable name"),
                        "variableType", stringSchema("Variable type"),
                        "scope", stringSchema("Variable scope"),
                        "defaultValue", objectPropSchema("Default value")
                ), "variableName"),
                params -> updateVariable(mcreator, params));
        mcpServer.registerTool("deleteVariable", "Delete a workspace variable",
                objectSchema(props("variableName", stringSchema("Variable name")), "variableName"),
                params -> deleteVariable(mcreator, params));

        // Localization
        mcpServer.registerTool("getLocalizations", "Get localization strings for a language",
                objectSchema(props("language", stringSchema("Language code"))),
                params -> getLocalizations(mcreator, params));
        mcpServer.registerTool("setLocalization", "Set a localization string",
                objectSchema(props(
                        "key", stringSchema("Localization key"),
                        "language", stringSchema("Language code"),
                        "value", stringSchema("Localized value")
                ), "key", "language", "value"),
                params -> setLocalization(mcreator, params));
        mcpServer.registerTool("addLanguage", "Add a new language to the workspace",
                objectSchema(props("languageCode", stringSchema("Language code")), "languageCode"),
                params -> addLanguage(mcreator, params));

        // Build & export
        mcpServer.registerTool("buildForJavaEdition", "Build the workspace for Java Edition",
                objectSchema(props(
                        "includeClient", objectPropSchema("Build client artifacts"),
                        "includeServer", objectPropSchema("Build server artifacts")
                )),
                params -> buildForJavaEdition(mcreator, params));
        mcpServer.registerTool("exportResourcePack", "Export the generated resources as a resource pack",
                objectSchema(props("outputPath", stringSchema("Output directory path")), "outputPath"),
                params -> exportResourcePack(mcreator, params));
        mcpServer.registerTool("exportBehaviorPack", "Export behavior pack data",
                objectSchema(props("outputPath", stringSchema("Output directory path")), "outputPath"),
                params -> exportBehaviorPack(mcreator, params));
        mcpServer.registerTool("deployToGameFolder", "Deploy the mod to the Minecraft game folder",
                objectSchema(props(
                        "editionType", stringSchema("java or bedrock"),
                        "gameFolderPath", stringSchema("Target game folder path")
                ), "editionType", "gameFolderPath"),
                params -> deployToGameFolder(mcreator, params));

        // Testing
        mcpServer.registerTool("runClient", "Start Minecraft client",
                objectSchema(), params -> executeRunClient(mcreator));
        mcpServer.registerTool("runServer", "Start Minecraft server",
                objectSchema(), params -> executeRunServer(mcreator));

        // Advanced tools (events, workflows, Bedrock packs, test reporting)
        new McpAdvancedToolsService(this, mcpServer, mcreator).registerTools();

        // Extra tools (tags, creative tabs, backups, generator switching, procedure editing,
        // in-game verification, model validation/conversion)
        new McpExtraToolsService(this, mcpServer, mcreator).registerTools();

        // Lifecycle, asset pipeline, and CI/automation tools
        new McpLifecycleToolsService(this, mcpServer, mcreator).registerTools();

        // Publishing, log streaming, datapack/Bedrock file helpers, and client verification
        new McpPublishingAndVerificationService(this, mcpServer, mcreator).registerTools();

        LOG.info("Registered {} MCreator tools", mcpServer.getToolCount());
    }

    /**
     * Register tools that can be used before a workspace is loaded
     */
    public void registerNoWorkspaceTools(McpServer mcpServer) {
        LOG.info("Registering workspace-opening tools");

        mcpServer.registerTool("openWorkspace", "Open an MCreator workspace",
                objectSchema(props(
                        "workspacePath", stringSchema("Path to the workspace folder or .mcreator file")
                ), "workspacePath"),
                params -> executeOpenWorkspace(mcpServer, params));

        mcpServer.registerTool("createWorkspace", "Create a new MCreator workspace and optionally open it",
                objectSchema(props(
                        "workspacePath", stringSchema("Folder where the workspace should be created"),
                        "modid", stringSchema("Mod ID (lowercase letters, numbers, and underscores)"),
                        "modName", stringSchema("Display name (defaults to modid)"),
                        "generator", stringSchema("Generator name (default: latest stable NeoForge generator available in this MCreator install)"),
                        "packageName", stringSchema("Java package (default net.mcreator.<modid>)"),
                        "version", stringSchema("Mod version (default 1.0.0)"),
                        "author", stringSchema("Author name"),
                        "description", stringSchema("Mod description"),
                        "openWorkspace", stringSchema("Open the workspace after creation (true/false, default true)")
                ), "workspacePath", "modid"),
                params -> executeCreateWorkspace(mcpServer, params));

        mcpServer.registerTool("listRecentWorkspaces", "List recently opened MCreator workspaces",
                objectSchema(),
                params -> listRecentWorkspaces(params));
    }

    /**
     * Pick the newest NeoForge generator supplied by the currently running MCreator.
     * MCreator renames generators across releases (for example neoforge-26.1.2 became
     * neoforge-26.3 in 2026.3), so a hard-coded default would break every upgrade.
     */
    private String selectDefaultNeoForgeGenerator() {
        String best = null;
        int[] bestParts = new int[0];
        for (String key : Generator.GENERATOR_CACHE.keySet()) {
            if (!key.startsWith("neoforge-"))
                continue;
            String[] tokens = key.substring("neoforge-".length()).split("\\.");
            int[] parts = new int[tokens.length];
            for (int i = 0; i < tokens.length; i++) {
                try {
                    parts[i] = Integer.parseInt(tokens[i]);
                } catch (NumberFormatException e) {
                    parts[i] = -1;
                }
            }
            if (best == null || compareVersionParts(parts, bestParts) > 0) {
                best = key;
                bestParts = parts;
            }
        }
        return best != null ? best : "neoforge-26.3";
    }

    /**
     * Restore the executable bit on gradlew after asynchronous generator setup.
     * MCreator 2026.3 extracts wrapper scripts without executable permissions; its
     * own Tooling API sync does not care, but direct MCP/user Gradle commands do.
     */
    private void normalizeGradlewExecutableAsync(File workspaceFolder) {
        Thread normalizer = new Thread(() -> {
            File setupInfo = new File(new File(workspaceFolder, ".mcreator"), "setupInfo");
            long deadline = System.currentTimeMillis() + 300_000;
            while (!setupInfo.exists() && System.currentTimeMillis() < deadline) {
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
            File gradlew = new File(workspaceFolder, "gradlew");
            if (gradlew.isFile() && !gradlew.canExecute()) {
                if (gradlew.setExecutable(true, false))
                    LOG.info("Restored executable permission on {}", gradlew.getAbsolutePath());
                else
                    LOG.warn("Could not restore executable permission on {}", gradlew.getAbsolutePath());
            }
        }, "mcp-gradlew-permissions");
        normalizer.setDaemon(true);
        normalizer.start();
    }

    private int compareVersionParts(int[] left, int[] right) {
        int length = Math.max(left.length, right.length);
        for (int i = 0; i < length; i++) {
            int a = i < left.length ? left[i] : 0;
            int b = i < right.length ? right[i] : 0;
            if (a != b)
                return Integer.compare(a, b);
        }
        return 0;
    }

    /**
     * Create a workspace on disk using MCreator's own workspace model, then optionally open it.
     */
    private McpTypes.ToolResult executeCreateWorkspace(McpServer mcpServer, Map<String, Object> params) {
        String workspacePath = stringParam(params, "workspacePath");
        String modid = stringParam(params, "modid");
        if (workspacePath == null || workspacePath.isBlank()) return createErrorResult("workspacePath is required");
        if (modid == null || modid.isBlank()) return createErrorResult("modid is required");

        modid = modid.toLowerCase(Locale.ROOT);
        if (!modid.matches("[a-z][a-z0-9_]*")) {
            return createErrorResult("modid must start with a letter and contain only lowercase letters, numbers, and underscores");
        }

        String generator = stringParam(params, "generator");
        if (generator == null || generator.isBlank())
            generator = selectDefaultNeoForgeGenerator();
        if (!Generator.GENERATOR_CACHE.containsKey(generator)) {
            return createErrorResult("Unknown generator '" + generator + "'. Available: "
                    + String.join(", ", Generator.GENERATOR_CACHE.keySet()));
        }

        File workspaceFolder = new File(workspacePath);
        if (workspaceFolder.exists() && workspaceFolder.isDirectory()) {
            String[] existing = workspaceFolder.list();
            if (existing != null && existing.length > 0) {
                return createErrorResult("Workspace folder is not empty: " + workspaceFolder.getAbsolutePath());
            }
        } else if (workspaceFolder.exists()) {
            return createErrorResult("Workspace path exists and is not a folder: " + workspaceFolder.getAbsolutePath());
        }

        String modName = stringParam(params, "modName", modid);
        String packageName = stringParam(params, "packageName", "net.mcreator." + modid);
        String version = stringParam(params, "version", "1.0.0");
        String author = stringParam(params, "author");
        String description = stringParam(params, "description");
        boolean openAfterCreate = toBoolean(params.get("openWorkspace"), true);
        File workspaceFile = new File(workspaceFolder, modid + ".mcreator");

        try {
            AtomicReference<Workspace> created = new AtomicReference<>();
            String finalModid = modid;
            String finalGenerator = generator;
            SwingUtilities.invokeAndWait(() -> {
                WorkspaceSettings settings = new WorkspaceSettings(finalModid);
                settings.setModName(modName);
                settings.setVersion(version);
                settings.setDescription(description);
                settings.setAuthor(author);
                settings.setModElementsPackage(packageName);
                settings.setCurrentGenerator(finalGenerator);
                created.set(Workspace.createWorkspace(workspaceFile, settings));
            });

            Workspace workspace = created.get();
            if (workspace == null) return createErrorResult("MCreator did not return a created workspace");

            normalizeGradlewExecutableAsync(workspaceFolder);

            workspace.close();

            Map<String, Object> creation = new LinkedHashMap<>();
            creation.put("workspaceFile", workspaceFile.getAbsolutePath());
            creation.put("workspaceFolder", workspaceFolder.getAbsolutePath());
            creation.put("modid", modid);
            creation.put("generator", generator);

            if (openAfterCreate) {
                McpTypes.ToolResult openResult = executeOpenWorkspace(mcpServer,
                        Map.of("workspacePath", workspaceFile.getAbsolutePath()));
                creation.put("openWorkspace", !Boolean.TRUE.equals(openResult.getIsError()));
                if (Boolean.TRUE.equals(openResult.getIsError())) {
                    return createErrorResult("Workspace created but failed to open: " + objectMapper.writeValueAsString(creation));
                }
            }

            creation.put("created", true);
            return createSuccessResult("Created workspace " + workspaceFile.getAbsolutePath() + "\n"
                    + objectMapper.writeValueAsString(creation));
        } catch (Exception e) {
            LOG.error("Failed to create workspace", e);
            return createErrorResult("Failed to create workspace: " + e.getMessage());
        }
    }

    /**
     * Opens a workspace file or rebinds this server to an already-open window.
     *
     * <p>The EDT lookup and rebind are intentionally atomic. Without that, a
     * user closing the window between the lookup and registration could leave
     * MCP bound to a dead workspace. When a matching window exists this method
     * does not create a duplicate MCreator window; it focuses the existing one
     * and swaps the server's workspace/tool handlers to it.</p>
     */
    private McpTypes.ToolResult executeOpenWorkspace(McpServer mcpServer, Map<String, Object> params) {
        String workspacePath = (String) params.get("workspacePath");
        if (workspacePath == null || workspacePath.isBlank()) {
            return createErrorResult("workspacePath is required");
        }

        MCreatorApplication application = mcpServer.getMCreatorApplication();
        if (application == null) {
            return createErrorResult("MCreator application is not available; the plugin may have started before the application finished loading");
        }

        File selected = new File(workspacePath);
        if (selected.isDirectory()) {
            File mcreatorFile = new File(selected, selected.getName() + ".mcreator");
            if (mcreatorFile.exists()) {
                selected = mcreatorFile;
            } else {
                File[] candidates = selected.listFiles((dir, name) -> name.endsWith(".mcreator") && new File(dir, name).isFile());
                if (candidates != null && candidates.length > 0) {
                    selected = candidates[0];
                }
            }
        }
        final File file = selected;

        if (!file.exists()) {
            return createErrorResult("Workspace file not found: " + file.getAbsolutePath());
        }

        try {
            AtomicReference<MCreator> existingRef = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> {
                MCreator existing = findOpenMCreator(application, file);
                if (existing != null) {
                    existing.requestFocusInWindow();
                    existing.toFront();
                    mcpServer.setWorkspace(existing.getWorkspace());
                    mcpServer.clearTools();
                    registerTools(mcpServer, existing);
                    existingRef.set(existing);
                }
            });
            if (existingRef.get() != null) {
                return createSuccessResult("Rebound MCP server to already-open workspace "
                        + file.getAbsolutePath());
            }

            AtomicReference<MCreator> ref = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> ref.set(application.openWorkspaceInMCreator(file)));
            MCreator newMCreator = ref.get();
            if (newMCreator != null) {
                return createSuccessResult("Opened workspace " + file.getAbsolutePath() +
                        " in a new MCreator window");
            } else {
                return createErrorResult("MCreator returned null when opening workspace");
            }
        } catch (Exception e) {
            LOG.error("Failed to open workspace", e);
            return createErrorResult("Failed to open workspace: " + e.getMessage());
        }
    }

    private MCreator findOpenMCreator(MCreatorApplication application, File workspaceFile) {
        try {
            String target = workspaceFile.getCanonicalPath();
            for (MCreator mcreator : application.getOpenMCreators()) {
                if (mcreator.getWorkspace() != null
                        && mcreator.getWorkspace().getFileManager() != null) {
                    File openFile = mcreator.getWorkspace().getFileManager().getWorkspaceFile();
                    if (openFile != null && openFile.getCanonicalPath().equals(target))
                        return mcreator;
                }
            }
        } catch (Exception e) {
            LOG.warn("Could not inspect open MCreator workspaces: {}", e.getMessage());
        }
        return null;
    }

    /**
     * List recently opened MCreator workspaces without requiring a loaded workspace
     */
    private McpTypes.ToolResult listRecentWorkspaces(Map<String, Object> params) {
        File recent = new File(System.getProperty("user.home"), ".mcreator/recentworkspaces");
        if (!recent.exists()) {
            return createSuccessResult("No recent workspaces found");
        }
        try {
            com.fasterxml.jackson.databind.JsonNode node = objectMapper.readTree(recent);
            return createSuccessResult(objectMapper.writeValueAsString(node));
        } catch (IOException e) {
            LOG.error("Failed to read recent workspaces", e);
            return createErrorResult("Failed to read recent workspaces: " + e.getMessage());
        }
    }

    /**
     * Build workspace tool
     */
    private McpTypes.ToolResult executeBuildWorkspace(MCreator mcreator) {
        LOG.info("Executing buildWorkspace tool");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) {
                return createErrorResult("No workspace loaded");
            }

            McpTypes.ToolResult regenResult = regenerateWorkspaceCode(workspace);
            if (Boolean.TRUE.equals(regenResult.getIsError()))
                return regenResult;

            // Trigger the Gradle build task via the MCreator console
            mcreator.getGradleConsole().exec("build");

            return createSuccessResult("Workspace build initiated successfully");

        } catch (Exception e) {
            LOG.error("Error building workspace", e);
            return createErrorResult("Failed to build workspace: " + e.getMessage());
        }
    }

    /**
     * Get workspace information
     */
    private McpTypes.ToolResult getWorkspaceInfo(MCreator mcreator) {
        LOG.info("Executing getWorkspaceInfo tool");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) {
                return createErrorResult("No workspace loaded");
            }

            Map<String, Object> info = new HashMap<>();
            info.put("name", workspace.getWorkspaceSettings().getModName());
            info.put("version", workspace.getWorkspaceSettings().getVersion());
            info.put("author", workspace.getWorkspaceSettings().getAuthor());
            info.put("description", workspace.getWorkspaceSettings().getDescription());
            info.put("mcreatorVersion", String.valueOf(workspace.getMCreatorVersion()));
            info.put("elementCount", workspace.getModElements().size());
            info.put("workspaceFolder", workspace.getWorkspaceFolder().getAbsolutePath());

            String infoJson = objectMapper.writeValueAsString(info);
            return createSuccessResult("Workspace information retrieved:\n" + infoJson);

        } catch (Exception e) {
            LOG.error("Error getting workspace info", e);
            return createErrorResult("Failed to get workspace info: " + e.getMessage());
        }
    }

    /**
     * Regenerate code tool
     */
    private McpTypes.ToolResult executeRegenerateCode(MCreator mcreator) {
        LOG.info("Executing regenerateCode tool");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) {
                return createErrorResult("No workspace loaded");
            }

            return regenerateWorkspaceCode(workspace);

        } catch (Exception e) {
            LOG.error("Error regenerating code", e);
            return createErrorResult("Failed to regenerate code: " + e.getMessage());
        }
    }

    /**
     * Regenerates all generator output for the workspace.
     *
     * <p>This method performs more than a template loop because MCreator's
     * generator caches can be absent after a failed first setup. It restores the
     * settings back-reference, reloads Gradle import caches when needed,
     * generates base files before elements, generates procedures first so later
     * elements can reference them, runs resource setup, and patches known
     * generator import omissions. It mutates generated files under the workspace
     * but does not run the final Gradle build.</p>
     */
    McpTypes.ToolResult regenerateWorkspaceCode(Workspace workspace) {
        try {
            // MCreator 2026.2 dereferences the settings' workspace back-reference in
            // getRequiredMods()/getMCreatorDependencies(); it can be null after settings
            // reloads or when the workspace object was built outside readFromFS.
            workspace.getWorkspaceSettings().setWorkspace(workspace);
            Generator generator = workspace.getGenerator();
            if (generator == null)
                return createErrorResult("No generator available for the workspace");

            // Import-arrangement needs the generator's gradle cache (import tree). If the
            // workspace's first "setup" run failed or never ran, the cache is absent or empty
            // and generated Java files are written without imports. loadOrCreateGradleCaches()
            // no-ops once setup is marked done, so force a reload.
            net.mcreator.generator.GeneratorGradleCache gradleCache = generator.getGradleCache();
            if (gradleCache == null || gradleCache.getImportTree().isEmpty()) {
                try {
                    generator.reloadGradleCaches();
                } catch (Exception e) {
                    LOG.warn("Could not reload Gradle caches; generated Java may lack imports: {}",
                            e.getMessage());
                }
            }

            generator.generateBase(true);

            List<ModElement> elements = new ArrayList<>(workspace.getModElements());
            elements.sort(Comparator.comparingInt(me -> me.getType() == ModElementType.PROCEDURE ? 0 : 1));

            int generated = 0;
            for (ModElement me : elements) {
                GeneratableElement ge = me.getGeneratableElement();
                if (ge == null)
                    continue;

                List<GeneratorFile> files = generator.generateElement(ge, true, true);
                if (files != null && !files.isEmpty())
                    generated++;
            }

            generator.runResourceSetupTasks();
            patchInitImports(workspace);
            workspace.markDirty();

            return createSuccessResult("Code regenerated for " + generated + " elements");
        } catch (TemplateGeneratorException e) {
            LOG.error("Template generation error", e);
            return createErrorResult("Template generation failed: " + e.getMessage());
        } catch (Exception e) {
            LOG.error("Error regenerating workspace code", e);
            return createErrorResult("Failed to regenerate code: " + e.getMessage());
        }
    }

    /**
     * The Neoforge 1.21.1 generator's element init templates omit imports for newly generated
     * classes. Add wildcard imports for the subpackages that hold those classes.
     */
    private void patchInitImports(Workspace workspace) throws IOException {
        File srcDir = new File(workspace.getFolderManager().getWorkspaceFolder(), "src/main/java");
        if (!srcDir.exists()) return;

        Map<String, String> suffixToSubpackage = new LinkedHashMap<>();
        suffixToSubpackage.put("Blocks.java", ".block");
        suffixToSubpackage.put("Items.java", ".item");
        suffixToSubpackage.put("MobEffects.java", ".potion");
        suffixToSubpackage.put("Entities.java", ".entity");
        suffixToSubpackage.put("EntityRenderers.java", ".client.renderer");
        suffixToSubpackage.put("Particles.java", ".client.particle");
        suffixToSubpackage.put("Features.java", ".world.features");
        suffixToSubpackage.put("Potions.java", ".potion");

        try (java.util.stream.Stream<Path> paths = Files.walk(srcDir.toPath())) {
            List<Path> initFiles = paths
                    .filter(p -> p.getFileName() != null)
                    .filter(p -> suffixToSubpackage.keySet().stream().anyMatch(s -> p.toString().endsWith(s)))
                    .collect(Collectors.toList());
            for (Path p : initFiles) {
                String content = Files.readString(p);
                int pkgStart = content.indexOf("package ");
                int pkgEnd = content.indexOf(";", pkgStart);
                if (pkgStart < 0 || pkgEnd < 0) continue;
                String pkg = content.substring(pkgStart + 8, pkgEnd).trim();

                for (Map.Entry<String, String> e : suffixToSubpackage.entrySet()) {
                    if (p.toString().endsWith(e.getKey())) {
                        String targetPkg = pkg.replace(".init", e.getValue());
                        if (!packageHasJavaSources(srcDir, targetPkg))
                            break;
                        String importLine = "import " + targetPkg + ".*;";
                        if (!content.contains(importLine)) {
                            content = content.replaceFirst("package [^;]+;", "$0\n\n" + importLine);
                            Files.writeString(p, content);
                            LOG.info("Patched init import in {} for {}", p.getFileName(), targetPkg);
                        }
                        break;
                    }
                }
            }
        }
    }

    private boolean packageHasJavaSources(File srcDir, String packageName) {
        Path packageDir = srcDir.toPath().resolve(packageName.replace('.', '/'));
        if (!Files.isDirectory(packageDir))
            return false;
        try (java.util.stream.Stream<Path> files = Files.list(packageDir)) {
            return files.anyMatch(p -> p.getFileName().toString().endsWith(".java"));
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * List mod elements tool
     */
    private McpTypes.ToolResult listModElements(MCreator mcreator, Map<String, Object> params) {
        LOG.info("Executing listModElements tool");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) {
                return createErrorResult("No workspace loaded");
            }

            String elementType = (String) params.get("elementType");
            Collection<ModElement> elements = workspace.getModElements();

            // Filter by type if specified
            if (elementType != null && !elementType.trim().isEmpty()) {
                elements = elements.stream()
                    .filter(element -> element.getType().getRegistryName().equalsIgnoreCase(elementType.trim()))
                    .collect(Collectors.toList());
            }

            List<Map<String, Object>> elementList = elements.stream()
                .map(this::modElementToMap)
                .collect(Collectors.toList());

            Map<String, Object> result = new HashMap<>();
            result.put("elements", elementList);
            result.put("count", elementList.size());
            result.put("filteredBy", elementType);

            String resultJson = objectMapper.writeValueAsString(result);
            return createSuccessResult("Found " + elementList.size() + " mod elements:\n" + resultJson);

        } catch (Exception e) {
            LOG.error("Error listing mod elements", e);
            return createErrorResult("Failed to list mod elements: " + e.getMessage());
        }
    }

    /**
     * Creates one mod element from MCP JSON arguments.
     *
     * <p>The flow is: resolve the MCreator element type, reject duplicates,
     * construct {@code ModElement} and its concrete {@code GeneratableElement}
     * on the EDT, apply generator-safe defaults, overlay user properties through
     * {@link McpElementPropertyApplier}, and persist the element through
     * MCreator's {@code ModElementManager}. Generation is intentionally separate;
     * callers use {@code regenerateCode} or {@code buildWorkspace} afterward.</p>
     */
    McpTypes.ToolResult createElement(MCreator mcreator, Map<String, Object> params) {
        String elementType = (String) params.get("elementType");
        String elementName = (String) params.get("elementName");
        @SuppressWarnings("unchecked")
        Map<String, Object> properties = (Map<String, Object>) params.get("properties");

        LOG.info("Executing createElement tool: {} of type {}", elementName, elementType);

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) {
                return createErrorResult("No workspace loaded");
            }

            if (elementName == null || elementName.trim().isEmpty()) {
                return createErrorResult("Element name is required");
            }

            if (elementType == null || elementType.trim().isEmpty()) {
                return createErrorResult("Element type is required");
            }

            // Find the ModElementType
            ModElementType type = null;
            for (ModElementType met : ModElementTypeLoader.getAllModElementTypes()) {
                if (met.getRegistryName().equalsIgnoreCase(elementType.trim())) {
                    type = met;
                    break;
                }
            }

            if (type == null) {
                return createErrorResult("Unknown element type: " + elementType);
            }

            // Check if element already exists
            if (workspace.getModElementByName(elementName.trim()) != null) {
                return createErrorResult("Element with name '" + elementName.trim() + "' already exists");
            }

            // Create the element on EDT
            final ModElementType finalType = type;
            final String finalName = elementName.trim();

            javax.swing.SwingUtilities.invokeAndWait(() -> {
                ModElement element = new ModElement(workspace, finalName, finalType);

                // Instantiate the type-specific GeneratableElement so the generator has data to work with.
                // Without this the element is only an empty ModElement wrapper and will not generate code.
                try {
                    Class<? extends GeneratableElement> storageClass = finalType.getModElementStorageClass();
                    GeneratableElement generatableElement = storageClass.getDeclaredConstructor(ModElement.class)
                            .newInstance(element);

                    applyGeneratableElementDefaults(generatableElement, workspace, finalName);

                    if (properties != null) {
                        new McpElementPropertyApplier(workspace, finalType.getRegistryName(), finalName)
                                .applyProperties(generatableElement, properties);
                    }

                    workspace.getModElementManager().storeModElement(generatableElement);
                } catch (Exception e) {
                    throw new IllegalStateException("Could not instantiate generatable element for type "
                            + finalType.getRegistryName() + ": " + e.getMessage(), e);
                }

                workspace.addModElement(element);
                workspace.markDirty();
            });

            return createSuccessResult("Element '" + elementName + "' of type '" + elementType + "' created successfully");

        } catch (Exception e) {
            LOG.error("Error creating element", e);
            Throwable failure = e;
            while (failure instanceof java.lang.reflect.InvocationTargetException && failure.getCause() != null)
                failure = failure.getCause();
            return createErrorResult("Failed to create element: " + failure.getMessage());
        }
    }

    /**
     * Applies minimal safe defaults to a freshly instantiated GeneratableElement so the
     * generator and preview code do not fail on null fields. This is especially important
     * for texture holders, non-null strings, and numeric defaults.
     */
    void applyGeneratableElementDefaults(GeneratableElement generatableElement, Workspace workspace,
            String elementName) {
        List<Field> fields = new ArrayList<>();
        Class<?> clazz = generatableElement.getClass();
        while (clazz != null && clazz != Object.class) {
            fields.addAll(Arrays.asList(clazz.getDeclaredFields()));
            clazz = clazz.getSuperclass();
        }

        for (Field field : fields) {
            field.setAccessible(true);
            try {
                if (field.getType() == String.class && field.get(generatableElement) == null) {
                    if ("name".equals(field.getName()) || "commandName".equals(field.getName())) {
                        field.set(generatableElement, elementName);
                    } else if ("customModelName".equals(field.getName())) {
                        field.set(generatableElement, "Normal");
                    } else if ("destroyTool".equals(field.getName())) {
                        field.set(generatableElement, "Not specified");
                    } else if (field.getAnnotation(javax.annotation.Nullable.class) != null) {
                        // Leave nullable string fields untouched; GEValidator will handle required ones
                    } else {
                        LimitedOptions limited = field.getAnnotation(LimitedOptions.class);
                        if (limited != null && limited.value().length > 0) {
                            field.set(generatableElement, limited.value()[0]);
                        } else {
                            // Several GeneratableElement fields (e.g. Function.code) carry no
                            // nullability annotation at all; MCreator still expects them non-null
                            // in templates. Default every non-@Nullable String to "".
                            field.set(generatableElement, "");
                        }
                    }
                } else if (field.getType() == TextureHolder.class) {
                    TextureHolder current = (TextureHolder) field.get(generatableElement);
                    boolean needsItemTexture = generatableElement instanceof Plant || generatableElement instanceof SpecialEntity;
                    if (current == null && (!"itemTexture".equals(field.getName()) || needsItemTexture)) {
                        TextureType textureType = TextureType.ITEM;
                        TextureReference ref = field.getAnnotation(TextureReference.class);
                        if (ref != null) {
                            textureType = ref.value();
                        }
                        String placeholder = createPlaceholderTexture(workspace, textureType, "mcp_placeholder");
                        field.set(generatableElement, new TextureHolder(workspace, placeholder));
                    }
                } else if (MappableElement.class.isAssignableFrom(field.getType())) {
                    MappableElement current = (MappableElement) field.get(generatableElement);
                    if (current == null) {
                        setDefaultMappableElement(field, generatableElement, workspace);
                    }
                } else if (net.mcreator.element.parts.procedure.Procedure.class.isAssignableFrom(field.getType())) {
                    Object current = field.get(generatableElement);
                    if (current == null) {
                        setDefaultProcedureElement(field, generatableElement, workspace);
                    }
                } else if (isPrimitiveNumber(field.getType())) {
                    setNumericDefault(field, generatableElement);
                } else if (List.class.isAssignableFrom(field.getType())) {
                    if (field.get(generatableElement) == null) {
                        field.set(generatableElement, new ArrayList<>());
                    }
                } else if (Map.class.isAssignableFrom(field.getType())) {
                    if (field.get(generatableElement) == null) {
                        field.set(generatableElement, new HashMap<>());
                    }
                } else if (field.getType().isArray()) {
                    Object arr = field.get(generatableElement);
                    if (arr == null) {
                        field.set(generatableElement, Array.newInstance(field.getType().getComponentType(), 0));
                    } else {
                        int len = Array.getLength(arr);
                        boolean hasNull = false;
                        for (int i = 0; i < len; i++) {
                            if (Array.get(arr, i) == null) {
                                hasNull = true;
                                break;
                            }
                        }
                        if (hasNull) {
                            field.set(generatableElement, Array.newInstance(field.getType().getComponentType(), 0));
                        }
                    }
                }
            } catch (Exception e) {
                LOG.warn("Failed to set default value for field {}: {}", field.getName(), e.getMessage());
            }
        }

        // Required fields that GEValidator does not auto-fill
        if (generatableElement instanceof Fluid fluid) {
            if (fluid.type == null || fluid.type.isEmpty()) fluid.type = "water";
        }
        if (generatableElement instanceof Achievement achievement) {
            if (achievement.triggerxml == null || achievement.triggerxml.isEmpty()) {
                achievement.triggerxml = "<xml xmlns=\"https://developers.google.com/blockly/xml\"><block type=\"advancement_trigger\" deletable=\"false\" x=\"40\" y=\"80\"><next><shadow type=\"custom_trigger\"></shadow></next></block></xml>";
            }
        }

        // MCreator's UI defaults Block renderType to 10 (solid block); leaving it at 0 skips model generation
        if (generatableElement instanceof Block && ((Block) generatableElement).renderType == 0) {
            ((Block) generatableElement).renderType = 10;
        }

        applyExtendedElementDefaults(generatableElement, workspace, elementName);

        // Run MCreator's own validator to fill in numeric/option defaults and ensure valid values
        try {
            GEValidator.validateAndTryToCorrect(generatableElement, null);
        } catch (Exception e) {
            LOG.warn("GE validation failed for element {}: {}", elementName, e.getMessage());
        }
    }

    /**
     * Applies safe defaults for newly-supported element types that the generic field loop does not cover.
     */
    private void applyExtendedElementDefaults(GeneratableElement generatableElement, Workspace workspace,
            String elementName) {
        try {
            if (generatableElement instanceof Projectile projectile) {
                if (projectile.entityModel == null || projectile.entityModel.isEmpty())
                    projectile.entityModel = "Default";
                if (projectile.customModelTexture == null)
                    projectile.customModelTexture = "";
                else if (!projectile.customModelTexture.isEmpty() && !projectile.customModelTexture.endsWith(".png"))
                    projectile.customModelTexture += ".png";
            }

            if (generatableElement instanceof LivingEntity living) {
                if (living.mobModelName == null || living.mobModelName.isEmpty())
                    living.mobModelName = "Default";
            }

            if (generatableElement instanceof Dimension dimension) {
                // Match MCreator's UI defaults and fill values the templates dereference unconditionally.
                if (dimension.worldGenType == null || dimension.worldGenType.isEmpty())
                    dimension.worldGenType = "Normal world gen";
                if (dimension.biomesInDimension == null)
                    dimension.biomesInDimension = new ArrayList<>();
                if (dimension.biomesInDimension.isEmpty())
                    dimension.biomesInDimension.add(new BiomeEntry(workspace, "plains"));
                if (dimension.mainFillerBlock == null || dimension.mainFillerBlock.isEmpty())
                    dimension.mainFillerBlock = new MItemBlock(workspace, "Blocks.STONE#0");
                if (dimension.fluidBlock == null || dimension.fluidBlock.isEmpty())
                    dimension.fluidBlock = new MItemBlock(workspace, "Blocks.WATER");
                if (dimension.portalFrame == null || dimension.portalFrame.isEmpty())
                    dimension.portalFrame = new MItemBlock(workspace, "Blocks.STONE#0");
                if (dimension.igniterName == null || dimension.igniterName.isEmpty())
                    dimension.igniterName = elementName;
                dimension.bedWorks = true;
                dimension.imitateOverworldBehaviour = true;
                dimension.hasSkyLight = true;
                dimension.hasRaids = true;
                dimension.maxMonsterSpawnLightLimit = 7;
            }

            if (generatableElement instanceof Projectile projectile) {
                // The projectile template calls `new ItemStack(<item>)`; an empty
                // item renders `new ItemStack()` which does not compile.
                if (projectile.projectileItem == null || projectile.projectileItem.isEmpty())
                    projectile.projectileItem = new MItemBlock(workspace, "Items.ARROW");
            }

            if (generatableElement instanceof Plant plant) {
                if (plant.customModelName == null || plant.customModelName.isEmpty())
                    plant.customModelName = "Cross model";
            }

            if (generatableElement instanceof Feature feature) {
                if (feature.generationStep == null)
                    feature.generationStep = new GenerationStep(workspace, "UNDERGROUND_ORES");
                if (feature.generateCondition == null)
                    feature.generateCondition = new Procedure(null);
                if (feature.featurexml == null || feature.featurexml.isEmpty()) {
                    feature.featurexml = "<xml xmlns=\"https://developers.google.com/blockly/xml\"><block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\"><value name=\"feature\"><block type=\"feature_simple_block\"><value name=\"block\"><block type=\"blockstate_selector\"><mutation inputs=\"0\"/><field name=\"block\">minecraft:stone</field></block></value><field name=\"schedule_tick\">FALSE</field></block></value></block></xml>";
                }
            }

            if (generatableElement instanceof Structure structure) {
                if (structure.generationStep == null)
                    structure.generationStep = new GenerationStep(workspace, "SURFACE_STRUCTURES");
                if (structure.restrictionBiomes == null)
                    structure.restrictionBiomes = new ArrayList<>();
                if (structure.ignoredBlocks == null)
                    structure.ignoredBlocks = new ArrayList<>();
                if (structure.terrainAdaptation == null)
                    structure.terrainAdaptation = "beard_box";
                if (structure.surfaceDetectionType == null)
                    structure.surfaceDetectionType = "WORLD_SURFACE_WG";
                if (structure.startHeightProviderType == null)
                    structure.startHeightProviderType = "uniform";
                if (structure.projection == null)
                    structure.projection = "rigid";
                if (structure.structure == null)
                    structure.structure = "";
            }

            if (generatableElement instanceof Command command) {
                if (command.commandName == null || command.commandName.isEmpty())
                    command.commandName = elementName.toLowerCase(Locale.ROOT);
                if (command.type == null || command.type.isEmpty())
                    command.type = "STANDARD";
                if (command.permissionLevel == null || command.permissionLevel.isEmpty())
                    command.permissionLevel = "4";
                if (command.argsxml == null || command.argsxml.isEmpty())
                    command.argsxml = "<xml xmlns=\"https://developers.google.com/blockly/xml\"><block type=\"args_start\" deletable=\"false\" x=\"40\" y=\"40\"><next><block type=\"call_procedure\"><field name=\"procedure\"></field></block></next></block></xml>";
            }

            if (generatableElement instanceof Painting painting) {
                if (painting.title == null || painting.title.isEmpty())
                    painting.title = elementName;
                if (painting.author == null || painting.author.isEmpty())
                    painting.author = workspace.getWorkspaceSettings().getAuthor();
                if (painting.width == 0)
                    painting.width = 16;
                if (painting.height == 0)
                    painting.height = 16;
            }

            if (generatableElement instanceof BannerPattern banner) {
                if (banner.name == null || banner.name.isEmpty())
                    banner.name = elementName.toLowerCase(Locale.ROOT);
            }

            if (generatableElement instanceof DamageType damage) {
                if (damage.scaling == null || damage.scaling.isEmpty())
                    damage.scaling = "never";
                if (damage.effects == null)
                    damage.effects = "";
            }

            if (generatableElement instanceof GameRule gameRule) {
                if (gameRule.type == null || gameRule.type.isEmpty())
                    gameRule.type = "Boolean";
                if (gameRule.category == null)
                    gameRule.category = "MISC";
                if (gameRule.displayName == null)
                    gameRule.displayName = elementName;
                if (gameRule.description == null)
                    gameRule.description = "";
            }

            if (generatableElement instanceof Attribute attribute) {
                if (attribute.sentiment == null || attribute.sentiment.isEmpty())
                    attribute.sentiment = "positive";
                if (attribute.entities == null)
                    attribute.entities = new ArrayList<>();
            }

            if (generatableElement instanceof KeyBinding key) {
                if (key.keyBindingName == null)
                    key.keyBindingName = elementName;
                if (key.keyBindingCategoryKey == null)
                    key.keyBindingCategoryKey = "key.categories.misc";
                if (key.triggerKey == null)
                    key.triggerKey = new KeyButton(workspace, "UNKNOWN");
            }

            if (generatableElement instanceof VillagerProfession prof) {
                if (prof.pointOfInterest == null || prof.pointOfInterest.getUnmappedValue().isEmpty())
                    prof.pointOfInterest = new MItemBlock(workspace, "Blocks.CRAFTING_TABLE");
                if (prof.actionSound == null || prof.actionSound.getUnmappedValue().isEmpty())
                    prof.actionSound = new Sound(workspace, "entity.villager.work_librarian");
                if (prof.professionTextureFile == null)
                    prof.professionTextureFile = "";
                if (prof.zombifiedProfessionTextureFile == null)
                    prof.zombifiedProfessionTextureFile = "";
                if (prof.hat == null)
                    prof.hat = "None";
            }

            if (generatableElement instanceof VillagerTrade trade) {
                if (trade.villagerProfession == null || trade.villagerProfession.getUnmappedValue().isEmpty())
                    trade.villagerProfession = new ProfessionEntry(workspace, "ARMORER");
                if (trade.trades == null)
                    trade.trades = new ArrayList<>();
            }

            if (generatableElement instanceof PotionEffect effect) {
                if (effect.effectName == null || effect.effectName.isEmpty())
                    effect.effectName = elementName;
                if (effect.mobEffectCategory == null)
                    effect.mobEffectCategory = "NEUTRAL";
                if (effect.color == null)
                    effect.color = new java.awt.Color(0x6699ff);
                if (effect.particle == null || effect.particle.getUnmappedValue() == null
                        || effect.particle.getUnmappedValue().isEmpty())
                    effect.particle = new ParticleEntry(workspace, "EXPLOSION_NORMAL");
                if (effect.onAddedSound == null || effect.onAddedSound.getUnmappedValue() == null
                        || effect.onAddedSound.getUnmappedValue().isEmpty())
                    effect.onAddedSound = new Sound(workspace, "entity.villager.work_librarian");
                if (effect.modifiers == null)
                    effect.modifiers = new ArrayList<>();
            }

            if (generatableElement instanceof ArmorTrim trim) {
                if (trim.item == null || trim.item.getUnmappedValue() == null
                        || trim.item.getUnmappedValue().isEmpty())
                    trim.item = new MItemBlock(workspace, "Items.IRON_INGOT");
                if (trim.name == null)
                    trim.name = elementName.toLowerCase(Locale.ROOT);
                if (trim.armorTextureFile == null)
                    trim.armorTextureFile = "";
            }

            if (generatableElement instanceof ItemExtension ext) {
                if (ext.item == null)
                    ext.item = new MItemBlock(workspace, "");
                if (ext.fuelPower == null)
                    ext.fuelPower = new NumberProcedure(null, 0);
                if (ext.fuelSuccessCondition == null)
                    ext.fuelSuccessCondition = new Procedure(null);
                if (ext.dispenseSuccessCondition == null)
                    ext.dispenseSuccessCondition = new Procedure(null);
                if (ext.dispenseResultItemstack == null)
                    ext.dispenseResultItemstack = new Procedure(null);
            }

            if (generatableElement instanceof Overlay overlay) {
                if (overlay.components == null)
                    overlay.components = new ArrayList<>();
                if (overlay.baseTexture == null)
                    overlay.baseTexture = "";
                if (overlay.priority == null)
                    overlay.priority = "NORMAL";
                if (overlay.overlayTarget == null)
                    overlay.overlayTarget = new ScreenEntry(workspace, "Ingame");
                if (overlay.displayCondition == null)
                    overlay.displayCondition = new Procedure(null);
                if (overlay.gridSettings == null)
                    overlay.gridSettings = new GridSettings();
            }

            if (generatableElement instanceof GUI gui) {
                if (gui.components == null)
                    gui.components = new ArrayList<>();
                if (gui.gridSettings == null)
                    gui.gridSettings = new GridSettings();
                if (gui.onOpen == null)
                    gui.onOpen = new Procedure(null);
                if (gui.onTick == null)
                    gui.onTick = new Procedure(null);
                if (gui.onClosed == null)
                    gui.onClosed = new Procedure(null);
                if (gui.width == 0)
                    gui.width = 176;
                if (gui.height == 0)
                    gui.height = 166;
            }

            if (generatableElement instanceof SpecialEntity special) {
                if (special.name == null)
                    special.name = elementName;
                if (special.rarity == null)
                    special.rarity = "COMMON";
                if (special.creativeTabs == null)
                    special.creativeTabs = new ArrayList<>();
                if (special.itemTexture == null)
                    special.itemTexture = special.entityTexture;
            }
        } catch (Exception e) {
            LOG.warn("Failed to apply extended defaults for {}: {}", elementName, e.getMessage());
        }
    }

    private static boolean isPrimitiveNumber(Class<?> type) {
        return type == int.class || type == long.class || type == float.class || type == double.class
                || type == short.class || type == byte.class;
    }

    private void setNumericDefault(Field field, Object fieldHolder) throws IllegalAccessException {
        Numeric numeric = field.getAnnotation(Numeric.class);
        if (numeric == null || numeric.optional() || numeric.init() == 0)
            return;

        Object current = field.get(fieldHolder);
        if (current == null)
            return;

        boolean isZero = false;
        if (current instanceof Number number) {
            isZero = number.doubleValue() == 0;
        }
        if (!isZero)
            return;

        Class<?> type = field.getType();
        if (type == int.class || type == long.class || type == short.class || type == byte.class) {
            long value = (long) numeric.init();
            if (type == int.class) {
                field.set(fieldHolder, (int) value);
            } else if (type == long.class) {
                field.set(fieldHolder, value);
            } else if (type == short.class) {
                field.set(fieldHolder, (short) value);
            } else if (type == byte.class) {
                field.set(fieldHolder, (byte) value);
            }
        } else if (type == float.class) {
            field.set(fieldHolder, (float) numeric.init());
        } else if (type == double.class) {
            field.set(fieldHolder, numeric.init());
        }
    }

    private void setDefaultProcedureElement(Field field, Object fieldHolder, Workspace workspace) {
        try {
            Class<?> type = field.getType();
            java.lang.reflect.Constructor<?>[] constructors = type.getDeclaredConstructors();
            for (java.lang.reflect.Constructor<?> ctor : constructors) {
                ctor.setAccessible(true);
                Class<?>[] params = ctor.getParameterTypes();
                if (params.length == 1 && params[0] == String.class) {
                    field.set(fieldHolder, ctor.newInstance((String) null));
                    return;
                } else if (params.length == 2 && params[0] == String.class) {
                    Object secondArg = defaultProcedureReturnValue(params[1]);
                    if (secondArg != null) {
                        field.set(fieldHolder, ctor.newInstance((String) null, secondArg));
                        return;
                    }
                }
            }
        } catch (Exception e) {
            LOG.warn("Could not create default procedure element for field {}: {}", field.getName(), e.getMessage());
        }
    }

    private Object defaultProcedureReturnValue(Class<?> type) {
        if (type == double.class || type == Double.class) return 0.0;
        if (type == boolean.class || type == Boolean.class) return false;
        if (type == String.class) return "";
        if (type == List.class) return new ArrayList<String>();
        if (type == String[].class) return new String[0];
        return null;
    }

    /**
     * Instantiates a default MappableElement for fields that would otherwise remain null.
     * Some known types have safe defaults (e.g. StepSound), while optional types are left empty.
     */
    private void setDefaultMappableElement(Field field, Object fieldHolder, Workspace workspace) {
        try {
            Class<?> elementType = field.getType();
            java.lang.reflect.Constructor<?> ctor = elementType.getDeclaredConstructor(Workspace.class, String.class);
            ctor.setAccessible(true);

            String defaultValue = "";
            String typeName = elementType.getSimpleName();
            if ("StepSound".equals(typeName)) {
                defaultValue = "STONE";
            } else if ("AIPathNodeType".equals(typeName)) {
                defaultValue = "DEFAULT";
            } else if ("MItemBlock".equals(typeName) || "Sound".equals(typeName)) {
                defaultValue = "";
            } else {
                // For other mappable types, try to find the first valid data list entry
                MappableElement probe = (MappableElement) ctor.newInstance((Workspace) null, "");
                String mappingSource = probe.getNameMapper().getMappingSource();
                if (mappingSource != null) {
                    Map<String, ?> dataMap = DataListLoader.loadDataMap(mappingSource);
                    if (dataMap != null) {
                        for (String key : dataMap.keySet()) {
                            if (key != null && !key.isEmpty() && !key.startsWith("_")) {
                                defaultValue = key;
                                break;
                            }
                        }
                    }
                }
            }

            MappableElement value = (MappableElement) ctor.newInstance(workspace, defaultValue);
            field.set(fieldHolder, value);
        } catch (Exception e) {
            LOG.warn("Could not create default mappable element for field {}: {}", field.getName(), e.getMessage());
        }
    }

    /**
     * Creates a small placeholder texture PNG in the workspace if it does not yet exist
     * and returns the texture name (without extension) to use for model generation.
     */
    String createPlaceholderTexture(Workspace workspace, TextureType textureType, String name) {
        try {
            File texturesFolder = workspace.getFolderManager().getTexturesFolder(textureType);
            if (texturesFolder == null) {
                texturesFolder = new File(workspace.getFolderManager().getWorkspaceFolder(),
                        "src/main/resources/assets/" + workspace.getWorkspaceSettings().getModID() + "/textures/"
                                + textureType.getID() + "s");
            }
            texturesFolder.mkdirs();

            File textureFile = new File(texturesFolder, name + ".png");
            if (!textureFile.isFile()) {
                BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = image.createGraphics();
                g.setColor(new Color(0x2C9EEC));
                g.fillRect(0, 0, 16, 16);
                g.setColor(Color.WHITE);
                g.drawRect(0, 0, 15, 15);
                g.dispose();
                javax.imageio.ImageIO.write(image, "png", textureFile);
            }
        } catch (Exception e) {
            LOG.warn("Could not create placeholder texture for type {}: {}", textureType.getID(), e.getMessage());
        }
        return name;
    }

    /**
     * Delete element tool
     */
    private McpTypes.ToolResult deleteElement(MCreator mcreator, Map<String, Object> params) {
        String elementName = (String) params.get("elementName");

        LOG.info("Executing deleteElement tool: {}", elementName);

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) {
                return createErrorResult("No workspace loaded");
            }

            if (elementName == null || elementName.trim().isEmpty()) {
                return createErrorResult("Element name is required");
            }

            ModElement element = workspace.getModElementByName(elementName.trim());
            if (element == null) {
                return createErrorResult("Element '" + elementName + "' not found");
            }

            // Delete the element on EDT
            javax.swing.SwingUtilities.invokeAndWait(() -> {
                workspace.removeModElement(element);
                workspace.markDirty();
            });

            return createSuccessResult("Element '" + elementName + "' deleted successfully");

        } catch (Exception e) {
            LOG.error("Error deleting element", e);
            return createErrorResult("Failed to delete element: " + e.getMessage());
        }
    }

    /**
     * Get detailed workspace settings
     */
    private McpTypes.ToolResult getWorkspaceSettings(MCreator mcreator) {
        LOG.info("Executing getWorkspaceSettings tool");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) {
                return createErrorResult("No workspace loaded");
            }

            net.mcreator.workspace.settings.WorkspaceSettings settings = workspace.getWorkspaceSettings();
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("modName", settings.getModName());
            map.put("modId", settings.getModID());
            map.put("version", settings.getVersion());
            map.put("description", settings.getDescription());
            map.put("author", settings.getAuthor());
            map.put("websiteURL", settings.getWebsiteURL());
            map.put("license", settings.getLicense());
            map.put("modPicture", settings.getModPicture());
            map.put("credits", settings.getCredits());
            map.put("serverSideOnly", settings.isServerSideOnly());
            map.put("updateURL", settings.getUpdateURL());
            map.put("requiredMods", settings.getRequiredMods());
            map.put("dependencies", settings.getDependencies());
            map.put("dependants", settings.getDependants());
            map.put("mcreatorDependencies", settings.getMCreatorDependencies());
            map.put("currentGenerator", settings.getCurrentGenerator());

            String json = objectMapper.writeValueAsString(map);
            return createSuccessResult("Workspace settings retrieved:\n" + json);

        } catch (Exception e) {
            LOG.error("Error getting workspace settings", e);
            return createErrorResult("Failed to get workspace settings: " + e.getMessage());
        }
    }

    /**
     * Update workspace settings
     */
    private McpTypes.ToolResult updateWorkspaceSettings(MCreator mcreator, Map<String, Object> params) {
        LOG.info("Executing updateWorkspaceSettings tool");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) {
                return createErrorResult("No workspace loaded");
            }

            net.mcreator.workspace.settings.WorkspaceSettings settings = workspace.getWorkspaceSettings();
            List<String> updated = new ArrayList<>();

            for (Map.Entry<String, Object> entry : params.entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();
                if ("settings".equals(key) && value instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> settingsMap = (Map<String, Object>) value;
                    for (Map.Entry<String, Object> se : settingsMap.entrySet()) {
                        if (applyWorkspaceSetting(settings, se.getKey(), se.getValue()))
                            updated.add(se.getKey());
                    }
                } else if (!"workspace".equals(key)) {
                    if (applyWorkspaceSetting(settings, key, value))
                        updated.add(key);
                }
            }

            workspace.markDirty();

            return createSuccessResult("Updated workspace settings: " + updated);

        } catch (Exception e) {
            LOG.error("Error updating workspace settings", e);
            return createErrorResult("Failed to update workspace settings: " + e.getMessage());
        }
    }

    private boolean applyWorkspaceSetting(net.mcreator.workspace.settings.WorkspaceSettings settings, String key, Object value) {
        if (value == null)
            return false;
        try {
            switch (key.toLowerCase(Locale.ROOT)) {
            case "modname", "mod_name" -> {
                settings.setModName(String.valueOf(value));
                return true;
            }
            case "version" -> {
                settings.setVersion(String.valueOf(value));
                return true;
            }
            case "description" -> {
                settings.setDescription(String.valueOf(value));
                return true;
            }
            case "author" -> {
                settings.setAuthor(String.valueOf(value));
                return true;
            }
            case "websiteurl", "website" -> {
                settings.setWebsiteURL(String.valueOf(value));
                return true;
            }
            case "license" -> {
                settings.setLicense(String.valueOf(value));
                return true;
            }
            case "modpicture", "mod_picture" -> {
                settings.setModPicture(String.valueOf(value));
                return true;
            }
            case "credits" -> {
                settings.setCredits(String.valueOf(value));
                return true;
            }
            case "serversideonly" -> {
                settings.setServerSideOnly(toBoolean(value));
                return true;
            }
            case "updateurl", "update_url" -> {
                settings.setUpdateURL(String.valueOf(value));
                return true;
            }
            case "requiredmods", "required_mods" -> {
                settings.setRequiredMods(toStringSet(value));
                return true;
            }
            case "dependencies" -> {
                settings.setDependencies(toStringSet(value));
                return true;
            }
            case "dependants" -> {
                settings.setDependants(toStringSet(value));
                return true;
            }
            case "mcreatordependencies", "mcreator_dependencies" -> {
                settings.setMCreatorDependencies(toStringSet(value));
                return true;
            }
            case "modelementspackage", "mod_elements_package", "package" -> {
                settings.setModElementsPackage(String.valueOf(value));
                return true;
            }
            case "modid" -> {
                try {
                    java.lang.reflect.Field f = net.mcreator.workspace.settings.WorkspaceSettings.class.getDeclaredField("modid");
                    f.setAccessible(true);
                    f.set(settings, String.valueOf(value));
                    return true;
                } catch (Exception ex) {
                    LOG.warn("Could not set modid: {}", ex.getMessage());
                }
            }
            }
        } catch (Exception e) {
            LOG.warn("Could not set workspace setting {}: {}", key, e.getMessage());
        }
        return false;
    }

    private boolean toBoolean(Object value) {
        if (value instanceof Boolean b)
            return b;
        String s = String.valueOf(value).toLowerCase(Locale.ROOT);
        return "true".equals(s) || "yes".equals(s) || "1".equals(s) || "on".equals(s);
    }

    private Set<String> toStringSet(Object value) {
        Set<String> result = new HashSet<>();
        if (value instanceof String s) {
            if (!s.isEmpty())
                result.add(s);
        } else if (value instanceof Iterable<?> it) {
            for (Object o : it) {
                if (o != null && !String.valueOf(o).isEmpty())
                    result.add(String.valueOf(o));
            }
        } else if (value instanceof String[] arr) {
            for (String s : arr) {
                if (s != null && !s.isEmpty())
                    result.add(s);
            }
        }
        return result;
    }

    /**
     * List all available mod element types
     */
    private McpTypes.ToolResult listModElementTypes(MCreator mcreator) {
        LOG.info("Executing listModElementTypes tool");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) {
                return createErrorResult("No workspace loaded");
            }

            List<Map<String, Object>> types = new ArrayList<>();
            for (ModElementType<?> type : ModElementTypeLoader.getAllModElementTypes()) {
                Map<String, Object> map = new HashMap<>();
                map.put("registryName", type.getRegistryName());
                map.put("readableName", type.getReadableName());
                map.put("description", type.getDescription());
                map.put("storageClass", type.getModElementStorageClass().getSimpleName());
                types.add(map);
            }

            Map<String, Object> result = new HashMap<>();
            result.put("types", types);
            result.put("count", types.size());

            String json = objectMapper.writeValueAsString(result);
            return createSuccessResult("Available element types:\n" + json);

        } catch (Exception e) {
            LOG.error("Error listing element types", e);
            return createErrorResult("Failed to list element types: " + e.getMessage());
        }
    }

    /**
     * Get all properties of a mod element as JSON
     */
    private McpTypes.ToolResult getElementProperties(MCreator mcreator, Map<String, Object> params) {
        String elementName = (String) params.get("elementName");
        LOG.info("Executing getElementProperties tool: {}", elementName);

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) {
                return createErrorResult("No workspace loaded");
            }

            if (elementName == null || elementName.trim().isEmpty()) {
                return createErrorResult("Element name is required");
            }

            ModElement element = workspace.getModElementByName(elementName.trim());
            if (element == null) {
                return createErrorResult("Element '" + elementName + "' not found");
            }

            GeneratableElement ge = element.getGeneratableElement();
            if (ge == null) {
                return createErrorResult("Element has no generatable data");
            }

            String json = workspace.getModElementManager().generatableElementToJSON(ge);
            return createSuccessResult("Properties for '" + elementName + "':\n" + json);

        } catch (Exception e) {
            LOG.error("Error getting element properties", e);
            return createErrorResult("Failed to get element properties: " + e.getMessage());
        }
    }

    /**
     * Search elements by name or type
     */
    private McpTypes.ToolResult searchElements(MCreator mcreator, Map<String, Object> params) {
        String query = (String) params.get("query");
        LOG.info("Executing searchElements tool: {}", query);

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) {
                return createErrorResult("No workspace loaded");
            }

            if (query == null || query.trim().isEmpty()) {
                return createErrorResult("Query is required");
            }

            String lower = query.toLowerCase(Locale.ROOT);
            List<Map<String, Object>> results = workspace.getModElements().stream()
                    .filter(e -> e.getName().toLowerCase(Locale.ROOT).contains(lower)
                            || e.getType().getRegistryName().toLowerCase(Locale.ROOT).contains(lower))
                    .map(this::modElementToMap)
                    .toList();

            Map<String, Object> result = new HashMap<>();
            result.put("elements", results);
            result.put("count", results.size());

            String json = objectMapper.writeValueAsString(result);
            return createSuccessResult("Found " + results.size() + " matching elements:\n" + json);

        } catch (Exception e) {
            LOG.error("Error searching elements", e);
            return createErrorResult("Failed to search elements: " + e.getMessage());
        }
    }

    /**
     * Validate a mod element for missing textures, broken references, etc.
     */
    private McpTypes.ToolResult validateElement(MCreator mcreator, Map<String, Object> params) {
        String elementName = (String) params.get("elementName");
        LOG.info("Executing validateElement tool: {}", elementName);

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) {
                return createErrorResult("No workspace loaded");
            }

            if (elementName == null || elementName.trim().isEmpty()) {
                return createErrorResult("Element name is required");
            }

            ModElement element = workspace.getModElementByName(elementName.trim());
            if (element == null) {
                return createErrorResult("Element '" + elementName + "' not found");
            }

            GeneratableElement ge = element.getGeneratableElement();
            if (ge == null) {
                return createErrorResult("Element has no generatable data");
            }

            List<String> warnings = new ArrayList<>();
            List<String> errors = new ArrayList<>();
            validateGeneratableElement(ge, warnings);

            Map<String, Object> result = new HashMap<>();
            result.put("elementName", elementName);
            result.put("valid", errors.isEmpty());
            result.put("warnings", warnings);
            result.put("errors", errors);

            String json = objectMapper.writeValueAsString(result);
            return createSuccessResult("Validation result for '" + elementName + "':\n" + json);

        } catch (Exception e) {
            LOG.error("Error validating element", e);
            return createErrorResult("Failed to validate element: " + e.getMessage());
        }
    }

    private void validateGeneratableElement(GeneratableElement ge, List<String> warnings) {
        List<Field> fields = new ArrayList<>();
        Class<?> clazz = ge.getClass();
        while (clazz != null && clazz != Object.class) {
            fields.addAll(Arrays.asList(clazz.getDeclaredFields()));
            clazz = clazz.getSuperclass();
        }

        for (Field field : fields) {
            field.setAccessible(true);
            try {
                Object value = field.get(ge);
                if (value instanceof net.mcreator.element.parts.TextureHolder th) {
                    if (th.isEmpty()) {
                        warnings.add("Texture field '" + field.getName() + "' is empty");
                    }
                } else if (value instanceof net.mcreator.generator.mapping.MappableElement me) {
                    if (!MappableReferenceValidator.isValidReference(me)) {
                        warnings.add("Reference field '" + field.getName() + "' has invalid value: " + me.getUnmappedValue());
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * List textures in the workspace, optionally filtered by type
     */
    private McpTypes.ToolResult listTexturesByType(MCreator mcreator, Map<String, Object> params) {
        String typeName = (String) params.get("type");
        LOG.info("Executing listTexturesByType tool: {}", typeName);

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) {
                return createErrorResult("No workspace loaded");
            }

            List<Map<String, Object>> textures = new ArrayList<>();
            if (typeName != null && !typeName.trim().isEmpty()) {
                TextureType textureType;
                try {
                    textureType = TextureType.valueOf(typeName.trim().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    return createErrorResult("Unknown texture type: " + typeName);
                }
                List<File> files = workspace.getFolderManager().getTexturesList(textureType);
                for (File file : files) {
                    if (file.getName().toLowerCase(Locale.ROOT).endsWith(".png")) {
                        Map<String, Object> map = new HashMap<>();
                        map.put("name", file.getName().replaceAll("\\.png$", ""));
                        map.put("type", textureType.name());
                        map.put("path", file.getAbsolutePath());
                        textures.add(map);
                    }
                }
            } else {
                for (TextureType textureType : TextureType.values()) {
                    for (File file : workspace.getFolderManager().getTexturesList(textureType)) {
                        if (file.getName().toLowerCase(Locale.ROOT).endsWith(".png")) {
                            Map<String, Object> map = new HashMap<>();
                            map.put("name", file.getName().replaceAll("\\.png$", ""));
                            map.put("type", textureType.name());
                            map.put("path", file.getAbsolutePath());
                            textures.add(map);
                        }
                    }
                }
            }

            Map<String, Object> result = new HashMap<>();
            result.put("textures", textures);
            result.put("count", textures.size());

            String json = objectMapper.writeValueAsString(result);
            return createSuccessResult("Found " + textures.size() + " textures:\n" + json);

        } catch (Exception e) {
            LOG.error("Error listing textures", e);
            return createErrorResult("Failed to list textures: " + e.getMessage());
        }
    }

    /**
     * Run client tool
     */
    private McpTypes.ToolResult executeRunClient(MCreator mcreator) {
        LOG.info("Executing runClient tool");

        try {
            if (mcreator.getWorkspace() == null) {
                return createErrorResult("No workspace loaded");
            }

            // Execute run client on EDT without blocking the HTTP response
            javax.swing.SwingUtilities.invokeLater(() -> {
                mcreator.getActionRegistry().runClient.doAction();
            });

            return createSuccessResult("Minecraft client started successfully");

        } catch (Exception e) {
            LOG.error("Error running client", e);
            return createErrorResult("Failed to run client: " + e.getMessage());
        }
    }

    /**
     * Run server tool
     */
    private McpTypes.ToolResult executeRunServer(MCreator mcreator) {
        LOG.info("Executing runServer tool");

        try {
            if (mcreator.getWorkspace() == null) {
                return createErrorResult("No workspace loaded");
            }

            // Execute run server on EDT without blocking the HTTP response
            javax.swing.SwingUtilities.invokeLater(() -> {
                mcreator.getActionRegistry().runServer.doAction();
            });

            return createSuccessResult("Minecraft server started successfully");

        } catch (Exception e) {
            LOG.error("Error running server", e);
            return createErrorResult("Failed to run server: " + e.getMessage());
        }
    }

    /**
     * Helper method to convert ModElement to Map
     */
    private Map<String, Object> modElementToMap(ModElement element) {
        Map<String, Object> map = new HashMap<>();
        map.put("name", element.getName());
        map.put("type", element.getType().getRegistryName());
        map.put("isLocked", element.isCodeLocked());
        map.put("sortIndex", element.getName());
        return map;
    }

    /**
     * Helper method to create success result
     */
    McpTypes.ToolResult createSuccessResult(String message) {
        List<McpTypes.ToolContent> content = List.of(
            new McpTypes.ToolContent("text", message)
        );
        return new McpTypes.ToolResult(content, false);
    }

    /**
     * Helper method to create error result
     */
    McpTypes.ToolResult createErrorResult(String message) {
        List<McpTypes.ToolContent> content = List.of(
            new McpTypes.ToolContent("text", "Error: " + message)
        );
        return new McpTypes.ToolResult(content, true);
    }

    // ---- Additional tool implementations ----

    /**
     * Helper for per-type creation shortcuts. Injects the elementType parameter and delegates to createElement.
     */
    McpTypes.ToolResult createTypedElement(MCreator mcreator, String elementType, Map<String, Object> params) {
        Map<String, Object> copy = new HashMap<>(params != null ? params : Map.of());
        copy.put("elementType", elementType);
        return createElement(mcreator, copy);
    }

    /**
     * Creates an ordinary Overlay element from simple HUD-oriented parameters.
     * The label positions use MCreator's 427x240 editor coordinate system; the
     * generator scales those positions relative to the chosen anchor at runtime.
     */
    private McpTypes.ToolResult createHudOverlay(MCreator mcreator, Map<String, Object> params) {
        Map<String, Object> properties = new HashMap<>();
        Object labels = params.get("labels");
        Object images = params.get("images");

        if (labels != null)
            properties.put("hudLabels", labels);
        if (images != null)
            properties.put("hudImages", images);

        // With no explicit component lists, create a visible centered label so
        // even the smallest valid call produces a useful overlay. If callers only
        // supply images, they can omit text and get an image-only HUD instead.
        if (labels == null && (params.containsKey("text") || images == null)) {
            String elementName = stringParam(params, "elementName", "HUD");
            Map<String, Object> label = new LinkedHashMap<>();
            label.put("text", stringParam(params, "text", elementName));
            label.put("x", toInt(params.get("x"), 213));
            label.put("y", toInt(params.get("y"), 10));
            label.put("anchor", stringParam(params, "anchor", "TOP_CENTER"));
            label.put("color", stringParam(params, "color", "#ffffff"));
            label.put("shadow", toBoolean(params.get("shadow"), true));
            label.put("center", true);
            properties.put("hudLabels", List.of(label));
        }

        for (String key : List.of("baseTexture", "priority", "overlayTarget", "displayCondition")) {
            if (params.containsKey(key)) {
                Object value = params.get(key);
                if ("baseTexture".equals(key) && value != null) {
                    String texture = String.valueOf(value).trim();
                    int slash = Math.max(texture.lastIndexOf('/'), texture.lastIndexOf('\\'));
                    if (slash >= 0)
                        texture = texture.substring(slash + 1);
                    if (!texture.isEmpty() && !texture.toLowerCase(Locale.ROOT).endsWith(".png"))
                        texture += ".png";
                    value = texture;
                }
                properties.put(key, value);
            }
        }

        Map<String, Object> copy = new HashMap<>(params != null ? params : Map.of());
        copy.put("properties", properties);
        return createTypedElement(mcreator, "overlay", copy);
    }

    /**
     * Creates an ordinary GUI element from simple interactive-screen parameters.
     * Component positions use MCreator's 427x240 editor coordinate system; the
     * generated screen recenters them into the configured GUI width and height.
     */
    private McpTypes.ToolResult createInteractiveGui(MCreator mcreator, Map<String, Object> params) {
        Map<String, Object> properties = new HashMap<>();
        Object labels = params.get("labels");
        Object images = params.get("images");
        Object buttons = params.get("buttons");
        Object imageButtons = params.get("imageButtons");
        Object inputSlots = params.get("inputSlots");
        Object outputSlots = params.get("outputSlots");
        Object textFields = params.get("textFields");
        Object checkboxes = params.get("checkboxes");

        for (String key : List.of("labels", "images", "buttons", "imageButtons", "inputSlots", "outputSlots",
                "textFields", "checkboxes", "width", "height", "renderBgLayer", "doesPauseGame",
                "inventoryOffsetX", "inventoryOffsetY", "onOpen", "onTick", "onClosed")) {
            if (params.containsKey(key))
                properties.put(key, params.get(key));
        }

        boolean hasInteractiveParts = images != null || buttons != null || imageButtons != null || inputSlots != null
                || outputSlots != null || textFields != null || checkboxes != null;
        if (labels == null && (params.containsKey("text") || !hasInteractiveParts)) {
            String elementName = stringParam(params, "elementName", "GUI");
            Map<String, Object> label = new LinkedHashMap<>();
            label.put("text", stringParam(params, "text", elementName));
            label.put("x", toInt(params.get("x"), 213));
            label.put("y", toInt(params.get("y"), 48));
            label.put("anchor", "TOP_LEFT");
            label.put("color", stringParam(params, "color", "#ffffff"));
            label.put("shadow", toBoolean(params.get("shadow"), true));
            label.put("center", true);
            properties.put("labels", List.of(label));
        }

        if (params.containsKey("type"))
            properties.put("type", params.get("type"));
        else if (params.containsKey("inventory"))
            properties.put("type", toBoolean(params.get("inventory"), false) ? 1 : 0);
        else if (inputSlots != null || outputSlots != null)
            properties.put("type", 1);

        Map<String, Object> copy = new HashMap<>(params != null ? params : Map.of());
        copy.put("properties", properties);
        return createTypedElement(mcreator, "gui", copy);
    }

    /**
     * Import a texture into the workspace. Supports file path, base64 data URI,
     * optional resize, and .mcmeta animation generation.
     */
    private McpTypes.ToolResult importTexture(MCreator mcreator, Map<String, Object> params) {
        String textureName = (String) params.get("textureName");
        String sourcePath = (String) params.get("sourcePath");
        String textureTypeName = (String) params.get("textureType");
        int width = toInt(params.get("width"), -1);
        int height = toInt(params.get("height"), -1);
        boolean animation = toBoolean(params.get("animation"), false);
        int frameTime = toInt(params.get("frameTime"), 1);

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            TextureType textureType;
            try {
                textureType = TextureType.valueOf(textureTypeName.trim().toUpperCase(Locale.ROOT));
            } catch (Exception e) {
                return createErrorResult("Unknown texture type: " + textureTypeName);
            }

            BufferedImage image = null;
            if (sourcePath != null && sourcePath.startsWith("data:")) {
                int comma = sourcePath.indexOf(',');
                String base64 = comma > 0 ? sourcePath.substring(comma + 1) : sourcePath;
                byte[] bytes = Base64.getDecoder().decode(base64);
                try (ByteArrayInputStream bais = new ByteArrayInputStream(bytes)) {
                    image = ImageIO.read(bais);
                }
            } else if (sourcePath != null) {
                File source = new File(sourcePath);
                if (!source.exists()) return createErrorResult("Source file not found: " + sourcePath);
                image = ImageIO.read(source);
            }

            if (image == null) return createErrorResult("Could not decode image from source");

            int targetWidth = width > 0 ? width : image.getWidth();
            int targetHeight = height > 0 ? height : image.getHeight();
            if (targetWidth != image.getWidth() || targetHeight != image.getHeight()) {
                BufferedImage scaled = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = scaled.createGraphics();
                g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(image, 0, 0, targetWidth, targetHeight, null);
                g.dispose();
                image = scaled;
            }

            File target = workspace.getFolderManager().getTextureFile(textureName.replaceAll("\\.png$", ""), textureType);
            target.getParentFile().mkdirs();
            ImageIO.write(image, "png", target);

            if (animation) {
                File mcmetaFile = new File(target.getParentFile(), textureName.replaceAll("\\.png$", "") + ".png.mcmeta");
                String mcmetaJson = "{\"animation\":{\"frametime\":" + frameTime + "}}";
                java.nio.file.Files.writeString(mcmetaFile.toPath(), mcmetaJson);
            }

            return createSuccessResult("Texture imported to " + target.getAbsolutePath());
        } catch (Exception e) {
            LOG.error("Error importing texture", e);
            return createErrorResult("Failed to import texture: " + e.getMessage());
        }
    }

    /**
     * Delete a texture from the workspace.
     */
    private McpTypes.ToolResult deleteTexture(MCreator mcreator, Map<String, Object> params) {
        String textureName = (String) params.get("textureName");
        String textureTypeName = (String) params.get("textureType");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            TextureType textureType;
            try {
                textureType = TextureType.valueOf(textureTypeName.trim().toUpperCase(Locale.ROOT));
            } catch (Exception e) {
                return createErrorResult("Unknown texture type: " + textureTypeName);
            }

            File target = workspace.getFolderManager().getTextureFile(textureName.replaceAll("\\.png$", ""), textureType);
            if (!target.exists()) return createErrorResult("Texture not found: " + target.getAbsolutePath());

            target.delete();
            return createSuccessResult("Texture deleted: " + target.getAbsolutePath());
        } catch (Exception e) {
            LOG.error("Error deleting texture", e);
            return createErrorResult("Failed to delete texture: " + e.getMessage());
        }
    }

    /**
     * List custom models in the workspace models directory.
     */
    private McpTypes.ToolResult listModels(MCreator mcreator) {
        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            File modelsDir = workspace.getFolderManager().getModelsDir();
            List<Map<String, Object>> models = new ArrayList<>();
            if (modelsDir.exists() && modelsDir.isDirectory()) {
                Path animationsDir = modelsDir.toPath().resolve("animations");
                try (java.util.stream.Stream<Path> paths = Files.walk(modelsDir.toPath())) {
                    for (Path path : paths.filter(Files::isRegularFile).filter(path -> !path.startsWith(animationsDir)).toList()) {
                        File f = path.toFile();
                        Map<String, Object> map = new HashMap<>();
                        map.put("name", f.getName());
                        map.put("path", f.getAbsolutePath());
                        map.put("size", f.length());
                        models.add(map);
                    }
                }
            }

            Map<String, Object> result = new HashMap<>();
            result.put("models", models);
            result.put("count", models.size());
            return createSuccessResult("Found " + models.size() + " models:\n" + objectMapper.writeValueAsString(result));
        } catch (Exception e) {
            LOG.error("Error listing models", e);
            return createErrorResult("Failed to list models: " + e.getMessage());
        }
    }

    /**
     * List Java model animations in the workspace animation directory.
     */
    private McpTypes.ToolResult listAnimations(MCreator mcreator) {
        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            List<Map<String, Object>> animations = new ArrayList<>();
            for (net.mcreator.workspace.resources.Animation animation
                    : net.mcreator.workspace.resources.Animation.getAnimations(workspace)) {
                Map<String, Object> map = new HashMap<>();
                map.put("name", animation.getName());
                map.put("path", animation.getFile().getAbsolutePath());
                map.put("subanimations", animation.getSubanimations());
                animations.add(map);
            }

            Map<String, Object> result = new HashMap<>();
            result.put("animations", animations);
            result.put("count", animations.size());
            return createSuccessResult("Found " + animations.size() + " animations:\n"
                    + objectMapper.writeValueAsString(result));
        } catch (Exception e) {
            LOG.error("Error listing animations", e);
            return createErrorResult("Failed to list animations: " + e.getMessage());
        }
    }

    /**
     * Import a Java model animation, normalizing it for MCreator's animation template.
     */
    private McpTypes.ToolResult importAnimation(MCreator mcreator, Map<String, Object> params) {
        String sourcePath = (String) params.get("sourcePath");
        if (sourcePath == null || sourcePath.isBlank())
            return createErrorResult("sourcePath is required");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            File source = new File(sourcePath);
            if (!source.isFile()) return createErrorResult("Source file not found: " + sourcePath);
            if (!source.getName().endsWith(".java"))
                return createErrorResult("Animation source must be a .java file");

            String originalCode = Files.readString(source.toPath());
            if (!originalCode.contains("AnimationDefinition") || !originalCode.contains("AnimationChannel"))
                return createErrorResult("Source is not a valid animation: missing AnimationDefinition or AnimationChannel");

            org.jboss.forge.roaster.model.source.JavaClassSource classSource;
            try {
                classSource = (org.jboss.forge.roaster.model.source.JavaClassSource)
                        org.jboss.forge.roaster.Roaster.parse(originalCode);
            } catch (Exception e) {
                return createErrorResult("Source is not parseable Java: " + e.getMessage());
            }

            String className = classSource.getName();
            if (!className.contains("Animation"))
                className = "Animations" + className;
            if (!className.matches("[A-Za-z_$][A-Za-z0-9_$]*"))
                return createErrorResult("Animation class name is not a valid Java identifier: " + className);
            classSource.setName(className);
            classSource.setDefaultPackage();

            File animationsDir = workspace.getFolderManager().getModelAnimationsDir();
            animationsDir.mkdirs();
            File target = new File(animationsDir, className + ".java");
            boolean replaced = target.exists();
            boolean overwrite = toBoolean(params.get("overwrite"), false);
            if (replaced && !overwrite)
                return createErrorResult("Animation already exists: " + className
                        + " (set overwrite=true to replace it)");
            Files.writeString(target.toPath(), classSource.toString());

            List<String> subanimations = new ArrayList<>();
            for (net.mcreator.workspace.resources.Animation animation
                    : net.mcreator.workspace.resources.Animation.getAnimations(workspace)) {
                if (animation.getName().equals(className)) {
                    subanimations = animation.getSubanimations();
                    break;
                }
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("name", className);
            result.put("path", target.getAbsolutePath());
            result.put("replaced", replaced);
            result.put("subanimations", subanimations);
            return createSuccessResult("Animation imported to " + target.getAbsolutePath() + "\n"
                    + objectMapper.writeValueAsString(result));
        } catch (Exception e) {
            LOG.error("Error importing animation", e);
            return createErrorResult("Failed to import animation: " + e.getMessage());
        }
    }

    /**
     * Delete a Java model animation from the workspace animation directory.
     */
    private McpTypes.ToolResult deleteAnimation(MCreator mcreator, Map<String, Object> params) {
        String animationName = (String) params.get("animationName");
        if (animationName == null || animationName.isBlank())
            return createErrorResult("animationName is required");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            String baseName = animationName.replaceAll("\\.java$", "");
            if (!baseName.matches("[A-Za-z_$][A-Za-z0-9_$]*"))
                return createErrorResult("Invalid animation name: " + animationName);
            File target = new File(workspace.getFolderManager().getModelAnimationsDir(), baseName + ".java");
            if (!target.exists()) return createErrorResult("Animation not found: " + target.getAbsolutePath());

            target.delete();
            return createSuccessResult("Animation deleted: " + target.getAbsolutePath());
        } catch (Exception e) {
            LOG.error("Error deleting animation", e);
            return createErrorResult("Failed to delete animation: " + e.getMessage());
        }
    }

    /**
     * Imports a model file into the correct workspace model storage directory.
     *
     * <p>JSON/OBJ models stay in the shared model root. Java entity models are
     * generator-keyed (for example {@code models/mojmap-26.1.x}) because each
     * MCreator generator can require a different Java model format. Use the
     * filename including extension as {@code modelName}; binding and deletion use
     * the same lookup rules.</p>
     */
    private McpTypes.ToolResult importModel(MCreator mcreator, Map<String, Object> params) {
        String modelName = (String) params.get("modelName");
        String sourcePath = (String) params.get("sourcePath");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            File source = new File(sourcePath);
            if (!source.exists()) return createErrorResult("Source file not found: " + sourcePath);

            File modelsDir = getModelStorageDirectory(workspace, modelName);
            modelsDir.mkdirs();
            File target = new File(modelsDir, modelName);
            java.nio.file.Files.copy(source.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return createSuccessResult("Model imported to " + target.getAbsolutePath());
        } catch (Exception e) {
            LOG.error("Error importing model", e);
            return createErrorResult("Failed to import model: " + e.getMessage());
        }
    }

    /**
     * Delete a model from the workspace.
     */
    private McpTypes.ToolResult deleteModel(MCreator mcreator, Map<String, Object> params) {
        String modelName = (String) params.get("modelName");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            List<File> matches = findModelFiles(workspace, modelName);
            if (matches.isEmpty())
                return createErrorResult("Model not found: " + modelName);
            if (matches.size() > 1)
                return createErrorResult("Model name is ambiguous: " + matches.stream().map(File::getAbsolutePath).collect(Collectors.joining(", ")));
            File target = matches.get(0);

            target.delete();
            return createSuccessResult("Model deleted: " + target.getAbsolutePath());
        } catch (Exception e) {
            LOG.error("Error deleting model", e);
            return createErrorResult("Failed to delete model: " + e.getMessage());
        }
    }

    /**
     * Get metadata (size, dimensions for textures) for an asset.
     */
    private McpTypes.ToolResult getAssetMetadata(MCreator mcreator, Map<String, Object> params) {
        String assetName = (String) params.get("assetName");
        String assetType = (String) params.get("assetType");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            File file = null;
            int width = 0, height = 0;
            if ("texture".equalsIgnoreCase(assetType)) {
                for (TextureType tt : TextureType.values()) {
                    File candidate = workspace.getFolderManager().getTextureFile(assetName.replaceAll("\\.png$", ""), tt);
                    if (candidate.exists()) {
                        file = candidate;
                        break;
                    }
                }
                if (file != null) {
                    java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(file);
                    if (img != null) {
                        width = img.getWidth();
                        height = img.getHeight();
                    }
                }
            } else if ("model".equalsIgnoreCase(assetType)) {
                List<File> matches = findModelFiles(workspace, assetName);
                file = matches.isEmpty() ? new File(getModelStorageDirectory(workspace, assetName), assetName) : matches.get(0);
            }

            if (file == null || !file.exists()) return createErrorResult("Asset not found: " + assetName);

            Map<String, Object> map = new HashMap<>();
            map.put("name", file.getName());
            map.put("path", file.getAbsolutePath());
            map.put("size", file.length());
            if (width > 0 && height > 0) {
                map.put("width", width);
                map.put("height", height);
            }
            return createSuccessResult("Asset metadata:\n" + objectMapper.writeValueAsString(map));
        } catch (Exception e) {
            LOG.error("Error getting asset metadata", e);
            return createErrorResult("Failed to get asset metadata: " + e.getMessage());
        }
    }

    /**
     * Validate the workspace by checking all mod elements for missing textures and invalid references.
     */
    private McpTypes.ToolResult validateWorkspace(MCreator mcreator) {
        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            List<String> warnings = new ArrayList<>();
            for (ModElement element : workspace.getModElements()) {
                GeneratableElement ge = element.getGeneratableElement();
                if (ge == null) {
                    warnings.add(element.getName() + ": missing generatable data");
                    continue;
                }

                try {
                    GEValidator.validateAndTryToCorrect(ge, null);
                } catch (Exception e) {
                    warnings.add(element.getName() + ": validation error " + e.getMessage());
                }

                for (Field field : getAllFields(ge.getClass())) {
                    field.setAccessible(true);
                    try {
                        Object value = field.get(ge);
                        if (value instanceof TextureHolder th) {
                            boolean found = false;
                            for (TextureType tt : TextureType.values()) {
                                if (th.toFile(tt).exists()) {
                                    found = true;
                                    break;
                                }
                            }
                            if (!found && th.toString() != null && !th.toString().isEmpty()) {
                                warnings.add(element.getName() + ": missing texture " + th.toString());
                            }
                        } else if (value instanceof MappableElement me) {
                            if (!MappableReferenceValidator.isValidReference(me) && !me.isEmpty()) {
                                warnings.add(element.getName() + ": invalid reference " + me.getUnmappedValue() + " in " + field.getName());
                            }
                        } else if (value instanceof List<?> list) {
                            for (Object o : list) {
                                if (o instanceof MappableElement me && !MappableReferenceValidator.isValidReference(me) && !me.isEmpty()) {
                                    warnings.add(element.getName() + ": invalid reference " + me.getUnmappedValue() + " in " + field.getName());
                                }
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
            }

            if (warnings.isEmpty()) return createSuccessResult("Workspace validation passed");

            Map<String, Object> result = new HashMap<>();
            result.put("warnings", warnings);
            return createSuccessResult("Workspace validation found " + warnings.size() + " warnings:\n" + objectMapper.writeValueAsString(result));
        } catch (Exception e) {
            LOG.error("Error validating workspace", e);
            return createErrorResult("Failed to validate workspace: " + e.getMessage());
        }
    }

    private List<Field> getAllFields(Class<?> clazz) {
        List<Field> fields = new ArrayList<>();
        while (clazz != null && clazz != Object.class) {
            fields.addAll(Arrays.asList(clazz.getDeclaredFields()));
            clazz = clazz.getSuperclass();
        }
        return fields;
    }

    /**
     * List workspace variables.
     */
    private McpTypes.ToolResult listWorkspaceVariables(MCreator mcreator) {
        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            List<Map<String, Object>> vars = new ArrayList<>();
            for (net.mcreator.workspace.elements.VariableElement v : workspace.getVariableElements()) {
                Map<String, Object> map = new HashMap<>();
                map.put("name", v.getName());
                map.put("type", v.getTypeString());
                map.put("scope", v.getScope() != null ? v.getScope().name() : null);
                map.put("value", v.getValue());
                vars.add(map);
            }

            Map<String, Object> result = new HashMap<>();
            result.put("variables", vars);
            result.put("count", vars.size());
            return createSuccessResult("Found " + vars.size() + " variables:\n" + objectMapper.writeValueAsString(result));
        } catch (Exception e) {
            LOG.error("Error listing variables", e);
            return createErrorResult("Failed to list variables: " + e.getMessage());
        }
    }

    /**
     * Create a workspace variable.
     */
    private McpTypes.ToolResult createVariable(MCreator mcreator, Map<String, Object> params) {
        String variableName = (String) params.get("variableName");
        String variableType = (String) params.get("variableType");
        String scope = (String) params.get("scope");
        Object defaultValue = params.get("defaultValue");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            // Resolve through VariableTypeLoader so only real types (Number, String, Logic,
            // ItemStack, ...) are stored; a synthetic type crashes variableslist.java.ftl on regen.
            net.mcreator.workspace.elements.VariableType vt = net.mcreator.workspace.elements.VariableTypeLoader.INSTANCE
                    .fromName(variableType != null ? variableType : "number");
            if (vt == null)
                return createErrorResult("Unknown variable type: " + variableType);
            net.mcreator.workspace.elements.VariableElement var = new net.mcreator.workspace.elements.VariableElement(variableName);
            var.setType(vt);
            if (scope != null) {
                try {
                    var.setScope(net.mcreator.workspace.elements.VariableType.Scope.valueOf(scope.toUpperCase(Locale.ROOT)));
                } catch (Exception ignored) {
                    var.setScope(net.mcreator.workspace.elements.VariableType.Scope.GLOBAL_MAP);
                }
            }
            var.setValue(defaultValue);
            workspace.addVariableElement(var);
            workspace.markDirty();
            return createSuccessResult("Variable '" + variableName + "' created");
        } catch (Exception e) {
            LOG.error("Error creating variable", e);
            return createErrorResult("Failed to create variable: " + e.getMessage());
        }
    }

    /**
     * Update an existing workspace variable.
     */
    private McpTypes.ToolResult updateVariable(MCreator mcreator, Map<String, Object> params) {
        String variableName = (String) params.get("variableName");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            net.mcreator.workspace.elements.VariableElement var = workspace.getVariableElementByName(variableName);
            if (var == null) return createErrorResult("Variable not found: " + variableName);

            String variableType = (String) params.get("variableType");
            String scope = (String) params.get("scope");
            Object defaultValue = params.get("defaultValue");

            if (variableType != null) {
                net.mcreator.workspace.elements.VariableType vt = net.mcreator.workspace.elements.VariableTypeLoader.INSTANCE
                        .fromName(variableType);
                if (vt == null)
                    return createErrorResult("Unknown variable type: " + variableType);
                var.setType(vt);
            }
            if (scope != null) {
                try {
                    var.setScope(net.mcreator.workspace.elements.VariableType.Scope.valueOf(scope.toUpperCase(Locale.ROOT)));
                } catch (Exception ignored) {
                }
            }
            if (defaultValue != null) var.setValue(defaultValue);
            workspace.markDirty();
            return createSuccessResult("Variable '" + variableName + "' updated");
        } catch (Exception e) {
            LOG.error("Error updating variable", e);
            return createErrorResult("Failed to update variable: " + e.getMessage());
        }
    }

    /**
     * Delete a workspace variable.
     */
    private McpTypes.ToolResult deleteVariable(MCreator mcreator, Map<String, Object> params) {
        String variableName = (String) params.get("variableName");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            net.mcreator.workspace.elements.VariableElement var = workspace.getVariableElementByName(variableName);
            if (var == null) return createErrorResult("Variable not found: " + variableName);

            workspace.removeVariableElement(var);
            workspace.markDirty();
            return createSuccessResult("Variable '" + variableName + "' deleted");
        } catch (Exception e) {
            LOG.error("Error deleting variable", e);
            return createErrorResult("Failed to delete variable: " + e.getMessage());
        }
    }

    /**
     * Get localization strings for a language.
     */
    private McpTypes.ToolResult getLocalizations(MCreator mcreator, Map<String, Object> params) {
        String language = (String) params.get("language");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            Map<String, ? extends Map<String, String>> all = workspace.getLanguageMap();
            if (language == null || language.isEmpty()) {
                return createSuccessResult("All localizations:\n" + objectMapper.writeValueAsString(all));
            }
            Map<String, String> map = all.get(language);
            if (map == null) return createErrorResult("Language not found: " + language);
            return createSuccessResult("Localizations for " + language + ":\n" + objectMapper.writeValueAsString(map));
        } catch (Exception e) {
            LOG.error("Error getting localizations", e);
            return createErrorResult("Failed to get localizations: " + e.getMessage());
        }
    }

    /**
     * Set a localization string.
     */
    private McpTypes.ToolResult setLocalization(MCreator mcreator, Map<String, Object> params) {
        String key = (String) params.get("key");
        String language = (String) params.get("language");
        String value = (String) params.get("value");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            // MCreator's setLocalization does not take a language parameter, so update the language map directly
            Map<String, LinkedHashMap<String, String>> map = (Map<String, LinkedHashMap<String, String>>) (Map<?, ?>) workspace.getLanguageMap();
            if (!map.containsKey(language) || map.get(language) == null) {
                workspace.addLanguage(language, new LinkedHashMap<>());
            }
            LinkedHashMap<String, String> lang = map.get(language);
            if (lang == null) {
                lang = new LinkedHashMap<>();
                map.put(language, lang);
            }
            lang.put(key, value);
            workspace.markDirty();
            return createSuccessResult("Localization set: " + language + "." + key + " = " + value);
        } catch (Exception e) {
            LOG.error("Error setting localization", e);
            return createErrorResult("Failed to set localization: " + e.getMessage());
        }
    }

    /**
     * Add a new language to the workspace.
     */
    private McpTypes.ToolResult addLanguage(MCreator mcreator, Map<String, Object> params) {
        String languageCode = (String) params.get("languageCode");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            workspace.addLanguage(languageCode, new LinkedHashMap<>());
            workspace.markDirty();
            return createSuccessResult("Language '" + languageCode + "' added");
        } catch (Exception e) {
            LOG.error("Error adding language", e);
            return createErrorResult("Failed to add language: " + e.getMessage());
        }
    }

    /**
     * Build the workspace for Java Edition and return the resulting JAR path.
     */
    private McpTypes.ToolResult buildForJavaEdition(MCreator mcreator, Map<String, Object> params) {
        try {
            McpTypes.ToolResult start = executeBuildWorkspace(mcreator);
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            File libsDir = new File(workspace.getWorkspaceFolder(), "build/libs");
            File jar = null;
            if (libsDir.exists()) {
                File[] jars = libsDir.listFiles(f -> f.getName().endsWith(".jar"));
                if (jars != null && jars.length > 0) {
                    jar = jars[0];
                    for (File j : jars) {
                        if (j.lastModified() > jar.lastModified()) jar = j;
                    }
                }
            }

            String extra = jar != null ? "\nOutput JAR: " + jar.getAbsolutePath() + " (size: " + jar.length() + " bytes)" : "";
            return createSuccessResult("Java Edition build initiated" + extra + "\n" + start.getContent().get(0).getText());
        } catch (Exception e) {
            LOG.error("Error building for Java Edition", e);
            return createErrorResult("Failed to build for Java Edition: " + e.getMessage());
        }
    }

    /**
     * Export the generated resource pack by copying resources to the requested output path.
     */
    private McpTypes.ToolResult exportResourcePack(MCreator mcreator, Map<String, Object> params) {
        String outputPath = (String) params.get("outputPath");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            File resourcesDir = new File(workspace.getWorkspaceFolder(), "build/resources/main");
            if (!resourcesDir.exists()) return createErrorResult("No built resources found. Build the workspace first.");

            File target = new File(outputPath);
            target.mkdirs();
            copyDirectory(resourcesDir, target);
            return createSuccessResult("Resource pack exported to " + target.getAbsolutePath());
        } catch (Exception e) {
            LOG.error("Error exporting resource pack", e);
            return createErrorResult("Failed to export resource pack: " + e.getMessage());
        }
    }

    /**
     * Export behavior pack data. Not fully supported for Java Edition; copies data resources as a best effort.
     */
    private McpTypes.ToolResult exportBehaviorPack(MCreator mcreator, Map<String, Object> params) {
        String outputPath = (String) params.get("outputPath");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            File dataDir = new File(workspace.getWorkspaceFolder(), "build/resources/main/data");
            if (!dataDir.exists()) return createErrorResult("No built data resources found. Build the workspace first.");

            File target = new File(outputPath);
            target.mkdirs();
            copyDirectory(dataDir, target);
            return createSuccessResult("Behavior pack data exported to " + target.getAbsolutePath());
        } catch (Exception e) {
            LOG.error("Error exporting behavior pack", e);
            return createErrorResult("Failed to export behavior pack: " + e.getMessage());
        }
    }

    /**
     * Deploy the built mod to the Minecraft game folder.
     */
    private McpTypes.ToolResult deployToGameFolder(MCreator mcreator, Map<String, Object> params) {
        String editionType = (String) params.get("editionType");
        String gameFolderPath = (String) params.get("gameFolderPath");

        try {
            Workspace workspace = mcreator.getWorkspace();
            if (workspace == null) return createErrorResult("No workspace loaded");

            if (!"java".equalsIgnoreCase(editionType)) {
                return createErrorResult("Only java edition deployment is currently supported");
            }

            File libsDir = new File(workspace.getWorkspaceFolder(), "build/libs");
            File jar = null;
            if (libsDir.exists()) {
                File[] jars = libsDir.listFiles(f -> f.getName().endsWith(".jar"));
                if (jars != null && jars.length > 0) {
                    jar = jars[0];
                    for (File j : jars) {
                        if (j.lastModified() > jar.lastModified()) jar = j;
                    }
                }
            }

            if (jar == null || !jar.exists()) return createErrorResult("No built JAR found. Build the workspace first.");

            File modsDir = new File(gameFolderPath, "mods");
            modsDir.mkdirs();
            File target = new File(modsDir, jar.getName());
            java.nio.file.Files.copy(jar.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return createSuccessResult("Deployed " + jar.getName() + " to " + target.getAbsolutePath());
        } catch (Exception e) {
            LOG.error("Error deploying to game folder", e);
            return createErrorResult("Failed to deploy to game folder: " + e.getMessage());
        }
    }

    /**
     * Recursively copy a directory.
     */
    private void copyDirectory(File source, File target) throws IOException {
        if (source.isDirectory()) {
            target.mkdirs();
            for (File child : source.listFiles()) {
                copyDirectory(child, new File(target, child.getName()));
            }
        } else {
            java.nio.file.Files.copy(source.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Returns the storage directory appropriate for the model filename.
     *
     * <p>The {@code legacy} key means Java models live directly in the model root;
     * newer generators use a key such as {@code mojmap-26.1.x}. Keeping this
     * decision in one helper prevents import, list, metadata, bind, and delete
     * operations from disagreeing about where a Java model lives.</p>
     */
    static File getModelStorageDirectory(Workspace workspace, String modelName) {
        File modelsDir = workspace.getFolderManager().getModelsDir();
        if (modelName.toLowerCase(Locale.ROOT).endsWith(".java")) {
            String javaModelsKey = workspace.getGeneratorConfiguration().getJavaModelsKey();
            if (!"legacy".equals(javaModelsKey))
                modelsDir = new File(modelsDir, javaModelsKey);
        }
        return modelsDir;
    }

    static List<File> findModelFiles(Workspace workspace, String modelName) {
        File modelsDir = workspace.getFolderManager().getModelsDir();
        if (!modelName.toLowerCase(Locale.ROOT).endsWith(".java")) {
            File rootFile = new File(modelsDir, modelName);
            return rootFile.exists() ? List.of(rootFile) : List.of();
        }

        List<File> matches = new ArrayList<>();
        Set<String> keys = new LinkedHashSet<>(workspace.getGeneratorConfiguration().getCompatibleJavaModelKeys());
        keys.add("legacy");
        for (String key : keys) {
            File dir = "legacy".equals(key) ? modelsDir : new File(modelsDir, key);
            File candidate = new File(dir, modelName);
            if (candidate.isFile())
                matches.add(candidate);
        }
        return matches;
    }

    // ---- JSON schema helpers ----

    Map<String, Object> objectSchema() {
        return Map.of("type", "object", "properties", Map.of());
    }

    Map<String, Object> objectSchema(Map<String, Object> properties) {
        return Map.of("type", "object", "properties", properties != null ? properties : Map.of());
    }

    Map<String, Object> objectSchema(Map<String, Object> properties, String... required) {
        Map<String, Object> schema = new HashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (required.length > 0)
            schema.put("required", Arrays.asList(required));
        return schema;
    }

    Map<String, Object> stringSchema(String description) {
        return Map.of("type", "string", "description", description);
    }

    Map<String, Object> objectPropSchema(String description) {
        return Map.of("type", "object", "description", description);
    }

    Map<String, Object> booleanSchema(String description) {
        return Map.of("type", "boolean", "description", description);
    }

    Map<String, Object> integerSchema(String description) {
        return Map.of("type", "integer", "description", description);
    }

    private Map<String, Object> arraySchema(String description, String itemType) {
        return Map.of("type", "array", "description", description, "items", Map.of("type", itemType));
    }

    Map<String, Object> props(Object... keyValues) {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String stringParam(Map<?, ?> map, String key) {
        return stringParam(map, key, null);
    }

    private static String stringParam(Map<?, ?> map, String key, String defaultValue) {
        Object value = map.get(key);
        return value != null ? String.valueOf(value) : defaultValue;
    }

    private static int toInt(Object value, int defaultValue) {
        if (value == null) return defaultValue;
        if (value instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (Exception e) {
            return defaultValue;
        }
    }

    private static boolean toBoolean(Object value, boolean defaultValue) {
        if (value == null) return defaultValue;
        if (value instanceof Boolean b) return b;
        return Boolean.parseBoolean(String.valueOf(value));
    }
}