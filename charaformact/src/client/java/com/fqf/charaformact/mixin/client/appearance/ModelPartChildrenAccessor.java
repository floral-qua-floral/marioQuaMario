package com.fqf.charaformact.mixin.client.appearance;

import net.minecraft.client.model.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(ModelPart.class)
public interface ModelPartChildrenAccessor {
	@Accessor(value = "children")
	Map<String, ModelPart> getChildren();
}
