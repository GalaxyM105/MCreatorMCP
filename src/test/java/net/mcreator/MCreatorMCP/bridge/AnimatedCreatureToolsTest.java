package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnimatedCreatureToolsTest {

    @Test
    void createAnimatedCreatureExposesTypedMutationMetadata() throws Exception {
        CreateAnimatedCreatureTool tool = new CreateAnimatedCreatureTool(() -> null);

        assertEquals("mcpext_create_animated_creature", tool.getName());
        assertTrue(tool.getDescription().contains("animated living creature"));
        assertTrue(tool.getDescription().contains("atomic"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("creatureName"));
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("texture"));
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("model"));
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("animationName"));
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("animationSourcePath"));
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("animationPreset"));
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("animationTargetPart"));
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("subanimation"));
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("speed"));
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("walking"));
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("amplitude"));
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("conditionProcedure"));
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("syncedDataCondition"));
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("syncedDataConditionInitialValue"));
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("aiBase"));
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("isBoss"));
        assertNotNull(CreateAnimatedCreatureTool.Args.class.getField("aiTasksXml"));
    }
}
