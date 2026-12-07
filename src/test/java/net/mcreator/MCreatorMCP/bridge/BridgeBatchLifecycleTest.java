package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BridgeBatchLifecycleTest {

    @Test
    void literalReplacementDoesNotTreatDollarOrBackslashAsRegexReplacementSyntax() {
        String json = "{\"definition\":{\"label\":\"old stone\",\"texture\":\"old_stone\"}}";
        var result = BridgeBatchLifecycle.replaceDefinitionStrings(json,
                BridgeBatchLifecycle.compileSearchPattern("old", false), "$1\\kept", false);

        assertEquals(2, result.replacementCount());
        assertTrue(result.json().contains("\"label\":\"$1\\\\kept stone\""));
        assertTrue(result.json().contains("\"texture\":\"$1\\\\kept_stone\""));
    }

    @Test
    void regexReplacementSupportsGroupReferences() {
        String json = "{\"definition\":{\"texture\":\"block_old_stone\"}}";
        var result = BridgeBatchLifecycle.replaceDefinitionStrings(json,
                BridgeBatchLifecycle.compileSearchPattern("block_(old)", true), "tile_$1", true);

        assertEquals(1, result.replacementCount());
        assertTrue(result.json().contains("\"texture\":\"tile_old_stone\""));
    }

    @Test
    void replacementRecursesIntoObjectsAndArraysWithoutChangingKeys() {
        String json = "{\"definition\":{\"old_key\":\"old\",\"nested\":[{\"description\":\"very old\"}],\"values\":[\"old\",\"new\"]}}";
        var result = BridgeBatchLifecycle.replaceDefinitionStrings(json,
                BridgeBatchLifecycle.compileSearchPattern("old", false), "new", false);

        assertEquals(3, result.replacementCount());
        assertTrue(result.json().contains("\"old_key\":\"new\""));
        assertTrue(result.json().contains("\"description\":\"very new\""));
        assertTrue(result.json().contains("[\"new\",\"new\"]"));
    }

    @Test
    void identityAndXmlSerializedFieldsAreProtected() {
        String json = "{\"definition\":{\"name\":\"old\",\"procedurexml\":\"<field>old</field>\",\"label\":\"old\"}}";
        var result = BridgeBatchLifecycle.replaceDefinitionStrings(json,
                BridgeBatchLifecycle.compileSearchPattern("old", false), "new", false);

        assertEquals(1, result.replacementCount());
        assertEquals(2, result.protectedFieldsSkipped());
        assertTrue(result.json().contains("\"name\":\"old\""));
        assertTrue(result.json().contains("\"procedurexml\":\"<field>old</field>\""));
        assertTrue(result.json().contains("\"label\":\"new\""));
    }

    @Test
    void invalidRegexReplacementGroupFailsClosed() {
        Pattern pattern = BridgeBatchLifecycle.compileSearchPattern("old", true);
        assertThrows(IllegalArgumentException.class, () -> BridgeBatchLifecycle.replaceDefinitionStrings(
                "{\"definition\":{\"label\":\"old\"}}", pattern, "$2", true));
    }

    @Test
    void nonCanonicalJsonIsUnchanged() {
        String json = "{\"notDefinition\":{\"label\":\"old\"}}";
        var result = BridgeBatchLifecycle.replaceDefinitionStrings(json,
                BridgeBatchLifecycle.compileSearchPattern("old", false), "new", false);
        assertEquals(0, result.replacementCount());
        assertFalse(result.json().contains("new"));
    }
}
