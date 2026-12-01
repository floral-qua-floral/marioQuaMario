package com.fqf.charaformact.mixin.bapping;

import com.fqf.charaformact.bapping.BapInfoHolder;
import com.fqf.charaformact.bapping.WorldBapsInfo;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(World.class)
public class WorldStoresBapInfoMixin implements BapInfoHolder {
	@Unique private final WorldBapsInfo BAPS = new WorldBapsInfo();

	@Override
	public @NotNull WorldBapsInfo cfa$get() {
		return this.BAPS;
	}
}
