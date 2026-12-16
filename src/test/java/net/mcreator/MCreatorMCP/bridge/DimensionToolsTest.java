package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class DimensionToolsTest {

    @Test
    void createDimensionSchemaExposesCanonicalInputs() throws Exception {
        assertEquals("mcpext_create_dimension", new CreateDimensionTool(() -> null).getName());
        assertNotNull(CreateDimensionTool.Args.class.getField("elementName"));
        assertNotNull(CreateDimensionTool.Args.class.getField("worldGenType"));
        assertNotNull(CreateDimensionTool.Args.class.getField("mainFillerBlock"));
        assertNotNull(CreateDimensionTool.Args.class.getField("fluidBlock"));
        assertNotNull(CreateDimensionTool.Args.class.getField("biomes"));
        assertNotNull(CreateDimensionTool.Args.class.getField("caveBiomes"));
        assertNotNull(CreateDimensionTool.Args.class.getField("seaLevel"));
        assertNotNull(CreateDimensionTool.Args.class.getField("generateOreVeins"));
        assertNotNull(CreateDimensionTool.Args.class.getField("generateAquifers"));
        assertNotNull(CreateDimensionTool.Args.class.getField("horizontalNoiseSize"));
        assertNotNull(CreateDimensionTool.Args.class.getField("verticalNoiseSize"));
        assertNotNull(CreateDimensionTool.Args.class.getField("useCustomEffects"));
        assertNotNull(CreateDimensionTool.Args.class.getField("defaultEffects"));
        assertNotNull(CreateDimensionTool.Args.class.getField("hasClouds"));
        assertNotNull(CreateDimensionTool.Args.class.getField("cloudHeight"));
        assertNotNull(CreateDimensionTool.Args.class.getField("skyType"));
        assertNotNull(CreateDimensionTool.Args.class.getField("airColor"));
        assertNotNull(CreateDimensionTool.Args.class.getField("sunHeightAffectsFog"));
        assertNotNull(CreateDimensionTool.Args.class.getField("hasFog"));
        assertNotNull(CreateDimensionTool.Args.class.getField("canRespawnHere"));
        assertNotNull(CreateDimensionTool.Args.class.getField("ambientLight"));
        assertNotNull(CreateDimensionTool.Args.class.getField("doesWaterVaporize"));
        assertNotNull(CreateDimensionTool.Args.class.getField("hasFixedTime"));
        assertNotNull(CreateDimensionTool.Args.class.getField("fixedTimeValue"));
        assertNotNull(CreateDimensionTool.Args.class.getField("coordinateScale"));
        assertNotNull(CreateDimensionTool.Args.class.getField("infiniburnTag"));
        assertNotNull(CreateDimensionTool.Args.class.getField("bedWorks"));
        assertNotNull(CreateDimensionTool.Args.class.getField("hasSkyLight"));
        assertNotNull(CreateDimensionTool.Args.class.getField("imitateOverworldBehaviour"));
        assertNotNull(CreateDimensionTool.Args.class.getField("piglinSafe"));
        assertNotNull(CreateDimensionTool.Args.class.getField("hasRaids"));
        assertNotNull(CreateDimensionTool.Args.class.getField("minMonsterSpawnLightLimit"));
        assertNotNull(CreateDimensionTool.Args.class.getField("maxMonsterSpawnLightLimit"));
        assertNotNull(CreateDimensionTool.Args.class.getField("monsterSpawnBlockLightLimit"));
        assertNotNull(CreateDimensionTool.Args.class.getField("enablePortal"));
        assertNotNull(CreateDimensionTool.Args.class.getField("enableIgniter"));
        assertNotNull(CreateDimensionTool.Args.class.getField("portalFrame"));
        assertNotNull(CreateDimensionTool.Args.class.getField("igniterName"));
        assertNotNull(CreateDimensionTool.Args.class.getField("igniterRarity"));
        assertNotNull(CreateDimensionTool.Args.class.getField("portalLuminance"));
        assertNotNull(CreateDimensionTool.Args.class.getField("portalParticle"));
        assertNotNull(CreateDimensionTool.Args.class.getField("portalSound"));
        assertNotNull(CreateDimensionTool.Args.class.getField("portalTexture"));
        assertNotNull(CreateDimensionTool.Args.class.getField("igniterTexture"));
    }
}
