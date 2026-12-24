package dev.tggamesyt.checkmate.client;

import dev.tggamesyt.checkmate.Checkmate;
import dev.tggamesyt.checkmate.board.BoardLayout;
import dev.tggamesyt.checkmate.board.ChessBoardBlockEntity;
import dev.tggamesyt.checkmate.board.PieceShapes;
import dev.tggamesyt.checkmate.chess.ChessGame;
import dev.tggamesyt.checkmate.client.sound.ChessSounds;
import dev.tggamesyt.checkmate.net.Payloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;

/**
 * Mouse handling on boards, chess.com style with Minecraft's buttons:
 * use (right button) = chess.com's left click: select a piece, click a dot to move;
 * attack (left button) does nothing on a board in a game (it isn't mined by accident).
 * Sneak, or hold chess squares / screens, to place or break blocks on a board as usual. Sneak + use with an empty hand:
 * on a piece of the side to move, possess it (walk around as that piece; sneak on a dotted square or click it to play
 * there, sneak on the starting square or sneak + use again to let go); elsewhere switch carpet / full blocks (refused
 * while a game is going on). Use on a finished game's board starts a new one.
 */
public final class BoardInput {
	private BoardInput() {}

	/** Promotion picker order, from the promotion square towards the middle (as on chess.com). */
	public static final int[] PROMOTION_CHOICES = {ChessGame.QUEEN, ChessGame.KNIGHT, ChessGame.ROOK, ChessGame.BISHOP};
	/** {@code corner}: the click landed in the outer corner of one of the board's four corner squares (turns the board). */
	public record Pick(ChessBoardBlockEntity board, int square, double distance, boolean corner) {}
	/** How far into a corner square (as a share of it, on both axes) a click still turns the board. */
	private static final double CORNER_ZONE = 0.3;

	private static boolean useLatched = false;
	/** The board a piece is held on (use pressed on it), if any. */
	private static @Nullable ChessBoardBlockEntity grabBoard;
	private static boolean wasSneaking = false;
	/** The board this player possessed a piece on at the last tick (to drop the forced selection afterwards). */
	private static @Nullable ChessBoardBlockEntity possessedBoard;

	// ------------------------------------------------------------------ picking

	/** The board square under the crosshair (from as far as the board's click range), if no block or entity is in front of it. */
	public static @Nullable Pick pick() {
		return pickFar(); // boards are played from afar too, not only within block reach
	}

	/** The block along the view ray up to {@link #PLACE_RANGE} (screens are clicked from afar), or null. */
	private static @Nullable BlockHitResult screenHit(Minecraft mc) {
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Vec3 eye = mc.player.getEyePosition(pt);
		BlockHitResult hit = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(mc.player.getViewVector(pt).scale(PLACE_RANGE)),
				net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
		if (hit.getType() != HitResult.Type.BLOCK) return null;
		// an entity in front of it takes the click
		if (mc.hitResult instanceof EntityHitResult eh && eh.getLocation().distanceTo(eye) < hit.getLocation().distanceTo(eye)) return null;
		return hit;
	}

	/** The plain square (no board) a held piece goes on: the loose piece looked at, else the square block, up to {@link #PLACE_RANGE}. */
	private static net.minecraft.core.@Nullable BlockPos looseTarget(Minecraft mc) {
		ChessBoardBlockEntity loose = pickLoose(mc, PLACE_RANGE);
		if (loose != null) return loose.getBlockPos();
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Vec3 eye = mc.player.getEyePosition(pt);
		BlockHitResult hit = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(mc.player.getViewVector(pt).scale(PLACE_RANGE)),
				net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
		if (hit.getType() != HitResult.Type.BLOCK || !mc.level.getBlockState(hit.getBlockPos()).is(Checkmate.CHESS_SQUARE)) return null;
		if (mc.hitResult instanceof EntityHitResult eh && eh.getLocation().distanceTo(eye) < hit.getLocation().distanceTo(eye)) return null;
		return ChessBoardBlockEntity.boardAt(mc.level, hit.getBlockPos()) == null ? hit.getBlockPos() : null;
	}

	/** The square block whose loose piece is under the crosshair (nothing in front of it), or null. */
	private static @Nullable ChessBoardBlockEntity pickLoose(Minecraft mc) {
		return pickLoose(mc, PLACE_RANGE);
	}

	private static @Nullable ChessBoardBlockEntity pickLoose(Minecraft mc, double reach) {
		if (mc.player == null || mc.level == null) return null;
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Vec3 eye = mc.player.getEyePosition(pt);
		Vec3 to = eye.add(mc.player.getViewVector(pt).scale(reach));
		ChessBoardBlockEntity best = null;
		double bestT = Double.MAX_VALUE;
		synchronized (ChessBoardBlockEntity.LOOSE) {
			for (ChessBoardBlockEntity be : ChessBoardBlockEntity.LOOSE.keySet()) {
				if (be.isRemoved() || be.getLevel() != mc.level || be.loosePiece() == ChessGame.EMPTY) continue;
				if (Vec3.atCenterOf(be.getBlockPos()).distanceToSqr(eye) > (reach + 3) * (reach + 3)) continue;
				double t = PieceShapes.rayHit(be.looseLayout(), ChessBoardBlockEntity.LOOSE_SQUARE, be.loosePiece(), eye, to);
				if (t >= 0 && t < bestT) { bestT = t; best = be; }
			}
		}
		if (best == null) return null;
		HitResult hit = mc.hitResult;
		if (hit != null && hit.getType() != HitResult.Type.MISS) {
			boolean ours = hit instanceof BlockHitResult bh && bh.getBlockPos().equals(best.getBlockPos());
			if (!ours && hit.getLocation().distanceTo(eye) < bestT - 1.0E-3) return null;
		}
		// beyond the crosshair's reach: nothing solid in front of it either
		BlockHitResult block = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(mc.player.getViewVector(pt).scale(bestT)),
				net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
		if (block.getType() == HitResult.Type.BLOCK && !block.getBlockPos().equals(best.getBlockPos()) && block.getLocation().distanceTo(eye) < bestT - 1.0E-3) return null;
		return best;
	}

	/** How far a held piece item can be put on a board. */
	public static final double PLACE_RANGE = 32;

	/** The board square along the view ray (as far as each board's {@link BoardLayout#clickRange()}), if no block or entity is in front of it. */
	public static @Nullable Pick pickFar() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return null;
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Vec3 eye = mc.player.getEyePosition(pt);
		Vec3 dir = mc.player.getViewVector(pt);
		Pick best = null;
		synchronized (ChessBoardBlockEntity.ANCHORS) {
			for (ChessBoardBlockEntity be : ChessBoardBlockEntity.ANCHORS.keySet()) {
				if (be.isRemoved() || be.getLevel() != mc.level || be.layout() == null) continue;
				Pick p = pick(be, eye, dir, be.layout().clickRange());
				if (p != null && (best == null || p.distance() < best.distance())) best = p;
			}
		}
		if (best == null) return null;
		if (mc.hitResult instanceof EntityHitResult eh && eh.getLocation().distanceTo(eye) < best.distance() - 1.0E-3) return null;
		BlockHitResult block = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(dir.scale(best.distance())),
				net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
		if (block.getType() == HitResult.Type.BLOCK) {
			var bp = block.getBlockPos();
			boolean ours = mc.level.getBlockState(bp).is(Checkmate.CHESS_SQUARE) && best.board().layout().contains(bp.getX(), bp.getZ());
			if (!ours && block.getLocation().distanceTo(eye) < best.distance() - 1.0E-3) return null;
		}
		return best;
	}

	public static @Nullable Pick pick(ChessBoardBlockEntity be, Vec3 eye, Vec3 dir, double reach) {
		BoardLayout l = be.layout();
		if (l == null) return null;
		double c = l.cell();
		double ax = l.anchor().getX(), az = l.anchor().getZ(), y0 = l.anchor().getY() + l.surface();
		double bestT = Double.MAX_VALUE;
		int bestSq = -1;
		boolean corner = false;
		// pieces first: looking at a piece picks its square even when the ray would reach the board behind it
		ChessGame g = be.game();
		for (int sq = 0; sq < 64; sq++) {
			int p = g.board[sq];
			if (p == ChessGame.EMPTY || sq == be.possessSquare()) continue; // a possessed piece walks around as a player
			// the piece's own model boxes (same as its collision)
			double t = PieceShapes.rayHit(l, sq, p, eye, eye.add(dir.scale(reach)));
			if (t >= 0 && t < bestT) { bestT = t; bestSq = sq; }
		}
		if (Math.abs(dir.y) > 1.0E-6) {
			double t = (y0 - eye.y) / dir.y;
			// the board's very corner turns it, even through the rook standing there (as long as the ray only hits
			// that corner square's own piece on the way)
			if (t >= 0 && t <= reach) {
				double px = eye.x + dir.x * t - ax, pz = eye.z + dir.z * t - az;
				if (px >= 0 && pz >= 0 && px < l.size() && pz < l.size()) {
					int u = Math.min(7, (int) Math.floor(px / c)), v = Math.min(7, (int) Math.floor(pz / c));
					double fu = px / c - u, fv = pz / c - v;
					boolean nearU = (u == 0 && fu < CORNER_ZONE) || (u == 7 && fu > 1 - CORNER_ZONE);
					boolean nearV = (v == 0 && fv < CORNER_ZONE) || (v == 7 && fv > 1 - CORNER_ZONE);
					int sq = l.squareAt(u, v);
					if (nearU && nearV && (bestSq < 0 || bestSq == sq)) return new Pick(be, sq, t, true);
				}
			}
			if (t >= 0 && t < bestT) {
				double px = eye.x + dir.x * t - ax, pz = eye.z + dir.z * t - az;
				if (px >= 0 && pz >= 0 && px < l.size() && pz < l.size()) {
					int u = Math.min(7, (int) Math.floor(px / c)), v = Math.min(7, (int) Math.floor(pz / c));
					bestT = t;
					bestSq = l.squareAt(u, v);
					// within the outer corner of a corner square
					double fu = px / c - u, fv = pz / c - v;
					boolean nearU = (u == 0 && fu < CORNER_ZONE) || (u == 7 && fu > 1 - CORNER_ZONE);
					boolean nearV = (v == 0 && fv < CORNER_ZONE) || (v == 7 && fv > 1 - CORNER_ZONE);
					corner = nearU && nearV;
				}
			}
		}
		return bestSq < 0 || bestT > reach ? null : new Pick(be, bestSq, bestT, corner);
	}

	// ------------------------------------------------------------------ use = chess.com left click

	/** Called before vanilla handles the use key; true = we handled it (vanilla does nothing). */
	public static boolean onUse() {
		if (useLatched) return true;
		Minecraft mc = Minecraft.getInstance();
		// holding a board square or a screen: place it as usual; the Grandmaster's laser fires
		if (holdsBuildingItem(mc) || mc.player.getItemInHand(InteractionHand.MAIN_HAND).is(dev.tggamesyt.checkmate.boss.Grandmaster.LASER_ITEM)) return false;
		// screen buttons (sneak + use on a screen still switches its shape)
		if (!mc.player.isShiftKeyDown() && screenHit(mc) instanceof BlockHitResult bh && ScreenClicks.click(bh)) {
			useLatched = true;
			swing(mc);
			return true;
		}
		if (mc.player.isShiftKeyDown() && mc.player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty()) {
			ChessBoardBlockEntity mine = Possession.boardOf(mc.player.getUUID(), mc.level);
			if (mine != null) {
				// on another piece we may possess: become that one; anywhere else: let go
				Pick at = pick();
				if (at != null && at.square() != possessedSquare(at.board()) && at.board().mayPossess(mc.player.getUUID(), at.square())) {
					ClientPlayNetworking.send(new Payloads.PossessRequest(at.board().getBlockPos(), at.square()));
				} else {
					ClientPlayNetworking.send(new Payloads.PossessRequest(mine.getBlockPos(), -1));
				}
				useLatched = true;
				swing(mc);
				return true;
			}
		}
		int held = heldPiece(mc);
		if (held != ChessGame.EMPTY && !mc.player.isShiftKeyDown()) {
			// a piece item: put it on the square looked at, from afar too (the other player may have to allow it first)
			Pick far = pickFar();
			if (far == null) {
				// no board there: a plain square (or the loose piece on one) along the view, from afar too
				net.minecraft.core.BlockPos square = looseTarget(mc);
				if (square == null) return false;
				ClientPlayNetworking.send(new Payloads.PlaceLoose(square));
				useLatched = true;
				swing(mc);
				return true;
			}
			ClientPlayNetworking.send(new Payloads.PlaceRequest(far.board().getBlockPos(), far.square(), held));
			useLatched = true;
			swing(mc);
			return true;
		}
		Pick pick = pick();
		if (pick == null) return false;
		if (mc.player.isShiftKeyDown()) {
			if (!mc.player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty()) return false;
			ChessBoardBlockEntity be = pick.board();
			// anything but a piece to possess: vanilla's sneak-use, which switches carpet / full blocks (refused mid-game)
			if (!be.mayPossess(mc.player.getUUID(), pick.square())) return false;
			ClientPlayNetworking.send(new Payloads.PossessRequest(be.getBlockPos(), pick.square()));
			useLatched = true;
			swing(mc);
			return true;
		}
		useLatched = true;
		swing(mc);
		if (pick.corner()) {
			// a click on the board's very corner turns it a quarter
			ClientPlayNetworking.send(new Payloads.RotateRequest(pick.board().getBlockPos()));
			return true;
		}
		if (pick.board().game().status != ChessGame.Status.ONGOING) {
			// a finished game: clicking the board sets up a new one
			ClientPlayNetworking.send(new Payloads.ResetRequest(pick.board().getBlockPos()));
			return true;
		}
		grabOrClick(pick.board(), pick.square());
		return true;
	}

	/** Pressing use on a piece we can move also picks it up: held, it follows the view and is played where let go. */
	private static void grabOrClick(ChessBoardBlockEntity be, int sq) {
		ClientBoardState s = ClientBoardState.of(be.getBlockPos());
		boolean reselect = sq == s.selected && s.promoTo < 0 && possessedSquare(be) < 0;
		if (!reselect) click(be, sq);
		if (s.selected == sq && s.promoTo < 0 && possessedSquare(be) < 0) {
			s.grabSquare = sq;
			s.grabNanos = System.nanoTime();
			s.dragging = false;
			s.deselectOnRelease = reselect; // a click (no drag) on the selected piece lets go of it, as before
			grabBoard = be;
		}
	}

	/** Where the view ray meets {@code be}'s surface, relative to its anchor and kept on the board; null if it doesn't. */
	public static float @Nullable [] dragPoint(ChessBoardBlockEntity be, float partialTick) {
		Minecraft mc = Minecraft.getInstance();
		BoardLayout l = be.layout();
		if (mc.player == null || l == null) return null;
		Vec3 eye = mc.player.getEyePosition(partialTick), dir = mc.player.getViewVector(partialTick);
		double y0 = l.anchor().getY() + l.surface();
		if (dir.y > -1.0E-4) return null;
		double t = (y0 - eye.y) / dir.y;
		if (t < 0 || t > l.clickRange()) return null;
		double c = l.cell();
		float px = (float) (eye.x + dir.x * t - l.anchor().getX()), pz = (float) (eye.z + dir.z * t - l.anchor().getZ());
		return new float[] {(float) Math.clamp(px, c * 0.25, l.size() - c * 0.25), (float) Math.clamp(pz, c * 0.25, l.size() - c * 0.25)};
	}

	private static void tickGrab(Minecraft mc) {
		ChessBoardBlockEntity be = grabBoard;
		if (be == null) return;
		ClientBoardState s = ClientBoardState.of(be.getBlockPos());
		BoardLayout l = be.layout();
		ChessGame g = be.game();
		if (be.isRemoved() || l == null || s.grabSquare < 0 || s.selected != s.grabSquare || g.board[s.grabSquare] == ChessGame.EMPTY) {
			s.grabSquare = -1;
			s.dragging = false;
			grabBoard = null;
			return;
		}
		float[] at = dragPoint(be, 1);
		if (at != null) {
			int sq = l.squareAt(Math.min(7, (int) (at[0] / l.cell())), Math.min(7, (int) (at[1] / l.cell())));
			if (!s.dragging && mc.options.keyUse.isDown() && (sq != s.grabSquare || System.nanoTime() - s.grabNanos > 150_000_000L)) {
				s.dragging = true;
				s.dragX = at[0];
				s.dragZ = at[1];
			}
		}
		if (mc.options.keyUse.isDown()) return;
		// let go
		int from = s.grabSquare;
		boolean dragged = s.dragging;
		s.grabSquare = -1;
		s.dragging = false;
		grabBoard = null;
		if (dragged) {
			int to = from;
			if (at != null) to = l.squareAt(Math.min(7, (int) (at[0] / l.cell())), Math.min(7, (int) (at[1] / l.cell())));
			if (to != from) {
				s.sentFrom = -1;
				click(be, to);
				if (s.sentFrom == from && s.sentTo == to) {
					s.dropped = true;
					s.dropNanos = System.nanoTime();
				}
			}
		} else if (s.deselectOnRelease) {
			s.deselect();
		}
	}

	private static void click(ChessBoardBlockEntity be, int sq) {
		ClientBoardState s = ClientBoardState.of(be.getBlockPos());
		ChessGame g = be.game();
		if (s.promoTo >= 0) {
			int idx = promotionIndex(s.promoTo, sq);
			if (idx >= 0) send(be, s, new ChessGame.Move(s.promoFrom, s.promoTo, PROMOTION_CHOICES[idx]));
			s.closePromotion();
			s.deselect();
			return;
		}
		int own = possessedSquare(be);
		if (own >= 0) {
			// possessing: another piece we may take over (either colour if both seats are ours) = possess that one, unless
			// it's a capture our piece can make right now; not our turn = nothing to play
			int target = g.board[sq];
			boolean ourTurn = ChessGame.isWhite(g.board[own]) == g.whiteToMove;
			boolean capture = ourTurn && s.legal.stream().anyMatch(m -> m.to() == sq);
			if (target != ChessGame.EMPTY && sq != own && !capture) {
				if (be.mayPossess(Minecraft.getInstance().player.getUUID(), sq)) ClientPlayNetworking.send(new Payloads.PossessRequest(be.getBlockPos(), sq));
				return;
			}
			if (sq == own || !ourTurn) return;
		}
		if (s.selected >= 0 && sq != s.selected) {
			// a square the selected piece can't go to: chess.com's "illegal" sound and a red blink,
			// on the king when the move would leave it in check, else on the square clicked
			int target = g.board[sq];
			boolean ownPiece = target != ChessGame.EMPTY && ChessGame.isWhite(target) == g.whiteToMove;
			if (!ownPiece && s.legal.stream().noneMatch(m -> m.to() == sq)) {
				CheckmateClient.play(be, ChessSounds.ILLEGAL);
				s.flashSquare = g.isPseudoMove(s.selected, sq) ? g.kingSquare(g.whiteToMove) : sq;
				s.flashStart = System.nanoTime();
				s.deselect();
				return;
			}
			for (ChessGame.Move m : s.legal) {
				if (m.to() != sq) continue;
				if (m.promotion() != 0) {
					s.promoFrom = m.from();
					s.promoTo = m.to();
				} else {
					send(be, s, m);
					s.deselect();
				}
				return;
			}
		}
		int p = g.board[sq];
		if (possessedSquare(be) >= 0) {
			// while possessing, the possessed piece stays selected; other own pieces can't be picked up
			if (p != ChessGame.EMPTY && ChessGame.isWhite(p) == g.whiteToMove) return;
			s.deselect();
			return;
		}
		if (sq == s.selected) {
			s.deselect();
		} else if (p != ChessGame.EMPTY && ChessGame.isWhite(p) == g.whiteToMove && g.status == ChessGame.Status.ONGOING && maySit(be, g.whiteToMove)) {
			s.selected = sq;
			s.legal = g.legalMovesFrom(sq);
		} else {
			s.deselect();
		}
	}

	/** The seat of that colour is free or ours (someone else's pieces can't be picked up). */
	private static boolean maySit(ChessBoardBlockEntity be, boolean white) {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && be.maySit(mc.player.getUUID(), white);
	}

	/** Which promotion choice (0..3) sits on {@code sq}, or -1. */
	public static int promotionIndex(int promoTo, int sq) {
		int step = (promoTo >> 3) == 7 ? -8 : 8;
		for (int i = 0; i < 4; i++) if (promoTo + step * i == sq) return i;
		return -1;
	}

	private static void send(ChessBoardBlockEntity be, ClientBoardState s, ChessGame.Move m) {
		s.sentFrom = m.from();
		s.sentTo = m.to();
		ClientPlayNetworking.send(new Payloads.MoveRequest(be.getBlockPos(), m.encode()));
	}

	// ------------------------------------------------------------------ attack

	/** Called before vanilla starts an attack; true = we handled it (a board in a game isn't mined by accident). */
	public static boolean onAttackStart() {
		Minecraft mc = Minecraft.getInstance();
		ChessBoardBlockEntity loose = pickLoose(mc);
		if (loose != null) {
			// a loose piece (on a square that's no board): hit it to take it
			ClientPlayNetworking.send(new Payloads.TakeLoose(loose.getBlockPos()));
			swing(mc);
			return true;
		}
		if (mc.player.isShiftKeyDown() || holdsBuildingItem(mc)) return false;
		Pick pick = pick();
		return pick != null && !breaksInstead(pick);
	}

	/** Vanilla must not keep mining a board in a game. */
	public static boolean blocksContinueAttack() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return false;
		if (pickLoose(mc) != null) return true;
		if (mc.player.isShiftKeyDown() || holdsBuildingItem(mc)) return false;
		Pick pick = pick();
		return pick != null && !breaksInstead(pick);
	}

	/** Holding chess squares or screens: clicks place and break blocks as usual. */
	private static boolean holdsBuildingItem(Minecraft mc) {
		var stack = mc.player.getItemInHand(InteractionHand.MAIN_HAND);
		return stack.is(Checkmate.CHESS_SQUARE_ITEM) || stack.is(Checkmate.CHESS_SCREEN_ITEM);
	}

	/** The piece code of the piece item in the main hand, or EMPTY. */
	private static int heldPiece(Minecraft mc) {
		var stack = mc.player.getItemInHand(InteractionHand.MAIN_HAND);
		for (int i = 1; i < Checkmate.PIECES.length; i++) {
			if (Checkmate.PIECES[i] != null && stack.is(Checkmate.PIECES[i])) return i == 7 ? ChessGame.KING : i == 15 ? (ChessGame.KING | ChessGame.BLACK) : i;
		}
		return ChessGame.EMPTY;
	}

	private static void swing(Minecraft mc) {
		mc.player.swing(InteractionHand.MAIN_HAND, mc.player.getMainHandItem().getInteractAnimation(), false);
		ClientPlayNetworking.send(new Payloads.Swing());
	}

	/** Before a board's first move, attacking an empty square breaks the block. */
	private static boolean breaksInstead(Pick pick) {
		ChessGame g = pick.board().game();
		return g.ply == 0 && g.status == ChessGame.Status.ONGOING && g.board[pick.square()] == ChessGame.EMPTY;
	}

	/** Square this player possesses on {@code be}, or -1. */
	private static int possessedSquare(ChessBoardBlockEntity be) {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && mc.player.getUUID().equals(be.possessor()) ? be.possessSquare() : -1;
	}

	/** While possessing: keep the piece selected (its dots show) and sneak = play the square we stand on. */
	private static void possessionTick(Minecraft mc) {
		boolean sneaking = mc.player.isShiftKeyDown();
		ChessBoardBlockEntity be = Possession.boardOf(mc.player.getUUID(), mc.level);
		if (possessedBoard != null && possessedBoard != be) {
			ClientBoardState.of(possessedBoard.getBlockPos()).deselect();
		}
		possessedBoard = be;
		if (be != null && be.layout() != null) {
			ClientBoardState s = ClientBoardState.of(be.getBlockPos());
			int own = be.possessSquare();
			ChessGame g = be.game();
			boolean ourTurn = ChessGame.isWhite(g.board[own]) == g.whiteToMove;
			if ((s.selected != own || (ourTurn && s.legal.isEmpty())) && s.promoTo < 0) {
				s.selected = own;
				s.legal = ourTurn ? g.legalMovesFrom(own) : new ArrayList<>();
			}
			if (sneaking && !wasSneaking && s.promoTo < 0) {
				// sneak on our own square: let go; on a dot: play it and stay the piece; anywhere else: illegal
				int under = squareUnder(be, mc.player.position());
				if (under == own) {
					ClientPlayNetworking.send(new Payloads.PossessRequest(be.getBlockPos(), -1));
				} else if (under >= 0 && ourTurn) {
					click(be, under);
				}
			}
		}
		wasSneaking = sneaking;
	}

	/** The square under a position on the board, or -1 off the board. */
	public static int squareUnder(ChessBoardBlockEntity be, Vec3 pos) {
		BoardLayout l = be.layout();
		if (l == null) return -1;
		double c = l.cell();
		double px = pos.x - l.anchor().getX(), pz = pos.z - l.anchor().getZ();
		if (px < 0 || pz < 0 || px >= l.size() || pz >= l.size() || Math.abs(pos.y - (l.anchor().getY() + l.surface())) > 1.5 * Math.max(1, c)) return -1;
		return l.squareAt(Math.min(7, (int) Math.floor(px / c)), Math.min(7, (int) Math.floor(pz / c)));
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		if (!mc.options.keyUse.isDown()) useLatched = false;
		if (mc.player != null && mc.level != null) possessionTick(mc);
		if (mc.player != null) tickGrab(mc);
	}

	/** A new move or game arrived: drop selection and picker (chess.com clears them on a move). */
	public static void onBoardChanged(ChessBoardBlockEntity be) {
		ClientBoardState s = ClientBoardState.of(be.getBlockPos());
		s.deselect();
		s.closePromotion();
		s.legal = new ArrayList<>();
	}
}
