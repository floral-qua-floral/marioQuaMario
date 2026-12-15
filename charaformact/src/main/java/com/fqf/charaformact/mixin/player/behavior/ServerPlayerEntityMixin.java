package com.fqf.charaformact.mixin.player.behavior;

import com.fqf.charaformact.cfadata.CfaServerPlayerData;
import com.fqf.charaformact.cfadata.injections.AdvCfaServerDataHolder;
import com.fqf.charaformact.packets.CfaDataPackets;
import com.fqf.charaformact.registries.ParsedCollisionAttack;
import com.fqf.charaformact.util.CfaGamerules;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.entity.MovementType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityMixin extends PlayerEntityMixin implements AdvCfaServerDataHolder {
	@Shadow public abstract ServerWorld getServerWorld();

	@WrapOperation(method="requestTeleportAndDismount", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerPlayerEntity;setPosition(DDD)V"))
	private void preventSetPositionWhileDismounting(ServerPlayerEntity instance, double x, double y, double z, Operation<Void> original) {
		CfaServerPlayerData data = this.cfa$getCfaData();
		if(data.doDismountRepositioning())
			original.call(instance, x, y, z);
	}

	// From PlayerEntityMixin:
	@Override
	public float modifyDamageImmediatelyBeforeApplication(float original) {
		CfaServerPlayerData data = this.cfa$getCfaData();
		if(data.getHealthBarCount() <= 1) return original;

		float damageToRevert = data.getHealthWithinForm();
		if(original <= damageToRevert) return original;

		float overkillDamage = (original - damageToRevert)
				* (float) this.getServerWorld().getGameRules().get(CfaGamerules.DAMAGE_PAST_REVERSION_MULTIPLIER).get();

		return damageToRevert + overkillDamage;
	}

	// From EntityMixinForPlayers:
	@Override
	public void syncCfaDataToTracker(ServerPlayerEntity player, CallbackInfo ci) {
		CfaDataPackets.syncCfaDataToPlayerS2C((ServerPlayerEntity) (Object) this, player);
	}

	@Unique private int ticksAfterCollisionAttack;
	@Override
	public void wrapMove(MovementType movementType, Vec3d movement, Operation<Void> original) {
		CfaServerPlayerData data = this.cfa$getCfaData();
		Vec3d oldMovement = movement;
		int time = this.age;
		if(
				data.isEnabled() && data.doCustomTravel(false) && !data.getAction().COLLISION_ATTACKS.isEmpty()
						&& (movementType == MovementType.PLAYER || movementType == MovementType.SELF)
						&& time != this.ticksAfterCollisionAttack && time != this.ticksAfterCollisionAttack - 1
		)
			for (ParsedCollisionAttack collisionAttack : data.getAction().COLLISION_ATTACKS)
				if(collisionAttack.shouldAttempt(data, movement, movementType))
					movement = collisionAttack.moveHook(data, movement);

		super.wrapMove(movementType, movement, original);
		if(!oldMovement.equals(movement)) this.ticksAfterCollisionAttack = time + 1;
	}
}
