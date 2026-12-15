package com.fqf.charaformact.mixin.player.data;

import com.fqf.charaformact.CharaFormAct;
import com.fqf.charaformact.cfadata.CfaServerPlayerData;
import com.fqf.charaformact.cfadata.injections.AdvCfaServerDataHolder;
import com.fqf.charaformact.registries.RegistryManager;
import com.fqf.charaformact.registries.power_granting.ParsedCharacter;
import com.fqf.charaformact.util.CfaNbtKeys;
import com.fqf.charaformact_api.cfadata.CfaAuthoritativeData;
import com.fqf.charaformact_api.cfadata.injections.CfaAuthoritativeDataHolder;
import com.fqf.charaformact_api.cfadata.injections.CfaTravelDataHolder;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Objects;

@Mixin(ServerPlayerEntity.class)
public class ServerPlayerCfaDataMixin implements AdvCfaServerDataHolder, CfaAuthoritativeDataHolder, CfaTravelDataHolder {
	@Shadow public ServerPlayNetworkHandler networkHandler;
	@Unique private final CfaServerPlayerData CFA_SERVER_DATA = new CfaServerPlayerData((ServerPlayerEntity) (Object) this);

	@Override public CfaAuthoritativeData cfa$getCfaAuthoritativeData() {
		return this.cfa$getCfaData();
	}

	@Override public @NotNull CfaServerPlayerData cfa$getCfaData() {
		return this.CFA_SERVER_DATA;
	}

	@Inject(
			method = "readCustomDataFromNbt",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/entity/player/PlayerEntity;readCustomDataFromNbt(Lnet/minecraft/nbt/NbtCompound;)V",
					shift = At.Shift.AFTER
			)
	)
	private void readCfaDataFromNbt(NbtCompound nbt, CallbackInfo ci) {
		if(nbt.contains(CfaNbtKeys.DATA, NbtElement.COMPOUND_TYPE)) {
			NbtCompound persistentCfaData = nbt.getCompound(CfaNbtKeys.DATA);

			boolean extraLogging = CharaFormAct.CONFIG.logNBTReadWrite();
			if(extraLogging) CharaFormAct.LOGGER.info("Reading player NBT:\nEnabled: {}\nCharacter: {}\nForm: {}",
					persistentCfaData.getBoolean(CfaNbtKeys.ENABLED),
					persistentCfaData.getString(CfaNbtKeys.CHARACTER),
					persistentCfaData.getString(CfaNbtKeys.FORM));

			if(persistentCfaData.getBoolean(CfaNbtKeys.ENABLED)) {
				String storedCharacterID = persistentCfaData.getString(CfaNbtKeys.CHARACTER);
				if(storedCharacterID.isEmpty()) {
					CharaFormAct.LOGGER.error("Shocking error: A player's NBT data claims the mod is enabled, but no character ID is stored?!");
				}
				else if(RegistryManager.CHARACTERS.containsId(Identifier.of(storedCharacterID))) {
					ParsedCharacter storedCharacter = Objects.requireNonNull(RegistryManager.CHARACTERS.get(Identifier.of(storedCharacterID)));
					String storedFormID = persistentCfaData.getString(CfaNbtKeys.FORM);
					if(storedFormID.isEmpty()) {
						CharaFormAct.LOGGER.error("Shocking error: A player's NBT data claims the mod is enabled, and a character ID is stored, but no form ID is stored?!");
					}
					else {
						if(!RegistryManager.FORMS.containsId(Identifier.of(storedFormID))) {
							CharaFormAct.LOGGER.error("A player's NBT data contains an invalid Form ID: {}." +
									" The player will instead be set to their character's default form state.", storedFormID);
							storedFormID = storedCharacter.INITIAL_FORM.ID.toString();
						}

						if(extraLogging)
							CharaFormAct.LOGGER.info("Loaded a full set of CFA Data from NBT. This is {} in {} form.", storedCharacterID, storedFormID);

						CfaServerPlayerData data = this.cfa$getCfaData();
						if(this.networkHandler == null) {
							if(extraLogging)
								CharaFormAct.LOGGER.info("Player is not yet ready for networking. Assigning silently for later synchronization...");
							data.setupVariablesBeforeInitialApply(
									storedCharacter,
									RegistryManager.FORMS.get(Identifier.of(storedFormID))
							);

							// Barebones fix for MC-17876. Other mods fix it more robustly, but having at least this
							// minimal fix is basically mandatory for CFA's "multiple health bars" functionality, so I
							// put it here.
							if(nbt.contains("Health", NbtElement.NUMBER_TYPE))
								data.initialHealth = nbt.getFloat("Health");
						}
						else {
							if(extraLogging) CharaFormAct.LOGGER.info("Syncing data from NBT...");
							data.assignCharacter(storedCharacterID);
							data.assignForm(storedFormID);
						}
					}
				}
				else CharaFormAct.LOGGER.error("A player's NBT data contains an invalid Character ID: {}", storedCharacterID);
			}
		}
	}
}
