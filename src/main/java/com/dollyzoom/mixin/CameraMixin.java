package com.dollyzoom.mixin;

import com.dollyzoom.DollyZoomController;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	private Level level;

	@Shadow
	private Entity entity;

	@Shadow
	private boolean detached;

	@Shadow
	protected abstract void setPosition(Vec3 pos);

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Inject(method = "alignWithEntity(F)V", at = @At("TAIL"))
	private void dollyzoom$applyCameraPosition(float partialTick, CallbackInfo ci) {
		if (!DollyZoomController.isActive()) {
			return;
		}

		Vec3 targetPos = DollyZoomController.getTargetPosition(partialTick);
		Vec3 cameraPos = DollyZoomController.computeCameraPositionWithCollision(this.level, this.entity, partialTick);
		float[] angles = DollyZoomController.getLookAngles(cameraPos, targetPos);

		this.detached = DollyZoomController.shouldShowPlayer();
		this.setRotation(angles[0], angles[1]);
		this.setPosition(cameraPos);
	}

	@Inject(method = "calculateFov(F)F", at = @At("RETURN"), cancellable = true)
	private void dollyzoom$applyCameraFov(float partialTick, CallbackInfoReturnable<Float> cir) {
		if (!DollyZoomController.isActive()) {
			return;
		}

		cir.setReturnValue(DollyZoomController.getEffectiveFov());
	}
}
