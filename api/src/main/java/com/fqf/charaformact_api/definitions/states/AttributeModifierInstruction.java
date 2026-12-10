package com.fqf.charaformact_api.definitions.states;

import com.fqf.charaformact_api.cfadata.CfaData;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.registry.entry.RegistryEntry;

import java.util.function.ToDoubleFunction;

public sealed interface AttributeModifierInstruction permits AttributeModifierInstruction.Constant, AttributeModifierInstruction.Dynamic {
	record Constant(
			RegistryEntry<EntityAttribute> attribute,
			double value,
			EntityAttributeModifier.Operation operation
	) implements AttributeModifierInstruction {
		@Override public boolean isDynamic() {
			return false;
		}
		@Override public double getValue(CfaData data) {
			return this.value();
		}
	}

	record Dynamic(
			RegistryEntry<EntityAttribute> attribute,
			ToDoubleFunction<CfaData> calculator,
			EntityAttributeModifier.Operation operation
	) implements AttributeModifierInstruction {
		@Override public boolean isDynamic() {
			return true;
		}
		@Override public double getValue(CfaData data) {
			return this.calculator().applyAsDouble(data);
		}
	}

	RegistryEntry<EntityAttribute> attribute();
	EntityAttributeModifier.Operation operation();
	boolean isDynamic();
	double getValue(CfaData data);
}
