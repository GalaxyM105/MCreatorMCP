package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockBehaviorJsonToolsTest {

    @Test
    void createBedrockBehaviorJsonExposesTypedMutationMetadata() throws Exception {
        CreateBedrockBehaviorJsonTool tool = new CreateBedrockBehaviorJsonTool(() -> null);

        assertEquals("mcpext_create_bedrock_behavior_json", tool.getName());
        assertTrue(tool.getDescription().contains("canonical addon behavior-pack"));
        assertTrue(tool.getDescription().contains("rolls back"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertNotNull(CreateBedrockBehaviorJsonTool.Args.class.getField("elementType"));
        assertNotNull(CreateBedrockBehaviorJsonTool.Args.class.getField("identifier"));
        assertNotNull(CreateBedrockBehaviorJsonTool.Args.class.getField("componentsJson"));
        assertNotNull(CreateBedrockBehaviorJsonTool.Args.class.getField("menuCategory"));
        assertNotNull(CreateBedrockBehaviorJsonTool.Args.class.getField("spawnable"));
        assertNotNull(CreateBedrockBehaviorJsonTool.Args.class.getField("summonable"));
        assertNotNull(CreateBedrockBehaviorJsonTool.Args.class.getField("overwrite"));
    }
}
