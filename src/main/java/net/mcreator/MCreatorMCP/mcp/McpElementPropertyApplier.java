package net.mcreator.MCreatorMCP.mcp;

import net.mcreator.element.GeneratableElement;
import net.mcreator.element.parts.*;
import net.mcreator.element.parts.gui.*;
import net.mcreator.element.parts.procedure.LogicProcedure;
import net.mcreator.element.parts.procedure.NumberProcedure;
import net.mcreator.element.parts.procedure.Procedure;
import net.mcreator.element.parts.procedure.RetvalProcedure;
import net.mcreator.element.parts.procedure.StringListProcedure;
import net.mcreator.element.parts.procedure.StringProcedure;
import net.mcreator.element.types.*;
import net.mcreator.element.types.interfaces.IBlockWithBoundingBox;
import net.mcreator.element.util.GEValidator;
import net.mcreator.generator.mapping.MappableElement;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.MCItem;
import net.mcreator.minecraft.RegistryNameFixer;
import net.mcreator.plugin.Plugin;
import net.mcreator.plugin.PluginLoader;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.util.yaml.YamlUtil;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.references.TextureReference;
import net.mcreator.workspace.resources.Model;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;

/**
 * Converts rich JSON property maps into MCreator {@link GeneratableElement} field values.
 *
 * <p>This is the core bridge that lets MCP clients create fully customized mod
 * elements instead of only default shells. It uses reflection because every
 * MCreator element type has a different storage class, but JSON clients should
 * not need to know Java field types. The class also contains compatibility
 * normalization for MCreator datalist keys, generator mappings, textures,
 * procedures, dimensions, blockstate subtypes, and nested lists/maps.</p>
 */
public class McpElementPropertyApplier {

	private static final Logger LOG = LogManager.getLogger("MCP-PropertyApplier");

	private static final Map<String, Map<String, String>> ALIASES = new HashMap<>();
	private static final Map<String, Integer> BLOCK_RENDER_TYPES = new HashMap<>();
	private static final Map<String, Integer> ARMOR_PRESET_DURABILITY = new HashMap<>();
	private static final Map<String, int[]> ARMOR_PRESET_VALUES = new HashMap<>();
	private static final Map<String, Integer> ARMOR_PRESET_ENCHANTABILITY = new HashMap<>();
	private static final Map<String, Double> ARMOR_PRESET_TOUGHNESS = new HashMap<>();
	private static final Map<String, Double> ARMOR_PRESET_KNOCKBACK = new HashMap<>();

	static {
		Map<String, String> itemAliases = new HashMap<>();
		itemAliases.put("healamount", "nutritionalValue");
		itemAliases.put("foodhealamount", "nutritionalValue");
		itemAliases.put("foodsaturation", "saturation");
		itemAliases.put("canalwayseat", "isAlwaysEdible");
		itemAliases.put("wolffood", "isMeat");
		itemAliases.put("creativetab", "creativeTabs");
		itemAliases.put("attackdamage", "damageVsEntity");
		itemAliases.put("fire_resistance", "immuneToFire");
		itemAliases.put("fireresistance", "immuneToFire");
		itemAliases.put("isburnable", null); // no-op: not supported
		ALIASES.put("item", itemAliases);

		Map<String, String> blockAliases = new HashMap<>();
		blockAliases.put("soundtype", "soundOnStep");
		blockAliases.put("toolclass", "destroyTool");
		blockAliases.put("toollevel", "vanillaToolTier");
		blockAliases.put("creativetab", "creativeTabs");
		blockAliases.put("maxstacksize", "maxStackSize");
		blockAliases.put("rotationmode", "rotationMode");
		blockAliases.put("rotation", "rotationMode");
		blockAliases.put("render", "renderType");
		blockAliases.put("rendertype", "renderType");
		blockAliases.put("transparent", "hasTransparency");
		blockAliases.put("connectingsides", "connectedSides");
		blockAliases.put("connecting", "connectedSides");
		blockAliases.put("blockbase", "blockBase");
		blockAliases.put("blocksettype", "blockSetType");
		blockAliases.put("settype", "blockSetType");
		blockAliases.put("transparencytype", "transparencyType");
		blockAliases.put("tint", "tintType");
		blockAliases.put("tinttype", "tintType");
		blockAliases.put("custommodel", "customModelName");
		blockAliases.put("model", "customModelName");
		blockAliases.put("itemtexture", "itemTexture");
		blockAliases.put("particle", "particleTexture");
		ALIASES.put("block", blockAliases);

		Map<String, String> toolAliases = new HashMap<>();
		toolAliases.put("material", "blockDropsTier");
		toolAliases.put("toolclass", "toolType");
		toolAliases.put("attackdamage", "damageVsEntity");
		toolAliases.put("durability", "usageCount");
		toolAliases.put("repairmaterial", "repairItems");
		toolAliases.put("creativetab", "creativeTabs");
		toolAliases.put("isburnable", null);
		ALIASES.put("tool", toolAliases);

		Map<String, String> armorAliases = new HashMap<>();
		armorAliases.put("armormaterial", "armorTextureFile");
		armorAliases.put("durability", "maxDamage");
		armorAliases.put("creativetab", "creativeTabs");
		ALIASES.put("armor", armorAliases);

		Map<String, String> recipeAliases = new HashMap<>();
		recipeAliases.put("recipetype", "recipeType");
		recipeAliases.put("experience", "xpReward");
		recipeAliases.put("cooktime", "cookingTime");
		ALIASES.put("recipe", recipeAliases);

		Map<String, String> commandAliases = new HashMap<>();
		commandAliases.put("name", "commandName");
		commandAliases.put("command", "commandName");
		ALIASES.put("command", commandAliases);

		Map<String, String> potionEffectAliases = new HashMap<>();
		potionEffectAliases.put("name", "effectName");
		potionEffectAliases.put("displayname", "effectName");
		potionEffectAliases.put("sound", "onAddedSound");
		ALIASES.put("potioneffect", potionEffectAliases);

		Map<String, String> achievementAliases = new HashMap<>();
		achievementAliases.put("name", "achievementName");
		achievementAliases.put("displayname", "achievementName");
		achievementAliases.put("description", "achievementDescription");
		achievementAliases.put("icon", "achievementIcon");
		achievementAliases.put("xp", "rewardXP");
		achievementAliases.put("loot", "rewardLoot");
		achievementAliases.put("recipes", "rewardRecipes");
		achievementAliases.put("trigger", "triggerxml");
		ALIASES.put("achievement", achievementAliases);

		Map<String, String> villagerProfessionAliases = new HashMap<>();
		villagerProfessionAliases.put("name", "displayName");
		villagerProfessionAliases.put("poi", "pointOfInterest");
		villagerProfessionAliases.put("sound", "actionSound");
		ALIASES.put("villagerprofession", villagerProfessionAliases);

		Map<String, String> armorTrimAliases = new HashMap<>();
		armorTrimAliases.put("texture", "armorTextureFile");
		armorTrimAliases.put("trimTexture", "armorTextureFile");
		ALIASES.put("armortrim", armorTrimAliases);

		Map<String, String> itemExtensionAliases = new HashMap<>();
		itemExtensionAliases.put("targetItem", "item");
		itemExtensionAliases.put("target", "item");
		ALIASES.put("itemextension", itemExtensionAliases);

		Map<String, String> gameRuleAliases = new HashMap<>();
		gameRuleAliases.put("name", "displayName");
		gameRuleAliases.put("ruleType", "type");
		gameRuleAliases.put("defaultValue", "defaultValueLogic");
		ALIASES.put("gamerule", gameRuleAliases);

		Map<String, String> dimensionAliases = new HashMap<>();
		dimensionAliases.put("biomes", "biomesInDimension");
		dimensionAliases.put("fillerblock", "mainFillerBlock");
		dimensionAliases.put("frameblock", "portalFrame");
		dimensionAliases.put("igniter", "igniterName");
		dimensionAliases.put("fogcolor", "airColor");
		ALIASES.put("dimension", dimensionAliases);

		Map<String, String> overlayAliases = new HashMap<>();
		overlayAliases.put("texture", "baseTexture");
		overlayAliases.put("target", "overlayTarget");
		overlayAliases.put("condition", "displayCondition");
		ALIASES.put("overlay", overlayAliases);

		Map<String, String> guiAliases = new HashMap<>();
		guiAliases.put("inventoryX", "inventoryOffsetX");
		guiAliases.put("inventoryY", "inventoryOffsetY");
		guiAliases.put("pauseGame", "doesPauseGame");
		ALIASES.put("gui", guiAliases);

		// CustomElement has no GeneratableElement fields; it uses the element name for custom code templates
		ALIASES.put("code", Map.of());
		ALIASES.put("customelement", Map.of());

		BLOCK_RENDER_TYPES.put("solid", 10);
		BLOCK_RENDER_TYPES.put("cutout", 11);
		BLOCK_RENDER_TYPES.put("cutout_mipped", 11);
		BLOCK_RENDER_TYPES.put("translucent", 11);
		BLOCK_RENDER_TYPES.put("cross", 12);
		BLOCK_RENDER_TYPES.put("tinted_cross", 120);
		BLOCK_RENDER_TYPES.put("crop", 13);
		BLOCK_RENDER_TYPES.put("grass", 14);
		BLOCK_RENDER_TYPES.put("leaves", 110);
		BLOCK_RENDER_TYPES.put("flower_pot", 15);
		BLOCK_RENDER_TYPES.put("tinted_flower_pot", 150);
		BLOCK_RENDER_TYPES.put("json", 2);
		BLOCK_RENDER_TYPES.put("custom", 2);
		BLOCK_RENDER_TYPES.put("obj", 3);
		BLOCK_RENDER_TYPES.put("java", 4);

		ARMOR_PRESET_DURABILITY.put("leather", 80);
		ARMOR_PRESET_VALUES.put("leather", new int[] { 1, 3, 2, 1 });
		ARMOR_PRESET_ENCHANTABILITY.put("leather", 15);
		ARMOR_PRESET_TOUGHNESS.put("leather", 0.0);
		ARMOR_PRESET_KNOCKBACK.put("leather", 0.0);

		ARMOR_PRESET_DURABILITY.put("chainmail", 240);
		ARMOR_PRESET_VALUES.put("chainmail", new int[] { 1, 4, 3, 1 });
		ARMOR_PRESET_ENCHANTABILITY.put("chainmail", 12);
		ARMOR_PRESET_TOUGHNESS.put("chainmail", 0.0);
		ARMOR_PRESET_KNOCKBACK.put("chainmail", 0.0);

		ARMOR_PRESET_DURABILITY.put("iron", 240);
		ARMOR_PRESET_VALUES.put("iron", new int[] { 2, 5, 4, 1 });
		ARMOR_PRESET_ENCHANTABILITY.put("iron", 9);
		ARMOR_PRESET_TOUGHNESS.put("iron", 0.0);
		ARMOR_PRESET_KNOCKBACK.put("iron", 0.0);

		ARMOR_PRESET_DURABILITY.put("gold", 112);
		ARMOR_PRESET_VALUES.put("gold", new int[] { 2, 5, 3, 1 });
		ARMOR_PRESET_ENCHANTABILITY.put("gold", 25);
		ARMOR_PRESET_TOUGHNESS.put("gold", 0.0);
		ARMOR_PRESET_KNOCKBACK.put("gold", 0.0);

		ARMOR_PRESET_DURABILITY.put("diamond", 528);
		ARMOR_PRESET_VALUES.put("diamond", new int[] { 3, 6, 5, 2 });
		ARMOR_PRESET_ENCHANTABILITY.put("diamond", 10);
		ARMOR_PRESET_TOUGHNESS.put("diamond", 2.0);
		ARMOR_PRESET_KNOCKBACK.put("diamond", 0.0);

		ARMOR_PRESET_DURABILITY.put("netherite", 741);
		ARMOR_PRESET_VALUES.put("netherite", new int[] { 3, 6, 5, 2 });
		ARMOR_PRESET_ENCHANTABILITY.put("netherite", 15);
		ARMOR_PRESET_TOUGHNESS.put("netherite", 3.0);
		ARMOR_PRESET_KNOCKBACK.put("netherite", 0.1);
	}

	private final Workspace workspace;
	private final String elementName;
	private final String elementType;
	private Map<String, DataListEntry> blocksItemsCache;

	public McpElementPropertyApplier(Workspace workspace, String elementType, String elementName) {
		this.workspace = workspace;
		this.elementType = elementType;
		this.elementName = elementName;
	}

	private Map<String, DataListEntry> getBlocksItemsMap() {
		if (blocksItemsCache == null) {
			try {
				blocksItemsCache = DataListLoader.loadDataMap("blocksitems");
				if (blocksItemsCache == null || blocksItemsCache.isEmpty()) {
					blocksItemsCache = loadBlocksItemsFromCorePlugin();
				}
			} catch (Exception e) {
				LOG.warn("Could not load blocksitems datalist, falling back to core plugin: {}", e.getMessage());
				blocksItemsCache = loadBlocksItemsFromCorePlugin();
			}
			if (blocksItemsCache == null) {
				blocksItemsCache = Collections.emptyMap();
			}
		}
		return blocksItemsCache;
	}

	@SuppressWarnings("unchecked")
	private Map<String, DataListEntry> loadBlocksItemsFromCorePlugin() {
		try {
			if (PluginLoader.INSTANCE == null) return null;
			for (Plugin plugin : PluginLoader.INSTANCE.getPlugins()) {
				if ("mcreator-core".equals(plugin.getID()) && plugin.getFile() != null && plugin.getFile().exists()) {
					File file = plugin.getFile();
					if (file.getName().toLowerCase(Locale.ROOT).endsWith(".zip")) {
						try (ZipFile zip = new ZipFile(file)) {
							ZipEntry entry = zip.getEntry("datalists/blocksitems.yaml");
							if (entry != null) {
								try (InputStream is = zip.getInputStream(entry)) {
									String yaml = new String(is.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
									org.snakeyaml.engine.v2.api.Load load = new org.snakeyaml.engine.v2.api.Load(YamlUtil.getSimpleLoadSettings());
									Object parsed = load.loadFromString(yaml);
									Map<String, DataListEntry> map = new LinkedHashMap<>();
									if (parsed instanceof List<?> list) {
										for (Object o : list) {
											if (o instanceof Map<?, ?> m) {
												for (Object keyObj : m.keySet()) {
													String key = String.valueOf(keyObj);
													map.put(key, createDataListEntry(key));
												}
											}
										}
									}
									LOG.info("Loaded {} blocksitems entries from mcreator-core plugin", map.size());
									return map;
								}
							}
						}
					} else {
						File datalist = new File(file, "datalists/blocksitems.yaml");
						if (datalist.exists()) {
							String yaml = Files.readString(datalist.toPath());
							org.snakeyaml.engine.v2.api.Load load = new org.snakeyaml.engine.v2.api.Load(YamlUtil.getSimpleLoadSettings());
							Object parsed = load.loadFromString(yaml);
							Map<String, DataListEntry> map = new LinkedHashMap<>();
							if (parsed instanceof List<?> list) {
								for (Object o : list) {
									if (o instanceof Map<?, ?> m) {
										for (Object keyObj : m.keySet()) {
											String key = String.valueOf(keyObj);
											map.put(key, createDataListEntry(key));
										}
									}
								}
							}
							LOG.info("Loaded {} blocksitems entries from mcreator-core plugin", map.size());
							return map;
						}
					}
				}
			}
		} catch (Exception e) {
			LOG.warn("Failed to load blocksitems from core plugin: {}", e.getMessage());
		}
		return null;
	}

	private DataListEntry createDataListEntry(String name) {
		try {
			java.lang.reflect.Constructor<DataListEntry> ctor = DataListEntry.class.getDeclaredConstructor(String.class);
			ctor.setAccessible(true);
			return ctor.newInstance(name);
		} catch (Exception e) {
			LOG.warn("Could not create DataListEntry for {}: {}", name, e.getMessage());
			return null;
		}
	}

	/**
	 * Applies all supported entries from one MCP JSON object to a generatable element.
	 *
	 * <p>Processing has four phases:</p>
	 * <ol>
	 *   <li>pre-process structured cases that do not map to one field;</li>
	 *   <li>resolve aliases and set ordinary fields by reflection;</li>
	 *   <li>post-process generator-required defaults and cross-field consistency;</li>
	 *   <li>run MCreator validation and restore intentional MCP values validation may clear.</li>
	 * </ol>
	 *
	 * <p>Unknown or malformed individual properties are logged and skipped so one
	 * bad key does not discard unrelated valid customization. The method mutates
	 * {@code ge} in place; persistence and generation are caller responsibilities.</p>
	 */
	public void applyProperties(GeneratableElement ge, Map<String, Object> properties) {
		if (properties == null || properties.isEmpty())
			return;

		preProcessSpecials(ge, properties);

		for (Map.Entry<String, Object> entry : properties.entrySet()) {
			String key = entry.getKey();
			Object value = entry.getValue();
			try {
				if (applySpecialProperty(ge, key, value))
					continue;

				String fieldName = resolveAlias(elementType, key);
				if (fieldName == null)
					fieldName = key;

				Field field = findField(ge.getClass(), fieldName);
				if (field == null) {
					LOG.warn("Unknown property '{}' for element type '{}'", key, elementType);
					continue;
				}

				Object converted = convertValue(field, value);
				if (converted != null) {
					field.setAccessible(true);
					field.set(ge, converted);
				}
			} catch (Exception e) {
				LOG.warn("Failed to apply property {}={}: {}", key, value, e.getMessage());
			}
		}

		postProcess(ge);

		try {
			GEValidator.validateAndTryToCorrect(ge, null);
		} catch (Exception e) {
			LOG.warn("GE validation failed after applying properties: {}", e.getMessage());
		}

		applyPostValidationDefaults(ge, properties);
	}

	/**
	 * Handles structured inputs before reflection because they affect several
	 * fields or use a friendlier schema than MCreator's storage object. Some keys
	 * are removed after consumption so they are not also treated as unknown fields.
	 */
	private void preProcessSpecials(GeneratableElement ge, Map<String, Object> properties) {
		if (ge instanceof Armor armor) {
			Object material = properties.get("armorMaterial");
			if (material instanceof String mat) {
				applyArmorPreset(armor, mat.toLowerCase(Locale.ROOT), properties);
			}
		}

		if (ge instanceof Recipe recipe) {
			Object recipeType = properties.remove("recipeType");
			if (recipeType != null) {
				normalizeAndSetRecipeType(recipe, recipeType);
			}
			Object inputs = properties.remove("inputs");
			Object output = properties.remove("output");
			Object outputCount = properties.remove("outputCount");
			if (output instanceof String && outputCount != null) {
				Map<String, Object> wrapped = new HashMap<>();
				wrapped.put("item", output);
				wrapped.put("count", outputCount);
				output = wrapped;
			}
			if (inputs != null || output != null) {
				applyRecipeInputsAndOutputs(recipe, inputs, output);
			}
		}

		if (ge instanceof GUI gui || ge instanceof Overlay overlay) {
			Object components = properties.remove("components");
			Object hudLabels = properties.remove("hudLabels");
			if (hudLabels == null)
				hudLabels = properties.remove("labels");
			Object hudImages = properties.remove("hudImages");
			if (hudImages == null)
				hudImages = properties.remove("images");
			Object guiButtons = properties.remove("buttons");
			Object guiImageButtons = properties.remove("imageButtons");
			Object guiInputSlots = properties.remove("inputSlots");
			Object guiOutputSlots = properties.remove("outputSlots");
			Object guiTextFields = properties.remove("textFields");
			Object guiCheckboxes = properties.remove("checkboxes");
			boolean interactiveParts = guiButtons != null || guiImageButtons != null || guiInputSlots != null
					|| guiOutputSlots != null || guiTextFields != null || guiCheckboxes != null;
			if (components != null || hudLabels != null || hudImages != null || interactiveParts) {
				List<GUIComponent> list = new ArrayList<>();
				if (components != null)
					list.addAll(parseGuiComponents(components));
				else if (ge instanceof GUI g && g.components != null)
					list.addAll(g.components);
				else if (ge instanceof Overlay o && o.components != null)
					list.addAll(o.components);

				if (components == null) {
					if (hudLabels != null)
						list.removeIf(component -> component instanceof Label);
					if (hudImages != null)
						list.removeIf(component -> component instanceof Image);
					if (ge instanceof GUI) {
						if (guiButtons != null)
							list.removeIf(component -> component instanceof Button);
						if (guiImageButtons != null)
							list.removeIf(component -> component instanceof ImageButton);
						if (guiInputSlots != null)
							list.removeIf(component -> component instanceof InputSlot);
						if (guiOutputSlots != null)
							list.removeIf(component -> component instanceof OutputSlot);
						if (guiTextFields != null)
							list.removeIf(component -> component instanceof TextField);
						if (guiCheckboxes != null)
							list.removeIf(component -> component instanceof Checkbox);
					}
				}

				Set<String> usedNames = collectComponentNames(list);
				Set<Integer> usedSlotIds = collectSlotIds(list);
				AtomicInteger nextSlotId = new AtomicInteger(0);
				while (usedSlotIds.contains(nextSlotId.get()))
					nextSlotId.incrementAndGet();

				if (hudLabels != null)
					list.addAll(ge instanceof GUI ? parseInteractiveGuiLabels(hudLabels, usedNames) : parseHudLabels(hudLabels));
				if (hudImages != null)
					list.addAll(ge instanceof GUI ? parseInteractiveGuiImages(hudImages) : parseHudImages(hudImages));

				if (ge instanceof GUI gui) {
					if ((hasSlotEntries(guiInputSlots) || hasSlotEntries(guiOutputSlots)) && gui.type == 0 && !properties.containsKey("type"))
						gui.type = 1;
					if (guiButtons != null)
						list.addAll(parseInteractiveButtons(guiButtons, usedNames));
					if (guiImageButtons != null)
						list.addAll(parseInteractiveImageButtons(guiImageButtons, usedNames));
					Set<Integer> reservedSlotIds = collectRequestedSlotIds(guiInputSlots, guiOutputSlots);
					if (guiInputSlots != null)
						list.addAll(parseInteractiveInputSlots(guiInputSlots, usedSlotIds, nextSlotId, reservedSlotIds));
					if (guiOutputSlots != null)
						list.addAll(parseInteractiveOutputSlots(guiOutputSlots, usedSlotIds, nextSlotId, reservedSlotIds));
					if (guiTextFields != null)
						list.addAll(parseInteractiveTextFields(guiTextFields, usedNames));
					if (guiCheckboxes != null)
						list.addAll(parseInteractiveCheckboxes(guiCheckboxes, usedNames));
				}
				if (ge instanceof GUI g)
					g.components = list;
				else
					((Overlay) ge).components = list;
			}
			Object grid = properties.remove("grid");
			if (grid == null)
				grid = properties.remove("gridSettings");
			if (grid != null) {
				GridSettings settings = parseGridSettings(grid);
				if (ge instanceof GUI g)
					g.gridSettings = settings;
				else
					((Overlay) ge).gridSettings = settings;
			}
		}

		if (ge instanceof Block block) {
			Object render = properties.remove("render");
			if (render == null)
				render = properties.remove("renderType");
			if (render != null) {
				applyBlockRenderType(block, render);
			}

			Object textures = properties.get("textures");
			if (textures instanceof Map<?, ?> m) {
				@SuppressWarnings("unchecked")
				Map<String, Object> map = (Map<String, Object>) m;
				applyBlockTextureMap(block, map);
			}
		}

		if (ge instanceof Structure structure) {
			Object structureFile = properties.remove("structureFile");
			if (structureFile != null) {
				String path = String.valueOf(structureFile);
				File src = new File(path);
				if (src.exists()) {
					File structuresDir = workspace.getFolderManager().getStructuresDir();
					if (structuresDir != null) {
						structuresDir.mkdirs();
						String name = src.getName().toLowerCase(Locale.ROOT);
						if (!name.endsWith(".nbt"))
							name += ".nbt";
						String fixedName = RegistryNameFixer.fix(name);
						File dest = new File(structuresDir, fixedName);
						try {
							Files.copy(src.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
							structure.structure = fixedName.endsWith(".nbt") ? fixedName.substring(0, fixedName.length() - 4) : fixedName;
						} catch (Exception e) {
							LOG.warn("Could not copy structure NBT file: {}", e.getMessage());
						}
					}
				} else {
					LOG.warn("Structure file not found: {}", path);
				}
			}
		}

		if (ge instanceof LivingEntity living) {
			Object model = properties.remove("model");
			if (model == null)
				model = properties.remove("mobModel");
			Object texture = properties.remove("texture");
			if (texture == null)
				texture = properties.remove("mobModelTexture");
			String modelName = model != null ? String.valueOf(model)
					: (living.mobModelName != null && !living.mobModelName.isEmpty() ? living.mobModelName : "Default");
			String textureName = texture != null ? String.valueOf(texture)
					: (living.mobModelTexture != null && !living.mobModelTexture.isEmpty() ? living.mobModelTexture
							: (elementName.toLowerCase(Locale.ROOT) + "_texture.png"));
			if (!textureName.endsWith(".png"))
				textureName += ".png";
			living.mobModelName = modelName;
			living.mobModelTexture = textureName;
			if (living.modelLayers == null)
				living.modelLayers = new ArrayList<>();
			Object layerDefs = properties.remove("modelLayers");
			if (layerDefs instanceof List<?> list) {
				living.modelLayers = new ArrayList<>();
				for (Object o : list) {
					if (o instanceof Map<?, ?> map) {
						LivingEntity.ModelLayerEntry entry = new LivingEntity.ModelLayerEntry();
						Object layerModel = map.get("model");
						Object layerTexture = map.get("texture");
						entry.model = layerModel != null ? String.valueOf(layerModel) : living.mobModelName;
						entry.texture = layerTexture != null ? String.valueOf(layerTexture) : living.mobModelTexture;
						if (entry.texture != null && !entry.texture.endsWith(".png"))
							entry.texture += ".png";
						entry.glow = Boolean.parseBoolean(String.valueOf(map.get("glow")));
						entry.disableHurtOverlay = Boolean.parseBoolean(String.valueOf(map.get("disableHurtOverlay")));
						Object layerCondition = map.get("condition");
						if (layerCondition != null)
							entry.condition = toProcedure(Procedure.class, layerCondition);
						entry.setWorkspace(workspace);
						living.modelLayers.add(entry);
					}
				}
			}

			Object animations = properties.remove("animations");
			if (animations instanceof List<?> list) {
				living.animations = new ArrayList<>();
				for (Object o : list) {
					if (o instanceof Map<?, ?> map) {
						LivingEntity.AnimationEntry entry2 = new LivingEntity.AnimationEntry();
						Object anim = map.get("animation");
						if (anim != null)
							entry2.animation = new Animation(workspace, String.valueOf(anim));
						Object speed = map.get("speed");
						if (speed instanceof Number n)
							entry2.speed = n.doubleValue();
						Object walking = map.get("walking");
						if (walking instanceof Boolean b)
							entry2.walking = b;
						Object amplitude = map.get("amplitude");
						if (amplitude instanceof Number n)
							entry2.amplitude = n.doubleValue();
						Object animationCondition = map.get("condition");
						if (animationCondition != null)
							entry2.condition = toProcedure(Procedure.class, animationCondition);
						living.animations.add(entry2);
					}
				}
			}
		}
	}

	private boolean isZeroFixedNumberProcedure(NumberProcedure procedure) {
		return procedure == null || ((procedure.getName() == null || procedure.getName().isEmpty())
				&& Double.valueOf(0.0).equals(procedure.getFixedValue()));
	}

	/**
	 * Fills values that generator templates dereference unconditionally and fixes
	 * cross-field consistency after all user properties have been applied.
	 *
	 * <p>These are compatibility defaults, not arbitrary behavior changes. For
	 * example zero fixed visual scales would make entities invisible, projectiles
	 * need a model name, and dimensions need concrete blockstate subtypes rather
	 * than wildcard datalist groups.</p>
	 */
	private void postProcess(GeneratableElement ge) {
		if (ge instanceof Block block) {
			if (block.transparencyType == null || block.transparencyType.isEmpty()) {
				block.transparencyType = block.hasTransparency ? "CUTOUT" : "SOLID";
			}
			if (block.renderType == 0) {
				block.renderType = block.hasTransparency ? 11 : 10;
			}
			if (block.states == null) block.states = new ArrayList<>();
			if (block.boundingBoxes == null) block.boundingBoxes = new ArrayList<>();
			if (block.customProperties == null) block.customProperties = new ArrayList<>();
			if (block.animations == null) block.animations = new ArrayList<>();
			if (block.fluidRestrictions == null) block.fluidRestrictions = new ArrayList<>();
			if (block.blocksToReplace == null) block.blocksToReplace = new ArrayList<>();
			if (block.restrictionBiomes == null) block.restrictionBiomes = new ArrayList<>();
			if (block.vibrationalEvents == null) block.vibrationalEvents = new ArrayList<>();
			if (block.specialInformation == null)
				block.specialInformation = new StringListProcedure(null, new ArrayList<>());
			if (block.inventoryOutSlotIDs == null) block.inventoryOutSlotIDs = new ArrayList<>();
			if (block.inventoryInSlotIDs == null) block.inventoryInSlotIDs = new ArrayList<>();

			if (block.customModelName == null || block.customModelName.isEmpty()) {
				if (block.renderType == 2 || block.renderType == 3)
					block.customModelName = elementName;
				else
					block.customModelName = "Normal";
			}

			if (block.boundingBoxes == null || block.boundingBoxes.isEmpty()) {
				IBlockWithBoundingBox.BoxEntry box = new IBlockWithBoundingBox.BoxEntry();
				box.mx = 0; box.my = 0; box.mz = 0;
				box.Mx = 16; box.My = 16; box.Mz = 16;
				box.subtract = false;
				block.boundingBoxes = new ArrayList<>(List.of(box));
			}

		}

		if (ge instanceof Item item) {
			if (item.customModelName == null || item.customModelName.isEmpty())
				item.customModelName = "Normal";
			if (item.specialInformation == null)
				item.specialInformation = new StringListProcedure(null, new ArrayList<>());
		}

		if (ge instanceof LivingEntity living) {
			if (isZeroFixedNumberProcedure(living.visualScale))
				living.visualScale = new NumberProcedure(null, 1.0);
			if (isZeroFixedNumberProcedure(living.boundingBoxScale))
				living.boundingBoxScale = new NumberProcedure(null, 1.0);
		}

		if (ge instanceof Particle particle) {
			if (isZeroFixedNumberProcedure(particle.scale))
				particle.scale = new NumberProcedure(null, 1.0);
		}

		if (ge instanceof Fluid fluid) {
			if (fluid.type == null || fluid.type.isEmpty())
				fluid.type = "water";
		}

		if (ge instanceof Achievement achievement) {
			if (achievement.triggerxml == null || achievement.triggerxml.isEmpty()) {
				achievement.triggerxml = "<xml xmlns=\"https://developers.google.com/blockly/xml\"><block type=\"advancement_trigger\" deletable=\"false\" x=\"40\" y=\"80\"><next><shadow type=\"custom_trigger\"></shadow></next></block></xml>";
			}
		}

		if (ge instanceof Dimension dimension) {
			dimension.mainFillerBlock = concreteBlockStateReference(dimension.mainFillerBlock);
			dimension.fluidBlock = concreteBlockStateReference(dimension.fluidBlock);
			dimension.portalFrame = concreteBlockStateReference(dimension.portalFrame);
		}

		if (ge instanceof Projectile projectile) {
			if (projectile.entityModel == null || projectile.entityModel.isEmpty())
				projectile.entityModel = "Default";
			if (projectile.customModelTexture != null && !projectile.customModelTexture.isEmpty()
					&& !projectile.customModelTexture.endsWith(".png"))
				projectile.customModelTexture += ".png";
		}

		if (ge instanceof Plant plant) {
			if (plant.customModelName == null || plant.customModelName.isEmpty())
				plant.customModelName = "Cross model";
		}

		if (ge instanceof Feature feature) {
			if (feature.generationStep == null || "RAW_GENERATION".equals(feature.generationStep.getUnmappedValue()))
				feature.generationStep = new GenerationStep(workspace, "UNDERGROUND_ORES");
			if (feature.generateCondition == null)
				feature.generateCondition = new Procedure(null);
			if (feature.featurexml == null || feature.featurexml.isEmpty()) {
				feature.featurexml = "<xml xmlns=\"https://developers.google.com/blockly/xml\"><block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\"><value name=\"feature\"><block type=\"feature_simple_block\"><value name=\"block\"><block type=\"blockstate_selector\"><mutation inputs=\"0\"/><field name=\"block\">minecraft:stone</field></block></value><field name=\"schedule_tick\">FALSE</field></block></value></block></xml>";
			}
		}

		if (ge instanceof Structure structure) {
			if (structure.generationStep == null || "RAW_GENERATION".equals(structure.generationStep.getUnmappedValue()))
				structure.generationStep = new GenerationStep(workspace, "SURFACE_STRUCTURES");
			if (structure.restrictionBiomes == null)
				structure.restrictionBiomes = new ArrayList<>();
			if (structure.ignoredBlocks == null)
				structure.ignoredBlocks = new ArrayList<>();
			if (structure.terrainAdaptation == null)
				structure.terrainAdaptation = "beard_box";
			if (structure.surfaceDetectionType == null)
				structure.surfaceDetectionType = "WORLD_SURFACE_WG";
			if (structure.startHeightProviderType == null)
				structure.startHeightProviderType = "uniform";
			if (structure.projection == null)
				structure.projection = "rigid";
			if (structure.structure == null)
				structure.structure = "";
		}

		if (ge instanceof Command command) {
			if (command.commandName == null || command.commandName.isEmpty())
				command.commandName = elementName.toLowerCase(Locale.ROOT);
			else
				command.commandName = command.commandName.toLowerCase(Locale.ROOT);
			if (command.type == null || command.type.isEmpty())
				command.type = "STANDARD";
			if (command.permissionLevel == null || command.permissionLevel.isEmpty())
				command.permissionLevel = "4";
			if (command.argsxml == null || command.argsxml.isEmpty())
				command.argsxml = "<xml xmlns=\"https://developers.google.com/blockly/xml\"><block type=\"args_start\" deletable=\"false\" x=\"40\" y=\"40\"><next><block type=\"call_procedure\"><field name=\"procedure\"></field></block></next></block></xml>";
		}

		if (ge instanceof Painting painting) {
			if (painting.title == null || painting.title.isEmpty())
				painting.title = elementName;
			if (painting.author == null || painting.author.isEmpty())
				painting.author = workspace.getWorkspaceSettings().getAuthor();
			if (painting.width == 0)
				painting.width = 16;
			if (painting.height == 0)
				painting.height = 16;
		}

		if (ge instanceof BannerPattern banner) {
			if (banner.name == null || banner.name.isEmpty())
				banner.name = elementName.toLowerCase(Locale.ROOT);
		}

		if (ge instanceof DamageType damage) {
			if (damage.scaling == null || damage.scaling.isEmpty())
				damage.scaling = "never";
			if (damage.effects == null)
				damage.effects = "";
		}

		if (ge instanceof GameRule gameRule) {
			if (gameRule.type == null || gameRule.type.isEmpty())
				gameRule.type = "Boolean";
			if (gameRule.category == null || gameRule.category.isEmpty())
				gameRule.category = "MISC";
			if (gameRule.displayName == null || gameRule.displayName.isEmpty())
				gameRule.displayName = elementName;
			if (gameRule.description == null)
				gameRule.description = "";
		}

		if (ge instanceof LivingEntity living) {
			if (living.mobName == null || living.mobName.isEmpty())
				living.mobName = elementName;
			if (living.mobLabel == null || living.mobLabel.isEmpty())
				living.mobLabel = elementName;
			if (living.mobModelName == null || living.mobModelName.isEmpty())
				living.mobModelName = "Default";
			if (living.mobModelTexture == null || living.mobModelTexture.isEmpty())
				living.mobModelTexture = elementName.toLowerCase(Locale.ROOT) + "_texture";
			if (living.mobBehaviourType == null || living.mobBehaviourType.isEmpty())
				living.mobBehaviourType = "Creature";
			if (living.mobCreatureType == null || living.mobCreatureType.isEmpty())
				living.mobCreatureType = "UNDEFINED";
			if (living.bossBarColor == null)
				living.bossBarColor = "PURPLE";
			if (living.bossBarType == null)
				living.bossBarType = "PROGRESS";
			if (living.aiBase == null)
				living.aiBase = "Zombie";
			if (living.aixml == null || living.aixml.isEmpty()) {
				try {
					java.lang.reflect.Field f = LivingEntity.class.getDeclaredField("XML_BASE");
					f.setAccessible(true);
					living.aixml = (String) f.get(null);
				} catch (Exception e) {
					living.aixml = "";
				}
			}
		}

		if (ge instanceof Attribute attribute) {
			if (attribute.sentiment == null || attribute.sentiment.isEmpty())
				attribute.sentiment = "positive";
			if (attribute.entities == null)
				attribute.entities = new ArrayList<>();
		}

		if (ge instanceof KeyBinding key) {
			if (key.keyBindingName == null)
				key.keyBindingName = elementName;
			if (key.keyBindingCategoryKey == null)
				key.keyBindingCategoryKey = "key.categories.misc";
			if (key.triggerKey == null)
				key.triggerKey = new KeyButton(workspace, "UNKNOWN");
		}

		if (ge instanceof VillagerProfession prof) {
			if (prof.pointOfInterest == null || prof.pointOfInterest.getUnmappedValue().isEmpty())
				prof.pointOfInterest = new MItemBlock(workspace, "Blocks.CRAFTING_TABLE");
			if (prof.actionSound == null || prof.actionSound.getUnmappedValue().isEmpty())
				prof.actionSound = new Sound(workspace, "entity.villager.work_librarian");
			if (prof.professionTextureFile == null)
				prof.professionTextureFile = "";
			if (prof.zombifiedProfessionTextureFile == null)
				prof.zombifiedProfessionTextureFile = "";
			if (prof.hat == null)
				prof.hat = "None";
		}

		if (ge instanceof VillagerTrade trade) {
			if (trade.villagerProfession == null || trade.villagerProfession.getUnmappedValue().isEmpty())
				trade.villagerProfession = new ProfessionEntry(workspace, "ARMORER");
			if (trade.trades == null)
				trade.trades = new ArrayList<>();
		}

		if (ge instanceof PotionEffect effect) {
			if (effect.effectName == null || effect.effectName.isEmpty())
				effect.effectName = elementName;
			if (effect.mobEffectCategory == null)
				effect.mobEffectCategory = "NEUTRAL";
			if (effect.color == null)
				effect.color = new Color(0x6699ff);
			if (effect.particle == null || effect.particle.getUnmappedValue() == null
					|| effect.particle.getUnmappedValue().isEmpty())
				effect.particle = new ParticleEntry(workspace, "EXPLOSION_NORMAL");
			if (effect.onAddedSound == null || effect.onAddedSound.getUnmappedValue() == null
					|| effect.onAddedSound.getUnmappedValue().isEmpty())
				effect.onAddedSound = new Sound(workspace, "entity.villager.work_librarian");
			if (effect.modifiers == null)
				effect.modifiers = new ArrayList<>();
		}

		if (ge instanceof ArmorTrim trim) {
			if (trim.item == null || trim.item.getUnmappedValue() == null
					|| trim.item.getUnmappedValue().isEmpty())
				trim.item = new MItemBlock(workspace, "Items.IRON_INGOT");
			if (trim.name == null)
				trim.name = elementName.toLowerCase(Locale.ROOT);
			if (trim.armorTextureFile == null)
				trim.armorTextureFile = "";
		}

		if (ge instanceof ItemExtension ext) {
			if (ext.item == null)
				ext.item = new MItemBlock(workspace, "");
			if (ext.fuelPower == null)
				ext.fuelPower = new NumberProcedure(null, 0);
			if (ext.fuelSuccessCondition == null)
				ext.fuelSuccessCondition = new Procedure(null);
			if (ext.dispenseSuccessCondition == null)
				ext.dispenseSuccessCondition = new Procedure(null);
			if (ext.dispenseResultItemstack == null)
				ext.dispenseResultItemstack = new Procedure(null);
		}

		if (ge instanceof Overlay overlay) {
			if (overlay.components == null)
				overlay.components = new ArrayList<>();
			if (overlay.baseTexture == null)
				overlay.baseTexture = "";
			if (overlay.overlayTarget == null)
				overlay.overlayTarget = new ScreenEntry(workspace, "Ingame");
			if (overlay.displayCondition == null)
				overlay.displayCondition = new Procedure(null);
			if (overlay.gridSettings == null)
				overlay.gridSettings = new GridSettings();
		}

		if (ge instanceof GUI gui) {
			if (gui.components == null)
				gui.components = new ArrayList<>();
			if (gui.gridSettings == null)
				gui.gridSettings = new GridSettings();
			if (gui.onOpen == null)
				gui.onOpen = new Procedure(null);
			if (gui.onTick == null)
				gui.onTick = new Procedure(null);
			if (gui.onClosed == null)
				gui.onClosed = new Procedure(null);
		}

		if (ge instanceof SpecialEntity special) {
			if (special.name == null)
				special.name = elementName;
			if (special.rarity == null)
				special.rarity = "COMMON";
			if (special.creativeTabs == null)
				special.creativeTabs = new ArrayList<>();
			if (special.itemTexture == null)
				special.itemTexture = special.entityTexture;
		}
	}

	/**
	 * GEValidator sometimes resets mappable fields to the first datalist entry when no
	 * user value is supplied. Re-apply safe defaults for those fields unless the user
	 * explicitly provided them in the request.
	 */
	private void applyPostValidationDefaults(GeneratableElement ge, Map<String, Object> properties) {
		if (ge instanceof PotionEffect effect) {
			if (effect.particle == null || effect.particle.getUnmappedValue() == null
					|| effect.particle.getUnmappedValue().isEmpty())
				effect.particle = new ParticleEntry(workspace, "EXPLOSION_NORMAL");
			if (effect.onAddedSound == null || effect.onAddedSound.getUnmappedValue() == null
					|| effect.onAddedSound.getUnmappedValue().isEmpty())
				effect.onAddedSound = new Sound(workspace, "entity.villager.work_librarian");
		}
		if (ge instanceof Feature feature) {
			if (!properties.containsKey("generationStep")) {
				feature.generationStep = new GenerationStep(workspace, "UNDERGROUND_ORES");
			}
			if (!properties.containsKey("featurexml") && (feature.featurexml == null || feature.featurexml.isEmpty())) {
				feature.featurexml = "<xml xmlns=\"https://developers.google.com/blockly/xml\"><block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\"><value name=\"feature\"><block type=\"feature_simple_block\"><value name=\"block\"><block type=\"blockstate_selector\"><mutation inputs=\"0\"/><field name=\"block\">minecraft:stone</field></block></value><field name=\"schedule_tick\">FALSE</field></block></value></block></xml>";
			}
		}
		if (ge instanceof Structure structure) {
			if (!properties.containsKey("generationStep")) {
				structure.generationStep = new GenerationStep(workspace, "SURFACE_STRUCTURES");
			}
		}
	}

	private boolean applySpecialProperty(GeneratableElement ge, String key, Object value) {
		String lower = key.toLowerCase(Locale.ROOT);

		if ("texture".equals(lower)) {
			if (ge instanceof Block block)
				applyBlockSingleTexture(block, value);
			else if (ge instanceof Armor armor)
				applyArmorTextures(armor, value);
			else
				applyGenericTexture(ge, value);
			return true;
		}

		if ("textures".equals(lower) && ge instanceof Block block && value instanceof Map) {
			@SuppressWarnings("unchecked")
			Map<String, Object> map = (Map<String, Object>) value;
			applyBlockTextureMap(block, map);
			return true;
		}

		if ("glow".equals(lower) || "hasgloweffect".equals(lower) || "glowcondition".equals(lower)) {
			setGlowCondition(ge, value);
			return true;
		}

		if ("renderType".equalsIgnoreCase(key) && ge instanceof Block block) {
			block.renderType = parseRenderType(value);
			return true;
		}

		if ("luminance".equalsIgnoreCase(key) && ge instanceof Block block) {
			block.luminance = convertNumberProcedure(value);
			return true;
		}

		if ("isOpaque".equalsIgnoreCase(key) && ge instanceof Block block) {
			boolean opaque = toBoolean(value);
			block.hasTransparency = !opaque;
			block.lightOpacity = opaque ? 15 : 0;
			return true;
		}

		if ("isFlammable".equalsIgnoreCase(key) && ge instanceof Block block) {
			boolean flammable = toBoolean(value);
			block.flammability = flammable ? 5 : 0;
			block.fireSpreadSpeed = flammable ? 5 : 0;
			return true;
		}

		if ("isCollideable".equalsIgnoreCase(key) && ge instanceof Block block) {
			block.isNotColidable = !toBoolean(value);
			return true;
		}

		if ("drops".equalsIgnoreCase(key) && ge instanceof Block block) {
			applyBlockDrops(block, value);
			return true;
		}

		if ("creativeTab".equalsIgnoreCase(key) || "creativeTabs".equalsIgnoreCase(key)) {
			setCreativeTabs(ge, value);
			return true;
		}

		if ("toolClass".equalsIgnoreCase(key)) {
			if (ge instanceof Tool tool) {
				tool.toolType = normalizeToolType(toString(value));
				return true;
			}
			if (ge instanceof Block block) {
				block.destroyTool = normalizeDestroyTool(toString(value));
				return true;
			}
		}

		if ("toolLevel".equalsIgnoreCase(key) && ge instanceof Block block) {
			block.vanillaToolTier = toString(value).toUpperCase(Locale.ROOT);
			block.requiresCorrectTool = !block.vanillaToolTier.isEmpty();
			return true;
		}

		if ("material".equalsIgnoreCase(key) && ge instanceof Tool tool) {
			tool.blockDropsTier = toString(value).toUpperCase(Locale.ROOT);
			return true;
		}

		if ("repairMaterial".equalsIgnoreCase(key) && (ge instanceof Tool || ge instanceof net.mcreator.element.types.Item)) {
			setRepairItems(ge, value);
			return true;
		}

		if ("attackDamage".equalsIgnoreCase(key) || "damage".equalsIgnoreCase(key)) {
			if (ge instanceof Tool tool) {
				tool.damageVsEntity = toDouble(value);
				return true;
			}
			if (ge instanceof net.mcreator.element.types.Item item) {
				item.damageVsEntity = toDouble(value);
				return true;
			}
		}

		if ("attackSpeed".equalsIgnoreCase(key) && ge instanceof Tool tool) {
			tool.attackSpeed = toDouble(value);
			return true;
		}

		if ("durability".equalsIgnoreCase(key)) {
			if (ge instanceof Tool tool) {
				tool.usageCount = toInt(value);
				return true;
			}
		}

		if ("armorValues".equalsIgnoreCase(key) && ge instanceof Armor armor && value instanceof List) {
			@SuppressWarnings("unchecked")
			List<Object> values = (List<Object>) value;
			applyArmorValues(armor, values);
			return true;
		}

		if ("recipeType".equalsIgnoreCase(key) && ge instanceof Recipe recipe) {
			normalizeAndSetRecipeType(recipe, value);
			return true;
		}

		if (("inputs".equalsIgnoreCase(key) || "output".equalsIgnoreCase(key)) && ge instanceof Recipe recipe) {
			// handled in preProcess, but also allow standalone
			Object inputs = "inputs".equalsIgnoreCase(key) ? value : null;
			Object output = "output".equalsIgnoreCase(key) ? value : null;
			applyRecipeInputsAndOutputs(recipe, inputs, output);
			return true;
		}

		if ("pools".equalsIgnoreCase(key) && ge instanceof LootTable lootTable && value instanceof List<?>) {
			lootTable.pools = parseLootPools((List<?>) value);
			return true;
		}

		return false;
	}

	private void applyBlockRenderType(Block block, Object value) {
		if (value instanceof Number n) {
			block.renderType = n.intValue();
			return;
		}

		String s = String.valueOf(value).toLowerCase(Locale.ROOT).replace(" ", "_").replace("-", "_");
		if (BLOCK_RENDER_TYPES.containsKey(s)) {
			block.renderType = BLOCK_RENDER_TYPES.get(s);
		} else if (s.matches("\\d+")) {
			block.renderType = Integer.parseInt(s);
		} else {
			block.renderType = 10;
		}

		switch (s) {
			case "solid" -> {
				block.hasTransparency = false;
				block.transparencyType = "SOLID";
			}
			case "cutout" -> {
				block.hasTransparency = true;
				block.transparencyType = "CUTOUT";
			}
			case "cutout_mipped" -> {
				block.hasTransparency = true;
				block.transparencyType = "CUTOUT_MIPPED";
			}
			case "translucent" -> {
				block.hasTransparency = true;
				block.transparencyType = "TRANSLUCENT";
			}
			case "cross", "tinted_cross", "crop", "flower_pot", "tinted_flower_pot" -> {
				block.hasTransparency = true;
				block.transparencyType = "CUTOUT";
			}
			case "grass", "leaves" -> {
				block.hasTransparency = true;
				block.transparencyType = "CUTOUT_MIPPED";
			}
			case "json", "custom", "obj", "java" -> {
				if (block.transparencyType == null || block.transparencyType.isEmpty()) {
					block.transparencyType = block.hasTransparency ? "CUTOUT" : "SOLID";
				}
			}
		}
	}

	private void applyBlockSingleTexture(Block block, Object value) {
		TextureHolder holder = toTextureHolder(value, TextureType.BLOCK);
		setField(block, "texture", holder);
		setField(block, "textureTop", holder);
		setField(block, "textureLeft", holder);
		setField(block, "textureFront", holder);
		setField(block, "textureRight", holder);
		setField(block, "textureBack", holder);
		setField(block, "particleTexture", holder);
	}

	private void applyBlockTextureMap(Block block, Map<String, Object> map) {
		TextureHolder defaultHolder = null;
		if (map.containsKey("all") || map.containsKey("default")) {
			Object v = map.containsKey("all") ? map.get("all") : map.get("default");
			defaultHolder = toTextureHolder(v, TextureType.BLOCK);
			applyBlockSingleTexture(block, defaultHolder);
		}

		setIfPresent(block, map, "bottom", "texture", TextureType.BLOCK);
		setIfPresent(block, map, "top", "textureTop", TextureType.BLOCK);
		setIfPresent(block, map, "left", "textureLeft", TextureType.BLOCK);
		setIfPresent(block, map, "front", "textureFront", TextureType.BLOCK);
		setIfPresent(block, map, "right", "textureRight", TextureType.BLOCK);
		setIfPresent(block, map, "back", "textureBack", TextureType.BLOCK);
		if (map.containsKey("side")) {
			TextureHolder side = toTextureHolder(map.get("side"), TextureType.BLOCK);
			setField(block, "textureLeft", side);
			setField(block, "textureFront", side);
			setField(block, "textureRight", side);
			setField(block, "textureBack", side);
		}
		setIfPresent(block, map, "particle", "particleTexture", TextureType.BLOCK);
		setIfPresent(block, map, "item", "itemTexture", TextureType.ITEM);

		if (block.texture == null || block.texture.isEmpty()) {
			TextureHolder fallback = null;
			for (String key : List.of("bottom", "top", "side", "front", "back", "left", "right", "all", "default")) {
				if (map.containsKey(key)) {
					fallback = toTextureHolder(map.get(key), TextureType.BLOCK);
					break;
				}
			}
			if (fallback == null) fallback = toTextureHolder(elementName + "_texture", TextureType.BLOCK);
			setField(block, "texture", fallback);
		}
	}

	private void setIfPresent(Block block, Map<String, Object> map, String key, String fieldName, TextureType type) {
		if (map.containsKey(key)) {
			setField(block, fieldName, toTextureHolder(map.get(key), type));
		}
	}

	private void applyGenericTexture(GeneratableElement ge, Object value) {
		TextureType type = getTextureTypeForField(ge.getClass(), "texture", TextureType.ITEM);
		setField(ge, "texture", toTextureHolder(value, type));
	}

	private void applyArmorTextures(Armor armor, Object value) {
		String textureName;
		if (value instanceof String s) {
			textureName = sanitizeTextureName(s);
		} else if (value instanceof Map<?, ?> map) {
			Object base = map.get("base");
			if (base == null)
				base = map.get("layer");
			if (base == null)
				base = elementName;
			textureName = sanitizeTextureName(String.valueOf(base));
			applyArmorPieceTextures(armor, map);
		} else {
			textureName = elementName;
		}

		armor.armorTextureFile = textureName;

		if (!(value instanceof Map<?, ?>)) {
			TextureHolder holder = toTextureHolder(value, TextureType.ITEM);
			setField(armor, "textureHelmet", holder);
			setField(armor, "textureBody", holder);
			setField(armor, "textureLeggings", holder);
			setField(armor, "textureBoots", holder);
			armor.enableHelmet = true;
			armor.enableBody = true;
			armor.enableLeggings = true;
			armor.enableBoots = true;
		}
	}

	private void applyArmorPieceTextures(Armor armor, Map<?, ?> map) {
		if (map.containsKey("helmet")) {
			setField(armor, "textureHelmet", toTextureHolder(map.get("helmet"), TextureType.ITEM));
			armor.enableHelmet = true;
		}
		if (map.containsKey("body") || map.containsKey("chestplate")) {
			Object v = map.containsKey("body") ? map.get("body") : map.get("chestplate");
			setField(armor, "textureBody", toTextureHolder(v, TextureType.ITEM));
			armor.enableBody = true;
		}
		if (map.containsKey("leggings")) {
			setField(armor, "textureLeggings", toTextureHolder(map.get("leggings"), TextureType.ITEM));
			armor.enableLeggings = true;
		}
		if (map.containsKey("boots")) {
			setField(armor, "textureBoots", toTextureHolder(map.get("boots"), TextureType.ITEM));
			armor.enableBoots = true;
		}
	}

	private void applyArmorPreset(Armor armor, String material, Map<String, Object> properties) {
		if (!ARMOR_PRESET_DURABILITY.containsKey(material))
			return;

		Set<String> lowerKeys = new HashSet<>();
		for (String k : properties.keySet())
			lowerKeys.add(k.toLowerCase(Locale.ROOT));

		if (!lowerKeys.contains("durability") && !lowerKeys.contains("maxdamage"))
			armor.maxDamage = ARMOR_PRESET_DURABILITY.get(material);
		if (!lowerKeys.contains("armordurability") && !lowerKeys.contains("damagevaluehelmet")) {
			int[] values = ARMOR_PRESET_VALUES.get(material);
			armor.damageValueHelmet = values[0];
			armor.damageValueBody = values[1];
			armor.damageValueLeggings = values[2];
			armor.damageValueBoots = values[3];
		}
		if (!lowerKeys.contains("enchantability"))
			armor.enchantability = ARMOR_PRESET_ENCHANTABILITY.get(material);
		if (!lowerKeys.contains("toughness"))
			armor.toughness = ARMOR_PRESET_TOUGHNESS.get(material);
		if (!lowerKeys.contains("knockbackresistance"))
			armor.knockbackResistance = ARMOR_PRESET_KNOCKBACK.get(material);
	}

	private void applyArmorValues(Armor armor, List<Object> values) {
		if (values.size() >= 1)
			armor.damageValueHelmet = toInt(values.get(0));
		if (values.size() >= 2)
			armor.damageValueBody = toInt(values.get(1));
		if (values.size() >= 3)
			armor.damageValueLeggings = toInt(values.get(2));
		if (values.size() >= 4)
			armor.damageValueBoots = toInt(values.get(3));
	}

	private void setGlowCondition(GeneratableElement ge, Object value) {
		LogicProcedure glow;
		if (value instanceof Boolean b) {
			glow = new LogicProcedure(null, b);
		} else if (value instanceof String s) {
			if (s.isEmpty())
				glow = new LogicProcedure(null, false);
			else
				glow = new LogicProcedure(s, false);
		} else if (value instanceof Map<?, ?> map) {
			String name = map.containsKey("procedure") ? String.valueOf(map.get("procedure")) : null;
			Object fixedValue = map.get("fixedValue");
			boolean fixed = fixedValue instanceof Boolean ? (Boolean) fixedValue : false;
			glow = new LogicProcedure(name, fixed);
		} else {
			glow = new LogicProcedure(null, toBoolean(value));
		}

		String[] possibleFields = { "glowCondition", "helmetGlowCondition", "bodyGlowCondition", "leggingsGlowCondition", "bootsGlowCondition" };
		for (String f : possibleFields) {
			Field field = findField(ge.getClass(), f);
			if (field != null && field.getType() == LogicProcedure.class) {
				try {
					field.setAccessible(true);
					field.set(ge, glow);
				} catch (IllegalAccessException ignored) {
				}
			}
		}
	}

	private void setCreativeTabs(GeneratableElement ge, Object value) {
		List<TabEntry> tabs = new ArrayList<>();
		if (value instanceof String s) {
			if (!s.isEmpty())
				tabs.add(new TabEntry(workspace, normalizeCreativeTab(s)));
		} else if (value instanceof List<?> list) {
			for (Object o : list) {
				if (o != null && !String.valueOf(o).isEmpty())
					tabs.add(new TabEntry(workspace, normalizeCreativeTab(String.valueOf(o))));
			}
		}
		setField(ge, "creativeTabs", tabs);
	}

	private String normalizeCreativeTab(String s) {
		// Custom tab references are CUSTOM:<Name> and must keep mixed case.
		if (s.startsWith("CUSTOM:") || s.startsWith("custom:"))
			return s;
		s = s.toUpperCase(Locale.ROOT);
		if (s.startsWith("TAB_"))
			s = s.substring(4);
		if (s.startsWith("ITEMGROUP."))
			s = s.substring(10);
		return s;
	}

	private void setRepairItems(GeneratableElement ge, Object value) {
		List<MItemBlock> items = new ArrayList<>();
		if (value instanceof String s) {
			if (!s.isEmpty())
				items.add(toMItemBlock(s));
		} else if (value instanceof List<?> list) {
			for (Object o : list) {
				if (o != null && !String.valueOf(o).isEmpty())
					items.add(toMItemBlock(o));
			}
		}
		setField(ge, "repairItems", items);
	}

	private void applyBlockDrops(Block block, Object value) {
		if (value instanceof String s) {
			block.customDrop = toMItemBlock(s);
			block.dropAmount = 1;
		} else if (value instanceof Map<?, ?> map) {
			Object item = map.get("item");
			if (item != null) {
				block.customDrop = toMItemBlock(item);
				Object count = map.get("count");
				block.dropAmount = count != null ? toInt(count) : 1;
			}
		}
	}

	private void normalizeAndSetRecipeType(Recipe recipe, Object value) {
		String rt = String.valueOf(value).toLowerCase(Locale.ROOT);
		switch (rt) {
			case "shaped" -> {
				recipe.recipeType = "Crafting";
				recipe.recipeShapeless = false;
			}
			case "shapeless" -> {
				recipe.recipeType = "Crafting";
				recipe.recipeShapeless = true;
			}
			case "smelting" -> recipe.recipeType = "Smelting";
			case "blasting" -> recipe.recipeType = "Blasting";
			case "smoking" -> recipe.recipeType = "Smoking";
			case "campfire", "campfire_cooking" -> recipe.recipeType = "Campfire cooking";
			case "stonecutting", "stone_cutting" -> recipe.recipeType = "Stone cutting";
			case "smithing" -> recipe.recipeType = "Smithing";
			case "brewing" -> recipe.recipeType = "Brewing";
			default -> recipe.recipeType = String.valueOf(value);
		}
	}

	private void applyRecipeInputsAndOutputs(Recipe recipe, Object inputs, Object output) {
		MItemBlock outItem = toMItemBlock(output);
		int outCount = 1;
		if (output instanceof Map<?, ?> map) {
			Object count = map.get("count");
			if (count != null)
				outCount = toInt(count);
		}

		String rt = recipe.recipeType == null ? "Crafting" : recipe.recipeType;

		switch (rt) {
			case "Crafting" -> {
				recipe.recipeReturnStack = outItem;
				recipe.recipeRetstackSize = outCount;
				if (inputs instanceof List<?> list) {
					MItemBlock[] slots = new MItemBlock[9];
					Arrays.fill(slots, new MItemBlock(workspace, ""));
					for (int i = 0; i < Math.min(list.size(), 9); i++) {
						slots[i] = toMItemBlock(list.get(i));
					}
					recipe.recipeSlots = slots;
				}
			}
			case "Smelting" -> {
				recipe.smeltingInputStack = toMItemBlock(inputs);
				recipe.smeltingReturnStack = outItem;
				recipe.recipeRetstackSize = outCount;
			}
			case "Blasting" -> {
				recipe.blastingInputStack = toMItemBlock(inputs);
				recipe.blastingReturnStack = outItem;
			}
			case "Smoking" -> {
				recipe.smokingInputStack = toMItemBlock(inputs);
				recipe.smokingReturnStack = outItem;
			}
			case "Campfire cooking" -> {
				recipe.campfireCookingInputStack = toMItemBlock(inputs);
				recipe.campfireCookingReturnStack = outItem;
			}
			case "Stone cutting" -> {
				recipe.stoneCuttingInputStack = toMItemBlock(inputs);
				recipe.stoneCuttingReturnStack = outItem;
			}
			case "Smithing" -> {
				if (inputs instanceof List<?> list && list.size() >= 2) {
					recipe.smithingInputStack = toMItemBlock(list.get(0));
					recipe.smithingInputAdditionStack = toMItemBlock(list.get(1));
					if (list.size() >= 3)
						recipe.smithingInputTemplateStack = toMItemBlock(list.get(2));
				}
				recipe.smithingReturnStack = outItem;
			}
			case "Brewing" -> {
				if (inputs instanceof List<?> list && list.size() >= 2) {
					recipe.brewingInputStack = toMItemBlock(list.get(0));
					recipe.brewingIngredientStack = toMItemBlock(list.get(1));
				}
				recipe.brewingReturnStack = outItem;
			}
		}
	}

	private List<LootTable.Pool> parseLootPools(List<?> source) {
		List<LootTable.Pool> pools = new ArrayList<>();
		for (Object o : source) {
			if (!(o instanceof Map<?, ?> map))
				continue;
			LootTable.Pool pool = new LootTable.Pool();
			Object rolls = map.get("rolls");
			if (rolls instanceof Number n) {
				pool.minrolls = n.intValue();
				pool.maxrolls = n.intValue();
			} else if (rolls instanceof Map<?, ?> rm) {
				pool.minrolls = toInt(rm.get("min"), 1);
				pool.maxrolls = toInt(rm.get("max"), 1);
			}
			Object bonus = map.get("bonusRolls");
			if (bonus instanceof Number n) {
				pool.minbonusrolls = n.intValue();
				pool.maxbonusrolls = n.intValue();
				pool.hasbonusrolls = true;
			} else if (bonus instanceof Map<?, ?> bm) {
				pool.minbonusrolls = toInt(bm.get("min"), 0);
				pool.maxbonusrolls = toInt(bm.get("max"), 0);
				pool.hasbonusrolls = true;
			}
			pool.entries = parseLootEntries(map.get("entries"));
			pools.add(pool);
		}
		return pools;
	}

	private List<LootTable.Pool.Entry> parseLootEntries(Object entriesObj) {
		List<LootTable.Pool.Entry> entries = new ArrayList<>();
		if (!(entriesObj instanceof List<?> list))
			return entries;
		for (Object o : list) {
			if (!(o instanceof Map<?, ?> map))
				continue;
			LootTable.Pool.Entry entry = new LootTable.Pool.Entry();
			if (map.containsKey("type"))
				entry.type = toString(map.get("type"));
			Object item = map.containsKey("item") ? map.get("item") : map.get("name");
			if (item != null)
				entry.item = toMItemBlock(item);
			if (map.containsKey("weight"))
				entry.weight = toInt(map.get("weight"), 1);
			if (map.containsKey("minCount"))
				entry.minCount = toInt(map.get("minCount"), 1);
			if (map.containsKey("maxCount"))
				entry.maxCount = toInt(map.get("maxCount"), 1);
			entries.add(entry);
		}
		return entries;
	}

	private String resolveAlias(String elementType, String key) {
		Map<String, String> map = ALIASES.get(elementType.toLowerCase(Locale.ROOT));
		if (map == null)
			return null;
		for (Map.Entry<String, String> entry : map.entrySet()) {
			if (entry.getKey().equalsIgnoreCase(key))
				return entry.getValue();
		}
		return null;
	}

	private Field findField(Class<?> clazz, String name) {
		Class<?> current = clazz;
		while (current != null && current != Object.class) {
			for (Field f : current.getDeclaredFields()) {
				if (f.getName().equalsIgnoreCase(name))
					return f;
			}
			current = current.getSuperclass();
		}
		return null;
	}

	private void setField(GeneratableElement ge, String fieldName, Object value) {
		try {
			Field f = findField(ge.getClass(), fieldName);
			if (f != null) {
				f.setAccessible(true);
				f.set(ge, value);
			}
		} catch (Exception e) {
			LOG.warn("Could not set field {}: {}", fieldName, e.getMessage());
		}
	}

	/**
	 * Converts one JSON value to the exact type expected by an MCreator field.
	 *
	 * <p>Reflection supplies the target type. The conversions are intentionally
	 * permissive at the outer boundary (numbers and booleans may arrive as
	 * strings) but become stricter for domain objects whose wrong representation
	 * would generate broken mods, such as procedures, texture holders, mapped
	 * registry entries, and blockstates.</p>
	 */
	private Object convertValue(Field field, Object value) throws Exception {
		if (value == null)
			return null;

		Class<?> type = field.getType();

		if (type == String.class) {
			String stringValue = String.valueOf(value);
			if (field.getDeclaringClass() == Dimension.class) {
				if ("worldGenType".equals(field.getName()))
					return normalizeDimensionWorldGenType(stringValue);
				if ("skyType".equals(field.getName()))
					return stringValue.trim().toUpperCase(Locale.ROOT);
				if ("defaultEffects".equals(field.getName()))
					return normalizeDimensionEffects(stringValue);
			}
			return stringValue;
		}

		if (type == int.class || type == Integer.class) {
			if (field.getDeclaringClass() == Block.class && "renderType".equals(field.getName()))
				return parseRenderType(value);
			if (field.getDeclaringClass() == Block.class && "rotationMode".equals(field.getName()))
				return parseRotationMode(value);
			return toInt(value);
		}
		if (type == long.class || type == Long.class)
			return (long) toDouble(value);
		if (type == short.class || type == Short.class)
			return (short) toInt(value);
		if (type == byte.class || type == Byte.class)
			return (byte) toInt(value);
		if (type == float.class || type == Float.class)
			return (float) toDouble(value);
		if (type == double.class || type == Double.class)
			return toDouble(value);
		if (type == boolean.class || type == Boolean.class)
			return toBoolean(value);

		if (Color.class.isAssignableFrom(type))
			return toColor(value);

		if (TextureHolder.class.isAssignableFrom(type)) {
			TextureType textureType = getTextureTypeForField(field);
			return toTextureHolder(value, textureType);
		}

		if (MappableElement.class.isAssignableFrom(type)) {
			return toMappableElement(type, value);
		}

		if (Procedure.class.isAssignableFrom(type) || RetvalProcedure.class.isAssignableFrom(type)) {
			return toProcedure(field.getType(), value);
		}

		if (type.isArray()) {
			return toArray(type.getComponentType(), value);
		}

		if (List.class.isAssignableFrom(type)) {
			return toList(field, value);
		}

		if (Map.class.isAssignableFrom(type)) {
			return toMap(field, value);
		}

		LOG.warn("Unsupported field type {} for {}", type.getName(), field.getName());
		return null;
	}

	private TextureHolder toTextureHolder(Object value, TextureType type) {
		if (value == null)
			return new TextureHolder(workspace, "mcp_placeholder");

		String textureName;
		if (value instanceof String s) {
			textureName = s;
		} else if (value instanceof Map<?, ?> map) {
			Object nameObj = map.get("name");
			if (nameObj == null)
				nameObj = map.get("path");
			if (nameObj == null)
				nameObj = "mcp_placeholder";
			textureName = String.valueOf(nameObj);
		} else {
			textureName = String.valueOf(value);
		}

		if (looksLikeFilePath(textureName)) {
			Path source = Path.of(textureName);
			if (Files.exists(source)) {
				String name = sanitizeTextureName(source.getFileName().toString());
				File targetDir = workspace.getFolderManager().getTexturesFolder(type);
				if (targetDir != null) {
					targetDir.mkdirs();
					Path target = targetDir.toPath().resolve(name + ".png");
					try {
						Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
						return new TextureHolder(workspace, name);
					} catch (Exception e) {
						LOG.warn("Failed to copy texture {}: {}", textureName, e.getMessage());
					}
				}
			}
		}

		textureName = sanitizeTextureName(textureName);
		ensurePlaceholderTexture(type, textureName);
		return new TextureHolder(workspace, textureName);
	}

	private String normalizeDimensionWorldGenType(String value) {
		String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replace('_', '-');
		return switch (normalized) {
			case "normal", "overworld" -> "Normal world gen";
			case "nether", "the-nether" -> "Nether like gen";
			case "end", "the-end" -> "End like gen";
			default -> value;
		};
	}

	private String normalizeDimensionEffects(String value) {
		String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replace('-', '_');
		return switch (normalized) {
			case "end" -> "the_end";
			case "nether" -> "the_nether";
			default -> normalized.isEmpty() ? value : normalized;
		};
	}

	/**
	 * Normalizes user-friendly biome input to the key MCreator expects.
	 *
	 * <p>Custom workspace biomes must use {@code CUSTOM:<name>}. Vanilla input may
	 * use modern registry IDs such as {@code minecraft:snowy_plains}, while
	 * MCreator datalists still use legacy keys such as {@code snowy_tundra}. The
	 * active generator mapping is therefore searched in reverse; hard-coding that
	 * translation would break when generator mappings change.</p>
	 */
	private String normalizeBiomeReference(String value) {
		String biome = value == null ? "" : value.trim();
		if (biome.startsWith("CUSTOM:"))
			return biome;
		String nameOnly = biome.contains(":") ? biome.substring(biome.indexOf(':') + 1) : biome;
		ModElement modElement = workspace.getModElementByName(nameOnly);
		if (modElement != null && "biome".equalsIgnoreCase(modElement.getType().getRegistryName()))
			return "CUSTOM:" + modElement.getName();

		String lookup = biome.startsWith("minecraft:") ? nameOnly : biome;
		try {
			Map<?, ?> mapping = workspace.getGenerator().getMappings().getMapping("biomes");
			if (mapping != null) {
				if (mapping.containsKey(lookup))
					return lookup;
				for (Map.Entry<?, ?> entry : mapping.entrySet()) {
					if (!(entry.getKey() instanceof String mcreatorKey) || mcreatorKey.startsWith("_")
							|| !(entry.getValue() instanceof String mappedValue))
						continue;
					String mappedNameOnly = mappedValue.contains(":")
							? mappedValue.substring(mappedValue.indexOf(':') + 1) : mappedValue;
					if (lookup.equals(mappedValue) || lookup.equals(mappedNameOnly))
						return mcreatorKey;
				}
			}
		} catch (Exception e) {
			LOG.debug("Unable to reverse-map biome reference '{}': {}", lookup, e.getMessage());
		}
		return lookup;
	}

	private MappableElement toMappableElement(Class<?> type, Object value) {
		String s = String.valueOf(value);
		try {
			if (type.getSimpleName().equals("MItemBlock"))
				return toMItemBlock(value);

			Constructor<?> ctor = type.getDeclaredConstructor(Workspace.class, String.class);
			ctor.setAccessible(true);
			String simple = type.getSimpleName();
			if ("BiomeEntry".equals(simple))
				s = normalizeBiomeReference(s);
			if ("StepSound".equals(simple) || "GenerationStep".equals(simple) || "ProfessionEntry".equals(simple)
					|| "AttributeEntry".equals(simple) || "EquipmentSlotEntry".equals(simple)
					|| "ParticleEntry".equals(simple) || "EffectEntry".equals(simple) || "KeyButton".equals(simple)) {
				s = s.toUpperCase(Locale.ROOT);
			}
			if ("TabEntry".equals(simple) && !s.contains(":")) {
				s = normalizeCreativeTab(s);
			}
			return (MappableElement) ctor.newInstance(workspace, s);
		} catch (Exception e) {
			LOG.warn("Could not create {} from '{}': {}", type.getSimpleName(), s, e.getMessage());
			return null;
		}
	}

	private Procedure toProcedure(Class<?> type, Object value) {
		try {
			if (value == null) {
				return createDefaultProcedure(type, null);
			}
			if (value instanceof String s) {
				if (s.isEmpty())
					return createDefaultProcedure(type, null);
				return createDefaultProcedure(type, s);
			}
			if (value instanceof Map<?, ?> map) {
				Object procedureName = map.containsKey("procedure") ? map.get("procedure") : map.get("name");
				String name = procedureName != null ? String.valueOf(procedureName) : null;
				return createDefaultProcedure(type, name, map.get("fixedValue"));
			}
			if (type == LogicProcedure.class) {
				return new LogicProcedure(null, toBoolean(value));
			}
			if (type == NumberProcedure.class) {
				return new NumberProcedure(null, toDouble(value));
			}
			if (type == StringListProcedure.class && value instanceof List) {
				@SuppressWarnings("unchecked")
				List<String> list = ((List<Object>) value).stream().map(String::valueOf).toList();
				return new StringListProcedure(null, list);
			}
			return createDefaultProcedure(type, String.valueOf(value));
		} catch (Exception e) {
			LOG.warn("Could not create procedure of type {}: {}", type.getSimpleName(), e.getMessage());
			return null;
		}
	}

	private Procedure createDefaultProcedure(Class<?> type, String name) {
		return createDefaultProcedure(type, name, null);
	}

	private Procedure createDefaultProcedure(Class<?> type, String name, Object fixedValue) {
		try {
			if (type == Procedure.class || type == net.mcreator.element.parts.procedure.Procedure.class) {
				return new Procedure(name);
			}
			if (type == LogicProcedure.class) {
				return new LogicProcedure(name, fixedValue instanceof Boolean ? (Boolean) fixedValue : false);
			}
			if (type == NumberProcedure.class) {
				return new NumberProcedure(name, fixedValue instanceof Number ? ((Number) fixedValue).doubleValue() : 0.0);
			}
			if (type == StringListProcedure.class) {
				return new StringListProcedure(name, Collections.emptyList());
			}
			// Fallback for any RetvalProcedure subclass with (String, T) constructor
			for (Constructor<?> ctor : type.getDeclaredConstructors()) {
				ctor.setAccessible(true);
				Class<?>[] params = ctor.getParameterTypes();
				if (params.length == 2 && params[0] == String.class) {
					Object second = defaultProcedureReturnValue(params[1]);
					return (Procedure) ctor.newInstance(name, second);
				}
			}
			return new Procedure(name);
		} catch (Exception e) {
			LOG.warn("Could not create default procedure for {}: {}", type.getSimpleName(), e.getMessage());
			return null;
		}
	}

	private Object defaultProcedureReturnValue(Class<?> type) {
		if (type == double.class || type == Double.class)
			return 0.0;
		if (type == boolean.class || type == Boolean.class)
			return false;
		if (type == String.class)
			return "";
		if (type == List.class)
			return new ArrayList<String>();
		if (type == String[].class)
			return new String[0];
		return null;
	}

	private NumberProcedure convertNumberProcedure(Object value) {
		if (value instanceof Number n)
			return new NumberProcedure(null, n.doubleValue());
		if (value instanceof String s) {
			if (s.isEmpty())
				return new NumberProcedure(null, 0.0);
			try {
				return new NumberProcedure(null, Double.parseDouble(s));
			} catch (NumberFormatException e) {
				return new NumberProcedure(s, 0.0);
			}
		}
		if (value instanceof Map<?, ?> map) {
			String name = map.containsKey("procedure") ? String.valueOf(map.get("procedure")) : null;
			Object fixed = map.get("fixedValue");
			double v = fixed instanceof Number ? ((Number) fixed).doubleValue() : 0.0;
			return new NumberProcedure(name, v);
		}
		return new NumberProcedure(null, 0.0);
	}

	private Object toArray(Class<?> componentType, Object value) {
		List<Object> source;
		if (value instanceof List<?> list) {
			source = new ArrayList<>(list);
		} else if (value.getClass().isArray()) {
			source = new ArrayList<>();
			int len = Array.getLength(value);
			for (int i = 0; i < len; i++)
				source.add(Array.get(value, i));
		} else {
			source = List.of(value);
		}

		Object array = Array.newInstance(componentType, source.size());
		for (int i = 0; i < source.size(); i++) {
			Array.set(array, i, convertSimpleValue(componentType, source.get(i), null));
		}
		return array;
	}

	@SuppressWarnings("unchecked")
	private List<Object> toList(Field field, Object value) throws Exception {
		java.lang.reflect.Type genericType = field.getGenericType();
		Class<?> componentType = Object.class;
		if (genericType instanceof ParameterizedType pt) {
			java.lang.reflect.Type[] args = pt.getActualTypeArguments();
			if (args.length == 1 && args[0] instanceof Class<?>) {
				componentType = (Class<?>) args[0];
			}
		}

		List<Object> source;
		if (value instanceof List<?> list) {
			source = new ArrayList<>(list);
		} else if (value instanceof String s) {
			source = new ArrayList<>();
			source.add(s);
		} else if (value.getClass().isArray()) {
			source = new ArrayList<>();
			int len = Array.getLength(value);
			for (int i = 0; i < len; i++)
				source.add(Array.get(value, i));
		} else {
			source = List.of(value);
		}

		List<Object> result = new ArrayList<>();
		for (Object o : source) {
			Object converted = convertSimpleValue(componentType, o, field);
			if (converted != null || componentType == String.class)
				result.add(converted);
		}
		return result;
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> toMap(Field field, Object value) {
		if (!(value instanceof Map<?, ?> map))
			return null;

		java.lang.reflect.Type genericType = field.getGenericType();
		Class<?> keyType = String.class;
		Class<?> valueType = Object.class;
		if (genericType instanceof ParameterizedType pt) {
			java.lang.reflect.Type[] args = pt.getActualTypeArguments();
			if (args.length == 2) {
				if (args[0] instanceof Class<?>)
					keyType = (Class<?>) args[0];
				if (args[1] instanceof Class<?>)
					valueType = (Class<?>) args[1];
			}
		}

		Map<String, Object> result = new HashMap<>();
		for (Map.Entry<?, ?> entry : map.entrySet()) {
			String k = String.valueOf(entry.getKey());
			Object v = entry.getValue();
			if (valueType == Procedure.class || valueType == net.mcreator.element.parts.procedure.Procedure.class) {
				result.put(k, createDefaultProcedure(valueType, String.valueOf(v)));
			} else {
				result.put(k, convertSimpleValue(valueType, v, field));
			}
		}
		return result;
	}

	private Object convertSimpleValue(Class<?> type, Object value, Field field) {
		try {
			if (String.class.isAssignableFrom(type))
				return String.valueOf(value);
			if (type == int.class || type == Integer.class)
				return toInt(value);
			if (type == long.class || type == Long.class)
				return (long) toDouble(value);
			if (type == short.class || type == Short.class)
				return (short) toInt(value);
			if (type == byte.class || type == Byte.class)
				return (byte) toInt(value);
			if (type == float.class || type == Float.class)
				return (float) toDouble(value);
			if (type == double.class || type == Double.class)
				return toDouble(value);
			if (type == boolean.class || type == Boolean.class)
				return toBoolean(value);
			if (Color.class.isAssignableFrom(type))
				return toColor(value);
			if (MappableElement.class.isAssignableFrom(type))
				return toMappableElement(type, value);
			if (Procedure.class.isAssignableFrom(type))
				return toProcedure(type, value);
			if (TextureHolder.class.isAssignableFrom(type)) {
				TextureType textureType = field != null ? getTextureTypeForField(field) : TextureType.ITEM;
				return toTextureHolder(value, textureType);
			}
			LOG.warn("Unsupported list/map component type {}", type.getName());
			return null;
		} catch (Exception e) {
			LOG.warn("Could not convert value {} to {}: {}", value, type.getName(), e.getMessage());
			return null;
		}
	}

	private MItemBlock toMItemBlock(Object value) {
		String raw = "";
		if (value instanceof String s) {
			raw = s;
		} else if (value instanceof Map<?, ?> map) {
			Object item = map.get("item");
			if (item != null)
				raw = String.valueOf(item);
		} else if (value != null) {
			raw = String.valueOf(value);
		}
		return new MItemBlock(workspace, normalizeItemBlockReference(raw));
	}

	/**
	 * Converts a wildcard block datalist entry to the concrete subtype matching
	 * the wildcard's primary generator mapping.
	 *
	 * <p>Entries like {@code Blocks.QUARTZ_BLOCK} represent a family, not a single
	 * placeable block. Their numbered variants are also not ordered by the modern
	 * canonical block: {@code #0} is smooth quartz while {@code #3} is ordinary
	 * quartz. Comparing mapped values selects the intended subtype instead of
	 * assuming {@code #0}. Dimension generation needs a concrete blockstate; a
	 * wildcard otherwise falls back to air in generated JSON.</p>
	 */
	private MItemBlock concreteBlockStateReference(MItemBlock block) {
		if (block == null || block.isEmpty())
			return block;
		String value = block.getUnmappedValue();
		if (value.startsWith("CUSTOM:") || value.startsWith("TAG:"))
			return block;
		Map<String, DataListEntry> blocksitems = getBlocksItemsMap();
		DataListEntry entry = blocksitems.get(value);
		if (entry instanceof MCItem mcItem && !mcItem.hasNoSubtypes()) {
			String wildcardMappedValue = block.getMappedValue(0);
			for (int i = 0; i < 32; i++) {
				String subtypeValue = value + "#" + i;
				if (!blocksitems.containsKey(subtypeValue))
					continue;
				MItemBlock subtype = new MItemBlock(workspace, subtypeValue);
				if (wildcardMappedValue.equals(subtype.getMappedValue(0)))
					return subtype;
			}
		}
		return block;
	}

	/**
	 * Converts user input into an MCreator datalist item/block key where possible.
	 *
	 * <p>Accepted input includes existing datalist keys, workspace element names,
	 * vanilla paths such as {@code minecraft:stone}, and external namespaced IDs.
	 * Vanilla paths may initially resolve to wildcard family keys; dimension
	 * post-processing later chooses a concrete subtype only where generation
	 * requires one.</p>
	 */
	private String normalizeItemBlockReference(String value) {
		if (value == null || value.isEmpty())
			return "";

		// Already a custom or tag reference
		if (value.startsWith("CUSTOM:") || value.startsWith("TAG:"))
			return value;

		Map<String, DataListEntry> blocksitems = getBlocksItemsMap();

		// Direct datalist key
		if (blocksitems.containsKey(value))
			return value;

		// Try to resolve a custom workspace element by name (with or without namespace)
		String nameOnly = value;
		if (value.contains(":"))
			nameOnly = value.substring(value.indexOf(':') + 1);

		if (nameOnly.equalsIgnoreCase("air"))
			return "";

		// Try workspace element (custom mod item/block)
		ModElement modElement = workspace.getModElementByName(nameOnly);
		if (modElement == null) {
			// try with stripped underscores converted to CamelCase
			String camel = toCamelCase(nameOnly);
			modElement = workspace.getModElementByName(camel);
			if (modElement == null) {
				camel = toCamelCase(value.replace("_", " "));
				modElement = workspace.getModElementByName(camel);
			}
		}
		if (modElement != null) {
			String custom = "CUSTOM:" + modElement.getName();
			if (blocksitems.containsKey(custom))
				return custom;
			return custom;
		}

		// Resolve vanilla or external mod references
		String path = value;
		String namespace = null;
		if (path.contains(":")) {
			namespace = path.substring(0, path.indexOf(':'));
			path = path.substring(path.indexOf(':') + 1);
		}

		String upper = path.toUpperCase(Locale.ROOT).replace(".", "_");

		// Prefer item over block
		String itemKey = "Items." + upper;
		if (blocksitems.containsKey(itemKey))
			return itemKey;

		String blockKey = "Blocks." + upper;
		if (blocksitems.containsKey(blockKey))
			return blockKey;

		// Some items use dotted names in datalist (e.g. Items.OAK_LOG vs oak_log)
		for (String prefix : List.of("Items.", "Blocks.")) {
			for (Map.Entry<String, DataListEntry> entry : blocksitems.entrySet()) {
				String key = entry.getKey();
				if (!key.startsWith(prefix))
					continue;
				DataListEntry e = entry.getValue();
				String readable = e.getReadableName() != null ? e.getReadableName().toLowerCase(Locale.ROOT).replace(" ", "_") : "";
				String name = e.getName();
				if (path.equalsIgnoreCase(name) || path.equalsIgnoreCase(readable)
						|| path.equalsIgnoreCase(key.substring(prefix.length())))
					return key;
			}
		}

		// External mod or already namespaced reference; keep as-is
		if (namespace != null)
			return value;

		return value;
	}

	private String toCamelCase(String s) {
		if (s == null || s.isEmpty())
			return s;
		StringBuilder sb = new StringBuilder();
		boolean capitalize = true;
		for (char c : s.toCharArray()) {
			if (c == '_' || c == ' ' || c == '-') {
				capitalize = true;
			} else {
				sb.append(capitalize ? Character.toUpperCase(c) : c);
				capitalize = false;
			}
		}
		return sb.toString();
	}

	private Color toColor(Object value) {
		if (value instanceof Color c)
			return c;
		if (value instanceof Number n)
			return new Color(n.intValue(), true);
		String s = String.valueOf(value).trim();
		if (s.startsWith("#")) {
			if (s.length() == 7)
				return new Color(Integer.parseInt(s.substring(1), 16));
			if (s.length() == 9)
				return new Color((int) Long.parseLong(s.substring(1), 16), true);
		}
		if (s.startsWith("0x")) {
			s = s.substring(2);
			if (s.length() <= 6)
				return new Color(Integer.parseInt(s, 16));
			return new Color((int) Long.parseLong(s, 16), true);
		}
		if (value instanceof List<?> list && list.size() >= 3) {
			return new Color(toInt(list.get(0)), toInt(list.get(1)), toInt(list.get(2)));
		}
		try {
			return new Color(Integer.parseInt(s));
		} catch (NumberFormatException ignored) {
		}
		return Color.WHITE;
	}

	private int parseRenderType(Object value) {
		if (value instanceof Number n)
			return n.intValue();
		String s = String.valueOf(value).toLowerCase(Locale.ROOT);
		return BLOCK_RENDER_TYPES.getOrDefault(s, 10);
	}

	private int parseRotationMode(Object value) {
		if (value instanceof Number n)
			return n.intValue();
		String s = String.valueOf(value).toLowerCase(Locale.ROOT).replace(" ", "_");
		return switch (s) {
			case "none", "no", "0" -> 0;
			case "y_axis", "player_y_axis", "y", "facing", "1" -> 1;
			case "all_axis", "player_all_axis", "all", "2" -> 2;
			case "block_y_axis", "3" -> 3;
			case "block_all_axis", "4" -> 4;
			case "log", "5" -> 5;
			default -> toInt(value);
		};
	}

	private List<GUIComponent> parseGuiComponents(Object value) {
		try {
			Gson gson = new GsonBuilder().registerTypeAdapter(GUIComponent.class, new GUIComponent.GSONAdapter())
					.disableHtmlEscaping().setPrettyPrinting().setLenient().create();
			String json = gson.toJson(value);
			JsonElement element = JsonParser.parseString(json);
			if (element.isJsonArray()) {
				return gson.fromJson(element, new TypeToken<List<GUIComponent>>() {
				}.getType());
			}
			if (element.isJsonObject()) {
				GUIComponent single = gson.fromJson(element, GUIComponent.class);
				return new ArrayList<>(List.of(single));
			}
		} catch (Exception e) {
			LOG.warn("Could not parse GUI/Overlay components: {}", e.getMessage());
		}
		return new ArrayList<>();
	}

	/**
	 * Parses beginner-friendly HUD label definitions into MCreator Label components.
	 * Labels use MCreator's 427x240 WYSIWYG design coordinates, not raw screen pixels.
	 */
	private List<GUIComponent> parseHudLabels(Object value) {
		List<GUIComponent> parsed = new ArrayList<>();
		Set<String> usedNames = new HashSet<>();
		List<?> entries = asList(value);
		for (int i = 0; i < entries.size(); i++) {
			if (!(entries.get(i) instanceof Map<?, ?> map))
				continue;

			String text = toString(firstValue(map, "text", "value", "label", "title"));
			if (text.isBlank())
				text = "HUD";
			String name = componentName(firstValue(map, "name"), "label", i);
			String baseName = name;
			int suffix = 2;
			while (!usedNames.add(name))
				name = baseName + "_" + suffix++;
			int x = toInt(firstValue(map, "x"), 213);
			int y = toInt(firstValue(map, "y"), 10 + i * 10);
			Color color = toColor(firstValue(map, "color", "colour"));
			Object shadowValue = firstValue(map, "shadow", "hasShadow");
			boolean shadow = shadowValue == null || toBoolean(shadowValue);
			Procedure condition = procedureOption(firstValue(map, "condition", "displayCondition"));
			GUIComponent.AnchorPoint anchor = parseAnchor(firstValue(map, "anchor", "anchorPoint"),
					GUIComponent.AnchorPoint.TOP_CENTER);

			Label label = new Label(name, x, y, new StringProcedure(null, text), color, shadow, condition, anchor);
			Object centerValue = firstValue(map, "center", "centerHorizontally");
			if (centerValue != null && toBoolean(centerValue))
				label.x -= measureLabelWidth(label, text) / 2;
			parsed.add(label);
		}
		return parsed;
	}

	/**
	 * Measures a label when the WYSIWYG font is available. Outside the editor the
	 * font may not be initialized, so fall back to approximate Minecraft glyph widths.
	 */
	private int measureLabelWidth(Label label, String text) {
		try {
			int measured = label.getWidth(workspace);
			if (measured > 0)
				return measured;
		} catch (Exception e) {
			LOG.debug("Falling back to approximate HUD label width: {}", e.getMessage());
		}

		int width = 0;
		for (char c : text.toCharArray()) {
			if (c == ' ')
				width += 4;
			else if ("iIljft.,:;!'".indexOf(c) >= 0)
				width += 3;
			else
				width += 6;
		}
		return width;
	}

	/**
	 * Parses beginner-friendly HUD image definitions into MCreator Image components.
	 * Texture names refer to screen textures already imported into the workspace.
	 */
	private List<GUIComponent> parseHudImages(Object value) {
		List<GUIComponent> parsed = new ArrayList<>();
		List<?> entries = asList(value);
		for (int i = 0; i < entries.size(); i++) {
			if (!(entries.get(i) instanceof Map<?, ?> map))
				continue;

			String texture = toString(firstValue(map, "texture", "textureName", "image", "name")).trim();
			if (texture.isBlank())
				continue;
			int slash = Math.max(texture.lastIndexOf('/'), texture.lastIndexOf('\\'));
			if (slash >= 0)
				texture = texture.substring(slash + 1);
			if (!texture.toLowerCase(Locale.ROOT).endsWith(".png"))
				texture += ".png";

			int x = toInt(firstValue(map, "x"), 10 + i * 20);
			int y = toInt(firstValue(map, "y"), 10);
			Object scaleValue = firstValue(map, "use1Xscale", "use1xScale", "use1xscale", "scale1x");
			boolean use1Xscale = scaleValue == null || toBoolean(scaleValue);
			Procedure condition = procedureOption(firstValue(map, "condition", "displayCondition"));
			GUIComponent.AnchorPoint anchor = parseAnchor(firstValue(map, "anchor", "anchorPoint"),
					GUIComponent.AnchorPoint.TOP_LEFT);

			Image image = new Image(x, y, texture, use1Xscale, condition, anchor);
			Object centerValue = firstValue(map, "center", "centerHorizontally");
			if (centerValue != null && toBoolean(centerValue)) {
				int width = image.getWidth(workspace);
				if (width > 0)
					image.x -= width / 2;
			}
			parsed.add(image);
		}
		return parsed;
	}

	/**
	 * Parses beginner-friendly labels for container GUI screens. GUI components use
	 * the same 427x240 editor grid as overlays, but the generated GUI is centered
	 * inside that grid, so useful vertical defaults start around the middle rather
	 * than at the HUD's top edge.
	 */
	private List<GUIComponent> parseInteractiveGuiLabels(Object value, Set<String> usedNames) {
		List<GUIComponent> parsed = new ArrayList<>();
		List<?> entries = asList(value);
		for (int i = 0; i < entries.size(); i++) {
			if (!(entries.get(i) instanceof Map<?, ?> map))
				continue;

			String text = toString(firstValue(map, "text", "value", "label", "title"));
			if (text.isBlank())
				text = "GUI";
			String name = uniqueComponentName(usedNames, firstValue(map, "name"), "label", i);
			int x = toInt(firstValue(map, "x"), 140);
			int y = toInt(firstValue(map, "y"), 48 + i * 10);
			Color color = toColor(firstValue(map, "color", "colour"));
			Object shadowValue = firstValue(map, "shadow", "hasShadow");
			boolean shadow = shadowValue == null || toBoolean(shadowValue);
			Procedure condition = procedureOption(firstValue(map, "condition", "displayCondition"));
			GUIComponent.AnchorPoint anchor = parseAnchor(firstValue(map, "anchor", "anchorPoint"),
					GUIComponent.AnchorPoint.TOP_LEFT);

			Label label = new Label(name, x, y, new StringProcedure(null, text), color, shadow, condition, anchor);
			Object centerValue = firstValue(map, "center", "centerHorizontally");
			if (centerValue != null && toBoolean(centerValue))
				label.x -= measureLabelWidth(label, text) / 2;
			parsed.add(label);
		}
		return parsed;
	}

	private List<GUIComponent> parseInteractiveGuiImages(Object value) {
		List<GUIComponent> parsed = new ArrayList<>();
		List<?> entries = asList(value);
		for (int i = 0; i < entries.size(); i++) {
			if (!(entries.get(i) instanceof Map<?, ?> map))
				continue;

			String texture = normalizeScreenTexture(firstValue(map, "texture", "textureName", "image", "name"));
			if (texture.isBlank())
				continue;
			int x = toInt(firstValue(map, "x"), 140 + i * 20);
			int y = toInt(firstValue(map, "y"), 58);
			Object scaleValue = firstValue(map, "use1Xscale", "use1xScale", "use1xscale", "scale1x");
			boolean use1Xscale = scaleValue == null || toBoolean(scaleValue);
			Procedure condition = procedureOption(firstValue(map, "condition", "displayCondition"));
			GUIComponent.AnchorPoint anchor = parseAnchor(firstValue(map, "anchor", "anchorPoint"),
					GUIComponent.AnchorPoint.TOP_LEFT);

			Image image = new Image(x, y, texture, use1Xscale, condition, anchor);
			Object centerValue = firstValue(map, "center", "centerHorizontally");
			if (centerValue != null && toBoolean(centerValue)) {
				int width = image.getWidth(workspace);
				if (width > 0)
					image.x -= width / 2;
			}
			parsed.add(image);
		}
		return parsed;
	}

	private List<GUIComponent> parseInteractiveButtons(Object value, Set<String> usedNames) {
		List<GUIComponent> parsed = new ArrayList<>();
		List<?> entries = asList(value);
		for (int i = 0; i < entries.size(); i++) {
			if (!(entries.get(i) instanceof Map<?, ?> map))
				continue;

			String text = toString(firstValue(map, "text", "label", "title"));
			if (text.isBlank())
				text = "Button";
			String name = uniqueComponentName(usedNames, firstValue(map, "name"), "button", i);
			int x = toInt(firstValue(map, "x"), 140);
			int y = toInt(firstValue(map, "y"), 76 + i * 24);
			int width = toInt(firstValue(map, "width", "w"), 90);
			int height = toInt(firstValue(map, "height", "h"), 20);
			boolean undecorated = toBoolean(firstValue(map, "undecorated", "plain"));
			Procedure onClick = procedureOption(firstValue(map, "onClick", "procedure", "clickProcedure"));
			Procedure condition = procedureOption(firstValue(map, "condition", "displayCondition"));
			parsed.add(new Button(name, x, y, text, width, height, undecorated, onClick, condition));
		}
		return parsed;
	}

	private List<GUIComponent> parseInteractiveImageButtons(Object value, Set<String> usedNames) {
		List<GUIComponent> parsed = new ArrayList<>();
		List<?> entries = asList(value);
		for (int i = 0; i < entries.size(); i++) {
			if (!(entries.get(i) instanceof Map<?, ?> map))
				continue;

			String texture = normalizeScreenTexture(firstValue(map, "texture", "image", "textureName"));
			if (texture.isBlank())
				continue;
			String hovered = normalizeScreenTexture(firstValue(map, "hoveredTexture", "hoveredImage", "hoverImage"));
			if (hovered.isBlank())
				hovered = texture;
			String name = uniqueComponentName(usedNames, firstValue(map, "name"), "imagebutton", i);
			int x = toInt(firstValue(map, "x"), 140 + i * 22);
			int y = toInt(firstValue(map, "y"), 104);
			Procedure onClick = procedureOption(firstValue(map, "onClick", "procedure", "clickProcedure"));
			Procedure condition = procedureOption(firstValue(map, "condition", "displayCondition"));
			parsed.add(new ImageButton(name, x, y, texture, hovered, onClick, condition));
		}
		return parsed;
	}

	private List<GUIComponent> parseInteractiveInputSlots(Object value, Set<Integer> usedSlotIds,
			AtomicInteger nextSlotId, Set<Integer> reservedSlotIds) {
		List<GUIComponent> parsed = new ArrayList<>();
		List<?> entries = asList(value);
		for (int i = 0; i < entries.size(); i++) {
			if (!(entries.get(i) instanceof Map<?, ?> map))
				continue;

			int id = nextSlotId(firstValue(map, "id", "slot"), usedSlotIds, nextSlotId, reservedSlotIds);
			if (id < 0)
				continue;
			int x = toInt(firstValue(map, "x"), 150 + i * 20);
			int y = toInt(firstValue(map, "y"), 104);
			Color color = colorOrNull(firstValue(map, "color", "colour"));
			LogicProcedure disablePickup = logicProcedureOption(firstValue(map, "disablePickup"));
			LogicProcedure disablePlacement = logicProcedureOption(firstValue(map, "disablePlacement"));
			Object dropValue = firstValue(map, "dropItemsWhenNotBound", "dropWhenNotBound");
			boolean dropItems = dropValue == null || toBoolean(dropValue);
			Procedure onSlotChanged = procedureOption(firstValue(map, "onSlotChanged"));
			Procedure onTakenFromSlot = procedureOption(firstValue(map, "onTakenFromSlot", "onTaken"));
			Procedure onStackTransfer = procedureOption(firstValue(map, "onStackTransfer"));
			Object inputLimitValue = firstValue(map, "inputLimit", "limit", "item");
			MItemBlock inputLimit = inputLimitValue == null ? new MItemBlock(workspace, "") : toMItemBlock(inputLimitValue);
			parsed.add(new InputSlot(id, x, y, color, disablePickup, disablePlacement, dropItems,
					onSlotChanged, onTakenFromSlot, onStackTransfer, inputLimit));
		}
		return parsed;
	}

	private List<GUIComponent> parseInteractiveOutputSlots(Object value, Set<Integer> usedSlotIds,
			AtomicInteger nextSlotId, Set<Integer> reservedSlotIds) {
		List<GUIComponent> parsed = new ArrayList<>();
		List<?> entries = asList(value);
		for (int i = 0; i < entries.size(); i++) {
			if (!(entries.get(i) instanceof Map<?, ?> map))
				continue;

			int id = nextSlotId(firstValue(map, "id", "slot"), usedSlotIds, nextSlotId, reservedSlotIds);
			if (id < 0)
				continue;
			int x = toInt(firstValue(map, "x"), 250 + i * 20);
			int y = toInt(firstValue(map, "y"), 104);
			Color color = colorOrNull(firstValue(map, "color", "colour"));
			LogicProcedure disablePickup = logicProcedureOption(firstValue(map, "disablePickup"));
			Object dropValue = firstValue(map, "dropItemsWhenNotBound", "dropWhenNotBound");
			boolean dropItems = dropValue == null || toBoolean(dropValue);
			Procedure onSlotChanged = procedureOption(firstValue(map, "onSlotChanged"));
			Procedure onTakenFromSlot = procedureOption(firstValue(map, "onTakenFromSlot", "onTaken"));
			Procedure onStackTransfer = procedureOption(firstValue(map, "onStackTransfer"));
			parsed.add(new OutputSlot(id, x, y, color, disablePickup, dropItems,
					onSlotChanged, onTakenFromSlot, onStackTransfer));
		}
		return parsed;
	}

	private List<GUIComponent> parseInteractiveTextFields(Object value, Set<String> usedNames) {
		List<GUIComponent> parsed = new ArrayList<>();
		List<?> entries = asList(value);
		for (int i = 0; i < entries.size(); i++) {
			if (!(entries.get(i) instanceof Map<?, ?> map))
				continue;

			String name = uniqueComponentName(usedNames, firstValue(map, "name"), "textfield", i);
			int x = toInt(firstValue(map, "x"), 140);
			int y = toInt(firstValue(map, "y"), 132 + i * 22);
			int width = toInt(firstValue(map, "width", "w"), 100);
			int height = toInt(firstValue(map, "height", "h"), 18);
			String placeholder = toString(firstValue(map, "placeholder", "hint", "text"));
			parsed.add(new TextField(name, x, y, width, height, placeholder));
		}
		return parsed;
	}

	private List<GUIComponent> parseInteractiveCheckboxes(Object value, Set<String> usedNames) {
		List<GUIComponent> parsed = new ArrayList<>();
		List<?> entries = asList(value);
		for (int i = 0; i < entries.size(); i++) {
			if (!(entries.get(i) instanceof Map<?, ?> map))
				continue;

			String text = toString(firstValue(map, "text", "label", "title"));
			if (text.isBlank())
				text = "Enabled";
			String name = uniqueComponentName(usedNames, firstValue(map, "name"), "checkbox", i);
			int x = toInt(firstValue(map, "x"), 140);
			int y = toInt(firstValue(map, "y"), 158 + i * 20);
			Object checkedValue = firstValue(map, "checked", "isChecked", "isCheckedProcedure");
			if (checkedValue instanceof Boolean || "true".equalsIgnoreCase(String.valueOf(checkedValue))
					|| "false".equalsIgnoreCase(String.valueOf(checkedValue)))
				throw new IllegalArgumentException(
						"GUI checkbox checked state must be a logic procedure element name, not a boolean");
			Procedure checked = procedureOption(checkedValue);
			parsed.add(new Checkbox(name, x, y, text, checked));
		}
		return parsed;
	}

	private boolean hasSlotEntries(Object value) {
		for (Object entry : asList(value)) {
			if (entry instanceof Map<?, ?>)
				return true;
		}
		return false;
	}

	private Set<Integer> collectRequestedSlotIds(Object... values) {
		Set<Integer> ids = new HashSet<>();
		for (Object value : values) {
			for (Object entry : asList(value)) {
				if (!(entry instanceof Map<?, ?> map))
					continue;
				Object requested = firstValue(map, "id", "slot");
				int id = toInt(requested, -1);
				if (requested != null && id >= 0)
					ids.add(id);
			}
		}
		return ids;
	}

	private int nextSlotId(Object requested, Set<Integer> usedSlotIds, AtomicInteger nextSlotId,
			Set<Integer> reservedSlotIds) {
		if (requested == null) {
			int id;
			do {
				id = nextSlotId.getAndIncrement();
			} while (reservedSlotIds.contains(id) || !usedSlotIds.add(id));
			return id;
		}

		int id = toInt(requested, -1);
		if (id < 0 || !usedSlotIds.add(id)) {
			LOG.warn("Ignoring duplicate or invalid GUI slot id '{}'", requested);
			return -1;
		}
		if (id >= nextSlotId.get())
			nextSlotId.set(id + 1);
		return id;
	}

	private LogicProcedure logicProcedureOption(Object value) {
		if (value == null)
			return new LogicProcedure(null, false);
		if (value instanceof Boolean b)
			return new LogicProcedure(null, b);
		String procedure = toString(value).trim();
		if (procedure.isEmpty())
			return new LogicProcedure(null, false);
		if ("true".equalsIgnoreCase(procedure) || "false".equalsIgnoreCase(procedure))
			return new LogicProcedure(null, Boolean.parseBoolean(procedure));
		return new LogicProcedure(procedure, false);
	}

	private Color colorOrNull(Object value) {
		return value == null ? null : toColor(value);
	}

	private String normalizeScreenTexture(Object value) {
		String texture = toString(value).trim();
		int slash = Math.max(texture.lastIndexOf('/'), texture.lastIndexOf('\\'));
		if (slash >= 0)
			texture = texture.substring(slash + 1);
		if (!texture.isEmpty() && !texture.toLowerCase(Locale.ROOT).endsWith(".png"))
			texture += ".png";
		return texture;
	}

	private Set<String> collectComponentNames(List<GUIComponent> components) {
		Set<String> names = new HashSet<>();
		for (GUIComponent component : components) {
			try {
				String name = component.getName();
				if (name != null && !name.isBlank())
					names.add(name);
			} catch (Exception ignored) {
			}
		}
		return names;
	}

	private Set<Integer> collectSlotIds(List<GUIComponent> components) {
		Set<Integer> ids = new HashSet<>();
		for (GUIComponent component : components) {
			if (component instanceof Slot slot)
				ids.add(slot.id);
		}
		return ids;
	}

	private String uniqueComponentName(Set<String> usedNames, Object requested, String prefix, int index) {
		String name = componentName(requested, prefix, index);
		String baseName = name;
		int suffix = 2;
		while (!usedNames.add(name))
			name = baseName + "_" + suffix++;
		return name;
	}

	private List<?> asList(Object value) {
		if (value instanceof List<?> list)
			return list;
		if (value instanceof Map<?, ?>)
			return List.of(value);
		return List.of();
	}

	private Object firstValue(Map<?, ?> map, String... keys) {
		for (String key : keys) {
			if (map.containsKey(key))
				return map.get(key);
		}
		for (Map.Entry<?, ?> entry : map.entrySet()) {
			for (String key : keys) {
				if (entry.getKey() instanceof String actual && actual.equalsIgnoreCase(key))
					return entry.getValue();
			}
		}
		return null;
	}

	private String componentName(Object requested, String prefix, int index) {
		String name = toString(requested).trim();
		if (name.isEmpty())
			name = prefix + (index + 1);
		name = name.replaceAll("[^A-Za-z0-9_]", "_").toLowerCase(Locale.ROOT);
		return name.isEmpty() ? prefix + (index + 1) : name;
	}

	private Procedure procedureOption(Object value) {
		String procedure = toString(value).trim();
		return new Procedure(procedure.isEmpty() ? null : procedure);
	}

	private GUIComponent.AnchorPoint parseAnchor(Object value, GUIComponent.AnchorPoint fallback) {
		if (value == null)
			return fallback;
		String normalized = String.valueOf(value).trim().toUpperCase(Locale.ROOT)
				.replaceAll("[^A-Z0-9]+", "_");
		try {
			return GUIComponent.AnchorPoint.valueOf(normalized);
		} catch (Exception e) {
			LOG.warn("Unknown GUI anchor '{}', using {}", value, fallback);
			return fallback;
		}
	}

	private GridSettings parseGridSettings(Object value) {
		try {
			Gson gson = new GsonBuilder().disableHtmlEscaping().setLenient().create();
			String json = gson.toJson(value);
			return gson.fromJson(json, GridSettings.class);
		} catch (Exception e) {
			LOG.warn("Could not parse gridSettings: {}", e.getMessage());
			return new GridSettings();
		}
	}

	private TextureType getTextureTypeForField(Field field) {
		TextureReference ref = field.getAnnotation(TextureReference.class);
		if (ref != null)
			return ref.value();
		return getTextureTypeForField(field.getDeclaringClass(), field.getName(), TextureType.ITEM);
	}

	private TextureType getTextureTypeForField(Class<?> clazz, String fieldName, TextureType fallback) {
		Field f = findField(clazz, fieldName);
		if (f != null) {
			TextureReference ref = f.getAnnotation(TextureReference.class);
			if (ref != null)
				return ref.value();
		}
		return fallback;
	}

	private void ensurePlaceholderTexture(TextureType textureType, String name) {
		try {
			File texturesFolder = workspace.getFolderManager().getTexturesFolder(textureType);
			if (texturesFolder == null)
				return;
			texturesFolder.mkdirs();
			File textureFile = new File(texturesFolder, name + ".png");
			if (textureFile.isFile())
				return;

			BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = image.createGraphics();
			g.setColor(new Color(0x2C9EEC));
			g.fillRect(0, 0, 16, 16);
			g.setColor(Color.WHITE);
			g.drawRect(0, 0, 15, 15);
			g.dispose();
			javax.imageio.ImageIO.write(image, "png", textureFile);
		} catch (Exception e) {
			LOG.warn("Could not create placeholder texture {}: {}", name, e.getMessage());
		}
	}

	private boolean looksLikeFilePath(String s) {
		if (s.contains("/") || s.contains("\\"))
			return true;
		String lower = s.toLowerCase(Locale.ROOT);
		return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".gif")
				|| lower.endsWith(".webp");
	}

	private String sanitizeTextureName(String s) {
		String name = s;
		int dot = name.lastIndexOf('.');
		if (dot > 0)
			name = name.substring(0, dot);
		return name.replaceAll("[^a-zA-Z0-9_]", "_").toLowerCase(Locale.ROOT);
	}

	private String normalizeToolType(String value) {
		String v = value.toLowerCase(Locale.ROOT);
		return switch (v) {
			case "sword" -> "Sword";
			case "pickaxe" -> "Pickaxe";
			case "axe" -> "Axe";
			case "shovel", "spade" -> "Spade";
			case "hoe" -> "Hoe";
			case "shears" -> "Shears";
			case "shield" -> "Shield";
			case "multitool" -> "MultiTool";
			case "special" -> "Special";
			default -> capitalizeFirst(value);
		};
	}

	private String normalizeDestroyTool(String value) {
		String v = value.toLowerCase(Locale.ROOT);
		return switch (v) {
			case "pickaxe" -> "pickaxe";
			case "axe" -> "axe";
			case "shovel", "spade" -> "shovel";
			case "hoe" -> "hoe";
			default -> value.toLowerCase(Locale.ROOT);
		};
	}

	private String capitalizeFirst(String s) {
		if (s == null || s.isEmpty())
			return s;
		return Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase(Locale.ROOT);
	}

	private int toInt(Object value) {
		if (value instanceof Number n)
			return n.intValue();
		return Integer.parseInt(String.valueOf(value));
	}

	private int toInt(Object value, int defaultValue) {
		if (value == null)
			return defaultValue;
		try {
			return toInt(value);
		} catch (Exception e) {
			return defaultValue;
		}
	}

	private double toDouble(Object value) {
		if (value instanceof Number n)
			return n.doubleValue();
		return Double.parseDouble(String.valueOf(value));
	}

	private boolean toBoolean(Object value) {
		if (value instanceof Boolean b)
			return b;
		String s = String.valueOf(value).toLowerCase(Locale.ROOT);
		return s.equals("true") || s.equals("yes") || s.equals("1") || s.equals("on");
	}

	private String toString(Object value) {
		return value == null ? "" : String.valueOf(value);
	}
}
