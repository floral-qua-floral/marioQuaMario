package com.fqf.charaformact.mixin.client.player.data;

import com.fqf.charaformact.cfadata.injections.AdvCfaAbstractClientDataHolder;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(AbstractClientPlayerEntity.class)
public abstract class AbstractClientPlayerEntityMixin implements AdvCfaAbstractClientDataHolder {

}
