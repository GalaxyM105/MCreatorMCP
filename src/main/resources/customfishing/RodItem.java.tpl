package @PACKAGE@.customfishing;
// MCreatorMCP managed custom fishing runtime v1

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

public class @PREFIX@RodItem extends FishingRodItem {
	private final CustomFishingConfig config;

	public @PREFIX@RodItem(Properties properties, CustomFishingConfig config) {
		super(properties);
		this.config = config;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack itemStack = player.getItemInHand(hand);
		if (player.fishing != null) {
			if (!level.isClientSide()) {
				int damage = player.fishing.retrieve(itemStack);
				ItemStack original = itemStack.copy();
				itemStack.hurtAndBreak(damage, player, hand.asEquipmentSlot());
				if (itemStack.isEmpty())
					net.neoforged.neoforge.event.EventHooks.onPlayerDestroyItem(player, original, hand);
			}
			level.playSound(null, player.getX(), player.getY(), player.getZ(),
					config.soundOr(config.retrieveSound, SoundEvents.FISHING_BOBBER_RETRIEVE), SoundSource.NEUTRAL, 1.0F,
					0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
			itemStack.causeUseVibration(player, GameEvent.ITEM_INTERACT_FINISH);
		} else {
			level.playSound(null, player.getX(), player.getY(), player.getZ(),
					config.soundOr(config.castSound, SoundEvents.FISHING_BOBBER_THROW), SoundSource.NEUTRAL, 0.5F,
					0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
			if (level instanceof ServerLevel serverLevel) {
				int lureSpeed = (int) (EnchantmentHelper.getFishingTimeReduction(serverLevel, itemStack, player) * 20.0F);
				int luck = EnchantmentHelper.getFishingLuckBonus(serverLevel, itemStack, player);
				FishingHook hook = new FishingHook(player, level, luck, lureSpeed);
				((CustomFishingHookAccess) hook).mcp$setCustomFishingConfig(config);
				Projectile.spawnProjectile(hook, serverLevel, itemStack);
			}
			player.awardStat(Stats.ITEM_USED.get(this));
			itemStack.causeUseVibration(player, GameEvent.ITEM_INTERACT_START);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
		super.inventoryTick(stack, level, entity, slot);
		config.applyConfiguredEnchantments(stack, level.registryAccess());
	}

	@Override
	public boolean canPerformAction(ItemInstance stack, net.neoforged.neoforge.common.ItemAbility itemAbility) {
		return net.neoforged.neoforge.common.ItemAbilities.DEFAULT_FISHING_ROD_ACTIONS.contains(itemAbility);
	}
}
