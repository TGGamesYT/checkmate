package dev.tggamesyt.checkmate.client.render;

import dev.tggamesyt.checkmate.chess.ChessGame;
import dev.tggamesyt.checkmate.screen.ScreenLink;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class ScreenRenderState extends BlockEntityRenderState {
	/** One display this block draws: a side it shows, merged with its neighbours (this block is its bottom-left). */
	public record Face(Direction dir, int width, int height, float front, ScreenLink.@Nullable Role role, boolean whiteOnRight) {}

	public final List<Face> faces = new ArrayList<>();
	/** Set per face while drawing. */
	public boolean whiteOnRight;
	public boolean timed, running, whiteToMove, gameOver;
	public long whiteMs, blackMs, baseMs;
	public String timeControl = "";
	/** Index 0 = white, 1 = black. */
	public final String[] names = new String[2];
	public final boolean[] seated = new boolean[2];
	public final @Nullable EntityRenderState[] avatars = new EntityRenderState[2];
	/** Pieces each side has taken (codes of the opponent's pieces), in chess.com's order, and the material lead. */
	public final int[][] captured = new int[2][];
	public final int[] lead = new int[2];
	public String result = "";
	public ChessGame.Status status = ChessGame.Status.ONGOING;
	/** Draw offer standing: 0 none, 1 white offered, 2 black offered. */
	public int drawOffer;
	/** The board this screen shows, and whether it has a middle (clocks) screen to show the game-over card on. */
	public @Nullable BlockPos anchor;
	public boolean hasMiddle;
	/** Item render states per piece code. */
	public final ItemStackRenderState[] pieces = new ItemStackRenderState[16];

	public ScreenRenderState() {
		for (int i = 0; i < pieces.length; i++) pieces[i] = new ItemStackRenderState();
		captured[0] = captured[1] = new int[0];
	}
}
