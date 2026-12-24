package dev.tggamesyt.checkmate.screen;

import dev.tggamesyt.checkmate.board.Forms;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * A thin display panel placed next to a board. Behind a player's edge it shows chess.com's player bar
 * (avatar, name, captured pieces, clock); beside the board it shows both clocks. Screens side by side merge.
 * Use: switch the connected screens between side panel and full block (between games).
 * Sneak + use: next time control (between games).
 */
public class ChessScreenBlock extends Block implements EntityBlock {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	/** Full block (shows on every side) instead of a side panel; use switches the whole connected group. */
	public static final BooleanProperty FULL = BooleanProperty.create("full");
	/** Panel depth in pixels; the display is its front face. */
	public static final int DEPTH = 3;
	private static final Map<Direction, VoxelShape> SHAPES = Shapes.rotateHorizontal(Block.box(0, 0, 16 - DEPTH, 16, 16, 16));

	public ChessScreenBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FULL, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, FULL);
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(FULL) ? Shapes.block() : SHAPES.get(state.getValue(FACING));
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}

	@Override
	protected InteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
			net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
		// holding chess squares or screens: place them as usual; the Grandmaster's laser fires
		if (stack.is(dev.tggamesyt.checkmate.Checkmate.CHESS_SQUARE_ITEM) || stack.is(dev.tggamesyt.checkmate.Checkmate.CHESS_SCREEN_ITEM)
				|| stack.is(dev.tggamesyt.checkmate.boss.Grandmaster.LASER_ITEM)) return InteractionResult.PASS;
		return super.useItemOn(stack, state, level, pos, player, hand, hit);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
		if (player.isShiftKeyDown()) {
			Forms.toggleScreens(server, pos, sp);
			return InteractionResult.SUCCESS;
		}
		ScreenLink link = ScreenLink.find(level, pos, state.getValue(FACING));
		if (link == null) {
			sp.sendOverlayMessage(Component.translatable("checkmate.screen.no_board"));
			return InteractionResult.SUCCESS;
		}
		Component msg = link.board().cycleTimeControl(sp);
		if (msg != null) sp.sendOverlayMessage(msg);
		return InteractionResult.SUCCESS;
	}

	@Override
	public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new ChessScreenBlockEntity(pos, state);
	}
}
