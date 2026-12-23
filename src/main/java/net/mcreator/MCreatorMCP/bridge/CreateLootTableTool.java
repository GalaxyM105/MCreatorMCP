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

public class CreateLootTableTool extends MCreatorMcpTool<CreateLootTableTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new loot-table element")
        public String elementName;
        @SchemaDescription("Loot-table resource path without namespace. Defaults to the canonical type-aware path such as blocks/<registry name>; lowercase letters, digits, underscores, and slashes")
        @Nullable public String name;
        @SchemaDescription("Loot-table namespace: mod, minecraft, or the workspace modid. Defaults to mod. Custom namespaces are rejected because the canonical loot-table editor does not preserve them. Bedrock generators ignore namespaces and only accept the default mod namespace")
        @Nullable public String namespace;
        @SchemaDescription("Loot-table type: Block, Entity, Generic, Chest, Fishing, Empty, Advancement reward, Gift, Barter, or Archaeology. Defaults to Block. Bedrock generators ignore types, so this must be omitted there")
        @Nullable public String type;
        @SchemaDescription("Optional existing loot table resource location to modify through a NeoForge global loot modifier, for example minecraft:entities/zombie or mod:gameplay/custom")
        @Nullable public String lootTableToModify;
        @SchemaDescription("Loot pools. At least one pool is required and each pool needs at least one entry")
        public List<PoolSpec> pools;
    }

    public static class PoolSpec {
        @SchemaDescription("Minimum rolls from 0 to 64000. Defaults to 1")
        @Nullable public Integer minRolls;
        @SchemaDescription("Maximum rolls from 0 to 64000. Defaults to minRolls")
        @Nullable public Integer maxRolls;
        @SchemaDescription("Whether bonus rolls are enabled. Defaults to true when bonus roll bounds are supplied, otherwise false")
        @Nullable public Boolean hasBonusRolls;
        @SchemaDescription("Minimum bonus rolls from 0 to 64000. Defaults to 1 when bonus rolls are enabled")
        @Nullable public Integer minBonusRolls;
        @SchemaDescription("Maximum bonus rolls from 0 to 64000. Defaults to minBonusRolls")
        @Nullable public Integer maxBonusRolls;
        @SchemaDescription("Entries in this pool. At least one entry is required")
        public List<EntrySpec> entries;
    }

    public static class EntrySpec {
        @SchemaDescription("Concrete vanilla or custom item/block reference. Use minecraft:air or air for an empty loot entry. Tags and external references are not valid loot outputs")
        public String item;
        @SchemaDescription("Entry weight from 0 to 64000. Defaults to 1")
        @Nullable public Integer weight;
        @SchemaDescription("Minimum item count from 0 to 64000. Defaults to 1")
        @Nullable public Integer minCount;
        @SchemaDescription("Maximum item count from 0 to 64000. Defaults to minCount")
        @Nullable public Integer maxCount;
        @SchemaDescription("Minimum enchantment level from 0 to 64000. Defaults to 0")
        @Nullable public Integer minEnchantmentLevel;
        @SchemaDescription("Maximum enchantment level from 0 to 64000. Defaults to minEnchantmentLevel")
        @Nullable public Integer maxEnchantmentLevel;
        @SchemaDescription("Whether fortune affects this entry. Defaults to false; on Java generators this is only valid for Block, Generic, Fishing, and Archaeology tables")
        @Nullable public Boolean affectedByFortune;
        @SchemaDescription("Whether explosion decay applies. Defaults to false")
        @Nullable public Boolean explosionDecay;
        @SchemaDescription("Silk-touch behavior: ignore, only_with, or only_without. Defaults to ignore; on Java generators non-ignore modes are only valid for Block, Generic, Fishing, and Archaeology tables")
        @Nullable public String silkTouchMode;
    }

    public CreateLootTableTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_loot_table";
    }

    @Override public String getDescription() {
        return "Creates a configurable basic loot table through MCreator's canonical schema-driven element pipeline. It validates generator loot-table support, canonical namespace support, resource-location collisions, pool/roll/count/enchantment bounds, concrete vanilla or custom item references, generator-specific type/namespace/modifier support, and generated-output collisions before mutation; stores and regenerates through canonical generated JSON output; verifies the result semantically; and rolls back atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeLootTable.createLootTable(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create loot table");
        } catch (Exception e) {
            return completedError("Failed to create loot table: " + e.getMessage());
        }
    }
}
