package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.types.VillagerTrade;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.java.JavaConventions;
import net.mcreator.util.StringUtils;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.TagElement;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Atomic composition of a custom currency item, villager profession, and trade table.
 */
final class BridgeVillagerEconomy {

    private static final int MAX_TRADES = 64;
    private static final Set<String> RARITIES = Set.of("COMMON", "UNCOMMON", "RARE", "EPIC");
    private static final Pattern HEX_COLOR = Pattern.compile("#?[0-9a-fA-F]{6}");

    private BridgeVillagerEconomy() {
    }

    static Map<String, Object> createVillagerEconomy(MCreator mcreator, CreateVillagerEconomyTool.Args input)
            throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        requireCovered(mcreator, ModElementType.ITEM, "item");
        requireCovered(mcreator, ModElementType.VILLAGERPROFESSION, "villager-profession");
        requireCovered(mcreator, ModElementType.VILLAGERTRADE, "villager-trade");

        Names names = Names.resolve(mcreator, input);
        validateCurrencyInputs(workspace, input);
        validateProfessionInputs(input);
        int currencyStackSize = validateInt("currencyStackSize", input.currencyStackSize, 64, 1, 99);
        List<TradeValues> trades = preflightTrades(mcreator, input.trades, names.currencyItemName(), currencyStackSize);

        CreateItemTool.Args itemArgs = new CreateItemTool.Args();
        itemArgs.elementName = names.currencyItemName();
        itemArgs.texture = input.currencyTexture;
        itemArgs.displayName = input.currencyDisplayName;
        itemArgs.modelType = "Normal";
        itemArgs.creativeTab = "MATERIALS";
        itemArgs.rarity = normalizedChoice("currencyRarity", input.currencyRarity, "UNCOMMON", RARITIES);
        itemArgs.stackSize = currencyStackSize;
        BridgeItem.validateInput(mcreator, itemArgs);

        CreateVillagerProfessionTool.Args professionArgs = new CreateVillagerProfessionTool.Args();
        professionArgs.elementName = names.professionName();
        professionArgs.displayName = input.professionDisplayName;
        professionArgs.pointOfInterest = input.pointOfInterest;
        professionArgs.actionSound = input.actionSound;
        professionArgs.hat = input.hat;
        professionArgs.color = input.professionColor;
        BridgeVillagerProfession.validateInput(workspace, professionArgs, names.professionName());

        List<ManagedFile> professionResourceArtifacts = snapshotProfessionResourceArtifacts(workspace, names.professionName());
        TagSnapshot tagSnapshot = TagSnapshot.capture(workspace);
        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> itemResult;
        Map<String, Object> professionResult;
        Map<String, Object> tradeResult;
        try {
            itemResult = BridgeItem.createItem(mcreator, itemArgs, createdElements);
            professionResult = BridgeVillagerProfession.createVillagerProfession(mcreator, professionArgs,
                    createdElements);

            CreateVillagerTradeTool.Args tradeArgs = new CreateVillagerTradeTool.Args();
            tradeArgs.elementName = names.tradeElementName();
            tradeArgs.profession = "CUSTOM:" + names.professionName();
            tradeArgs.trades = new ArrayList<>();
            for (TradeValues values : trades) {
                CreateVillagerTradeTool.TradeSpec spec = new CreateVillagerTradeTool.TradeSpec();
                spec.price1 = values.price1();
                spec.countPrice1 = values.countPrice1();
                spec.price2 = values.price2().isEmpty() ? null : values.price2();
                spec.countPrice2 = values.price2().isEmpty() ? null : values.countPrice2();
                spec.offer = values.offer();
                spec.countOffer = values.countOffer();
                spec.level = values.level();
                spec.maxTrades = values.maxTrades();
                spec.xp = values.xp();
                spec.priceMultiplier = values.priceMultiplier();
                tradeArgs.trades.add(spec);
            }
            tradeResult = BridgeVillagerTrade.createVillagerTrade(mcreator, tradeArgs, createdElements);

            int currencyReferences = verifyComposition(workspace, names, trades);
            String modid = workspace.getWorkspaceSettings().getModID();
            ModElement currencyElement = workspace.getModElementByName(names.currencyItemName());
            ModElement professionElement = workspace.getModElementByName(names.professionName());
            ModElement tradeElement = workspace.getModElementByName(names.tradeElementName());
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("created", true);
            result.put("atomicRollback", true);
            result.put("economyName", names.economyName());
            result.put("currencyItemName", names.currencyItemName());
            result.put("currencyItemRegistryName", currencyElement == null ? null : currencyElement.getRegistryName());
            result.put("currencyItemId", modid + ":" + (currencyElement == null ? "missing" : currencyElement.getRegistryName()));
            result.put("currencyGiveCommand", currencyElement == null ? null
                    : "give @p " + modid + ":" + currencyElement.getRegistryName());
            result.put("professionName", names.professionName());
            result.put("professionRegistryName", professionElement == null ? null : professionElement.getRegistryName());
            result.put("profession", modid + ":" + (professionElement == null ? "missing" : professionElement.getRegistryName()));
            result.put("tradeElementName", names.tradeElementName());
            result.put("tradeElementRegistryName", tradeElement == null ? null : tradeElement.getRegistryName());
            result.put("tradeCount", trades.size());
            result.put("currencyReferenceCount", currencyReferences);
            result.put("compositionVerified", true);
            result.put("currencyItem", itemResult);
            result.put("professionElement", professionResult);
            result.put("tradeElement", tradeResult);
            return result;
        } catch (Exception e) {
            BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            try {
                tagSnapshot.restore(workspace);
                for (ManagedFile file : professionResourceArtifacts)
                    file.restore();
            } catch (Exception rollbackFailure) {
                e.addSuppressed(rollbackFailure);
            }
            throw new IllegalStateException("Villager economy creation failed; composed rollback completed: "
                    + e.getMessage(), e);
        }
    }

    private record Names(String economyName, String currencyItemName, String professionName, String tradeElementName) {
        static Names resolve(MCreator mcreator, CreateVillagerEconomyTool.Args input) {
            if (input.economyName == null || input.economyName.isBlank())
                throw new IllegalArgumentException("economyName must not be empty");
            String economyName = normalizeEconomyBaseName(input.economyName);
            String currencyItemName = uniqueElement(mcreator,
                    input.currencyItemName == null || input.currencyItemName.isBlank()
                            ? economyName + "Currency" : input.currencyItemName,
                    ModElementType.ITEM, "currencyItemName");
            String professionName = uniqueElement(mcreator,
                    input.professionName == null || input.professionName.isBlank()
                            ? economyName + "Profession" : input.professionName,
                    ModElementType.VILLAGERPROFESSION, "professionName");
            String tradeElementName = uniqueElement(mcreator,
                    input.tradeElementName == null || input.tradeElementName.isBlank()
                            ? economyName + "Trades" : input.tradeElementName,
                    ModElementType.VILLAGERTRADE, "tradeElementName");
            Set<String> distinct = new java.util.HashSet<>();
            for (String value : List.of(currencyItemName, professionName, tradeElementName)) {
                if (!distinct.add(value.toLowerCase(Locale.ROOT)))
                    throw new IllegalArgumentException("Economy element names must be distinct; duplicate: " + value);
            }
            return new Names(economyName, currencyItemName, professionName, tradeElementName);
        }

        private static String uniqueElement(MCreator mcreator, String value, ModElementType<?> type, String field) {
            if (value == null || value.isBlank())
                throw new IllegalArgumentException(field + " must not be empty");
            String name = BridgeElementCreation.prepareNewElement(mcreator, value.trim(), type);
            if (mcreator.getWorkspace().getModElementByName(name) != null)
                throw new IllegalArgumentException(field + " resolves to an existing mod element: " + name);
            return name;
        }
    }


    private static String normalizeEconomyBaseName(String input) {
        String canonical = JavaConventions.convertToValidClassName(input.trim());
        if (canonical == null || canonical.isEmpty())
            throw new IllegalArgumentException("Invalid mod element name");
        if (!JavaConventions.isValidJavaIdentifier(canonical))
            throw new IllegalArgumentException("Invalid mod element name: not a valid Java identifier");
        if (JavaConventions.isStringReservedJavaWord(canonical))
            throw new IllegalArgumentException("Invalid mod element name: contains reserved Java keyword");
        if (net.mcreator.ui.validation.validators.JavaMemberNameValidator.VANILLA_NAMES.contains(canonical))
            throw new IllegalArgumentException(
                    "Invalid mod element name: do not use vanilla names, this can cause build problems");
        if (JavaConventions.containsInvalidJavaNameCharacters(canonical))
            throw new IllegalArgumentException("Invalid mod element name: contains characters that are not allowed");
        if (!StringUtils.isUppercaseLetter(canonical.charAt(0)))
            throw new IllegalArgumentException(
                    "Invalid mod element name: must start with an uppercase letter (CamelCase)");
        return canonical;
    }

    private record TradeValues(String price1, int countPrice1, String price2, int countPrice2, String offer,
            int countOffer, int level, int maxTrades, int xp, double priceMultiplier, boolean usesCurrency) {
    }

    private record TagSnapshot(Map<TagElement, List<TagElement.Entry>> tagElements) {
        static TagSnapshot capture(Workspace workspace) {
            Map<TagElement, List<TagElement.Entry>> tags = new LinkedHashMap<>();
            for (Map.Entry<TagElement, ArrayList<TagElement.Entry>> entry : workspace.getTagElements().entrySet())
                tags.put(entry.getKey(), new ArrayList<>(entry.getValue()));
            return new TagSnapshot(tags);
        }

        void restore(Workspace workspace) {
            workspace.getTagElements().clear();
            for (Map.Entry<TagElement, List<TagElement.Entry>> entry : tagElements.entrySet())
                workspace.getTagElements().put(entry.getKey(), new ArrayList<>(entry.getValue()));
            workspace.markDirty();
        }
    }

    private record ManagedFile(File file, boolean existed, byte[] contents) {
        static ManagedFile capture(File file) throws IOException {
            return new ManagedFile(file, file.isFile(), file.isFile() ? Files.readAllBytes(file.toPath()) : new byte[0]);
        }

        void restore() throws IOException {
            if (!existed) {
                Files.deleteIfExists(file.toPath());
                return;
            }
            if (file.getParentFile() != null)
                file.getParentFile().mkdirs();
            Files.write(file.toPath(), contents);
        }
    }

    private static void requireCovered(MCreator mcreator, ModElementType<?> type, String label) {
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(type))
            throw new IllegalArgumentException("The active generator does not support " + label + " elements");
    }

    private static void validateCurrencyInputs(Workspace workspace, CreateVillagerEconomyTool.Args input) {
        if (input.currencyTexture == null || input.currencyTexture.isBlank())
            throw new IllegalArgumentException("currencyTexture is required and must name an existing workspace item texture without .png");
        String value = input.currencyTexture.trim();
        if (value.endsWith(".png"))
            value = value.substring(0, value.length() - 4);
        if (value.isEmpty() || value.contains("/") || value.contains("\\") || value.contains(":"))
            throw new IllegalArgumentException("currencyTexture must be a simple workspace texture name without .png: "
                    + input.currencyTexture);
        try {
            if (!new TextureHolder(workspace, value).toFile(TextureType.ITEM).isFile())
                throw new IllegalArgumentException("currencyTexture does not exist in the workspace item textures: "
                        + input.currencyTexture);
        } catch (IOException e) {
            throw new IllegalArgumentException("currencyTexture could not be resolved: " + input.currencyTexture, e);
        }
        normalizedChoice("currencyRarity", input.currencyRarity, "UNCOMMON", RARITIES);
        validateInt("currencyStackSize", input.currencyStackSize, 64, 1, 99);
    }

    private static void validateProfessionInputs(CreateVillagerEconomyTool.Args input) {
        if (input.professionColor != null && !input.professionColor.isBlank()
                && !HEX_COLOR.matcher(input.professionColor.trim()).matches())
            throw new IllegalArgumentException("professionColor must be a hex RGB color #RRGGBB");
        if (input.hat != null && !input.hat.isBlank()) {
            String hat = input.hat.trim().toUpperCase(Locale.ROOT);
            if (!Set.of("NONE", "PARTIAL", "FULL").contains(hat))
                throw new IllegalArgumentException("hat must be None, Partial, or Full");
        }
        if (input.pointOfInterest != null && !input.pointOfInterest.isBlank()
                && input.pointOfInterest.trim().startsWith("TAG:"))
            throw new IllegalArgumentException("pointOfInterest must be a concrete workstation block, not a tag");
    }

    private static List<TradeValues> preflightTrades(MCreator mcreator,
            @Nullable List<CreateVillagerTradeTool.TradeSpec> specs, String currencyItemName, int currencyStackSize) {
        Workspace workspace = mcreator.getWorkspace();
        if (specs == null || specs.isEmpty())
            throw new IllegalArgumentException("trades must contain at least one entry");
        if (specs.size() > MAX_TRADES)
            throw new IllegalArgumentException("trades may contain at most " + MAX_TRADES + " entries");
        List<TradeValues> result = new ArrayList<>();
        boolean anyCurrency = false;
        for (int i = 0; i < specs.size(); i++) {
            CreateVillagerTradeTool.TradeSpec spec = specs.get(i);
            String field = "trades[" + i + "]";
            if (spec == null)
                throw new IllegalArgumentException(field + " must not be null");
            Reference price1 = itemReference(mcreator, spec.price1, currencyItemName, field + ".price1", true);
            Reference offer = itemReference(mcreator, spec.offer, currencyItemName, field + ".offer", true);
            Reference price2 = itemReference(mcreator, spec.price2, currencyItemName, field + ".price2", false);
            int countPrice1 = validateInt(field + ".countPrice1", spec.countPrice1, 1, 1, 99);
            int countPrice2 = validateInt(field + ".countPrice2", spec.countPrice2, 1, 1, 99);
            if (price2.value().isEmpty() && spec.countPrice2 != null)
                throw new IllegalArgumentException(field + ".countPrice2 is ignored when price2 is omitted; omit countPrice2 or provide price2");
            int countOffer = validateInt(field + ".countOffer", spec.countOffer, 1, 1, 99);
            int level = validateInt(field + ".level", spec.level, 1, 1, 5);
            int maxTrades = validateInt(field + ".maxTrades", spec.maxTrades, 10, 1, 72000);
            int xp = validateInt(field + ".xp", spec.xp, 5, 1, 72000);
            double multiplier = spec.priceMultiplier == null ? 0.05 : spec.priceMultiplier;
            if (!Double.isFinite(multiplier) || multiplier < 0 || multiplier > 1)
                throw new IllegalArgumentException(field + ".priceMultiplier must be between 0 and 1");
            if ((price1.currency() && countPrice1 > currencyStackSize)
                    || (price2.currency() && countPrice2 > currencyStackSize))
                throw new IllegalArgumentException(field + " currency price count may not exceed currencyStackSize "
                        + currencyStackSize);
            boolean usesCurrency = price1.currency() || price2.currency() || offer.currency();
            anyCurrency |= usesCurrency;
            result.add(new TradeValues(price1.value(), countPrice1, price2.value(), countPrice2, offer.value(),
                    countOffer, level, maxTrades, xp, multiplier, usesCurrency));
        }
        if (!anyCurrency)
            throw new IllegalArgumentException("At least one trade price or offer must use the reserved currency alias");
        return result;
    }

    private record Reference(String value, boolean currency) {
    }

    private static Reference itemReference(MCreator mcreator, @Nullable String raw, String currencyItemName,
            String field, boolean required) {
        if (raw == null || raw.isBlank()) {
            if (required)
                throw new IllegalArgumentException(field + " is required");
            return new Reference("", false);
        }
        String trimmed = raw.trim();
        if ("currency".equalsIgnoreCase(trimmed) || "{currency}".equalsIgnoreCase(trimmed)
                || "$currency".equalsIgnoreCase(trimmed))
            return new Reference("CUSTOM:" + currencyItemName, true);
        Workspace workspace = mcreator.getWorkspace();
        String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, trimmed, field);
        if (normalized.isEmpty()) {
            if (required)
                throw new IllegalArgumentException(field + " must reference a concrete item or item-form block, not air");
            return new Reference("", false);
        }
        MItemBlock itemBlock = new MItemBlock(workspace, normalized);
        if (normalized.startsWith("TAG:") || itemBlock.isTag() || itemBlock.getMappedValue(0).startsWith("#")
                || itemBlock.getMappedValue(1).startsWith("#"))
            throw new IllegalArgumentException(field + " must reference a concrete item or item-form block, not a tag");
        if (normalized.startsWith("CUSTOM:")) {
            String reference = normalized.substring("CUSTOM:".length());
            int suffixSeparator = reference.indexOf('.');
            String elementName = suffixSeparator >= 0 ? reference.substring(0, suffixSeparator) : reference;
            ModElement element = workspace.getModElementByName(elementName);
            if (element == null)
                throw new IllegalArgumentException(field + " references missing custom item/block element: " + normalized);
            if (!mcreator.getGeneratorStats().isModElementTypeCovered(element.getType()))
                throw new IllegalArgumentException(field + " references a custom item/block whose element type is unsupported in the active generator: "
                        + normalized);
            return new Reference(normalized, false);
        }
        Map<String, DataListEntry> blocksitems = DataListLoader.loadDataMap("blocksitems");
        DataListEntry entry = blocksitems == null ? null : blocksitems.get(normalized);
        Map<?, ?> generatorMappings = workspace.getGenerator().getMappings().getMapping("blocksitems");
        if ((generatorMappings != null && !generatorMappings.containsKey(normalized))
                || (entry != null && !entry.isSupportedInWorkspace(workspace)))
            throw new IllegalArgumentException(field + " references an item/block unavailable in the active generator: "
                    + raw + " (" + normalized + "); choose an item mapped by this generator");
        return new Reference(normalized, false);
    }

    private static List<ManagedFile> snapshotProfessionResourceArtifacts(Workspace workspace, String professionName)
            throws IOException {
        ModElement probeElement = new ModElement(workspace, professionName, ModElementType.VILLAGERPROFESSION);
        String registryName = probeElement.getRegistryName();
        String modid = workspace.getWorkspaceSettings().getModID();
        List<File> files = new ArrayList<>();
        files.add(workspace.getFolderManager().getTextureFile(registryName + "_profession", TextureType.ENTITY));
        files.add(workspace.getFolderManager().getTextureFile(registryName + "_zombified_profession", TextureType.ENTITY));
        File other = workspace.getFolderManager().getTexturesFolder(TextureType.OTHER);
        files.add(new File(other, "entity/villager/profession/" + registryName + ".png"));
        files.add(new File(other, "entity/villager/profession/" + registryName + ".png.mcmeta"));
        files.add(new File(other, "entity/zombie_villager/profession/" + registryName + ".png"));
        File resources = new File(workspace.getFolderManager().getWorkspaceFolder(), "src/main/resources");
        for (int level = 1; level <= 5; level++) {
            files.add(new File(resources, "data/" + modid + "/trade_set/" + registryName + "/level_" + level + ".json"));
            files.add(new File(resources, "data/" + modid + "/tags/villager_trade/" + registryName + "/level_" + level + ".json"));
        }
        List<ManagedFile> result = new ArrayList<>();
        for (File file : files)
            result.add(ManagedFile.capture(file));
        return result;
    }

    private static int verifyComposition(Workspace workspace, Names names, List<TradeValues> expectedTrades) {
        ModElement currencyElement = workspace.getModElementByName(names.currencyItemName());
        ModElement professionElement = workspace.getModElementByName(names.professionName());
        ModElement tradeElement = workspace.getModElementByName(names.tradeElementName());
        if (currencyElement == null || currencyElement.getType() != ModElementType.ITEM)
            throw new IllegalStateException("Villager-economy composition verification failed; missing currency item element");
        if (professionElement == null || professionElement.getType() != ModElementType.VILLAGERPROFESSION)
            throw new IllegalStateException("Villager-economy composition verification failed; missing villager-profession element");
        if (tradeElement == null || tradeElement.getType() != ModElementType.VILLAGERTRADE)
            throw new IllegalStateException("Villager-economy composition verification failed; missing villager-trade element");
        if (!(tradeElement.getGeneratableElement() instanceof VillagerTrade villagerTrade))
            throw new IllegalStateException("Villager-economy composition verification failed; trade element did not deserialize canonically");
        String expectedProfession = "CUSTOM:" + names.professionName();
        if (!expectedProfession.equalsIgnoreCase(villagerTrade.villagerProfession.getUnmappedValue()))
            throw new IllegalStateException("Villager-economy composition verification failed; trade profession is "
                    + villagerTrade.villagerProfession.getUnmappedValue() + " instead of " + expectedProfession);
        if (villagerTrade.trades.size() != expectedTrades.size())
            throw new IllegalStateException("Villager-economy composition verification failed; expected "
                    + expectedTrades.size() + " trades but found " + villagerTrade.trades.size());
        String currencyReference = "CUSTOM:" + names.currencyItemName();
        int currencyReferences = 0;
        for (int i = 0; i < expectedTrades.size(); i++) {
            VillagerTrade.TradeEntry actual = villagerTrade.trades.get(i);
            TradeValues expected = expectedTrades.get(i);
            if (!expected.price1().equalsIgnoreCase(actual.price1.getUnmappedValue())
                    || !expected.price2().equalsIgnoreCase(actual.price2.getUnmappedValue())
                    || !expected.offer().equalsIgnoreCase(actual.offer.getUnmappedValue())
                    || expected.countPrice1() != actual.countPrice1 || expected.countPrice2() != actual.countPrice2
                    || expected.countOffer() != actual.countOffer || expected.level() != actual.level
                    || expected.maxTrades() != actual.maxTrades || expected.xp() != actual.xp
                    || Double.compare(expected.priceMultiplier(), actual.priceMultiplier) != 0)
                throw new IllegalStateException("Villager-economy composition verification failed; canonical trade "
                        + i + " does not match the requested economy wiring");
            if (currencyReference.equalsIgnoreCase(actual.price1.getUnmappedValue()))
                currencyReferences++;
            if (currencyReference.equalsIgnoreCase(actual.price2.getUnmappedValue()))
                currencyReferences++;
            if (currencyReference.equalsIgnoreCase(actual.offer.getUnmappedValue()))
                currencyReferences++;
        }
        if (currencyReferences == 0)
            throw new IllegalStateException("Villager-economy composition verification failed; no canonical trade references the currency item");
        return currencyReferences;
    }

    private static int validateInt(String field, @Nullable Integer input, int defaultValue, int min, int max) {
        int value = input == null ? defaultValue : input;
        if (value < min || value > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return value;
    }

    private static String normalizedChoice(String field, @Nullable String input, String defaultValue, Set<String> choices) {
        String value = input == null || input.isBlank() ? defaultValue : input.trim().toUpperCase(Locale.ROOT);
        if (!choices.contains(value))
            throw new IllegalArgumentException(field + " must be one of " + choices);
        return value;
    }
}
