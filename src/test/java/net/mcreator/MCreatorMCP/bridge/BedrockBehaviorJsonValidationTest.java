package net.mcreator.MCreatorMCP.bridge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Validation-logic tests for {@code BridgeBedrockBehaviorJson}'s pure static
 * helpers. The class is package-private with private static methods, so tests
 * invoke them reflectively; a regression that renames or restructures a helper
 * fails here loudly rather than passing vacuously.
 */
class BedrockBehaviorJsonValidationTest {

    private static Object invoke(String name, Class<?>[] types, Object... args) throws Exception {
        Method method = BridgeBedrockBehaviorJson.class.getDeclaredMethod(name, types);
        method.setAccessible(true);
        try {
            return method.invoke(null, args);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException runtime)
                throw runtime;
            throw e;
        }
    }

    private static String normalizeIdentifier(String identifier, String modid) throws Exception {
        return (String) invoke("normalizeIdentifier", new Class<?>[] { String.class, String.class }, identifier, modid);
    }

    private static String normalizeElementType(String elementType) throws Exception {
        return (String) invoke("normalizeElementType", new Class<?>[] { String.class }, elementType);
    }

    private static JsonNode parseComponents(String json) throws Exception {
        return (JsonNode) invoke("parseComponents", new Class<?>[] { String.class }, json);
    }

    private static String render(String elementType, String identifier, String componentsJson,
            CreateBedrockBehaviorJsonTool.Args input) throws Exception {
        JsonNode components = parseComponents(componentsJson);
        Method method = BridgeBedrockBehaviorJson.class.getDeclaredMethod("renderBehaviorJson", String.class,
                String.class, com.fasterxml.jackson.databind.node.ObjectNode.class, CreateBedrockBehaviorJsonTool.Args.class,
                String.class);
        method.setAccessible(true);
        try {
            return (String) method.invoke(null, elementType, identifier, components, input, "1.21.90");
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException runtime)
                throw runtime;
            throw e;
        }
    }

    private static void validateTypeSpecific(String elementType, CreateBedrockBehaviorJsonTool.Args input) throws Exception {
        invoke("validateTypeSpecificInputs", new Class<?>[] { String.class, CreateBedrockBehaviorJsonTool.Args.class },
                elementType, input);
    }

    // --- normalizeElementType ---

    @Test
    void elementTypeAcceptsCanonicalValues() throws Exception {
        assertEquals("item", normalizeElementType("item"));
        assertEquals("block", normalizeElementType("BLOCK"));
        assertEquals("entity", normalizeElementType(" entity "));
    }

    @Test
    void elementTypeRejectsUnknownAndBlank() {
        assertThrows(RuntimeException.class, () -> normalizeElementType("recipe"));
        assertThrows(RuntimeException.class, () -> normalizeElementType(""));
        assertThrows(RuntimeException.class, () -> normalizeElementType(null));
    }

    // --- normalizeIdentifier ---

    @Test
    void bareIdentifierIsPrefixedWithModid() throws Exception {
        assertEquals("mymod:voidite_shard", normalizeIdentifier("voidite_shard", "mymod"));
    }

    @Test
    void matchingNamespacedIdentifierPassesThrough() throws Exception {
        assertEquals("mymod:voidite_shard", normalizeIdentifier("mymod:voidite_shard", "mymod"));
    }

    @Test
    void foreignNamespaceIsRejected() {
        RuntimeException e = assertThrows(RuntimeException.class,
                () -> normalizeIdentifier("minecraft:stone", "mymod"));
        assertTrue(e.getMessage().contains("namespace must match"), e.getMessage());
    }

    @Test
    void identifierRejectsWhitespaceUppercaseAndControlChars() {
        assertThrows(RuntimeException.class, () -> normalizeIdentifier("my item", "mymod"));
        assertThrows(RuntimeException.class, () -> normalizeIdentifier("MyItem", "mymod"));
        assertThrows(RuntimeException.class, () -> normalizeIdentifier("item\nname", "mymod"));
    }

    @Test
    void identifierRejectsMultipleSeparatorsAndEmptyParts() {
        assertThrows(RuntimeException.class, () -> normalizeIdentifier("a:b:c", "a"));
        assertThrows(RuntimeException.class, () -> normalizeIdentifier("a:", "a"));
    }

    @Test
    void identifierRejectsHiddenAndDotDotNames() {
        assertThrows(RuntimeException.class, () -> normalizeIdentifier(".hidden", "mymod"));
        assertThrows(RuntimeException.class, () -> normalizeIdentifier("a..b", "mymod"));
        assertThrows(RuntimeException.class, () -> normalizeIdentifier("trailing.", "mymod"));
    }

    @Test
    void identifierRejectsOverlong() {
        assertThrows(RuntimeException.class, () -> normalizeIdentifier("x".repeat(123), "mymod"));
    }

    // --- parseComponents ---

    @Test
    void blankComponentsYieldEmptyObject() throws Exception {
        assertEquals(0, parseComponents(null).size());
        assertEquals(0, parseComponents("  ").size());
    }

    @Test
    void validComponentsParse() throws Exception {
        JsonNode node = parseComponents("{\"minecraft:health\":{\"value\":200}}");
        assertEquals(200, node.get("minecraft:health").get("value").asInt());
    }

    @Test
    void duplicateKeysAreRejected() {
        // strict duplicate detection: the same key twice must fail, because a
        // last-wins parse would silently mask authoring mistakes
        RuntimeException e = assertThrows(RuntimeException.class,
                () -> parseComponents("{\"minecraft:a\":1,\"minecraft:a\":2}"));
        assertTrue(e.getMessage() == null || !e.getMessage().isEmpty());
    }

    @Test
    void trailingContentIsRejected() {
        assertThrows(RuntimeException.class, () -> parseComponents("{} {}"));
        assertThrows(RuntimeException.class, () -> parseComponents("{\"minecraft:a\":{}} trailing"));
    }

    @Test
    void nonObjectComponentsAreRejected() {
        assertThrows(RuntimeException.class, () -> parseComponents("[1,2,3]"));
        assertThrows(RuntimeException.class, () -> parseComponents("\"text\""));
        assertThrows(RuntimeException.class, () -> parseComponents("42"));
    }

    @Test
    void nonNamespacedComponentKeysAreRejected() {
        assertThrows(RuntimeException.class, () -> parseComponents("{\"health\":{}}"));
        assertThrows(RuntimeException.class, () -> parseComponents("{\"UPPER:key\":{}}"));
    }

    @Test
    void nullComponentValuesAreRejected() {
        assertThrows(RuntimeException.class, () -> parseComponents("{\"minecraft:a\":null}"));
    }

    @Test
    void excessiveNestingDepthIsRejected() {
        String deep = "{\"minecraft:a\":" + "{".repeat(70) + "1" + "}".repeat(70) + "}";
        assertThrows(RuntimeException.class, () -> parseComponents(deep));
    }

    @Test
    void lexicalDepthIgnoresBracesInsideStrings() throws Exception {
        // 70 open braces inside a string value must not count toward nesting
        // depth — if they did, this would exceed the 64 limit and throw
        String json = "{\"minecraft:a\":{\"text\":\"" + "{".repeat(70) + "\"}}";
        assertDoesNotThrow(() -> parseComponents(json));
    }

    @Test
    void escapedQuotesDoNotConfuseLexicalDepth() throws Exception {
        String json = "{\"minecraft:a\":{\"text\":\"\\\"}{\\\"\"}}";
        assertDoesNotThrow(() -> parseComponents(json));
    }

    // --- validateTypeSpecificInputs ---

    @Test
    void menuCategoryRejectedForEntities() {
        CreateBedrockBehaviorJsonTool.Args input = new CreateBedrockBehaviorJsonTool.Args();
        input.menuCategory = "items";
        RuntimeException e = assertThrows(RuntimeException.class, () -> validateTypeSpecific("entity", input));
        assertTrue(e.getMessage().contains("item and block"), e.getMessage());
    }

    @Test
    void invalidMenuCategoryRejected() {
        CreateBedrockBehaviorJsonTool.Args input = new CreateBedrockBehaviorJsonTool.Args();
        input.menuCategory = "decoration";
        assertThrows(RuntimeException.class, () -> validateTypeSpecific("item", input));
    }

    @Test
    void validMenuCategoriesAccepted() {
        for (String category : new String[] { "construction", "equipment", "items", "nature", "none" }) {
            CreateBedrockBehaviorJsonTool.Args input = new CreateBedrockBehaviorJsonTool.Args();
            input.menuCategory = category;
            assertDoesNotThrow(() -> validateTypeSpecific("item", input));
            assertDoesNotThrow(() -> validateTypeSpecific("block", input));
        }
    }

    @Test
    void spawnFlagsRejectedForNonEntities() {
        CreateBedrockBehaviorJsonTool.Args input = new CreateBedrockBehaviorJsonTool.Args();
        input.spawnable = true;
        assertThrows(RuntimeException.class, () -> validateTypeSpecific("item", input));
        CreateBedrockBehaviorJsonTool.Args input2 = new CreateBedrockBehaviorJsonTool.Args();
        input2.summonable = false;
        assertThrows(RuntimeException.class, () -> validateTypeSpecific("block", input2));
    }

    // --- renderBehaviorJson: menu_category defaulting (BDS 1.26 registration fix) ---

    @Test
    void itemWithoutMenuCategoryDefaultsToItems() throws Exception {
        CreateBedrockBehaviorJsonTool.Args input = new CreateBedrockBehaviorJsonTool.Args();
        String rendered = render("item", "mymod:gem", "{}", input);
        JsonNode node = new ObjectMapper().readTree(rendered);
        assertEquals("items", node.get("minecraft:item").get("description").get("menu_category").get("category").asText());
    }

    @Test
    void explicitItemMenuCategoryWins() throws Exception {
        CreateBedrockBehaviorJsonTool.Args input = new CreateBedrockBehaviorJsonTool.Args();
        input.menuCategory = "equipment";
        String rendered = render("item", "mymod:gem", "{}", input);
        JsonNode node = new ObjectMapper().readTree(rendered);
        assertEquals("equipment",
                node.get("minecraft:item").get("description").get("menu_category").get("category").asText());
    }

    @Test
    void explicitNoneMenuCategoryIsPreserved() throws Exception {
        CreateBedrockBehaviorJsonTool.Args input = new CreateBedrockBehaviorJsonTool.Args();
        input.menuCategory = "none";
        String rendered = render("item", "mymod:gem", "{}", input);
        JsonNode node = new ObjectMapper().readTree(rendered);
        assertEquals("none", node.get("minecraft:item").get("description").get("menu_category").get("category").asText());
    }

    @Test
    void blockWithoutMenuCategoryHasNone() throws Exception {
        // blocks register without one on BDS 1.26 — only items needed the default
        CreateBedrockBehaviorJsonTool.Args input = new CreateBedrockBehaviorJsonTool.Args();
        String rendered = render("block", "mymod:ore", "{}", input);
        JsonNode node = new ObjectMapper().readTree(rendered);
        assertFalse(node.get("minecraft:block").get("description").has("menu_category"));
    }

    @Test
    void entitySerializationIncludesSpawnFlagsAndNeverMenuCategory() throws Exception {
        CreateBedrockBehaviorJsonTool.Args input = new CreateBedrockBehaviorJsonTool.Args();
        String rendered = render("entity", "mymod:titan", "{}", input);
        JsonNode node = new ObjectMapper().readTree(rendered).get("minecraft:entity").get("description");
        assertTrue(node.get("is_spawnable").asBoolean());
        assertTrue(node.get("is_summonable").asBoolean());
        assertFalse(node.get("is_experimental").asBoolean());
        assertFalse(node.has("menu_category"));
    }
}
