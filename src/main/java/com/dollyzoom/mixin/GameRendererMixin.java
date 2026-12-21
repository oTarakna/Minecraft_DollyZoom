package com.dollyzoom.mixin;

import com.dollyzoom.DollyZoomController;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void dollyzoom$hideHandWhileActive(CameraRenderState cameraRenderState, float partialTick, Matrix4fc modelViewMatrix, CallbackInfo ci) {
		if (DollyZoomController.isActive()) {
			ci.cancel();
		}
	}
}
