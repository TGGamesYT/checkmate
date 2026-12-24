package dev.tggamesyt.checkmate.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.tggamesyt.checkmate.Checkmate;
import dev.tggamesyt.checkmate.board.ChessBoardBlockEntity;
import dev.tggamesyt.checkmate.chess.ChessGame;
import dev.tggamesyt.checkmate.screen.ChessScreenBlock;
import dev.tggamesyt.checkmate.screen.ChessScreenBlockEntity;
import dev.tggamesyt.checkmate.screen.ScreenLink;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import dev.tggamesyt.checkmate.net.Payloads;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;

/**
 * chess.com's player bar and clocks on a screen (group). All layout is in chess.com's CSS pixels ("u"),
 * scaled to fit the screen: a bar is 48 px tall with a 40 px avatar, a 14 px bold name, 14 px captured pieces
 * and a 130 x 40 px clock.
 */
public class ScreenRenderer implements BlockEntityRenderer<ChessScreenBlockEntity, ScreenRenderState> {
	// chess.com dark theme
	public static final int PAGE_BG = 0xFF312E2B;
	public static final int AVATAR_BG = 0xFF494643;
	public static final int NAME = 0xFFFFFFFF;
	public static final int MUTED = 0xFF989795;
	public static final int CLOCK_WHITE_BG = 0xFFFFFFFF, CLOCK_WHITE_FG = 0xFF312E2B;
	public static final int CLOCK_WHITE_IDLE_BG = 0xFF989795, CLOCK_WHITE_IDLE_FG = 0xFF5C5A57;
	public static final int CLOCK_BLACK_BG = 0xFF262421, CLOCK_BLACK_FG = 0xFFFFFFFF;
	public static final int CLOCK_BLACK_IDLE_BG = 0xFF2B2926, CLOCK_BLACK_IDLE_FG = 0xFF82817F;
	public static final int CLOCK_LOW_BG = 0xFFB23330, CLOCK_LOW_FG = 0xFFFFFFFF;
	public static final int BUTTON_BG = 0xFF3C3A37, BUTTON_FG = 0xFFC3C2C1, BUTTON_DIM_FG = 0xFF6F6D6A;
	public static final int GREEN = 0xFF81B64C, GREEN_DARK = 0xFF45753C, CARD_BG = 0xFF262421;
	/** chess.com shows tenths and turns the running clock red below 20 seconds. */
	public static final long LOW_TIME_MS = 20_000;

	/** Display surface, just in front of the panel's face. */
	private static final float FRONT_PANEL = -0.5F + ChessScreenBlock.DEPTH / 16.0F + 0.002F;
	/** A full block's side, or the back of a panel (which sits against the block edge). */
	private static final float FRONT_EDGE = 0.5F + 0.002F;
	private static final int[] VALUE = {0, 1, 3, 3, 5, 9, 0};
	/** chess.com's order of captured pieces. */
	private static final int[] CAPTURE_ORDER = {ChessGame.PAWN, ChessGame.KNIGHT, ChessGame.BISHOP, ChessGame.ROOK, ChessGame.QUEEN};

	/** A clickable area of a display, in display units (blocks, y down from the top). */
	public record Button(float x0, float y0, float x1, float y1, BlockPos board, boolean white, Payloads.ScreenAction.Action action) {}
	/** A display's buttons as last drawn, by its bottom-left block and side, with its height (to turn hits into display units). */
	public record FaceButtons(int height, List<Button> buttons) {}
	public static final Map<FaceKey, FaceButtons> BUTTONS = new HashMap<>();
	public record FaceKey(BlockPos origin, Direction dir) {}
	/** Boards with a middle (clocks) screen, and the game time it was last seen. */
	private static final Map<BlockPos, Long> MIDDLE_SEEN = new HashMap<>();

	private final ItemModelResolver itemModels;
	private final EntityRenderDispatcher entities;
	private final Font font;

	public ScreenRenderer(BlockEntityRendererProvider.Context context) {
		this.itemModels = context.itemModelResolver();
		this.entities = context.entityRenderer();
		this.font = context.font();
	}

	@Override
	public ScreenRenderState createRenderState() {
		return new ScreenRenderState();
	}

	@Override
	public boolean shouldRenderOffScreen() {
		return true; // a merged group is drawn from one block
	}

	@Override
	public int getViewDistance() {
		return 64;
	}

	// ------------------------------------------------------------------ extract

	@Override
	public void extractRenderState(ChessScreenBlockEntity be, ScreenRenderState state, float partialTicks, Vec3 camera,
			ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
		BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, camera, breakProgress);
		Level level = be.getLevel();
		BlockState bs = be.getBlockState();
		state.faces.clear();
		if (level == null || !bs.is(Checkmate.CHESS_SCREEN)) return;
		BlockPos pos = be.getBlockPos();
		ChessBoardBlockEntity board = null;
		// every side that shows a display; a merged display is drawn by its bottom-left block (as its reader sees it)
		for (Direction dir : Direction.Plane.HORIZONTAL) {
			if (!shows(level, pos, bs, dir)) continue;
			Direction right = dir.getCounterClockWise();
			if (sameSurface(level, bs, pos.relative(right.getOpposite()), dir) || sameSurface(level, bs, pos.below(), dir)) continue;
			int w = 1, h = 1;
			while (w < 32 && sameSurface(level, bs, pos.relative(right, w), dir)) w++;
			while (h < 16 && sameSurface(level, bs, pos.above(h), dir)) h++;
			boolean panelFront = !bs.getValue(ChessScreenBlock.FULL) && bs.getValue(ChessScreenBlock.FACING) == dir;
			float front = panelFront ? FRONT_PANEL : FRONT_EDGE;
			// the link is worked out from the middle of the display
			ScreenLink link = ScreenLink.find(level, pos.relative(right, w / 2), dir);
			state.faces.add(new ScreenRenderState.Face(dir, w, h, front, link == null ? null : link.role(), link != null && link.whiteOnRight()));
			if (link != null && board == null) board = link.board();
			if (link != null && link.role() == ScreenLink.Role.CLOCKS) MIDDLE_SEEN.put(link.board().getBlockPos(), level.getGameTime());
		}
		if (board == null) return;
		ChessGame g = board.game();
		double now = level.getGameTime() + partialTicks;
		state.timed = board.timed();
		state.running = board.clockRunning();
		state.whiteToMove = g.whiteToMove;
		state.gameOver = g.status != ChessGame.Status.ONGOING;
		state.whiteMs = board.timeLeft(true, now);
		state.blackMs = board.timeLeft(false, now);
		state.baseMs = ChessBoardBlockEntity.TIME_CONTROLS[board.timeControl()][0] * 1000L;
		state.timeControl = board.timeControlLabel();
		state.result = result(g);
		state.status = g.status;
		state.drawOffer = board.drawOffer();
		state.anchor = board.getBlockPos();
		state.hasMiddle = MIDDLE_SEEN.getOrDefault(board.getBlockPos(), Long.MIN_VALUE / 2) >= level.getGameTime() - 40;

		Minecraft mc = Minecraft.getInstance();
		for (int side = 0; side < 2; side++) {
			boolean white = side == 0;
			UUID id = board.player(white);
			state.seated[side] = id != null;
			state.names[side] = id != null ? board.playerName(white) : Component.translatable(white ? "checkmate.side.white" : "checkmate.side.black").getString();
			state.avatars[side] = null;
			Player p = id == null || mc.level == null ? null : mc.level.getPlayerByUUID(id);
			if (p != null) state.avatars[side] = avatar(p, partialTicks);
		}
		material(g, state);
		for (int code = 1; code < 15; code++) {
			if (Checkmate.PIECES[code] == null) continue;
			itemModels.updateForTopItem(state.pieces[code], new ItemStack(Checkmate.PIECES[code]), ItemDisplayContext.NONE, level, null, 0);
		}
	}

	/** Whether a screen shows a display on side {@code dir}: a full block on every side not covered by another full screen, a panel front and back. */
	public static boolean shows(Level level, BlockPos pos, BlockState s, Direction dir) {
		if (!s.is(Checkmate.CHESS_SCREEN)) return false;
		if (s.getValue(ChessScreenBlock.FULL)) {
			BlockState n = level.getBlockState(pos.relative(dir));
			return !(n.is(Checkmate.CHESS_SCREEN) && n.getValue(ChessScreenBlock.FULL));
		}
		return s.getValue(ChessScreenBlock.FACING).getAxis() == dir.getAxis();
	}

	/** Whether the screen at {@code pos} continues the same display surface on side {@code dir}. */
	public static boolean sameSurface(Level level, BlockState origin, BlockPos pos, Direction dir) {
		BlockState s = level.getBlockState(pos);
		if (!shows(level, pos, s, dir) || s.getValue(ChessScreenBlock.FULL) != origin.getValue(ChessScreenBlock.FULL)) return false;
		return origin.getValue(ChessScreenBlock.FULL) || s.getValue(ChessScreenBlock.FACING) == origin.getValue(ChessScreenBlock.FACING);
	}

	/** The player like in the inventory: standing straight, looking out of the screen, full bright. */
	private EntityRenderState avatar(Player player, float partialTicks) {
		EntityRenderState s = entities.extractEntity(player, partialTicks);
		s.lightCoords = LightCoordsUtil.FULL_BRIGHT;
		s.nameTag = null;
		s.scoreText = null;
		s.shadowPieces.clear();
		s.shadowRadius = 0;
		s.displayFireAnimation = false;
		s.outlineColor = 0;
		s.leashStates = null;
		if (s instanceof LivingEntityRenderState l) {
			l.bodyRot = 0;
			l.yRot = 0;
			l.xRot = 0;
			l.walkAnimationSpeed = 0;
			l.walkAnimationPos = 0;
			l.deathTime = 0;
			l.hasRedOverlay = false;
			l.isUpsideDown = false;
		}
		if (s instanceof HumanoidRenderState h) {
			h.isCrouching = false;
			h.isFallFlying = false;
			h.isVisuallySwimming = false;
			h.swimAmount = 0;
			h.isPassenger = false;
		}
		return s;
	}

	/** What each side has taken and who is ahead, from the material still on the board. */
	private static void material(ChessGame g, ScreenRenderState state) {
		int[][] count = new int[2][7];
		for (int p : g.board) if (p != ChessGame.EMPTY) count[ChessGame.isWhite(p) ? 0 : 1][ChessGame.type(p)]++;
		int[] start = {0, 8, 2, 2, 2, 1, 1};
		int[] score = new int[2];
		for (int side = 0; side < 2; side++) {
			for (int t = 1; t <= 5; t++) score[side] += count[side][t] * VALUE[t];
			// promoted pieces: extra queens etc. came from pawns, which then count as not captured
			int extra = 0;
			for (int t = 2; t <= 5; t++) extra += Math.max(0, count[side][t] - start[t]);
			count[side][1] += extra;
		}
		for (int side = 0; side < 2; side++) {
			int other = 1 - side;
			List<Integer> taken = new ArrayList<>();
			for (int t : CAPTURE_ORDER) {
				int n = Math.max(0, start[t] - count[other][t]);
				for (int i = 0; i < n; i++) taken.add(t | (other == 1 ? ChessGame.BLACK : 0));
			}
			state.captured[side] = taken.stream().mapToInt(Integer::intValue).toArray();
			state.lead[side] = Math.max(0, score[side] - score[other]);
		}
	}

	private static String result(ChessGame g) {
		return switch (g.status) {
			case ONGOING -> "";
			case CHECKMATE, TIMEOUT -> g.whiteToMove ? "0-1" : "1-0";
			case WHITE_RESIGNED -> "0-1";
			case BLACK_RESIGNED -> "1-0";
			default -> "½-½";
		};
	}

	// ------------------------------------------------------------------ submit

	@Override
	public void submit(ScreenRenderState state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		for (ScreenRenderState.Face face : state.faces) {
			state.whiteOnRight = face.whiteOnRight();
			submitFace(state, face, pose, out, camera);
		}
	}

	private void submitFace(ScreenRenderState state, ScreenRenderState.Face face, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		float w = face.width(), h = face.height();
		pose.pushPose();
		// local frame: +x to the reader's right, +y up, +z out of the display
		pose.translate(0.5F, 0.5F, 0.5F);
		pose.rotateDegrees(Axis.YP, -face.dir().toYRot());
		// display frame: origin top-left of the merged display, units of blocks, y down
		pose.translate(-0.5F, h - 0.5F, face.front());
		pose.scale(1, -1, 1);

		Draw d = new Draw(pose, out);
		d.rect(0, 0, w, h, PAGE_BG, 0);
		ScreenLink.Role role = face.role();
		// game over: chess.com's result card, on the middle screen if there is one, else on both bars
		boolean card = role != null && state.gameOver && state.anchor != null && (role == ScreenLink.Role.CLOCKS || !state.hasMiddle);
		if (card) {
			gameOver(d, state, w, h);
		} else if (role == null) {
			float u = Math.min(h / 48F, w / 140F);
			d.textCentered(w / 2, h / 2 - 5 * u, Component.translatable("checkmate.screen.no_board").getString(), 12 * u, MUTED, false);
		} else if (role == ScreenLink.Role.CLOCKS) {
			clocks(d, state, w, h);
		} else {
			bar(d, state, role == ScreenLink.Role.WHITE ? 0 : 1, w, h, camera);
		}
		pose.popPose();
		BUTTONS.put(new FaceKey(state.blockPos, face.dir()), new FaceButtons(face.height(), d.buttons));
	}

	/** "White Won / by checkmate", the score and a green New Game button, like chess.com's game-over card. */
	private void gameOver(Draw d, ScreenRenderState state, float w, float h) {
		String title, reason;
		switch (state.status) {
			case CHECKMATE, TIMEOUT -> title = state.whiteToMove ? "Black Won" : "White Won";
			case WHITE_RESIGNED -> title = "Black Won";
			case BLACK_RESIGNED -> title = "White Won";
			default -> title = "Draw";
		}
		reason = switch (state.status) {
			case CHECKMATE -> "by checkmate";
			case TIMEOUT -> "on time";
			case WHITE_RESIGNED, BLACK_RESIGNED -> "by resignation";
			case STALEMATE -> "by stalemate";
			case DRAW_FIFTY -> "by 50-move rule";
			case DRAW_REPETITION -> "by repetition";
			case DRAW_MATERIAL -> "by insufficient material";
			case DRAW_TIMEOUT -> "timeout vs insufficient material";
			case DRAW_AGREED -> "by agreement";
			default -> "";
		};
		if (w / h >= 2.5F) {
			float u = Math.min(h / 56F, w / 320F);
			float x = (w - 300 * u) / 2, y = (h - 48 * u) / 2;
			d.rect(x, y, x + 300 * u, y + 48 * u, CARD_BG, 1);
			d.text(x + 12 * u, y + 8 * u, title + "  " + state.result, 15 * u, NAME, true);
			d.text(x + 12 * u, y + 30 * u, reason, 11 * u, MUTED, false);
			d.button(x + 300 * u - 112 * u, y + 8 * u, x + 300 * u - 10 * u, y + 40 * u, GREEN, "New Game", NAME, 13 * u,
					state.anchor, true, Payloads.ScreenAction.Action.NEW_GAME);
		} else {
			float u = Math.min(h / 110F, w / 200F);
			float x = (w - 180 * u) / 2, y = (h - 100 * u) / 2;
			d.rect(x, y, x + 180 * u, y + 100 * u, CARD_BG, 1);
			d.textCentered(w / 2, y + 10 * u, title, 20 * u, NAME, true);
			d.textCentered(w / 2, y + 34 * u, reason, 11 * u, MUTED, false);
			d.textCentered(w / 2, y + 48 * u, state.result, 11 * u, MUTED, true);
			d.button(x + 20 * u, y + 64 * u, x + 160 * u, y + 92 * u, GREEN, "New Game", NAME, 13 * u,
					state.anchor, true, Payloads.ScreenAction.Action.NEW_GAME);
		}
	}

	/**
	 * Draw and resign buttons for one side (a column of two), or Accept / Decline while the other side offers a draw.
	 */
	private void sideButtons(Draw d, ScreenRenderState state, int side, float x, float y, float bw, float bh, float gap, float u) {
		if (state.gameOver || state.anchor == null) return;
		boolean white = side == 0;
		int mine = white ? 1 : 2, theirs = white ? 2 : 1;
		float fs = Math.min(bh * 0.6F, 13 * u);
		if (state.drawOffer == theirs) {
			d.button(x, y, x + bw, y + bh, GREEN, "\u2714", NAME, fs, state.anchor, white, Payloads.ScreenAction.Action.ACCEPT_DRAW);
			d.button(x, y + bh + gap, x + bw, y + 2 * bh + gap, BUTTON_BG, "\u2716", BUTTON_FG, fs, state.anchor, white, Payloads.ScreenAction.Action.DECLINE_DRAW);
		} else {
			d.button(x, y, x + bw, y + bh, BUTTON_BG, "\u00BD", state.drawOffer == mine ? BUTTON_DIM_FG : BUTTON_FG, fs, state.anchor, white,
					Payloads.ScreenAction.Action.OFFER_DRAW);
			d.button(x, y + bh + gap, x + bw, y + 2 * bh + gap, BUTTON_BG, "", BUTTON_FG, fs, state.anchor, white, Payloads.ScreenAction.Action.RESIGN);
			d.flag(x + bw / 2, y + bh + gap + bh / 2, bh * 0.55F, BUTTON_FG);
		}
	}

	/**
	 * Beside the board: both clocks with the time control above. Wide screens put each clock on the side its player sits;
	 * narrow ones stack them, black above white as on chess.com's default board.
	 */
	private void clocks(Draw d, ScreenRenderState state, float w, float h) {
		String label = state.result.isEmpty() ? state.timeControl : state.result;
		if (w / h >= 2.2F) {
			float u = Math.min(h / 64F, w / 290F);
			float cw = 130 * u, ch = 40 * u, gap = 10 * u;
			float top = (h - 16 * u - ch) / 2 + 16 * u;
			d.textCentered(w / 2, top - 15 * u, label, 12 * u, MUTED, true);
			if (!state.timed) return;
			clock(d, state, !state.whiteOnRight, w / 2 - gap / 2 - cw, top, cw, ch, u);
			clock(d, state, state.whiteOnRight, w / 2 + gap / 2, top, cw, ch, u);
		} else {
			float u = Math.min(h / 112F, w / 140F);
			float cw = 130 * u, ch = 40 * u, x = (w - cw) / 2;
			float top = (h - 106 * u) / 2 + 16 * u;
			d.textCentered(w / 2, top - 15 * u, label, 12 * u, MUTED, true);
			if (!state.timed) return;
			clock(d, state, false, x, top, cw, ch, u);
			clock(d, state, true, x, top + ch + 10 * u, cw, ch, u);
		}
	}

	/** One side's bar: avatar, name, captured pieces, clock. */
	private void bar(Draw d, ScreenRenderState state, int side, float w, float h, CameraRenderState camera) {
		boolean white = side == 0;
		boolean wide = w / h >= 2.5F;
		float u;
		float ax, ay, nx, ny, cx, cy, cw, ch;
		float bx, by, bw, bh;
		if (wide) {
			u = Math.min(h / 48F, w / 300F);
			float y = (h - 48 * u) / 2;
			ax = 4 * u; ay = y + 4 * u;
			nx = ax + 48 * u; ny = y + 6 * u;
			// chess.com's clock is 130 px; short bars shrink it so the name still fits
			cw = Math.min(130 * u, Math.max(100 * u, w - 230 * u)); ch = 40 * u;
			cx = w - 4 * u - cw; cy = y + 4 * u;
			// draw / resign: a column of two buttons left of the clock
			bw = 32 * u; bh = 19 * u;
			bx = cx - 6 * u - bw; by = y + 4 * u;
		} else {
			// stacked (narrow screens): avatar + name on top, the clock below
			u = Math.min(h / 96F, w / 150F);
			float x = (w - 140 * u) / 2, y = (h - 96 * u) / 2;
			ax = x; ay = y + 4 * u;
			nx = ax + 48 * u; ny = y + 6 * u;
			cw = 102 * u; ch = 40 * u;
			cx = x; cy = y + 52 * u;
			bw = 34 * u; bh = 19 * u;
			bx = x + 140 * u - bw; by = cy;
		}
		// avatar: the player in 3D when loaded, else chess.com's grey placeholder with a pawn
		float as = 40 * u;
		d.rect(ax, ay, ax + as, ay + as, AVATAR_BG, 1);
		EntityRenderState avatar = state.avatars[side];
		if (avatar != null) d.entity(avatar, ax + as / 2, ay + as - 1.5F * u, as * 0.92F, camera);
		else d.piece(state.pieces[ChessGame.PAWN | (white ? 0 : ChessGame.BLACK)], ax + as / 2, ay + as / 2, as * 0.7F);

		// name (bold, white) and the pieces this side has taken
		String name = state.names[side];
		float nameSize = 14 * u;
		boolean buttons = !state.gameOver;
		float maxName = (wide ? (buttons ? bx : cx) - 8 * u : w - 4 * u) - nx;
		// long names get smaller instead of cut off
		float nameWidth = font.width(bold(name)) * (nameSize / 9F);
		if (nameWidth > maxName && nameWidth > 0) {
			float shrunk = nameSize * maxName / nameWidth;
			ny += (nameSize - shrunk) / 2;
			nameSize = shrunk;
		}
		d.text(nx, ny, name, nameSize, state.seated[side] ? NAME : MUTED, true);
		float px = nx, py = ny + 22 * u, ps = 14 * u;
		if (buttons) sideButtons(d, state, side, bx, by, bw, bh, 2 * u, u);
		boolean offered = state.drawOffer == (white ? 2 : 1);
		if (offered) {
			// the opponent offers a draw: chess.com's prompt, in place of the captured pieces
			d.text(nx, py - 5 * u, "Draw offered", 11 * u, GREEN, true);
			if (state.timed) clock(d, state, white, cx, cy, cw, ch, u);
			return;
		}
		int[] taken = state.captured[side];
		int prev = -1;
		for (int code : taken) {
			if (prev != -1) px += ChessGame.type(code) == ChessGame.type(prev) ? ps * 0.45F : ps * 0.85F;
			if (px + ps > (wide ? (buttons ? bx : cx) - 4 * u : w)) break;
			d.piece(state.pieces[code], px + ps / 2, py, ps);
			prev = code;
		}
		if (state.lead[side] > 0) d.text(px + (taken.length > 0 ? ps * 1.2F : 0), py - 5 * u, "+" + state.lead[side], 11 * u, MUTED, false);

		if (state.timed) clock(d, state, white, cx, cy, cw, ch, u);
	}

	/** chess.com's clock: light box for white, dark for black; dimmed while waiting; red when low and running. */
	private void clock(Draw d, ScreenRenderState state, boolean white, float x, float y, float w, float h, float u) {
		long ms = white ? state.whiteMs : state.blackMs;
		boolean active = state.running && state.whiteToMove == white;
		boolean low = active && ms < LOW_TIME_MS;
		int bg, fg;
		if (low) { bg = CLOCK_LOW_BG; fg = CLOCK_LOW_FG; }
		else if (white) { bg = active ? CLOCK_WHITE_BG : CLOCK_WHITE_IDLE_BG; fg = active ? CLOCK_WHITE_FG : CLOCK_WHITE_IDLE_FG; }
		else { bg = active ? CLOCK_BLACK_BG : CLOCK_BLACK_IDLE_BG; fg = active ? CLOCK_BLACK_FG : CLOCK_BLACK_IDLE_FG; }
		d.rect(x, y, x + w, y + h, bg, 2);
		String time = format(ms);
		float size = 24 * u;
		d.textRight(x + w - 10 * u, y + (h - size) / 2 + 2 * u, time, size, fg);
		if (active) d.clockIcon(x + 15 * u, y + h / 2, 7 * u, fg);
	}

	/** h:mm:ss, m:ss, and m:ss.t under 20 seconds, as on chess.com. */
	public static String format(long ms) {
		if (ms < LOW_TIME_MS) {
			long tenths = ms / 100;
			return String.format("%d:%02d.%d", tenths / 600, tenths / 10 % 60, tenths % 10);
		}
		long s = (ms + 999) / 1000;
		if (s >= 3600) return String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
		return String.format("%d:%02d", s / 60, s % 60);
	}

	private static FormattedCharSequence bold(String s) {
		return Component.literal(s).withStyle(Style.EMPTY.withBold(true)).getVisualOrderText();
	}

	// ------------------------------------------------------------------ drawing in the display frame (y down, blocks)

	private final class Draw {
		private final PoseStack pose;
		private final SubmitNodeCollector out;
		final List<Button> buttons = new ArrayList<>();

		/** A rounded-looking chess.com button with a centred label, clickable for {@code action}. */
		void button(float x0, float y0, float x1, float y1, int bg, String label, int fg, float size, BlockPos board, boolean white,
				Payloads.ScreenAction.Action action) {
			float r = Math.min(x1 - x0, y1 - y0) * 0.12F;
			rect(x0 + r, y0, x1 - r, y1, bg, 1);
			rect(x0, y0 + r, x1, y1 - r, bg, 1);
			if (!label.isEmpty()) textCentered((x0 + x1) / 2, (y0 + y1) / 2 - size * 7 / 18, label, size, fg, true);
			buttons.add(new Button(x0, y0, x1, y1, board, white, action));
		}

		/** chess.com's resign flag: a pole and a pennant. */
		void flag(float cx, float cy, float size, int color) {
			float pole = size * 0.12F, top = cy - size / 2, bottom = cy + size / 2, left = cx - size * 0.35F;
			rect(left, top, left + pole, bottom, color, 2);
			float fx = left + pole;
			out.submitCustomGeometry(pose, OverlayRenderTypes.ON_BOARD, (p, b) -> {
				tri(b, p, fx, top, fx + size * 0.62F, top + size * 0.25F, fx, top + size * 0.5F, 0.0014F, color);
			});
		}

		Draw(PoseStack pose, SubmitNodeCollector out) {
			this.pose = pose;
			this.out = out;
		}

		/** Layer 0 = page, higher layers sit a hair further out of the screen. */
		void rect(float x0, float y0, float x1, float y1, int color, int layer) {
			float z = layer * 0.0007F;
			out.submitCustomGeometry(pose, OverlayRenderTypes.ON_BOARD, (p, b) -> {
				b.addVertex(p, x0, y0, z).setColor(color);
				b.addVertex(p, x1, y0, z).setColor(color);
				b.addVertex(p, x1, y1, z).setColor(color);
				b.addVertex(p, x0, y0, z).setColor(color);
				b.addVertex(p, x1, y1, z).setColor(color);
				b.addVertex(p, x0, y1, z).setColor(color);
			});
		}

		/** A small clock face (ring and two hands) like chess.com's running-clock icon. */
		void clockIcon(float cx, float cy, float r, int color) {
			float z = 0.0021F;
			out.submitCustomGeometry(pose, OverlayRenderTypes.ON_BOARD, (p, b) -> {
				int n = 32;
				float in = r * 0.72F;
				for (int i = 0; i < n; i++) {
					double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
					float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
					tri(b, p, cx + c0 * in, cy + s0 * in, cx + c0 * r, cy + s0 * r, cx + c1 * r, cy + s1 * r, z, color);
					tri(b, p, cx + c0 * in, cy + s0 * in, cx + c1 * r, cy + s1 * r, cx + c1 * in, cy + s1 * in, z, color);
				}
				float t = r * 0.14F;
				// hands: up and to the right
				tri(b, p, cx - t, cy + t, cx + t, cy + t, cx + t, cy - in * 0.8F, z, color);
				tri(b, p, cx - t, cy + t, cx + t, cy - in * 0.8F, cx - t, cy - in * 0.8F, z, color);
				tri(b, p, cx - t, cy - t, cx + in * 0.6F, cy - t, cx + in * 0.6F, cy + t, z, color);
				tri(b, p, cx - t, cy - t, cx + in * 0.6F, cy + t, cx - t, cy + t, z, color);
			});
		}

		private static void tri(VertexConsumer b, PoseStack.Pose p, float x1, float y1, float x2, float y2, float x3, float y3, float z, int color) {
			b.addVertex(p, x1, y1, z).setColor(color);
			b.addVertex(p, x2, y2, z).setColor(color);
			b.addVertex(p, x3, y3, z).setColor(color);
		}

		/** Text with its cap height = {@code size} * 7/9 (a CSS font-size of {@code size}). */
		void text(float x, float y, String s, float size, int color, boolean bold) {
			FormattedCharSequence seq = bold ? bold(s) : Component.literal(s).getVisualOrderText();
			float scale = size / 9F;
			pose.pushPose();
			pose.translate(x, y, 0.0028F);
			pose.scale(scale, scale, scale);
			out.submitText(pose, 0, 0, seq, false, Font.DisplayMode.POLYGON_OFFSET, LightCoordsUtil.FULL_BRIGHT, color, 0, 0);
			pose.popPose();
		}

		void textCentered(float cx, float y, String s, float size, int color, boolean bold) {
			FormattedCharSequence seq = bold ? bold(s) : Component.literal(s).getVisualOrderText();
			text(cx - font.width(seq) * size / 9F / 2, y, s, size, color, bold);
		}

		void textRight(float rx, float y, String s, float size, int color) {
			text(rx - font.width(bold(s)) * size / 9F, y, s, size, color, true);
		}

		/** A piece model standing upright, its front towards the reader, centred on (cx, cy), {@code size} tall. */
		void piece(net.minecraft.client.renderer.item.ItemStackRenderState item, float cx, float cy, float size) {
			if (item.isEmpty()) return;
			pose.pushPose();
			// flattened into a 2D icon, as chess.com draws them, and centred on its own bounds
			net.minecraft.world.phys.AABB b = item.getModelBoundingBox();
			float s = size / (float) Math.max(0.1, Math.max(b.getYsize(), b.getXsize()));
			pose.translate(cx, cy, 0.006F);
			pose.scale(s, -s, s * 0.02F); // back to y up
			pose.rotateDegrees(Axis.YP, 180);
			pose.translate(-b.getCenter().x, -b.getCenter().y, -b.getCenter().z);
			item.submit(pose, out, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}

		/** An entity standing on (cx, feetY), scaled to {@code height}, flattened into a 2D picture like the inventory's. */
		void entity(EntityRenderState e, float cx, float feetY, float height, CameraRenderState camera) {
			float s = height / Math.max(0.5F, e.boundingBoxHeight);
			pose.pushPose();
			pose.translate(cx, feetY, 0.006F);
			pose.scale(s, -s, s * 0.02F); // back to y up, squashed flat against the display
			entities.submit(e, camera, 0, 0, 0, pose, out);
			pose.popPose();
		}
	}
}
