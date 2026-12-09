package com.fqf.mario_qua_mario.mixin.client;

import com.fqf.mario_qua_mario.MarioQuaMario;
import com.fqf.mario_qua_mario.forms.AbstractProjectileThrowingForm;
import com.fqf.mario_qua_mario.util.Powers;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public class ProjectileIndicatorMixin {
	@Unique private static final Identifier RIGHT_FULL = MarioQuaMario.makeID("hud/projectile_indicators/right_full");
	@Unique private static final Identifier RIGHT_EMPTY = MarioQuaMario.makeID("hud/projectile_indicators/right_empty");
	@Unique private static final Identifier LEFT_FULL = MarioQuaMario.makeID("hud/projectile_indicators/left_full");
	@Unique private static final Identifier LEFT_EMPTY = MarioQuaMario.makeID("hud/projectile_indicators/left_empty");

	@Shadow @Final private MinecraftClient client;

	@Inject(
			method = "renderCrosshair",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lnet/minecraft/util/Identifier;IIII)V",
					ordinal = 0
			)
	)
	private void drawProjectileAvailabilityIndicators(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		if(this.client.player != null && this.client.player.cfa$getCfaData().hasPower(Powers.PROJECTILE_AVAILABILITY_INDICATOR)) {
			drawProjectileAvailabilityIndicator(context, Arm.RIGHT, RIGHT_FULL, RIGHT_EMPTY);
			drawProjectileAvailabilityIndicator(context, Arm.LEFT, LEFT_FULL, LEFT_EMPTY);
		}
	}

	@Unique private void drawProjectileAvailabilityIndicator(
			DrawContext context,
			Arm arm,
			Identifier fullTexture,
			Identifier emptyTexture
	) {
		assert this.client.player != null;
		boolean isFull = this.client.player.cfa$getCfaData().get(AbstractProjectileThrowingForm.INDICATOR_PREDICATE)
				.test(this.client.player, arm);

		context.drawGuiTexture(
				isFull ? fullTexture : emptyTexture,
				(context.getScaledWindowWidth() - 15) / 2, (context.getScaledWindowHeight() - 15) / 2,
				15, 15
		);
	}
}
