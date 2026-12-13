package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

class ProcedureAutomationToolsTest {

    @Test
    void procedureToolsExposeTypedMetadata() {
        GetEventProceduresTool getTool = new GetEventProceduresTool(() -> null);
        assertEquals("mcpext_get_event_procedures", getTool.getName());
        assertEquals(Boolean.TRUE, getTool.getAnnotations().readOnlyHint());

        UpdateEventProcedureTool updateTool = new UpdateEventProcedureTool(() -> null);
        assertEquals("mcpext_update_event_procedure", updateTool.getName());
        assertTrue(updateTool.getDescription().contains("canonical validation/generation pipeline"));
        assertEquals(Boolean.FALSE, updateTool.getAnnotations().destructiveHint());

        CreateProcedureAndAttachTool createTool = new CreateProcedureAndAttachTool(() -> null);
        assertEquals("mcpext_create_procedure_and_attach", createTool.getName());
        assertEquals(Boolean.FALSE, createTool.getAnnotations().destructiveHint());

        ListProcedureTemplatesTool listTool = new ListProcedureTemplatesTool(() -> null);
        assertEquals("mcpext_list_procedure_templates", listTool.getName());
        assertEquals(Boolean.TRUE, listTool.getAnnotations().readOnlyHint());

        ApplyProcedureTemplateTool applyTool = new ApplyProcedureTemplateTool(() -> null);
        assertEquals("mcpext_apply_procedure_template", applyTool.getName());
        assertEquals(Boolean.FALSE, applyTool.getAnnotations().destructiveHint());
    }

    @Test
    void templateXmlEscapesParameters() throws Exception {
        Method escape = BridgeProcedureAutomation.class.getDeclaredMethod("escapeXml", String.class);
        escape.setAccessible(true);
        assertEquals("a&amp;&lt;b&gt;&quot;c&quot;", escape.invoke(null, "a&<b>\"c\""));
    }

    @Test
    void booleanAndNumberTemplateInputsAreStrict() throws Exception {
        Method bool = BridgeProcedureAutomation.class.getDeclaredMethod("boolValue", java.util.Map.class, String.class,
                boolean.class);
        bool.setAccessible(true);
        assertEquals(true, bool.invoke(null, java.util.Map.of("condition", "true"), "condition", false));
        assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> bool.invoke(null, java.util.Map.of("condition", "yes"), "condition", false));

        Method number = BridgeProcedureAutomation.class.getDeclaredMethod("numberValue", java.util.Map.class,
                String.class, String.class, double.class, double.class);
        number.setAccessible(true);
        assertEquals("2", number.invoke(null, java.util.Map.of("power", "2.0"), "power", "1", 0.0, 10.0));
        assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> number.invoke(null, java.util.Map.of("power", "NaN"), "power", "1", 0.0, 10.0));
    }
}
