package dev.tggamesyt.checkmate.client;

import dev.tggamesyt.checkmate.board.ChessBoardBlockEntity;
import dev.tggamesyt.checkmate.chess.ChessGame;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/** Client view of piece possession (players who shift-clicked a piece and now walk around as it). */
public final class Possession {
	private Possession() {}

	/** The board on which {@code player} possesses a piece, or null. */
	public static @Nullable ChessBoardBlockEntity boardOf(UUID player, @Nullable Level level) {
		if (level == null) return null;
		synchronized (ChessBoardBlockEntity.ANCHORS) {
			for (ChessBoardBlockEntity be : ChessBoardBlockEntity.ANCHORS.keySet()) {
				if (be.getLevel() == level && !be.isRemoved() && player.equals(be.possessor()) && be.possessSquare() >= 0) return be;
			}
		}
		return null;
	}

	/** A possessed player is drawn as their piece by the board renderer, not as a player. */
	public static boolean isPossessed(Entity entity) {
		return entity instanceof Player p && boardOf(p.getUUID(), p.level()) != null;
	}

	/** Colour of the piece this client's player possesses: true white, false black, null none. */
	public static @Nullable Boolean localWhite() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return null;
		ChessBoardBlockEntity be = boardOf(mc.player.getUUID(), mc.level);
		if (be == null) return null;
		int piece = be.game().board[be.possessSquare()];
		return piece == ChessGame.EMPTY ? null : ChessGame.isWhite(piece);
	}
}
