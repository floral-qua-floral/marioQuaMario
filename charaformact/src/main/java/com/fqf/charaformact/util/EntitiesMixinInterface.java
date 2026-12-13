package com.fqf.charaformact.util;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.MovementType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.function.BiConsumer;

public interface EntitiesMixinInterface {
	default void cfa$onStartedTrackingBy(ServerPlayerEntity player) {

	}

	default boolean cfa$doLivingEntityTravel() {
		return true;
	}

	default boolean cfa$shouldStepOnBlock() {
		return true;
	}

	default float cfa$calculateNextStepSoundDistance(Operation<Float> original) {
		return original.call();
	}

	default void cfa$afterMounting(Entity mount) {

	}

	default boolean cfa$isInSneakingPose(boolean vanillaResult) {
		return vanillaResult;
	}

	default boolean cfa$canSetSwimming() {
		return true;
	}

	default float cfa$modifyBodyRotationForTurnHead(float bodyRotation) {
		return bodyRotation;
	}

	default void cfa$wrapPushAwayFrom(Entity entity, Operation<Void> original) {
		original.call(entity);
	}

	default void cfa$afterChangeLookDirection() {

	}

	default float cfa$modifyDamageRightBeforeApplication(float original) {
		return original;
	}

	default boolean cfa$canBeSneaky() {
		return true;
	}

	default EntityPose cfa$replaceCurrentPose(EntityPose original) {
		return original;
	}

	default boolean cfa$allowSwimmingPoseLean() {
		return true;
	}

	default boolean cfa$isClimbing(boolean original) {
		return original;
	}

	default void cfa$wrapMove(BiConsumer<MovementType, Vec3d> wrappedMethod, MovementType movementType, Vec3d movement) {
		wrappedMethod.accept(movementType, movement);
	}
}
