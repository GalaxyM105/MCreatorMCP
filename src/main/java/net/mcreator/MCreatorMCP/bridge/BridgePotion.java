package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.EffectEntry;
import net.mcreator.element.types.Potion;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorUtils;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.ui.MCreator;
import net.mcreator.util.StringUtils;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class BridgePotion {

    private BridgePotion() {
    }

    static Map<String, Object> createPotion(MCreator mcreator, CreatePotionTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.POTION))
            throw new IllegalArgumentException("The active generator does not support potion elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.POTION);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.POTION);
        rejectExistingLocalization(workspace, modElement);
        Preflight preflight = preflight(workspace, input, elementName);
        Potion potion = buildPotion(workspace, modElement, preflight);
        List<GeneratorFile> preview = previewGeneratedOutputs(mcreator, modElement, potion);
        validateExpectedOutputs(mcreator, modElement, preview);

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("potionName", potion.potionName);
        extra.put("splashName", potion.splashName);
        extra.put("lingeringName", potion.lingeringName);
        extra.put("arrowName", potion.arrowName);
        extra.put("effectCount", potion.effects.size());
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));
        Map<String, Object> creationResult;
        try {
            creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, potion, extra,
                    createdElements);
            verifyGeneratedOutputs(preview);
            verifyManagedPotionOutputs(mcreator, modElement, potion, preview);
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            throw new IllegalStateException("Basic potion creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        String potionId = workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName();
        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll(creationResult);
        result.put("atomicRollback", true);
        result.put("potionId", potionId);
        result.put("giveCommand", "give @p minecraft:potion[minecraft:potion_contents={potion:\"" + potionId + "\"}]");
        result.put("splashGiveCommand", "give @p minecraft:splash_potion[minecraft:potion_contents={potion:\"" + potionId + "\"}]");
        result.put("lingeringGiveCommand", "give @p minecraft:lingering_potion[minecraft:potion_contents={potion:\"" + potionId + "\"}]");
        result.put("tippedArrowGiveCommand", "give @p minecraft:tipped_arrow[minecraft:potion_contents={potion:\"" + potionId + "\"}]");
        return result;
    }

    private static void rejectExistingLocalization(Workspace workspace, ModElement modElement) {
        Set<String> keys = Set.of("item.minecraft.potion.effect." + modElement.getRegistryName(),
                "item.minecraft.splash_potion.effect." + modElement.getRegistryName(),
                "item.minecraft.lingering_potion.effect." + modElement.getRegistryName(),
                "item.minecraft.tipped_arrow.effect." + modElement.getRegistryName());
        for (Map.Entry<String, LinkedHashMap<String, String>> language : workspace.getLanguageMap().entrySet()) {
            for (String key : keys) {
                if (language.getValue().containsKey(key))
                    throw new IllegalArgumentException("basic potion localization key already exists in " + language.getKey()
                            + ": " + key);
            }
        }
    }

    private record EffectPlan(String effect, int duration, boolean infinite, int amplifier, boolean ambient,
            boolean showParticles) {
    }

    private record Preflight(String potionName, String splashName, String lingeringName, String arrowName,
            List<EffectPlan> effects) {
    }

    private static Preflight preflight(Workspace workspace, CreatePotionTool.Args input, String elementName) {
        String readableName = StringUtils.machineToReadableName(elementName);
        String potionName = displayName(input.potionName, "Potion of " + readableName);
        String splashName = displayName(input.splashName, "Splash Potion of " + readableName);
        String lingeringName = displayName(input.lingeringName, "Lingering Potion of " + readableName);
        String arrowName = displayName(input.arrowName, "Arrow of " + readableName);
        validateText("potionName", potionName, 256);
        validateText("splashName", splashName, 256);
        validateText("lingeringName", lingeringName, 256);
        validateText("arrowName", arrowName, 256);
        return new Preflight(potionName, splashName, lingeringName, arrowName, effects(workspace, input.effects));
    }

    private static List<EffectPlan> effects(Workspace workspace,
            @Nullable List<CreatePotionTool.EffectSpec> input) {
        if (input == null || input.isEmpty())
            throw new IllegalArgumentException("effects must contain at least one entry");
        if (input.size() > 16)
            throw new IllegalArgumentException("effects supports at most 16 entries");
        List<EffectPlan> result = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        for (int i = 0; i < input.size(); i++) {
            CreatePotionTool.EffectSpec spec = input.get(i);
            String field = "effects[" + i + "]";
            if (spec == null)
                throw new IllegalArgumentException(field + " must not be null");
            if (spec.effect == null || spec.effect.isBlank())
                throw new IllegalArgumentException(field + ".effect must not be blank");
            String effect = BridgeBiome.normalizeMappableReference(workspace, spec.effect, field + ".effect",
                    ElementUtil.loadAllPotionEffects(workspace), "effects", 1, "potion effect");
            if (!unique.add(effect.toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("effects contains duplicate potion effect: " + spec.effect);
            boolean infinite = spec.infinite != null && spec.infinite;
            if (infinite && spec.duration != null)
                throw new IllegalArgumentException(field + ".duration is ignored when infinite=true");
            int duration = validateInt(field + ".duration", spec.duration, 3600, 1, 72000);
            int amplifier = validateInt(field + ".amplifier", spec.amplifier, 0, 0, 255);
            result.add(new EffectPlan(effect, duration, infinite, amplifier,
                    spec.ambient != null && spec.ambient, spec.showParticles == null || spec.showParticles));
        }
        return result;
    }

    private static Potion buildPotion(Workspace workspace, ModElement modElement, Preflight preflight) {
        Potion potion = new Potion(modElement);
        potion.potionName = preflight.potionName();
        potion.splashName = preflight.splashName();
        potion.lingeringName = preflight.lingeringName();
        potion.arrowName = preflight.arrowName();
        potion.effects = new ArrayList<>();
        for (EffectPlan plan : preflight.effects()) {
            Potion.CustomEffectEntry entry = new Potion.CustomEffectEntry();
            entry.effect = new EffectEntry(workspace, plan.effect());
            entry.duration = plan.duration();
            entry.infinite = plan.infinite();
            entry.amplifier = plan.amplifier();
            entry.ambient = plan.ambient();
            entry.showParticles = plan.showParticles();
            potion.effects.add(entry);
        }
        return potion;
    }

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, ModElement modElement,
            Potion potion) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, potion, "basic potion");
        Map<?, ?> definition = mcreator.getGenerator().getGeneratorConfiguration().getDefinitionsProvider()
                .getModElementDefinition(ModElementType.POTION);
        Object templates = definition == null ? null : definition.get("templates");
        boolean expectsElementFiles = templates instanceof List<?> list && !list.isEmpty();
        if (expectsElementFiles && files.isEmpty())
            throw new IllegalArgumentException("The active generator does not emit the expected potion brewing recipe output");
        if (!expectsElementFiles && !files.isEmpty())
            throw new IllegalArgumentException("The active generator emitted unexpected potion output for a definition without potion templates");
        BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), files, "basic potion");
        return files;
    }

    private static void validateExpectedOutputs(MCreator mcreator, ModElement modElement,
            List<GeneratorFile> preview) {
        String registryName = modElement.getRegistryName();
        Set<String> expectedNames = Set.of("potion_" + registryName + "_gunpowder.json",
                "splash_potion_" + registryName + "_dragon_breath.json");
        Set<String> seen = new HashSet<>();
        for (GeneratorFile file : preview) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            if (!expectedNames.contains(file.getFile().getName()) || !path.contains("/recipe/brewing/")
                    || file.writer() != GeneratorFile.Writer.JSON || !seen.add(file.getFile().getName()))
                throw new IllegalArgumentException("The active generator emitted unexpected output for basic potion elements: "
                        + displayWorkspacePath(mcreator.getWorkspace(), file.getFile()));
        }
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Basic potion generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Basic potion generated-output verification failed; generated content differs from canonical generation preview: "
                        + target.getAbsolutePath());
        }
    }

    private static boolean generatedContentsEqual(GeneratorFile file, String actual) {
        String expected = file.contents();
        if (expected.equals(actual))
            return true;
        if (file.writer() != GeneratorFile.Writer.JSON)
            return false;
        try {
            return normalizedJson(JsonParser.parseString(expected)).equals(normalizedJson(JsonParser.parseString(actual)));
        } catch (Exception e) {
            return false;
        }
    }

    private static JsonElement normalizedJson(JsonElement element) {
        if (element == null || element.isJsonNull())
            return element;
        if (element.isJsonObject()) {
            JsonObject result = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet())
                result.add(entry.getKey(), normalizedJson(entry.getValue()));
            return result;
        }
        if (element.isJsonArray()) {
            JsonArray result = new JsonArray();
            for (JsonElement child : element.getAsJsonArray())
                result.add(normalizedJson(child));
            return result;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber())
            return new JsonPrimitive(element.getAsBigDecimal().stripTrailingZeros());
        return element;
    }

    private static void verifyManagedPotionOutputs(MCreator mcreator, ModElement modElement, Potion potion,
            List<GeneratorFile> preview) throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        verifyPotionRegistration(mcreator, modElement, potion);
        verifyLocalization(workspace, modElement, potion);
        verifyBrewingRecipes(workspace, modElement, preview);
    }

    private static void verifyPotionRegistration(MCreator mcreator, ModElement modElement, Potion potion)
            throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        File sourceRoot = GeneratorUtils.getSourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (sourceRoot == null)
            throw new IllegalStateException("Basic potion generated-output verification failed; the active generator has no source root");
        String packagePath = workspace.getWorkspaceSettings().getModElementsPackage().replace('.', File.separatorChar);
        File registrationFile = new File(sourceRoot, packagePath + File.separator + "init" + File.separator
                + workspace.getWorkspaceSettings().getJavaModName() + "Potions.java");
        if (!registrationFile.isFile())
            throw new IllegalStateException("Basic potion generated-output verification failed; missing generated potion registry: "
                    + registrationFile.getAbsolutePath());
        String source = Files.readString(registrationFile.toPath());
        int registerIndex = source.indexOf("REGISTRY.register(\"" + modElement.getRegistryName() + "\"");
        if (registerIndex < 0)
            throw new IllegalStateException("Basic potion generated-output verification failed; generated potion registry does not register "
                    + modElement.getRegistryName());
        String constructorSegment = constructorSegment(source, registerIndex);
        int expectedEffects = potion.effects.size();
        int actualEffects = countOccurrences(constructorSegment, "new MobEffectInstance(");
        if (actualEffects != expectedEffects)
            throw new IllegalStateException("Basic potion generated-output verification failed; expected " + expectedEffects
                    + " effect constructors but found " + actualEffects);
        String compact = constructorSegment.replaceAll("\\s+", "");
        for (Potion.CustomEffectEntry entry : potion.effects) {
            String expected = "newMobEffectInstance(" + entry.effect.getMappedValue() + "," + entry.getDuration()
                    + "," + entry.getAmplifier() + "," + entry.ambient + "," + entry.doesShowParticles() + ")";
            if (!compact.contains(expected.replaceAll("\\s+", "")))
                throw new IllegalStateException("Basic potion generated-output verification failed; generated effect constructor arguments do not match the canonical definition");
        }
    }

    private static String constructorSegment(String source, int registerIndex) {
        int constructorIndex = source.indexOf("new Potion(", registerIndex);
        if (constructorIndex < 0)
            throw new IllegalStateException("Basic potion generated-output verification failed; missing generated Potion constructor");
        int openIndex = source.indexOf('(', constructorIndex);
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = openIndex; i < source.length(); i++) {
            char c = source.charAt(i);
            if (inString) {
                if (escaped)
                    escaped = false;
                else if (c == '\\')
                    escaped = true;
                else if (c == '"')
                    inString = false;
                continue;
            }
            if (c == '"')
                inString = true;
            else if (c == '(')
                depth++;
            else if (c == ')') {
                depth--;
                if (depth == 0)
                    return source.substring(constructorIndex, i + 1);
            }
        }
        throw new IllegalStateException("Basic potion generated-output verification failed; generated Potion constructor is unterminated");
    }

    private static void verifyLocalization(Workspace workspace, ModElement modElement, Potion potion)
            throws IOException {
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Basic potion generated-output verification failed; the active generator has no resource root");
        String modid = workspace.getWorkspaceSettings().getModID();
        File langFile = new File(resourceRoot, "assets/" + modid + "/lang/en_us.json");
        if (!langFile.isFile())
            throw new IllegalStateException("Basic potion generated-output verification failed; missing localization file");
        JsonObject lang;
        try {
            lang = JsonParser.parseString(Files.readString(langFile.toPath())).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalStateException("Basic potion generated-output verification failed; localization file is invalid: "
                    + langFile.getAbsolutePath(), e);
        }
        verifyLocalizationValue(lang, "item.minecraft.potion.effect." + modElement.getRegistryName(), potion.potionName);
        verifyLocalizationValue(lang, "item.minecraft.splash_potion.effect." + modElement.getRegistryName(), potion.splashName);
        verifyLocalizationValue(lang, "item.minecraft.lingering_potion.effect." + modElement.getRegistryName(), potion.lingeringName);
        verifyLocalizationValue(lang, "item.minecraft.tipped_arrow.effect." + modElement.getRegistryName(), potion.arrowName);
    }

    private static void verifyLocalizationValue(JsonObject lang, String key, String expected) {
        if (!lang.has(key) || !expected.equals(lang.get(key).getAsString()))
            throw new IllegalStateException("Basic potion generated-output verification failed; missing or mismatched localization value for " + key);
    }

    private static void verifyBrewingRecipes(Workspace workspace, ModElement modElement,
            List<GeneratorFile> preview) throws IOException {
        String potionId = workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName();
        for (GeneratorFile file : preview) {
            JsonObject recipe;
            try {
                recipe = JsonParser.parseString(Files.readString(file.getFile().toPath())).getAsJsonObject();
            } catch (Exception e) {
                throw new IllegalStateException("Basic potion generated-output verification failed; brewing recipe JSON is invalid: "
                        + file.getFile().getAbsolutePath(), e);
            }
            if (!recipe.has("type") || !"minecraft:brewing".equals(recipe.get("type").getAsString()))
                throw new IllegalStateException("Basic potion generated-output verification failed; brewing recipe type does not match the canonical definition");
            boolean splashUpgrade = file.getFile().getName().startsWith("splash_potion_");
            String expectedInput = splashUpgrade ? "minecraft:splash_potion" : "minecraft:potion";
            String expectedReagent = splashUpgrade ? "minecraft:dragon_breath" : "minecraft:gunpowder";
            String expectedOutput = splashUpgrade ? "minecraft:lingering_potion" : "minecraft:splash_potion";
            if (!jsonText(recipe, "input", "item").equals(expectedInput)
                    || !jsonText(recipe, "reagent", "item").equals(expectedReagent)
                    || !jsonText(recipe, "output", "id").equals(expectedOutput))
                throw new IllegalStateException("Basic potion generated-output verification failed; brewing recipe input, reagent, or output does not match the canonical definition");
            String inputPotion = nestedText(recipe, "input", "potion_contents", "potions");
            String outputPotion = nestedText(recipe.getAsJsonObject("output"), "components",
                    "minecraft:potion_contents", "potion");
            if (!potionId.equals(inputPotion) || !potionId.equals(outputPotion))
                throw new IllegalStateException("Basic potion generated-output verification failed; brewing recipe potion reference does not match the canonical definition");
        }
    }

    private static String jsonText(JsonObject object, String objectKey, String valueKey) {
        if (object == null || !object.has(objectKey) || !object.get(objectKey).isJsonObject())
            return "";
        JsonObject child = object.getAsJsonObject(objectKey);
        return child.has(valueKey) && child.get(valueKey).isJsonPrimitive() ? child.get(valueKey).getAsString() : "";
    }

    private static String nestedText(JsonObject object, String... keys) {
        JsonElement current = object;
        for (String key : keys) {
            if (current == null || !current.isJsonObject() || !current.getAsJsonObject().has(key))
                return "";
            current = current.getAsJsonObject().get(key);
        }
        return current != null && current.isJsonPrimitive() ? current.getAsString() : "";
    }

    private static int countOccurrences(String source, String token) {
        int count = 0;
        int index = 0;
        while ((index = source.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }

    private static int validateInt(String field, @Nullable Integer input, int defaultValue, int min, int max) {
        int value = input == null ? defaultValue : input;
        if (value < min || value > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return value;
    }

    private static String displayName(@Nullable String input, String defaultValue) {
        return input == null || input.isBlank() ? defaultValue : input.trim();
    }

    private static void validateText(String field, String value, int maxLength) {
        if (value.isEmpty() || value.length() > maxLength)
            throw new IllegalArgumentException(field + " must be 1-" + maxLength + " characters");
        if (value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0)
            throw new IllegalArgumentException(field + " must be a single line");
    }

    private static List<String> workspaceRelativePaths(Workspace workspace, List<GeneratorFile> files) {
        List<String> result = new ArrayList<>();
        for (GeneratorFile file : files)
            result.add(displayWorkspacePath(workspace, file.getFile()));
        return result;
    }

    private static String displayWorkspacePath(Workspace workspace, File file) {
        String workspaceRoot = workspace.getWorkspaceFolder().toPath().toAbsolutePath().normalize().toString();
        String path = file.toPath().toAbsolutePath().normalize().toString();
        if (path.startsWith(workspaceRoot + File.separator))
            return path.substring(workspaceRoot.length() + 1).replace(File.separatorChar, '/');
        return path.replace(File.separatorChar, '/');
    }
}
