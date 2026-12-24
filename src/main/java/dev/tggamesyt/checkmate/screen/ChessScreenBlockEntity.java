package dev.tggamesyt.checkmate.screen;

import dev.tggamesyt.checkmate.Checkmate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Holds no data: it exists so the screen gets a block entity renderer. Links are worked out live ({@link ScreenLink}). */
public class ChessScreenBlockEntity extends BlockEntity {
	public ChessScreenBlockEntity(BlockPos pos, BlockState state) {
		super(Checkmate.CHESS_SCREEN_BLOCK_ENTITY, pos, state);
	}
}
