package com.dollyzoom;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public final class DollyZoomClient implements ClientModInitializer {
	public static final String MOD_ID = "dollyzoom";

	private static final KeyMapping.Category KEY_CATEGORY = KeyMapping.Category.register(
		Identifier.fromNamespaceAndPath(MOD_ID, "main")
	);

	private static KeyMapping toggleFocusKey;
	private static KeyMapping autoTransitionKey;
	private static KeyMapping zoomInKey;
	private static KeyMapping zoomOutKey;

	@Override
	public void onInitializeClient() {
		toggleFocusKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.dollyzoom.toggle_focus",
			InputConstants.Type.KEYSYM,
			InputConstants.KEY_G,
			KEY_CATEGORY
		));

		autoTransitionKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.dollyzoom.auto_transition",
			InputConstants.Type.KEYSYM,
			InputConstants.KEY_H,
			KEY_CATEGORY
		));

		zoomInKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.dollyzoom.zoom_in",
			InputConstants.Type.KEYSYM,
			InputConstants.KEY_UP,
			KEY_CATEGORY
		));

		zoomOutKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.dollyzoom.zoom_out",
			InputConstants.Type.KEYSYM,
			InputConstants.KEY_DOWN,
			KEY_CATEGORY
		));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.level == null || client.player == null) {
				if (DollyZoomController.isActive()) {
					DollyZoomController.reset();
				}
				return;
			}

			while (toggleFocusKey.consumeClick()) {
				DollyZoomController.toggleFocus(
					client,
					zoomInKey.getTranslatedKeyMessage(),
					zoomOutKey.getTranslatedKeyMessage()
				);
			}

			while (autoTransitionKey.consumeClick()) {
				DollyZoomController.triggerAutoTransition(client);
			}

			DollyZoomController.tick(client, zoomInKey.isDown(), zoomOutKey.isDown());
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> DollyZoomController.reset());
	}
}
