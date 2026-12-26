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

public class CreateAttributeTool extends MCreatorMcpTool<CreateAttributeTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new attribute element")
        public String elementName;
        @SchemaDescription("Display name shown for the attribute. Defaults to a readable form of elementName")
        @Nullable public String displayName;
        @SchemaDescription("Minimum attribute value. Defaults to 0")
        @Nullable public Double minValue;
        @SchemaDescription("Maximum attribute value. Defaults to 1")
        @Nullable public Double maxValue;
        @SchemaDescription("Default attribute value. Defaults to 0 and must be between minValue and maxValue")
        @Nullable public Double defaultValue;
        @SchemaDescription("Attribute sentiment: POSITIVE, NEUTRAL, or NEGATIVE. Defaults to POSITIVE")
        @Nullable public String sentiment;
        @SchemaDescription("Whether to add this attribute to all living entity types that support attributes. Defaults to false")
        @Nullable public Boolean addToAllEntities;
        @SchemaDescription("Whether to add this attribute to players. Defaults to false")
        @Nullable public Boolean addToPlayers;
        @SchemaDescription("Specific vanilla or custom living entity references to receive this attribute. Required when neither addToAllEntities nor addToPlayers is true; must be empty when addToAllEntities is true")
        @Nullable public List<String> entities;
    }

    public CreateAttributeTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_attribute";
    }

    @Override public String getDescription() {
        return "Creates a configurable ranged attribute through MCreator's canonical schema-driven element pipeline. It validates generator attribute support, finite min/default/max ranges, sentiment, player/all-entity/specific-entity targeting, resource/localization/shared-output collisions, canonical generated attribute registration and localization output before completion, and rolls back atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeAttribute.createAttribute(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create attribute");
        } catch (Exception e) {
            return completedError("Failed to create attribute: " + e.getMessage());
        }
    }
}
