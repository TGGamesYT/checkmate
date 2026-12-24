package dev.tggamesyt.checkmate.board;

import dev.tggamesyt.checkmate.Checkmate;
import dev.tggamesyt.checkmate.chess.ChessGame;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import dev.tggamesyt.checkmate.net.Payloads;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/**
 * Every square has one; only the board's anchor (north-west corner) holds the board layout and the game.
 */
public class ChessBoardBlockEntity extends BlockEntity {
	/** Square each side (white, black) last moved a piece to, -1 if none yet: the Grandmaster's first target. */
	private final int[] lastMovedTo = {-1, -1};
	/** Each side (white, black) has been at least {@link #WINNING} pawns of material ahead at some point this game. */
	private final boolean[] wasWinning = {false, false};
	/** Material lead (pawns) that counts as a winning position. */
	public static final int WINNING = 3;

	public boolean wasWinning(boolean white) {
		return wasWinning[white ? 0 : 1];
	}

	private void noteWinning() {
		if (game.materialBalance(true) >= WINNING) wasWinning[0] = true;
		if (game.materialBalance(false) >= WINNING) wasWinning[1] = true;
	}

	/** Pieces may be placed on the board by hand this game (the other player allowed it). */
	private boolean placingAllowed;
	private @Nullable UUID placingAskedBy;
	/** Loaded anchors on both sides (filter by level): picking, input, and screens finding their board. */
	public static final Map<ChessBoardBlockEntity, Boolean> ANCHORS = Collections.synchronizedMap(new WeakHashMap<>());
	/** Loaded squares with a loose piece on them (not part of an assembled board), both sides. */
	public static final Map<ChessBoardBlockEntity, Boolean> LOOSE = Collections.synchronizedMap(new WeakHashMap<>());
	/** The square a loose piece stands on in {@link #looseLayout()}: the block is that layout's cell (0, 0). */
	public static final int LOOSE_SQUARE = 56;

	/** A piece standing on this square block on its own (no assembled board here), or EMPTY. */
	private int loose = ChessGame.EMPTY;

	public int loosePiece() { return loose; }

	/** This block as the one-block cell of an 8-block board: where and how big a loose piece stands. */
	public BoardLayout looseLayout() {
		BlockState st = getBlockState();
		boolean full = st.hasProperty(ChessSquareBlock.FULL) && st.getValue(ChessSquareBlock.FULL);
		return new BoardLayout(worldPosition, 8, BoardLayout.WhiteSide.SOUTH, full);
	}

	public void setLoose(int piece) {
		loose = piece;
		if (piece == ChessGame.EMPTY) LOOSE.remove(this);
		else LOOSE.put(this, Boolean.TRUE);
		sync();
	}

	/** The assembled board whose area holds {@code pos} (same layer), if any. */
	public static @Nullable ChessBoardBlockEntity boardAt(Level level, BlockPos pos) {
		synchronized (ANCHORS) {
			for (ChessBoardBlockEntity be : ANCHORS.keySet()) {
				BoardLayout l = be.layout;
				if (l != null && be.level == level && !be.isRemoved() && l.anchor().getY() == pos.getY() && l.contains(pos.getX(), pos.getZ())) return be;
			}
		}
		return null;
	}

	/** Assembling: starts from the loose pieces standing on the board's blocks (if any), then they're on the board. */
	void takeLoosePieces(java.util.List<BlockPos> blocks) {
		if (layout == null || !(level instanceof net.minecraft.server.level.ServerLevel sl)) return;
		int n = layout.size();
		int[] board = new int[64];
		boolean any = false;
		for (BlockPos p : blocks) {
			if (!(sl.getBlockEntity(p) instanceof ChessBoardBlockEntity be) || be.loose == ChessGame.EMPTY) continue;
			int bx = p.getX() - layout.anchor().getX(), bz = p.getZ() - layout.anchor().getZ();
			int u = n >= 8 ? bx / (n / 8) : bx * (8 / n), v = n >= 8 ? bz / (n / 8) : bz * (8 / n);
			int sq = layout.squareAt(u, v);
			int piece = be.loose;
			be.setLoose(ChessGame.EMPTY);
			if (board[sq] != ChessGame.EMPTY) {
				Block.popResource(sl, p, new net.minecraft.world.item.ItemStack(Checkmate.PIECES[piece])); // two on one square
				continue;
			}
			board[sq] = piece;
			any = true;
		}
		if (!any) return;
		System.arraycopy(board, 0, game.board, 0, 64);
		game.whiteToMove = true;
		game.edited();
		sync();
	}

	/** The board comes apart: every piece stays where it stood, loose on its block (or drops where there's none). */
	private void scatter() {
		if (layout == null || !(level instanceof net.minecraft.server.level.ServerLevel sl)) return;
		unpossess();
		int n = layout.size();
		for (int sq = 0; sq < 64; sq++) {
			int piece = game.board[sq];
			if (piece == ChessGame.EMPTY) continue;
			int u = layout.u(sq & 7, sq >> 3), v = layout.v(sq & 7, sq >> 3);
			BlockPos p = layout.anchor().offset(n >= 8 ? u * (n / 8) : u / (8 / n), 0, n >= 8 ? v * (n / 8) : v / (8 / n));
			if (sl.getBlockEntity(p) instanceof ChessBoardBlockEntity be && !be.isRemoved() && be.loose == ChessGame.EMPTY
					&& sl.getBlockState(p).is(Checkmate.CHESS_SQUARE)) {
				be.setLoose(piece);
			} else if (Checkmate.PIECES[piece] != null) {
				Block.popResource(sl, p, new net.minecraft.world.item.ItemStack(Checkmate.PIECES[piece]));
			}
		}
		java.util.Arrays.fill(game.board, ChessGame.EMPTY);
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (!(level instanceof net.minecraft.server.level.ServerLevel sl)) return;
		// the anchor broken: its pieces stay on the blocks that are left
		if (layout != null) {
			scatter();
			layout = null;
			ANCHORS.remove(this);
		}
		if (loose != ChessGame.EMPTY && Checkmate.PIECES[loose] != null) Block.popResource(sl, pos, new net.minecraft.world.item.ItemStack(Checkmate.PIECES[loose]));
		loose = ChessGame.EMPTY;
		LOOSE.remove(this);
	}

	/** chess.com's time controls the screens cycle through: {base seconds, increment seconds}; base 0 = no clock. */
	public static final int[][] TIME_CONTROLS = {{60, 0}, {180, 0}, {180, 2}, {300, 0}, {600, 0}, {900, 10}, {1800, 0}, {0, 0}};
	public static final int DEFAULT_TIME_CONTROL = 4;
	/** Server ticks are 50 ms. */
	public static final long MS_PER_TICK = 50;
	/** Modifiers a possessing player gets (transient: never saved with the player). */
	public static final net.minecraft.resources.Identifier POSSESSED_SCALE = Checkmate.id("possessed");
	/**
	 * Attributes scaled with the player so a shrunk (or grown) player moves like a normal one, just smaller: lengths and
	 * speeds by the size factor (jump height = v^2 / 2g stays in proportion, air time unchanged); fall damage by its
	 * inverse, since falls are shorter.
	 */
	@SuppressWarnings("unchecked")
	private static final net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute>[] SCALED = new net.minecraft.core.Holder[] {
			Attributes.SCALE, Attributes.MOVEMENT_SPEED, Attributes.FLYING_SPEED, Attributes.JUMP_STRENGTH, Attributes.GRAVITY,
			Attributes.STEP_HEIGHT, Attributes.SAFE_FALL_DISTANCE, Attributes.BLOCK_INTERACTION_RANGE, Attributes.ENTITY_INTERACTION_RANGE};
	// not CAMERA_DISTANCE: the third-person camera already follows the player's scale

	/** How much a possessed piece scales its player (1 = normal size, also when not possessing). */
	public static double possessScale(net.minecraft.world.entity.LivingEntity e) {
		var inst = e.getAttribute(Attributes.SCALE);
		var mod = inst == null ? null : inst.getModifier(POSSESSED_SCALE);
		return mod == null ? 1.0 : 1.0 + mod.amount();
	}

	/** Draw offer standing: 0 none, 1 white offered, 2 black offered. */
	private int drawOffer = 0;
	/** Set by the client: called on the client after a board's state arrives (animation, sounds). */
	public static Consumer<ChessBoardBlockEntity> clientUpdated = be -> {};

	private @Nullable BoardLayout layout;
	private ChessGame game = new ChessGame();
	{
		whiteMs = blackMs = TIME_CONTROLS[DEFAULT_TIME_CONTROL][0] * 1000L;
	}
	/** Bumped on every reset so clients can tell a fresh game from an old one. */
	private int gameId = 0;

	/** Seats: who plays white / black (null = free, taken by whoever moves that colour first). */
	private @Nullable UUID whitePlayer, blackPlayer;
	private String whiteName = "", blackName = "";

	// clock: stored remaining time, minus the time since clockSince for the side to move
	private int timeControl = DEFAULT_TIME_CONTROL;
	private long whiteMs, blackMs;
	/** Level game time when the running clock last started; meaningful while {@link #clockRunning()}. */
	private long clockSince = 0;

	/**
	 * Possession: a player who shift-clicked a piece of the side to move "is" that piece (rendered as it, walks
	 * around as it) until they move it or let go. Null = nobody.
	 */
	private @Nullable UUID possessor;
	private int possessSquare = -1;
	/** The last move was made by a possessing player (who already stands where the piece lands): no slide. */
	private boolean possessedMove = false;

	// client-side bookkeeping
	private int seenGameId = -1, seenPly = -1;
	public long animStart = 0;
	public boolean animate = false;
	/** {@link #animate} and the piece should slide (not after a possessed move). */
	public boolean sliding = false;
	public boolean freshGame = false;

	public ChessBoardBlockEntity(BlockPos pos, BlockState state) {
		super(Checkmate.CHESS_BOARD_BLOCK_ENTITY, pos, state);
	}

	public @Nullable BoardLayout layout() { return layout; }
	public ChessGame game() { return game; }
	public int gameId() { return gameId; }
	public boolean isAnchor() { return layout != null; }
	public @Nullable UUID player(boolean white) { return white ? whitePlayer : blackPlayer; }
	public String playerName(boolean white) { return white ? whiteName : blackName; }
	public int timeControl() { return timeControl; }
	public @Nullable UUID possessor() { return possessor; }
	public int possessSquare() { return possessor == null ? -1 : possessSquare; }
	public boolean timed() { return TIME_CONTROLS[timeControl][0] > 0; }

	/** chess.com's label for the time control: "10 min", "3 | 2", or "Unlimited". */
	public String timeControlLabel() {
		int[] tc = TIME_CONTROLS[timeControl];
		if (tc[0] == 0) return "Unlimited";
		return tc[1] == 0 ? tc[0] / 60 + " min" : tc[0] / 60 + " | " + tc[1];
	}

	/** Clocks start once both sides made their first move, as on chess.com. */
	public boolean clockRunning() {
		return timed() && layout != null && game.status == ChessGame.Status.ONGOING && game.ply >= 2;
	}

	/** Remaining time of one side at the given level time (fractional ticks for smooth client display). */
	public long timeLeft(boolean white, double gameTime) {
		long stored = white ? whiteMs : blackMs;
		if (clockRunning() && white == game.whiteToMove) stored -= (long) ((gameTime - clockSince) * MS_PER_TICK);
		return Math.max(0, stored);
	}

	/**
	 * {@code player} puts {@code piece} on {@code sq} (from a piece item in their hand). Free when nobody else is seated;
	 * otherwise the other seated player has to allow it first (they get an [Allow] button in chat).
	 * Returns whether the piece went on the board.
	 */
	public boolean place(ServerPlayer player, int sq, int piece) {
		if (layout == null || sq < 0 || sq >= 64 || piece == ChessGame.EMPTY) return false;
		if (game.status != ChessGame.Status.ONGOING) {
			player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("checkmate.place.not_ongoing"));
			return false;
		}
		java.util.List<UUID> others = new java.util.ArrayList<>();
		for (UUID seat : new UUID[] {whitePlayer, blackPlayer}) if (seat != null && !seat.equals(player.getUUID()) && !others.contains(seat)) others.add(seat);
		if (!placingAllowed && !others.isEmpty()) {
			askToPlace(player, others);
			return false;
		}
		if (sq == possessSquare && possessor != null) unpossess();
		game.board[sq] = piece;
		game.edited();
		sync();
		return true;
	}

	private void askToPlace(ServerPlayer asker, java.util.List<UUID> others) {
		if (!(level instanceof net.minecraft.server.level.ServerLevel sl)) return;
		placingAskedBy = asker.getUUID();
		var pos = worldPosition;
		String cmd = "/checkmate allowplacing " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
		var allow = net.minecraft.network.chat.Component.translatable("checkmate.place.allow").withStyle(s -> s
				.withColor(net.minecraft.ChatFormatting.GREEN).withBold(true)
				.withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand(cmd)));
		boolean asked = false;
		for (UUID id : others) {
			ServerPlayer other = sl.getServer().getPlayerList().getPlayer(id);
			if (other == null) continue;
			other.sendSystemMessage(net.minecraft.network.chat.Component.translatable("checkmate.place.request", asker.getDisplayName()).append(" ").append(allow));
			asked = true;
		}
		asker.sendOverlayMessage(net.minecraft.network.chat.Component.translatable(asked ? "checkmate.place.asked" : "checkmate.place.offline"));
	}

	/** {@code player} (a seated player who didn't ask) allows placing pieces for the rest of this game. */
	public void allowPlacing(ServerPlayer player) {
		if (placingAskedBy == null || placingAskedBy.equals(player.getUUID())) return;
		if (!player.getUUID().equals(whitePlayer) && !player.getUUID().equals(blackPlayer)) return;
		placingAllowed = true;
		player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("checkmate.place.allowed"));
		if (level instanceof net.minecraft.server.level.ServerLevel sl) {
			ServerPlayer asker = sl.getServer().getPlayerList().getPlayer(placingAskedBy);
			if (asker != null) asker.sendSystemMessage(net.minecraft.network.chat.Component.translatable("checkmate.place.allowed"));
		}
		placingAskedBy = null;
	}

	/** Turns the board a quarter (white moves to the next side); the pieces turn with it. */
	public void rotate(ServerPlayer player) {
		if (layout == null || !(level instanceof net.minecraft.server.level.ServerLevel sl)) return;
		if (possessor != null) {
			player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("checkmate.rotate.possessed"));
			return;
		}
		layout = new BoardLayout(layout.anchor(), layout.size(), BoardLayout.WhiteSide.byId(layout.white().ordinal() + 1), layout.full());
		sync();
		Boards.refreshAround(sl, worldPosition, true); // recolour the squares for the new side
	}

	public void becomeAnchor(BoardLayout newLayout) {
		if (newLayout.equals(layout)) return;
		ANCHORS.put(this, Boolean.TRUE);
		boolean keepGame = layout != null && layout.size() == newLayout.size();
		layout = newLayout;
		if (!keepGame) newGame();
		else sync();
	}

	public void clearAnchor() {
		if (layout == null) return;
		scatter();
		layout = null;
		ANCHORS.remove(this);
		sync();
	}

	/** A new game: fresh position and clocks, seats free again (the next first movers take them). */
	public void newGame() {
		unpossess();
		placingAllowed = false;
		placingAskedBy = null;
		wasWinning[0] = wasWinning[1] = false;
		drawOffer = 0;
		possessedMove = false;
		game = new ChessGame();
		setSeat(true, null, "");
		setSeat(false, null, "");
		gameId++;
		whiteMs = blackMs = TIME_CONTROLS[timeControl][0] * 1000L;
		sync();
	}

	/** Whether a player may play the side to move: the seat is theirs, or free (they take it). */
	public boolean maySit(UUID player, boolean white) {
		UUID seat = player(white);
		return seat == null || seat.equals(player);
	}

	/** Plays a move for {@code player} (null = no seat check, e.g. commands and tests). */
	public boolean tryMove(@Nullable ServerPlayer player, ChessGame.Move request) {
		if (game.status != ChessGame.Status.ONGOING) return false;
		boolean white = game.whiteToMove;
		if (player != null && !maySit(player.getUUID(), white)) return false;
		ChessGame.Move legal = game.findLegal(request.from(), request.to(), request.promotion() == 0 ? ChessGame.QUEEN : request.promotion());
		if (legal == null) return false;
		if (player != null && player(white) == null) setSeat(white, player.getUUID(), player.getGameProfile().name());
		// what the Grandmaster looks at: who is (and was) winning
		int material = game.materialBalance(white);
		noteWinning();
		long now = level != null ? level.getGameTime() : 0;
		if (clockRunning()) {
			long left = timeLeft(white, now) + TIME_CONTROLS[timeControl][1] * 1000L;
			if (white) whiteMs = left; else blackMs = left;
		}
		game.play(legal);
		noteWinning();
		lastMovedTo[white ? 0 : 1] = legal.to();
		clockSince = now;
		// a standing draw offer lapses when the side it was offered to moves instead of answering
		if (drawOffer != 0 && (drawOffer == 1) != white) drawOffer = 0;
		// a possessed piece stays possessed wherever it goes; taken, it lets its player go
		possessedMove = possessor != null && legal.from() == possessSquare;
		if (possessor != null) {
			int movedTo = -1;
			if (legal.from() == possessSquare) movedTo = legal.to();
			else if (game.lastRookFrom == possessSquare) movedTo = game.lastRookTo; // the possessed rook castles along
			else if (game.lastCaptureSquare == possessSquare) unpossess();
			if (movedTo >= 0) {
				possessSquare = movedTo;
				ServerPlayer p = possessingPlayer();
				if (p != null && layout != null) {
					// "go there": the possessing player lands on the square with the piece (if not already standing on it)
					Vec3 to = squareCenter(movedTo);
					if (p.position().distanceToSqr(to) > layout.cell() * layout.cell() * 0.2) p.teleportTo(to.x, to.y, to.z);
				}
			}
		}
		sync();
		if (level instanceof net.minecraft.server.level.ServerLevel sl) {
			dev.tggamesyt.checkmate.boss.Grandmaster.afterMove(sl, this, player, white, material);
		}
		return true;
	}

	/** Square the last piece {@code white} moved went to (-1 if none this session). */
	public int lastMovedTo(boolean white) { return lastMovedTo[white ? 0 : 1]; }

	/** The Grandmaster lasered the piece on {@code sq}: it's gone. */
	public void vaporize(int sq) {
		if (sq < 0 || sq >= 64 || game.board[sq] == ChessGame.EMPTY) return;
		if (sq == possessSquare && possessor != null) unpossess();
		game.board[sq] = ChessGame.EMPTY;
		sync();
	}

	public boolean tryMove(ChessGame.Move request) {
		return tryMove(null, request);
	}

	private void setSeat(boolean white, @Nullable UUID id, String name) {
		if (white) { whitePlayer = id; whiteName = name; }
		else { blackPlayer = id; blackName = name; }
	}

	/** Centre of a square's top surface in world coordinates. */
	public Vec3 squareCenter(int sq) {
		BoardLayout l = java.util.Objects.requireNonNull(layout);
		double c = l.cell();
		return new Vec3(l.anchor().getX() + (l.u(sq & 7, sq >> 3) + 0.5) * c, l.anchor().getY() + l.surface(),
				l.anchor().getZ() + (l.v(sq & 7, sq >> 3) + 0.5) * c);
	}

	/** Whether {@code player} may take over the piece on {@code sq}: a piece whose colour's seat is theirs or free. */
	public boolean mayPossess(UUID player, int sq) {
		if (layout == null || game.status != ChessGame.Status.ONGOING || sq < 0 || sq >= 64) return false;
		int p = game.board[sq];
		if (p == ChessGame.EMPTY || !maySit(player, ChessGame.isWhite(p))) return false;
		return possessor == null || possessor.equals(player);
	}

	private @Nullable ServerPlayer possessingPlayer() {
		if (possessor == null || !(level instanceof net.minecraft.server.level.ServerLevel sl)) return null;
		return sl.getServer().getPlayerList().getPlayer(possessor);
	}

	/** Scales a possessing player with the board: normal size on an 8x8 (one block per square). */
	private void applyScale(ServerPlayer player) {
		if (layout == null) return;
		// the 8x8 (one block per square) is normal size; other boards scale the player with their squares
		double factor = Math.clamp(layout.cell(), 0.0625, 16.0);
		for (var holder : SCALED) {
			var attr = player.getAttribute(holder);
			if (attr == null) continue;
			attr.removeModifier(POSSESSED_SCALE);
			attr.addTransientModifier(new AttributeModifier(POSSESSED_SCALE, factor - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
		var fall = player.getAttribute(Attributes.FALL_DAMAGE_MULTIPLIER);
		if (fall != null) {
			fall.removeModifier(POSSESSED_SCALE);
			fall.addTransientModifier(new AttributeModifier(POSSESSED_SCALE, 1 / factor - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}

	/** Nobody possesses this board's piece any more; its player gets their own size back. */
	private void unpossess() {
		if (possessor == null) return;
		ServerPlayer p = possessingPlayer();
		possessor = null;
		if (p != null) {
			for (var holder : SCALED) {
				var attr = p.getAttribute(holder);
				if (attr != null) attr.removeModifier(POSSESSED_SCALE);
			}
			var fall = p.getAttribute(Attributes.FALL_DAMAGE_MULTIPLIER);
			if (fall != null) fall.removeModifier(POSSESSED_SCALE);
		}
		sync();
	}

	/** {@code player} becomes the piece on {@code sq} and stands on its square. */
	public boolean possess(ServerPlayer player, int sq) {
		if (!mayPossess(player.getUUID(), sq)) return false;
		release(player); // one piece per player
		possessor = player.getUUID();
		possessSquare = sq;
		applyScale(player);
		Vec3 at = squareCenter(sq);
		player.teleportTo(at.x, at.y, at.z);
		sync();
		return true;
	}

	/** Lets go of whatever piece {@code player} possesses on any board of their level. */
	public static void release(ServerPlayer player) {
		java.util.List<ChessBoardBlockEntity> boards;
		synchronized (ANCHORS) {
			boards = new java.util.ArrayList<>(ANCHORS.keySet());
		}
		for (ChessBoardBlockEntity be : boards) {
			if (be.level == player.level() && player.getUUID().equals(be.possessor)) be.unpossess();
		}
	}

	public int drawOffer() { return drawOffer; }

	/** Screen buttons, for the side whose bar was clicked. Only that side's seated player may use them. */
	public void screenAction(ServerPlayer player, boolean white, Payloads.ScreenAction.Action action) {
		if (action == Payloads.ScreenAction.Action.NEW_GAME) {
			if (game.status != ChessGame.Status.ONGOING && mayReset(player)) newGame();
			return;
		}
		if (game.status != ChessGame.Status.ONGOING || !player.getUUID().equals(player(white))) return;
		int mine = white ? 1 : 2, theirs = white ? 2 : 1;
		switch (action) {
			case RESIGN -> {
				game.status = white ? ChessGame.Status.WHITE_RESIGNED : ChessGame.Status.BLACK_RESIGNED;
				drawOffer = 0;
				unpossess();
			}
			case OFFER_DRAW -> {
				if (drawOffer == theirs) { // they offered already: offering back accepts
					game.status = ChessGame.Status.DRAW_AGREED;
					drawOffer = 0;
					unpossess();
				} else {
					drawOffer = mine;
				}
			}
			case ACCEPT_DRAW -> {
				if (drawOffer != theirs) return;
				game.status = ChessGame.Status.DRAW_AGREED;
				drawOffer = 0;
				unpossess();
			}
			case DECLINE_DRAW -> {
				if (drawOffer != theirs) return;
				drawOffer = 0;
			}
			default -> { return; }
		}
		sync();
	}

	/** Seated players may start a new game; anyone may once the seated players are gone (or nobody sat down). */
	public boolean mayReset(ServerPlayer player) {
		if (player.getUUID().equals(whitePlayer) || player.getUUID().equals(blackPlayer)) return true;
		var players = player.level().getServer().getPlayerList();
		return (whitePlayer == null || players.getPlayer(whitePlayer) == null) && (blackPlayer == null || players.getPlayer(blackPlayer) == null);
	}

	/** Next time control; only between games. */
	public @Nullable Component cycleTimeControl(ServerPlayer player) {
		if (game.status == ChessGame.Status.ONGOING && game.ply > 0) return Component.translatable("checkmate.clock.in_game");
		if (!mayReset(player)) return Component.translatable("checkmate.seat.not_yours");
		timeControl = (timeControl + 1) % TIME_CONTROLS.length;
		newGame();
		return Component.translatable("checkmate.clock.set", timeControlLabel());
	}

	/** Server tick of the anchor: flag the side to move when its time is up. */
	public static void serverTick(Level level, BlockPos pos, BlockState state, ChessBoardBlockEntity be) {
		if (be.possessor != null && !be.possessionValid()) be.unpossess();
		if (!be.clockRunning()) return;
		boolean white = be.game.whiteToMove;
		if (be.timeLeft(white, level.getGameTime()) > 0) return;
		if (white) be.whiteMs = 0; else be.blackMs = 0;
		be.game.status = be.game.hasMatingMaterial(!white) ? ChessGame.Status.TIMEOUT : ChessGame.Status.DRAW_TIMEOUT;
		be.sync();
	}

	/** The possessing player is still around (online, near the board), the game on, and their piece still theirs. */
	private boolean possessionValid() {
		if (layout == null || !(level instanceof net.minecraft.server.level.ServerLevel sl) || possessor == null) return false;
		ServerPlayer p = sl.getServer().getPlayerList().getPlayer(possessor);
		if (p == null || p.level() != level || p.isSpectator() || !p.isAlive()) return false;
		int piece = game.board[possessSquare];
		if (game.status != ChessGame.Status.ONGOING || piece == ChessGame.EMPTY || !maySit(possessor, ChessGame.isWhite(piece))) return false;
		// how far off and up the board still counts grows with the piece (on big boards a jump is many blocks high)
		double cell = layout.cell(), margin = Math.max(3, cell * 2), height = Math.max(4, cell * 4);
		double x0 = layout.anchor().getX() - margin, z0 = layout.anchor().getZ() - margin, x1 = layout.anchor().getX() + layout.size() + margin,
				z1 = layout.anchor().getZ() + layout.size() + margin;
		return p.getX() >= x0 && p.getX() <= x1 && p.getZ() >= z0 && p.getZ() <= z1 && Math.abs(p.getY() - layout.anchor().getY()) < height;
	}

	private void sync() {
		setChanged();
		if (level != null && !level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
	}

	// ------------------------------------------------------------------ save / sync

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		if (loose != ChessGame.EMPTY) output.putInt("loose", loose);
		if (layout == null) return;
		output.putInt("size", layout.size());
		output.putInt("white", layout.white().ordinal());
		output.putBoolean("full", layout.full());
		output.putInt("game_id", gameId);
		output.putString("fen", game.toFen());
		output.putBoolean("white_was_winning", wasWinning[0]);
		output.putBoolean("black_was_winning", wasWinning[1]);
		output.putString("status", game.status.name());
		output.putString("history", String.join("|", game.history));
		output.putInt("time_control", timeControl);
		output.putLong("white_ms", whiteMs);
		output.putLong("black_ms", blackMs);
		output.putLong("clock_since", clockSince);
		if (whitePlayer != null) { output.putString("white_player", whitePlayer.toString()); output.putString("white_name", whiteName); }
		if (blackPlayer != null) { output.putString("black_player", blackPlayer.toString()); output.putString("black_name", blackName); }
		if (possessor != null) { output.putString("possessor", possessor.toString()); output.putInt("possess_square", possessSquare); }
		output.putBoolean("possessed_move", possessedMove);
		output.putInt("draw_offer", drawOffer);
		output.putIntArray("last", new int[] {game.ply, game.lastFrom, game.lastTo, game.lastMoved, game.lastCaptured, game.lastCaptureSquare,
				game.lastRookFrom, game.lastRookTo, game.lastPromotion, game.lastCheck ? 1 : 0});
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		loose = Math.clamp(input.getIntOr("loose", 0), 0, 15);
		if (loose == ChessGame.EMPTY) LOOSE.remove(this);
		else LOOSE.put(this, Boolean.TRUE);
		int size = input.getIntOr("size", 0);
		if (!BoardLayout.validSize(size)) {
			layout = null;
			ANCHORS.remove(this);
			return;
		}
		timeControl = Math.floorMod(input.getIntOr("time_control", DEFAULT_TIME_CONTROL), TIME_CONTROLS.length);
		long base = TIME_CONTROLS[timeControl][0] * 1000L;
		whiteMs = input.getLongOr("white_ms", base);
		blackMs = input.getLongOr("black_ms", base);
		clockSince = input.getLongOr("clock_since", 0L);
		whitePlayer = uuid(input.getStringOr("white_player", ""));
		blackPlayer = uuid(input.getStringOr("black_player", ""));
		whiteName = whitePlayer == null ? "" : input.getStringOr("white_name", "");
		blackName = blackPlayer == null ? "" : input.getStringOr("black_name", "");
		possessor = uuid(input.getStringOr("possessor", ""));
		possessSquare = Math.clamp(input.getIntOr("possess_square", -1), -1, 63);
		if (possessSquare < 0) possessor = null;
		possessedMove = input.getBooleanOr("possessed_move", false);
		drawOffer = Math.clamp(input.getIntOr("draw_offer", 0), 0, 2);
		layout = new BoardLayout(worldPosition, size, BoardLayout.WhiteSide.byId(input.getIntOr("white", 0)), input.getBooleanOr("full", false));
		gameId = input.getIntOr("game_id", 0);
		wasWinning[0] = input.getBooleanOr("white_was_winning", false);
		wasWinning[1] = input.getBooleanOr("black_was_winning", false);
		ChessGame g = new ChessGame();
		g.load(input.getStringOr("fen", ChessGame.START_FEN));
		try {
			g.status = ChessGame.Status.valueOf(input.getStringOr("status", "ONGOING"));
		} catch (IllegalArgumentException e) {
			g.status = ChessGame.Status.ONGOING;
		}
		g.history.clear();
		String h = input.getStringOr("history", "");
		if (!h.isEmpty()) Collections.addAll(g.history, h.split("\\|"));
		int[] last = input.getIntArray("last").orElse(new int[0]);
		if (last.length >= 10) {
			g.ply = last[0]; g.lastFrom = last[1]; g.lastTo = last[2]; g.lastMoved = last[3]; g.lastCaptured = last[4];
			g.lastCaptureSquare = last[5]; g.lastRookFrom = last[6]; g.lastRookTo = last[7]; g.lastPromotion = last[8]; g.lastCheck = last[9] != 0;
		}
		game = g;
		if (level != null && level.isClientSide()) onClientState();
	}

	private static @Nullable UUID uuid(String s) {
		try {
			return s.isEmpty() ? null : UUID.fromString(s);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	private void onClientState() {
		ANCHORS.put(this, Boolean.TRUE);
		// a possessing player already walked (or was put) where the piece lands: no slide
		animate = seenGameId == gameId && game.ply == seenPly + 1 && game.lastFrom >= 0;
		sliding = animate && !possessedMove;
		freshGame = seenGameId != -1 && seenGameId != gameId;
		if (animate) animStart = System.nanoTime();
		boolean first = seenGameId == -1;
		seenGameId = gameId;
		seenPly = game.ply;
		if (!first) clientUpdated.accept(this);
	}

	@Override
	public void setLevel(Level level) {
		super.setLevel(level);
		if (layout != null) ANCHORS.put(this, Boolean.TRUE);
		if (level.isClientSide() && layout != null) {
			seenGameId = gameId;
			seenPly = game.ply;
		}
	}

	@Override
	public void setRemoved() {
		super.setRemoved();
		ANCHORS.remove(this);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
		return saveWithoutMetadata(registries);
	}
}
