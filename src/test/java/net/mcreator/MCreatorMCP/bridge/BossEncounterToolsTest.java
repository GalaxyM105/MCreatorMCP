package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BossEncounterToolsTest {

    @Test
    void createBossEncounterExposesTypedMutationMetadata() throws Exception {
        CreateBossEncounterTool tool = new CreateBossEncounterTool(() -> null);

        assertEquals("mcpext_create_boss_encounter", tool.getName());
        assertTrue(tool.getDescription().contains("boss encounter"));
        assertTrue(tool.getDescription().contains("rolls back"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertNotNull(CreateBossEncounterTool.Args.class.getField("encounterName"));
        assertNotNull(CreateBossEncounterTool.Args.class.getField("texture"));
        assertNotNull(CreateBossEncounterTool.Args.class.getField("model"));
        assertNotNull(CreateBossEncounterTool.Args.class.getField("projectileName"));
        assertNotNull(CreateBossEncounterTool.Args.class.getField("projectileItem"));
        assertNotNull(CreateBossEncounterTool.Args.class.getField("projectileDamage"));
        assertNotNull(CreateBossEncounterTool.Args.class.getField("bossBarColor"));
        assertNotNull(CreateBossEncounterTool.Args.class.getField("rangedAttackInterval"));
        assertNotNull(CreateBossEncounterTool.Args.class.getField("projectileHitCommand"));
        assertNotNull(CreateBossEncounterTool.Args.class.getField("arrivalCommand"));
        assertNotNull(CreateBossEncounterTool.Args.class.getField("auraCommand"));
    }
}
