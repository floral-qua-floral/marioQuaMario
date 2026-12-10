package com.fqf.charaformact.cfadata;

import com.fqf.charaformact.CharaFormAct;
import com.fqf.charaformact.appearance.ParsedCommonAppearance;
import com.fqf.charaformact.registries.ParsedCfaState;
import com.fqf.charaformact.registries.RegistryManager;
import com.fqf.charaformact.registries.actions.AbstractParsedAction;
import com.fqf.charaformact.registries.actions.ParsedActionHelper;
import com.fqf.charaformact.registries.actions.parsed.ParsedWallboundAction;
import com.fqf.charaformact.registries.power_granting.ParsedCharacter;
import com.fqf.charaformact.registries.power_granting.ParsedForm;
import com.fqf.charaformact.util.AdvancedWallInfo;
import com.fqf.charaformact.util.CfaStatCalculationHelper;
import com.fqf.charaformact.util.DirectionBasedWallInfo;
import com.fqf.charaformact.util.DynamicAttributeModifierInstance;
import com.fqf.charaformact_api.cfadata.CfaReadableMotionData;
import com.fqf.charaformact_api.definitions.states.AttributeModifierInstruction;
import com.fqf.charaformact_api.definitions.states.actions.util.ActionCategory;
import com.fqf.charaformact_api.definitions.states.actions.util.ActionFlag;
import com.fqf.charaformact_api.definitions.states.actions.util.WallBodyAlignment;
import com.fqf.charaformact_api.definitions.states.attachments.AttachmentCategory;
import com.fqf.charaformact_api.definitions.states.attachments.StateAttachmentKey;
import com.fqf.charaformact_api.util.CfaStat;
import it.unimi.dsi.fastutil.objects.ObjectDoubleImmutablePair;
import it.unimi.dsi.fastutil.objects.ObjectDoublePair;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public abstract class CfaPlayerData implements CfaReadableMotionData {
	private final Map<AttachmentCategory, Object[]> STATE_ATTACHMENTS;
	protected CfaPlayerData() {
//		CharaFormAct.LOGGER.debug("Created new CFA Player Data: {}", this);
		this.STATE_ATTACHMENTS = new EnumMap<>(AttachmentCategory.class);
		this.wipeAllAttachments();
	}

	@Override public boolean isEnabled() {
		return this.character != null && !this.getPlayer().isSpectator();
	}
	public void disableInternal() {
		if(this.action != null) this.action.onExit(this);
		if(this.form != null) this.form.onExit(this);
		if(this.character != null) this.character.onExit(this);
		this.character = null;
		this.form = null;
		this.action = null;
		this.updateCharacterFormCombo();
	}

	private AbstractParsedAction action;
	public AbstractParsedAction getAction() {
		return this.action;
	}
	@Override public Identifier getActionID() {
		return this.isEnabled() ? this.getAction().ID : null;
	}
	@Override public ActionCategory getActionCategory() {
		return this.getAction().CATEGORY;
	}

	public boolean setAction(@Nullable AbstractParsedAction fromAction, AbstractParsedAction toAction, long seed, boolean forced, boolean fromCommand) {
		boolean transitionedNaturally = ParsedActionHelper.attemptTransitionTo(this, fromAction == null ? this.getAction() : fromAction, toAction, seed);
		if(transitionedNaturally && this instanceof CfaMoveableData moveableData) moveableData.applyModifiedVelocity();
		else if(forced) this.setActionTransitionless(toAction);
		return transitionedNaturally || forced;
	}
	public void setActionTransitionless(AbstractParsedAction action) {
		this.swapState(AttachmentCategory.ACTION, this.action, action, () -> this.action = action);
//		if(action.CATEGORY != ActionCategory.MOUNTED) this.getPlayer().dismountVehicle();
	}

	private ParsedForm form;
	public ParsedForm getForm() {
		return this.form;
	}
	@Override public Identifier getFormID() {
		return this.isEnabled() ? this.getForm().ID : null;
	}

	@Override
	public int getFormPriority() {
		return this.isEnabled() ? this.getForm().VALUE : -1;
	}

	@Override
	public int getHealthBarCount() {
		return this.isEnabled() ? this.getForm().getHealthBarCount() : 1;
	}

	@Override
	public float getSingleHealthBarSize() {
		return this.getPlayer().getMaxHealth() / this.getHealthBarCount();
	}

	public float translateHealthToWithinFormHealth(float input) {
		return this.isEnabled()
				? input - (this.getSingleHealthBarSize() * (this.getHealthBarCount() - 1))
				: input;
	}

	@Override
	public float getHealthWithinForm() {
		return this.translateHealthToWithinFormHealth(this.getPlayer().getHealth());
	}

	public boolean setForm(ParsedForm newForm, boolean isReversion, long seed) {
		return this.setFormTransitionless(newForm);
	}
	public boolean setFormTransitionless(ParsedForm newForm) {
		this.swapState(AttachmentCategory.FORM, this.form, newForm, () -> this.form = newForm);
		updateCharacterFormCombo();
		return true;
	}

	private ParsedCharacter character;
	public ParsedCharacter getCharacter() {
		return this.character;
	}
	@Override public Identifier getCharacterID() {
		return this.isEnabled() ? this.getCharacter().ID : null;
	}

	public void setCharacter(ParsedCharacter character) {
//		this.setupCustomVars(this.character, character);
		if(this.character != null) this.character.onExit(this);
		this.character = character;
		this.form = character.INITIAL_FORM;
		this.action = character.getInitialAction(this);
		this.wipeAllAttachments();
		this.character.onEnter(this);
		this.setActionTransitionless(this.action);
		this.setFormTransitionless(character.INITIAL_FORM); // <- This updates CharaForm combo already!
	}

	private void wipeAllAttachments() {
		for(AttachmentCategory category : AttachmentCategory.values())
			this.STATE_ATTACHMENTS.put(category, new Object[RegistryManager.ATTACHMENT_COUNT_MAP_VIEW.get(category)]);
	}

	private <T extends ParsedCfaState> void swapState(AttachmentCategory category, T from, T to, Runnable swapper) {
		boolean wipeAttachments = category == AttachmentCategory.ACTION && from != to;

//		this.setupCustomVars(from, to);

		from.onExit(this);

		swapper.run();

		if(wipeAttachments) {
			Object[] newArray = new Object[RegistryManager.ATTACHMENT_COUNT_MAP_VIEW.get(category)];
			Object[] oldArray = this.STATE_ATTACHMENTS.put(category, newArray);
			assert oldArray != null;
			Set<StateAttachmentKey<?>> keepAttachments = to.onEnter(this);
			if(!keepAttachments.isEmpty())
				for(StateAttachmentKey<?> copyAttachment : keepAttachments)
					newArray[copyAttachment.INDEX] = oldArray[copyAttachment.INDEX];
		}
		else to.onEnter(this);

		this.getPlayer().calculateDimensions();
	}

	private final static String GENERATED_MODIFIER_PREFIX = "generated_modifier_";

	private final Set<String> POWERS = new HashSet<>();
	private final Collection<AttributeModifierInstruction> ALL_ATTRIBUTE_MODIFIER_INSTRUCTIONS = new ArrayList<>();
	private final Collection<DynamicAttributeModifierInstance> DYNAMIC_ATTRIBUTE_MODIFIER_INSTRUCTIONS = new ArrayList<>();
	private float horizontalScale, verticalScale, eyeHeightScale, horizontalAnimationScale, verticalAnimationScale;

	public float getHorizontalScale() {
		return this.horizontalScale;
	}
	public float getVerticalScale() {
		return this.verticalScale;
	}
	public float getEyeHeightScale() {
		return this.eyeHeightScale;
	}
	public float getHorizontalAnimationScale() {
		return this.horizontalAnimationScale;
	}
	public float getVerticalAnimationScale() {
		return this.verticalAnimationScale;
	}

	public void removeCharacterFormAttributeModifiers() {
		// Remove all the generated attribute modifiers
		int removingIndex = 0;
		for(AttributeModifierInstruction removeModifier : this.ALL_ATTRIBUTE_MODIFIER_INSTRUCTIONS) {
			EntityAttributeInstance attributeInstance = this.getPlayer().getAttributeInstance(removeModifier.attribute());
			if(attributeInstance == null) {
				CharaFormAct.LOGGER.error("Trying to remove a generated attribute modifier from attribute {}, however" +
								" the player has no instance of this attribute?!\n\tPlayer in question: {}",
						removeModifier.attribute().getIdAsString(),
						this.getPlayer());
				removingIndex++;
			}
			else {
				attributeInstance.removeModifier(CharaFormAct.makeID(GENERATED_MODIFIER_PREFIX + removingIndex++));
			}
		}

		// Clear attribute modifier instructions
		this.ALL_ATTRIBUTE_MODIFIER_INSTRUCTIONS.clear();
		this.DYNAMIC_ATTRIBUTE_MODIFIER_INSTRUCTIONS.clear();
	}

	public static boolean getRawDimensions;
	public EntityDimensions getDimensionsIn(AbstractParsedAction action) {
		try {
			getRawDimensions = true;
			return this.adjustDimensions(this.getPlayer().getDimensions(EntityPose.STANDING), action);
		}
		finally {
			getRawDimensions = false;
		}
	}

	public EntityDimensions adjustDimensions(EntityDimensions rawDimensions) {
		return this.adjustDimensions(rawDimensions, this.getAction());
	}
	private EntityDimensions adjustDimensions(EntityDimensions rawDimensions, AbstractParsedAction action) {
		return rawDimensions
				.scaled(this.getHorizontalScale(), this.getVerticalScale())
				.scaled(action.WIDTH_FACTOR, action.HEIGHT_FACTOR)
				.withEyeHeight(
						rawDimensions.eyeHeight()
								* this.getEyeHeightScale()
								* action.EYE_HEIGHT_FACTOR
				);
	}

	public boolean canFitInAction(AbstractParsedAction action) {
		Box box;
		if(action == this.getAction()) box = this.getPlayer().getBoundingBox();
		else box = this.getDimensionsIn(action).getBoxAt(this.getPlayer().getPos());

		return this.getPlayer().getWorld().isSpaceEmpty(this.getPlayer(), box.contract(1.0E-7));
	}

	public void updateCharacterFormCombo() {
		this.updateAppearance();

		// Clear all power strings
		this.POWERS.clear();

		this.removeCharacterFormAttributeModifiers();

		if(this.isEnabled()) {
			// Store new power strings
			this.POWERS.addAll(this.getCharacter().POWERS);
			this.POWERS.addAll(this.getForm().POWERS);

			// Store new attribute modifier instructions
			if(this.getForm().getHealthBarCount() > 1)
				this.ALL_ATTRIBUTE_MODIFIER_INSTRUCTIONS.add(new AttributeModifierInstruction.Constant(
						EntityAttributes.GENERIC_MAX_HEALTH,
						this.getForm().getHealthBarCount() - 1,
						EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
				));
			this.ALL_ATTRIBUTE_MODIFIER_INSTRUCTIONS.addAll(this.getCharacter().ATTRIBUTE_MODIFIER_INSTRUCTIONS);
			this.ALL_ATTRIBUTE_MODIFIER_INSTRUCTIONS.addAll(this.getForm().ATTRIBUTE_MODIFIER_INSTRUCTIONS);

			// Create new attribute modifiers
			int addingIndex = 0;
			for(AttributeModifierInstruction addModifier : this.ALL_ATTRIBUTE_MODIFIER_INSTRUCTIONS) {
				EntityAttributeInstance attributeInstance = this.getPlayer().getAttributeInstance(addModifier.attribute());
				if(attributeInstance == null) {
					CharaFormAct.LOGGER.error("Trying to add a generated attribute modifier to attribute {}, however" +
									" player {} has no instance of this attribute?!",
							addModifier.attribute().getIdAsString(),
							this.getPlayer());
					addingIndex++;
				}
				else {
					Identifier modifierId = CharaFormAct.makeID(GENERATED_MODIFIER_PREFIX + addingIndex++);
					double modifierValue = addModifier.getValue(this);

					if(addModifier.isDynamic())
						this.DYNAMIC_ATTRIBUTE_MODIFIER_INSTRUCTIONS.add(new DynamicAttributeModifierInstance(
								addModifier,
								modifierId,
								attributeInstance,
								modifierValue
						));

					attributeInstance.addTemporaryModifier(new EntityAttributeModifier(
							modifierId,
							modifierValue,
							addModifier.operation()
					));
				}
			}

			this.horizontalScale = this.getForm().WIDTH_FACTOR * this.getCharacter().WIDTH_FACTOR;
			this.verticalScale = this.getForm().HEIGHT_FACTOR * this.getCharacter().HEIGHT_FACTOR;
			this.eyeHeightScale = this.getForm().EYE_HEIGHT_FACTOR * this.getCharacter().EYE_HEIGHT_FACTOR;
			this.horizontalAnimationScale = this.getForm().ANIMATION_HORIZONTAL_SCALE * this.getCharacter().ANIMATION_HORIZONTAL_SCALE;
			this.verticalAnimationScale = this.getForm().ANIMATION_VERTICAL_SCALE * this.getCharacter().ANIMATION_VERTICAL_SCALE;
		}
		else {
			this.horizontalScale = 1; this.verticalScale = 1;
			this.eyeHeightScale = 1;
			this.horizontalAnimationScale = 1; this.verticalAnimationScale = 1;
		}

		this.getPlayer().calculateDimensions();
	}
	@Override public boolean hasPower(String power) {
		return this.isEnabled() && this.POWERS.contains(power);
	}

	public abstract void updateAppearance();
	public abstract @Nullable ParsedCommonAppearance getAppearance();

	public void setupVariablesBeforeInitialApply(ParsedCharacter character, ParsedForm form) {
		this.character = character;
		this.form = form;
		this.action = character.getInitialAction(this);
	}
	public void initialApply() {
		this.disableInternal();
	}

	public void tick() {
		this.onLookAround();
		this.immersionInfo = null; // invalidate the cached fluid immersion
		this.DYNAMIC_ATTRIBUTE_MODIFIER_INSTRUCTIONS.forEach(modifier -> modifier.tick(this));
	}

	@Override public double getStat(CfaStat stat) {
		return CfaStatCalculationHelper.calculate(this, stat);
	}

	@Override public int getBapStrength(Direction direction) {
		return this.getBapStrength(this.getAction(), direction);
	}

	public int getBapStrength(AbstractParsedAction action, Direction direction) {
		int actionBapStrength = switch(direction) {
			case DOWN -> action.BAPPING_RULE.floorBumpStrength();
			case UP -> action.BAPPING_RULE.ceilingBumpStrength();
			case NORTH, SOUTH, WEST, EAST -> action.BAPPING_RULE.wallBumpStrength();
		};
		if(actionBapStrength <= 1) return Math.max(0, actionBapStrength);
		return Math.max(1, actionBapStrength + this.getCharacter().BUMP_STRENGTH_MODIFIER + this.getForm().BUMP_STRENGTH_MODIFIER);
	}

	@Override
	public <T> T get(StateAttachmentKey<T> key) {
		Object[] array = this.STATE_ATTACHMENTS.get(key.CATEGORY);
		T valueInSlot;
		try {
			//noinspection unchecked
			valueInSlot = (T) array[key.INDEX];
		}
		catch(ClassCastException classCastException) {
			throw new IllegalStateException("We've stored something in the wrong index!?! "
					+ classCastException.getMessage(), classCastException);
		}
		catch(ArrayIndexOutOfBoundsException arrayIndexOutOfBoundsException) {
			throw new IllegalStateException("We didn't prepare the array at the correct size?!? "
					+ arrayIndexOutOfBoundsException.getMessage(), arrayIndexOutOfBoundsException);
		}
		if(valueInSlot == null) {
			valueInSlot = key.DEFAULT_ASSIGNER.apply(this);
			if(this.isEnabled()) array[key.INDEX] = valueInSlot;
		}
		return valueInSlot;
	}

	@Override
	public boolean has(StateAttachmentKey<?> key) {
		return this.STATE_ATTACHMENTS.get(key.CATEGORY)[key.INDEX] != null;
	}

	@Override
	public <T> void put(StateAttachmentKey<T> key, T value) {
		this.STATE_ATTACHMENTS.get(key.CATEGORY)[key.INDEX] = value;
	}

	public boolean actionPreventsVanillaTravel() {
		return !this.getAction().FLAGS.contains(ActionFlag.DO_VANILLA_TRAVEL);
	}

	public boolean doCustomTravel(boolean ignoreAction) {
		return
				this.isEnabled()
				&& (ignoreAction || this.actionPreventsVanillaTravel())
				&& !this.getPlayer().getAbilities().flying // this means "currently flying", not "can fly"
				&& !this.getPlayer().isFallFlying()
				&& !this.getPlayer().isUsingRiptide() // do I want to keep this here?
				&& !this.getPlayer().isSleeping();
	}

	public HeadRestrictionType headRestricted;

	protected final DirectionBasedWallInfo INPUTLESS_WALL_INFO = new DirectionBasedWallInfo(this) {
		@Override public double getTowardsWallInput() {
			return 0;
		}
		@Override public double getSidleInput() {
			return 0;
		}
	};
	public AdvancedWallInfo getWallInfo() {
		return this.INPUTLESS_WALL_INFO;
	}

	public enum HeadRestrictionType {
		NONE,
		NORMAL,
		URGENT
	}
	@Override
	public void forceBodyAlignment(boolean urgent) {
		this.headRestricted = urgent ? HeadRestrictionType.URGENT : HeadRestrictionType.NORMAL;
	}

	private @Nullable ObjectDoublePair<Vec3d> immersionInfo;
	private @NotNull ObjectDoublePair<Vec3d> ensureImmersionInfo() {
		if(this.immersionInfo != null) return this.immersionInfo;

		Box box = this.getPlayer().getBoundingBox().contract(0.001);
		int boxMinX = MathHelper.floor(box.minX); int boxMaxX = MathHelper.ceil(box.maxX);
		int boxMinY = MathHelper.floor(box.minY); int boxMaxY = MathHelper.ceil(box.maxY);
		int boxMinZ = MathHelper.floor(box.minZ); int boxMaxZ = MathHelper.ceil(box.maxZ);

		double immersionHeight = 0;

		BlockPos.Mutable mutable = new BlockPos.Mutable();
		double velX = 0; double velY = 0; double velZ = 0; int fluidsCount = 0;
		double yPos = this.getPlayer().getY();
		World world = this.getPlayer().getWorld();
		for(int checkX = boxMinX; checkX < boxMaxX; checkX++) {
			for(int checkY = boxMinY; checkY < boxMaxY; checkY++) {
				for(int checkZ = boxMinZ; checkZ < boxMaxZ; checkZ++) {
					mutable.set(checkX, checkY, checkZ);
					FluidState fluidState = world.getFluidState(mutable);
					if(fluidState.isEmpty()) continue;

					double fluidSurfaceY = (float) checkY + fluidState.getHeight(world, mutable);
					if(fluidSurfaceY >= box.minY) {
						Vec3d fluidVelocity = fluidState.getVelocity(world, mutable);
						double factor = 1.8;
						int tickRate = fluidState.getFluid().getTickRate(world);
						if(tickRate == 0) continue;
						fluidsCount++;
						velX += fluidVelocity.x * factor / tickRate;
						velY += fluidVelocity.y * factor / tickRate;
						velZ += fluidVelocity.z * factor / tickRate;

						immersionHeight = Math.max(immersionHeight, fluidSurfaceY - yPos);
					}
				}
			}
		}
		if(fluidsCount > 0) {
			velX /= fluidsCount;
			velY /= fluidsCount;
			velZ /= fluidsCount;
		}

		//noinspection SuspiciousNameCombination
		this.immersionInfo = new ObjectDoubleImmutablePair<>(new Vec3d(velX, Math.max(velY, -0.15), velZ), immersionHeight);
		return this.immersionInfo;
	}

	public Vec3d getFluidPushingVel() {
		return this.ensureImmersionInfo().left();
	}

	@Override
	public double getImmersionLevel() {
		return this.ensureImmersionInfo().rightDouble();
	}

	@Override
	public double getImmersionPercent() {
		return Math.min(this.getImmersionLevel() / this.getPlayer().getHeight(), 1);
	}

	@Override
	public boolean isOnGround() {
		return this.getPlayer().isOnGround();
	}

	@Override
	public boolean isNearGround(double range) {
		return this.getSolidDistance(range, Direction.DOWN) < range;
	}

	@Override
	public double getSolidDistance(double maxDistance, Direction direction) {
		// This isn't very optimized(?) but I don't care that much TBH
		Direction.AxisDirection axisDir = direction.getDirection();
		return Math.abs(Entity.adjustMovementForCollisions(
				this.getPlayer(),
				Vec3d.ZERO.withAxis(direction.getAxis(), maxDistance * axisDir.offset()),
				this.getPlayer().getBoundingBox(),
				this.getPlayer().getWorld(),
				List.of()
		).getComponentAlongAxis(direction.getAxis()));
	}

	public void onLookAround() {
		if(!this.isEnabled() || this.getActionCategory() != ActionCategory.WALLBOUND) return;

		PlayerEntity player = this.getPlayer();
		ParsedWallboundAction wallAction = (ParsedWallboundAction) this.getAction();

		if(wallAction.ALIGNMENT == WallBodyAlignment.ANY) return;

		float wallYaw = this.getWallInfo().getWallYaw();

		float bodyYaw = wallYaw + switch (wallAction.ALIGNMENT) {
			case TOWARDS -> 0;
			case AWAY -> 180;
			case SIDEWAYS -> this.getWallInfo().getYawDeviation() > 0 ? -90 : 90;
			default -> throw new IllegalStateException("Unexpected value: " + wallAction.ALIGNMENT);
		};

		player.setBodyYaw(bodyYaw);

		if(wallAction.HEAD_RANGE >= 360) return;

		float headDifference = MathHelper.wrapDegrees(player.getYaw() - bodyYaw);
		float clampedHeadYawDifference = MathHelper.clamp(headDifference, -wallAction.HEAD_RANGE, wallAction.HEAD_RANGE);
		player.prevYaw += clampedHeadYawDifference - headDifference;
		player.setYaw(player.getYaw() + clampedHeadYawDifference - headDifference);

		player.setHeadYaw(player.getYaw());
	}
}
