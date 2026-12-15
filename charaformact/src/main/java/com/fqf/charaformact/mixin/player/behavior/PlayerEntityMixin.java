package com.fqf.charaformact.mixin.player.behavior;

import com.fqf.charaformact.appearance.ParsedCommonAppearance;
import com.fqf.charaformact.bapping.BlockBappingUtil;
import com.fqf.charaformact.cfadata.CfaMoveableData;
import com.fqf.charaformact.cfadata.CfaPlayerData;
import com.fqf.charaformact.cfadata.injections.AdvCfaDataHolder;
import com.fqf.charaformact.registries.actions.parsed.ParsedWallboundAction;
import com.fqf.charaformact.util.CfaGamerules;
import com.fqf.charaformact_api.definitions.states.actions.util.ActionCategory;
import com.fqf.charaformact_api.definitions.states.actions.util.ActionFlag;
import com.fqf.charaformact_api.definitions.states.actions.util.WallBodyAlignment;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.block.BlockState;
import net.minecraft.entity.*;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerAbilities;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerModelPart;
import net.minecraft.fluid.Fluid;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin extends LivingEntityMixinForPlayers implements AdvCfaDataHolder {
	@Shadow public float strideDistance;

	@Shadow public float prevStrideDistance;

	@Shadow public abstract PlayerAbilities getAbilities();

	@Inject(method = "tick", at = @At("HEAD"))
	private void tickHook(CallbackInfo ci) {
		CfaPlayerData data = this.cfa$getCfaData();
		if(data.isEnabled()) data.tick();
	}

	@Unique private boolean cancelNextMovement;

	@WrapMethod(method = "travel")
	private void replaceTravel(Vec3d movementInput, Operation<Void> original) {
		if(
				this.cfa$getCfaData() instanceof CfaMoveableData moveableData
				&& moveableData.doCustomTravel(true)
		) {
			boolean cancelVanillaTravel = moveableData.actionPreventsVanillaTravel();
			moveableData.customTravel(cancelVanillaTravel, movementInput.z, movementInput.x, cancelVanillaTravel
					? inputVelocity -> {
						// We're replacing vanilla travel
						boolean trueHasNoGravity = this.hasNoGravity();
						moveableData.doAffectingAlternateVelocity(() -> {
							this.setNoGravity(true);
							this.cancelNextMovement = true;
							original.call(Vec3d.ZERO);
						}, () -> {
							this.setNoGravity(trueHasNoGravity);
							this.cancelNextMovement = false;
						});
					}
					: inputVelocity -> original.call(movementInput)
			);
		}
		else original.call(movementInput);
	}

	@Override
	public void wrapMove(MovementType movementType, Vec3d movement, Operation<Void> original) {
		if(this.cancelNextMovement) this.cancelNextMovement = false;
		else super.wrapMove(movementType, movement, original);
	}

	@Inject(method = "updatePose", at = @At("HEAD"))
	private void triggerCompressionTransitions(CallbackInfo ci) {
		if(this.cfa$getCfaData() instanceof CfaMoveableData moveableData && moveableData.isEnabled())
			moveableData.customUpdatePose();
	}

	@Inject(method = "shouldSwimInFluids", at = @At("HEAD"), cancellable = true)
	private void preventVanillaSwimming(CallbackInfoReturnable<Boolean> cir) {
		if(cfa$getCfaData().doCustomTravel(false))
			cir.setReturnValue(false);
	}

//	@Inject(method = "isPushedByFluids", at = @At("HEAD"), cancellable = true)
//	private void preventVanillaFluidPushing(CallbackInfoReturnable<Boolean> cir) {
//		if(cfa$getCfaData().doCustomTravel(false))
//			cir.setReturnValue(false);
//	}

	@Override
	public boolean wrapUpdateMovementInFluid(TagKey<Fluid> tag, double speed, Operation<Boolean> original) {
		if(this.cfa$getCfaData() instanceof CfaMoveableData moveableData && moveableData.isEnabled())
			return moveableData.doAffectingAlternateVelocity(() -> super.wrapUpdateMovementInFluid(tag, speed, original), null);
		return super.wrapUpdateMovementInFluid(tag, speed, original);
	}

	@WrapMethod(method = "getBaseDimensions")
	private EntityDimensions alterCharacterHitbox(EntityPose pose, Operation<EntityDimensions> original) {
		CfaPlayerData data = this.cfa$getCfaData();
		return !data.isEnabled() || CfaPlayerData.getRawDimensions
				? original.call(pose)
				: data.adjustDimensions(original.call(EntityPose.STANDING));
	}

	@Inject(method = "clipAtLedge", at = @At("HEAD"), cancellable = true)
	private void slideOffLedges(CallbackInfoReturnable<Boolean> cir) {
		CfaPlayerData data = cfa$getCfaData();
		if(data.doCustomTravel(true) && data.getAction().FLAGS.contains(ActionFlag.NO_LEDGE_CLIP))
			cir.setReturnValue(false);
	}

	@Inject(method = "tickMovement", at = @At("TAIL"))
	private void preventViewBobbing(CallbackInfo ci) {
		CfaPlayerData data = this.cfa$getCfaData();
		if(data.isClient() && data.isEnabled() && data.getAction().FLAGS.contains(ActionFlag.NO_VIEW_BOB))
			this.strideDistance = this.prevStrideDistance * 0.6F;
	}

	@Inject(method = "shouldDismount", at = @At("HEAD"), cancellable = true)
	private void changeDismounting(CallbackInfoReturnable<Boolean> cir) {
		CfaPlayerData data = cfa$getCfaData();
		if(data.isEnabled()) cir.setReturnValue(false);
	}

	@WrapOperation(method = "damage", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;damage(Lnet/minecraft/entity/damage/DamageSource;F)Z"))
	private boolean modifyIncomingDamage(PlayerEntity instance, DamageSource source, float amount, Operation<Boolean> original) {
		if(instance instanceof ServerPlayerEntity serverPlayer && serverPlayer.cfa$getCfaData().isEnabled()) {
			float modifiedAmount = serverPlayer.cfa$getCfaData().getCharacter().modifyIncomingDamage(serverPlayer.cfa$getCfaData(), source, amount);
			return modifiedAmount > 0 && original.call(instance, source, modifiedAmount);
		}
		return original.call(instance, source, amount);
	}

	@WrapWithCondition(method = "jump", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;jump()V"))
	private boolean preventLivingEntityJump(LivingEntity instance) {
		return !cfa$getCfaData().doCustomTravel(false);
	}

	@Inject(method = "updateSwimming", at = @At("HEAD"), cancellable = true)
	private void prohibitDiveSwimming(CallbackInfo ci) {
		if(this.cfa$getCfaData().isEnabled()) {
			ci.cancel();
		}
	}

	@Inject(method = "isPartVisible", at = @At("HEAD"), cancellable = true)
	private void ensureCapeVisibility(PlayerModelPart modelPart, CallbackInfoReturnable<Boolean> cir) {
		cir.setReturnValue(true);
	}

	@Inject(method = "isBlockBreakingRestricted", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerEntity;getMainHandStack()Lnet/minecraft/item/ItemStack;"), cancellable = true)
	private void optionallyAllowBreakingBrittleBlocks(World world, BlockPos pos, GameMode gameMode, CallbackInfoReturnable<Boolean> cir) {
		if(CfaGamerules.adventurePlayersBreakBrittleBlocks) {
			if(BlockBappingUtil.getBapsInfo(world).BRITTLE.contains(pos))
				cir.setReturnValue(false);
		}
	}

	@Inject(method = "getMaxRelativeHeadRotation", at = @At("HEAD"), cancellable = true)
	private void restrictHeadRotation(CallbackInfoReturnable<Float> cir) {
		CfaPlayerData data = this.cfa$getCfaData();
		if(data.isEnabled()) {
			if(data.headRestricted == CfaPlayerData.HeadRestrictionType.URGENT) {
				cir.setReturnValue(0F);
				data.headRestricted = CfaPlayerData.HeadRestrictionType.NONE;
			}
			else if(data.getActionCategory() == ActionCategory.WALLBOUND && ((ParsedWallboundAction) data.getAction()).ALIGNMENT != WallBodyAlignment.ANY)
				cir.setReturnValue(Float.MAX_VALUE); // Prevent head rotation from affecting body rotation
		}
	}

	@ModifyExpressionValue(method = "getLeashPos", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/Box;getLengthY()D"))
	private double correctForLaterOffsetScaling(double original) {
		// This is necessary because we subtract a constant value from the hitbox height. We need to make sure that
		// subtraction stays scale-consistent. We correct for the vertical scale later anyways.
		return original / this.cfa$getCfaData().getVerticalScale();
	}

	@WrapOperation(method = "getLeashPos", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/Vec3d;add(Lnet/minecraft/util/math/Vec3d;)Lnet/minecraft/util/math/Vec3d;"))
	private Vec3d scaleLeashPosOffset(Vec3d instance, Vec3d vec, Operation<Vec3d> original) {
		CfaPlayerData data = this.cfa$getCfaData();
		double horizontalScale = data.getHorizontalScale();
		return original.call(instance, vec.multiply(horizontalScale, data.getVerticalScale(), horizontalScale));
	}

	@WrapMethod(method = "isSwimming")
	private boolean isSwimming(Operation<Boolean> original) {
		return this.cfa$getCfaData().isEnabled() ? this.cfa$getCfaData().getAction().FLAGS.contains(ActionFlag.DIVING) : original.call();
	}

	// Stubs for ServerPlayerEntityMixin:
	@ModifyExpressionValue(method = "applyDamage", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(FF)F"))
	public float modifyDamageImmediatelyBeforeApplication(float original) {
		return original;
	}

	// From LivingEntityMixinForPlayers:
	@Override
	public float wrapTurnHead(float bodyRotation, float headRotation, Operation<Float> original) {
		CfaPlayerData data = this.cfa$getCfaData();
		boolean canRotateBody;

		if(data.isEnabled()) {
			if(data.headRestricted == CfaPlayerData.HeadRestrictionType.NORMAL) {
				if(MathHelper.abs((bodyRotation % 360) - (this.getYaw() % 360)) <= 10)
					data.headRestricted = CfaPlayerData.HeadRestrictionType.NONE;
				bodyRotation = this.getYaw();
			}

			canRotateBody = data.getActionCategory() != ActionCategory.WALLBOUND || ((ParsedWallboundAction) data.getAction()).ALIGNMENT == WallBodyAlignment.ANY;
		}
		else canRotateBody = true;

		return super.wrapTurnHead(canRotateBody ? bodyRotation : this.bodyYaw, headRotation, original);
	}

	@Override
	public void pushAwayFromMixin(Entity entity, Operation<Void> original) {
		if(this.cfa$getCfaData() instanceof CfaMoveableData data && data.doCustomTravel(false)) {
			data.doAffectingAlternateVelocity(() -> super.pushAwayFromMixin(entity, original), null);
		}
		else super.pushAwayFromMixin(entity, original);
	}

	@Override
	public boolean canDoSwimmingPoseLean(LivingEntity instance, Operation<Boolean> original) {
		return super.canDoSwimmingPoseLean(instance, original) && !this.cfa$getCfaData().isEnabled();
	}

	@Override
	public boolean wrapIsClimbing(Operation<Boolean> original) {
		CfaPlayerData data = this.cfa$getCfaData();
		return data.isEnabled() ? data.getAction().FLAGS.contains(ActionFlag.CLIMBING) : super.wrapIsClimbing(original);
	}

	@Override
	public void wrapUpdateLimbs(float posDelta, Operation<Void> original) {
		ParsedCommonAppearance appearance = this.cfa$getCfaData().getAppearance();
		super.wrapUpdateLimbs(appearance == null ? posDelta : posDelta * appearance.LIMB_SWING_MULTIPLIER, original);
	}

	// From EntityMixinForPlayers:
	@Override
	public boolean conditionallyStepOnBlock(BlockPos pos, BlockState state, boolean playSound, boolean emitEvent, Vec3d movement, Operation<Boolean> original) {
		return this.isStepping() && super.conditionallyStepOnBlock(pos, state, playSound, emitEvent, movement, original);
	}

	@Override
	public void conditionallyPlayStepSounds(BlockPos pos, BlockState state, Operation<Void> original) {
		if(this.isStepping())
			super.conditionallyPlayStepSounds(pos, state, original);
	}

	@Unique private boolean isStepping() {
		CfaPlayerData data = this.cfa$getCfaData();
		if(!data.isEnabled()) return true;
		return !data.getAction().FLAGS.contains(ActionFlag.NO_STEP);
	}

	@Override
	public float calculateAppearanceBasedStepSoundDistance(Operation<Float> original) {
		ParsedCommonAppearance appearance = this.cfa$getCfaData().getAppearance();
		if(appearance == null) return super.calculateAppearanceBasedStepSoundDistance(original);
		else return this.distanceTraveled + appearance.STRIDE_LENGTH;
	}

	@Override
	public void enterMountedActionAfterMounting(Entity entity, boolean force, CallbackInfoReturnable<Boolean> cir) {
		super.enterMountedActionAfterMounting(entity, force, cir);
		if(cir.getReturnValue()) {
			CfaPlayerData data = this.cfa$getCfaData();
			if(data.isEnabled()) data.setActionTransitionless(data.getCharacter().getMountedAction(data, entity));
		}
	}

	@Override
	public boolean modifyIsInSneakingPose(boolean original) {
		if(this.cfa$getCfaData().doCustomTravel(true))
			return this.cfa$getCfaData().getAction().FLAGS.contains(ActionFlag.CROUCHING);
		else
			return super.modifyIsInSneakingPose(original);
	}

	@Override
	public void wrapSetSwimming(boolean swimming, Operation<Void> original) {
		super.wrapSetSwimming(swimming && !this.cfa$getCfaData().isEnabled(), original);
	}

	@Override
	public void afterChangeLookDirectionMixin(double cursorDeltaX, double cursorDeltaY, CallbackInfo ci) {
		this.cfa$getCfaData().onLookAround();
	}

	@Override
	public boolean modifySneakiness(boolean original) {
		return super.modifySneakiness(original) && (!this.cfa$getCfaData().isEnabled() || this.cfa$getCfaData().getAction().FLAGS.contains(ActionFlag.ALLOW_STEALTH));
	}

	@Override
	public void wrapSetPose(EntityPose pose, Operation<Void> original) {
		super.wrapSetPose(this.replacePose(pose), original);
	}

	@Override
	public EntityPose modifyGetPose(EntityPose original) {
		return this.replacePose(super.modifyGetPose(original));
	}

	@Unique private EntityPose replacePose(EntityPose original) {
		CfaPlayerData data = this.cfa$getCfaData();
		if(!data.isEnabled() || switch(original) {
			case STANDING, SWIMMING, CROUCHING -> false; // Only allow replacing these specific Poses
			default -> true;
		}) return original;
		Set<ActionFlag> flags = data.getAction().FLAGS;
		if(flags.contains(ActionFlag.DIVING)) return EntityPose.SWIMMING;
		if(flags.contains(ActionFlag.CROUCHING)) return EntityPose.CROUCHING;
		return EntityPose.STANDING;
	}
}
