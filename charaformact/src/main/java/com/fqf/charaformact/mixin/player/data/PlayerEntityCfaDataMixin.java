package com.fqf.charaformact.mixin.player.data;

import com.fqf.charaformact.CharaFormAct;
import com.fqf.charaformact.cfadata.CfaPlayerData;
import com.fqf.charaformact.cfadata.injections.AdvCfaDataHolder;
import com.fqf.charaformact.util.CfaNbtKeys;
import com.fqf.charaformact_api.cfadata.injections.CfaDataHolder;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntity.class)
public abstract class PlayerEntityCfaDataMixin implements AdvCfaDataHolder, CfaDataHolder {
	@Inject(
			method = "writeCustomDataToNbt",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/entity/LivingEntity;writeCustomDataToNbt(Lnet/minecraft/nbt/NbtCompound;)V",
					shift = At.Shift.AFTER
			)
	)
	private void writeCfaDataToNBT(NbtCompound nbt, CallbackInfo ci) {
		NbtCompound persistentData = new NbtCompound();
		CfaPlayerData data = cfa$getCfaData();

		boolean enabled = data.isEnabled();
		persistentData.putBoolean(CfaNbtKeys.ENABLED, enabled);
		if(enabled) {
			persistentData.putString(CfaNbtKeys.CHARACTER, data.getCharacterID().toString());
			persistentData.putString(CfaNbtKeys.FORM, data.getFormID().toString());
		}

		if(CharaFormAct.CONFIG.logNBTReadWrite()) CharaFormAct.LOGGER.info("Writing player NBT:\nEnabled: {}\nCharacter: {}\nForm: {}",
				persistentData.getBoolean(CfaNbtKeys.ENABLED),
				persistentData.getString(CfaNbtKeys.CHARACTER),
				persistentData.getString(CfaNbtKeys.FORM));

		nbt.put(CfaNbtKeys.DATA, persistentData);
	}
}
