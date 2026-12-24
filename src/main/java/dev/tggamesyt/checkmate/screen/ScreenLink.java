package dev.tggamesyt.checkmate.screen;

import dev.tggamesyt.checkmate.board.BoardLayout;
import dev.tggamesyt.checkmate.board.ChessBoardBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Which board a screen belongs to and what it shows, worked out from where it stands:
 * behind white's edge it is white's player bar, behind black's edge black's, beside the board it shows both clocks.
 */
public record ScreenLink(ChessBoardBlockEntity board, Role role, boolean whiteOnRight) {
	public enum Role { WHITE, BLACK, CLOCKS }

	/** How far (blocks, horizontally) a screen may stand from its board's edge. */
	public static final int MAX_DISTANCE = 8;
	public static final int MAX_HEIGHT = 6;

	public static @Nullable ScreenLink find(Level level, BlockPos pos, Direction facing) {
		ChessBoardBlockEntity best = null;
		double bestD = Double.MAX_VALUE;
		synchronized (ChessBoardBlockEntity.ANCHORS) {
			for (ChessBoardBlockEntity be : ChessBoardBlockEntity.ANCHORS.keySet()) {
				BoardLayout l = be.layout();
				if (be.isRemoved() || be.getLevel() != level || l == null) continue;
				int ax = l.anchor().getX(), az = l.anchor().getZ(), ay = l.anchor().getY();
				if (pos.getY() < ay - MAX_HEIGHT || pos.getY() > ay + MAX_HEIGHT) continue;
				int dx = Math.max(0, Math.max(ax - pos.getX(), pos.getX() - (ax + l.size() - 1)));
				int dz = Math.max(0, Math.max(az - pos.getZ(), pos.getZ() - (az + l.size() - 1)));
				if (dx > MAX_DISTANCE || dz > MAX_DISTANCE) continue;
				double d = dx * dx + dz * dz + 0.01 * Math.abs(pos.getY() - ay);
				if (d < bestD) { bestD = d; best = be; }
			}
		}
		if (best == null) return null;
		BoardLayout l = best.layout();
		double half = l.size() / 2.0;
		double ox = pos.getX() + 0.5 - (l.anchor().getX() + half), oz = pos.getZ() + 0.5 - (l.anchor().getZ() + half);
		Direction side = Math.abs(ox) > Math.abs(oz) ? (ox > 0 ? Direction.EAST : Direction.WEST) : (oz > 0 ? Direction.SOUTH : Direction.NORTH);
		Direction white = whiteDirection(l.white());
		Role role = side == white ? Role.WHITE : side == white.getOpposite() ? Role.BLACK : Role.CLOCKS;
		// someone reading the screen faces against its facing; their right hand is the facing turned counter-clockwise
		return new ScreenLink(best, role, facing.getCounterClockWise() == white);
	}

	public static Direction whiteDirection(BoardLayout.WhiteSide side) {
		return switch (side) {
			case SOUTH -> Direction.SOUTH;
			case NORTH -> Direction.NORTH;
			case WEST -> Direction.WEST;
			case EAST -> Direction.EAST;
		};
	}
}
