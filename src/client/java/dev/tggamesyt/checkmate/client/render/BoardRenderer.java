package dev.tggamesyt.checkmate.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.tggamesyt.checkmate.Checkmate;
import dev.tggamesyt.checkmate.board.BoardLayout;
import dev.tggamesyt.checkmate.board.ChessBoardBlockEntity;
import dev.tggamesyt.checkmate.chess.ChessGame;
import dev.tggamesyt.checkmate.client.BoardInput;
import dev.tggamesyt.checkmate.client.ClientBoardState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws a board from its anchor: chess.com's highlights, move hints, coordinates, pieces (with the slide animation),
 * and the promotion picker.
 */
public class BoardRenderer implements BlockEntityRenderer<ChessBoardBlockEntity, BoardRenderState> {
	// chess.com "Green" board and overlays
	public static final int LIGHT = 0xFFEEEED2, DARK = 0xFF769656;
	public static final int HIGHLIGHT = 0x80FFFF33;     // last move / selected: rgba(255,255,51,.5)
	public static final int RED = 0xCCEB6150;           // king in check, illegal-click blink: rgba(235,97,80,.8)
	public static final int HINT = 0x24000000;          // legal move dot / capture ring: rgba(0,0,0,.14)
	public static final int PROMOTION_BG = 0xFFFFFFFF;

	/*
	 * chess.com's slide, measured frame by frame from a screen recording of the app:
	 * - about 200 ms whatever the distance, on an ease-out-cubic curve (fast start, long settle);
	 * - the piece itself stays sharp but leans back against its motion (top trailing, ~12-15 degrees at the start),
	 *   then sways past upright as it stops and settles, like something on a spring;
	 * - a soft white light streak, about 0.4 of a square wide, trails from the piece back to where it was ~50 ms
	 *   earlier, fading from ~55 % at the piece to nothing at the tail.
	 */
	public static final float SLIDE_MS = 200;
	/** The lean keeps swaying this long after the piece arrived. */
	public static final float SETTLE_MS = 160;
	public static final float LEAN_MAX_DEG = 18, LEAN_SPEED_REF = 14; // squares per second for ~76 % of the max
	public static final float LEAN_OMEGA = (float) (2 * Math.PI / 0.16), LEAN_DAMPING = 0.5F;
	public static final float STREAK_LAG_MS = 50, STREAK_WIDTH = 0.42F, STREAK_ALPHA = 0.55F;
	/** A possessing player leans like a sliding piece, but walking is slower than a slide: lean sooner. */
	public static final float PLAYER_LEAN_SPEED_REF = 7;
	/** chess.com blinks the square red three times after an illegal move. */
	public static final long FLASH_NANOS = 1_100_000_000L, FLASH_PERIOD_NANOS = 180_000_000L;

	/** Slide progress 0..1 at {@code ms} after the move. */
	public static float slide(float ms) {
		float s = Math.clamp(ms / SLIDE_MS, 0, 1);
		float u = 1 - s;
		return 1 - u * u * u;
	}

	/**
	 * Lean in degrees (positive = top trailing the motion) at {@code ms}: a damped spring pulled towards a lean that
	 * grows with the piece's speed. Integrated from the start each frame, so it is the same at any frame rate.
	 */
	public static float lean(float ms, float squares) {
		float angle = 0, vel = 0, dt = 0.001F;
		for (float t = 0; t < ms; t += 1) {
			float s = Math.min(1, t / SLIDE_MS), u = 1 - s;
			float speed = s >= 1 ? 0 : squares * 3 * u * u / (SLIDE_MS / 1000F); // squares per second
			float target = LEAN_MAX_DEG * (float) Math.tanh(speed / LEAN_SPEED_REF);
			float acc = LEAN_OMEGA * LEAN_OMEGA * (target - angle) - 2 * LEAN_DAMPING * LEAN_OMEGA * vel;
			vel += acc * dt;
			angle += vel * dt;
		}
		return angle;
	}

	/** Tests: freezes the slide of the last move at this progress (0..1); negative = off. */
	public static float debugAnimProgress = -1;

	private static final float Y_HIGHLIGHT = 0.0015F, Y_HINT = 0.003F, Y_TEXT = 0.0025F, Y_ARROW = 0.004F;

	private final ItemModelResolver itemModels;
	private final Font font;

	public BoardRenderer(BlockEntityRendererProvider.Context context) {
		this.itemModels = context.itemModelResolver();
		this.font = context.font();
	}

	@Override
	public BoardRenderState createRenderState() {
		return new BoardRenderState();
	}

	@Override
	public boolean shouldRenderOffScreen() {
		return true; // boards reach far beyond their anchor block
	}

	@Override
	public int getViewDistance() {
		return 96;
	}

	@Override
	public boolean shouldRender(ChessBoardBlockEntity be, Vec3 camera) {
		BoardLayout l = be.layout();
		if (l == null) return be.loosePiece() != ChessGame.EMPTY && Vec3.atCenterOf(be.getBlockPos()).closerThan(camera, getViewDistance());
		double half = l.size() / 2.0;
		Vec3 center = new Vec3(l.anchor().getX() + half, l.anchor().getY(), l.anchor().getZ() + half);
		return center.closerThan(camera, getViewDistance() + half);
	}

	@Override
	public void extractRenderState(ChessBoardBlockEntity be, BoardRenderState state, float partialTicks, Vec3 camera,
			ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
		BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, camera, breakProgress);
		state.layout = be.layout();
		state.loose = ChessGame.EMPTY;
		if (state.layout == null) {
			// a loose piece on a square that's no board
			int p = be.loosePiece();
			if (p != ChessGame.EMPTY && Checkmate.PIECES[p] != null) {
				state.loose = p;
				state.looseLayout = be.looseLayout();
				itemModels.updateForTopItem(state.pieces[p], new ItemStack(Checkmate.PIECES[p]), ItemDisplayContext.NONE, be.getLevel(), null, 0);
			}
			return;
		}
		ChessGame g = be.game();
		System.arraycopy(g.board, 0, state.board, 0, 64);
		state.lastFrom = g.lastFrom;
		state.lastTo = g.lastTo;
		state.checkSquare = g.inCheck(g.whiteToMove) ? g.kingSquare(g.whiteToMove) : -1;

		// animation
		state.animProgress = 1;
		state.sliding = false;
		state.lean = 0;
		state.streakTail = 1;
		float elapsed = -1;
		if (be.animate && be.sliding) {
			elapsed = (System.nanoTime() - be.animStart) / 1.0E6F;
			if (elapsed >= SLIDE_MS + SETTLE_MS) { be.animate = false; elapsed = -1; }
		}
		if (debugAnimProgress >= 0 && g.lastFrom >= 0) elapsed = inverseSlide(debugAnimProgress);
		if (elapsed >= 0) {
			int df = (g.lastFrom & 7) - (g.lastTo & 7), dr = (g.lastFrom >> 3) - (g.lastTo >> 3);
			state.sliding = true;
			state.animProgress = slide(elapsed);
			state.streakTail = slide(elapsed - STREAK_LAG_MS);
			state.lean = lean(elapsed, (float) Math.sqrt(df * df + dr * dr));
			if (g.lastRookFrom >= 0) state.rookLean = lean(elapsed, Math.abs((g.lastRookFrom & 7) - (g.lastRookTo & 7)));
		}

		// a possessed piece walks around with its player (drawn by the player renderer): not on its square
		state.possessSquare = be.possessSquare();
		Minecraft client = Minecraft.getInstance();
		if (state.possessSquare >= 0 && (client.level == null || be.possessor() == null || client.level.getPlayerByUUID(be.possessor()) == null)) {
			state.possessSquare = -1; // its player isn't loaded here: the piece stays on its square
		}

		// red blink after an illegal click
		ClientBoardState cs = ClientBoardState.of(be.getBlockPos());
		state.flashSquare = -1;
		if (cs.flashSquare >= 0) {
			long fe = System.nanoTime() - cs.flashStart;
			if (fe > FLASH_NANOS) cs.flashSquare = -1;
			else if ((fe / FLASH_PERIOD_NANOS) % 2 == 0) state.flashSquare = cs.flashSquare;
		}
		state.movedPiece = g.lastMoved;
		state.capturedPiece = g.lastCaptured;
		state.captureSquare = g.lastCaptureSquare;
		state.rookFrom = g.lastRookFrom;
		state.rookTo = g.lastRookTo;

		ClientBoardState s = ClientBoardState.of(be.getBlockPos());
		state.selected = s.selected;
		// a piece held up and dragged: it follows the view, leaning and streaking like a sliding piece
		state.dragSquare = -1;
		if (s.dragging && s.grabSquare >= 0) {
			float[] at = dev.tggamesyt.checkmate.client.BoardInput.dragPoint(be, partialTicks);
			if (at != null) { s.dragX = at[0]; s.dragZ = at[1]; }
			long now = System.nanoTime();
			float c = state.layout.cell();
			Vec3 world = new Vec3(state.layout.anchor().getX() + s.dragX, 0, state.layout.anchor().getZ() + s.dragZ);
			s.dragMotion.update(world, c, now);
			double[] tail = s.dragMotion.tail(now);
			state.dragSquare = s.grabSquare;
			state.dragX = s.dragX;
			state.dragZ = s.dragZ;
			state.dragTailX = (float) (tail[0] - state.layout.anchor().getX());
			state.dragTailZ = (float) (tail[1] - state.layout.anchor().getZ());
			state.dragLean = s.dragMotion.lean;
			state.dragDirX = s.dragMotion.dirX;
			state.dragDirZ = s.dragMotion.dirZ;
		}
		// a dropped move on its way to the server: already shown on its target
		state.dropFrom = state.dropTo = -1;
		if (s.dropped && System.nanoTime() - s.dropNanos > 1_000_000_000L) s.dropped = false;
		if (s.dropped && s.sentFrom >= 0) { state.dropFrom = s.sentFrom; state.dropTo = s.sentTo; }
		state.hints.clear();
		for (ChessGame.Move m : s.legal) {
			if (state.hints.stream().noneMatch(h -> h[0] == m.to())) {
				boolean capture = g.board[m.to()] != ChessGame.EMPTY;
				state.hints.add(new int[] {m.to(), capture ? 1 : 0});
			}
		}
		state.promoFrom = s.promoFrom;
		state.promoTo = s.promoTo;
		state.promoWhite = s.promoFrom >= 0 && ChessGame.isWhite(g.board[s.promoFrom]);

		for (int code = 1; code < 16; code++) {
			if (Checkmate.PIECES[code] == null) continue;
			ItemStackRenderState item = state.pieces[code];
			itemModels.updateForTopItem(item, new ItemStack(Checkmate.PIECES[code]), ItemDisplayContext.NONE, be.getLevel(), null, 0);
		}
	}

	/** Milliseconds at which the slide reaches {@code progress} (tests freeze the slide by progress). */
	private static float inverseSlide(float progress) {
		return SLIDE_MS * (1 - (float) Math.cbrt(1 - Math.clamp(progress, 0, 1)));
	}

	// ------------------------------------------------------------------ drawing

	@Override
	public void submit(BoardRenderState state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		BoardLayout l = state.layout;
		if (l == null) {
			if (state.loose != ChessGame.EMPTY && state.looseLayout != null)
				pieceAt(state, pose, out, state.looseLayout, state.loose, 0.5F, state.looseLayout.surface(), 0.5F, 1, 0, 0, 0);
			return;
		}
		float c = l.cell();
		float y0 = l.surface();

		// --- square highlights (last move, selection, check, illegal-click blink)
		List<int[]> fills = new ArrayList<>(); // {square, colour}
		if (state.lastFrom >= 0) {
			fills.add(new int[] {state.lastFrom, HIGHLIGHT});
			fills.add(new int[] {state.lastTo, HIGHLIGHT});
		}
		if (state.selected >= 0 && state.selected != state.lastFrom && state.selected != state.lastTo) fills.add(new int[] {state.selected, HIGHLIGHT});
		if (state.checkSquare >= 0) fills.add(new int[] {state.checkSquare, RED});
		if (state.flashSquare >= 0) fills.add(new int[] {state.flashSquare, RED});
		if (state.promoTo >= 0) {
			for (int i = 0; i < 4; i++) fills.add(new int[] {promotionSquare(state.promoTo, i), PROMOTION_BG});
		}
		out.submitCustomGeometry(pose, OverlayRenderTypes.ON_BOARD, (p, buf) -> {
			// one fill per square: red (check, blink) replaces the yellow, like chess.com
			java.util.Map<Integer, Integer> top = new java.util.LinkedHashMap<>();
			for (int[] f : fills) top.put(f[0], f[1]);
			for (var e : top.entrySet()) {
				int sq = e.getKey();
				float x = l.u(sq & 7, sq >> 3) * c, z = l.v(sq & 7, sq >> 3) * c;
				quad(buf, p, x, y0 + Y_HIGHLIGHT, z, x + c, z + c, e.getValue());
			}
			// move hints: a dot on empty squares, a ring around capturable pieces
			for (int[] h : state.hints) {
				int sq = h[0];
				float cx = (l.u(sq & 7, sq >> 3) + 0.5F) * c, cz = (l.v(sq & 7, sq >> 3) + 0.5F) * c;
				if (h[1] == 0) disc(buf, p, cx, y0 + Y_HINT, cz, 0.0F, c * 0.165F, HINT);
				else disc(buf, p, cx, y0 + Y_HINT, cz, c * 0.405F, c * 0.5F, HINT);
			}
		});

		// --- coordinates (chess.com: ranks top-left of the left file, files bottom-right of the first rank)
		submitCoordinates(state, pose, out, l, c, y0 + Y_TEXT);

		// --- pieces
		int moveFrom = state.sliding ? state.lastFrom : -1;
		for (int sq = 0; sq < 64; sq++) {
			int piece = state.board[sq];
			if (piece == ChessGame.EMPTY) continue;
			if (state.promoTo >= 0 && (sq == state.promoFrom || promotionIndexOf(state.promoTo, sq) >= 0)) continue;
			if (moveFrom >= 0 && (sq == state.lastTo || sq == state.rookTo)) continue; // drawn moving below
			if (sq == state.possessSquare) continue; // drawn at its player below
			if (sq == state.dragSquare || sq == state.dropFrom) continue; // drawn where it's held / dropped below
			if (sq == state.dropTo) continue; // a dropped piece is taking it
			if (piece == (ChessGame.KING | (piece & ChessGame.BLACK)) && sq == state.checkSquare) piece = ChessGame.isWhite(piece) ? 7 : 15;
			piece(state, pose, out, l, piece, sq, sq, 1, c, y0);
		}
		if (moveFrom >= 0) {
			if (state.animProgress < 1 && state.capturedPiece != ChessGame.EMPTY && state.captureSquare >= 0)
				piece(state, pose, out, l, state.capturedPiece, state.captureSquare, state.captureSquare, 1, c, y0);
			int moved = state.board[state.lastTo] != ChessGame.EMPTY && state.animProgress >= 1 ? state.board[state.lastTo] : state.movedPiece;
			streak(pose, out, l, state.lastFrom, state.lastTo, state.streakTail, state.animProgress, c, y0);
			piece(state, pose, out, l, moved, state.lastFrom, state.lastTo, state.animProgress, c, y0, state.lean);
			if (state.rookFrom >= 0) {
				streak(pose, out, l, state.rookFrom, state.rookTo, state.streakTail, state.animProgress, c, y0);
				piece(state, pose, out, l, state.board[state.rookTo], state.rookFrom, state.rookTo, state.animProgress, c, y0, state.rookLean);
			}
		}
		if (state.dragSquare >= 0) {
			streak(pose, out, state.dragTailX, state.dragTailZ, state.dragX, state.dragZ, c, y0);
			pieceAt(state, pose, out, l, state.board[state.dragSquare], state.dragX, y0, state.dragZ, c, state.dragLean, state.dragDirX, state.dragDirZ);
		}
		if (state.dropFrom >= 0 && state.board[state.dropFrom] != ChessGame.EMPTY) piece(state, pose, out, l, state.board[state.dropFrom], state.dropTo, state.dropTo, 1, c, y0);
		if (state.promoTo >= 0) {
			int color = state.promoWhite ? 0 : ChessGame.BLACK;
			for (int i = 0; i < 4; i++) {
				int sq = promotionSquare(state.promoTo, i);
				piece(state, pose, out, l, BoardInput.PROMOTION_CHOICES[i] | color, sq, sq, 1, c, y0);
			}
		}

	}

	private static int promotionSquare(int promoTo, int i) {
		return promoTo + ((promoTo >> 3) == 7 ? -8 : 8) * i;
	}

	private static int promotionIndexOf(int promoTo, int sq) {
		return BoardInput.promotionIndex(promoTo, sq);
	}

	private void piece(BoardRenderState state, PoseStack pose, SubmitNodeCollector out, BoardLayout l, int piece, int from, int to, float t, float c, float y0) {
		piece(state, pose, out, l, piece, from, to, t, c, y0, 0);
	}

	/** A piece {@code t} of the way from one square to another, leaning {@code leanDeg} back against that direction. */
	private void piece(BoardRenderState state, PoseStack pose, SubmitNodeCollector out, BoardLayout l, int piece, int from, int to, float t, float c, float y0, float leanDeg) {
		if (piece <= 0 || piece >= 16 || state.pieces[piece].isEmpty()) return;
		float fx = (l.u(from & 7, from >> 3) + 0.5F) * c, fz = (l.v(from & 7, from >> 3) + 0.5F) * c;
		float tx = (l.u(to & 7, to >> 3) + 0.5F) * c, tz = (l.v(to & 7, to >> 3) + 0.5F) * c;
		pieceAt(state, pose, out, l, piece, fx + (tx - fx) * t, y0, fz + (tz - fz) * t, c, leanDeg, tx - fx, tz - fz);
	}

	/** A piece standing at (x, y, z) relative to the anchor, leaning {@code leanDeg} back against direction (dx, dz). */
	private void pieceAt(BoardRenderState state, PoseStack pose, SubmitNodeCollector out, BoardLayout l, int piece, float x, float y, float z, float c,
			float leanDeg, float dx, float dz) {
		if (piece <= 0 || piece >= 16 || state.pieces[piece].isEmpty()) return;
		pose.pushPose();
		pose.translate(x, y, z);
		float len = (float) Math.sqrt(dx * dx + dz * dz);
		if (leanDeg != 0 && len > 1.0E-4F) {
			// tip about the base, around the horizontal axis across the motion: the top trails behind
			pose.rotate(new org.joml.Quaternionf().rotateAxis((float) Math.toRadians(leanDeg), -dz / len, 0, dx / len));
		}
		pose.translate(0, 0.5F * c, 0);
		pose.scale(c, c, c);
		pose.rotateDegrees(Axis.YP, facing(l.white(), ChessGame.isWhite(piece == 7 ? ChessGame.KING : piece)));
		state.pieces[piece].submit(pose, out, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}

	/** Models face north (-z) = forward; white looks towards black. */
	private static float facing(BoardLayout.WhiteSide side, boolean white) {
		return dev.tggamesyt.checkmate.board.PieceShapes.facing(side, white);
	}

	private void submitCoordinates(BoardRenderState state, PoseStack pose, SubmitNodeCollector out, BoardLayout l, float c, float y) {
		// directions in board space: F = towards higher files, D = towards white (lower ranks)
		float fx = l.u(1, 0) - l.u(0, 0), fz = l.v(1, 0) - l.v(0, 0);
		float dx = l.u(0, 0) - l.u(0, 1), dz = l.v(0, 0) - l.v(0, 1);
		float s = c * 0.17F / 7.0F; // glyph cap height ~17% of a square
		float pad = c * 0.06F;
		for (int i = 0; i < 8; i++) {
			// rank number in the top-left corner of the a-file square
			int sq = ChessGame.sq(0, i);
			text(pose, out, l, sq, c, y, fx, fz, dx, dz, s, -c / 2 + pad, -c / 2 + pad, Integer.toString(i + 1), false);
			// file letter in the bottom-right corner of the first-rank square
			int fsq = ChessGame.sq(i, 0);
			text(pose, out, l, fsq, c, y, fx, fz, dx, dz, s, c / 2 - pad, c / 2 - pad, String.valueOf((char) ('a' + i)), true);
		}
	}

	private void text(PoseStack pose, SubmitNodeCollector out, BoardLayout l, int sq, float c, float y,
			float fx, float fz, float dx, float dz, float s, float along, float down, String str, boolean alignBottomRight) {
		FormattedCharSequence seq = Component.literal(str).withStyle(Style.EMPTY.withBold(true)).getVisualOrderText();
		float w = font.width(seq) - 1; // bold adds one pixel of advance
		float cx = (l.u(sq & 7, sq >> 3) + 0.5F) * c, cz = (l.v(sq & 7, sq >> 3) + 0.5F) * c;
		float startAlong = alignBottomRight ? along - w * s : along;
		float startDown = alignBottomRight ? down - 7 * s : down;
		float px = cx + fx * startAlong + dx * startDown, pz = cz + fz * startAlong + dz * startDown;
		int color = BoardLayout.darkSquare(sq) ? LIGHT : DARK;
		pose.pushPose();
		// columns: text x -> F, text y (down) -> D, text z (front) -> up
		Matrix4f m = new Matrix4f(
				fx * s, 0, fz * s, 0,
				dx * s, 0, dz * s, 0,
				0, s, 0, 0,
				px, y, pz, 1);
		pose.mulPose(m);
		out.submitText(pose, 0, 0, seq, false, Font.DisplayMode.NORMAL, LightCoordsUtil.FULL_BRIGHT, color, 0, 0);
		pose.popPose();
	}

	/**
	 * chess.com's light streak behind a sliding piece: a white band on the board from the piece back to its position
	 * {@link #STREAK_LAG_MS} earlier, fading towards the tail and towards both edges.
	 */
	private static void streak(PoseStack pose, SubmitNodeCollector out, BoardLayout l, int from, int to, float tail, float head, float c, float y0) {
		if (head - tail < 0.005F) return;
		float fx = (l.u(from & 7, from >> 3) + 0.5F) * c, fz = (l.v(from & 7, from >> 3) + 0.5F) * c;
		float tx = (l.u(to & 7, to >> 3) + 0.5F) * c, tz = (l.v(to & 7, to >> 3) + 0.5F) * c;
		float dx = tx - fx, dz = tz - fz;
		streak(pose, out, fx + dx * tail, fz + dz * tail, fx + dx * head, fz + dz * head, c, y0);
	}

	/** A possessing player, drawn as their piece at the entity's position (pose already there). */
	public static void submitPossessed(PossessedPiece.Data d, PoseStack pose, SubmitNodeCollector out) {
		float c = d.cell;
		if (d.streak) streak(pose, out, d.tailX, d.tailZ, 0, 0, c, d.streakY - Y_ARROW + 0.0035F);
		pose.pushPose();
		float len = (float) Math.sqrt(d.dirX * d.dirX + d.dirZ * d.dirZ);
		if (d.lean != 0 && len > 1.0E-4F) {
			pose.rotate(new org.joml.Quaternionf().rotateAxis((float) Math.toRadians(d.lean), -d.dirZ / len, 0, d.dirX / len));
		}
		pose.translate(0, 0.5F * c, 0);
		pose.scale(c, c, c);
		pose.rotateDegrees(Axis.YP, d.yaw);
		d.item.submit(pose, out, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}

	/** The light streak from (ex, ez) (tail, clear) to (hx, hz) (head, brightest), relative to the anchor. */
	private static void streak(PoseStack pose, SubmitNodeCollector out, float ex, float ez, float hx, float hz, float c, float y0) {
		float dx = hx - ex, dz = hz - ez, len = (float) Math.sqrt(dx * dx + dz * dz);
		if (len < 0.02F * c) return;
		float half = STREAK_WIDTH * c / 2, nx = -dz / len * half, nz = dx / len * half;
		int a = Math.round(STREAK_ALPHA * 255);
		int headCol = a << 24 | 0xFFFFFF, clear = 0x00FFFFFF;
		float y = y0 + Y_ARROW - 0.0005F;
		out.submitCustomGeometry(pose, OverlayRenderTypes.ON_BOARD, (p, b) -> {
			// two halves: centre line (opaque at the head) to each edge (clear); colours interpolate smoothly
			for (int side = -1; side <= 1; side += 2) {
				float ox = nx * side, oz = nz * side;
				b.addVertex(p, hx, y, hz).setColor(headCol);
				b.addVertex(p, hx + ox, y, hz + oz).setColor(clear);
				b.addVertex(p, ex + ox, y, ez + oz).setColor(clear);
				b.addVertex(p, hx, y, hz).setColor(headCol);
				b.addVertex(p, ex + ox, y, ez + oz).setColor(clear);
				b.addVertex(p, ex, y, ez).setColor(clear);
			}
		});
	}

	// ------------------------------------------------------------------ geometry (triangles)

	private static void tri(VertexConsumer b, PoseStack.Pose p, float x1, float z1, float x2, float z2, float x3, float z3, float y, int color) {
		b.addVertex(p, x1, y, z1).setColor(color);
		b.addVertex(p, x2, y, z2).setColor(color);
		b.addVertex(p, x3, y, z3).setColor(color);
	}

	private static void quad(VertexConsumer b, PoseStack.Pose p, float x0, float y, float z0, float x1, float z1, int color) {
		tri(b, p, x0, z0, x1, z0, x1, z1, y, color);
		tri(b, p, x0, z0, x1, z1, x0, z1, y, color);
	}

	private static void disc(VertexConsumer b, PoseStack.Pose p, float cx, float y, float cz, float inner, float outer, int color) {
		int n = 48;
		for (int i = 0; i < n; i++) {
			double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
			float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
			if (inner <= 0) tri(b, p, cx, cz, cx + c0 * outer, cz + s0 * outer, cx + c1 * outer, cz + s1 * outer, y, color);
			else {
				tri(b, p, cx + c0 * inner, cz + s0 * inner, cx + c0 * outer, cz + s0 * outer, cx + c1 * outer, cz + s1 * outer, y, color);
				tri(b, p, cx + c0 * inner, cz + s0 * inner, cx + c1 * outer, cz + s1 * outer, cx + c1 * inner, cz + s1 * inner, y, color);
			}
		}
	}
}
