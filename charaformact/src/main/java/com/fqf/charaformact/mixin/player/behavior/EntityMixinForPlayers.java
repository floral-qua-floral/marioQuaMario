package com.fqf.charaformact.mixin.player.behavior;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.MovementType;
import net.minecraft.fluid.Fluid;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixinForPlayers {
	@Shadow public abstract float getYaw();

	@Shadow public abstract Vec3d getVelocity();

	@Shadow public abstract void setVelocity(Vec3d velocity);

	@Shadow public float distanceTraveled;

	@Shadow public abstract World getWorld();

	@Shadow public int age;

	@Shadow public abstract Vec3d getPos();

	@Shadow public abstract boolean isSprinting();

	@Shadow public abstract boolean hasNoGravity();

	@Shadow public abstract void setNoGravity(boolean noGravity);

	@Inject(method = "onStartedTrackingBy", at = @At("HEAD"))
	public void syncCfaDataToTracker(ServerPlayerEntity player, CallbackInfo ci) {

	}

	@WrapMethod(method = "stepOnBlock")
	public boolean conditionallyStepOnBlock(BlockPos pos, BlockState state, boolean playSound, boolean emitEvent, Vec3d movement, Operation<Boolean> original) {
		return original.call(pos, state, playSound, emitEvent, movement);
	}

	@WrapMethod(method = "playStepSounds")
	public void conditionallyPlayStepSounds(BlockPos pos, BlockState state, Operation<Void> original) {
		original.call(pos, state);
	}

	@WrapMethod(method = "calculateNextStepSoundDistance")
	public float calculateAppearanceBasedStepSoundDistance(Operation<Float> original) {
		return original.call();
	}

	@Inject(method = "startRiding(Lnet/minecraft/entity/Entity;Z)Z", at = @At("RETURN"))
	public void enterMountedActionAfterMounting(Entity entity, boolean force, CallbackInfoReturnable<Boolean> cir) {

	}

	@ModifyReturnValue(method = "isInSneakingPose", at = @At("RETURN"))
	public boolean modifyIsInSneakingPose(boolean original) {
		return original;
	}

	@WrapMethod(method = "setSwimming")
	public void wrapSetSwimming(boolean swimming, Operation<Void> original) {
		original.call(swimming);
	}

	@Inject(method = "changeLookDirection", at = @At("RETURN"))
	public void afterChangeLookDirectionMixin(double cursorDeltaX, double cursorDeltaY, CallbackInfo ci) {

	}

	@ModifyReturnValue(method = "isSneaky", at = @At("RETURN"))
	public boolean modifySneakiness(boolean original) {
		return original;
	}

	@WrapMethod(method = "setPose")
	public void wrapSetPose(EntityPose pose, Operation<Void> original) {
		original.call(pose);
	}

	@ModifyReturnValue(method = "getPose", at = @At("RETURN"))
	public EntityPose modifyGetPose(EntityPose original) {
		return original;
	}

	@WrapMethod(method = "move")
	public void wrapMove(MovementType movementType, Vec3d movement, Operation<Void> original) {
		original.call(movementType, movement);
	}

	/** @noinspection BooleanMethodIsAlwaysInverted*/ // jesse what are you talking about
	@WrapMethod(method = "updateMovementInFluid")
	public boolean wrapUpdateMovementInFluid(TagKey<Fluid> tag, double speed, Operation<Boolean> original) {
		return original.call(tag, speed);
	}
}
