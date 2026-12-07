package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BackupHistoryToolsTest {

    @Test
    void createBackupExposesMutatingNonDestructiveMetadata() {
        CreateBackupTool tool = new CreateBackupTool(() -> null);
        assertEquals("mcpext_create_backup", tool.getName());
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void listBackupsExposesReadOnlyMetadata() {
        ListBackupsTool tool = new ListBackupsTool(() -> null);
        assertEquals("mcpext_list_backups", tool.getName());
        assertEquals(Boolean.TRUE, tool.getAnnotations().readOnlyHint());
    }

    @Test
    void restoreBackupExposesDestructiveMetadata() {
        RestoreBackupTool tool = new RestoreBackupTool(() -> null);
        assertEquals("mcpext_restore_backup", tool.getName());
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void compareElementVersionsExposesReadOnlyMetadata() {
        CompareElementVersionsTool tool = new CompareElementVersionsTool(() -> null);
        assertEquals("mcpext_compare_element_versions", tool.getName());
        assertEquals(Boolean.TRUE, tool.getAnnotations().readOnlyHint());
    }
}
