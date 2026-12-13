package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.types.LivingEntity;
import net.mcreator.element.util.AnnotationUtils;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

class AIBehaviorToolsTest {

    @Test
    void createAIBehaviorExposesTypedNonDestructiveMetadata() {
        CreateAIBehaviorTool tool = new CreateAIBehaviorTool(() -> null);

        assertEquals("mcpext_create_ai_behavior", tool.getName());
        assertTrue(tool.getDescription().contains("canonical schema-driven element pipeline"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void updateAIBehaviorExposesTypedNonDestructiveMetadata() {
        UpdateAIBehaviorTool tool = new UpdateAIBehaviorTool(() -> null);

        assertEquals("mcpext_update_ai_behavior", tool.getName());
        assertTrue(tool.getDescription().contains("canonical validation/generation pipeline"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void defaultAITasksXmlIsRecognizedEvenWithDifferentWhitespace() {
        String defaultXml = AnnotationUtils.getBlocklyXMLDefaultValue(LivingEntity.class, "aixml");
        assertTrue(BridgeAIBehavior.isDefaultAITasksXml(defaultXml));
        assertTrue(BridgeAIBehavior.isDefaultAITasksXml(defaultXml.replace("\n", "")));
        assertTrue(BridgeAIBehavior.isDefaultAITasksXml(defaultXml.replace("x=\"40\" y=\"40\"", "x=\"140\" y=\"90\" id=\"layout-only\"")));
    }

    @Test
    void builtinModelSelectionUsesEditorHitboxDimensions() {
        LivingEntity spider = new LivingEntity(null);
        spider.mobModelName = "Spider";
        spider.modelWidth = 0.6;
        spider.modelHeight = 1.8;
        BridgeAIBehavior.applyBuiltinModelDimensions(spider);
        assertEquals(1.4, spider.modelWidth);
        assertEquals(0.9, spider.modelHeight);

        LivingEntity custom = new LivingEntity(null);
        custom.mobModelName = "ImportedCustomModel";
        custom.modelWidth = 0.8;
        custom.modelHeight = 1.2;
        BridgeAIBehavior.applyBuiltinModelDimensions(custom);
        assertEquals(0.8, custom.modelWidth);
        assertEquals(1.2, custom.modelHeight);
    }

    @Test
    void editorForcedAiCombinationsAreRejectedBeforeMutation() {
        LivingEntity raider = new LivingEntity(null);
        raider.mobBehaviourType = "Raider";
        raider.aiBase = "Zombie";
        assertThrows(IllegalArgumentException.class, () -> BridgeAIBehavior.validateEditorInvariantCombinations(raider));

        LivingEntity breedableWithoutAi = new LivingEntity(null);
        breedableWithoutAi.mobBehaviourType = "Creature";
        breedableWithoutAi.aiBase = "(none)";
        breedableWithoutAi.breedable = true;
        breedableWithoutAi.hasAI = false;
        assertThrows(IllegalArgumentException.class, () -> BridgeAIBehavior.validateEditorInvariantCombinations(breedableWithoutAi));

        LivingEntity breedable = new LivingEntity(null);
        breedable.mobBehaviourType = "Creature";
        breedable.aiBase = "(none)";
        breedable.breedable = true;
        breedable.hasAI = true;
        assertDoesNotThrow(() -> BridgeAIBehavior.validateEditorInvariantCombinations(breedable));
    }

    @Test
    void contradictoryAiAndRangedInputsAreRejectedBeforeMutation() throws Exception {
        Method validate = BridgeAIBehavior.class.getDeclaredMethod("validateSpecCombinations", BridgeAIBehavior.Spec.class);
        validate.setAccessible(true);

        BridgeAIBehavior.Spec conflictingAI = new BridgeAIBehavior.Spec();
        conflictingAI.hasAI = false;
        conflictingAI.aiTasksXml = "<xml/>";
        assertThrows(java.lang.reflect.InvocationTargetException.class, () -> validate.invoke(null, conflictingAI));

        BridgeAIBehavior.Spec conflictingRanged = new BridgeAIBehavior.Spec();
        conflictingRanged.ranged = false;
        conflictingRanged.rangedAttackItem = "minecraft:arrow";
        assertThrows(java.lang.reflect.InvocationTargetException.class, () -> validate.invoke(null, conflictingRanged));

        BridgeAIBehavior.Spec valid = new BridgeAIBehavior.Spec();
        valid.rangedAttackItem = "minecraft:arrow";
        assertDoesNotThrow(() -> validate.invoke(null, valid));
    }
}
