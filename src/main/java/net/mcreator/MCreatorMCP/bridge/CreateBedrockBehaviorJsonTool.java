package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateBedrockBehaviorJsonTool extends MCreatorMcpTool<CreateBedrockBehaviorJsonTool.Args> {

    public static class Args {
        @SchemaDescription("Bedrock behavior definition type: item, block, or entity")
        public String elementType;
        @SchemaDescription("Bedrock identifier as namespace:name. A bare lowercase name is prefixed with the workspace modid; nested paths and foreign namespaces are rejected")
        public String identifier;
        @SchemaDescription("JSON object text containing Bedrock component definitions keyed by namespaced identifiers. Duplicate keys, trailing content, non-object JSON, and non-namespaced keys are rejected")
        @Nullable public String componentsJson;
        @SchemaDescription("Creative menu category for item/block definitions: construction, equipment, items, nature, or none. Items default to the items category when omitted because Bedrock never registers an item whose description lacks menu_category")
        @Nullable public String menuCategory;
        @SchemaDescription("Whether an entity has a spawn egg; valid only for entity behavior JSON (default true)")
        @Nullable public Boolean spawnable;
        @SchemaDescription("Whether an entity can be summoned; valid only for entity behavior JSON (default true)")
        @Nullable public Boolean summonable;
        @SchemaDescription("Replace an existing behavior JSON file (default false)")
        @Nullable public Boolean overwrite;
    }

    public CreateBedrockBehaviorJsonTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_bedrock_behavior_json";
    }

    @Override public String getDescription() {
        return "Creates or replaces a validated custom Bedrock item, block, or entity behavior JSON in the canonical addon behavior-pack source. It validates addon-generator support, canonical manifest/root state, workspace-modid identifiers, strict components JSON, type-specific fields, collisions, and output bytes before completing, writes atomically, and rolls back created/replaced output if mutation or verification fails.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBedrockBehaviorJson.createBehaviorJson(mcreator.getWorkspace(), input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create Bedrock behavior JSON: " + e.getMessage());
        }
    }
}
