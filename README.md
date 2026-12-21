# Minecraft Dolly Zoom (`dollyzoom`)

Client-side Fabric mod for **Minecraft 26.2** that implements the cinematic **Dolly Zoom (Vertigo)** camera effect.

## How It Works

The camera moves smoothly along the axis to a locked target (block or entity) while adjusting the FOV inversely to keep the subject the same apparent size on screen as the background stretches or compresses:

$$\text{fov} = \text{toDegrees}\!\left(2 \cdot \arctan\!\left(\frac{d_0}{d} \cdot \tan\!\left(\frac{\text{toRadians}(\text{fov}_0)}{2}\right)\right)\right)$$

- **Safe clamps:** FOV `5°`–`130°`, distance `0.5`–`48.0` blocks.
- **Block collision:** 8-corner volumetric raycast prevents the camera from clipping through walls, trees, or blocks while keeping the FOV synchronized with the clamped distance.
- **Cinematic view:** in first-person, automatically hides the player model and first-person hand while focusing on a world block/entity; in third-person (`F5` back or front), locks onto the player itself so you can shoot classic Vertigo shots centered on your character! Resets cleanly when disconnecting from a world.

## Controls (all editable in Minecraft Controls -> Dolly Zoom)

| Default Key | Action |
|---|---|
| `G` | Lock/unlock focus on the block or entity in crosshair (manual mode) / disable Dolly Zoom |
| `Up Arrow` | Hold to smoothly **Dolly Zoom In** (closer to target, wider FOV) |
| `Down Arrow` | Hold to smoothly **Dolly Zoom Out** (farther from target, narrower FOV) |
| `H` | Run a smooth ~3-second **ease-in-out** automatic Dolly Zoom transition |

## Requirements

- **Minecraft:** `26.2`
- **Mod Loader:** Fabric Loader `>= 0.20.1`
- **Dependencies:** Fabric API (`0.161.2+26.2` or compatible)
- **Java:** Java 25
