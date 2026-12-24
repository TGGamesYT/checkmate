package dev.tggamesyt.checkmate.board;

import dev.tggamesyt.checkmate.Checkmate;
import dev.tggamesyt.checkmate.chess.ChessGame;
import dev.tggamesyt.checkmate.screen.ChessScreenBlock;
import dev.tggamesyt.checkmate.screen.ScreenLink;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Switches a connected group of squares (carpet / full block) or screens (side panel / full block) at once.
 * Refused while a game is going on on the board they belong to.
 */
public final class Forms {
	private Forms() {}

	private static final int LIMIT = BoardLayout.MAX_SIZE * BoardLayout.MAX_SIZE + 1;

	/** A game counts as going on once a move was made and it hasn't ended. */
	public static boolean inGame(@Nullable ChessBoardBlockEntity board) {
		if (board == null || board.layout() == null) return false;
		ChessGame g = board.game();
		return g.status == ChessGame.Status.ONGOING && g.ply > 0;
	}

	public static void toggleSquares(ServerLevel level, BlockPos start, ServerPlayer player) {
		BlockState s = level.getBlockState(start);
		if (!s.is(Checkmate.CHESS_SQUARE)) return;
		List<BlockPos> group = connected(level, start, st -> st.is(Checkmate.CHESS_SQUARE), Direction.Plane.HORIZONTAL);
		for (BlockPos p : group) {
			if (level.getBlockEntity(p) instanceof ChessBoardBlockEntity be && inGame(be)) {
				player.sendOverlayMessage(Component.translatable("checkmate.form.in_game"));
				return;
			}
		}
		boolean full = !s.getValue(ChessSquareBlock.FULL);
		// squares over air stay full blocks (a carpet can't hang in the air)
		set(level, full ? group : group.stream().filter(p -> !level.getBlockState(p.below()).isAir()).toList(), ChessSquareBlock.FULL, full);
		Boards.refreshAround(level, start, true); // the board's surface height changed
		keepOnSurface(level, group, !full, full);
		player.sendOverlayMessage(Component.translatable(full ? "checkmate.form.square_full" : "checkmate.form.square_carpet"));
	}

	public static void toggleScreens(ServerLevel level, BlockPos start, ServerPlayer player) {
		BlockState s = level.getBlockState(start);
		if (!s.is(Checkmate.CHESS_SCREEN)) return;
		List<BlockPos> group = connected(level, start, st -> st.is(Checkmate.CHESS_SCREEN), List.of(Direction.values()));
		for (BlockPos p : group) {
			BlockState st = level.getBlockState(p);
			ScreenLink link = ScreenLink.find(level, p, st.getValue(ChessScreenBlock.FACING));
			if (link != null && inGame(link.board())) {
				player.sendOverlayMessage(Component.translatable("checkmate.form.in_game"));
				return;
			}
		}
		boolean full = !s.getValue(ChessScreenBlock.FULL);
		set(level, group, ChessScreenBlock.FULL, full);
		player.sendOverlayMessage(Component.translatable(full ? "checkmate.form.screen_full" : "checkmate.form.screen_panel"));
	}

	/**
	 * Squares changed between carpet and full block: whoever stood on them stands on the new surface, and whoever the
	 * full block would now enclose (flying low over the carpet) is lifted on top of it.
	 */
	private static void keepOnSurface(ServerLevel level, List<BlockPos> group, boolean wasFull, boolean nowFull) {
		if (group.isEmpty()) return;
		Set<Long> columns = new HashSet<>();
		int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE, y = group.getFirst().getY();
		for (BlockPos p : group) {
			columns.add(BlockPos.asLong(p.getX(), 0, p.getZ()));
			minX = Math.min(minX, p.getX()); maxX = Math.max(maxX, p.getX());
			minZ = Math.min(minZ, p.getZ()); maxZ = Math.max(maxZ, p.getZ());
		}
		double oldTop = y + (wasFull ? 1.0 : 1 / 16.0), newTop = y + (nowFull ? 1.0 : 1 / 16.0);
		var area = new net.minecraft.world.phys.AABB(minX, y, minZ, maxX + 1, y + 2, maxZ + 1);
		for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, area, en -> !en.isPassenger() && !en.isSpectator())) {
			if (!columns.contains(BlockPos.asLong((int) Math.floor(e.getX()), 0, (int) Math.floor(e.getZ())))) continue;
			double feet = e.getY();
			boolean standing = Math.abs(feet - oldTop) < 0.02;
			boolean enclosed = feet >= y && feet < newTop;
			if (!standing && !enclosed) continue;
			if (e instanceof ServerPlayer sp) sp.teleportTo(e.getX(), newTop, e.getZ());
			else e.setPos(e.getX(), newTop, e.getZ());
		}
	}

	private static void set(ServerLevel level, List<BlockPos> group, BooleanProperty prop, boolean value) {
		for (BlockPos p : group) {
			BlockState st = level.getBlockState(p);
			if (st.getValue(prop) != value) level.setBlock(p, st.setValue(prop, value), Block.UPDATE_ALL);
		}
	}

	private static List<BlockPos> connected(ServerLevel level, BlockPos start, Predicate<BlockState> same, Iterable<Direction> dirs) {
		List<BlockPos> out = new ArrayList<>();
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		queue.add(start.immutable());
		seen.add(start.immutable());
		while (!queue.isEmpty() && out.size() < LIMIT) {
			BlockPos p = queue.poll();
			out.add(p);
			for (Direction d : dirs) {
				BlockPos n = p.relative(d);
				if (seen.add(n) && level.isLoaded(n) && same.test(level.getBlockState(n))) queue.add(n);
			}
		}
		return out;
	}
}
