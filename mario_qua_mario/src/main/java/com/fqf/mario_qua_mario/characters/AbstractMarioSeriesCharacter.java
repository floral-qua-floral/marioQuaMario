package com.fqf.mario_qua_mario.characters;

import com.fqf.charaformact_api.cfadata.CfaAuthoritativeData;
import com.fqf.charaformact_api.cfadata.CfaData;
import com.fqf.charaformact_api.definitions.states.AttributeModifierInstruction;
import com.fqf.charaformact_api.definitions.states.CharacterDefinition;
import com.fqf.charaformact_api.definitions.states.attachments.StateAttachmentKey;
import com.fqf.mario_qua_mario.MarioQuaMario;
import com.fqf.mario_qua_mario.actions.airborne.Fall;
import com.fqf.mario_qua_mario.actions.airborne.LavaBoost;
import com.fqf.mario_qua_mario.actions.mounted.Mounted;
import com.fqf.mario_qua_mario.forms.Super;
import com.fqf.mario_qua_mario.util.MQMGamerules;
import com.fqf.mario_qua_mario.util.MQMTags;
import com.fqf.mario_qua_mario.util.MarioVars;
import com.fqf.mario_qua_mario.util.Powers;
import com.google.common.collect.ImmutableSet;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.NotNull;

public abstract class AbstractMarioSeriesCharacter implements CharacterDefinition {

	@Override public @NotNull Identifier defineInitialAction() {
		return Fall.ID;
	}
	@Override public @NotNull Identifier defineInitialForm() {
		return Super.ID;
	}

	@Override public @NotNull Identifier chooseMountedAction(CfaData data, Entity vehicle) {
		return Mounted.ID;
	}

	@Override
	public float modifyIncomingDamage(CfaAuthoritativeData data, DamageSource source, float amount) {
		float multiplier = (float) data.getPlayer().getWorld().getGameRules().get(MQMGamerules.INCOMING_DAMAGE_MULTIPLIER).get();

		if(source.isIn(MQMTags.TRIGGERS_LAVA_BOOST) && data.get(LavaBoost.COOLDOWN) < data.getPlayer().age) {
			// See if we can find a spot to eject Mario to?
			Vec3d ejectionLocation = LavaBoost.findLavaBoostEjectionSpot(data);

			if(ejectionLocation != null) {
				ServerPlayerEntity player = data.getPlayer();
				player.requestTeleport(player.getX(), player.getY(), player.getZ());
				data.forceActionTransition(Fall.ID, LavaBoost.ID);
				data.put(LavaBoost.COOLDOWN, data.getPlayer().age + 20);
				MarioQuaMario.LOGGER.info("Lava boost ejection to {}", ejectionLocation.y);
				return 4 * multiplier;
			}
		}

		return amount * multiplier;
	}

	@Override public void accumulatePowers(ImmutableSet.Builder<String> builder) {
		builder.add(
				Powers.DROP_COINS,
				Powers.LIGHTNING_SHRINKS,
				Powers.CEILING_CLIPPING,
				Powers.STOMP_GUARD
		);
	}
	@Override public void accumulateAttributeModifiers(ImmutableSet.Builder<AttributeModifierInstruction> builder) {
		builder.add(
				new AttributeModifierInstruction.Constant(
						EntityAttributes.GENERIC_SAFE_FALL_DISTANCE,
						8,
						EntityAttributeModifier.Operation.ADD_VALUE
				),
				new AttributeModifierInstruction.Constant(
						EntityAttributes.GENERIC_ATTACK_SPEED,
						1.7,
						EntityAttributeModifier.Operation.ADD_VALUE
				),
				new AttributeModifierInstruction.Constant(
						EntityAttributes.GENERIC_ATTACK_SPEED,
						-0.7,
						EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
				),
				new AttributeModifierInstruction.Dynamic(
						EntityAttributes.GENERIC_ATTACK_DAMAGE,
						data -> data.getPlayer().getMainHandStack().isEmpty() ? 1 : 0,
						EntityAttributeModifier.Operation.ADD_VALUE
				)
		);
	}

	public static final StateAttachmentKey<MarioVars> MARIO_DATA =
			StateAttachmentKey.character(MarioVars::new);

	@Override
	public void commonTick(CfaData data) {
		MarioVars vars = data.get(MARIO_DATA);
		vars.canDoubleJumpTicks--;
		vars.canTripleJumpTicks--;
		switch(data.getActionCategory()) {
			case AIRBORNE -> {
				if(vars.pSpeed < 1)
					vars.pSpeed -= 0.1; // P-Speed decays while airborne, unless it's full
			}
			case AQUATIC ->
					vars.pSpeed -= 0.225; // P-Speed decays faster while waterborne
			default ->
				// P-Speed is wiped while grounded, mounted, on a wall, or in a Generic action
				// Individual actions can change this by assigning a value to P-Speed themselves!
					vars.pSpeed = 0;
		}
	}

	@Override public void serverTick(CfaAuthoritativeData data) {
		data.get(MARIO_DATA).stompGuardRemainingTicks--;
	}
}
