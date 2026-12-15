package com.fqf.charaformact.mixin.player.behavior;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixinForPlayers extends EntityMixinForPlayers {
	@Shadow public float bodyYaw;

	@WrapMethod(method = "turnHead")
	public float wrapTurnHead(float bodyRotation, float headRotation, Operation<Float> original) {
		return original.call(bodyRotation, headRotation);
	}

	@WrapMethod(method = "pushAwayFrom")
	public void pushAwayFromMixin(Entity entity, Operation<Void> original) {
		original.call(entity);
	}

	@WrapOperation(
			method = "updateLeaningPitch",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/entity/LivingEntity;isInSwimmingPose()Z"
			)
	)
	public boolean canDoSwimmingPoseLean(LivingEntity instance, Operation<Boolean> original) {
		return original.call(instance);
	}

	@WrapMethod(method = "isClimbing")
	public boolean wrapIsClimbing(Operation<Boolean> original) {
		return original.call();
	}

	@WrapMethod(method = "updateLimbs(F)V")
	public void wrapUpdateLimbs(float posDelta, Operation<Void> original) {
		original.call(posDelta);
	}
}
