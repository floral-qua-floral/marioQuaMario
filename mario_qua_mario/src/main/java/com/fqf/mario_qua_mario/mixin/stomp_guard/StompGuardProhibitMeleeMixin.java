package com.fqf.mario_qua_mario.mixin.stomp_guard;

import com.fqf.mario_qua_mario.util.MQMEventListeners;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(MeleeAttackGoal.class)
public class StompGuardProhibitMeleeMixin {
	@Shadow @Final protected PathAwareEntity mob;

	@WrapMethod(method = "canAttack")
	private boolean cannotAttackThroughStompGuard(LivingEntity target, Operation<Boolean> original) {
		if(original.call(target)) {
			if(target instanceof ServerPlayerEntity mario) {
				return !MQMEventListeners.testStompGuard(mario, this.mob);
			}
		}
		return false;
	}
}
