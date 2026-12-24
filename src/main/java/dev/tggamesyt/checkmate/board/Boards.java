package dev.tggamesyt.checkmate.board;

import dev.tggamesyt.checkmate.Checkmate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Finds boards: connected squares on one layer that form a filled N x N square, N a power of two. Such a group is only
 * a board once someone clicks it ({@link #assemble}); until then, and once it's no longer a filled square, its blocks are
 * plain squares (loose pieces may stand on them).
 */
public final class Boards {
	private Boards() {}

	/** More squares than the biggest board can hold: the group can't be a board. */
	private static final int SEARCH_LIMIT = BoardLayout.MAX_SIZE * BoardLayout.MAX_SIZE + 1;

	/** Re-evaluates every group of squares touching {@code pos} (the square itself if {@code placed}). */
	public static void refreshAround(ServerLevel level, BlockPos pos, boolean placed) {
		Set<BlockPos> done = new HashSet<>();
		if (placed) refreshGroup(level, pos, done);
		for (Direction d : Direction.Plane.HORIZONTAL) {
			BlockPos n = pos.relative(d);
			if (!done.contains(n) && isSquare(level.getBlockState(n))) refreshGroup(level, n, done);
		}
	}

	private static boolean isSquare(BlockState state) {
		return state.is(Checkmate.CHESS_SQUARE);
	}

	/** Use on a square of a group that forms a board but isn't one yet: it becomes one. Returns whether it did. */
	public static boolean assemble(ServerLevel level, BlockPos pos) {
		if (!isSquare(level.getBlockState(pos)) || ChessBoardBlockEntity.boardAt(level, pos) != null) return false;
		return refreshGroup(level, pos, new HashSet<>(), true);
	}

	/** Whether the squares at {@code pos} form a board shape that a click would assemble. */
	public static boolean assemblable(ServerLevel level, BlockPos pos) {
		return isSquare(level.getBlockState(pos)) && ChessBoardBlockEntity.boardAt(level, pos) == null && shape(level, pos) != null;
	}

	private static @Nullable BlockPos shape(ServerLevel level, BlockPos start) {
		List<BlockPos> group = new ArrayList<>();
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		queue.add(start.immutable());
		seen.add(start.immutable());
		int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
		while (!queue.isEmpty()) {
			BlockPos p = queue.poll();
			group.add(p);
			if (group.size() > SEARCH_LIMIT) return null;
			minX = Math.min(minX, p.getX()); maxX = Math.max(maxX, p.getX());
			minZ = Math.min(minZ, p.getZ()); maxZ = Math.max(maxZ, p.getZ());
			for (Direction d : Direction.Plane.HORIZONTAL) {
				BlockPos n = p.relative(d);
				if (seen.add(n) && level.isLoaded(n) && isSquare(level.getBlockState(n))) queue.add(n);
			}
		}
		int w = maxX - minX + 1, h = maxZ - minZ + 1;
		return w == h && BoardLayout.validSize(w) && group.size() == w * h ? new BlockPos(minX, start.getY(), minZ) : null;
	}

	private static void refreshGroup(ServerLevel level, BlockPos start, Set<BlockPos> done) {
		refreshGroup(level, start, done, false);
	}

	private static boolean refreshGroup(ServerLevel level, BlockPos start, Set<BlockPos> done, boolean assemble) {
		if (!isSquare(level.getBlockState(start))) return false;
		List<BlockPos> group = new ArrayList<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		queue.add(start.immutable());
		done.add(start.immutable());
		int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
		boolean tooBig = false;
		while (!queue.isEmpty()) {
			BlockPos p = queue.poll();
			group.add(p);
			minX = Math.min(minX, p.getX()); maxX = Math.max(maxX, p.getX());
			minZ = Math.min(minZ, p.getZ()); maxZ = Math.max(maxZ, p.getZ());
			if (group.size() > SEARCH_LIMIT) { tooBig = true; break; }
			for (Direction d : Direction.Plane.HORIZONTAL) {
				BlockPos n = p.relative(d);
				if (!done.contains(n) && level.isLoaded(n) && isSquare(level.getBlockState(n))) {
					done.add(n);
					queue.add(n);
				}
			}
		}
		if (tooBig) {
			// still recolour what we touched as standalone so nothing keeps a stale board look
			queue.forEach(group::add);
		}

		int w = maxX - minX + 1, h = maxZ - minZ + 1;
		BoardLayout layout = null;
		boolean fresh = false;
		if (!tooBig && w == h && BoardLayout.validSize(w) && group.size() == w * h) {
			BlockPos anchor = new BlockPos(minX, start.getY(), minZ);
			BoardLayout.WhiteSide side = BoardLayout.defaultSide(anchor, w);
			// only a board already (keeping its side), or being assembled by a click
			boolean already = level.getBlockEntity(anchor) instanceof ChessBoardBlockEntity be && be.layout() != null && be.layout().size() == w;
			if (already) side = ((ChessBoardBlockEntity) level.getBlockEntity(anchor)).layout().white();
			if (already || assemble) layout = new BoardLayout(anchor, w, side, level.getBlockState(anchor).getValue(ChessSquareBlock.FULL));
			fresh = !already && assemble;
		}

		for (BlockPos p : group) {
			BlockState state = level.getBlockState(p);
			if (!isSquare(state)) continue;
			BlockState want = layout == null ? standalone(state, p) : onBoard(state, p, layout);
			if (want != state) level.setBlock(p, want, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			BlockEntity be = level.getBlockEntity(p);
			if (be instanceof ChessBoardBlockEntity board) {
				if (layout != null && p.equals(layout.anchor())) board.becomeAnchor(layout);
				else board.clearAnchor();
			}
		}
		if (fresh && level.getBlockEntity(layout.anchor()) instanceof ChessBoardBlockEntity anchor) anchor.takeLoosePieces(group);
		return fresh;
	}

	private static BlockState standalone(BlockState state, BlockPos p) {
		return state.setValue(ChessSquareBlock.CELLS, ChessSquareBlock.Cells.ONE).setValue(ChessSquareBlock.DARK, BoardLayout.standaloneDark(p));
	}

	private static BlockState onBoard(BlockState state, BlockPos p, BoardLayout layout) {
		int bx = p.getX() - layout.anchor().getX(), bz = p.getZ() - layout.anchor().getZ();
		int n = layout.size();
		if (n >= 8) {
			int per = n / 8;
			return state.setValue(ChessSquareBlock.CELLS, ChessSquareBlock.Cells.ONE).setValue(ChessSquareBlock.DARK, layout.darkCell(bx / per, bz / per));
		}
		int k = 8 / n;
		return state.setValue(ChessSquareBlock.CELLS, ChessSquareBlock.Cells.of(k)).setValue(ChessSquareBlock.DARK, layout.darkCell(bx * k, bz * k));
	}
}
