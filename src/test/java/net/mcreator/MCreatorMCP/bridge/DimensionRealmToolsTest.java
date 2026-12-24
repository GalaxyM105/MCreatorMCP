package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

public class DimensionRealmToolsTest {

    @Test public void createDimensionRealmToolSchemaAndMetadata() throws Exception {
        Method getName = CreateDimensionRealmTool.class.getDeclaredMethod("getName");
        Method getDescription = CreateDimensionRealmTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreateDimensionRealmTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreateDimensionRealmTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("realmName", "portalTexture", "igniterTexture", "dimensionName", "biomeName",
                "featureName", "biomeDisplayName", "groundBlock", "undergroundBlock", "underwaterBlock", "skyColor",
                "fogColor", "grassColor", "foliageColor", "waterColor", "waterFogColor", "rainingPossibility",
                "temperature", "spawnBiomeInOverworld", "spawnBiomeInCaves", "spawnBiomeInNether", "treesPerChunk",
                "defaultFeatures", "spawnParticles", "particle", "particlesProbability", "worldGenType",
                "mainFillerBlock", "fluidBlock", "seaLevel", "useCustomEffects", "defaultEffects", "hasClouds",
                "cloudHeight", "skyType", "airColor", "sunHeightAffectsFog", "hasFog", "canRespawnHere",
                "ambientLight", "doesWaterVaporize", "hasFixedTime", "fixedTimeValue", "coordinateScale", "bedWorks",
                "hasSkyLight", "portalFrame", "igniterName", "igniterRarity", "portalLuminance", "portalParticle",
                "portalSound", "includeFeature", "featureType", "featureBlock", "featureCountPerChunk", "featureMinY",
                "featureMaxY", "featureHeightDistribution", "featureGenerationStep", "featureScheduleTick",
                "featureColumnHeight", "featureDirection", "featurePrioritizeTip")) {
            assertNotNull(CreateDimensionRealmTool.Args.class.getField(field), field);
        }
    }
}
