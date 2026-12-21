package com.dollyzoom;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class DollyZoomController {
	public static final double MIN_FOV = 5.0;
	public static final double MAX_FOV = 130.0;
	public static final double MIN_DISTANCE = 0.5;
	public static final double MAX_DISTANCE = 48.0;

	private static final double AUTO_DURATION_TICKS = 60.0; // ~3 seconds at 20 TPS
	private static final double MAX_MANUAL_LOG_SPEED = 0.045;
	private static final double MANUAL_ACCEL = 0.25;
	private static final double MANUAL_DAMPING = 0.72;
	private static final double COLLISION_BOX_HALF = 0.15;
	private static final double COLLISION_BUFFER = 0.08;

	private static boolean active = false;
	private static boolean targetingSelf = false;
	private static Entity lockedEntity = null;
	private static Vec3 lockedTargetPos = Vec3.ZERO;
	private static Vec3 axisFromTarget = new Vec3(0.0, 0.0, 1.0);

	private static double d0 = 4.0;
	private static double fov0 = 70.0;

	private static double prevDistance = 4.0;
	private static double currentDistance = 4.0;
	private static double lastEffectiveDistance = 4.0;
	private static double manualVelocity = 0.0;

	private static boolean autoTransitionActive = false;
	private static int autoElapsedTicks = 0;
	private static double autoStartDistance = 4.0;
	private static double autoEndDistance = 4.0;
	private static boolean nextAutoPullOut = true;

	private DollyZoomController() {
	}

	public static boolean isActive() {
		return active;
	}

	public static boolean shouldShowPlayer() {
		return active && targetingSelf;
	}

	public static void toggleFocus(Minecraft client, Component zoomInKeyName, Component zoomOutKeyName) {
		if (active) {
			reset();
			sendActionBar(client, Component.translatable("message.dollyzoom.disabled"));
			return;
		}

		if (lockOntoTarget(client)) {
			String key = targetingSelf ? "message.dollyzoom.enabled_player" : "message.dollyzoom.enabled";
			sendActionBar(client, Component.translatable(
				key,
				String.format("%.1f", d0),
				zoomInKeyName,
				zoomOutKeyName
			));
		} else {
			sendActionBar(client, Component.translatable("message.dollyzoom.no_target"));
		}
	}

	public static void triggerAutoTransition(Minecraft client) {
		if (!active) {
			if (!lockOntoTarget(client)) {
				sendActionBar(client, Component.translatable("message.dollyzoom.no_target"));
				return;
			}
		}

		double start = Mth.clamp(lastEffectiveDistance, MIN_DISTANCE, MAX_DISTANCE);
		Vec3 targetPos = getTargetPosition(1.0f);

		double pullOutIdeal = Mth.clamp(Math.max(d0 * 2.5, start + 6.0), MIN_DISTANCE, MAX_DISTANCE);
		double pullInIdeal = Mth.clamp(Math.min(d0 * 0.45, start - 6.0), MIN_DISTANCE, MAX_DISTANCE);

		double pullOutSafe = clampDistanceForCollision(client.level, client.player, targetPos, pullOutIdeal);
		double pullInSafe = clampDistanceForCollision(client.level, client.player, targetPos, pullInIdeal);

		double pullOutTravel = Math.abs(pullOutSafe - start);
		double pullInTravel = Math.abs(pullInSafe - start);

		double desiredEnd;
		if (nextAutoPullOut) {
			if (pullOutTravel >= 0.75) {
				desiredEnd = pullOutSafe;
			} else if (pullInTravel >= 0.5) {
				desiredEnd = pullInSafe;
			} else {
				desiredEnd = pullOutSafe;
			}
		} else {
			if (pullInTravel >= 0.75) {
				desiredEnd = pullInSafe;
			} else if (pullOutTravel >= 0.5) {
				desiredEnd = pullOutSafe;
			} else {
				desiredEnd = pullInSafe;
			}
		}

		nextAutoPullOut = !nextAutoPullOut;
		autoStartDistance = start;
		autoEndDistance = desiredEnd;
		autoElapsedTicks = 0;
		autoTransitionActive = true;
		manualVelocity = 0.0;
		prevDistance = start;
		currentDistance = start;

		sendActionBar(client, Component.translatable(
			targetingSelf ? "message.dollyzoom.auto_started_player" : "message.dollyzoom.auto_started"
		));
	}

	public static void tick(Minecraft client, boolean zoomInHeld, boolean zoomOutHeld) {
		if (!active) {
			return;
		}

		if (client.level == null || client.player == null) {
			reset();
			return;
		}

		if (lockedEntity != null && lockedEntity.isRemoved()) {
			lockedEntity = null;
		}

		prevDistance = currentDistance;

		// Zoom In = closer to target (smaller distance, wider FOV)
		// Zoom Out = farther from target (larger distance, narrower FOV)
		int manualDir = (zoomOutHeld ? 1 : 0) - (zoomInHeld ? 1 : 0);

		if (manualDir != 0 && autoTransitionActive) {
			autoTransitionActive = false;
			currentDistance = lastEffectiveDistance;
			prevDistance = lastEffectiveDistance;
		}

		if (autoTransitionActive) {
			autoElapsedTicks++;
			double t = Mth.clamp(autoElapsedTicks / AUTO_DURATION_TICKS, 0.0, 1.0);
			double eased = easeInOutCubic(t);
			currentDistance = Mth.clamp(
				Mth.lerp(eased, autoStartDistance, autoEndDistance),
				MIN_DISTANCE,
				MAX_DISTANCE
			);
			if (autoElapsedTicks >= AUTO_DURATION_TICKS) {
				autoTransitionActive = false;
			}
		} else {
			if (manualDir != 0) {
				double targetVelocity = manualDir * MAX_MANUAL_LOG_SPEED;
				manualVelocity += (targetVelocity - manualVelocity) * MANUAL_ACCEL;
			} else {
				manualVelocity *= MANUAL_DAMPING;
				if (Math.abs(manualVelocity) < 1.0e-4) {
					manualVelocity = 0.0;
				}
			}

			if (manualVelocity != 0.0) {
				double requested = Mth.clamp(currentDistance * Math.exp(manualVelocity), MIN_DISTANCE, MAX_DISTANCE);
				Vec3 targetPos = getTargetPosition(1.0f);
				double safeDist = clampDistanceForCollision(client.level, client.player, targetPos, requested);
				if (Math.abs(safeDist - currentDistance) < 1.0e-4) {
					manualVelocity = 0.0;
				}
				currentDistance = safeDist;
			}

			if (manualDir != 0) {
				double liveFov = computeDollyFov(d0, fov0, currentDistance);
				sendActionBar(client, Component.translatable(
					"message.dollyzoom.manual_status",
					String.format("%.1f", currentDistance),
					String.format("%.0f", liveFov)
				));
			}
		}
	}

	public static double getInterpolatedDistance(float tickDelta) {
		if (autoTransitionActive) {
			double t = Mth.clamp((autoElapsedTicks + tickDelta) / AUTO_DURATION_TICKS, 0.0, 1.0);
			double eased = easeInOutCubic(t);
			return Mth.clamp(
				Mth.lerp(eased, autoStartDistance, autoEndDistance),
				MIN_DISTANCE,
				MAX_DISTANCE
			);
		}
		return Mth.clamp(Mth.lerp(tickDelta, prevDistance, currentDistance), MIN_DISTANCE, MAX_DISTANCE);
	}

	public static Vec3 computeCameraPositionWithCollision(Level level, Entity entity, float tickDelta) {
		Vec3 targetPos = getTargetPosition(tickDelta);
		double desiredDist = getInterpolatedDistance(tickDelta);
		double effectiveDist = clampDistanceForCollision(level, entity, targetPos, desiredDist);
		lastEffectiveDistance = effectiveDist;
		return targetPos.add(axisFromTarget.scale(effectiveDist));
	}

	public static float getEffectiveFov() {
		return (float) computeDollyFov(d0, fov0, lastEffectiveDistance);
	}

	public static double computeDollyFov(double initialDistance, double initialFovDeg, double currentDist) {
		double safeDist = Mth.clamp(currentDist, MIN_DISTANCE, MAX_DISTANCE);
		double safeInitialDist = Mth.clamp(initialDistance, MIN_DISTANCE, MAX_DISTANCE);
		double safeInitialFov = Mth.clamp(initialFovDeg, MIN_FOV, MAX_FOV);

		double halfFov0Rad = Math.toRadians(safeInitialFov) * 0.5;
		double fovRad = 2.0 * Math.atan((safeInitialDist / safeDist) * Math.tan(halfFov0Rad));
		double fovDeg = Math.toDegrees(fovRad);
		return Mth.clamp(fovDeg, MIN_FOV, MAX_FOV);
	}

	public static Vec3 getTargetPosition(float tickDelta) {
		if (lockedEntity != null && !lockedEntity.isRemoved()) {
			Vec3 entityPos = getEntityFocusPoint(lockedEntity, tickDelta, targetingSelf);
			lockedTargetPos = entityPos;
			return entityPos;
		}
		return lockedTargetPos;
	}

	private static Vec3 getEntityFocusPoint(Entity entity, float tickDelta, boolean isPlayerFocus) {
		double heightFactor = isPlayerFocus ? 0.72 : 0.5;
		return entity.getPosition(tickDelta).add(0.0, entity.getBbHeight() * heightFactor, 0.0);
	}

	public static float[] getLookAngles(Vec3 cameraPos, Vec3 targetPos) {
		Vec3 delta = targetPos.subtract(cameraPos);
		double horizDist = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
		float yRot = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0);
		float xRot = (float) (-Math.toDegrees(Math.atan2(delta.y, horizDist)));
		return new float[] { yRot, Mth.clamp(xRot, -90.0f, 90.0f) };
	}

	public static void reset() {
		active = false;
		targetingSelf = false;
		lockedEntity = null;
		lockedTargetPos = Vec3.ZERO;
		manualVelocity = 0.0;
		autoTransitionActive = false;
		autoElapsedTicks = 0;
		nextAutoPullOut = true;
	}

	private static double clampDistanceForCollision(Level level, Entity entity, Vec3 targetPos, double desiredDist) {
		double clampedDesired = Mth.clamp(desiredDist, MIN_DISTANCE, MAX_DISTANCE);
		if (level == null || entity == null) {
			return clampedDesired;
		}

		double deltaDist = clampedDesired - d0;
		double absDelta = Math.abs(deltaDist);
		if (absDelta < 1.0e-4) {
			return clampedDesired;
		}

		Vec3 anchorPos = targetPos.add(axisFromTarget.scale(d0));
		Vec3 desiredPos = targetPos.add(axisFromTarget.scale(clampedDesired));
		double maxClear = absDelta;

		for (int i = 0; i < 8; i++) {
			double ox = ((i & 1) * 2 - 1) * COLLISION_BOX_HALF;
			double oy = (((i >> 1) & 1) * 2 - 1) * COLLISION_BOX_HALF;
			double oz = (((i >> 2) & 1) * 2 - 1) * COLLISION_BOX_HALF;

			Vec3 rayStart = anchorPos.add(ox, oy, oz);
			Vec3 rayEnd = desiredPos.add(ox, oy, oz);

			BlockHitResult hit = level.clip(new ClipContext(
				rayStart,
				rayEnd,
				ClipContext.Block.VISUAL,
				ClipContext.Fluid.NONE,
				entity
			));

			if (hit.getType() != HitResult.Type.MISS) {
				double hitDist = hit.getLocation().distanceTo(rayStart);
				double safeDist = Math.max(0.0, hitDist - COLLISION_BUFFER);
				if (safeDist < maxClear) {
					maxClear = safeDist;
				}
			}
		}

		double result = d0 + Math.signum(deltaDist) * maxClear;
		return Mth.clamp(result, MIN_DISTANCE, MAX_DISTANCE);
	}

	private static boolean lockOntoTarget(Minecraft client) {
		if (client.level == null || client.player == null) {
			return false;
		}

		Camera camera = client.gameRenderer.mainCamera();
		Vec3 start = camera.position();

		Vec3 target;
		Entity hitEntity = null;
		boolean isThirdPerson = !client.options.getCameraType().isFirstPerson();

		if (isThirdPerson) {
			hitEntity = client.player;
			target = getEntityFocusPoint(client.player, 1.0f, true);
		} else {
			Vec3 look = new Vec3(camera.forwardVector().x(), camera.forwardVector().y(), camera.forwardVector().z()).normalize();
			Vec3 end = start.add(look.scale(MAX_DISTANCE));

			BlockHitResult blockHit = client.level.clip(new ClipContext(
				start,
				end,
				ClipContext.Block.OUTLINE,
				ClipContext.Fluid.NONE,
				client.player
			));

			double maxEntityDistSq = MAX_DISTANCE * MAX_DISTANCE;
			if (blockHit.getType() != HitResult.Type.MISS) {
				maxEntityDistSq = blockHit.getLocation().distanceToSqr(start);
			}

			AABB searchBox = client.player.getBoundingBox().expandTowards(look.scale(MAX_DISTANCE)).inflate(1.0);
			EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
				client.player,
				start,
				end,
				searchBox,
				entity -> !entity.isSpectator() && entity.isPickable(),
				maxEntityDistSq
			);

			if (entityHit != null) {
				hitEntity = entityHit.getEntity();
				target = getEntityFocusPoint(hitEntity, 1.0f, false);
			} else if (blockHit.getType() != HitResult.Type.MISS) {
				target = blockHit.getLocation();
			} else {
				return false;
			}
		}

		Vec3 fromTarget = start.subtract(target);
		double rawDist = fromTarget.length();
		if (rawDist < 1.0e-4) {
			return false;
		}

		double clampedDist = Mth.clamp(rawDist, MIN_DISTANCE, MAX_DISTANCE);
		double currentCameraFov = camera.getFov();
		if (currentCameraFov <= 0.0 || Double.isNaN(currentCameraFov)) {
			currentCameraFov = client.options.fov().get();
		}

		targetingSelf = isThirdPerson;
		lockedEntity = hitEntity;
		lockedTargetPos = target;
		axisFromTarget = fromTarget.normalize();
		d0 = clampedDist;
		fov0 = Mth.clamp(currentCameraFov, MIN_FOV, MAX_FOV);
		prevDistance = clampedDist;
		currentDistance = clampedDist;
		lastEffectiveDistance = clampedDist;
		manualVelocity = 0.0;
		autoTransitionActive = false;
		autoElapsedTicks = 0;
		nextAutoPullOut = true;
		active = true;
		return true;
	}

	private static double easeInOutCubic(double t) {
		return t < 0.5
			? 4.0 * t * t * t
			: 1.0 - Math.pow(-2.0 * t + 2.0, 3.0) / 2.0;
	}

	private static void sendActionBar(Minecraft client, Component message) {
		if (client.player != null) {
			client.player.sendOverlayMessage(message);
		}
	}
}
