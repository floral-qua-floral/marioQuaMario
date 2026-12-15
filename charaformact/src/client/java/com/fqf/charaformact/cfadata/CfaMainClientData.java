package com.fqf.charaformact.cfadata;

import com.fqf.charaformact.CharaFormAct;
import com.fqf.charaformact.appearance.ParsedCommonAppearance;
import com.fqf.charaformact.bapping.BlockBappingUtil;
import com.fqf.charaformact.cfadata.equipment.PlayerEquipmentData;
import com.fqf.charaformact.cfadata.util.ActiveAnimation;
import com.fqf.charaformact.cfadata.util.AdvancedArrangement;
import com.fqf.charaformact.compat.optional.SableCompatSafe;
import com.fqf.charaformact.registries.ParsedCfaState;
import com.fqf.charaformact.registries.actions.AbstractParsedAction;
import com.fqf.charaformact.registries.actions.ParsedActionHelper;
import com.fqf.charaformact.registries.actions.TransitionPhase;
import com.fqf.charaformact.registries.power_granting.ParsedForm;
import com.fqf.charaformact.util.AdvancedWallInfo;
import com.fqf.charaformact.util.BlockCollisionFinder;
import com.fqf.charaformact.util.DirectionBasedWallInfo;
import com.fqf.charaformact_api.cfadata.util.CollisionMatcher;
import com.fqf.charaformact_api.cfadata.util.RecordedCollision;
import com.fqf.charaformact_api.cfadata.util.RecordedCollisionSet;
import com.fqf.charaformact_api.definitions.states.actions.util.ActionCategory;
import com.fqf.charaformact_api.definitions.states.actions.util.ActionFlag;
import com.fqf.charaformact_api.definitions.states.actions.util.animation.AnimationFlag;
import com.fqf.charaformact_api.definitions.states.actions.util.animation.HandPreference;
import com.fqf.charaformact_api.definitions.states.actions.util.animation.camera.CameraAnimation;
import com.fqf.charaformact_api.definitions.states.actions.util.animation.camera.CameraAnimationSet;
import com.fqf.charaformact_api.interfaces.BapResult;
import it.unimi.dsi.fastutil.objects.ObjectDoublePair;
import net.minecraft.client.input.Input;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.entity.MovementType;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2d;
import org.joml.Vector3f;

import java.util.*;
import java.util.function.Consumer;

public class CfaMainClientData extends CfaMoveableData implements CfaClientDataImpl {
	private final ClientPlayerEntity PLAYER;
	public final CfaAppearanceData<CfaMainClientData> APPEARANCE_DATA;
	private final PlayerEquipmentData EQUIPMENT_DATA;
	public CfaMainClientData(ClientPlayerEntity player) {
		super();
		this.PLAYER = player;
		this.APPEARANCE_DATA = new CfaAppearanceData<>(this);
		this.EQUIPMENT_DATA = new PlayerEquipmentData(this);
	}
	@Override public ClientPlayerEntity getPlayer() {
		return PLAYER;
	}

	@Override
	public void disableInternal() {
		super.disableInternal();
		this.EQUIPMENT_DATA.reset();
	}

	@Override public boolean setForm(ParsedForm newForm, boolean isReversion, long seed) {
		ParsedForm oldForm = this.getForm();
		boolean formChanged = super.setForm(newForm, isReversion, seed);
		if(formChanged) {
			this.handlePowerTransitionSound(isReversion, oldForm, newForm, seed);
			this.APPEARANCE_DATA.conditionallyFlicker();
		}
		return formChanged;
	}

	private CameraAnimation currentCameraAnimation;
	private long cameraAnimationStartTime;
	private boolean attemptFinish;
	private boolean readyForReplacement;

	@Override public void setActionTransitionless(AbstractParsedAction action) {
		this.handleSlidingSound(action);
//		this.PLAYER.cfa$getOldAnimationData().replaceAnimation(this, action.PIECEMEAL_ANIMATION, -1);

		if(action != this.getAction()) {
			this.playCameraAnimation(action.CAMERA_ANIMATIONS);
		}

		super.setActionTransitionless(action);
		this.APPEARANCE_DATA.updateAction();
	}

	@Override
	public void playCameraAnimation(CameraAnimationSet animationSet) {
		CameraAnimation newAnim = animationSet == null ? null : switch (animationSet.optionGetter().get()) {
			case AUTHENTIC -> animationSet.authentic();
			case GENTLE -> {
				CameraAnimation gentleAnimation = animationSet.gentle();
				yield gentleAnimation == null ? animationSet.authentic() : gentleAnimation;
			}
			case MINIMAL -> animationSet.minimal();
		};

		if(newAnim == this.currentCameraAnimation && !this.readyForReplacement) return;

		if(newAnim != null) {
			this.currentCameraAnimation = newAnim;
			this.cameraAnimationStartTime = this.getPlayer().getWorld().getTime();
			this.attemptFinish = false;
			this.readyForReplacement = false;
		}
		else this.attemptFinish = true;
	}

	public boolean animatingCamera() {
		return this.isEnabled() && this.currentCameraAnimation != null && !this.getPlayer().isSleeping();
	}

	public void mutateCamera(AdvancedArrangement cameraArrangement, float tickDelta) {
		float cameraAnimationTime = (float) (this.getPlayer().getWorld().getTime() - this.cameraAnimationStartTime - 1) + tickDelta;

		float progress = this.currentCameraAnimation.progressHandler().progressCalculator().calculateProgress(this, cameraAnimationTime);

		this.readyForReplacement = progress >= this.currentCameraAnimation.progressHandler().minProgressToFinish();

		if(this.attemptFinish && this.readyForReplacement) {
			this.currentCameraAnimation = null;
			this.attemptFinish = false;
		}
		else {
			// This could be modernized to use AppearanceData and be a part AnimationDefinition, but tbh i don't wanna
			// NOTE FOR FUTURE ME: ALSO the existence of minProgressToFinish means it's not as simple as just replacing
			// progress handlers & mutators with a single mutator!!!!!!!! don't try it thinking it'll be easy!!!!!! >:(
			cameraArrangement.store(AdvancedArrangement.BEFORE_CFA_ANIMATIONS);

			this.currentCameraAnimation.mutator().mutate(this, cameraArrangement, progress);

			ActiveAnimation appearanceAnimation = this.APPEARANCE_DATA.getCurrentAnimation();
			if(appearanceAnimation != null && appearanceAnimation.EXECUTION_FLAGS.contains(AnimationFlag.Execution.MIRROR))
				cameraArrangement.mirrorChanges(AdvancedArrangement.BEFORE_CFA_ANIMATIONS);

			cameraArrangement.scaleTranslations(this.getHorizontalAnimationScale(), this.getVerticalAnimationScale());
		}
	}

	@Override public void updateAppearance() {
		this.APPEARANCE_DATA.updateAppearance();
	}
	@Override public @Nullable ParsedCommonAppearance getAppearance() {
		return this.APPEARANCE_DATA.getAppearance();
	}

	@Override public PlayerEquipmentData getEquipmentData() {
		return this.EQUIPMENT_DATA;
	}

	@Override public void tick() {
		super.tick();
		this.getAction().clientTick(this, true);
		this.getForm().clientTick(this, true);
		this.getCharacter().clientTick(this, true);
		this.APPEARANCE_DATA.tick();
	}

	private final WallInfoWithInputs WALL_INFO = new WallInfoWithInputs(this);
	private static class WallInfoWithInputs extends DirectionBasedWallInfo {
		private double towardsWallInput;
		private double sidleInput;
		private boolean calculatedInputs;

		protected WallInfoWithInputs(CfaPlayerData owner) {
			super(owner);
		}

		private void calculateInputs() {
			if(this.calculatedInputs) return;
			this.calculatedInputs = true; // Only calculate once per tick

			float yawRadians = this.OWNER.getPlayer().getYaw() * MathHelper.RADIANS_PER_DEGREE;
			float sinYaw = MathHelper.sin(yawRadians);
			float cosYaw = MathHelper.cos(yawRadians);
			Vector3f forwardDir = new Vector3f(-sinYaw, 0, cosYaw);
			Vector3f rightDir = new Vector3f(cosYaw, 0, sinYaw);

			// Vector for inputs in world space
			Vector3f worldSpaceInputs = forwardDir.mul((float) this.OWNER.getInputs().getForwardInput())
					.add(rightDir.mul((float) this.OWNER.getInputs().getStrafeInput()));
//			CharaFormAct.LOGGER.info("World-space inputs: ({}, {}, {})", worldSpaceInputs.x, worldSpaceInputs.y, worldSpaceInputs.z);

			this.towardsWallInput = MathHelper.clamp(worldSpaceInputs.dot(this.wallDirection.getUnitVector()), -1, 1);
			this.sidleInput = MathHelper.clamp(worldSpaceInputs.dot(this.wallDirection.rotateYClockwise().getUnitVector()), -1, 1);
		}

		@Override
		public double getTowardsWallInput() {
			calculateInputs();
			return this.towardsWallInput;
		}

		@Override
		public double getSidleInput() {
			calculateInputs();
			return this.sidleInput;
		}
	}

	@Override
	public AdvancedWallInfo getWallInfo() {
		return this.WALL_INFO;
	}

	public void tickInputs() {
		this.INPUTS.updateButtons();
	}

//	private Vec3d livingEntityTravelVelocity = Vec3d.ZERO;

	@Override public void customTravel(boolean cancelVanillaTravel, double forwardInput, double strafeInput, Consumer<Vec3d> livingEntityTravel) {
		if(!cancelVanillaTravel) this.alternateVelocity = Vec3d.ZERO;

		this.HELD_TRANSITION_PACKETS.clear();
		this.INPUTS.updateAnalog(forwardInput, strafeInput);

		ParsedActionHelper.attemptTransitions(this, TransitionPhase.BASIC);
		// Check for Elytra and Creative Flight
		ParsedActionHelper.attemptTransitions(this, TransitionPhase.WORLD_COLLISION_EARLY);

		ParsedCfaState.conditionallyRestoreGroundedResources(this);

		this.doActionTravel();

		ParsedActionHelper.attemptTransitions(this, TransitionPhase.INPUT);


		this.applyModifiedVelocity();

		if(cancelVanillaTravel) {
			Vec3d movement = this.getMoveVector();
			this.wrapMovement(movement, () -> {
				// Movement gets preempted for bapping before this block of code occurs.
				this.getPlayer().move(MovementType.SELF, movement);
				livingEntityTravel.accept(this.alternateVelocity);
			});
		}
		else {
			livingEntityTravel.accept(this.getPlayer().getVelocity());
		}

		this.WALL_INFO.calculatedInputs = false;

		ParsedActionHelper.attemptTransitions(this, TransitionPhase.WORLD_COLLISION);
		this.applyModifiedVelocity();

		if(this.getActionCategory() == ActionCategory.GROUNDED && this.getPlayer().isOnGround() && this.getYVel() == 0.0)
			if(!this.getAction().FLAGS.contains(ActionFlag.NO_STEP))
				this.getPlayer().setVelocity(this.getPlayer().getVelocity().withAxis(Direction.Axis.Y, -0.1));
		// ^ Needed for Presence Footsteps compatibility

	}

	public final List<CustomPayload> HELD_TRANSITION_PACKETS = new ArrayList<>();

	@Override
	public void handleInputUnbuffering(boolean transitionSuccessful) {
		if(transitionSuccessful) this.INPUTS.conditionallyUnbufferAll();
		else this.INPUTS.cancelUnbuffers();
	}

	private final RealInputs INPUTS = new RealInputs();
	@Override public Inputs getInputs() {
		return this.INPUTS;
	}

	private final Map<Identifier, SoundInstance> STORED_SOUNDS = new HashMap<>();
	@Override public Map<Identifier, SoundInstance> getStoredSounds() {
		return this.STORED_SOUNDS;
	}

	private class RealInputs extends Inputs {
		private final ClientButtonInput JUMP_CLIENT;
		private final ClientButtonInput DUCK_CLIENT;
		private final ClientButtonInput SPIN_CLIENT;

		private final ClientButtonInput LEFT;
		private final ClientButtonInput RIGHT;

		public RealInputs() {
			super(new ClientButtonInput(), new ClientButtonInput(), new ClientButtonInput());
			this.JUMP_CLIENT = (ClientButtonInput) this.JUMP;
			this.DUCK_CLIENT = (ClientButtonInput) this.DUCK;
			this.SPIN_CLIENT = (ClientButtonInput) this.SPIN;

			this.LEFT = new ClientButtonInput();
			this.RIGHT = new ClientButtonInput();
		}

		private static class ClientButtonInput implements ButtonInput {
			private boolean isHeld = false;
			private int pressBuffer = 0;
			private boolean shouldUnbuffer = false;

			@Override public boolean isHeld() {
				return this.isHeld;
			}
			@Override public boolean isPressed() {
				return this.isPressedNoUnbuffer() && this.planUnbuffer();
			}
			public boolean isPressedNoUnbuffer() {
				return this.pressBuffer > 0;
			}

			private boolean planUnbuffer() {
				this.shouldUnbuffer = true;
				return true;
			}
			private void conditionallyUnbuffer() {
				if(this.shouldUnbuffer) {
					this.unbuffer();
				}
			}
			private void unbuffer() {
				this.pressBuffer = 0;
				this.shouldUnbuffer = false;
			}

			private void update(boolean isHeld) {
				this.update(isHeld, isHeld);
			}
			private void update(boolean isHeld, boolean isPressed) {
				if(isHeld && isPressed && !this.isHeld)
					this.pressBuffer = CharaFormAct.CONFIG.getBufferLength();
				else
					this.pressBuffer--;
				this.isHeld = isHeld;
			}
		}

		@Override public boolean isReal() {
			return true;
		}
		double forwardInput;
		@Override public double getForwardInput() {
			return this.forwardInput;
		}
		double strafeInput;
		@Override public double getStrafeInput() {
			return this.strafeInput;
		}

		boolean hasNormalizedInputs;
		double normalizedForwardInput;
		double normalizedStrafeInput;

		@Override
		public double getNormalizedForwardInput() {
			this.calculateNormalized();
			return this.normalizedForwardInput;
		}

		@Override
		public double getNormalizedStrafeInput() {
			this.calculateNormalized();
			return this.normalizedStrafeInput;
		}

		private void calculateNormalized() {
			if(!this.hasNormalizedInputs) {
				this.hasNormalizedInputs = true;
				if(this.forwardInput == 0 && this.strafeInput == 0) {
					this.normalizedForwardInput = 0;
					this.normalizedStrafeInput = 0;
				}
				else {
					double magnitude = Math.max(Math.abs(this.forwardInput), Math.abs(this.strafeInput));
					Vector2d vector = new Vector2d(this.forwardInput, this.strafeInput).normalize(magnitude);
					this.normalizedForwardInput = vector.x;
					this.normalizedStrafeInput = vector.y;
				}
			}
		}

		private void updateButtons() {
			ClientPlayerEntity player = getPlayer();
			Input inputs = player.input;

			this.LEFT.update(inputs.pressingLeft);
			this.RIGHT.update(inputs.pressingRight);

			this.JUMP_CLIENT.update(inputs.jumping);
			this.DUCK_CLIENT.update(inputs.sneaking);
			this.SPIN_CLIENT.update(LEFT.isHeld && RIGHT.isHeld,
					LEFT.isPressedNoUnbuffer() && RIGHT.isPressedNoUnbuffer());
		}
		private void updateAnalog(double forwardInput, double strafeInput) {
			this.forwardInput = forwardInput;
			this.strafeInput = strafeInput;
			this.hasNormalizedInputs = false;
		}

		private void cancelUnbuffers() {
			this.JUMP_CLIENT.shouldUnbuffer = false;
			this.DUCK_CLIENT.shouldUnbuffer = false;
			this.SPIN_CLIENT.shouldUnbuffer = false;
		}

		private void conditionallyUnbufferAll() {
			this.JUMP_CLIENT.conditionallyUnbuffer();
			this.DUCK_CLIENT.conditionallyUnbuffer();
			this.SPIN_CLIENT.conditionallyUnbuffer();
		}
	}

	@Override
	public int getBapStrength(AbstractParsedAction action, Direction direction) {
		int strength = super.getBapStrength(action, direction);

		if(strength != 0 && direction.getAxis().isHorizontal()) {
			Vec3d velocity = this.getPlayer().getVelocity();

			double wallSpeedThreshold = this.getAction().BAPPING_RULE.wallBumpSpeedThreshold().getAsThreshold(this);
			if(velocity.horizontalLengthSquared() < wallSpeedThreshold * wallSpeedThreshold)
				return 0;
			if(Math.abs(velocity.getComponentAlongAxis(direction.getAxis())) < wallSpeedThreshold * 0.5)
				return 0;
		}

		return strength;
	}

	private static class MainClientRecordedCollisions extends HashSet<RecordedCollision> implements RecordedCollisionSet {
		private final CfaMainClientData OWNER;
		private Vec3d storedVelocity;
		private final boolean[] COLLIDED = new boolean[3];
		private final boolean[] REFLECTS = new boolean[3];

		private MainClientRecordedCollisions(CfaMainClientData owner) {
			OWNER = owner;
		}

		@Override
		public boolean collidedOnAxis(Direction.Axis axis) {
			return this.COLLIDED[axis.ordinal()];
		}
		private boolean shouldReflectOnAxis(Direction.Axis axis) {
			return this.REFLECTS[axis.ordinal()];
		}

		@Override
		public Vec3d getPreCollisionVelocity() {
			return this.storedVelocity;
		}

		@Override
		public Vec3d getReflectedVelocity() {
			return this.storedVelocity.multiply(
					shouldReflectOnAxis(Direction.Axis.X) ? -1 : 1,
					shouldReflectOnAxis(Direction.Axis.Y) ? -1 : 1,
					shouldReflectOnAxis(Direction.Axis.Z) ? -1 : 1
			);
		}

		@Override
		public Vec3d getHorizontallyReflectedVelocity() {
			return this.storedVelocity.multiply(
					shouldReflectOnAxis(Direction.Axis.X) ? -1 : 1,
					1,
					shouldReflectOnAxis(Direction.Axis.Z) ? -1 : 1
			);
		}

		private double absSpeedOnAxis(@NotNull Direction.Axis axis) {
			return Math.abs(this.storedVelocity.getComponentAlongAxis(axis));
		}

		private Direction.Axis chooseGreaterAxis(@Nullable Direction.Axis alfa, @Nullable Direction.Axis bravo) {
			if(alfa == null) return bravo;
			if(bravo == null) return alfa;
			return absSpeedOnAxis(alfa) > absSpeedOnAxis(bravo) ? alfa : bravo;
		}

		@Override
		public @Nullable Direction getDirectionOfCollisionsWith(CollisionMatcher matcher, boolean allowVertical) {
			boolean onXAxis = false;
			boolean onYAxis = false;
			boolean onZAxis = false;

			for(RecordedCollision recordedCollision : this) {
				if(switch(recordedCollision.direction().getAxis()) {
					case X -> onXAxis;
					case Y -> onYAxis || !allowVertical;
					case Z -> onZAxis;
				}) continue;

				if(matcher.test(recordedCollision, this.OWNER.getPlayer().getWorld().getBlockState(recordedCollision.pos()))) {
					switch(recordedCollision.direction().getAxis()) {
						case X -> onXAxis = true;
						case Y -> onYAxis = true;
						case Z -> onZAxis = true;
					}
				}
			}

			Direction.Axis greatestAxis = this.chooseGreaterAxis(onXAxis ? Direction.Axis.X : null, this.chooseGreaterAxis(onYAxis ? Direction.Axis.Y : null, onZAxis ? Direction.Axis.Z : null));

			return greatestAxis == null ? null : Direction.from(greatestAxis, this.storedVelocity.getComponentAlongAxis(greatestAxis) > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
		}

		@Override
		public @Nullable RecordedCollision getAnyMatch(CollisionMatcher matcher) {
			for(RecordedCollision recordedCollision : this) {
				if(matcher.test(recordedCollision, this.OWNER.getPlayer().getWorld().getBlockState(recordedCollision.pos())))
					return recordedCollision;
			}
			return null;
		}
	}

	private final MainClientRecordedCollisions RECORDED_COLLISIONS = new MainClientRecordedCollisions(this);

	@Override
	public RecordedCollisionSet getRecordedCollisions() {
		return this.RECORDED_COLLISIONS;
	}

	public void wrapMovement(Vec3d movement, Runnable moveMethod) {
		this.RECORDED_COLLISIONS.clear();
		this.RECORDED_COLLISIONS.storedVelocity = this.getPlayer().getVelocity();
		this.RECORDED_COLLISIONS.COLLIDED[0] = false; this.RECORDED_COLLISIONS.REFLECTS[0] = false;
		this.RECORDED_COLLISIONS.COLLIDED[1] = false; this.RECORDED_COLLISIONS.REFLECTS[1] = false;
		this.RECORDED_COLLISIONS.COLLIDED[2] = false; this.RECORDED_COLLISIONS.REFLECTS[2] = false;

		boolean shouldRecalculate;
		do {
			shouldRecalculate = preemptMovementAndOptionallyRecalculate(movement);
		}
		while(shouldRecalculate);

		Box boxBeforeMove = this.getPlayer().getBoundingBox();
		Vec3d priorPos = this.getPlayer().getPos();
		moveMethod.run();

		SableCompatSafe.tryPostHocSableBaps(this.getPlayer(), priorPos, boxBeforeMove);
	}

	private boolean preemptMovementAndOptionallyRecalculate(Vec3d movement) {
		Box movedBox = bapAlongAxis(this.getPlayer().getBoundingBox(), movement, Direction.Axis.Y);
		if(movedBox == null) return true;

		boolean doXFirst = Math.abs(movement.x) > Math.abs(movement.z);
		if(doXFirst) {
			movedBox = bapAlongAxis(movedBox, movement, Direction.Axis.X);
			if(movedBox == null) return true;
		}

		movedBox = bapAlongAxis(movedBox, movement, Direction.Axis.Z);
		if(movedBox == null) return true;

		if(!doXFirst) {
			movedBox = bapAlongAxis(movedBox, movement, Direction.Axis.X);
			//noinspection RedundantIfStatement
			if(movedBox == null) return true;
		}

		return false;
	}

	private Box bapAlongAxis(Box box, Vec3d movement, Direction.Axis axis) {
		double motion = movement.getComponentAlongAxis(axis);
		if(Math.abs(motion) < 1.0E-7) return box;

		Direction dir = Direction.from(axis, motion > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);

		ObjectDoublePair<Set<BlockPos>> pair = BlockCollisionFinder.getCollidedBlockPositions(this.getPlayer(), box, motion, axis);
		Set<BlockPos> collideWithBlockPositions = pair.left();
		double smallestOffsetFound = pair.rightDouble();

		if(!collideWithBlockPositions.isEmpty()) {
			for(BlockPos pos : collideWithBlockPositions) {
				if(this.collideWithBlockAndOptionallyRecalculate(pos, dir))
					return null; // Force recalculation from the beginning
			}

			return box.offset(Vec3d.ZERO.withAxis(axis, smallestOffsetFound));
		}

		return box;
	}

	private boolean collideWithBlockAndOptionallyRecalculate(BlockPos pos, Direction direction) {
		BapResult bapResult;
		int bapStrength = this.getBapStrength(direction);
		if(bapStrength == 0)
			bapResult = null;
		else
			bapResult = BlockBappingUtil.attemptBap(this, this.getPlayer().clientWorld, pos, direction, bapStrength, true);

		if(bapResult != BapResult.BUST)
			this.RECORDED_COLLISIONS.REFLECTS[direction.getAxis().ordinal()] = true;
		this.RECORDED_COLLISIONS.COLLIDED[direction.getAxis().ordinal()] = true;
		this.RECORDED_COLLISIONS.add(new RecordedCollision(pos, this.getPlayer().clientWorld.getBlockState(pos), direction, bapResult));
		return bapResult == BapResult.BUST;
	}

	private HandPreference handPreference = HandPreference.EITHER;
	private float relativeHeadYaw;
	@Override public void setHandPreferenceAndRelativeHeadYaw(HandPreference preference, float relativeHeadYaw) {
		this.handPreference = preference;
		this.relativeHeadYaw = relativeHeadYaw;
	}
	@Override public HandPreference getCurrentHandPreference() {
		return this.handPreference;
	}
	@Override public float getRelativeHeadYawRadians() {
		return this.relativeHeadYaw;
	}
}
