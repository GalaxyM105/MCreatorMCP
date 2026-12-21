package net.mcreator.MCreatorMCP.bridge;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.generator.GeneratorFlavor;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.java.JavaConventions;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.minecraft.MCItem;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * High-level custom fishing mechanic generator. The generated Java is intentionally managed as
 * workspace-local runtime code because vanilla fishing behavior is hard-coded to water.
 */
final class BridgeCustomFishing {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String MANAGED_MARKER = "MCreatorMCP managed custom fishing runtime v1";
    private static final Pattern JAVA_TYPE = Pattern.compile("[A-Z][A-Za-z0-9]*");
    private static final Pattern ROD_NAME = Pattern.compile("[a-z0-9_-]{1,64}");
    private static final Pattern RESOURCE_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final List<String> RARITIES = List.of("COMMON", "UNCOMMON", "RARE", "EPIC");
    private static final Map<String, String> CREATIVE_TABS = Map.of(
            "TOOLS", "CreativeModeTabs.TOOLS_AND_UTILITIES",
            "COMBAT", "CreativeModeTabs.COMBAT",
            "FOOD", "CreativeModeTabs.FOOD_AND_DRINKS",
            "INGREDIENTS", "CreativeModeTabs.INGREDIENTS");

    private BridgeCustomFishing() {
    }

    static Map<String, Object> createCustomFishingMechanic(MCreator mcreator, CreateCustomFishingMechanicTool.Args input)
            throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input arguments are required");
        Workspace workspace = mcreator.getWorkspace();
        if (workspace == null)
            throw new IllegalStateException("No workspace is currently open");
        if (workspace.getGeneratorConfiguration().getGeneratorFlavor() != GeneratorFlavor.NEOFORGE
                || !"neoforge-26.3".equals(workspace.getWorkspaceSettings().getCurrentGenerator()))
            throw new IllegalArgumentException("mcpext_create_custom_fishing_mechanic currently requires the neoforge-26.3 Java generator");

        String mechanicName = validateMechanicName(input.mechanicName);
        String modid = workspace.getWorkspaceSettings().getModID();
        String rodName = input.rodName == null || input.rodName.isBlank() ? toSnakeCase(mechanicName) : input.rodName.trim();
        String displayName = validateDisplayName(input.displayName, mechanicName);
        if (!ROD_NAME.matcher(rodName).matches())
            throw new IllegalArgumentException("rodName must be a simple lowercase registry name using a-z, 0-9, underscore, or hyphen");
        if (!modid.matches("[a-z0-9_.-]+"))
            throw new IllegalArgumentException("The workspace modid is not a valid resource namespace: " + modid);

        int waitMin = validateInt("waitTimeMin", input.waitTimeMin, 100, 1, 20000);
        int waitMax = validateInt("waitTimeMax", input.waitTimeMax, 600, 1, 20000);
        int approachMin = validateInt("fishApproachMin", input.fishApproachMin, 20, 1, 2000);
        int approachMax = validateInt("fishApproachMax", input.fishApproachMax, 80, 1, 2000);
        int biteMin = validateInt("biteWindowMin", input.biteWindowMin, 20, 1, 2000);
        int biteMax = validateInt("biteWindowMax", input.biteWindowMax, 40, 1, 2000);
        validatePair("waitTime", waitMin, waitMax);
        validatePair("fishApproach", approachMin, approachMax);
        validatePair("biteWindow", biteMin, biteMax);
        double reelPull = validateDouble("reelPullMultiplier", input.reelPullMultiplier, 1.0, 0.05, 5.0);
        int durability = validateInt("durability", input.durability, 64, 1, 100000);
        int enchantability = validateInt("enchantability", input.enchantability, 1, 0, 100);
        List<EnchantmentSpec> enchantments = validateEnchantments(workspace, input.enchantments);
        String rarity = validateChoice("rarity", input.rarity, "COMMON", RARITIES);
        String creativeTab = input.creativeTab == null || input.creativeTab.isBlank() ? "TOOLS" : input.creativeTab.trim().toUpperCase(Locale.ROOT);
        if (!"NONE".equals(creativeTab) && !CREATIVE_TABS.containsKey(creativeTab))
            throw new IllegalArgumentException("creativeTab must be TOOLS, COMBAT, FOOD, INGREDIENTS, or NONE");

        TargetFluid targetFluid = normalizeTargetFluid(workspace, input.targetFluid);
        boolean fireResistant = input.fireResistant == null ? "minecraft:lava".equals(targetFluid.id) : input.fireResistant;
        String castSound = nullableMappedRuntimeId(workspace, input.castSound, "sounds", ElementUtil.loadAllSounds(workspace), 0, "sound", "castSound");
        String retrieveSound = nullableMappedRuntimeId(workspace, input.retrieveSound, "sounds", ElementUtil.loadAllSounds(workspace), 0, "sound", "retrieveSound");
        String biteSound = nullableMappedRuntimeId(workspace, input.biteSound, "sounds", ElementUtil.loadAllSounds(workspace), 0, "sound", "biteSound");
        String trackingParticle = nullableMappedRuntimeId(workspace, input.trackingParticle, "particles", ElementUtil.loadAllParticles(workspace), 1, "particle", "trackingParticle");
        String bubbleParticle = nullableMappedRuntimeId(workspace, input.bubbleParticle, "particles", ElementUtil.loadAllParticles(workspace), 1, "particle", "bubbleParticle");
        String splashParticle = nullableMappedRuntimeId(workspace, input.splashParticle, "particles", ElementUtil.loadAllParticles(workspace), 1, "particle", "splashParticle");

        String normalTexture = optionalTexture(workspace, input.texture, "texture");
        String castTexture = optionalTexture(workspace, input.castTexture, "castTexture");
        if (castTexture == null)
            castTexture = normalTexture;

        List<CatchSpec> catches = validateCatches(workspace, input.catches);
        String lootTableId = resolveLootTable(workspace, modid, rodName, input.lootTable, catches);
        boolean overwrite = input.overwrite != null && input.overwrite;

        String basePackage = workspace.getWorkspaceSettings().getModElementsPackage();
        if (basePackage == null || basePackage.isBlank() || !basePackage.matches("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+"))
            throw new IllegalArgumentException("The workspace mod elements package is invalid for generated Java: " + basePackage);

        String existingRodName = managedRegistrationRodName(workspace, basePackage, mechanicName, modid);
        validateRodIdentity(workspace, basePackage, mechanicName, modid, rodName, existingRodName);

        Map<File, String> writes = buildWrites(workspace, modid, basePackage, mechanicName, rodName, displayName, targetFluid,
                lootTableId, catches, waitMin, waitMax, approachMin, approachMax, biteMin, biteMax, reelPull,
                durability, enchantability, enchantments, fireResistant, rarity, creativeTab, castSound, retrieveSound, biteSound,
                trackingParticle, bubbleParticle, splashParticle, normalTexture, castTexture);
        validateWriteTargets(workspace, writes, overwrite, existingRodName != null);
        writeWithRollback(workspace, writes);
        workspace.markDirty();
        workspace.getHistoryManager().checkpoint("manual");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("mechanicName", mechanicName);
        result.put("rodItem", modid + ":" + rodName);
        result.put("displayName", displayName);
        result.put("targetFluid", (targetFluid.tag ? "#" : "") + targetFluid.id);
        result.put("lootTable", lootTableId);
        result.put("generatedCatchLootTable", !catches.isEmpty());
        result.put("catchCount", catches.size());
        result.put("durability", durability);
        result.put("enchantability", enchantability);
        result.put("enchantmentCount", enchantments.size());
        result.put("enchantments", enchantments.stream().map(entry -> entry.id() + "x" + entry.level()).toList());
        result.put("fireResistant", fireResistant);
        result.put("creativeTab", creativeTab);
        result.put("waitTimeTicks", List.of(waitMin, waitMax));
        result.put("fishApproachTicks", List.of(approachMin, approachMax));
        result.put("biteWindowTicks", List.of(biteMin, biteMax));
        result.put("reelPullMultiplier", reelPull);
        result.put("mixinConfig", modid + ".mcpext.fishing.mixins.json");
        List<String> paths = new ArrayList<>();
        File root = workspace.getWorkspaceFolder();
        for (File file : writes.keySet())
            paths.add(root.toPath().relativize(file.toPath()).toString().replace(File.separatorChar, '/'));
        result.put("writtenFiles", paths);
        result.put("warning", "Regenerate/build the workspace before running it; generated fishing runtime Java is not active in already-running clients or servers.");
        return result;
    }

    private static Map<File, String> buildWrites(Workspace workspace, String modid, String basePackage, String prefix,
            String rodName, String displayName, TargetFluid targetFluid, String lootTableId, List<CatchSpec> catches, int waitMin, int waitMax,
            int approachMin, int approachMax, int biteMin, int biteMax, double reelPull, int durability,
            int enchantability, List<EnchantmentSpec> enchantments, boolean fireResistant, String rarity, String creativeTab, @Nullable String castSound,
            @Nullable String retrieveSound, @Nullable String biteSound, @Nullable String trackingParticle,
            @Nullable String bubbleParticle, @Nullable String splashParticle, @Nullable String texture,
            @Nullable String castTexture) throws IOException {
        File root = workspace.getWorkspaceFolder();
        String packagePath = basePackage.replace('.', '/');
        File javaRoot = new File(root, "src/main/java");
        File resourcesRoot = new File(root, "src/main/resources");
        Map<File, String> writes = new LinkedHashMap<>();

        Map<String, String> sharedReplacements = Map.of("PACKAGE", basePackage);
        writeTemplate(writes, new File(javaRoot, packagePath + "/customfishing/CustomFishingConfig.java"),
                "CustomFishingConfig.java.tpl", sharedReplacements);
        writeTemplate(writes, new File(javaRoot, packagePath + "/customfishing/CustomFishingHookAccess.java"),
                "CustomFishingHookAccess.java.tpl", sharedReplacements);
        writeTemplate(writes, new File(javaRoot, packagePath + "/mixin/CustomFishingHookMixin.java"),
                "CustomFishingHookMixin.java.tpl", sharedReplacements);

        Map<String, String> rodReplacements = new LinkedHashMap<>(sharedReplacements);
        rodReplacements.put("PREFIX", prefix);
        writeTemplate(writes, new File(javaRoot, packagePath + "/customfishing/" + prefix + "RodItem.java"),
                "RodItem.java.tpl", rodReplacements);

        String configArgs = identifierLiteral(targetFluid.id) + ", " + targetFluid.tag + ", " + identifierLiteral(lootTableId)
                + ", " + waitMin + ", " + waitMax + ", " + approachMin + ", " + approachMax + ", " + biteMin + ", " + biteMax
                + ", " + reelPull + ", " + identifierLiteral(biteSound) + ", " + identifierLiteral(castSound)
                + ", " + identifierLiteral(retrieveSound) + ", " + identifierLiteral(trackingParticle) + ", "
                + identifierLiteral(bubbleParticle) + ", " + identifierLiteral(splashParticle) + ", " + enchantmentMapLiteral(enchantments);
        String itemProperties = ".durability(" + durability + ")" + (enchantability > 0 ? ".enchantable(" + enchantability + ")" : "")
                + (fireResistant ? ".fireResistant()" : "") + ".rarity(Rarity." + rarity + ")";
        Map<String, String> registrationReplacements = new LinkedHashMap<>(rodReplacements);
        registrationReplacements.put("MODID", modid);
        registrationReplacements.put("RODNAME", rodName);
        registrationReplacements.put("DISPLAYNAME", javaString(displayName));
        registrationReplacements.put("CONFIG_ARGS", configArgs);
        registrationReplacements.put("ITEM_PROPERTIES", itemProperties);
        registrationReplacements.put("CREATIVE_TAB", "NONE".equals(creativeTab) ? "null" : CREATIVE_TABS.get(creativeTab));
        writeTemplate(writes, new File(javaRoot, packagePath + "/customfishing/" + prefix + "Registration.java"),
                "Registration.java.tpl", registrationReplacements);

        String mixinConfigName = modid + ".mcpext.fishing.mixins.json";
        ObjectNode mixinConfig = MAPPER.createObjectNode();
        mixinConfig.put("required", true);
        mixinConfig.put("package", basePackage + ".mixin");
        mixinConfig.put("compatibilityLevel", "JAVA_21");
        mixinConfig.put("minVersion", "0.8");
        ArrayNode mixins = mixinConfig.putArray("mixins");
        mixins.add("CustomFishingHookMixin");
        mixinConfig.putArray("client");
        mixinConfig.putArray("server");
        ObjectNode injectors = mixinConfig.putObject("injectors");
        injectors.put("defaultRequire", 1);
        writes.put(new File(resourcesRoot, mixinConfigName), MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(mixinConfig) + "\n");

        File modsToml = new File(resourcesRoot, "META-INF/neoforge.mods.toml");
        if (!modsToml.isFile())
            throw new IllegalArgumentException("META-INF/neoforge.mods.toml not found; regenerate the workspace first");
        String oldModsToml = Files.readString(modsToml.toPath(), StandardCharsets.UTF_8);
        writes.put(modsToml, addMixinConfigToModsToml(oldModsToml, mixinConfigName));

        writes.put(new File(resourcesRoot, "assets/" + modid + "/items/" + rodName + ".json"),
                itemDefinitionJson(modid, rodName, texture != null));
        if (texture != null) {
            writes.put(new File(resourcesRoot, "assets/" + modid + "/models/item/" + rodName + ".json"), itemModelJson(modid, texture));
            writes.put(new File(resourcesRoot, "assets/" + modid + "/models/item/" + rodName + "_cast.json"), itemModelJson(modid, castTexture));
        }
        if (!catches.isEmpty())
            writes.put(new File(resourcesRoot, "data/" + modid + "/loot_table/fishing/" + rodName + ".json"), catchLootTableJson(catches));
        return writes;
    }

    private static void writeTemplate(Map<File, String> writes, File target, String templateName, Map<String, String> replacements)
            throws IOException {
        String resource = "/customfishing/" + templateName;
        String template;
        try (InputStream input = BridgeCustomFishing.class.getResourceAsStream(resource)) {
            if (input == null)
                throw new IllegalStateException("Missing custom fishing template: " + resource);
            template = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (Map.Entry<String, String> entry : replacements.entrySet())
            template = template.replace("@" + entry.getKey() + "@", entry.getValue());
        if (template.contains("@PACKAGE@") || template.contains("@PREFIX@") || template.contains("@MODID@")
                || template.contains("@RODNAME@") || template.contains("@DISPLAYNAME@") || template.contains("@CONFIG_ARGS@")
                || template.contains("@ITEM_PROPERTIES@") || template.contains("@CREATIVE_TAB@"))
            throw new IllegalStateException("Unreplaced custom fishing template token in " + templateName);
        writes.put(target, template);
    }

    private static void validateWriteTargets(Workspace workspace, Map<File, String> writes, boolean overwrite, boolean helperOwned) throws IOException {
        Path workspaceRoot = workspace.getWorkspaceFolder().getCanonicalFile().toPath();
        for (Map.Entry<File, String> entry : writes.entrySet()) {
            File file = entry.getKey();
            Path canonical = file.getCanonicalFile().toPath();
            if (!canonical.startsWith(workspaceRoot))
                throw new IllegalArgumentException("Refusing to write outside the workspace: " + file);
            rejectSymlinks(file.toPath(), workspaceRoot);
            boolean shared = file.getName().equals("CustomFishingConfig.java") || file.getName().equals("CustomFishingHookAccess.java")
                    || file.getName().equals("CustomFishingHookMixin.java") || file.getName().endsWith(".mcpext.fishing.mixins.json")
                    || file.getName().equals("neoforge.mods.toml");
            if (!file.exists())
                continue;
            if (shared) {
                String existing = Files.readString(file.toPath(), StandardCharsets.UTF_8);
                if (entry.getValue().equals(existing))
                    continue;
                if ((file.getName().endsWith(".java")) && !existing.contains(MANAGED_MARKER))
                    throw new IllegalArgumentException("Shared custom fishing Java file exists but is not managed by this helper: " + file.getName());
                if (!overwrite && !file.getName().equals("neoforge.mods.toml"))
                    throw new IllegalArgumentException("Shared custom fishing output differs from the canonical generated content: "
                            + displayWorkspacePath(workspace, file) + "; set overwrite=true to update it");
                continue;
            }
            if (!overwrite)
                throw new IllegalArgumentException("Generated custom fishing output already exists: " + displayWorkspacePath(workspace, file)
                        + "; set overwrite=true to update the mechanic");
            if (file.getName().endsWith(".java") && !Files.readString(file.toPath(), StandardCharsets.UTF_8).contains(MANAGED_MARKER))
                throw new IllegalArgumentException("Refusing to overwrite unmanaged Java source: " + displayWorkspacePath(workspace, file));
            if (!file.getName().endsWith(".java") && !helperOwned)
                throw new IllegalArgumentException("Refusing to overwrite custom fishing resource not confirmed as owned by this mechanic: "
                        + displayWorkspacePath(workspace, file));
        }
    }

    private static void validateRodIdentity(Workspace workspace, String basePackage, String mechanicName, String modid,
            String rodName, @Nullable String existingRodName) {
        if (existingRodName != null && !existingRodName.equals(rodName))
            throw new IllegalArgumentException("rodName cannot change when updating an existing custom fishing mechanic; existing rod "
                    + modid + ":" + existingRodName + " would be orphaned");
        for (ModElement element : workspace.getModElements()) {
            if ("code".equals(element.getTypeString()) && rodName.equals(element.getRegistryName()))
                throw new IllegalArgumentException("rodName conflicts with custom Java element " + element.getName()
                        + "; custom Java may register item registry entries opaquely");
            for (MCItem mcItem : element.getMCItems()) {
                if (!"item".equals(mcItem.getType()) && !"block".equals(mcItem.getType()))
                    continue;
                String itemId = runtimeItemIdentifier(workspace, mcItem.getName(), "rodName");
                if ((modid + ":" + rodName).equals(itemId))
                    throw new IllegalArgumentException("rodName conflicts with workspace element item registry " + itemId);
            }
        }
        File folder = new File(workspace.getWorkspaceFolder(),
                "src/main/java/" + basePackage.replace('.', '/') + "/customfishing");
        File[] registrations = folder.listFiles((dir, name) -> name.endsWith("Registration.java"));
        if (registrations == null)
            return;
        String currentName = mechanicName + "Registration.java";
        for (File registration : registrations) {
            if (registration.getName().equals(currentName))
                continue;
            String otherRodName = managedRegistrationRodName(registration, modid);
            if (rodName.equals(otherRodName))
                throw new IllegalArgumentException("rodName is already used by custom fishing mechanic " + registration.getName());
        }
    }

    @Nullable private static String managedRegistrationRodName(Workspace workspace, String basePackage, String mechanicName, String modid) {
        File registration = new File(workspace.getWorkspaceFolder(),
                "src/main/java/" + basePackage.replace('.', '/') + "/customfishing/" + mechanicName + "Registration.java");
        return managedRegistrationRodName(registration, modid);
    }

    @Nullable private static String managedRegistrationRodName(File registration, String modid) {
        if (!registration.isFile())
            return null;
        try {
            String content = Files.readString(registration.toPath(), StandardCharsets.UTF_8);
            if (!content.contains(MANAGED_MARKER))
                return null;
            Matcher matcher = Pattern.compile("Identifier\\.fromNamespaceAndPath\\(\\s*\"" + Pattern.quote(modid)
                    + "\"\\s*,\\s*\"([a-z0-9_-]+)\"\\s*\\)").matcher(content);
            return matcher.find() ? matcher.group(1) : null;
        } catch (IOException e) {
            return null;
        }
    }

    private static void writeWithRollback(Workspace workspace, Map<File, String> writes) throws IOException {
        Map<File, String> originals = new LinkedHashMap<>();
        for (File file : writes.keySet())
            originals.put(file, file.isFile() ? Files.readString(file.toPath(), StandardCharsets.UTF_8) : null);
        try {
            for (Map.Entry<File, String> entry : writes.entrySet())
                writeAtomically(entry.getKey(), entry.getValue());
            for (Map.Entry<File, String> entry : writes.entrySet()) {
                if (!entry.getValue().equals(Files.readString(entry.getKey().toPath(), StandardCharsets.UTF_8)))
                    throw new IOException("Written custom fishing output did not match the validated content: "
                            + displayWorkspacePath(workspace, entry.getKey()));
            }
        } catch (IOException | RuntimeException e) {
            for (Map.Entry<File, String> entry : originals.entrySet()) {
                try {
                    if (entry.getValue() == null)
                        Files.deleteIfExists(entry.getKey().toPath());
                    else
                        writeAtomically(entry.getKey(), entry.getValue());
                } catch (IOException rollbackFailure) {
                    e.addSuppressed(rollbackFailure);
                }
            }
            throw e;
        }
    }

    private static void writeAtomically(File file, String content) throws IOException {
        Files.createDirectories(file.getParentFile().toPath());
        Path temporary = Files.createTempFile(file.getParentFile().toPath(), file.getName(), ".tmp");
        Files.writeString(temporary, content, StandardCharsets.UTF_8);
        try {
            Files.move(temporary, file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Files.move(temporary, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void rejectSymlinks(Path target, Path workspaceRoot) throws IOException {
        Path relative = workspaceRoot.relativize(target.toAbsolutePath().normalize());
        Path current = workspaceRoot;
        for (Path part : relative) {
            current = current.resolve(part);
            if (Files.isSymbolicLink(current))
                throw new IllegalArgumentException("Refusing to write through a symbolic link: " + current);
        }
    }

    private static String addMixinConfigToModsToml(String modsToml, String mixinConfigName) {
        if (Pattern.compile("(?m)^\\s*config\\s*=\\s*['\"]" + Pattern.quote(mixinConfigName) + "['\"]").matcher(modsToml).find())
            return modsToml;
        String start = "# Start of user code block custom mixins";
        String end = "# End of user code block custom mixins";
        int startIndex = modsToml.indexOf(start);
        int endIndex = modsToml.indexOf(end);
        if (startIndex < 0 || endIndex < startIndex)
            throw new IllegalArgumentException("neoforge.mods.toml does not contain the custom mixins user code block");
        String insertion = "[[mixins]]\n    config = \"" + mixinConfigName + "\"\n";
        return modsToml.substring(0, endIndex) + insertion + modsToml.substring(endIndex);
    }

    private static TargetFluid normalizeTargetFluid(Workspace workspace, @Nullable String input) {
        String raw = input == null || input.isBlank() ? "#minecraft:lava" : input.trim();
        if (raw.startsWith("#")) {
            String tag = raw.substring(1);
            if (!RESOURCE_ID.matcher(tag).matches())
                throw new IllegalArgumentException("targetFluid tag must use #namespace:path syntax: " + input);
            return new TargetFluid(tag, true);
        }
        List<DataListEntry> fluids = ElementUtil.loadAllFluids(workspace);
        String key = normalizeCustomRuntimeFluidReference(workspace, raw, fluids);
        return new TargetFluid(runtimeMappedIdentifier(workspace, key, "fluids", 1, "targetFluid"), false);
    }

    private static String normalizeCustomRuntimeFluidReference(Workspace workspace, String raw, List<DataListEntry> fluids) {
        int separator = raw.indexOf(':');
        if (separator >= 0) {
            String namespace = raw.substring(0, separator);
            String path = raw.substring(separator + 1);
            boolean customNamespace = "custom".equalsIgnoreCase(namespace);
            if (customNamespace || namespace.equalsIgnoreCase(workspace.getWorkspaceSettings().getModID())) {
                List<DataListEntry> exactKeyMatches = new ArrayList<>();
                List<DataListEntry> exactRegistryMatches = new ArrayList<>();
                List<DataListEntry> looseKeyMatches = new ArrayList<>();
                List<DataListEntry> looseRegistryMatches = new ArrayList<>();
                for (DataListEntry entry : fluids) {
                    if (!entry.getName().startsWith("CUSTOM:"))
                        continue;
                    String elementName = entry.getName().substring("CUSTOM:".length());
                    ModElement element = workspace.getModElementByName(elementName);
                    if (entry.getName().equals("CUSTOM:" + path))
                        addDistinctFluidMatch(exactKeyMatches, entry);
                    if (element != null && element.getRegistryName().equals(path))
                        addDistinctFluidMatch(exactRegistryMatches, entry);
                    if (entry.getName().equalsIgnoreCase("CUSTOM:" + path))
                        addDistinctFluidMatch(looseKeyMatches, entry);
                    if (element != null && element.getRegistryName().equalsIgnoreCase(path))
                        addDistinctFluidMatch(looseRegistryMatches, entry);
                }

                String resolved = uniqueFluidReference(customNamespace ? exactKeyMatches : exactRegistryMatches, raw);
                if (resolved != null)
                    return resolved;
                resolved = uniqueFluidReference(customNamespace ? exactRegistryMatches : exactKeyMatches, raw);
                if (resolved != null)
                    return resolved;
                resolved = uniqueFluidReference(customNamespace ? looseKeyMatches : looseRegistryMatches, raw);
                if (resolved != null)
                    return resolved;
                resolved = uniqueFluidReference(customNamespace ? looseRegistryMatches : looseKeyMatches, raw);
                if (resolved != null)
                    return resolved;
                throw new IllegalArgumentException("targetFluid references missing custom fluid: " + raw);
            }
        }
        return BridgeBiome.normalizeMappableReference(workspace, raw, "targetFluid", fluids, "fluids", 1, "fluid");
    }

    private static void addDistinctFluidMatch(List<DataListEntry> matches, DataListEntry entry) {
        if (matches.stream().noneMatch(match -> match.getName().equals(entry.getName())))
            matches.add(entry);
    }

    @Nullable private static String uniqueFluidReference(List<DataListEntry> matches, String raw) {
        if (matches.size() > 1)
            throw new IllegalArgumentException("targetFluid custom fluid reference is ambiguous between "
                    + matches.stream().map(DataListEntry::getName).toList() + ": " + raw);
        return matches.size() == 1 ? matches.get(0).getName() : null;
    }

    @Nullable private static String nullableMappedRuntimeId(Workspace workspace, @Nullable String input, String mapping,
            List<DataListEntry> entries, int registryIndex, String noun, String field) {
        if (input == null || input.isBlank())
            return null;
        String key = BridgeBiome.normalizeMappableReference(workspace, input, field, entries, mapping, registryIndex, noun);
        return runtimeMappedIdentifier(workspace, key, mapping, registryIndex, field);
    }

    private static List<EnchantmentSpec> validateEnchantments(Workspace workspace,
            @Nullable List<CreateCustomFishingMechanicTool.EnchantmentEntry> input) {
        List<EnchantmentSpec> result = new ArrayList<>();
        if (input == null)
            return result;
        if (input.isEmpty())
            throw new IllegalArgumentException("enchantments must contain at least one entry when supplied");
        if (input.size() > 20)
            throw new IllegalArgumentException("enchantments supports at most 20 entries");
        HashSet<String> seen = new HashSet<>();
        int index = 0;
        for (CreateCustomFishingMechanicTool.EnchantmentEntry entry : input) {
            index++;
            if (entry == null)
                throw new IllegalArgumentException("enchantments[" + index + "] must not be null");
            String field = "enchantments[" + index + "].enchantment";
            String key = BridgeBiome.normalizeMappableReference(workspace, entry.enchantment, field,
                    ElementUtil.loadAllEnchantments(workspace), "enchantments", 1, "enchantment");
            String id = runtimeMappedIdentifier(workspace, key, "enchantments", 1, field);
            if (!seen.add(id))
                throw new IllegalArgumentException(field + " duplicates enchantment " + id);
            int level = validateInt("enchantments[" + index + "].level", entry.level, 1, 1, 255);
            result.add(new EnchantmentSpec(id, level));
        }
        return result;
    }

    private static String enchantmentMapLiteral(List<EnchantmentSpec> enchantments) {
        if (enchantments.isEmpty())
            return "java.util.Map.of()";
        List<String> entries = new ArrayList<>();
        for (EnchantmentSpec enchantment : enchantments)
            entries.add("java.util.Map.entry(" + identifierLiteral(enchantment.id()) + ", " + enchantment.level() + ")");
        return "java.util.Map.ofEntries(" + String.join(", ", entries) + ")";
    }

    private static String runtimeMappedIdentifier(Workspace workspace, String key, String mappingSource, int registryIndex, String field) {
        String modid = workspace.getWorkspaceSettings().getModID();
        if (key.startsWith("CUSTOM:")) {
            String customName = key.substring("CUSTOM:".length());
            if ("sounds".equals(mappingSource)) {
                String soundName = workspace.getSoundElements().stream()
                        .filter(sound -> sound.getName().equalsIgnoreCase(customName))
                        .map(sound -> sound.getName()).findFirst()
                        .orElseThrow(() -> new IllegalArgumentException(field + " references missing custom sound: " + key));
                return modid + ":" + soundName;
            }
            String customMapped = new NameMapper(workspace, mappingSource).getMapping(key, registryIndex);
            if (customMapped == null || customMapped.isBlank() || customMapped.startsWith("CUSTOM:")
                    || customMapped.contains("deleted_mod_element") || customMapped.contains("@"))
                throw new IllegalArgumentException(field + " is not supported by the active generator runtime registry mapping: " + key);
            if (!customMapped.contains(":"))
                customMapped = "minecraft:" + customMapped;
            if (!RESOURCE_ID.matcher(customMapped).matches())
                throw new IllegalArgumentException(field + " resolved to an invalid runtime identifier: " + customMapped);
            return customMapped;
        }
        Object value = workspace.getGenerator().getMappings().getMapping(mappingSource).get(key);
        String mapped = null;
        if (value instanceof List<?> values && values.size() > registryIndex && values.get(registryIndex) instanceof String stringValue)
            mapped = stringValue;
        else if (value instanceof String stringValue)
            mapped = stringValue;
        if (mapped == null || mapped.isBlank() || mapped.startsWith("#") || mapped.contains("@"))
            throw new IllegalArgumentException(field + " is not supported by the active generator runtime registry mapping: " + key);
        if (!mapped.contains(":"))
            mapped = "minecraft:" + mapped;
        if (!RESOURCE_ID.matcher(mapped).matches())
            throw new IllegalArgumentException(field + " resolved to an invalid runtime identifier: " + mapped);
        return mapped;
    }

    private static List<CatchSpec> validateCatches(Workspace workspace, @Nullable List<CreateCustomFishingMechanicTool.CatchEntry> input) {
        List<CatchSpec> result = new ArrayList<>();
        if (input == null)
            return result;
        if (input.isEmpty())
            throw new IllegalArgumentException("catches must contain at least one entry when supplied");
        if (input.size() > 100)
            throw new IllegalArgumentException("catches supports at most 100 entries");
        int index = 0;
        for (CreateCustomFishingMechanicTool.CatchEntry entry : input) {
            index++;
            if (entry == null)
                throw new IllegalArgumentException("catches[" + index + "] must not be null");
            String field = "catches[" + index + "].item";
            String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, entry.item, field);
            if (normalized.isBlank() || normalized.startsWith("TAG:"))
                throw new IllegalArgumentException(field + " must be a concrete item or item-form block, not air or a tag");
            int weight = validateInt("catches[" + index + "].weight", entry.weight, 1, 1, 1000);
            int count = validateInt("catches[" + index + "].count", entry.count, 1, 1, 99);
            result.add(new CatchSpec(runtimeItemIdentifier(workspace, normalized, field), weight, count));
        }
        return result;
    }

    private static String runtimeItemIdentifier(Workspace workspace, String normalized, String field) {
        String modid = workspace.getWorkspaceSettings().getModID();
        if (normalized.startsWith("CUSTOM:")) {
            String custom = normalized.substring("CUSTOM:".length());
            String elementPart = custom;
            String suffix = null;
            int dot = custom.indexOf('.');
            if (dot >= 0) {
                elementPart = custom.substring(0, dot);
                suffix = custom.substring(dot + 1);
            }
            ModElement element = workspace.getModElementByName(elementPart);
            if (element == null)
                throw new IllegalArgumentException(field + " references missing custom element: " + normalized);
            if (suffix != null) {
                suffix = suffix.toLowerCase(Locale.ROOT).replace('.', '_');
                if ("body".equals(suffix))
                    suffix = "chestplate";
                else if ("legs".equals(suffix))
                    suffix = "leggings";
            }
            return modid + ":" + element.getRegistryName() + (suffix == null ? "" : "_" + suffix);
        }
        String mapped = new NameMapper(workspace, "blocksitems").getMapping(normalized, 1);
        if (mapped == null || mapped.isBlank() || mapped.startsWith("#"))
            throw new IllegalArgumentException(field + " does not resolve to a concrete item identifier: " + normalized);
        if (!mapped.contains(":"))
            mapped = "minecraft:" + mapped;
        if (!RESOURCE_ID.matcher(mapped).matches())
            throw new IllegalArgumentException(field + " resolved to an invalid item identifier: " + mapped);
        return mapped;
    }

    private static String resolveLootTable(Workspace workspace, String modid, String rodName, @Nullable String input,
            List<CatchSpec> catches) {
        if (input != null && !input.isBlank() && !catches.isEmpty())
            throw new IllegalArgumentException("lootTable and catches are mutually exclusive; use an existing table or generated catches, not both");
        if (!catches.isEmpty())
            return modid + ":fishing/" + rodName;
        if (input == null || input.isBlank())
            return "minecraft:gameplay/fishing";
        String value = input.trim();
        if (!value.contains(":"))
            value = modid + ":" + value;
        if (!RESOURCE_ID.matcher(value).matches())
            throw new IllegalArgumentException("lootTable must be a valid loot-table identifier: " + input);
        if (value.startsWith(modid + ":")) {
            File generated = new File(workspace.getWorkspaceFolder(), "src/main/resources/data/" + modid + "/loot_table/"
                    + value.substring((modid + ":").length()) + ".json");
            if (!generated.isFile())
                throw new IllegalArgumentException("lootTable references a workspace table that has not been generated yet: " + value);
        }
        return value;
    }

    private static String catchLootTableJson(List<CatchSpec> catches) {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("type", "minecraft:fishing");
        ArrayNode pools = root.putArray("pools");
        ObjectNode pool = pools.addObject();
        pool.put("rolls", 1);
        ArrayNode entries = pool.putArray("entries");
        for (CatchSpec spec : catches) {
            ObjectNode entry = entries.addObject();
            entry.put("type", "minecraft:item");
            entry.put("name", spec.item);
            if (spec.weight != 1)
                entry.put("weight", spec.weight);
            if (spec.count != 1) {
                ArrayNode functions = entry.putArray("functions");
                ObjectNode function = functions.addObject();
                function.put("function", "minecraft:set_count");
                function.put("count", spec.count);
            }
        }
        try {
            return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(root) + "\n";
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize generated fishing loot table", e);
        }
    }

    private static String itemDefinitionJson(String modid, String rodName, boolean customModel) {
        String normal = customModel ? modid + ":item/" + rodName : "minecraft:item/fishing_rod";
        String cast = customModel ? modid + ":item/" + rodName + "_cast" : "minecraft:item/fishing_rod_cast";
        return "{\n"
                + "  \"model\": {\n"
                + "    \"type\": \"minecraft:condition\",\n"
                + "    \"on_false\": {\n"
                + "      \"type\": \"minecraft:model\",\n"
                + "      \"model\": \"" + normal + "\"\n"
                + "    },\n"
                + "    \"on_true\": {\n"
                + "      \"type\": \"minecraft:model\",\n"
                + "      \"model\": \"" + cast + "\"\n"
                + "    },\n"
                + "    \"property\": \"minecraft:fishing_rod/cast\"\n"
                + "  }\n"
                + "}\n";
    }

    private static String itemModelJson(String modid, String texture) {
        return "{\n  \"parent\": \"minecraft:item/handheld_rod\",\n  \"textures\": {\n    \"layer0\": \"" + modid + ":item/" + texture + "\"\n  }\n}\n";
    }

    @Nullable private static String optionalTexture(Workspace workspace, @Nullable String input, String field) {
        if (input == null || input.isBlank())
            return null;
        String value = input.trim();
        if (value.endsWith(".png"))
            value = value.substring(0, value.length() - 4);
        if (!value.matches("[a-z0-9_-]+"))
            throw new IllegalArgumentException(field + " must be a simple lowercase workspace item texture name without directories");
        TextureHolder texture = new TextureHolder(workspace, value);
        try {
            if (!texture.toFile(TextureType.ITEM).isFile())
                throw new IllegalArgumentException(field + " texture does not exist in workspace item textures: " + input);
        } catch (IOException e) {
            throw new IllegalArgumentException(field + " texture could not be resolved: " + input, e);
        }
        return value;
    }

    private static String validateDisplayName(@Nullable String input, String mechanicName) {
        String value = input == null || input.isBlank() ? prettifyMechanicName(mechanicName) : input.trim();
        if (value.isEmpty() || value.length() > 100)
            throw new IllegalArgumentException("displayName must contain 1 to 100 characters");
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i)))
                throw new IllegalArgumentException("displayName must not contain control characters");
        }
        return value;
    }

    private static String prettifyMechanicName(String mechanicName) {
        return mechanicName.replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ");
    }

    private static String javaString(String value) {
        StringBuilder result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' || c == '"')
                result.append('\\');
            result.append(c);
        }
        return result.toString();
    }

    private static String validateMechanicName(String input) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException("mechanicName must not be empty");
        String value = input.trim();
        if (!JAVA_TYPE.matcher(value).matches() || JavaConventions.isStringReservedJavaWord(value))
            throw new IllegalArgumentException("mechanicName must be a CamelCase Java type-safe name: " + input);
        if (value.length() > 64)
            throw new IllegalArgumentException("mechanicName must be at most 64 characters");
        return value;
    }

    private static String toSnakeCase(String value) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (Character.isUpperCase(ch) && i > 0)
                result.append('_');
            result.append(Character.toLowerCase(ch));
        }
        return result.toString();
    }

    private static int validateInt(String field, @Nullable Integer input, int defaultValue, int min, int max) {
        int value = input == null ? defaultValue : input;
        if (value < min || value > max)
            throw new IllegalArgumentException(field + " must be from " + min + " to " + max);
        return value;
    }

    private static double validateDouble(String field, @Nullable Double input, double defaultValue, double min, double max) {
        double value = input == null ? defaultValue : input;
        if (!Double.isFinite(value) || value < min || value > max)
            throw new IllegalArgumentException(field + " must be a finite number from " + min + " to " + max);
        return value;
    }

    private static void validatePair(String field, int min, int max) {
        if (min > max)
            throw new IllegalArgumentException(field + "Min must be less than or equal to " + field + "Max");
    }

    private static String validateChoice(String field, @Nullable String input, String defaultValue, List<String> choices) {
        String value = input == null || input.isBlank() ? defaultValue : input.trim().toUpperCase(Locale.ROOT);
        if (!choices.contains(value))
            throw new IllegalArgumentException(field + " must be one of " + choices);
        return value;
    }

    private static String identifierLiteral(@Nullable String identifier) {
        return identifier == null ? "null" : "Identifier.parse(\"" + identifier + "\")";
    }

    private static String displayWorkspacePath(Workspace workspace, File file) {
        try {
            return workspace.getWorkspaceFolder().toPath().relativize(file.toPath()).toString();
        } catch (Exception e) {
            return file.getPath();
        }
    }

    private record TargetFluid(String id, boolean tag) {
    }

    private record CatchSpec(String item, int weight, int count) {
    }

    private record EnchantmentSpec(String id, int level) {
    }
}
