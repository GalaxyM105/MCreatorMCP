package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LocalizationToolsTest {

    @Test
    void getLocalizationsExposesReadOnlyMetadata() {
        GetLocalizationsTool tool = new GetLocalizationsTool(() -> null);
        assertEquals("mcpext_get_localizations", tool.getName());
        assertEquals(Boolean.TRUE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void addLanguageExposesMutatingNonDestructiveMetadata() {
        AddLanguageTool tool = new AddLanguageTool(() -> null);
        assertEquals("mcpext_add_language", tool.getName());
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void setLocalizationExposesMutatingNonDestructiveMetadata() {
        SetLocalizationTool tool = new SetLocalizationTool(() -> null);
        assertEquals("mcpext_set_localization", tool.getName());
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }
}
