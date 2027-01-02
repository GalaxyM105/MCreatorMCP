package net.mcreator.MCreatorMCP.bridge;

import javax.annotation.Nullable;

/**
 * Shared validation primitives for the extension bridge tools. These helpers were
 * historically copy-pasted across dozens of bridge files (validateInt in 52, validateDouble
 * in 17) and the copies drifted cosmetically - parameter names, fallback naming, and error
 * message wording - while remaining semantically identical. This class is the single
 * canonical implementation; the error messages are the dominant informative variants.
 */
final class BridgeValidation {

    private BridgeValidation() {
    }

    /**
     * Null-defaulting inclusive-bounds integer validation: a null input yields the default,
     * a present input outside [min, max] throws IllegalArgumentException.
     */
    static int validateInt(String field, @Nullable Integer input, int defaultValue, int min, int max) {
        int value = input == null ? defaultValue : input;
        if (value < min || value > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return value;
    }

    /**
     * Null-defaulting finite inclusive-bounds double validation: a null input yields the
     * default; NaN, infinite, or out-of-range inputs throw IllegalArgumentException.
     */
    static double validateDouble(String field, @Nullable Double input, double defaultValue, double min, double max) {
        double value = input == null ? defaultValue : input;
        if (!Double.isFinite(value) || value < min || value > max)
            throw new IllegalArgumentException(field + " must be a finite number between " + min + " and " + max);
        return value;
    }
}
