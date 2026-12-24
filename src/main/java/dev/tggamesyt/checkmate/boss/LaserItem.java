package dev.tggamesyt.checkmate.boss;

import dev.tggamesyt.checkmate.board.ChessBoardBlockEntity;
import dev.tggamesyt.checkmate.board.PieceShapes;
import dev.tggamesyt.checkmate.chess.ChessGame;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The Grandmaster's laser, dropped when it's killed. Use it to fire lasers from your eyes: a chess piece is gone, an
 * entity is gone, and aimed at a block every block along that straight line is gone (up to {@link #RANGE}), bedrock
 * and the like too, but never a chess board's squares. Hold use to keep firing, a laser every tick; no cooldown.
 */
public class LaserItem extends Item {
	public static final double RANGE = 64;

	public LaserItem(Properties properties) {
		super(properties);
	}

	/** Hold use: a laser every tick for as long as it's held. */
	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		player.startUsingItem(hand);
		return InteractionResult.CONSUME;
	}

	@Override
	public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int ticksRemaining) {
		if (level instanceof ServerLevel sl && entity instanceof ServerPlayer sp) fire(sl, sp, ticksRemaining % 2 == 0);
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return 72000;
	}

	@Override
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return ItemUseAnimation.NONE;
	}

	public static void fire(ServerLevel level, ServerPlayer player) {
		fire(level, player, true);
	}

	/** One laser from {@code player}'s eyes; {@code sound}: with its zap (held down, every other tick). */
	public static void fire(ServerLevel level, ServerPlayer player, boolean sound) {
		Vec3 eye = player.getEyePosition();
		Vec3 dir = player.getViewVector(1.0F);
		Vec3 end = eye.add(dir.scale(RANGE));

		// the nearest of: a block, an entity, a chess piece
		BlockHitResult block = firstBlock(level, eye, end, player);
		double blockDist = block.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : block.getLocation().distanceTo(eye);
		EntityHitResult entity = ProjectileUtil.getEntityHitResult(player, eye, end, player.getBoundingBox().expandTowards(dir.scale(RANGE)).inflate(1.0),
				e -> e.isAlive() && !e.isSpectator() && !(e instanceof GrandmasterLaser), RANGE * RANGE);
		double entityDist = entity == null ? Double.MAX_VALUE : entity.getLocation().distanceTo(eye);
		ChessBoardBlockEntity pieceBoard = null;
		int pieceSquare = -1;
		double pieceDist = Double.MAX_VALUE;
		List<ChessBoardBlockEntity> boards;
		synchronized (ChessBoardBlockEntity.ANCHORS) {
			boards = new ArrayList<>(ChessBoardBlockEntity.ANCHORS.keySet());
		}
		for (ChessBoardBlockEntity be : boards) {
			if (be.getLevel() != level || be.isRemoved() || be.layout() == null) continue;
			ChessGame g = be.game();
			for (int sq = 0; sq < 64; sq++) {
				if (g.board[sq] == ChessGame.EMPTY) continue;
				double d = PieceShapes.rayHit(be.layout(), sq, g.board[sq], eye, end);
				if (d >= 0 && d < pieceDist) { pieceDist = d; pieceBoard = be; pieceSquare = sq; }
			}
		}

		Vec3 hitAt;
		if (pieceBoard != null && pieceDist <= entityDist && pieceDist <= blockDist + 0.01) {
			hitAt = eye.add(dir.scale(pieceDist));
			pieceBoard.vaporize(pieceSquare);
		} else if (entity != null && entityDist <= blockDist) {
			Entity e = entity.getEntity();
			hitAt = entity.getLocation();
			if (e instanceof TheGrandmaster gm) {
				// its own laser doesn't kill it: it lasers back, and the two beams fight
				gm.laseredBy(level, player);
				if (sound) Grandmaster.playLaser(level, eye);
				return;
			}
			if (e instanceof LivingEntity living) living.hurtServer(level, Grandmaster.chessDamage(level, player), Float.MAX_VALUE);
			if (!(e instanceof Player)) e.discard();
		} else if (block.getType() != HitResult.Type.MISS) {
			hitAt = carve(level, eye, dir, blockDist);
		} else {
			hitAt = end;
		}
		GrandmasterLaser.fire(level, player, hitAt, null, GrandmasterLaser.FLASH_TICKS, false);
		if (sound) Grandmaster.playLaser(level, eye);
	}

	/** The first block on the ray that the laser removes (chess squares are let through: a board stays). */
	private static BlockHitResult firstBlock(ServerLevel level, Vec3 eye, Vec3 end, Player player) {
		Vec3 from = eye;
		for (int i = 0; i < 256; i++) {
			BlockHitResult hit = level.clip(new ClipContext(from, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
			if (hit.getType() == HitResult.Type.MISS || !spared(level.getBlockState(hit.getBlockPos()))) return hit;
			// step past this square and look on
			Vec3 dir = end.subtract(from).normalize();
			from = hit.getLocation().add(dir.scale(0.01));
			while (level.getBlockState(BlockPos.containing(from)).is(dev.tggamesyt.checkmate.Checkmate.CHESS_SQUARE)
					&& BlockPos.containing(from).equals(hit.getBlockPos())) from = from.add(dir.scale(0.05));
		}
		return BlockHitResult.miss(end, net.minecraft.core.Direction.UP, BlockPos.containing(end));
	}

	/** Blocks the laser leaves alone: the chess board itself. */
	private static boolean spared(BlockState state) {
		return state.is(dev.tggamesyt.checkmate.Checkmate.CHESS_SQUARE);
	}

	/** Removes every block along the ray from {@code from}, unbreakable ones too, but not a chess board's squares; returns the last one's centre. */
	private static Vec3 carve(ServerLevel level, Vec3 eye, Vec3 dir, double from) {
		Set<BlockPos> line = new LinkedHashSet<>();
		for (double t = Math.max(0, from - 0.05); t <= RANGE; t += 0.1) {
			line.add(BlockPos.containing(eye.add(dir.scale(t))));
		}
		Vec3 last = eye.add(dir.scale(from));
		for (BlockPos pos : line) {
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || spared(state)) continue;
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
			last = Vec3.atCenterOf(pos);
		}
		return last;
	}
}
