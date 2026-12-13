package com.fqf.mario_qua_mario.mixin.client.squash;

import com.fqf.mario_qua_mario.util.Squashable;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntitySquashabilityMixin extends Entity implements Squashable {
	@Shadow public abstract boolean isDead();

	public LivingEntitySquashabilityMixin(EntityType<?> type, World world) {
		super(type, world);
	}

	@Unique private boolean squashed;
	@Unique private int squashStartAge;
	@Unique private static final int SQUASH_DURATION = 15;

	@Inject(method = "tick", at = @At("HEAD"))
	private void resetSquashed(CallbackInfo ci) {
		if(this.squashed && !this.isDead() && this.age >= this.squashStartAge + SQUASH_DURATION)
			this.squashed = false;
	}

	@Override
	public void cfa$squash() {
		this.squashed = true;
		this.squashStartAge = this.age;
	}

	@Override
	public boolean cfa$isSquashed() {
		return this.squashed;
	}

	@Override
	public float cfa$getSquashProgress(float tickDelta) {
		if(this.squashed) return (((float) (this.age - this.squashStartAge)) + tickDelta) / SQUASH_DURATION;
		return 0;
	}
}
