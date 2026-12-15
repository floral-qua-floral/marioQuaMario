package com.fqf.charaformact.util;

import it.unimi.dsi.fastutil.objects.ObjectDoubleImmutablePair;
import it.unimi.dsi.fastutil.objects.ObjectDoublePair;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockCollisionSpliterator;
import net.minecraft.world.CollisionView;
import org.jetbrains.annotations.NotNull;

import java.util.HashSet;
import java.util.Set;

public class BlockCollisionFinder {
	// Get a list of collided block positions AND the maximum distance that the bounding box can move on the given axis
	// until it hits those block positions.
	public static ObjectDoublePair<Set<BlockPos>> getCollidedBlockPositions(Entity movingEntity, Box box, double motion, Direction.Axis axis) {
		Box stretchedBox = box.stretch(Vec3d.ZERO.withAxis(axis, motion));

		Iterable<VoxelShapeWithBlockPos> collideBlocks = getBlockCollisionsWithPositions( movingEntity.getWorld(), movingEntity, stretchedBox);

		Set<BlockPos> collideWithBlockPositions = new HashSet<>();
		double absSmallestOffsetFound = Math.abs(motion);

		Box bumpingBox;
		if(axis.isHorizontal() && movingEntity.isOnGround()) bumpingBox = box.withMinY(box.minY + movingEntity.getStepHeight());
		else bumpingBox = box;

		for(VoxelShapeWithBlockPos positionedShape : collideBlocks) {
			double maxDist = positionedShape.shape().calculateMaxDistance(axis, bumpingBox, motion);

			if(Math.abs(maxDist) == absSmallestOffsetFound && maxDist != motion) collideWithBlockPositions.add(positionedShape.pos());
			else if(Math.abs(maxDist) < absSmallestOffsetFound) {
				collideWithBlockPositions.clear();
				collideWithBlockPositions.add(positionedShape.pos());
				absSmallestOffsetFound = Math.abs(maxDist);
			}
		}

		return new ObjectDoubleImmutablePair<>(collideWithBlockPositions, absSmallestOffsetFound * Math.signum(motion));
	}

	public static Iterable<VoxelShapeWithBlockPos> getBlockCollisionsWithPositions(
			CollisionView world,
			Entity movingEntity,
			Box box
	) {
		return () -> new BlockCollisionSpliterator<>(world, movingEntity, box, false, (pos, voxelShape) -> new VoxelShapeWithBlockPos(voxelShape, pos.toImmutable()));
	}

	public record VoxelShapeWithBlockPos(@NotNull VoxelShape shape, @NotNull BlockPos pos) {

	}
}
