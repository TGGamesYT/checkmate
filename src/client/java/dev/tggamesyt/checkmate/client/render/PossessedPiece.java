package dev.tggamesyt.checkmate.client.render;

import net.minecraft.client.renderer.item.ItemStackRenderState;

/** Added to player render states: draw this piece instead of the player (see the avatar renderer mixins). */
public interface PossessedPiece {
	Data checkmate$piece();

	final class Data {
		public boolean active;
		public final ItemStackRenderState item = new ItemStackRenderState();
		/** Square size in blocks, the piece's yaw, its lean (degrees, top trailing) and direction of travel. */
		public float cell, yaw, lean, dirX, dirZ;
		/** Light streak from the player's feet back to (tailX, tailZ) relative to them, at height streakY; null = none. */
		public boolean streak;
		public float tailX, tailZ, streakY;
	}
}
