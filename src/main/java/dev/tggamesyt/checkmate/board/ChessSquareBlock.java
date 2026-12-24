package dev.tggamesyt.checkmate.board;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.EntityBlock;
import dev.tggamesyt.checkmate.Checkmate;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import org.jspecify.annotations.Nullable;

/**
 * A carpet-thin chess square. On its own it takes a checker colour from its world coordinates;
 * squares that together form an N x N board (N a power of two) become one 8x8 chessboard once clicked, recoloured to
 * match. A square over air is a full block. A loose piece may stand on a square that isn't part of a board.
 */
public class ChessSquareBlock extends CarpetBlock implements EntityBlock {
	/** How many chess squares along one edge of this block: 1 on boards of 8 and up. */
	public enum Cells implements StringRepresentable {
		ONE(1), TWO(2), FOUR(4), EIGHT(8);

		public final int count;

		Cells(int count) { this.count = count; }

		public static Cells of(int count) {
			for (Cells c : values()) if (c.count == count) return c;
			return ONE;
		}

		@Override public String getSerializedName() { return Integer.toString(count); }
	}

	/** Colour of this block's (first) chess square. */
	public static final BooleanProperty DARK = BooleanProperty.create("dark");
	public static final EnumProperty<Cells> CELLS = EnumProperty.create("cells", Cells.class);
	/** Full block instead of carpet; switched for the whole connected group with use (sneak + use on a board). */
	public static final BooleanProperty FULL = BooleanProperty.create("full");

	public ChessSquareBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(DARK, false).setValue(CELLS, Cells.ONE).setValue(FULL, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(DARK, CELLS, FULL);
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		// over air a carpet can't stand: it's a full block then
		boolean overAir = context.getLevel().getBlockState(context.getClickedPos().below()).isAir();
		return defaultBlockState().setValue(DARK, BoardLayout.standaloneDark(context.getClickedPos())).setValue(FULL, overAir);
	}

	@Override
	protected boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
		return state.getValue(FULL) || super.canSurvive(state, level, pos);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(FULL) ? Shapes.block() : super.getShape(state, level, pos, context);
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(FULL) ? Shapes.block() : super.getCollisionShape(state, level, pos, context);
	}

	/** A piece item on a square outside a board stands it there; anything else as usual (boards take their clicks client side). */
	@Override
	protected InteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
			net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
		// holding chess squares or screens: place them as usual; the Grandmaster's laser fires
		if (stack.is(dev.tggamesyt.checkmate.Checkmate.CHESS_SQUARE_ITEM) || stack.is(dev.tggamesyt.checkmate.Checkmate.CHESS_SCREEN_ITEM)
				|| stack.is(dev.tggamesyt.checkmate.boss.Grandmaster.LASER_ITEM)) return InteractionResult.PASS;
		int piece = Checkmate.pieceCode(stack);
		if (piece != dev.tggamesyt.checkmate.chess.ChessGame.EMPTY && !player.isShiftKeyDown()) {
			// a piece item on a square that's no board (yet): it stands there on its own
			if (ChessBoardBlockEntity.boardAt(level, pos) != null) return InteractionResult.PASS; // the board takes it (client side)
			if (level instanceof ServerLevel) placeLoose(level, pos, player, stack, piece);
			return InteractionResult.SUCCESS;
		}
		return super.useItemOn(stack, state, level, pos, player, hand, hit);
	}

	/** {@code player} stands {@code piece} (from {@code stack}) on the square at {@code pos}, which is no board. */
	public static void placeLoose(Level level, BlockPos pos, Player player, net.minecraft.world.item.ItemStack stack, int piece) {
		if (ChessBoardBlockEntity.boardAt(level, pos) != null || !(level.getBlockEntity(pos) instanceof ChessBoardBlockEntity be)) return;
		int old = be.loosePiece();
		if (old == piece) return;
		be.setLoose(piece);
		if (!player.hasInfiniteMaterials()) {
			stack.shrink(1);
			if (old != dev.tggamesyt.checkmate.chess.ChessGame.EMPTY) player.getInventory().placeItemBackInInventory(
					new net.minecraft.world.item.ItemStack(Checkmate.PIECES[old]), net.minecraft.util.Prediction.SERVER_ONLY);
		}
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		// sneak + use switches carpet / full block; a plain right click is for playing (handled by the client)
		if (!player.isShiftKeyDown()) {
			// squares in the shape of a board become one when clicked
			if (level instanceof ServerLevel server) return Boards.assemble(server, pos) ? InteractionResult.SUCCESS : InteractionResult.PASS;
			return ChessBoardBlockEntity.boardAt(level, pos) == null ? InteractionResult.SUCCESS : InteractionResult.PASS;
		}
		if (level instanceof ServerLevel server && player instanceof ServerPlayer sp) Forms.toggleSquares(server, pos, sp);
		return InteractionResult.SUCCESS;
	}

	@Override
	public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new ChessBoardBlockEntity(pos, state);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if (level.isClientSide() || type != Checkmate.CHESS_BOARD_BLOCK_ENTITY) return null;
		return (BlockEntityTicker<T>) (BlockEntityTicker<ChessBoardBlockEntity>) ChessBoardBlockEntity::serverTick;
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		super.onPlace(state, level, pos, oldState, movedByPiston);
		if (level instanceof ServerLevel server && !oldState.is(this)) Boards.refreshAround(server, pos, true);
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
		if (!level.getBlockState(pos).is(this)) Boards.refreshAround(level, pos, false);
	}
}
