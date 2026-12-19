package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectileWandToolsTest {

    @Test
    void createProjectileWandExposesTypedMutationMetadata() throws Exception {
        CreateProjectileWandTool tool = new CreateProjectileWandTool(() -> null);

        assertEquals("mcpext_create_projectile_wand", tool.getName());
        assertTrue(tool.getDescription().contains("projectile-ability wand"));
        assertTrue(tool.getDescription().contains("rollback"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertNotNull(CreateProjectileWandTool.Args.class.getField("wandName"));
        assertNotNull(CreateProjectileWandTool.Args.class.getField("wandTexture"));
        assertNotNull(CreateProjectileWandTool.Args.class.getField("projectileName"));
        assertNotNull(CreateProjectileWandTool.Args.class.getField("projectileItem"));
        assertNotNull(CreateProjectileWandTool.Args.class.getField("projectileDamage"));
        assertNotNull(CreateProjectileWandTool.Args.class.getField("shootConstantly"));
        assertNotNull(CreateProjectileWandTool.Args.class.getField("rangedItemChargesPower"));
        assertNotNull(CreateProjectileWandTool.Args.class.getField("projectileDisableAmmoCheck"));
        assertNotNull(CreateProjectileWandTool.Args.class.getField("castCommand"));
        assertNotNull(CreateProjectileWandTool.Args.class.getField("impactCommand"));
        assertNotNull(CreateProjectileWandTool.Args.class.getField("flyingCommand"));
    }
}
