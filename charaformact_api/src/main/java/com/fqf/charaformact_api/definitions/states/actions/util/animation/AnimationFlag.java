package com.fqf.charaformact_api.definitions.states.actions.util.animation;

import com.fqf.charaformact_api.cfadata.CfaAnimatingData;
import net.minecraft.util.Identifier;

import java.util.Set;
import java.util.function.BiFunction;

public enum AnimationFlag {
	NO_RIGHT_ARM_SWING,
	NO_LEFT_ARM_SWING,
	NO_RIGHT_LEG_SWING,
	NO_LEFT_LEG_SWING,

	USE_RADIANS, // Makes math more efficient, but I find it annoying to use this

	CAN_RESET_ON_SELF, // animation will reset its progress when transitioning into itself, unless given DO_NOT_RESET_PROGRESS execution flag

	NOT_INTERPOLATED, // by default, animations are run once per tick, and the player interpolates between the poses. this disables that

	NO_HEAD_COUNTERROTATION, // disables system that tries to keep the player's head aligned with their real look angle.

	// Maybe one day I should add flags that allow an animation to ignore busy arms? Or cancel busy arm auto-positioning?

	ALWAYS_WRAP_ANGLES; // mostly relevant for interpolation

	public static final Set<AnimationFlag> NO_SWING_ARMS = Set.of(NO_RIGHT_ARM_SWING, NO_LEFT_ARM_SWING);
	public static final Set<AnimationFlag> NO_SWING_LIMBS = Set.of(NO_RIGHT_ARM_SWING, NO_LEFT_ARM_SWING,
			NO_RIGHT_LEG_SWING, NO_LEFT_LEG_SWING);

	public enum Execution {
		MIRROR, // Mirrors the animation horizontally
		DO_NOT_RESET_PROGRESS; // Applying this while entering an animation prevents it from resetting tick progress!

		public static final Set<Execution> NONE = Set.of();
		public static final Set<Execution> ONLY_MIRROR = Set.of(MIRROR);
		public static final BiFunction<CfaAnimatingData, Identifier, Set<Execution>> RANDOMLY_MIRROR =
				(data, prevAnimation) -> data.getPlayer().getRandom().nextBoolean() ? ONLY_MIRROR : NONE;
	}
}
