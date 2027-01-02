package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Contract tests for the shared validation primitives copied across the
 * mcpext bridge classes (validateChoice/validateInt/validateDouble in 16-47
 * files each, parseColor in 7). They pin the behavior in representative
 * classes; the duplication itself is out of scope here.
 */
class ValidationPrimitivesTest {

    private static Object invoke(Class<?> cls, String name, Class<?>[] types, Object... args) throws Exception {
        Method method = cls.getDeclaredMethod(name, types);
        method.setAccessible(true);
        try {
            return method.invoke(null, args);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException runtime)
                throw runtime;
            throw e;
        }
    }

    private static String validateChoice(String input, String defaultValue, Set<String> choices) throws Exception {
        return (String) invoke(BridgeToolSet.class, "validateChoice",
                new Class<?>[] { String.class, String.class, String.class, Set.class }, "field", input, defaultValue, choices);
    }

    private static int validateInt(Integer input, int defaultValue, int min, int max) throws Exception {
        return (int) invoke(BridgeToolSet.class, "validateInt",
                new Class<?>[] { String.class, Integer.class, int.class, int.class, int.class }, "field", input, defaultValue,
                min, max);
    }

    private static double validateDouble(Double input, double defaultValue, double min, double max) throws Exception {
        return (double) invoke(BridgeToolSet.class, "validateDouble",
                new Class<?>[] { String.class, Double.class, double.class, double.class, double.class }, "field", input,
                defaultValue, min, max);
    }

    private static Color parseColor(String input) throws Exception {
        return (Color) invoke(BridgeToolSet.class, "parseColor", new Class<?>[] { String.class }, input);
    }

    private static String normalizeHexColor(String input) throws Exception {
        return (String) invoke(BridgeToolSet.class, "normalizeHexColor", new Class<?>[] { String.class }, input);
    }

    @Test
    void choiceDefaultsWhenNullOrBlank() throws Exception {
        Set<String> choices = Set.of("A", "B");
        assertEquals("A", validateChoice(null, "A", choices));
        assertEquals("A", validateChoice("  ", "A", choices));
    }

    @Test
    void choiceUppercasesAndTrims() throws Exception {
        Set<String> choices = Set.of("A", "B");
        assertEquals("B", validateChoice(" b ", "A", choices));
    }

    @Test
    void choiceRejectsUnknown() {
        Set<String> choices = Set.of("A", "B");
        assertThrows(RuntimeException.class, () -> validateChoice("C", "A", choices));
    }

    @Test
    void intDefaultsWhenNull() throws Exception {
        assertEquals(7, validateInt(null, 7, 1, 10));
    }

    @Test
    void intAcceptsBoundsInclusive() throws Exception {
        assertEquals(1, validateInt(1, 7, 1, 10));
        assertEquals(10, validateInt(10, 7, 1, 10));
    }

    @Test
    void intRejectsOutOfRange() {
        assertThrows(RuntimeException.class, () -> validateInt(0, 7, 1, 10));
        assertThrows(RuntimeException.class, () -> validateInt(11, 7, 1, 10));
    }

    @Test
    void doubleRejectsNonFinite() {
        assertThrows(RuntimeException.class, () -> validateDouble(Double.NaN, 1.0, 0.0, 5.0));
        assertThrows(RuntimeException.class, () -> validateDouble(Double.POSITIVE_INFINITY, 1.0, 0.0, 5.0));
        assertThrows(RuntimeException.class, () -> validateDouble(Double.NEGATIVE_INFINITY, 1.0, 0.0, 5.0));
    }

    @Test
    void doubleAcceptsFiniteInRange() throws Exception {
        assertEquals(2.5, validateDouble(2.5, 1.0, 0.0, 5.0));
        assertEquals(1.0, validateDouble(null, 1.0, 0.0, 5.0));
    }

    @Test
    void colorParsesHexWithAndWithoutHash() throws Exception {
        assertEquals(new Color(0xFF, 0x00, 0x99), parseColor("#FF0099"));
        assertEquals(new Color(0xFF, 0x00, 0x99), parseColor("FF0099"));
    }

    @Test
    void colorRejectsMalformed() {
        assertThrows(RuntimeException.class, () -> parseColor("#FFF"));
        assertThrows(RuntimeException.class, () -> parseColor("red"));
        assertThrows(RuntimeException.class, () -> parseColor("#GGGGGG"));
        assertThrows(RuntimeException.class, () -> parseColor(""));
    }

    @Test
    void normalizeHexColorUppercasesAndPrefixes() throws Exception {
        assertEquals("#FF0099", normalizeHexColor("ff0099"));
        assertEquals("#FF0099", normalizeHexColor("#ff0099"));
    }
}
