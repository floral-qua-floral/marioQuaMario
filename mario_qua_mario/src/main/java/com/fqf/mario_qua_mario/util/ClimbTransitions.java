package com.fqf.mario_qua_mario.util;

import com.fqf.charaformact_api.HelperGetter;
import com.fqf.charaformact_api.cfadata.CfaClientData;
import com.fqf.charaformact_api.cfadata.CfaReadableMotionData;
import com.fqf.charaformact_api.definitions.states.actions.WallboundActionDefinition;
import com.fqf.charaformact_api.definitions.states.actions.util.ActionTransitionDetails;
import com.fqf.charaformact_api.definitions.states.actions.util.EvaluatorEnvironment;
import com.fqf.charaformact_api.definitions.states.actions.util.SizeChangeBehavior;
import com.fqf.charaformact_api.util.CfaStat;
import com.fqf.charaformact_api.util.StatCategory;
import com.fqf.mario_qua_mario.MarioQuaMario;
import com.fqf.mario_qua_mario.Voicelines;
import com.fqf.mario_qua_mario.actions.generic.ClimbPole;
import com.fqf.mario_qua_mario.actions.wallbound.ClimbIntangibleDirectional;
import com.fqf.mario_qua_mario.actions.wallbound.ClimbWall;
import net.minecraft.block.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public class ClimbTransitions {
	public static boolean canClimbBlock(BlockState state, Direction direction) {
		if(direction.getAxis().isHorizontal() && canClimbBlock(state)) {
			Optional<Direction> facing = state.getOrEmpty(HorizontalFacingBlock.FACING);
			if(facing.isPresent())
				return facing.get().getAxis() == direction.getAxis(); // can climb the back face of ladders because why not

			if(state.isIn(MQMTags.SOMETIMES_CLIMBABLE_PANES))
				return MultifaceGrowthBlock.hasDirection(state, direction.rotateYClockwise())
						|| MultifaceGrowthBlock.hasDirection(state, direction.rotateYCounterclockwise());

			return true;
		}
		return false;
	}
	private static boolean isIntangibleClimbable(PlayerEntity mario, BlockPos pos, BlockState state) {
		return canClimbBlock(state) && state.getCollisionShape(mario.getWorld(), pos, ShapeContext.of(mario)).isEmpty();
	}
	private static boolean canClimbBlock(BlockState state) {
		return state.isIn(MQMTags.CLIMBABLE) && !state.isOf(Blocks.SCAFFOLDING);
	}

	private static boolean testBackFaceClimbability(PlayerEntity mario, BlockPos pos, Direction inDirection) {
		BlockPos adjacentPos = pos.offset(inDirection);
		BlockState adjacentState = mario.getWorld().getBlockState(adjacentPos);

		if(!isIntangibleClimbable(mario, adjacentPos, adjacentState)) return false;

		Optional<Direction> facing = adjacentState.getOrEmpty(HorizontalFacingBlock.FACING);
		return facing.map(direction -> direction.equals(inDirection.getOpposite())).orElseGet(
				() -> MultifaceGrowthBlock.hasDirection(adjacentState, inDirection.getOpposite()));

	}
	private static Direction[] getDirections() {
		return new Direction[]{
				Direction.SOUTH,
				Direction.EAST,
				Direction.NORTH,
				Direction.WEST
		};
	}
	public static @Nullable Direction getIntangibleClimbableDirectionality(PlayerEntity mario, BlockPos pos, BlockState state) {
		Direction[] directions = getDirections();

		if(isIntangibleClimbable(mario, pos, state)) {
			Optional<Direction> facing = state.getOrEmpty(HorizontalFacingBlock.FACING);
			if (facing.isPresent()) return facing.get().getOpposite();

			// this is dumb
			if(MultifaceGrowthBlock.hasDirection(state, directions[0])) return directions[0];
			if(MultifaceGrowthBlock.hasDirection(state, directions[1])) return directions[1];
			if(MultifaceGrowthBlock.hasDirection(state, directions[2])) return directions[2];
			if(MultifaceGrowthBlock.hasDirection(state, directions[3])) return directions[3];
		}

		if(testBackFaceClimbability(mario, pos, directions[0])) return directions[0];
		if(testBackFaceClimbability(mario, pos, directions[1])) return directions[1];
		if(testBackFaceClimbability(mario, pos, directions[2])) return directions[2];
		if(testBackFaceClimbability(mario, pos, directions[3])) return directions[3];

		return null;
	}

	public static boolean verifyIntangibleDirectionalClimbingLegality(PlayerEntity mario, BlockPos pos, Direction direction, boolean allowBackFace) {
		BlockState state = mario.getWorld().getBlockState(pos);
		if(isIntangibleClimbable(mario, pos, state)) {
			Optional<Direction> facing = state.getOrEmpty(HorizontalFacingBlock.FACING);
			if (facing.isPresent()) return facing.get().equals(direction.getOpposite());

			if(MultifaceGrowthBlock.hasDirection(state, direction)) return true;
		}
		return allowBackFace && testBackFaceClimbability(mario, pos, direction);
	}

	public static boolean isNonDirectional(BlockState state) {
		return !(state.contains(HorizontalFacingBlock.FACING)
				|| state.contains(MultifaceGrowthBlock.getProperty(Direction.SOUTH))
				|| state.contains(MultifaceGrowthBlock.getProperty(Direction.EAST))
				|| state.contains(MultifaceGrowthBlock.getProperty(Direction.NORTH))
				|| state.contains(MultifaceGrowthBlock.getProperty(Direction.WEST)));
	}

	public static boolean isNonSolidClimbable(CfaReadableMotionData data, BlockPos pos, BlockState state, boolean directionality) {
		PlayerEntity mario = data.getPlayer();
		boolean acceptableDirectionality;
		if(directionality) {
			acceptableDirectionality = getIntangibleClimbableDirectionality(mario, pos, state) != null;
		}
		else {
			acceptableDirectionality = isIntangibleClimbable(mario, pos, state) && isNonDirectional(state);
		}
		return acceptableDirectionality;
	}

	public static boolean inNonSolidClimbable(CfaReadableMotionData data, boolean directionality) {
		return isNonSolidClimbable(data, data.getPlayer().getBlockPos(), data.getPlayer().getBlockStateAtPos(), directionality);
	}

	private static boolean tryingToStartClimbingIntangible(CfaReadableMotionData data) {
		if(data.getInputs().JUMP.isPressed()) return true;
		return MarioQuaMario.CONFIG.doAutoLadder() && data.getRecordedCollisions().collidedHorizontally();
	}

	private static BlockPos getClimbingBlockPos(CfaClientData data) {
		PlayerEntity mario = data.getPlayer();
		BlockPos pos = mario.getBlockPos();
		if(isIntangibleClimbable(mario, pos, mario.getBlockStateAtPos()))
			return pos;

		Direction[] directions = getDirections();
		if(testBackFaceClimbability(mario, pos, directions[0])) return pos.offset(directions[0]);
		if(testBackFaceClimbability(mario, pos, directions[1])) return pos.offset(directions[1]);
		if(testBackFaceClimbability(mario, pos, directions[2])) return pos.offset(directions[2]);
		return pos.offset(directions[3]); // whatever!!
	}

	public static void playStepSound(CfaClientData data, long seed, BlockState state) {
		BlockSoundGroup group = state.getSoundGroup();
		data.playSound(group.getStepSound(), group.getPitch(), group.getVolume() * 0.15F, seed);
	}

	public static void playWallStepSound(CfaClientData data, long seed, boolean isIntangible) {
		if(data.getPlayer().isSneaky()) return;

		BlockState state;
		if(isIntangible) state = data.getPlayer().getBlockStateAtPos();
		else {
			WallboundActionDefinition.WallInfo wall = HelperGetter.getWallboundActionHelper().getWallInfo(data);
			World world = data.getPlayer().getWorld();
			findClimbableBlockState: {
				for(BlockPos block : wall.getWallBlocks(1)) {
					BlockState checkBlockState = world.getBlockState(block);
					if(ClimbTransitions.canClimbBlock(checkBlockState, Direction.fromRotation(wall.getWallYaw()))) {
						state = checkBlockState;
						break findClimbableBlockState;
					}
				}
				return;
			}
		}

		playStepSound(data, seed, state);
	}

	private static ActionTransitionDetails makeNonSolidClimbingTransition(Identifier targetActionID, boolean directionality) {
		return new ActionTransitionDetails(
				targetActionID,
				data -> inNonSolidClimbable(data, directionality) && (data.isServer() || tryingToStartClimbingIntangible(data)),
				EvaluatorEnvironment.CLIENT_CHECKED,
				SizeChangeBehavior.AUTOMATIC,
				data -> {
					data.centerLaterally();
					data.setForwardStrafeVel(0, 0);
				},
				(data, isSelf, seed) -> {
					data.voice(Voicelines.DUCK_JUMP, seed);
					playWallStepSound(data, seed, true);
				}
		);
	}

	public static final CfaStat CLIMB_JUMP_UP_VEL = new CfaStat(0.858, StatCategory.JUMP_VELOCITY);

	public static final CfaStat CLIMB_JUMP_OFF_VEL = new CfaStat(0.8, StatCategory.JUMP_VELOCITY);
	public static final CfaStat CLIMB_JUMP_OFF_HORIZ_VEL = new CfaStat(0.8, StatCategory.BACKWARD);

	public static final ActionTransitionDetails CLIMB_NON_SOLID_DIRECTIONAL = makeNonSolidClimbingTransition(ClimbIntangibleDirectional.ID, true);
	public static final ActionTransitionDetails CLIMB_NON_SOLID_NON_DIRECTIONAL = makeNonSolidClimbingTransition(ClimbPole.ID, false);
	public static final ActionTransitionDetails CLIMB_SOLID = new ActionTransitionDetails(
			ClimbWall.ID,
			data -> (MarioQuaMario.CONFIG.doAutoLadder() || data.getInputs().JUMP.isPressed()) &&
					data.getRecordedCollisions().getAnyMatch((collision, block) ->
					collision.direction().getAxis().isHorizontal() && canClimbBlock(block, collision.direction())) != null,
			EvaluatorEnvironment.CLIENT_ONLY,
			SizeChangeBehavior.AUTOMATIC,
			data -> data.setForwardStrafeVel(0, 0),
			(data, isSelf, seed) -> {
				data.voice(Voicelines.DUCK_JUMP, seed);
				playWallStepSound(data, seed, false);
			}
	);

	public static float yawOf(@Nullable Direction direction) {
		if(direction == null) return Float.NaN;
		return switch(direction) {
			case NORTH -> 180;
			case SOUTH -> 0;
			case WEST -> 90;
			case EAST -> -90;
			default -> throw new IllegalStateException("Direction has no yaw: " + direction + " :(");
		};
	}
}
