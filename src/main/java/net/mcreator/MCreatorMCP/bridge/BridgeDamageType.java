package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.types.DamageType;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorUtils;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class BridgeDamageType {

    private static final Set<String> SCALING_VALUES = Set.of("never", "always", "when_caused_by_living_non_player");
    private static final Set<String> EFFECT_VALUES = Set.of("hurt", "thorns", "drowning", "burning", "poking", "freezing");
    private static final Pattern PLACEHOLDER = Pattern.compile("<[A-Za-z_]+>");

    private BridgeDamageType() {
    }

    static Map<String, Object> createDamageType(MCreator mcreator, CreateDamageTypeTool.Args input) throws Exception {
        return createDamageType(mcreator, input, null);
    }

    static Map<String, Object> createDamageType(MCreator mcreator, CreateDamageTypeTool.Args input,
            @Nullable List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.DAMAGETYPE))
            throw new IllegalArgumentException("The active generator does not support damage-type elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName,
                ModElementType.DAMAGETYPE);
        boolean deathMessagesSupported = deathMessagesSupported(mcreator);
        validateDeathMessageSupport(input, deathMessagesSupported);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.DAMAGETYPE);
        DamageType damageType = buildDamageType(modElement, input);
        validateLocalizationCollisions(workspace, modElement, damageType, deathMessagesSupported);
        List<GeneratorFile> preview = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, damageType,
                "basic damage type");
        validateExpectedOutput(workspace, modElement, damageType, preview);
        BridgeElementCreation.rejectExistingGeneratedOutputs(workspace, preview, "basic damage type");

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("damageTypeId", workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName());
        extra.put("registryName", modElement.getRegistryName());
        extra.put("exhaustion", damageType.exhaustion);
        extra.put("scaling", damageType.scaling);
        extra.put("effects", damageType.effects);
        extra.put("deathMessageLocalization", deathMessagesSupported);
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));

        Map<String, Object> result = BridgeElementCreation.storeNewElement(mcreator, modElement, damageType, extra,
                createdElements);
        try {
            verifyGeneratedOutputs(preview);
            verifyManagedDamageTypeOutputs(workspace, modElement, damageType, preview, deathMessagesSupported);
            result.put("atomicRollback", true);
            return result;
        } catch (Exception e) {
            BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, modElement, e);
            throw e;
        }
    }

    private static boolean deathMessagesSupported(MCreator mcreator) {
        List<String> unsupported = mcreator.getGeneratorConfiguration()
                .getUnsupportedDefinitionFields(ModElementType.DAMAGETYPE);
        if (unsupported == null)
            return true;
        long unsupportedDeathMessages = List.of("normalDeathMessage", "itemDeathMessage", "playerDeathMessage")
                .stream().filter(unsupported::contains).count();
        if (unsupportedDeathMessages == 0)
            return true;
        if (unsupportedDeathMessages != 3)
            throw new IllegalArgumentException(
                    "The active generator partially supports damage-type death messages, so canonical generation cannot validate consistent output");
        return false;
    }

    private static void validateDeathMessageSupport(CreateDamageTypeTool.Args input, boolean supported) {
        if (supported)
            return;
        if (input.normalDeathMessage != null && !input.normalDeathMessage.isBlank())
            throw new IllegalArgumentException(
                    "normalDeathMessage is not supported by the active generator because it cannot emit damage-type death-message localization");
        if (input.itemDeathMessage != null && !input.itemDeathMessage.isBlank())
            throw new IllegalArgumentException(
                    "itemDeathMessage is not supported by the active generator because it cannot emit damage-type death-message localization");
        if (input.playerDeathMessage != null && !input.playerDeathMessage.isBlank())
            throw new IllegalArgumentException(
                    "playerDeathMessage is not supported by the active generator because it cannot emit damage-type death-message localization");
    }

    private static void validateLocalizationCollisions(Workspace workspace, ModElement modElement,
            DamageType damageType, boolean deathMessagesSupported) {
        if (!deathMessagesSupported)
            return;
        LinkedHashMap<String, String> english = workspace.getLanguageMap().get("en_us");
        if (english == null)
            return;
        String baseKey = "death.attack." + modElement.getRegistryName();
        validateLocalizationValue(english, baseKey, damageType.normalDeathMessage);
        validateLocalizationValue(english, baseKey + ".item", damageType.itemDeathMessage);
        validateLocalizationValue(english, baseKey + ".player", damageType.playerDeathMessage);
    }

    private static void validateLocalizationValue(LinkedHashMap<String, String> english, String key, String expected) {
        if (english.containsKey(key) && !expected.equals(english.get(key)))
            throw new IllegalArgumentException("damage-type localization collision: existing en_us value for " + key
                    + " would be overwritten by canonical generation");
    }

    private static DamageType buildDamageType(ModElement modElement, CreateDamageTypeTool.Args input) {
        DamageType damageType = new DamageType(modElement);
        damageType.exhaustion = validateExhaustion(input.exhaustion);
        damageType.scaling = validateChoice("scaling", input.scaling, "never", SCALING_VALUES);
        damageType.effects = validateChoice("effects", input.effects, "hurt", EFFECT_VALUES);
        damageType.normalDeathMessage = validateDeathMessage("normalDeathMessage", input.normalDeathMessage,
                "<player> died", false);
        damageType.itemDeathMessage = validateDeathMessage("itemDeathMessage", input.itemDeathMessage,
                "<player> was killed by <attacker> using <item>", true);
        damageType.playerDeathMessage = validateDeathMessage("playerDeathMessage", input.playerDeathMessage,
                "<player> died whilst trying to escape <attacker>", false);
        return damageType;
    }

    private static double validateExhaustion(@Nullable Double input) {
        double value = input == null ? 0.1 : input;
        if (!Double.isFinite(value) || value < 0.0 || value > 100.0)
            throw new IllegalArgumentException("exhaustion must be a finite number from 0 through 100");
        return value;
    }

    private static String validateChoice(String field, @Nullable String input, String defaultValue, Set<String> allowed) {
        if (input == null || input.isBlank())
            return defaultValue;
        String normalized = input.trim().toLowerCase(Locale.ENGLISH);
        if (!allowed.contains(normalized))
            throw new IllegalArgumentException(field + " must be one of " + String.join(", ", allowed) + ": " + input);
        return normalized;
    }

    private static String validateDeathMessage(String field, @Nullable String input, String defaultValue,
            boolean allowItem) {
        String value = input == null || input.isBlank() ? defaultValue : input.trim();
        if (value.length() > 512)
            throw new IllegalArgumentException(field + " must be at most 512 characters");
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (Character.isISOControl(ch))
                throw new IllegalArgumentException(field + " must not contain control characters or newlines");
        }
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) != '%')
                continue;
            if (i + 1 < value.length() && value.charAt(i + 1) == '%') {
                i++;
                continue;
            }
            throw new IllegalArgumentException(field + " must use <player>, <attacker>, and <item> placeholders instead of raw '%' formatting tokens; use '%%' for a literal percent sign");
        }
        Matcher matcher = PLACEHOLDER.matcher(value);
        while (matcher.find()) {
            String placeholder = matcher.group();
            if ("<player>".equals(placeholder) || "<attacker>".equals(placeholder))
                continue;
            if (allowItem && "<item>".equals(placeholder))
                continue;
            throw new IllegalArgumentException(field + " contains unsupported placeholder " + placeholder
                    + (allowItem ? "; supported placeholders are <player>, <attacker>, and <item>"
                            : "; supported placeholders are <player> and <attacker>"));
        }
        return value.replace("<player>", "%1$s").replace("<attacker>", "%2$s").replace("<item>", "%3$s");
    }

    private static void validateExpectedOutput(Workspace workspace, ModElement modElement, DamageType damageType,
            List<GeneratorFile> preview) {
        if (preview.size() != 1)
            throw new IllegalArgumentException("The active generator does not emit exactly one canonical damage-type JSON output");
        GeneratorFile output = preview.get(0);
        if (output.writer() != GeneratorFile.Writer.JSON)
            throw new IllegalArgumentException("The active generator does not emit damage-type output as canonical JSON");
        File target = output.getFile();
        String registryName = modElement.getRegistryName();
        if (!(registryName + ".json").equals(target.getName()))
            throw new IllegalArgumentException("The active generator does not emit damage-type JSON named after the canonical registry name");
        String normalizedPath = target.getPath().replace(File.separatorChar, '/').toLowerCase(Locale.ENGLISH);
        String suffix = "/data/" + workspace.getWorkspaceSettings().getModID().toLowerCase(Locale.ENGLISH)
                + "/damage_type/" + registryName + ".json";
        if (!normalizedPath.endsWith(suffix))
            throw new IllegalArgumentException("Generated damage-type output path is not the expected canonical data path: "
                    + target.getPath());
        validateDamageTypeJson(output.contents(), damageType, registryName, "canonical generation preview");
    }

    private static void validateDamageTypeJson(String json, DamageType damageType, String registryName, String label) {
        try {
            JsonObject object = JsonParser.parseString(json).getAsJsonObject();
            if (!object.has("exhaustion") || Math.abs(object.get("exhaustion").getAsDouble() - damageType.exhaustion) > 0.000001)
                throw new IllegalArgumentException(label + " exhaustion does not match the canonical definition");
            if (!object.has("message_id") || !registryName.equals(object.get("message_id").getAsString()))
                throw new IllegalArgumentException(label + " message_id does not match the canonical registry name");
            if (!object.has("scaling") || !damageType.scaling.equals(object.get("scaling").getAsString()))
                throw new IllegalArgumentException(label + " scaling does not match the canonical definition");
            if ("hurt".equals(damageType.effects)) {
                if (object.has("effects"))
                    throw new IllegalArgumentException(label + " must omit effects for the default hurt variant");
            } else if (!object.has("effects") || !damageType.effects.equals(object.get("effects").getAsString())) {
                throw new IllegalArgumentException(label + " effects does not match the canonical definition");
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException(label + " is not valid damage-type JSON", e);
        }
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> preview) throws IOException {
        for (GeneratorFile file : preview) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Damage-type generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!normalizedJson(file.contents()).equals(normalizedJson(actual)))
                throw new IllegalStateException("Damage-type generated-output verification failed; generated content differs from canonical generation preview: "
                        + target.getAbsolutePath());
        }
    }

    private static String normalizedJson(String json) {
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        return object.toString();
    }

    private static void verifyManagedDamageTypeOutputs(Workspace workspace, ModElement modElement,
            DamageType damageType, List<GeneratorFile> preview, boolean deathMessagesSupported) throws IOException {
        validateDamageTypeJson(Files.readString(preview.get(0).getFile().toPath()), damageType,
                modElement.getRegistryName(), "generated damage-type output");
        if (deathMessagesSupported)
            verifyLocalization(workspace, modElement, damageType);
    }

    private static void verifyLocalization(Workspace workspace, ModElement modElement, DamageType damageType)
            throws IOException {
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Damage-type generated-output verification failed; the active generator has no resource root");
        String modid = workspace.getWorkspaceSettings().getModID();
        File langFile = new File(resourceRoot, "assets/" + modid + "/lang/en_us.json");
        if (!langFile.isFile())
            throw new IllegalStateException("Damage-type generated-output verification failed; missing localization file");
        String baseKey = "death.attack." + modElement.getRegistryName();
        try {
            JsonObject lang = JsonParser.parseString(Files.readString(langFile.toPath())).getAsJsonObject();
            verifyLocalizationValue(lang, baseKey, damageType.normalDeathMessage);
            verifyLocalizationValue(lang, baseKey + ".item", damageType.itemDeathMessage);
            verifyLocalizationValue(lang, baseKey + ".player", damageType.playerDeathMessage);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Damage-type generated-output verification failed; localization file is invalid", e);
        }
    }

    private static void verifyLocalizationValue(JsonObject lang, String key, String expected) {
        if (!lang.has(key) || !expected.equals(lang.get(key).getAsString()))
            throw new IllegalStateException("Damage-type generated-output verification failed; missing or mismatched localization key "
                    + key);
    }

    private static List<String> workspaceRelativePaths(Workspace workspace, List<GeneratorFile> files) {
        java.util.ArrayList<String> result = new java.util.ArrayList<>();
        String workspaceRoot = workspace.getWorkspaceFolder().toPath().toAbsolutePath().normalize().toString();
        for (GeneratorFile file : files) {
            String path = file.getFile().toPath().toAbsolutePath().normalize().toString();
            if (path.startsWith(workspaceRoot + File.separator))
                result.add(path.substring(workspaceRoot.length() + 1).replace(File.separatorChar, '/'));
            else
                result.add(path.replace(File.separatorChar, '/'));
        }
        return result;
    }
}
