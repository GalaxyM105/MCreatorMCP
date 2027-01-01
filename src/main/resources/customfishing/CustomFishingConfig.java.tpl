package @PACKAGE@.customfishing;
// MCreatorMCP managed custom fishing runtime v1

import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.LootTable;

public final class CustomFishingConfig {
	public final Identifier targetFluid;
	public final boolean targetFluidTag;
	public final ResourceKey<LootTable> lootTable;
	public final int waitMin;
	public final int waitMax;
	public final int approachMin;
	public final int approachMax;
	public final int biteMin;
	public final int biteMax;
	public final double reelPullMultiplier;
	public final Identifier biteSound;
	public final Identifier castSound;
	public final Identifier retrieveSound;
	public final Identifier trackingParticle;
	public final Identifier bubbleParticle;
	public final Identifier splashParticle;
	public final java.util.Map<Identifier, Integer> enchantments;
	public final boolean fireproofCatches;

	public CustomFishingConfig(Identifier targetFluid, boolean targetFluidTag, Identifier lootTableId, int waitMin, int waitMax,
			int approachMin, int approachMax, int biteMin, int biteMax, double reelPullMultiplier, Identifier biteSound,
			Identifier castSound, Identifier retrieveSound, Identifier trackingParticle, Identifier bubbleParticle, Identifier splashParticle,
			java.util.Map<Identifier, Integer> enchantments) {
		this.targetFluid = targetFluid;
		this.targetFluidTag = targetFluidTag;
		this.lootTable = ResourceKey.create(Registries.LOOT_TABLE, lootTableId);
		this.waitMin = waitMin;
		this.waitMax = waitMax;
		this.approachMin = approachMin;
		this.approachMax = approachMax;
		this.biteMin = biteMin;
		this.biteMax = biteMax;
		this.reelPullMultiplier = reelPullMultiplier;
		this.biteSound = biteSound;
		this.castSound = castSound;
		this.retrieveSound = retrieveSound;
		this.trackingParticle = trackingParticle;
		this.bubbleParticle = bubbleParticle;
		this.splashParticle = splashParticle;
		this.enchantments = enchantments;
		this.fireproofCatches = "minecraft:lava".equals(targetFluid.toString());
	}

	public boolean matchesFluid(FluidState state) {
		if (targetFluidTag)
			return state.is(TagKey.create(Registries.FLUID, targetFluid));
		Fluid fluid = BuiltInRegistries.FLUID.getValue(targetFluid);
		return fluid != null && state.is(fluid);
	}

	public SoundEvent biteSoundOr(SoundEvent fallback) {
		return soundOr(biteSound, fallback);
	}

	public SoundEvent soundOr(Identifier configured, SoundEvent fallback) {
		if (configured == null)
			return fallback;
		SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getValue(configured);
		return sound == null ? fallback : sound;
	}

	public void applyConfiguredEnchantments(ItemStack stack, RegistryAccess registryAccess) {
		if (enchantments.isEmpty())
			return;
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data != null && data.copyTag().getBooleanOr("mcpextEnchantmentsApplied", false))
			return;
		Registry<Enchantment> registry = registryAccess.lookupOrThrow(Registries.ENCHANTMENT);
		enchantments.forEach((id, level) -> registry.get(id).ifPresent(holder -> EnchantmentHelper.updateEnchantments(stack, mutable -> {
			if (mutable.getLevel(holder) < level)
				mutable.set(holder, level);
		})));
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean("mcpextEnchantmentsApplied", true));
	}

	public ParticleOptions particleOr(ParticleOptions fallback, Identifier configured) {
		if (configured == null)
			return fallback;
		Object particle = BuiltInRegistries.PARTICLE_TYPE.getValue(configured);
		return particle instanceof ParticleOptions options ? options : fallback;
	}
}
