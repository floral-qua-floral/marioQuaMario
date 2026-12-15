package com.fqf.charaformact.compat.optional;

import com.fqf.charaformact.bapping.BlockBappingUtil;
import com.fqf.charaformact.util.BlockCollisionFinder;
import com.google.common.collect.ImmutableSet;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.apache.commons.lang3.tuple.ImmutableTriple;
import org.apache.commons.lang3.tuple.Triple;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3dc;

public class SableCompatSafe {
	public static final boolean SABLE_PRESENT = FabricLoader.getInstance().isModLoaded("sable");

	public static Triple<Vec3d, Vector3dc, Quaternionf> getPosAndOrientation(World world, BlockPos pos, float tickDelta) {
		Vec3d posAsDoubles = Vec3d.of(pos);

		// Had to comment this out because I can't actually depend on Sable if I'm using an old version of Loom.
		// But I need to use an old version of Loom in order to maintain Sinytra compatibility. Annoying...
		SubLevelAccess subLevelAccess = SableCompanion.INSTANCE.getContaining(world, pos);

		if(subLevelAccess != null) {
			Pose3dc pose = subLevelAccess.lastPose().lerp(subLevelAccess.logicalPose(), tickDelta, new Pose3d());

			// Transform the position to global space
			return new ImmutableTriple<>(pose.transformPosition(posAsDoubles), pose.scale(), new Quaternionf(pose.orientation()));
		}

		return new ImmutableTriple<>(posAsDoubles, new Vector3d(1), new Quaternionf());
	}

	public static void tryPostHocSableBaps(PlayerEntity entity, Vec3d preMovePos, Box preMoveBox) {
		if(!SABLE_PRESENT) return;
		if(!entity.verticalCollision && !entity.horizontalCollision) return;

		Vec3d deltaPos = entity.getPos().subtract(preMovePos);

		if(!SableCompanion.INSTANCE.getAllIntersecting(
				entity.getWorld(), new BoundingBox3d(preMoveBox.stretch(deltaPos))
		).iterator().hasNext()) return;

		Direction.Axis greaterAxis = Math.abs(deltaPos.x) > Math.abs(deltaPos.z) ? Direction.Axis.X : Direction.Axis.Z;
		Direction.Axis lesserAxis = greaterAxis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
		LongSet bappedBlocks = new LongOpenHashSet(0);

		preMoveBox = bapSableBlocksAlongAxis(entity, preMoveBox, deltaPos, greaterAxis, bappedBlocks);
		preMoveBox = bapSableBlocksAlongAxis(entity, preMoveBox, deltaPos, Direction.Axis.Y, bappedBlocks);
		bapSableBlocksAlongAxis(entity, preMoveBox, deltaPos, lesserAxis, bappedBlocks);
	}

	private static final boolean ALLOW_HORIZONTAL_SABLE_BAPS = true;
	private static Box bapSableBlocksAlongAxis(
			PlayerEntity entity,
			Box preMoveBox,
			Vec3d deltaPos,
			Direction.Axis axis,
			LongSet bappedBlocks
	) {
		double componentAlongAxis = deltaPos.getComponentAlongAxis(axis);
		componentAlongAxis += Math.signum(componentAlongAxis) * 0.0625;
		Vec3d deltaPosAlongAxis = Vec3d.ZERO.withAxis(axis, componentAlongAxis);
		Direction direction = Direction.from(axis, componentAlongAxis < 0 ? Direction.AxisDirection.NEGATIVE : Direction.AxisDirection.POSITIVE);
		int bapStrength = (axis.isHorizontal() && !ALLOW_HORIZONTAL_SABLE_BAPS) ? 0 : entity.cfa$getCfaData().getBapStrength(direction);
		preMoveBox = preMoveBox.offset(deltaPosAlongAxis);

		Box flattenedBox = switch(direction) {
			case DOWN -> preMoveBox.withMaxY(preMoveBox.minY);
			case UP -> preMoveBox.withMinY(preMoveBox.maxY);
			case NORTH -> preMoveBox.withMaxZ(preMoveBox.minZ);
			case SOUTH -> preMoveBox.withMinZ(preMoveBox.maxZ);
			case WEST -> preMoveBox.withMaxX(preMoveBox.minX);
			case EAST -> preMoveBox.withMinX(preMoveBox.maxX);
		};

		if(bapStrength > 0 && (axis.isVertical() ? entity.verticalCollision : (entity.horizontalCollision && !entity.collidedSoftly)))
			for(BlockPos subLevelBlock : getSubLevelBlocks(entity, flattenedBox.stretch(deltaPosAlongAxis)))
				if (bappedBlocks.add(subLevelBlock.asLong())) {
					BlockBappingUtil.attemptBap(
							entity.cfa$getCfaData(), entity.getWorld(),
							subLevelBlock, direction, bapStrength,
							true
					);
				}
		return preMoveBox;
	}

	private static Iterable<BlockPos> getSubLevelBlocks(Entity entity, Box box) {
		World world = entity.getWorld();
		BoundingBox3dc globalSpaceBox = new BoundingBox3d(box);
		ImmutableSet.Builder<BlockPos> nonEmptyBlocks = ImmutableSet.builder();
		for(SubLevelAccess subLevelAccess : SableCompanion.INSTANCE.getAllIntersecting(world, globalSpaceBox))
			for(BlockCollisionFinder.VoxelShapeWithBlockPos collision : BlockCollisionFinder.getBlockCollisionsWithPositions(
					world, entity,
					globalSpaceBox.transformInverse(subLevelAccess.logicalPose(), new BoundingBox3d()).toMojang()
			))
				nonEmptyBlocks.add(collision.pos());
		return nonEmptyBlocks.build();
	}
}
