package com.fqf.charaformact.mixin.client.interception;

import net.minecraft.client.network.ClientPlayerInteractionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPlayerInteractionManager.class)
public interface ClientInteractionManagerAccessor {
	@Accessor
	void setBlockBreakingCooldown(int cooldown);
}
