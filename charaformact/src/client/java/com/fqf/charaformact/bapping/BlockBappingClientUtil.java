package com.fqf.charaformact.bapping;

import com.fqf.charaformact.CharaFormAct;
import com.fqf.charaformact.compat.optional.SableCompatSafe;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayVertexConsumer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.ModelLoader;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.apache.commons.lang3.tuple.Triple;
import org.joml.Quaternionf;
import org.joml.Vector3dc;

public class BlockBappingClientUtil {
	public static void clientWorldTick(ClientWorld world) {
		BlockBappingUtil.commonWorldTick(world);
	}

	public static void renderBumpedBlock(ClientWorld world, WorldBapsInfo worldBaps, MatrixStack matrixStack, Vec3d cameraPos, BlockPos pos, boolean isBrittle) {
		float tickDelta = BlockBappingClientUtil.getTickDelta();
		Vec3d bumpOffset = BlockBappingClientUtil.calculateDubiousOffset(worldBaps, pos, tickDelta);

		Triple<Vec3d, Vector3dc, Quaternionf> bumpedBlockPosAndOrientation = SableCompatSafe.getPosAndOrientation(world, pos, tickDelta);
		Vec3d bumpedBlockPos = bumpedBlockPosAndOrientation.getLeft();
		Vector3dc bumpedBlockScale = bumpedBlockPosAndOrientation.getMiddle();
		Quaternionf bumpedBlockOrientation = bumpedBlockPosAndOrientation.getRight();

		double diffX = bumpedBlockPos.x + bumpOffset.x - cameraPos.x;
		double diffY = bumpedBlockPos.y + bumpOffset.y - cameraPos.y;
		double diffZ = bumpedBlockPos.z + bumpOffset.z - cameraPos.z;

		if(diffX * diffX + diffY * diffY + diffZ * diffZ < 1024) {
			matrixStack.push();

			float inherentScale = CharaFormAct.CONFIG.getInherentBumpedBlockScale();
			float inherentOffset = (1 - inherentScale) / 2;

			matrixStack.translate(diffX + inherentOffset, diffY + inherentOffset, diffZ + inherentOffset);
			matrixStack.multiply(bumpedBlockOrientation);
			matrixStack.scale(
					(float) (inherentScale * bumpedBlockScale.x()),
					(float) (inherentScale * bumpedBlockScale.y()),
					(float) (inherentScale * bumpedBlockScale.z())
			);

			if(isBrittle) {
				MatrixStack.Entry entry3 = matrixStack.peek();

				VertexConsumer vertexConsumer2 = new OverlayVertexConsumer(
						MinecraftClient.getInstance().getBufferBuilders().getEffectVertexConsumers().getBuffer(ModelLoader.BLOCK_DESTRUCTION_RENDER_LAYERS.get(9)), entry3, 1.0F
				);
				MinecraftClient.getInstance().getBlockRenderManager().renderDamage(
						world.getBlockState(pos),
						pos,
						world,
						matrixStack,
						vertexConsumer2
				);
			}

			VertexConsumerProvider.Immediate immediate = MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers();
			MinecraftClient.getInstance().getBlockRenderManager().renderBlock(
					world.getBlockState(pos),
					pos,
					world,
					matrixStack,
					immediate.getBuffer(RenderLayers.getMovingBlockLayer(world.getBlockState(pos))),
					false,
					world.getRandom()
			);

			BlockEntity entity = world.getBlockEntity(pos);
			if(entity != null) {
				MinecraftClient.getInstance().getBlockEntityRenderDispatcher().render(entity, getTickDelta(), matrixStack, immediate);
			}

			matrixStack.pop();
		}
	}

	public static float getTickDelta() {
		return MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false);
	}

	public static double calculateOffsetMagnitude(BumpingBlockInfo info, float tickDelta) {
		// For some reason it seems like the first call to this can have a really high tickDelta...???
		// It seems like it should always be starting close to 0, right? Since you'd think that we'd start the bap on
		// an actual tick... But instead it's often closer to 0.8 or 0.6?
		// So ordinarily this would result in the bap animation starting well into its first tick, resulting in the block
		// teleporting slightly when it starts. That's why we subtract 1 from ticksAlive, to try and prevent that. Then
		// we have to clamp it to a minimum of 0, because that means we start off with a ticksAlive of -1... Ugh.
		int ticksAlive = BumpingBlockInfo.BUMP_DURATION - (int) (info.FINISH_TIME - info.WORLD.getTime()) - 1;
		float progress = MathHelper.clamp((tickDelta + ticksAlive) / BumpingBlockInfo.BUMP_DURATION, 0, 1);
		return 0.5F * (1 - (2 * ((progress - 1) * (progress - 1)) - 1) * (2 * ((progress - 1) * (progress - 1)) - 1));
	}

	public static Vec3d calculateOffset(BumpingBlockInfo info, float tickDelta) {
		return new Vec3d(info.DISPLACEMENT_DIRECTION.getUnitVector()).multiply(calculateOffsetMagnitude(info, tickDelta));
	}

	public static Vec3d calculateDubiousOffset(World world, BlockPos pos, float tickDelta) {
		WorldBapsInfo worldInfo = BlockBappingUtil.getBapsInfo(world);
		if(worldInfo.ALL_BAPS.isEmpty()) return Vec3d.ZERO;
		else return calculateDubiousOffset(worldInfo, pos, tickDelta);
	}

	public static Vec3d calculateDubiousOffset(WorldBapsInfo worldInfo, BlockPos pos, float tickDelta) {
		AbstractBapInfo bapInfo = worldInfo.ALL_BAPS.get(pos);
		if(bapInfo instanceof BumpingBlockInfo bumpInfo) {
			return calculateOffset(bumpInfo, tickDelta);
		}
		return Vec3d.ZERO;
	}

	public static Vec3d calculateDubiousOffsetUnder(Entity entity, float tickDelta) {
		if(!entity.isOnGround()) return Vec3d.ZERO;
		return calculateDubiousOffset(entity.getWorld(), entity.getVelocityAffectingPos(), tickDelta);
	}
}
