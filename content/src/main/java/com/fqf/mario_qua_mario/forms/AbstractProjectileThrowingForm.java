package com.fqf.mario_qua_mario.forms;

import com.fqf.charaformact_api.cfadata.CfaAuthoritativeData;
import com.fqf.charaformact_api.cfadata.CfaClientData;
import com.fqf.charaformact_api.cfadata.CfaData;
import com.fqf.charaformact_api.cfadata.CfaReadableMotionData;
import com.fqf.charaformact_api.definitions.states.AttributeModifierInstruction;
import com.fqf.charaformact_api.definitions.states.FormDefinition;
import com.fqf.charaformact_api.definitions.states.actions.util.animation.AnimationHelper;
import com.fqf.charaformact_api.definitions.states.attachments.StateAttachmentKey;
import com.fqf.mario_qua_mario.Voicelines;
import com.fqf.mario_qua_mario.entity.custom.AbstractMarioProjectileEntity;
import com.fqf.mario_qua_mario.util.MQMTags;
import com.fqf.mario_qua_mario.util.MarioSFX;
import com.fqf.mario_qua_mario.util.Powers;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.Pair;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.apache.commons.lang3.mutable.MutableInt;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiPredicate;

public abstract class AbstractProjectileThrowingForm<Projectile extends AbstractMarioProjectileEntity> implements FormDefinition {
	public static final StateAttachmentKey<BiPredicate<PlayerEntity, Arm>> INDICATOR_PREDICATE =
			StateAttachmentKey.form(() -> ((player, arm) -> false));

	private static final StateAttachmentKey<Boolean> OFFHAND_PROJECTILE_AVAILABLE = StateAttachmentKey.form(CfaData::isServer);
	private static final StateAttachmentKey<Pair<Hand, MutableInt>> ALTERNATING_HAND_COOLDOWN =
			StateAttachmentKey.form(() -> new Pair<>(Hand.MAIN_HAND, new MutableInt()));

	@Override public @Nullable Identifier defineReversionTarget() {
		return Super.ID;
	}
	@Override public int defineValue() {
		return 2;
	}

	@Override public @Nullable SoundEvent defineReversionSound() {
		return MarioSFX.REVERT;
	}
	@Override public @Nullable SoundEvent defineAcquisitionSound() {
		return MarioSFX.EMPOWER;
	}

	@Override public @NotNull FormDefinition.FormHeart defineFormHeart(FormHeartHelper helper) {
		return helper.auto();
	}

	@Override
	public void accumulatePowers(ImmutableSet.Builder<String> builder) {
		builder.add(Powers.PROJECTILE_AVAILABILITY_INDICATOR);
	}

	@Override
	public void commonTick(CfaData data) {
		MutableInt cooldown = data.get(ALTERNATING_HAND_COOLDOWN).getRight();
		if(cooldown.intValue() > 0) cooldown.decrement();
	}

	@Override
	public void clientTick(CfaClientData data, boolean isSelf) {
		// On client, the window is closed by default. It opens upon doing an attack or projectile, then closes again
		// as soon as the attack cooldown has finished, or upon throwing an offhand projectile.
		if(data.get(OFFHAND_PROJECTILE_AVAILABLE) && data.getPlayer().getAttackCooldownProgress(0.5F) >= 1)
			data.put(OFFHAND_PROJECTILE_AVAILABLE, Boolean.FALSE);
	}

	@Override
	public void serverTick(CfaAuthoritativeData data) {
		// On server, the window is open by default. It closes upon throwing an offhand projectile, then opens back
		// up as soon as the attack cooldown has finished. We do this because we don't have an easy way to detect
		// regular-degular attacks from the server side, because we're too stupid. We use a baseTime of 2 so that it
		// refreshes just a little early, giving the client more lenience.
		if(!data.get(OFFHAND_PROJECTILE_AVAILABLE) && data.getPlayer().getAttackCooldownProgress(2) >= 0.8)
			data.put(OFFHAND_PROJECTILE_AVAILABLE, Boolean.TRUE);
	}

	@Override
	public void onEnter(CfaData data, ImmutableSet.Builder<StateAttachmentKey<?>> attachmentsToKeep) {
		data.put(INDICATOR_PREDICATE, this.getIndicatorPredicate());
	}

	@Override
	public void accumulateAttributeModifiers(ImmutableSet.Builder<AttributeModifierInstruction> builder) {
		builder.add(
				new AttributeModifierInstruction.Dynamic(
						EntityAttributes.GENERIC_ATTACK_SPEED,
						data -> allowsProjectile(data.getPlayer().getMainHandStack()) ? this.getProjectileThrowingAttackSpeedPenalty() - 1 : 0,
						EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
				)
		);
	}

	protected abstract boolean canDirectHitEntity(@NotNull EntityHitResult result);
	protected abstract double getProjectileThrowingAttackSpeedPenalty();
	protected abstract SoundEvent getThrowSound();
	protected int getTicksBetweenAlternatingHandThrows() {
		return 4;
	}

	protected BiPredicate<PlayerEntity, Arm> getIndicatorPredicate() {
		return (player, arm) -> {
			ItemStack handStack;
			boolean isReady;
			if(player.getMainArm() == arm) { // Get main hand
				handStack = player.getMainHandStack();
				isReady = player.getAttackCooldownProgress(0.5F) >= 1;
			}
			else { // Get offhand
				handStack = player.getOffHandStack();

				float attackProgress = player.getAttackCooldownProgress(0.5F);
				if(attackProgress >= 1) isReady = true;
				else isReady = player.cfa$getCfaData().get(OFFHAND_PROJECTILE_AVAILABLE);
			}
			if(!allowsProjectile(handStack)) return false;
			return isReady || player.age % 4 <= 1;
		};
	}

	protected abstract @NotNull Projectile instantiateProjectile(ServerWorld world, ServerPlayerEntity player);

	private static boolean allowsProjectile(ItemStack handStack) {
		return handStack.isEmpty() || handStack.isIn(MQMTags.ALLOWS_THROWING_PROJECTILES);
	}

	private abstract class ProjectileThrowingInterception implements AttackInterceptionDefinition {
		private final Hand HAND;
		private ProjectileThrowingInterception(Hand hand) {
			this.HAND = hand;
		}

		@Override public Hand defineHandToSwing() {
			return this.HAND;
		}
		@Override public boolean triggersAttackCooldown() {
			return this.HAND == Hand.MAIN_HAND;
		}

		@Override public boolean shouldInterceptAttack(
				CfaReadableMotionData data, ItemStack weapon, float attackCooldownProgress,
				@Nullable EntityHitResult entityHitResult, @Nullable BlockHitResult blockHitResult
		) {
			return (entityHitResult == null || AbstractProjectileThrowingForm.this.canDirectHitEntity(entityHitResult))
					&& this.canThrowProjectile(data, weapon, attackCooldownProgress);
		}

		@Override public @NotNull MiningHandling shouldSuppressMining(
				CfaReadableMotionData data, ItemStack weapon,
				@NotNull BlockHitResult blockHitResult, int miningTicks
		) {
			return miningTicks <= 3 ? MiningHandling.INTERCEPT : MiningHandling.MINE;
		}

		private void triggerCooldowns(CfaData data) {
			Pair<Hand, MutableInt> cooldown = data.get(ALTERNATING_HAND_COOLDOWN);
			cooldown.setLeft(this.HAND == Hand.MAIN_HAND ? Hand.OFF_HAND : Hand.MAIN_HAND);
			cooldown.getRight().setValue(AbstractProjectileThrowingForm.this.getTicksBetweenAlternatingHandThrows());

			this.onCooldownsTriggered(data);
		}

		protected abstract boolean canThrowProjectile(
				CfaData data, ItemStack weapon, float attackCooldownProgress
		);

		protected abstract void onCooldownsTriggered(CfaData data);

		@Override public void executeClients(
				CfaClientData data, ItemStack weapon, float attackCooldownProgress,
				@Nullable BlockPos blockTarget, @Nullable Entity entityTarget,
				long seed
		) {
			// Pan the throwing sound left or right based on which hand it's from
			boolean isRight = (data.getPlayer().getMainArm() == Arm.RIGHT) == (this.HAND == Hand.MAIN_HAND);
			Vec3d throwSoundPos = data.getPlayer().getPos().add(Vec3d.fromPolar(0, data.getPlayer().getYaw() +
					(isRight ? 70 : -70)
			));
			data.playSound(
					AbstractProjectileThrowingForm.this.getThrowSound(),
					SoundCategory.PLAYERS,
					throwSoundPos.x, throwSoundPos.y, throwSoundPos.z,
					1, 0.4F, seed
			);

			data.voice(Voicelines.FIREBALL, seed);
			if(data.getPlayer().isMainPlayer()) this.triggerCooldowns(data);
		}

		@Override public void executeServer(
				CfaAuthoritativeData data, ItemStack weapon, float attackCooldownProgress,
				ServerWorld world, @Nullable BlockPos blockTarget, @Nullable Entity entityTarget
		) {
			ServerPlayerEntity player = data.getPlayer();

			if(!this.canThrowProjectile(data, weapon, attackCooldownProgress)) return;
			this.triggerCooldowns(data);

			Projectile projectile = AbstractProjectileThrowingForm.this.instantiateProjectile(player.getServerWorld(), player);
			if(entityTarget != null) {
				// Directly apply the effects the projectile would have on collision, without actually spawning one.
				// This ensures that these power-ups will never cause an attack that would have succeeded for a
				// non-powered-up player to fail instead, which would be really annoying.
				projectile.hitEntity(entityTarget, player, player, entityTarget);
			}
			else if(blockTarget == null || !projectile.attemptBlockInteraction(blockTarget, world)) {
				world.spawnEntity(projectile);
			}
		}
	}

	@Override
	public void accumulateAttackInterceptions(ImmutableList.Builder<AttackInterceptionDefinition> builder, AnimationHelper helper) {
		builder.add(
				new ProjectileThrowingInterception(Hand.MAIN_HAND) {
					@Override
					protected boolean canThrowProjectile(CfaData data, ItemStack weapon, float attackCooldownProgress) {
						if(!allowsProjectile(weapon)) // Disallow if main hand is occupied
							return false;

						// Only allow with full attack cooldown
						if(attackCooldownProgress < 1) return false;

						Pair<Hand, MutableInt> cooldown = data.get(ALTERNATING_HAND_COOLDOWN);
						return cooldown.getLeft() != Hand.MAIN_HAND || cooldown.getRight().intValue() <= 0;
					}

					@Override
					protected void onCooldownsTriggered(CfaData data) {
						// On the server, this should already be true anyways, but it won't hurt to ensure it.
						data.put(OFFHAND_PROJECTILE_AVAILABLE, Boolean.TRUE);
					}
				},

				new ProjectileThrowingInterception(Hand.OFF_HAND) {
					@Override
					protected boolean canThrowProjectile(CfaData data, ItemStack weapon, float attackCooldownProgress) {
						if(!allowsProjectile(data.getPlayer().getOffHandStack())) // Disallow if offhand is occupied
							return false;

						if(!data.get(OFFHAND_PROJECTILE_AVAILABLE) || attackCooldownProgress >= 1)
							return false;

						Pair<Hand, MutableInt> cooldown = data.get(ALTERNATING_HAND_COOLDOWN);
						return cooldown.getLeft() != Hand.OFF_HAND || cooldown.getRight().intValue() <= 0;
					}

					@Override
					protected void onCooldownsTriggered(CfaData data) {
						data.put(OFFHAND_PROJECTILE_AVAILABLE, Boolean.FALSE);
					}
				},

				new PreventAttack() {
					@Override
					public boolean shouldInterceptAttack(CfaReadableMotionData data, ItemStack weapon, float attackCooldownProgress, @Nullable EntityHitResult entityHitResult, @Nullable BlockHitResult blockHitResult) {
						return data.get(ALTERNATING_HAND_COOLDOWN).getRight().intValue() > 0
								|| (
										attackCooldownProgress < 1 && allowsProjectile(weapon)
								);
					}
				},

				new PreventAttack() {
					@Override
					public boolean shouldInterceptAttack(CfaReadableMotionData data, ItemStack weapon, float attackCooldownProgress, @Nullable EntityHitResult entityHitResult, @Nullable BlockHitResult blockHitResult) {
						// Never trigger this interception; we just use it to see when all the other interceptions have
						// fallen through. If we get here, we know the player's executing a regular-degular attack.
						// These evaluators only ever run on the client, hence the weird differences in how this value
						// behaves on client vs on server.
						if(attackCooldownProgress > 0.8)
							data.put(OFFHAND_PROJECTILE_AVAILABLE, Boolean.TRUE);
						return false;
					}
				}
		);
	}
}
