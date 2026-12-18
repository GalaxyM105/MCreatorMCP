package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AnimationToolsTest {

    @Test
    void listAnimationsExposesTypedReadOnlyMetadata() {
        ListAnimationsTool tool = new ListAnimationsTool(() -> null);

        assertEquals("mcpext_list_animations", tool.getName());
        assertTrue(tool.getDescription().contains("canonical workspace Java model animation"));
        assertTrue(tool.getDescription().contains("mcpext_bind_animation"));
        assertEquals(Boolean.TRUE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertEquals(0, ListAnimationsTool.Args.class.getDeclaredFields().length);
    }

    @Test
    void importAnimationExposesTypedNonDestructiveMetadata() {
        ImportAnimationTool tool = new ImportAnimationTool(() -> null);

        assertEquals("mcpext_import_animation", tool.getName());
        assertTrue(tool.getDescription().contains("canonical Java animation importer"));
        assertTrue(tool.getDescription().contains("not overwritten"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void bindAnimationExposesTypedNonDestructiveMetadata() {
        BindAnimationTool tool = new BindAnimationTool(() -> null);

        assertEquals("mcpext_bind_animation", tool.getName());
        assertTrue(tool.getDescription().contains("generated-JSON validation/update pipeline"));
        assertTrue(tool.getDescription().contains("checkpointed rollback"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }


    @Test
    void bindAnimationSchemaExposesConditionAndUpdateControls() throws Exception {
        assertNotNull(BindAnimationTool.Args.class.getField("conditionProcedure"));
        assertNotNull(BindAnimationTool.Args.class.getField("syncedDataCondition"));
        assertNotNull(BindAnimationTool.Args.class.getField("clearCondition"));
        assertNotNull(BindAnimationTool.Args.class.getField("updateExisting"));
    }

    @Test
    void animationNamesUseCanonicalJavaIdentifiers() {
        assertEquals("ShrineAnimations", BridgeAnimation.normalizeAnimationName("ShrineAnimations"));
        assertEquals("ShrineAnimations", BridgeAnimation.normalizeAnimationName("ShrineAnimations.java"));

        assertThrows(IllegalArgumentException.class, () -> BridgeAnimation.normalizeAnimationName("shrine animations"));
        assertThrows(IllegalArgumentException.class, () -> BridgeAnimation.normalizeAnimationName("nested/ShrineAnimations"));
        assertThrows(IllegalArgumentException.class, () -> BridgeAnimation.normalizeAnimationName(""));
    }

    @Test
    void subanimationsAcceptBareAndCanonicalReferenceForms() {
        List<String> available = List.of("IDLE", "WALK");
        assertEquals("WALK", BridgeAnimation.normalizeSubanimation("WALK", "ShrineAnimations", available));
        assertEquals("WALK", BridgeAnimation.normalizeSubanimation("ShrineAnimations.WALK", "ShrineAnimations", available));
        assertEquals("WALK", BridgeAnimation.normalizeSubanimation("CUSTOM:ShrineAnimations.WALK", "ShrineAnimations", available));

        assertThrows(IllegalArgumentException.class,
                () -> BridgeAnimation.normalizeSubanimation("OtherAnimations.WALK", "ShrineAnimations", available));
        assertThrows(IllegalArgumentException.class,
                () -> BridgeAnimation.normalizeSubanimation("MISSING", "ShrineAnimations", available));
        assertThrows(IllegalArgumentException.class,
                () -> BridgeAnimation.normalizeSubanimation(null, "ShrineAnimations", available));
    }

    @Test
    void singleSubanimationCanBeInferred() {
        assertEquals("IDLE", BridgeAnimation.normalizeSubanimation(null, "ShrineAnimations", List.of("IDLE")));
        assertEquals("IDLE", BridgeAnimation.normalizeSubanimation(" ", "ShrineAnimations", List.of("IDLE")));
    }

    @Test
    void numericRangesMatchAnimationEditorLimits() {
        assertEquals(1.0, BridgeAnimation.validateSpeed(null));
        assertEquals(0.0, BridgeAnimation.validateSpeed(0.0));
        assertEquals(100.0, BridgeAnimation.validateSpeed(100.0));
        assertThrows(IllegalArgumentException.class, () -> BridgeAnimation.validateSpeed(-0.1));
        assertThrows(IllegalArgumentException.class, () -> BridgeAnimation.validateSpeed(100.1));
        assertThrows(IllegalArgumentException.class, () -> BridgeAnimation.validateSpeed(Double.NaN));

        assertEquals(1.0, BridgeAnimation.validateAmplitude(null));
        assertEquals(0.0, BridgeAnimation.validateAmplitude(0.0));
        assertEquals(1000.0, BridgeAnimation.validateAmplitude(1000.0));
        assertThrows(IllegalArgumentException.class, () -> BridgeAnimation.validateAmplitude(-0.1));
        assertThrows(IllegalArgumentException.class, () -> BridgeAnimation.validateAmplitude(1000.1));
        assertThrows(IllegalArgumentException.class, () -> BridgeAnimation.validateAmplitude(Double.POSITIVE_INFINITY));
    }
}
