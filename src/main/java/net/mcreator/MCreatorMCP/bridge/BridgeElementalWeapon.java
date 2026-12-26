package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.ModElementType;
import net.mcreator.element.types.Tool;
import net.mcreator.generator.GeneratorUtils;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.tools.utils.ModElementNameValidation;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Canonical elemental sword composition: tool + damage type + on-hit procedure.
 */
final class BridgeElementalWeapon {

    private enum Affinity {
        FIRE("fire", "burning", "FLAME", "<player> was incinerated",
                "<player> was incinerated by <attacker> using <item>",
                "<player> was incinerated whilst fighting <attacker>"),
        ICE("ice", "freezing", "SNOWFLAKE", "<player> froze to death",
                "<player> was frozen by <attacker> using <item>",
                "<player> froze whilst fighting <attacker>"),
        LIGHTNING("lightning", "hurt", "ELECTRIC_SPARK", "<player> was struck down by elemental lightning",
                "<player> was struck down by <attacker> using <item>",
                "<player> was struck down whilst fighting <attacker>");

        final String inputName;
        final String damageEffect;
        final String defaultParticle;
        final String normalDeathMessage;
        final String itemDeathMessage;
        final String playerDeathMessage;

        Affinity(String inputName, String damageEffect, String defaultParticle, String normalDeathMessage,
                String itemDeathMessage, String playerDeathMessage) {
            this.inputName = inputName;
            this.damageEffect = damageEffect;
            this.defaultParticle = defaultParticle;
            this.normalDeathMessage = normalDeathMessage;
            this.itemDeathMessage = itemDeathMessage;
            this.playerDeathMessage = playerDeathMessage;
        }
    }

    private record Preflight(Affinity affinity, double effectDamage, int fireSeconds, int frozenTicks,
            boolean visualOnlyLightning, boolean spawnParticles, @Nullable String particle, int particleCount,
            double particleXSpread, double particleYSpread, double particleZSpread, double particleSpeed) {
    }

    private BridgeElementalWeapon() {
    }

    static Map<String, Object> createElementalWeapon(MCreator mcreator, CreateElementalWeaponTool.Args input)
            throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.TOOL))
            throw new IllegalArgumentException("Elemental weapons require a generator that supports tool elements");
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.DAMAGETYPE))
            throw new IllegalArgumentException("Elemental weapons require a generator that supports damage-type elements");
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.PROCEDURE))
            throw new IllegalArgumentException("Elemental weapons require a generator that supports procedure elements");

        String weaponElementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.TOOL);
        String requestedDamageTypeName = input.damageTypeName == null || input.damageTypeName.isBlank()
                ? weaponElementName + "Damage" : input.damageTypeName.trim();
        String damageTypeElementName = BridgeElementCreation.prepareNewElement(mcreator, requestedDamageTypeName,
                ModElementType.DAMAGETYPE);
        String requestedProcedureName = input.procedureName == null || input.procedureName.isBlank()
                ? weaponElementName + "OnHitProcedure" : input.procedureName.trim();
        String procedureName = ModElementNameValidation.normalizeAndValidateName(workspace, requestedProcedureName);
        if (workspace.getModElementByName(procedureName) != null)
            throw new IllegalArgumentException("Procedure element already exists: " + procedureName);
        validateDistinctNames(weaponElementName, damageTypeElementName, procedureName);

        Preflight preflight = preflight(workspace, input);
        String procedureXml = buildOnHitXml(damageTypeElementName, preflight);

        CreateDamageTypeTool.Args damageArgs = new CreateDamageTypeTool.Args();
        damageArgs.elementName = damageTypeElementName;
        damageArgs.exhaustion = 0.1;
        damageArgs.scaling = "never";
        damageArgs.effects = preflight.affinity().damageEffect;
        damageArgs.normalDeathMessage = input.normalDeathMessage == null || input.normalDeathMessage.isBlank()
                ? preflight.affinity().normalDeathMessage : input.normalDeathMessage;
        damageArgs.itemDeathMessage = input.itemDeathMessage == null || input.itemDeathMessage.isBlank()
                ? preflight.affinity().itemDeathMessage : input.itemDeathMessage;
        damageArgs.playerDeathMessage = input.playerDeathMessage == null || input.playerDeathMessage.isBlank()
                ? preflight.affinity().playerDeathMessage : input.playerDeathMessage;

        CreateToolTool.Args toolArgs = new CreateToolTool.Args();
        toolArgs.elementName = weaponElementName;
        toolArgs.texture = input.texture;
        toolArgs.displayName = input.displayName;
        toolArgs.guiTexture = input.guiTexture;
        toolArgs.toolType = "Sword";
        toolArgs.creativeTab = input.creativeTab;
        toolArgs.specialInformation = input.specialInformation;
        toolArgs.rarity = input.rarity;
        toolArgs.usageCount = input.usageCount;
        toolArgs.efficiency = 1.0;
        toolArgs.attackSpeed = input.attackSpeed;
        toolArgs.enchantability = input.enchantability;
        toolArgs.damageVsEntity = input.damageVsEntity;
        toolArgs.blockDropsTier = "IRON";
        toolArgs.immuneToFire = input.immuneToFire;
        toolArgs.repairItems = List.of();
        toolArgs.reuseEmptyRepairTag = false;
        toolArgs.stayInGridWhenCrafting = false;
        toolArgs.damageOnCrafting = false;

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> damageTypeResult;
        Map<String, Object> toolResult;
        Map<String, Object> attachment;
        try {
            damageTypeResult = BridgeDamageType.createDamageType(mcreator, damageArgs, createdElements);
            toolResult = BridgeBasicTool.createTool(mcreator, toolArgs, createdElements);
            attachment = BridgeProcedureAutomation.createProcedureAndAttach(mcreator, procedureName, weaponElementName,
                    "onEntityHitWith", procedureXml, createdElements);
            verifyCompositeOutputs(mcreator, weaponElementName, damageTypeElementName, procedureName, preflight);
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            throw new IllegalStateException("Elemental weapon creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        ModElement weaponElement = workspace.getModElementByName(weaponElementName);
        ModElement damageTypeElement = workspace.getModElementByName(damageTypeElementName);
        String modid = workspace.getWorkspaceSettings().getModID();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("created", true);
        result.put("atomicRollback", true);
        result.put("weaponElementName", weaponElementName);
        result.put("weaponRegistryName", weaponElement == null ? null : weaponElement.getRegistryName());
        result.put("weaponItemId", weaponElement == null ? null : modid + ":" + weaponElement.getRegistryName());
        result.put("giveCommand", weaponElement == null ? null
                : "give @p " + modid + ":" + weaponElement.getRegistryName());
        result.put("damageTypeElementName", damageTypeElementName);
        result.put("damageTypeId", damageTypeElement == null ? null : modid + ":" + damageTypeElement.getRegistryName());
        result.put("procedureName", procedureName);
        result.put("element", preflight.affinity().inputName);
        result.put("effectDamage", preflight.effectDamage());
        result.put("fireSeconds", preflight.affinity() == Affinity.FIRE ? preflight.fireSeconds() : null);
        result.put("frozenTicks", preflight.affinity() == Affinity.ICE ? preflight.frozenTicks() : null);
        result.put("visualOnlyLightning", preflight.affinity() == Affinity.LIGHTNING ? preflight.visualOnlyLightning() : null);
        result.put("spawnParticles", preflight.spawnParticles());
        if (preflight.spawnParticles()) {
            result.put("particle", preflight.particle());
            result.put("particleCount", preflight.particleCount());
            result.put("particleXSpread", preflight.particleXSpread());
            result.put("particleYSpread", preflight.particleYSpread());
            result.put("particleZSpread", preflight.particleZSpread());
            result.put("particleSpeed", preflight.particleSpeed());
        }
        result.put("procedureXml", procedureXml);
        result.put("damageType", damageTypeResult);
        result.put("weapon", toolResult);
        result.put("attachment", attachment);
        return result;
    }

    private static Preflight preflight(Workspace workspace, CreateElementalWeaponTool.Args input) {
        Affinity affinity = affinity(input.element);
        if (affinity != Affinity.FIRE && input.fireSeconds != null)
            throw new IllegalArgumentException("fireSeconds is only valid when element is fire");
        if (affinity != Affinity.ICE && input.frozenTicks != null)
            throw new IllegalArgumentException("frozenTicks is only valid when element is ice");
        if (affinity != Affinity.LIGHTNING && input.visualOnlyLightning != null)
            throw new IllegalArgumentException("visualOnlyLightning is only valid when element is lightning");
        double effectDamage = validateDouble("effectDamage", input.effectDamage, 2.0, 0.000001, 100);
        int fireSeconds = validateInt("fireSeconds", input.fireSeconds, 4, 1, 30);
        int frozenTicks = validateInt("frozenTicks", input.frozenTicks, 100, 1, 600);
        boolean visualOnlyLightning = input.visualOnlyLightning == null || input.visualOnlyLightning;
        boolean spawnParticles = input.spawnParticles == null || input.spawnParticles;
        if (!spawnParticles && (input.particle != null && !input.particle.isBlank() || input.particleCount != null
                || input.particleXSpread != null || input.particleYSpread != null || input.particleZSpread != null
                || input.particleSpeed != null))
            throw new IllegalArgumentException("particle and particle tuning inputs require spawnParticles=true because they would otherwise be ignored");
        String particle = null;
        if (spawnParticles)
            particle = particleReference(workspace,
                    input.particle == null || input.particle.isBlank() ? affinity.defaultParticle : input.particle,
                    "particle");
        return new Preflight(affinity, effectDamage, fireSeconds, frozenTicks, visualOnlyLightning, spawnParticles,
                particle, validateInt("particleCount", input.particleCount, 12, 1, 100),
                validateDouble("particleXSpread", input.particleXSpread, 0.35, 0, 1000),
                validateDouble("particleYSpread", input.particleYSpread, 0.6, 0, 1000),
                validateDouble("particleZSpread", input.particleZSpread, 0.35, 0, 1000),
                validateDouble("particleSpeed", input.particleSpeed, 0.03, 0, 1000));
    }

    private static Affinity affinity(@Nullable String input) {
        if (input == null || input.isBlank())
            return Affinity.FIRE;
        String normalized = input.trim().toLowerCase(Locale.ROOT);
        for (Affinity affinity : Affinity.values()) {
            if (affinity.inputName.equals(normalized))
                return affinity;
        }
        throw new IllegalArgumentException("element must be fire, ice, or lightning; got: " + input);
    }

    private static void validateDistinctNames(String weaponName, String damageTypeName, String procedureName) {
        if (weaponName.equals(damageTypeName) || weaponName.equals(procedureName) || damageTypeName.equals(procedureName))
            throw new IllegalArgumentException("elementName, damageTypeName, and procedureName must be distinct");
    }

    static String buildOnHitXml(String damageTypeElementName, Preflight preflight) {
        String damageSource = value("damagesource", "damagesource_from_type_cause",
                field("damagetype", "CUSTOM:" + damageTypeElementName)
                        + value("cause", "source_entity_from_deps", ""));
        String clearInvulnerability = block("entity_set_invulnerabletime",
                value("invulnerableTime", "math_number", field("NUM", "0"))
                        + value("entity", "entity_from_deps", ""));
        String damage = block("deal_damage",
                value("amount", "math_number", field("NUM", numberString(preflight.effectDamage())))
                        + value("entity", "entity_from_deps", "") + damageSource);

        String elementalAction;
        if (preflight.affinity() == Affinity.FIRE) {
            elementalAction = block("entity_set_fire",
                    value("seconds", "math_number", field("NUM", String.valueOf(preflight.fireSeconds())))
                            + value("entity", "entity_from_deps", ""));
        } else if (preflight.affinity() == Affinity.ICE) {
            elementalAction = block("entity_set_ticks_frozen",
                    value("entity", "entity_from_deps", "")
                            + value("ticksfrozen", "math_number", field("NUM", String.valueOf(preflight.frozenTicks()))));
        } else {
            elementalAction = block("strike_lightning",
                    value("x", "coord_x", "") + value("y", "coord_y", "") + value("z", "coord_z", "")
                            + field("effectOnly", preflight.visualOnlyLightning() ? "TRUE" : "FALSE"));
        }

        List<String> statements = new ArrayList<>();
        statements.add(clearInvulnerability);
        statements.add(damage);
        statements.add(elementalAction);
        if (preflight.spawnParticles()) {
            statements.add(block("spawn_particle_multi",
                    value("x", "coord_x", "") + value("y", "coord_y", "") + value("z", "coord_z", "")
                            + value("dx", "math_number", field("NUM", numberString(preflight.particleXSpread())))
                            + value("dy", "math_number", field("NUM", numberString(preflight.particleYSpread())))
                            + value("dz", "math_number", field("NUM", numberString(preflight.particleZSpread())))
                            + value("speed", "math_number", field("NUM", numberString(preflight.particleSpeed())))
                            + value("count", "math_number", field("NUM", String.valueOf(preflight.particleCount())))
                            + field("particle", preflight.particle())));
        }
        return wrapProcedure(chainStatements(statements));
    }

    private static void verifyCompositeOutputs(MCreator mcreator, String weaponElementName, String damageTypeElementName,
            String procedureName, Preflight preflight) throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        ModElement weaponElement = workspace.getModElementByName(weaponElementName);
        ModElement damageTypeElement = workspace.getModElementByName(damageTypeElementName);
        ModElement procedureElement = workspace.getModElementByName(procedureName);
        if (weaponElement == null || damageTypeElement == null || procedureElement == null)
            throw new IllegalStateException("Elemental weapon verification failed; one or more composed elements are missing");
        if (!(weaponElement.getGeneratableElement() instanceof Tool tool))
            throw new IllegalStateException("Elemental weapon verification failed; weapon element has no canonical tool data");
        if (tool.onEntityHitWith == null || !procedureName.equals(tool.onEntityHitWith.getName()))
            throw new IllegalStateException("Elemental weapon verification failed; on-hit procedure is not attached canonically");

        File sourceRoot = GeneratorUtils.getSourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (sourceRoot == null)
            throw new IllegalStateException("Elemental weapon verification failed; the active generator has no Java source root");
        String packagePath = workspace.getWorkspaceSettings().getModElementsPackage().replace('.', '/');
        File toolJavaFile = new File(sourceRoot, packagePath + "/item/" + weaponElementName + "Item.java");
        File procedureJavaFile = new File(sourceRoot,
                packagePath + "/procedures/" + procedureName + "Procedure.java");
        if (!toolJavaFile.isFile() || !procedureJavaFile.isFile())
            throw new IllegalStateException("Elemental weapon verification failed; missing generated weapon or procedure Java output");
        String toolJava = Files.readString(toolJavaFile.toPath());
        String procedureJava = Files.readString(procedureJavaFile.toPath());
        if (!toolJava.contains("hurtEnemy") || !toolJava.contains(procedureName + "Procedure.execute("))
            throw new IllegalStateException("Elemental weapon verification failed; generated weapon Java does not invoke the on-hit procedure");

        String damageTypeId = workspace.getWorkspaceSettings().getModID() + ":" + damageTypeElement.getRegistryName();
        if (!procedureJava.contains("ResourceKey.create(Registries.DAMAGE_TYPE") || !procedureJava.contains(damageTypeId)
                || !(procedureJava.contains("Identifier.parse") || procedureJava.contains("ResourceLocation.parse")))
            throw new IllegalStateException("Elemental weapon verification failed; generated procedure does not reference the composed custom damage-type key");
        if (!procedureJava.contains("hurtServer") && !procedureJava.contains(".hurt("))
            throw new IllegalStateException("Elemental weapon verification failed; generated procedure does not apply server-side custom damage");
        if (!procedureJava.contains("setInvulnerableTime(0)") && !procedureJava.contains(".invulnerableTime = 0"))
            throw new IllegalStateException("Elemental weapon verification failed; generated procedure does not clear melee invulnerability before applying custom elemental damage");
        if (preflight.affinity() == Affinity.FIRE)
            requireGenerated(procedureJava, "igniteForSeconds(" + preflight.fireSeconds() + ")", "fire ignition");
        else if (preflight.affinity() == Affinity.ICE)
            requireGenerated(procedureJava, "setTicksFrozen(" + preflight.frozenTicks() + ")", "ice freezing");
        else {
            requireGenerated(procedureJava, "LightningBolt", "lightning strike");
            if (preflight.visualOnlyLightning())
                requireGenerated(procedureJava, "setVisualOnly(true)", "visual-only lightning");
        }
        if (preflight.spawnParticles()) {
            String mappedParticle = new NameMapper(workspace, "particles").getMapping(preflight.particle());
            requireGenerated(procedureJava, "sendParticles(" + mappedParticle, "elemental particle emission");
        }
    }

    private static void requireGenerated(String java, String needle, String description) {
        if (!java.contains(needle))
            throw new IllegalStateException("Elemental weapon verification failed; generated procedure Java is missing "
                    + description + ": " + needle);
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

    private static String chainStatements(List<String> statements) {
        if (statements.isEmpty())
            throw new IllegalArgumentException("At least one procedure statement is required");
        String result = statements.get(statements.size() - 1);
        for (int i = statements.size() - 2; i >= 0; i--) {
            String current = statements.get(i);
            String closing = "</block>";
            if (!current.endsWith(closing))
                throw new IllegalStateException("Cannot chain malformed procedure block XML");
            result = current.substring(0, current.length() - closing.length()) + "<next>" + result + "</next>" + closing;
        }
        return result;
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
