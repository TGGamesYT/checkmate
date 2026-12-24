package dev.tggamesyt.checkmate.client;

import dev.tggamesyt.checkmate.chess.ChessGame;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What only this player sees on a board: selection, hints, the promotion picker. */
public final class ClientBoardState {
	private static final Map<BlockPos, ClientBoardState> STATES = new HashMap<>();

	public static ClientBoardState of(BlockPos anchor) {
		return STATES.computeIfAbsent(anchor.immutable(), p -> new ClientBoardState());
	}

	public static void clearAll() {
		STATES.clear();
	}

	public int selected = -1;
	public List<ChessGame.Move> legal = new ArrayList<>();
	/** Promotion picker open for this move, -1 if closed. */
	public int promoFrom = -1, promoTo = -1;
	/** The move this player last sent, to tell our own moves from the opponent's (move-self / move-opponent sound). */
	public int sentFrom = -1, sentTo = -1;
	/** Last status seen, to notice a game ending without a move (flag fall). */
	public ChessGame.Status lastStatus = ChessGame.Status.ONGOING;
	/** Clock readings at the last tick, for the ten-seconds warning. */
	/** Square blinking red after an illegal click (the king when the move would leave it in check), -1 if none. */
	public int flashSquare = -1;
	public long flashStart;
	public long whiteLeft = Long.MAX_VALUE, blackLeft = Long.MAX_VALUE;

	/** Held use on a movable piece: its square (-1 if none), when, and whether it's being dragged yet. */
	public int grabSquare = -1;
	public long grabNanos;
	public boolean dragging, deselectOnRelease;
	/** Where the dragged piece is (relative to the anchor), and its lean / streak like a sliding piece. */
	public float dragX, dragZ;
	public final dev.tggamesyt.checkmate.client.render.PossessMotion dragMotion = new dev.tggamesyt.checkmate.client.render.PossessMotion();
	/** A dropped move waiting for the server: the piece is shown on its target meanwhile (and doesn't slide there). */
	public boolean dropped;
	public long dropNanos;

	public void deselect() {
		selected = -1;
		legal = new ArrayList<>();
	}


	public void closePromotion() {
		promoFrom = promoTo = -1;
	}
}
