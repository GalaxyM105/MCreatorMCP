package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class BiomeToolsTest {

    @Test
    void createBiomeSchemaExposesCanonicalInputs() throws Exception {
        assertEquals("mcpext_create_biome", new CreateBiomeTool(() -> null).getName());
        assertNotNull(CreateBiomeTool.Args.class.getField("elementName"));
        assertNotNull(CreateBiomeTool.Args.class.getField("displayName"));
        assertNotNull(CreateBiomeTool.Args.class.getField("groundBlock"));
        assertNotNull(CreateBiomeTool.Args.class.getField("undergroundBlock"));
        assertNotNull(CreateBiomeTool.Args.class.getField("skyColor"));
        assertNotNull(CreateBiomeTool.Args.class.getField("temperature"));
        assertNotNull(CreateBiomeTool.Args.class.getField("spawnBiome"));
        assertNotNull(CreateBiomeTool.Args.class.getField("genTemperature"));
        assertNotNull(CreateBiomeTool.Args.class.getField("treesPerChunk"));
        assertNotNull(CreateBiomeTool.Args.class.getField("treeType"));
        assertNotNull(CreateBiomeTool.Args.class.getField("defaultFeatures"));
        assertNotNull(CreateBiomeTool.Args.class.getField("spawnParticles"));
        assertNotNull(CreateBiomeTool.Args.class.getField("particle"));
        assertNotNull(CreateBiomeTool.Args.class.getField("structures"));
        assertNotNull(CreateBiomeTool.Args.class.getField("spawnEntries"));
        assertNotNull(CreateBiomeTool.ClimatePointSpec.class.getField("min"));
        assertNotNull(CreateBiomeTool.ClimatePointSpec.class.getField("max"));
        assertNotNull(CreateBiomeTool.StructureSpawnsSpec.class.getField("villageType"));
        assertNotNull(CreateBiomeTool.StructureSpawnsSpec.class.getField("spawnRuinedPortal"));
        assertNotNull(CreateBiomeTool.SpawnEntrySpec.class.getField("entity"));
        assertNotNull(CreateBiomeTool.SpawnEntrySpec.class.getField("spawnType"));
        assertNotNull(CreateBiomeTool.SpawnEntrySpec.class.getField("weight"));
        assertNotNull(CreateBiomeTool.SpawnEntrySpec.class.getField("minGroup"));
        assertNotNull(CreateBiomeTool.SpawnEntrySpec.class.getField("maxGroup"));
    }
}
