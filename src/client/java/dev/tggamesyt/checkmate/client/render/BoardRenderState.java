package dev.tggamesyt.checkmate.client.render;

import dev.tggamesyt.checkmate.board.BoardLayout;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class BoardRenderState extends BlockEntityRenderState {
	public @Nullable BoardLayout layout;
	/** No board here: the loose piece on this block (EMPTY if none), drawn as the cell of this one-block layout. */
	public int loose;
	public @Nullable BoardLayout looseLayout;
	public final int[] board = new int[64];
	public int lastFrom = -1, lastTo = -1, checkSquare = -1, selected = -1;
	public float animProgress = 1;
	/** The last move is still being animated (sliding, or still swaying after it landed). */
	public boolean sliding;
	/** Lean of the sliding piece / castling rook in degrees, and where the light streak's tail is (slide progress). */
	public float lean, rookLean, streakTail = 1;
	/** Square of the possessed piece (not drawn there), -1 if none. */
	public int possessSquare = -1;
	/** A piece held up by this player (-1 if none): where it is, its streak's tail, lean and direction. */
	public int dragSquare = -1;
	public float dragX, dragZ, dragTailX, dragTailZ, dragLean, dragDirX, dragDirZ;
	/** A dropped move not yet confirmed: the piece is drawn on dropTo. */
	public int dropFrom = -1, dropTo = -1;
	/** Square flashing red after an illegal click, -1 if none. */
	public int flashSquare = -1;
	public int movedPiece, capturedPiece, captureSquare = -1, rookFrom = -1, rookTo = -1;
	/** {square, 1 if capture} */
	public final List<int[]> hints = new ArrayList<>();
	public int promoFrom = -1, promoTo = -1;
	public boolean promoWhite;
	/** Item render states per piece code (7 / 15: king in check). */
	public final ItemStackRenderState[] pieces = new ItemStackRenderState[16];

	public BoardRenderState() {
		for (int i = 0; i < pieces.length; i++) pieces[i] = new ItemStackRenderState();
	}
}
