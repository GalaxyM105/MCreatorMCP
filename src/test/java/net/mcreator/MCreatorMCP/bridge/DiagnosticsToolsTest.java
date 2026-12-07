package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DiagnosticsToolsTest {

    @Test
    void validateWorkspaceExposesHonestMutationMetadata() {
        ValidateWorkspaceTool tool = new ValidateWorkspaceTool(() -> null);

        assertEquals("mcpext_validate_workspace", tool.getName());
        assertTrue(tool.getDescription().contains("automatic corrections"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
    }

    @Test
    void diagnoseBuildErrorsExposesReadOnlyTypedMetadata() {
        DiagnoseBuildErrorsTool tool = new DiagnoseBuildErrorsTool(() -> null);

        assertEquals("mcpext_diagnose_build_errors", tool.getName());
        assertTrue(tool.getDescription().contains("categorized errors"));
        assertEquals(Boolean.TRUE, tool.getAnnotations().readOnlyHint());
    }
}
