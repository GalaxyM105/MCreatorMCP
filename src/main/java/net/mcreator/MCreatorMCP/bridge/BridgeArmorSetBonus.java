package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.procedure.Procedure;
import net.mcreator.element.types.Armor;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.tools.utils.ModElementNameValidation;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Canonical full-armor-set bonus orchestration built on procedure attachment.
 */
final class BridgeArmorSetBonus {

    private static final List<String> PIECE_ORDER = List.of("helmet", "body", "leggings", "boots");
    private static final Set<String> COUNTDOWN_DRIVEN_EFFECTS = Set.of("REGENERATION", "POISON", "WITHER", "RAID_OMEN");
    private static final Set<String> EFFECT_REFRESH_MODES = Set.of("auto", "continuous", "natural-expiry");

    private BridgeArmorSetBonus() {
    }

    static Map<String, Object> createArmorSetBonus(MCreator mcreator, CreateArmorSetBonusTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.ARMOR))
            throw new IllegalArgumentException("Armor-set bonuses require a generator that supports armor elements");
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.PROCEDURE))
            throw new IllegalArgumentException("Armor-set bonuses require a generator that supports procedure elements");
        if (input.armorElementName == null || input.armorElementName.isBlank())
            throw new IllegalArgumentException("armorElementName must not be empty");

        ModElement armorElement = workspace.getModElementByName(input.armorElementName.trim());
        if (armorElement == null)
            throw new IllegalArgumentException("Armor element not found: " + input.armorElementName);
        if (armorElement.getType() != ModElementType.ARMOR)
            throw new IllegalArgumentException("Element is not an armor element: " + armorElement.getName());
        if (!(armorElement.getGeneratableElement() instanceof Armor armor))
            throw new IllegalArgumentException("Armor element has no generatable armor data: " + armorElement.getName());

        List<String> enabledPieces = enabledPieces(armor);
        if (enabledPieces.isEmpty())
            throw new IllegalArgumentException("Armor element has no enabled pieces: " + armorElement.getName());
        List<String> requiredPieces = normalizeRequiredPieces(input.requiredPieces, enabledPieces);
        String anchorPiece = normalizeAnchorPiece(input.anchorPiece, requiredPieces);
        String eventType = eventTypeForPiece(anchorPiece);
        requireUnoccupiedAnchor(armor, anchorPiece, armorElement.getName());

        boolean applyPotionEffect = input.applyPotionEffect == null || input.applyPotionEffect;
        boolean spawnParticles = input.spawnParticles == null || input.spawnParticles;
        if (!applyPotionEffect && !spawnParticles)
            throw new IllegalArgumentException("At least one bonus action must be enabled: applyPotionEffect or spawnParticles");

        String potionEffect = null;
        int effectAmplifier = 0;
        int effectDurationTicks = 60;
        String effectRefreshMode = "auto";
        boolean refreshBeforeExpiry = false;
        if (applyPotionEffect) {
            potionEffect = BridgeProcedureAutomation.effectReference(workspace,
                    input.potionEffect == null || input.potionEffect.isBlank() ? "minecraft:regeneration" : input.potionEffect,
                    "potionEffect");
            effectAmplifier = validateInt("effectAmplifier", input.effectAmplifier, 0, 0, 255);
            effectDurationTicks = validateInt("effectDurationTicks", input.effectDurationTicks, 60, 1, 1000000);
            effectRefreshMode = normalizeEffectRefreshMode(input.effectRefreshMode);
            refreshBeforeExpiry = !usesNaturalExpiry(effectRefreshMode, potionEffect);
        }

        String particle = null;
        double particleXSpread = 0.25;
        double particleYSpread = 0.5;
        double particleZSpread = 0.25;
        double particleSpeed = 0.02;
        int particleCount = 3;
        if (spawnParticles) {
            particle = particleReference(workspace,
                    input.particle == null || input.particle.isBlank() ? "FLAME" : input.particle, "particle");
            particleXSpread = validateDouble("particleXSpread", input.particleXSpread, 0.25, 0, 1000);
            particleYSpread = validateDouble("particleYSpread", input.particleYSpread, 0.5, 0, 1000);
            particleZSpread = validateDouble("particleZSpread", input.particleZSpread, 0.25, 0, 1000);
            particleSpeed = validateDouble("particleSpeed", input.particleSpeed, 0.02, 0, 1000);
            particleCount = validateInt("particleCount", input.particleCount, 3, 1, 100);
        }

        String requestedProcedureName = input.procedureName == null || input.procedureName.isBlank()
                ? armorElement.getName() + "SetBonusProcedure" : input.procedureName.trim();
        String procedureName = ModElementNameValidation.normalizeAndValidateName(workspace, requestedProcedureName);
        if (workspace.getModElementByName(procedureName) != null)
            throw new IllegalArgumentException("Procedure element already exists: " + procedureName);

        String procedureXml = buildBonusXml(armorElement.getName(), requiredPieces, applyPotionEffect, potionEffect,
                effectAmplifier, effectDurationTicks, refreshBeforeExpiry, spawnParticles, particle, particleXSpread,
                particleYSpread, particleZSpread, particleSpeed, particleCount);
        Map<String, Object> attachment = BridgeProcedureAutomation.createProcedureAndAttach(mcreator, procedureName,
                armorElement.getName(), eventType, procedureXml);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("created", true);
        result.put("atomicRollback", true);
        result.put("armorElementName", armorElement.getName());
        result.put("armorRegistryName", armorElement.getRegistryName());
        result.put("procedureName", procedureName);
        result.put("requiredPieces", requiredPieces);
        result.put("requiredPieceItemReferences", pieceItemReferences(armorElement.getName(), requiredPieces));
        result.put("pieceItemIds", pieceItemIds(workspace, armorElement, requiredPieces));
        result.put("anchorPiece", anchorPiece);
        result.put("eventType", eventType);
        result.put("applyPotionEffect", applyPotionEffect);
        if (applyPotionEffect) {
            result.put("potionEffect", potionEffect);
            result.put("effectAmplifier", effectAmplifier);
            result.put("effectDurationTicks", effectDurationTicks);
            result.put("effectRefreshMode", effectRefreshMode);
            result.put("resolvedEffectRefreshMode", refreshBeforeExpiry ? "continuous" : "natural-expiry");
        }
        result.put("spawnParticles", spawnParticles);
        if (spawnParticles) {
            result.put("particle", particle);
            result.put("particleXSpread", particleXSpread);
            result.put("particleYSpread", particleYSpread);
            result.put("particleZSpread", particleZSpread);
            result.put("particleSpeed", particleSpeed);
            result.put("particleCount", particleCount);
        }
        result.put("procedureXml", procedureXml);
        result.put("attachment", attachment);
        return result;
    }

    static String buildBonusXml(String armorElementName, List<String> requiredPieces, boolean applyPotionEffect,
            @Nullable String potionEffect, int effectAmplifier, int effectDurationTicks, boolean refreshBeforeExpiry,
            boolean spawnParticles, @Nullable String particle, double particleXSpread, double particleYSpread,
            double particleZSpread, double particleSpeed, int particleCount) {
        List<String> comparisons = new ArrayList<>();
        for (String piece : requiredPieces)
            comparisons.add(pieceComparisonXml(armorElementName, piece));
        String condition = andChain(comparisons);

        String particleXml = null;
        if (spawnParticles) {
            particleXml = block("spawn_particle_multi",
                    value("x", "coord_x", "") + value("y", "coord_y", "") + value("z", "coord_z", "")
                            + value("dx", "math_number", field("NUM", numberString(particleXSpread)))
                            + value("dy", "math_number", field("NUM", numberString(particleYSpread)))
                            + value("dz", "math_number", field("NUM", numberString(particleZSpread)))
                            + value("speed", "math_number", field("NUM", numberString(particleSpeed)))
                            + value("count", "math_number", field("NUM", String.valueOf(particleCount)))
                            + field("particle", particle));
        }

        String actions;
        if (applyPotionEffect) {
            String addPotion = block("entity_add_potion",
                    value("level", "math_number", field("NUM", String.valueOf(effectAmplifier)))
                            + value("duration", "math_number", field("NUM", String.valueOf(effectDurationTicks)))
                            + value("entity", "entity_from_deps", "") + field("potion", potionEffect));
            String missingEffect = block("logic_negate",
                    value("BOOL", "entity_haspotioneffect",
                            value("entity", "entity_from_deps", "") + field("potion", potionEffect)));
            String effectLevel = block("entity_potioneffectlevel",
                    value("entity", "entity_from_deps", "") + field("potion", potionEffect));
            String amplifierNumber = block("math_number", field("NUM", String.valueOf(effectAmplifier)));
            String weakerEffect = numericComparison("LT", effectLevel, amplifierNumber);
            String applicationNeeded;
            if (refreshBeforeExpiry) {
                String effectRemaining = block("entity_potioneffectremaining",
                        value("entity", "entity_from_deps", "") + field("potion", potionEffect));
                // Effects tick before armor inventory ticks; two ticks prevents continuous effects from expiring.
                int refreshThresholdTicks = 2;
                String sameStrength = numericComparison("EQ", effectLevel, amplifierNumber);
                String expiring = numericComparison("LTE", effectRemaining,
                        block("math_number", field("NUM", String.valueOf(refreshThresholdTicks))));
                String refreshAtSameStrength = logicComparison("AND", sameStrength, expiring);
                applicationNeeded = logicComparison("OR", missingEffect,
                        logicComparison("OR", weakerEffect, refreshAtSameStrength));
            } else {
                applicationNeeded = logicComparison("OR", missingEffect, weakerEffect);
            }
            String conditionalPotionInner = "<value name=\"IF0\">" + applicationNeeded + "</value>"
                    + statement("DO0", addPotion);
            if (particleXml != null)
                conditionalPotionInner += "<next>" + particleXml + "</next>";
            actions = block("controls_if", conditionalPotionInner);
        } else {
            actions = particleXml;
        }
        if (actions == null)
            throw new IllegalArgumentException("At least one bonus action must be enabled");
        return wrapProcedure(block("controls_if", "<value name=\"IF0\">" + condition + "</value>"
                + statement("DO0", actions)));
    }

    private static String normalizeEffectRefreshMode(@Nullable String raw) {
        if (raw == null || raw.isBlank())
            return "auto";
        String normalized = raw.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        if ("natural".equals(normalized))
            normalized = "natural-expiry";
        if (!EFFECT_REFRESH_MODES.contains(normalized))
            throw new IllegalArgumentException("effectRefreshMode must be auto, continuous, or natural-expiry; got: " + raw);
        return normalized;
    }

    private static boolean usesNaturalExpiry(String effectRefreshMode, String potionEffect) {
        return switch (effectRefreshMode) {
        case "continuous" -> false;
        case "natural-expiry" -> true;
        default -> COUNTDOWN_DRIVEN_EFFECTS.contains(normalizedEffectKey(potionEffect));
        };
    }

    private static String normalizedEffectKey(String potionEffect) {
        String normalized = potionEffect.trim().toUpperCase(Locale.ROOT);
        if (normalized.startsWith("MINECRAFT:"))
            normalized = normalized.substring("MINECRAFT:".length());
        return normalized;
    }

    private static String pieceComparisonXml(String armorElementName, String piece) {
        return block("compare_mcitems",
                value("a", "entity_get_armor_slot_item",
                        value("slotid", "math_number", field("NUM", String.valueOf(slotIdForPiece(piece))))
                                + value("entity", "entity_from_deps", ""))
                        + value("b", "mcitem_all", field("value", itemReference(armorElementName, piece))));
    }

    private static String andChain(List<String> comparisons) {
        if (comparisons.isEmpty())
            throw new IllegalArgumentException("At least one armor piece must be required");
        String result = comparisons.get(0);
        for (int i = 1; i < comparisons.size(); i++) {
            result = logicComparison("AND", result, comparisons.get(i));
        }
        return result;
    }

    private static String logicComparison(String operator, String first, String second) {
        return block("logic_binary_ops", field("OP", operator)
                + "<value name=\"A\">" + first + "</value><value name=\"B\">" + second + "</value>");
    }

    private static String numericComparison(String operator, String first, String second) {
        return block("math_binary_ops", field("OP", operator)
                + "<value name=\"A\">" + first + "</value><value name=\"B\">" + second + "</value>");
    }

    private static List<String> enabledPieces(Armor armor) {
        List<String> result = new ArrayList<>();
        if (armor.enableHelmet)
            result.add("helmet");
        if (armor.enableBody)
            result.add("body");
        if (armor.enableLeggings)
            result.add("leggings");
        if (armor.enableBoots)
            result.add("boots");
        return result;
    }

    private static List<String> normalizeRequiredPieces(@Nullable List<String> requested, List<String> enabledPieces) {
        if (requested == null)
            return List.copyOf(enabledPieces);
        if (requested.isEmpty())
            throw new IllegalArgumentException("requiredPieces must not be empty");
        Set<String> normalized = new LinkedHashSet<>();
        for (String raw : requested) {
            String piece = normalizePieceName(raw, "requiredPieces");
            if (!enabledPieces.contains(piece))
                throw new IllegalArgumentException("requiredPieces cannot include a piece disabled on the armor element: " + piece);
            if (!normalized.add(piece))
                throw new IllegalArgumentException("requiredPieces contains a duplicate piece: " + piece);
        }
        List<String> result = new ArrayList<>();
        for (String piece : PIECE_ORDER) {
            if (normalized.contains(piece))
                result.add(piece);
        }
        if (result.isEmpty())
            throw new IllegalArgumentException("requiredPieces must not be empty");
        return result;
    }

    private static String normalizeAnchorPiece(@Nullable String requested, List<String> requiredPieces) {
        if (requested == null || requested.isBlank() || "auto".equalsIgnoreCase(requested.trim()))
            return requiredPieces.get(0);
        String anchor = normalizePieceName(requested, "anchorPiece");
        if (!requiredPieces.contains(anchor))
            throw new IllegalArgumentException("anchorPiece must be one of the required armor pieces because the tick procedure only runs while that piece is worn: " + anchor);
        return anchor;
    }

    private static String normalizePieceName(String raw, String field) {
        if (raw == null || raw.isBlank())
            throw new IllegalArgumentException(field + " must use helmet, body, leggings, or boots");
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if ("chestplate".equals(normalized))
            normalized = "body";
        if ("legs".equals(normalized))
            normalized = "leggings";
        if (!PIECE_ORDER.contains(normalized))
            throw new IllegalArgumentException(field + " must use helmet, body, leggings, or boots; got: " + raw);
        return normalized;
    }

    private static void requireUnoccupiedAnchor(Armor armor, String anchorPiece, String armorElementName) {
        Procedure existing = switch (anchorPiece) {
        case "helmet" -> armor.onHelmetTick;
        case "body" -> armor.onBodyTick;
        case "leggings" -> armor.onLeggingsTick;
        case "boots" -> armor.onBootsTick;
        default -> throw new IllegalArgumentException("Unsupported anchor piece: " + anchorPiece);
        };
        String existingName = existing == null ? null : existing.getName();
        if (existingName != null && !existingName.isBlank())
            throw new IllegalArgumentException("Armor element " + armorElementName + " already has procedure "
                    + existingName + " attached to " + eventTypeForPiece(anchorPiece)
                    + "; choose another anchor piece or clear that event first");
    }

    private static String eventTypeForPiece(String piece) {
        return switch (piece) {
        case "helmet" -> "onHelmetTick";
        case "body" -> "onBodyTick";
        case "leggings" -> "onLeggingsTick";
        case "boots" -> "onBootsTick";
        default -> throw new IllegalArgumentException("Unsupported armor piece: " + piece);
        };
    }

    private static int slotIdForPiece(String piece) {
        return switch (piece) {
        case "helmet" -> 3;
        case "body" -> 2;
        case "leggings" -> 1;
        case "boots" -> 0;
        default -> throw new IllegalArgumentException("Unsupported armor piece: " + piece);
        };
    }

    private static String itemReference(String armorElementName, String piece) {
        String suffix = switch (piece) {
        case "helmet" -> "helmet";
        case "body" -> "body";
        case "leggings" -> "legs";
        case "boots" -> "boots";
        default -> throw new IllegalArgumentException("Unsupported armor piece: " + piece);
        };
        return "CUSTOM:" + armorElementName + "." + suffix;
    }

    private static Map<String, String> pieceItemReferences(String armorElementName, List<String> pieces) {
        Map<String, String> result = new LinkedHashMap<>();
        for (String piece : pieces)
            result.put(piece, itemReference(armorElementName, piece));
        return result;
    }

    private static Map<String, String> pieceItemIds(Workspace workspace, ModElement armorElement, List<String> pieces) {
        Map<String, String> result = new LinkedHashMap<>();
        String modid = workspace.getWorkspaceSettings().getModID();
        for (String piece : pieces) {
            String suffix = switch (piece) {
            case "helmet" -> "helmet";
            case "body" -> "chestplate";
            case "leggings" -> "leggings";
            case "boots" -> "boots";
            default -> throw new IllegalArgumentException("Unsupported armor piece: " + piece);
            };
            result.put(piece, modid + ":" + armorElement.getRegistryName() + "_" + suffix);
        }
        return result;
    }

    private static String particleReference(Workspace workspace, String raw, String field) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.isEmpty())
            throw new IllegalArgumentException(field + " must not be empty");
        List<DataListEntry> entries = ElementUtil.getAllEntriesFor(workspace, "particles");
        for (DataListEntry entry : entries) {
            if (entry.getName().equalsIgnoreCase(trimmed))
                return entry.getName();
        }
        String path = trimmed.startsWith("minecraft:") ? trimmed.substring("minecraft:".length()) : trimmed;
        String reverse = BridgeProcedureAutomation.reverseMappedDataListKey(workspace, entries, "particles", 1, path, true);
        if (reverse != null)
            return reverse;
        throw new IllegalArgumentException(field + " particle reference not found: " + raw
                + "; use a particle datalist key such as FLAME, minecraft:flame, or CUSTOM:<particleElement>");
    }

    private static int validateInt(String field, @Nullable Integer value, int defaultValue, int min, int max) {
        int result = value == null ? defaultValue : value;
        if (result < min || result > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return result;
    }

    private static double validateDouble(String field, @Nullable Double value, double defaultValue, double min, double max) {
        double result = value == null ? defaultValue : value;
        if (!Double.isFinite(result) || result < min || result > max)
            throw new IllegalArgumentException(field + " must be a finite number between " + min + " and " + max);
        return result;
    }

    private static String numberString(double value) {
        if (value == Math.rint(value))
            return String.valueOf((long) value);
        return Double.toString(value);
    }

    private static String wrapProcedure(String contents) {
        return "<xml xmlns=\"https://developers.google.com/blockly/xml\"><block type=\"event_trigger\" deletable=\"false\" x=\"40\" y=\"40\"><field name=\"trigger\">no_ext_trigger</field><next>"
                + contents + "</next></block></xml>";
    }

    private static String block(String type, String body) {
        return "<block type=\"" + type + "\">" + body + "</block>";
    }

    private static String value(String name, String blockType, String inner) {
        return "<value name=\"" + name + "\">" + block(blockType, inner) + "</value>";
    }

    private static String statement(String name, String blockXml) {
        return "<statement name=\"" + name + "\">" + blockXml + "</statement>";
    }

    private static String field(String name, @Nullable String value) {
        return "<field name=\"" + name + "\">" + escapeXml(value) + "</field>";
    }

    private static String escapeXml(@Nullable String value) {
        if (value == null)
            return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
