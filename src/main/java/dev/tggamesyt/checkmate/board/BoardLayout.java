package dev.tggamesyt.checkmate.board;

import net.minecraft.core.BlockPos;

/**
 * Where a board sits and which way it faces.
 * A board is an N x N square of chess squares (N a power of two, 1..64) whose north-west corner block is the anchor.
 * Each of the 8 x 8 chess squares ("cells") spans N/8 blocks, so on boards smaller than 8 one block holds several cells.
 * Cell coordinates (u, v): u grows east (+x), v grows south (+z), both 0..7.
 */
public record BoardLayout(BlockPos anchor, int size, WhiteSide white, boolean full) {
	public static final int MAX_SIZE = 64;
	public static final float SURFACE = 1.0F / 16.0F;

	/** Height of the playing surface above the anchor's y: carpet-thin, or the top of full blocks. */
	public float surface() {
		return full ? 1.0F : SURFACE;
	}

	/** The side of the board white sits on. */
	public enum WhiteSide {
		SOUTH, WEST, NORTH, EAST;

		public static WhiteSide byId(int id) { return values()[Math.floorMod(id, 4)]; }
	}

	public static boolean validSize(int n) {
		return n >= 1 && n <= MAX_SIZE && Integer.bitCount(n) == 1;
	}

	/** How far away the board can be clicked: 32 blocks, plus 1.5 times its size (a 64-block board: 128). */
	public double clickRange() {
		return 32 + size * 1.5;
	}

	/** Size of one chess square in blocks. */
	public float cell() {
		return size / 8.0F;
	}

	/** File/rank (0..7) of a square to cell (u, v). */
	public int u(int file, int rank) {
		return switch (white) {
			case SOUTH -> file;
			case NORTH -> 7 - file;
			case WEST -> rank;
			case EAST -> 7 - rank;
		};
	}

	public int v(int file, int rank) {
		return switch (white) {
			case SOUTH -> 7 - rank;
			case NORTH -> rank;
			case WEST -> file;
			case EAST -> 7 - file;
		};
	}

	/** Square index (rank * 8 + file) at cell (u, v). */
	public int squareAt(int u, int v) {
		int file, rank;
		switch (white) {
			case SOUTH -> { file = u; rank = 7 - v; }
			case NORTH -> { file = 7 - u; rank = v; }
			case WEST -> { file = v; rank = u; }
			default -> { file = 7 - v; rank = 7 - u; }
		}
		return rank * 8 + file;
	}

	public static boolean darkSquare(int square) {
		return ((square & 7) + (square >> 3)) % 2 == 0;
	}

	public boolean darkCell(int u, int v) {
		return darkSquare(squareAt(u, v));
	}

	/** Whether this world position (any y) lies over the board. */
	public boolean contains(int x, int z) {
		return x >= anchor.getX() && z >= anchor.getZ() && x < anchor.getX() + size && z < anchor.getZ() + size;
	}

	/** Colour standalone squares take (no board): a plain checker pattern on world coordinates. */
	public static boolean standaloneDark(BlockPos pos) {
		return ((pos.getX() + pos.getZ()) & 1) == 0;
	}

	/**
	 * Picks the side white sits on so that the board's colours stay as they were while standalone where possible:
	 * a 90 degree turn swaps the colours of an 8x8 checker, so one of SOUTH / WEST always keeps them.
	 */
	public static WhiteSide defaultSide(BlockPos anchor, int size) {
		BoardLayout south = new BoardLayout(anchor, size, WhiteSide.SOUTH, false);
		return south.darkCell(0, 0) == standaloneDark(anchor) ? WhiteSide.SOUTH : WhiteSide.WEST;
	}
}
