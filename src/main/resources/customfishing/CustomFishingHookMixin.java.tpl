package @PACKAGE@.mixin;
// MCreatorMCP managed custom fishing runtime v1

import @PACKAGE@.customfishing.CustomFishingConfig;
import @PACKAGE@.customfishing.CustomFishingHookAccess;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;
import net.minecraft.tags.TagKey;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import javax.annotation.Nullable;

@Mixin(FishingHook.class)
public abstract class CustomFishingHookMixin implements CustomFishingHookAccess {
	@Shadow
	@Final
	private int lureSpeed;

	@Unique
	private CustomFishingConfig mcpext$customFishingConfig;

	@Override
	public void mcp$setCustomFishingConfig(CustomFishingConfig config) {
		this.mcpext$customFishingConfig = config;
	}

	@Override
	@Nullable
	public CustomFishingConfig mcp$getCustomFishingConfig() {
		return this.mcpext$customFishingConfig;
	}

	@Redirect(method = { "tick", "getOpenWaterTypeForBlock" }, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FluidState;is(Lnet/minecraft/tags/TagKey;)Z"))
	private boolean mcpext$targetFluid(FluidState state, TagKey<Fluid> tag) {
		CustomFishingConfig config = this.mcpext$customFishingConfig;
		if (config != null && tag == FluidTags.WATER)
			return config.matchesFluid(state);
		return state.is(tag);
	}

	@Redirect(method = "catchingFish", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;is(Ljava/lang/Object;)Z"))
	private boolean mcpext$targetFluidBlock(BlockState state, Object block) {
		CustomFishingConfig config = this.mcpext$customFishingConfig;
		if (config != null && block == Blocks.WATER)
			return config.matchesFluid(state.getFluidState());
		return state.is((Block) block);
	}

	@Redirect(method = "catchingFish", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;nextInt(Lnet/minecraft/util/RandomSource;II)I"))
	private int mcpext$customTiming(RandomSource random, int min, int max) {
		CustomFishingConfig config = this.mcpext$customFishingConfig;
		if (config != null) {
			if (min == 100 && max == 600) {
				// Vanilla subtracts lureSpeed after this invocation; pre-compensate while clamping the effective wait.
				return Math.max(1, Mth.nextInt(random, config.waitMin, config.waitMax) - this.lureSpeed) + this.lureSpeed;
			}
			if (min == 20 && max == 80)
				return Mth.nextInt(random, config.approachMin, config.approachMax);
			if (min == 20 && max == 40)
				return Mth.nextInt(random, config.biteMin, config.biteMax);
		}
		return Mth.nextInt(random, min, max);
	}

	@Redirect(method = "retrieve", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/ReloadableServerRegistries$Holder;getLootTable(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/world/level/storage/loot/LootTable;"))
	private LootTable mcpext$customLootTable(ReloadableServerRegistries.Holder registries, ResourceKey<LootTable> key) {
		CustomFishingConfig config = this.mcpext$customFishingConfig;
		return registries.getLootTable(config == null ? key : config.lootTable);
	}

	@Redirect(method = "retrieve", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
	private boolean mcpext$fireproofCatch(Level level, Entity entity) {
		CustomFishingConfig config = this.mcpext$customFishingConfig;
		if (config != null && config.fireproofCatches && entity instanceof ItemEntity)
			entity.setPermanentlyInvulnerable(true);
		return level.addFreshEntity(entity);
	}

	@Redirect(method = "pullEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;scale(D)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 mcpext$customEntityPull(Vec3 movement, double scale) {
		CustomFishingConfig config = this.mcpext$customFishingConfig;
		return movement.scale(scale * (config == null ? 1.0 : config.reelPullMultiplier));
	}

	@Redirect(method = "catchingFish", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/FishingHook;playSound(Lnet/minecraft/sounds/SoundEvent;FF)V"))
	private void mcpext$customBiteSound(FishingHook hook, SoundEvent sound, float volume, float pitch) {
		CustomFishingConfig config = this.mcpext$customFishingConfig;
		hook.playSound(config == null ? sound : config.biteSoundOr(sound), volume, pitch);
	}

	@Redirect(method = "catchingFish", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I"))
	private int mcpext$customParticles(ServerLevel level, ParticleOptions particle, double x, double y, double z, int count,
			double xDist, double yDist, double zDist, double speed) {
		CustomFishingConfig config = this.mcpext$customFishingConfig;
		ParticleOptions replacement = particle;
		if (config != null) {
			if (particle == ParticleTypes.BUBBLE)
				replacement = config.particleOr(particle, config.bubbleParticle);
			else if (particle == ParticleTypes.FISHING)
				replacement = config.particleOr(particle, config.trackingParticle);
			else if (particle == ParticleTypes.SPLASH)
				replacement = config.particleOr(particle, config.splashParticle);
		}
		return level.sendParticles(replacement, x, y, z, count, xDist, yDist, zDist, speed);
	}
}
