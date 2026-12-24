package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.ProfessionEntry;
import net.mcreator.element.types.VillagerTrade;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.TagElement;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.lang.module.ModuleDescriptor;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

final class BridgeVillagerTrade {

    private static final int MAX_TRADES_PER_ELEMENT = 64;

    private BridgeVillagerTrade() {
    }

    static Map<String, Object> createVillagerTrade(MCreator mcreator, CreateVillagerTradeTool.Args input)
            throws Exception {
        return createVillagerTrade(mcreator, input, new ArrayList<>());
    }

    static Map<String, Object> createVillagerTrade(MCreator mcreator, CreateVillagerTradeTool.Args input,
            List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.VILLAGERTRADE))
            throw new IllegalArgumentException("The active generator does not support villager-trade elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName,
                ModElementType.VILLAGERTRADE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.VILLAGERTRADE);
        Preflight preflight = preflight(workspace, input,
                mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.VILLAGERPROFESSION));
        validateCustomReferencesSupported(workspace, preflight,
                type -> mcreator.getGeneratorStats().isModElementTypeCovered(type));

        VillagerTrade villagerTrade = buildVillagerTrade(workspace, modElement, preflight);
        boolean legacyFormat = isLegacyTradeFormat(workspace);
        List<GeneratorFile> preview = previewGeneratedOutputs(mcreator, villagerTrade, legacyFormat);
        validateExpectedOutputs(modElement, villagerTrade, preview, legacyFormat);
        if (!legacyFormat)
            validateManagedTradeTagFiles(workspace, preview, villagerTrade);
        LegacyTradeInitSnapshot legacyBefore = legacyFormat ? LegacyTradeInitSnapshot.capture(workspace) : null;

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("profession", preflight.profession());
        extra.put("wanderingTrader", villagerTrade.isWanderingTrader());
        extra.put("tradeCount", villagerTrade.trades.size());
        extra.put("trades", tradeSummaries(villagerTrade));
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));
        Map<String, Object> creationResult;
        try {
            creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, villagerTrade, extra,
                    createdElements);
            if (legacyFormat)
                verifyLegacyGeneratedOutput(workspace, villagerTrade, legacyBefore);
            else {
                verifyGeneratedOutputs(preview, workspace, villagerTrade);
                verifyManagedTradeTags(workspace, preview, villagerTrade);
            }
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            throw new IllegalStateException("Basic villager-trade creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll(creationResult);
        result.put("atomicRollback", true);
        result.put("tradeElement", workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName());
        return result;
    }

    private record Preflight(String profession, List<TradeValues> trades) {
    }

    private record TradeValues(String price1, int countPrice1, String price2, int countPrice2, String offer,
            int countOffer, int level, int maxTrades, int xp, double priceMultiplier) {
    }

    private static void validateCustomReferencesSupported(Workspace workspace, Preflight preflight,
            Predicate<ModElementType<?>> typeSupported) {
        for (int i = 0; i < preflight.trades().size(); i++) {
            TradeValues trade = preflight.trades().get(i);
            validateCustomReferenceSupported(workspace, trade.price1(), "trades[" + i + "].price1", typeSupported);
            validateCustomReferenceSupported(workspace, trade.price2(), "trades[" + i + "].price2", typeSupported);
            validateCustomReferenceSupported(workspace, trade.offer(), "trades[" + i + "].offer", typeSupported);
        }
    }

    private static void validateCustomReferenceSupported(Workspace workspace, String normalized, String field,
            Predicate<ModElementType<?>> typeSupported) {
        if (normalized == null || !normalized.startsWith("CUSTOM:"))
            return;
        String reference = normalized.substring("CUSTOM:".length());
        int suffixSeparator = reference.indexOf('.');
        String elementName = suffixSeparator >= 0 ? reference.substring(0, suffixSeparator) : reference;
        ModElement element = workspace.getModElementByName(elementName);
        if (element == null || !typeSupported.test(element.getType()))
            throw new IllegalArgumentException(field + " references a custom item/block whose element type is unsupported in the active generator: "
                    + normalized);
    }

    private static Preflight preflight(Workspace workspace, CreateVillagerTradeTool.Args input,
            boolean generatorSupportsProfessions) {
        String profession = normalizeProfession(workspace, input.profession);
        boolean wandering = "WANDERING_TRADER".equals(profession);
        boolean customProfession = profession.startsWith("CUSTOM:");
        if (customProfession && !generatorSupportsProfessions)
            throw new IllegalArgumentException("profession references a custom villager profession, but the active generator does not support villager-profession elements");
        if (input.trades == null || input.trades.isEmpty())
            throw new IllegalArgumentException("trades must contain at least one entry");
        if (input.trades.size() > MAX_TRADES_PER_ELEMENT)
            throw new IllegalArgumentException("trades may contain at most " + MAX_TRADES_PER_ELEMENT + " entries");
        List<TradeValues> trades = new ArrayList<>();
        for (int i = 0; i < input.trades.size(); i++) {
            CreateVillagerTradeTool.TradeSpec spec = input.trades.get(i);
            String field = "trades[" + i + "]";
            if (spec == null)
                throw new IllegalArgumentException(field + " must not be null");
            String price1 = requiredConcreteItem(workspace, spec.price1, field + ".price1");
            String offer = requiredConcreteItem(workspace, spec.offer, field + ".offer");
            String price2 = normalizeOptionalPrice(workspace, spec.price2, field + ".price2");
            int countPrice1 = validateInt(field + ".countPrice1", spec.countPrice1, 1, 1, 99);
            int countPrice2 = validateInt(field + ".countPrice2", spec.countPrice2, 1, 1, 99);
            if (price2.isEmpty() && spec.countPrice2 != null)
                throw new IllegalArgumentException(field + ".countPrice2 is ignored when price2 is omitted; omit countPrice2 or provide price2");
            int countOffer = validateInt(field + ".countOffer", spec.countOffer, 1, 1, 99);
            int maxLevel = wandering ? 3 : 5;
            int level = validateInt(field + ".level", spec.level, 1, 1, maxLevel);
            if (wandering && spec.level != null && spec.level > 3)
                throw new IllegalArgumentException(field + ".level must be 1, 2, or 3 for wandering traders");
            if (wandering && level == 3 && isLegacyTradeFormat(workspace))
                throw new IllegalArgumentException(field + ".level must be 1 or 2 for wandering traders in the legacy generator; level 3 buying trades cannot be represented distinctly from level 2 uncommon trades in the legacy rare-trade pool");
            int maxTrades = validateInt(field + ".maxTrades", spec.maxTrades, 10, 1, 72000);
            int xp = validateInt(field + ".xp", spec.xp, 5, 1, 72000);
            double multiplier = validateMultiplier(field + ".priceMultiplier", spec.priceMultiplier);
            trades.add(new TradeValues(price1, countPrice1, price2, countPrice2, offer, countOffer, level,
                    maxTrades, xp, multiplier));
        }
        return new Preflight(profession, trades);
    }

    private static String normalizeProfession(Workspace workspace, @Nullable String input) {
        String raw = input == null || input.isBlank() ? "FARMER" : input.trim();
        String customPart = null;
        if (raw.regionMatches(true, 0, "CUSTOM:", 0, "CUSTOM:".length()))
            customPart = raw.substring("CUSTOM:".length());
        else if (raw.regionMatches(true, 0, "custom/", 0, "custom/".length()))
            customPart = raw.substring("custom/".length());
        if (customPart != null) {
            ModElement custom = findProfessionElement(workspace, customPart);
            if (custom == null)
                throw new IllegalArgumentException("profession references missing custom villager-profession element: " + raw);
            return "CUSTOM:" + custom.getName();
        }

        String key = raw;
        int colon = key.indexOf(':');
        boolean vanillaNamespace = colon < 0 || "minecraft".equalsIgnoreCase(key.substring(0, colon));
        if (vanillaNamespace) {
            if (colon >= 0)
                key = key.substring(colon + 1);
            key = key.trim().replace('-', '_').replace(' ', '_').toUpperCase(Locale.ROOT);
            Map<?, ?> mappings = workspace.getGenerator().getMappings().getMapping("villagerprofessions");
            if (mappings != null && mappings.containsKey(key)) {
                for (DataListEntry entry : DataListLoader.loadDataList("villagerprofessions")) {
                    if (key.equals(entry.getName()) && !entry.isSupportedInWorkspace(workspace))
                        throw new IllegalArgumentException("profession is unsupported in the active workspace: " + raw);
                }
                return key;
            }
        }

        for (ModElement element : workspace.getModElementsByType(ModElementType.VILLAGERPROFESSION)) {
            if (raw.equalsIgnoreCase(element.getName()) || raw.equalsIgnoreCase(element.getRegistryName())
                    || raw.equalsIgnoreCase(workspace.getWorkspaceSettings().getModID() + ":" + element.getRegistryName()))
                return "CUSTOM:" + element.getName();
        }

        if (colon >= 0 && !vanillaNamespace)
            throw new IllegalArgumentException("profession must be a vanilla profession, wandering_trader, or an existing custom villager profession: " + raw);
        throw new IllegalArgumentException("profession is unavailable in the active generator: " + raw);
    }

    private static @Nullable ModElement findProfessionElement(Workspace workspace, String reference) {
        String value = reference == null ? "" : reference.trim();
        if (value.isEmpty())
            return null;
        String modid = workspace.getWorkspaceSettings().getModID();
        if (value.regionMatches(true, 0, modid + ":", 0, modid.length() + 1))
            value = value.substring(modid.length() + 1);
        for (ModElement element : workspace.getModElementsByType(ModElementType.VILLAGERPROFESSION)) {
            if (value.equalsIgnoreCase(element.getName()) || value.equalsIgnoreCase(element.getRegistryName()))
                return element;
        }
        return null;
    }

    private static String requiredConcreteItem(Workspace workspace, @Nullable String input, String field) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException(field + " is required");
        String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, input, field);
        if (normalized.isEmpty())
            throw new IllegalArgumentException(field + " must reference a concrete item or item-form block, not air");
        validateConcreteItemReference(workspace, normalized, field, input);
        return normalized;
    }

    private static String normalizeOptionalPrice(Workspace workspace, @Nullable String input, String field) {
        String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, input, field);
        if (!normalized.isEmpty())
            validateConcreteItemReference(workspace, normalized, field, input);
        return normalized;
    }

    private static void validateConcreteItemReference(Workspace workspace, String normalized, String field, Object raw) {
        MItemBlock itemBlock = new MItemBlock(workspace, normalized);
        if (normalized.startsWith("TAG:") || itemBlock.isTag() || itemBlock.getMappedValue(0).startsWith("#")
                || itemBlock.getMappedValue(1).startsWith("#"))
            throw new IllegalArgumentException(field + " must reference a concrete item or item-form block, not a tag");
        Map<String, DataListEntry> blocksitems = DataListLoader.loadDataMap("blocksitems");
        DataListEntry entry = blocksitems == null ? null : blocksitems.get(normalized);
        Map<?, ?> generatorMappings = workspace.getGenerator().getMappings().getMapping("blocksitems");
        if ((!normalized.startsWith("CUSTOM:") && generatorMappings != null && !generatorMappings.containsKey(normalized))
                || (entry != null && !entry.isSupportedInWorkspace(workspace)))
            throw new IllegalArgumentException(field + " references an item/block unavailable in the active generator: "
                    + raw + " (" + normalized + "); choose an item mapped by this generator");
    }

    private static VillagerTrade buildVillagerTrade(Workspace workspace, ModElement modElement, Preflight preflight) {
        VillagerTrade villagerTrade = new VillagerTrade(modElement);
        villagerTrade.villagerProfession = new ProfessionEntry(workspace, preflight.profession());
        villagerTrade.trades = new ArrayList<>();
        for (TradeValues values : preflight.trades()) {
            VillagerTrade.TradeEntry entry = new VillagerTrade.TradeEntry();
            entry.price1 = new MItemBlock(workspace, values.price1());
            entry.countPrice1 = values.countPrice1();
            entry.price2 = new MItemBlock(workspace, values.price2());
            entry.countPrice2 = values.countPrice2();
            entry.offer = new MItemBlock(workspace, values.offer());
            entry.countOffer = values.countOffer();
            entry.level = values.level();
            entry.maxTrades = values.maxTrades();
            entry.xp = values.xp();
            entry.priceMultiplier = values.priceMultiplier();
            villagerTrade.trades.add(entry);
        }
        return villagerTrade;
    }

    private static boolean isLegacyTradeFormat(Workspace workspace) {
        return ModuleDescriptor.Version.parse(workspace.getGeneratorConfiguration().getGeneratorMinecraftVersion())
                .compareTo(ModuleDescriptor.Version.parse("26.3")) < 0;
    }

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, VillagerTrade villagerTrade,
            boolean legacyFormat) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, villagerTrade,
                "basic villager trade");
        if (!legacyFormat && files.isEmpty())
            throw new IllegalArgumentException("The active generator emits no output for basic villager-trade elements");
        if (!legacyFormat)
            BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), files, "basic villager trade");
        return files;
    }

    private static void validateExpectedOutputs(ModElement modElement, VillagerTrade villagerTrade,
            List<GeneratorFile> preview, boolean legacyFormat) {
        if (legacyFormat) {
            if (!preview.isEmpty())
                throw new IllegalArgumentException("The legacy generator unexpectedly emits element-specific villager-trade outputs");
            return;
        }
        if (preview.size() != villagerTrade.trades.size())
            throw new IllegalArgumentException("The active generator does not emit exactly one JSON output per villager trade");
        boolean[] seen = new boolean[villagerTrade.trades.size()];
        String professionFolder = villagerTrade.professionFolder();
        for (GeneratorFile file : preview) {
            if (file.writer() != GeneratorFile.Writer.JSON)
                throw new IllegalArgumentException("The active generator emits non-JSON villager-trade output");
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            boolean matched = false;
            for (int i = 0; i < villagerTrade.trades.size(); i++) {
                VillagerTrade.TradeEntry trade = villagerTrade.trades.get(i);
                String expectedName = modElement.getRegistryName() + "_" + i + ".json";
                if (expectedName.equals(file.getFile().getName())
                        && path.contains("/villager_trade/" + professionFolder + "/" + trade.level + "/")) {
                    if (seen[i])
                        throw new IllegalArgumentException("The active generator emits duplicate output for villager trade index " + i);
                    seen[i] = true;
                    matched = true;
                    break;
                }
            }
            if (!matched)
                throw new IllegalArgumentException("The active generator emits an unexpected basic villager-trade output: " + path);
        }
        for (int i = 0; i < seen.length; i++) {
            if (!seen[i])
                throw new IllegalArgumentException("The active generator does not emit output for villager trade index " + i);
        }
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles, Workspace workspace,
            VillagerTrade villagerTrade) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Basic villager-trade generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Basic villager-trade generated-output verification failed; generated content differs from canonical generation preview: "
                        + target.getAbsolutePath());
            int tradeIndex = tradeIndexFromOutputName(file.getFile().getName(), villagerTrade.getModElement().getRegistryName());
            if (tradeIndex < 0 || tradeIndex >= villagerTrade.trades.size())
                throw new IllegalStateException("Basic villager-trade generated-output verification failed; output index mismatch: "
                        + target.getAbsolutePath());
            JsonObject json = JsonParser.parseString(actual).getAsJsonObject();
            verifyModernTradeJson(json, workspace, villagerTrade.trades.get(tradeIndex), target.getAbsolutePath(), tradeIndex);
        }
    }

    private static int tradeIndexFromOutputName(String fileName, String registryName) {
        String prefix = registryName + "_";
        if (!fileName.startsWith(prefix) || !fileName.endsWith(".json"))
            return -1;
        try {
            return Integer.parseInt(fileName.substring(prefix.length(), fileName.length() - 5));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static void verifyModernTradeJson(JsonObject json, Workspace workspace, VillagerTrade.TradeEntry trade,
            String path, int index) {
        verifyItemObject(json.getAsJsonObject("wants"), workspace, trade.price1, trade.countPrice1,
                "trades[" + index + "].wants", path);
        if (trade.price2 == null || trade.price2.isEmpty()) {
            if (json.has("additional_wants"))
                throw new IllegalStateException("Basic villager-trade generated-output verification failed; unexpected secondary price at trades[" + index + "]: " + path);
        } else {
            verifyItemObject(json.getAsJsonObject("additional_wants"), workspace, trade.price2, trade.countPrice2,
                    "trades[" + index + "].additional_wants", path);
        }
        verifyItemObject(json.getAsJsonObject("gives"), workspace, trade.offer, trade.countOffer,
                "trades[" + index + "].gives", path);
        if (!json.has("max_uses") || json.get("max_uses").getAsInt() != trade.maxTrades)
            throw new IllegalStateException("Basic villager-trade generated-output verification failed; max_uses mismatch at trades[" + index + "]: " + path);
        if (!json.has("xp") || json.get("xp").getAsInt() != trade.xp)
            throw new IllegalStateException("Basic villager-trade generated-output verification failed; xp mismatch at trades[" + index + "]: " + path);
        if (!json.has("reputation_discount")
                || Math.abs(json.get("reputation_discount").getAsDouble() - trade.priceMultiplier) > 0.000001)
            throw new IllegalStateException("Basic villager-trade generated-output verification failed; reputation_discount mismatch at trades[" + index + "]: " + path);
    }

    private static void verifyItemObject(@Nullable JsonObject object, Workspace workspace, MItemBlock expected,
            int count, String location, String path) {
        if (object == null)
            throw new IllegalStateException("Basic villager-trade generated-output verification failed; missing item object at "
                    + location + ": " + path);
        if (!object.has("id") || !expectedItemId(workspace, expected).equals(object.get("id").getAsString()))
            throw new IllegalStateException("Basic villager-trade generated-output verification failed; item mismatch at "
                    + location + ": " + path);
        if (count == 1) {
            if (object.has("count"))
                throw new IllegalStateException("Basic villager-trade generated-output verification failed; unexpected explicit count at "
                        + location + ": " + path);
        } else if (!object.has("count") || object.get("count").getAsInt() != count) {
            throw new IllegalStateException("Basic villager-trade generated-output verification failed; count mismatch at "
                    + location + ": " + path);
        }
    }

    private static String expectedItemId(Workspace workspace, MItemBlock item) {
        String unmapped = item.getUnmappedValue();
        if (unmapped.startsWith("CUSTOM:")) {
            String reference = unmapped.substring("CUSTOM:".length());
            String elementPart = reference;
            String extension = null;
            int suffixSeparator = reference.indexOf('.');
            if (suffixSeparator >= 0) {
                elementPart = reference.substring(0, suffixSeparator);
                extension = reference.substring(suffixSeparator + 1);
            }
            ModElement element = workspace.getModElementByName(elementPart);
            if (element == null)
                return "minecraft:air";
            String registryName = element.getRegistryName();
            if (extension != null && !extension.isEmpty()) {
                if ("body".equals(extension))
                    extension = "chestplate";
                else if ("legs".equals(extension))
                    extension = "leggings";
                if ("wall".equals(extension)) {
                    if (registryName.endsWith("hanging_sign"))
                        registryName = registryName.substring(0, registryName.length() - "hanging_sign".length()) + "wall_hanging_sign";
                    else if (registryName.endsWith("sign"))
                        registryName = registryName.substring(0, registryName.length() - "sign".length()) + "wall_sign";
                    else
                        registryName = "wall_" + registryName;
                } else {
                    registryName += "_" + extension;
                }
            }
            return workspace.getWorkspaceSettings().getModID() + ":" + registryName;
        }
        String mapped = item.getMappedValue(1);
        return mapped.contains(":") ? mapped : "minecraft:" + mapped;
    }

    private record ManagedTradeTag(TagElement tagElement, File file, List<String> createdValues) {
    }

    private static File generatedDataRoot(Workspace workspace, File generatedFile) {
        try {
            java.nio.file.Path workspaceRoot = workspace.getFolderManager().getWorkspaceFolder().toPath()
                    .toAbsolutePath().normalize();
            java.nio.file.Path outputPath = generatedFile.toPath().toAbsolutePath().normalize();
            if (outputPath.startsWith(workspaceRoot)) {
                java.nio.file.Path relative = workspaceRoot.relativize(outputPath);
                for (int i = 0; i < relative.getNameCount(); i++) {
                    if ("data".equals(relative.getName(i).toString()))
                        return workspaceRoot.resolve(relative.subpath(0, i + 1)).toFile();
                }
            }
        } catch (Exception ignored) {
        }
        String path = generatedFile.getPath().replace(File.separatorChar, '/');
        int dataIndex = path.lastIndexOf("/data/");
        if (dataIndex < 0)
            throw new IllegalStateException("Basic villager-trade generated-output verification failed; could not locate generated data root");
        return new File(path.substring(0, dataIndex) + "/data");
    }

    private static List<ManagedTradeTag> managedTradeTags(Workspace workspace, List<GeneratorFile> previewFiles,
            VillagerTrade villagerTrade) {
        if (previewFiles.isEmpty())
            throw new IllegalStateException("Basic villager-trade generated-output verification failed; no trade outputs available for tag verification");
        File dataRoot = generatedDataRoot(workspace, previewFiles.get(0).getFile());
        String modid = workspace.getWorkspaceSettings().getModID();
        String profession = villagerTrade.villagerProfession.getMappedValue();
        String professionNamespace = "minecraft";
        String professionPath = profession;
        int namespaceSeparator = profession.indexOf(':');
        if (namespaceSeparator >= 0) {
            professionNamespace = profession.substring(0, namespaceSeparator);
            professionPath = profession.substring(namespaceSeparator + 1);
        }
        Map<File, List<String>> createdValuesByFile = new LinkedHashMap<>();
        Map<File, TagElement> tagElementByFile = new LinkedHashMap<>();
        for (int i = 0; i < villagerTrade.trades.size(); i++) {
            VillagerTrade.TradeEntry trade = villagerTrade.trades.get(i);
            String resourcePath;
            String tagPath;
            if (villagerTrade.isWanderingTrader()) {
                String category = switch (trade.level) {
                case 1 -> "common";
                case 2 -> "uncommon";
                case 3 -> "buying";
                default -> throw new IllegalStateException("Unsupported wandering-trader level in generated output: " + trade.level);
                };
                resourcePath = "minecraft:wandering_trader/" + category;
                tagPath = "minecraft/tags/villager_trade/wandering_trader/" + category + ".json";
            } else {
                resourcePath = professionNamespace + ":" + professionPath + "/level_" + trade.level;
                tagPath = professionNamespace + "/tags/villager_trade/" + professionPath + "/level_" + trade.level + ".json";
            }
            File tagFile = new File(dataRoot, tagPath);
            tagElementByFile.putIfAbsent(tagFile, TagElement.fromString("VILLAGER_TRADES:" + resourcePath));
            createdValuesByFile.computeIfAbsent(tagFile, key -> new ArrayList<>())
                    .add(modid + ":" + villagerTrade.professionFolder() + "/" + trade.level + "/"
                            + villagerTrade.getModElement().getRegistryName() + "_" + i);
        }
        List<ManagedTradeTag> result = new ArrayList<>();
        for (Map.Entry<File, List<String>> entry : createdValuesByFile.entrySet())
            result.add(new ManagedTradeTag(tagElementByFile.get(entry.getKey()), entry.getKey(), entry.getValue()));
        return result;
    }

    private static String generatedValueForTagEntry(Workspace workspace, TagElement tagElement, TagElement.Entry entry) {
        String tagName = tagElement.getName();
        int separator = tagName.indexOf('/');
        String professionFolder = separator >= 0 ? tagName.substring(0, separator) : tagName;
        String suffix = separator >= 0 ? tagName.substring(separator + 1) : tagName;
        String tradeFolder = switch (suffix) {
        case "common" -> "1";
        case "uncommon" -> "2";
        case "buying" -> "3";
        default -> suffix.isEmpty() ? suffix : suffix.substring(suffix.length() - 1);
        };
        return workspace.getWorkspaceSettings().getModID() + ":" + professionFolder + "/" + tradeFolder + "/" + entry.name();
    }

    private static void validateManagedTradeTagFiles(Workspace workspace, List<GeneratorFile> previewFiles,
            VillagerTrade villagerTrade) throws IOException {
        for (ManagedTradeTag managedTag : managedTradeTags(workspace, previewFiles, villagerTrade)) {
            File tagFile = managedTag.file();
            if (!tagFile.isFile())
                continue;
            JsonObject tag;
            try {
                tag = JsonParser.parseString(Files.readString(tagFile.toPath())).getAsJsonObject();
            } catch (Exception e) {
                throw new IllegalArgumentException("basic villager trade generated-output collision: existing villager-trade tag is not valid JSON: "
                        + tagFile.getAbsolutePath());
            }
            boolean canonicalShape = tag.has("replace") && tag.get("replace").isJsonPrimitive()
                    && tag.get("replace").getAsJsonPrimitive().isBoolean() && !tag.get("replace").getAsBoolean()
                    && tag.has("values") && tag.get("values").isJsonArray() && tag.size() == 2;
            if (!canonicalShape)
                throw new IllegalArgumentException("basic villager-trade generated-output collision: existing villager-trade tag has external content or replace semantics that canonical regeneration would overwrite: "
                        + tagFile.getAbsolutePath());
            List<TagElement.Entry> workspaceEntries = workspace.getTagElements().get(managedTag.tagElement());
            List<String> representableValues = new ArrayList<>();
            if (workspaceEntries != null) {
                for (TagElement.Entry entry : workspaceEntries)
                    representableValues.add(generatedValueForTagEntry(workspace, managedTag.tagElement(), entry));
            }
            for (JsonElement value : tag.getAsJsonArray("values")) {
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
                    throw new IllegalArgumentException("basic villager-trade generated-output collision: existing villager-trade tag contains non-string external content that canonical regeneration would overwrite: "
                            + tagFile.getAbsolutePath());
                String existingValue = value.getAsString();
                if (!representableValues.contains(existingValue))
                    throw new IllegalArgumentException("basic villager-trade generated-output collision: existing villager-trade tag entry is not represented in workspace tag metadata and canonical regeneration would overwrite it: "
                            + existingValue + " in " + tagFile.getAbsolutePath());
            }
        }
    }

    private static void verifyManagedTradeTags(Workspace workspace, List<GeneratorFile> previewFiles,
            VillagerTrade villagerTrade) throws IOException {
        for (ManagedTradeTag expectation : managedTradeTags(workspace, previewFiles, villagerTrade)) {
            File tagFile = expectation.file();
            if (!tagFile.isFile())
                throw new IllegalStateException("Basic villager-trade generated-output verification failed; missing villager-trade tag: "
                        + tagFile.getAbsolutePath());
            JsonObject tag;
            try {
                tag = JsonParser.parseString(Files.readString(tagFile.toPath())).getAsJsonObject();
            } catch (Exception e) {
                throw new IllegalStateException("Basic villager-trade generated-output verification failed; invalid villager-trade tag JSON: "
                        + tagFile.getAbsolutePath(), e);
            }
            if (!tag.has("replace") || tag.get("replace").getAsBoolean())
                throw new IllegalStateException("Basic villager-trade generated-output verification failed; villager-trade tag does not merge non-destructively: "
                        + tagFile.getAbsolutePath());
            if (!tag.has("values") || !tag.get("values").isJsonArray())
                throw new IllegalStateException("Basic villager-trade generated-output verification failed; villager-trade tag values are missing: "
                        + tagFile.getAbsolutePath());
            List<String> actualValues = new ArrayList<>();
            for (JsonElement value : tag.getAsJsonArray("values")) {
                if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString())
                    actualValues.add(value.getAsString());
            }
            for (String expectedValue : expectation.createdValues()) {
                if (!actualValues.contains(expectedValue))
                    throw new IllegalStateException("Basic villager-trade generated-output verification failed; villager-trade tag "
                            + tagFile.getAbsolutePath() + " does not reference " + expectedValue);
            }
        }
    }

    private record LegacyTradeInitSnapshot(@Nullable File file, int listingCount) {
        static LegacyTradeInitSnapshot capture(Workspace workspace) throws IOException {
            File file = findTradeInitFile(workspace);
            return new LegacyTradeInitSnapshot(file, file == null ? 0 : countOccurrences(Files.readString(file.toPath()), "new BasicItemListing"));
        }
    }

    private static void verifyLegacyGeneratedOutput(Workspace workspace, VillagerTrade villagerTrade,
            LegacyTradeInitSnapshot before) throws IOException {
        File file = findTradeInitFile(workspace);
        if (file == null || !file.isFile())
            throw new IllegalStateException("Basic villager-trade generated-output verification failed; missing legacy trade registration Java output");
        String content = Files.readString(file.toPath());
        int expectedAdditional = villagerTrade.trades.size();
        int actualAdditional = countOccurrences(content, "new BasicItemListing") - before.listingCount();
        if (actualAdditional != expectedAdditional)
            throw new IllegalStateException("Basic villager-trade generated-output verification failed; expected "
                    + expectedAdditional + " new BasicItemListing registrations but found " + actualAdditional);
        if (villagerTrade.isWanderingTrader()) {
            if (!content.contains("registerWanderingTrades"))
                throw new IllegalStateException("Basic villager-trade generated-output verification failed; missing wandering-trader registration");
        } else {
            String professionMapping = villagerTrade.villagerProfession.toString();
            if (!content.contains("event.getType() == " + professionMapping))
                throw new IllegalStateException("Basic villager-trade generated-output verification failed; missing profession registration for "
                        + professionMapping);
        }
    }

    private static @Nullable File findTradeInitFile(Workspace workspace) throws IOException {
        File sourceRoot = new File(workspace.getFolderManager().getWorkspaceFolder(), "src/main/java");
        if (!sourceRoot.isDirectory())
            return null;
        String expectedName = workspace.getWorkspaceSettings().getJavaModName() + "Trades.java";
        try (var stream = Files.walk(sourceRoot.toPath())) {
            return stream.filter(path -> path.getFileName() != null && expectedName.equals(path.getFileName().toString()))
                    .findFirst().map(java.nio.file.Path::toFile).orElse(null);
        }
    }

    private static int countOccurrences(String content, String token) {
        int count = 0;
        int index = 0;
        while ((index = content.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }

    private static List<Map<String, Object>> tradeSummaries(VillagerTrade villagerTrade) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (VillagerTrade.TradeEntry trade : villagerTrade.trades) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("price1", trade.price1.getUnmappedValue());
            item.put("countPrice1", trade.countPrice1);
            item.put("price2", trade.price2 == null ? "" : trade.price2.getUnmappedValue());
            item.put("countPrice2", trade.countPrice2);
            item.put("offer", trade.offer.getUnmappedValue());
            item.put("countOffer", trade.countOffer);
            item.put("level", trade.level);
            item.put("maxTrades", trade.maxTrades);
            item.put("xp", trade.xp);
            item.put("priceMultiplier", trade.priceMultiplier);
            result.add(item);
        }
        return result;
    }

    private static List<String> workspaceRelativePaths(Workspace workspace, List<GeneratorFile> files) {
        List<String> result = new ArrayList<>();
        for (GeneratorFile file : files) {
            try {
                result.add(workspace.getFolderManager().getWorkspaceFolder().toPath()
                        .relativize(file.getFile().toPath()).toString());
            } catch (Exception e) {
                result.add(file.getFile().getAbsolutePath());
            }
        }
        return result;
    }

    private static int validateInt(String field, @Nullable Integer input, int defaultValue, int min, int max) {
        int value = input == null ? defaultValue : input;
        if (value < min || value > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return value;
    }

    private static double validateMultiplier(String field, @Nullable Double input) {
        double value = input == null ? 0.05 : input;
        if (Double.isNaN(value) || Double.isInfinite(value) || value < 0 || value > 1)
            throw new IllegalArgumentException(field + " must be between 0 and 1");
        return value;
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
}
