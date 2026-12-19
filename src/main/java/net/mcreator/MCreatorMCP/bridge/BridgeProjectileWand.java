package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonParser;
import net.mcreator.element.BaseType;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.ItemUseAnimation;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.ProjectileEntry;
import net.mcreator.element.parts.Sound;
import net.mcreator.element.parts.TabEntry;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.parts.procedure.LogicProcedure;
import net.mcreator.element.parts.procedure.StringListProcedure;
import net.mcreator.element.types.Item;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.component.util.ThreadUtil;
import net.mcreator.ui.workspace.resources.TextureType;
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

/**
 * Atomic canonical projectile wand orchestration.
 */
final class BridgeProjectileWand {

    private static final String DEFAULT_PROJECTILE_ITEM = "minecraft:fire_charge";
    private static final String DEFAULT_IMPACT_COMMAND = "particle minecraft:flame ~ ~ ~ 0.25 0.25 0.25 0.02 24 force";
    private static final String DEFAULT_FLYING_COMMAND = "particle minecraft:end_rod ~ ~ ~ 0 0 0 0 1 force";
    private static final int MAX_COMMAND_LENGTH = 512;
    private static final Set<String> RARITIES = Set.of("COMMON", "UNCOMMON", "RARE", "EPIC");

    private BridgeProjectileWand() {
    }

    static Map<String, Object> createProjectileWand(MCreator mcreator, CreateProjectileWandTool.Args input)
            throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.PROJECTILE))
            throw new IllegalArgumentException("Projectile wands require a generator that supports projectile elements");
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.ITEM))
            throw new IllegalArgumentException("Projectile wands require a generator that supports item elements");

        String wandElementName = prepareUniqueElement(mcreator, input.wandName, ModElementType.ITEM, "wandName");
        String projectileInputName = input.projectileName == null || input.projectileName.isBlank()
                ? wandElementName + "Bolt" : input.projectileName;
        String projectileElementName = prepareUniqueElement(mcreator, projectileInputName, ModElementType.PROJECTILE,
                "projectileName");

        boolean projectileDisableDiscarding = input.projectileDisableDiscarding != null && input.projectileDisableDiscarding;
        String castCommand = input.castCommand == null ? null : optionalCommand(input.castCommand, "castCommand");
        String impactCommand = input.impactCommand == null ? validateCommand(DEFAULT_IMPACT_COMMAND, "impactCommand")
                : optionalCommand(input.impactCommand, "impactCommand");
        String flyingCommand = input.flyingCommand == null ? validateCommand(DEFAULT_FLYING_COMMAND, "flyingCommand")
                : optionalCommand(input.flyingCommand, "flyingCommand");
        boolean usesProcedures = castCommand != null || impactCommand != null || flyingCommand != null;
        if (usesProcedures && !mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.PROCEDURE))
            throw new IllegalArgumentException("Projectile wand command procedures require a generator that supports procedure elements");

        String castProcedureName = castCommand == null ? null
                : prepareUniqueElement(mcreator, wandElementName + "CastProcedure", ModElementType.PROCEDURE, "castCommand");
        String impactBlockProcedureName = impactCommand == null ? null
                : prepareUniqueElement(mcreator, wandElementName + "ImpactBlockProcedure", ModElementType.PROCEDURE, "impactCommand");
        String impactEntityProcedureName = impactCommand == null ? null
                : prepareUniqueElement(mcreator, wandElementName + "ImpactEntityProcedure", ModElementType.PROCEDURE, "impactCommand");
        String flyingProcedureName = flyingCommand == null ? null
                : prepareUniqueElement(mcreator, wandElementName + "TrailProcedure", ModElementType.PROCEDURE, "flyingCommand");
        validateDistinctNames(wandElementName, projectileElementName, castProcedureName, impactBlockProcedureName,
                impactEntityProcedureName, flyingProcedureName);

        Preflight preflight = preflight(workspace, input, wandElementName);
        if (castCommand != null)
            BridgeProcedureAutomation.buildTemplateXml(workspace, "execute_command", Map.of("command", castCommand));
        if (impactCommand != null)
            BridgeProcedureAutomation.buildTemplateXml(workspace, "execute_command", Map.of("command", impactCommand));
        if (flyingCommand != null)
            BridgeProcedureAutomation.buildTemplateXml(workspace,
                    projectileDisableDiscarding ? "projectile_flying_execute_command" : "execute_command",
                    Map.of("command", flyingCommand));

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> projectileResult;
        Map<String, Object> itemResult = null;
        Map<String, Map<String, Object>> procedureResults = new LinkedHashMap<>();
        try {
            CreateProjectileTool.Args projectileArgs = new CreateProjectileTool.Args();
            projectileArgs.elementName = projectileElementName;
            projectileArgs.projectileItem = input.projectileItem == null || input.projectileItem.isBlank()
                    ? DEFAULT_PROJECTILE_ITEM : input.projectileItem;
            projectileArgs.showParticles = input.projectileShowParticles == null || input.projectileShowParticles;
            projectileArgs.actionSound = input.projectileActionSound;
            projectileArgs.igniteFire = input.projectileIgniteFire != null && input.projectileIgniteFire;
            projectileArgs.disableGravity = input.projectileDisableGravity != null && input.projectileDisableGravity;
            projectileArgs.disableDiscarding = projectileDisableDiscarding;
            projectileArgs.power = input.projectilePower == null ? 1.0 : input.projectilePower;
            projectileArgs.damage = input.projectileDamage == null ? 5.0 : input.projectileDamage;
            projectileArgs.knockback = input.projectileKnockback == null ? 1 : input.projectileKnockback;
            projectileResult = BridgeProjectile.createProjectile(mcreator, projectileArgs, createdElements);

            itemResult = createWandItem(mcreator, input, preflight, wandElementName, projectileElementName, createdElements);

            if (castCommand != null) {
                procedureResults.put("cast", BridgeProcedureAutomation.applyProcedureTemplate(mcreator,
                        wandElementName, "onRangedItemUsed", castProcedureName, "execute_command",
                        Map.of("command", castCommand), false, createdElements));
            }
            if (impactCommand != null) {
                procedureResults.put("impactBlock", BridgeProcedureAutomation.applyProcedureTemplate(mcreator,
                        projectileElementName, "onHitsBlock", impactBlockProcedureName, "execute_command",
                        Map.of("command", impactCommand), false, createdElements));
                procedureResults.put("impactEntity", BridgeProcedureAutomation.applyProcedureTemplate(mcreator,
                        projectileElementName, "onHitsEntity", impactEntityProcedureName, "execute_command",
                        Map.of("command", impactCommand), false, createdElements));
            }
            if (flyingCommand != null) {
                procedureResults.put("flyingTrail", BridgeProcedureAutomation.applyProcedureTemplate(mcreator,
                        projectileElementName, "onFlyingTick", flyingProcedureName,
                        projectileDisableDiscarding ? "projectile_flying_execute_command" : "execute_command",
                        Map.of("command", flyingCommand), false, createdElements));
                projectileResult.put("onFlyingTick", flyingProcedureName);
            }
            if (impactCommand != null) {
                projectileResult.put("onHitsBlock", impactBlockProcedureName);
                projectileResult.put("onHitsEntity", impactEntityProcedureName);
            }
        } catch (Exception e) {
            int rolledBack = rollbackCreatedElements(mcreator, createdElements, e);
            throw new IllegalStateException("Projectile wand creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        ModElement wandElement = workspace.getModElementByName(wandElementName);
        ModElement projectileElement = workspace.getModElementByName(projectileElementName);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("created", true);
        result.put("atomicRollback", true);
        result.put("wandElementName", wandElementName);
        result.put("wandRegistryName", wandElement == null ? null : wandElement.getRegistryName());
        result.put("wandGiveCommand", wandElement == null ? null
                : "give @p " + workspace.getWorkspaceSettings().getModID() + ":" + wandElement.getRegistryName());
        result.put("projectileElementName", projectileElementName);
        result.put("projectileRegistryName", projectileElement == null ? null : projectileElement.getRegistryName());
        result.put("ranged", true);
        result.put("shootConstantly", preflight.shootConstantly());
        result.put("procedures", procedureResults);
        result.put("procedureCount", procedureResults.size());
        result.put("projectile", projectileResult);
        result.put("wand", itemResult);
        return result;
    }

    private static Map<String, Object> createWandItem(MCreator mcreator, CreateProjectileWandTool.Args input,
            Preflight preflight, String wandElementName, String projectileElementName,
            List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        ModElement modElement = new ModElement(workspace, wandElementName, ModElementType.ITEM);
        Item item = new Item(modElement);
        item.renderType = 0;
        item.texture = preflight.texture();
        item.customModelName = "Ranged item";
        item.guiTexture = new TextureHolder(workspace, "");
        item.name = preflight.displayName();
        item.rarity = preflight.rarity();
        item.creativeTabs = new ArrayList<>(List.of(preflight.creativeTab()));
        item.stackSize = preflight.stackSize();
        item.enchantability = preflight.enchantability();
        item.useDuration = preflight.useDuration();
        item.toolType = 1.0;
        item.damageCount = preflight.damageCount();
        item.recipeRemainder = new MItemBlock(workspace, "");
        item.destroyAnyBlock = false;
        item.immuneToFire = preflight.immuneToFire();
        item.isPiglinCurrency = false;
        item.stayInGridWhenCrafting = false;
        item.damageOnCrafting = false;
        item.enableMeleeDamage = false;
        item.damageVsEntity = 4.0;
        item.attackSpeed = 1.6;
        item.specialInformation = new StringListProcedure(null, List.of());
        item.glowCondition = new LogicProcedure(null, false);
        item.openGUIOnRightClick = new LogicProcedure(null, false);
        item.inventorySize = 9;
        item.inventoryStackSize = 99;
        item.enableRanged = true;
        item.shootConstantly = preflight.shootConstantly();
        item.rangedItemChargesPower = preflight.rangedItemChargesPower();
        item.projectile = new ProjectileEntry(workspace, "CUSTOM:" + projectileElementName);
        item.projectileDisableAmmoCheck = preflight.projectileDisableAmmoCheck();
        item.isFood = false;
        item.nutritionalValue = 4;
        item.saturation = 0.3;
        item.eatResultItem = new MItemBlock(workspace, "");
        item.isMeat = false;
        item.isAlwaysEdible = false;
        item.animation = preflight.useAnimation();
        item.isMusicDisc = false;
        item.musicDiscMusic = new Sound(workspace, "");
        item.musicDiscDescription = "";
        item.musicDiscLengthInTicks = 100;
        item.musicDiscAnalogOutput = 0;

        List<GeneratorFile> previewFiles = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, item, "projectile wand item");
        if (previewFiles.isEmpty())
            throw new IllegalArgumentException("The active generator emits no output for projectile wand item elements");
        BridgeElementCreation.rejectExistingGeneratedOutputs(workspace, previewFiles, "projectile wand item");
        boolean itemJavaOutput = false;
        boolean itemModelOutput = false;
        for (GeneratorFile file : previewFiles) {
            String name = file.getFile().getName();
            if ((wandElementName + "Item.java").equals(name))
                itemJavaOutput = true;
            if ((modElement.getRegistryName() + ".json").equals(name) && file.getFile().getPath().contains("models"))
                itemModelOutput = true;
        }
        if (!itemJavaOutput || !itemModelOutput)
            throw new IllegalArgumentException("The active generator does not emit the expected projectile wand item Java/model outputs");

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("displayName", item.name);
        extra.put("texture", item.texture.getRawTextureName());
        extra.put("creativeTab", item.creativeTabs.get(0).getUnmappedValue());
        extra.put("rarity", item.rarity);
        extra.put("stackSize", item.stackSize);
        extra.put("damageCount", item.damageCount);
        extra.put("enchantability", item.enchantability);
        extra.put("useDuration", item.useDuration);
        extra.put("useAnimation", item.animation.getUnmappedValue());
        extra.put("projectile", item.projectile.getUnmappedValue());
        extra.put("shootConstantly", item.shootConstantly);
        extra.put("rangedItemChargesPower", item.rangedItemChargesPower);
        extra.put("projectileDisableAmmoCheck", item.projectileDisableAmmoCheck);
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, previewFiles));

        List<BridgeElementCreation.CreatedElement> standaloneCreation = new ArrayList<>();
        List<BridgeElementCreation.CreatedElement> creationTracking = createdElements != null ? createdElements : standaloneCreation;
        Map<String, Object> result = BridgeElementCreation.storeNewElement(mcreator, modElement, item, extra, creationTracking);
        BridgeElementCreation.CreatedElement createdElement = BridgeElementCreation.findCreatedElement(creationTracking, modElement);
        try {
            verifyGeneratedOutputs(previewFiles);
        } catch (Exception e) {
            BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, modElement, e,
                    () -> BridgeElementCreation.restoreCreatedElementLocalizations(workspace,
                            createdElement == null ? List.of() : List.of(createdElement)));
            throw e;
        }
        return result;
    }

    private static Preflight preflight(Workspace workspace, CreateProjectileWandTool.Args input,
            String wandElementName) {
        String displayName = input.displayName == null || input.displayName.isBlank()
                ? input.wandName.trim() : input.displayName.trim();
        if (displayName.length() > 256)
            throw new IllegalArgumentException("displayName must be at most 256 characters");
        TextureHolder texture = requiredTexture(workspace, input.wandTexture, TextureType.ITEM, "wandTexture");
        TabEntry creativeTab = creativeTab(workspace, input.creativeTab);
        String rarity = validateChoice("rarity", input.rarity, "COMMON", RARITIES);
        ItemUseAnimation useAnimation = useAnimation(workspace, input.useAnimation);
        int stackSize = validateRange("stackSize", input.stackSize, 1, 1, 99);
        int damageCount = validateRange("damageCount", input.damageCount, 0, 0, 128000);
        if (damageCount > 0 && stackSize != 1)
            throw new IllegalArgumentException("stackSize must be 1 when damageCount enables wand durability");
        int enchantability = validateRange("enchantability", input.enchantability, 0, 0, 128000);
        boolean shootConstantly = input.shootConstantly == null || input.shootConstantly;
        boolean rangedItemChargesPower = input.rangedItemChargesPower != null && input.rangedItemChargesPower;
        if (shootConstantly && rangedItemChargesPower)
            throw new IllegalArgumentException("shootConstantly cannot be combined with rangedItemChargesPower because the generator has no charge value while shooting constantly");
        int useDuration = validateRange("useDuration", input.useDuration, rangedItemChargesPower ? 72000 : 20, 1, 128000);
        if (rangedItemChargesPower && useDuration < 4)
            throw new IllegalArgumentException("useDuration must be at least 4 ticks when rangedItemChargesPower is enabled so a released shot can reach the minimum projectile power before the use duration expires");
        boolean projectileDisableAmmoCheck = input.projectileDisableAmmoCheck == null || input.projectileDisableAmmoCheck;
        BridgeProjectile.requiredProjectileItem(workspace, input.projectileItem == null || input.projectileItem.isBlank()
                ? DEFAULT_PROJECTILE_ITEM : input.projectileItem);
        BridgeProjectile.validateDouble("power", input.projectilePower, 1);
        BridgeProjectile.validateDouble("damage", input.projectileDamage, 5);
        BridgeProjectile.validateInteger("knockback", input.projectileKnockback, 1);
        validateItemRegistrationCollisions(workspace, wandElementName);
        return new Preflight(displayName, texture, creativeTab, rarity, useAnimation, stackSize, damageCount,
                enchantability, useDuration, shootConstantly, rangedItemChargesPower, projectileDisableAmmoCheck,
                input.immuneToFire != null && input.immuneToFire);
    }

    private record Preflight(String displayName, TextureHolder texture, TabEntry creativeTab, String rarity,
            ItemUseAnimation useAnimation, int stackSize, int damageCount, int enchantability, int useDuration,
            boolean shootConstantly, boolean rangedItemChargesPower, boolean projectileDisableAmmoCheck,
            boolean immuneToFire) {
    }

    private static String prepareUniqueElement(MCreator mcreator, String inputName, ModElementType<?> type, String field) {
        if (inputName == null || inputName.isBlank())
            throw new IllegalArgumentException(field + " must not be empty");
        String elementName = BridgeElementCreation.prepareNewElement(mcreator, inputName.trim(), type);
        if (mcreator.getWorkspace().getModElementByName(elementName) != null)
            throw new IllegalArgumentException(field + " resolves to an existing mod element: " + elementName);
        return elementName;
    }

    private static void validateDistinctNames(String... names) {
        Set<String> unique = new HashSet<>();
        for (String name : names) {
            if (name != null && !unique.add(name.toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("Projectile wand derived element names must be distinct; duplicate: " + name);
        }
    }

    private static TextureHolder requiredTexture(Workspace workspace, @Nullable String input, TextureType type,
            String field) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException(field + " is required and must name an existing workspace " + type.getID()
                    + " texture without .png");
        String value = input.trim();
        if (value.endsWith(".png"))
            value = value.substring(0, value.length() - 4);
        if (value.isEmpty() || value.contains("/") || value.contains("\\") || value.contains(":"))
            throw new IllegalArgumentException(field + " must be a simple workspace texture name without .png: " + input);
        TextureHolder texture = new TextureHolder(workspace, value);
        try {
            if (!texture.toFile(type).isFile())
                throw new IllegalArgumentException(field + " texture does not exist in the workspace " + type.getID()
                        + " textures: " + input);
        } catch (IOException e) {
            throw new IllegalArgumentException(field + " texture could not be resolved: " + input, e);
        }
        return texture;
    }

    private static TabEntry creativeTab(Workspace workspace, @Nullable String input) {
        String raw = input == null || input.isBlank() ? "TOOLS" : input.trim();
        for (DataListEntry entry : ElementUtil.loadAllTabs(workspace)) {
            if (entry.getName().equalsIgnoreCase(raw))
                return new TabEntry(workspace, entry.getName());
        }
        throw new IllegalArgumentException("creativeTab reference not found or unsupported in the active generator: " + raw);
    }

    private static ItemUseAnimation useAnimation(Workspace workspace, @Nullable String input) {
        String raw = input == null || input.isBlank() ? "bow" : input.trim();
        for (DataListEntry entry : ElementUtil.loadItemUseAnimations(workspace)) {
            if (entry.getName().equalsIgnoreCase(raw))
                return new ItemUseAnimation(workspace, entry.getName());
        }
        throw new IllegalArgumentException("useAnimation reference not found or unsupported in the active generator: " + raw);
    }

    private static String validateChoice(String field, @Nullable String input, String defaultValue, Set<String> choices) {
        String value = input == null || input.isBlank() ? defaultValue : input.trim().toUpperCase(Locale.ROOT);
        if (!choices.contains(value))
            throw new IllegalArgumentException(field + " must be one of " + choices + "; got: " + input);
        return value;
    }

    private static int validateRange(String field, @Nullable Integer input, int defaultValue, int min, int max) {
        int value = input == null ? defaultValue : input;
        if (value < min || value > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return value;
    }

    private static void validateItemRegistrationCollisions(Workspace workspace, String wandElementName) {
        String ownRegistryName = new ModElement(workspace, wandElementName, ModElementType.ITEM).getRegistryName();
        for (ModElement existing : workspace.getModElements()) {
            try {
                if (!existing.getBaseTypesProvided().contains(BaseType.of("item")))
                    continue;
            } catch (Exception e) {
                continue;
            }
            if (ownRegistryName.equalsIgnoreCase(existing.getRegistryName()))
                throw new IllegalArgumentException("Wand item registry id '" + ownRegistryName
                        + "' collides with existing item-providing element " + existing.getName());
        }
    }

    private static @Nullable String optionalCommand(String command, String field) {
        if (command.isEmpty())
            return null;
        return validateCommand(command, field);
    }

    private static String validateCommand(String command, String field) {
        String trimmed = command.trim();
        if (trimmed.isEmpty())
            throw new IllegalArgumentException(field + " must not be blank; pass an empty string to disable an optional command");
        if (trimmed.length() > MAX_COMMAND_LENGTH)
            throw new IllegalArgumentException(field + " must not exceed " + MAX_COMMAND_LENGTH + " characters");
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (Character.isISOControl(c))
                throw new IllegalArgumentException(field + " must be a single server command without control characters or newlines");
        }
        return trimmed;
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Projectile wand generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Projectile wand generated-output verification failed; generated content differs from canonical generation preview: "
                        + target.getAbsolutePath());
        }
    }

    private static boolean generatedContentsEqual(GeneratorFile file, String actual) {
        String expected = file.contents();
        if (expected.equals(actual))
            return true;
        if (file.writer() == GeneratorFile.Writer.JAVA)
            return javaTokenStream(expected).equals(javaTokenStream(actual));
        try {
            return JsonParser.parseString(expected).equals(JsonParser.parseString(actual));
        } catch (Exception e) {
            return false;
        }
    }

    private static String javaTokenStream(String source) {
        String withoutImports = source.replaceAll("(?m)^\\s*import\\s+[^;]+;\\s*$", "");
        return withoutImports.replaceAll("\\s+", "");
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

    private static int rollbackCreatedElements(MCreator mcreator, List<BridgeElementCreation.CreatedElement> createdElements, Exception cause) {
        List<ModElement> rollbackElements = new ArrayList<>();
        for (int i = createdElements.size() - 1; i >= 0; i--) {
            ModElement element = createdElements.get(i).modElement();
            boolean alreadyTracked = false;
            for (ModElement candidate : rollbackElements) {
                if (candidate == element) {
                    alreadyTracked = true;
                    break;
                }
            }
            if (!alreadyTracked)
                rollbackElements.add(element);
        }
        int removedCount = 0;
        for (ModElement element : rollbackElements) {
            try {
                if (mcreator.getWorkspace().getModElementByName(element.getName()) != element)
                    continue;
                mcreator.getWorkspace().removeModElement(element);
                removedCount++;
            } catch (Exception rollbackFailure) {
                cause.addSuppressed(rollbackFailure);
            }
        }
        try {
            BridgeElementCreation.restoreCreatedElementLocalizations(mcreator.getWorkspace(), createdElements);
        } catch (Exception rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
        try {
            mcreator.getGenerator().generateBase(true);
        } catch (Exception rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
        try {
            ThreadUtil.runOnSwingThreadAndWait(mcreator::reloadWorkspaceTabContents);
        } catch (Exception rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
        return removedCount;
    }
}
