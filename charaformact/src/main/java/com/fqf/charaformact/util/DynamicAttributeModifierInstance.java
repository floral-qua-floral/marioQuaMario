package com.fqf.charaformact.util;

import com.fqf.charaformact_api.cfadata.CfaData;
import com.fqf.charaformact_api.definitions.states.AttributeModifierInstruction;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.util.Identifier;

public class DynamicAttributeModifierInstance {
	private final AttributeModifierInstruction INSTRUCTION;
	private final Identifier MODIFIER_ID;
	private final EntityAttributeInstance ATTRIBUTE_INSTANCE;
	private EntityAttributeModifier cachedModifier;

	public DynamicAttributeModifierInstance(
			AttributeModifierInstruction instruction,
			Identifier id,
			EntityAttributeInstance attribute,
			double initialValue
	) {
		this.INSTRUCTION = instruction;
		this.MODIFIER_ID = id;
		this.ATTRIBUTE_INSTANCE = attribute;
		this.cachedModifier = this.create(initialValue);
	}

	public void tick(CfaData data) {
		double newValue = this.INSTRUCTION.getValue(data);
		if(newValue != this.cachedModifier.value()) {
			this.cachedModifier = this.create(newValue);
			this.ATTRIBUTE_INSTANCE.updateModifier(this.cachedModifier);
		}
	}

	private EntityAttributeModifier create(double value) {
		return new EntityAttributeModifier(
				this.MODIFIER_ID,
				value,
				this.INSTRUCTION.operation()
		);
	}
}
