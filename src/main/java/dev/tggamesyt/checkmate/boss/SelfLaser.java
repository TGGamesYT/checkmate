package dev.tggamesyt.checkmate.boss;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Lasering yourself: in the front view (F5 twice) the laser item fires into your own face. Held long enough (the client
 * fades the lasered screen in meanwhile), you don't survive chess.
 */
public final class SelfLaser {
	private SelfLaser() {}

	/** The client says {@code p} has lasered their own face long enough. */
	public static void selfDoom(ServerPlayer p) {
		if (!(p.level() instanceof ServerLevel level) || !p.isAlive() || p.isSpectator()) return;
		if (!p.isUsingItem() || !p.getUseItem().is(Grandmaster.LASER_ITEM)) return;
		dev.tggamesyt.checkmate.board.ChessBoardBlockEntity.release(p);
		p.stopUsingItem();
		GrandmasterLaser.fire(level, p, p.getEyePosition(), p, GrandmasterLaser.DOOM_FLASH_TICKS, true);
		Grandmaster.playLaser(level, p.getEyePosition());
		p.hurtServer(level, Grandmaster.chessDamage(level, null), Float.MAX_VALUE);
	}
}
