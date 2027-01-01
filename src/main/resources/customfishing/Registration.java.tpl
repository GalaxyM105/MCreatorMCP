package @PACKAGE@.customfishing;
// MCreatorMCP managed custom fishing runtime v1

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber
public class @PREFIX@Registration {
	public static final Identifier ROD_ID = Identifier.fromNamespaceAndPath("@MODID@", "@RODNAME@");
	public static final ResourceKey<Item> ROD_KEY = ResourceKey.create(Registries.ITEM, ROD_ID);
	public static final CustomFishingConfig CONFIG = new CustomFishingConfig(@CONFIG_ARGS@);
@FIREPROOF_OVERRIDE@	public static @PREFIX@RodItem ITEM;

	@SubscribeEvent
	public static void register(RegisterEvent event) {
		event.register(BuiltInRegistries.ITEM.key(), ROD_ID, () -> {
			ITEM = new @PREFIX@RodItem(new Item.Properties().setId(ROD_KEY).component(DataComponents.ITEM_NAME, Component.literal("@DISPLAYNAME@"))@ITEM_PROPERTIES@, CONFIG);
			return ITEM;
		});
	}

	private static final ResourceKey<net.minecraft.world.item.CreativeModeTab> CREATIVE_TAB = @CREATIVE_TAB@;

	@SubscribeEvent
	public static void addCreative(BuildCreativeModeTabContentsEvent event) {
		if (CREATIVE_TAB != null && event.getTabKey() == CREATIVE_TAB && ITEM != null)
			event.accept(ITEM);
	}
}
