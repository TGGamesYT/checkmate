package dev.tggamesyt.checkmate.boss;

import dev.tggamesyt.checkmate.Checkmate;
import dev.tggamesyt.checkmate.board.ChessBoardBlockEntity;
import dev.tggamesyt.checkmate.chess.ChessGame;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

/**
 * The Grandmaster: shows up behind a player who lost at chess the wrong way, lasers the piece they last moved, and
 * eight seconds later them (and, on a board in the world, every piece left on it).
 * <ul>
 *   <li>local games: you stalemate the other side from a winning position (3 pawns of material up), or you get
 *       checkmated while you are, or at some point this game were, in a winning position;</li>
 *   <li>chess.com games (for when they're played here): see {@link #chessComSummons}.</li>
 * </ul>
 */
public final class Grandmaster {
	private Grandmaster() {}

	public static final ResourceKey<DamageType> CHESS_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, Checkmate.id("chess"));

	public static final SoundEvent LASER_SOUND = Registry.register(BuiltInRegistries.SOUND_EVENT, Checkmate.id("the_grandmaster_lazer"),
			SoundEvent.createVariableRangeEvent(Checkmate.id("the_grandmaster_lazer")));

	public static final EntityType<TheGrandmaster> THE_GRANDMASTER = register("the_grandmaster",
			EntityType.Builder.of(TheGrandmaster::new, MobCategory.MISC).sized(3.0F, 5.5F).eyeHeight(3.97F).clientTrackingRange(10).fireImmune());

	public static final EntityType<GrandmasterLaser> LASER = register("grandmaster_laser",
			EntityType.Builder.<GrandmasterLaser>of(GrandmasterLaser::new, MobCategory.MISC).noLootTable().noSave().noSummon().sized(0.25F, 0.25F)
					.clientTrackingRange(10).updateInterval(2).fireImmune());

	public static final Item LASER_ITEM = Checkmate.registerItem("grandmaster_laser",
			p -> new LaserItem(p.stacksTo(1).rarity(Rarity.EPIC).fireResistant()
					// firing doesn't slow you down
					.component(net.minecraft.core.component.DataComponents.USE_EFFECTS, new net.minecraft.world.item.component.UseEffects(true, false, 1.0F))), false);

	private static <T extends Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, Checkmate.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(THE_GRANDMASTER, TheGrandmaster.createAttributes());
	}

	public static DamageSource chessDamage(ServerLevel level, @Nullable Entity attacker) {
		var type = level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(CHESS_DAMAGE);
		return attacker == null ? new DamageSource(type) : new DamageSource(type, attacker);
	}

	public static void playLaser(ServerLevel level, Vec3 at) {
		level.playSound(null, at.x, at.y, at.z, LASER_SOUND, SoundSource.HOSTILE, 3.0F, 1.0F);
	}

	// ------------------------------------------------------------------ triggers

	/**
	 * After a move on a board in the world: {@code mover} played {@code white}'s move, having {@code material} more
	 * material than the other side before it.
	 */
	public static void afterMove(ServerLevel level, ChessBoardBlockEntity board, @Nullable ServerPlayer mover, boolean white, int material) {
		ChessGame g = board.game();
		if (g.status == ChessGame.Status.CHECKMATE) {
			// the side that got mated, if it is or ever was winning this game: its player (if online) meets the
			// Grandmaster; first goes the piece they last moved
			boolean loser = !white;
			if (!board.wasWinning(loser) && g.materialBalance(loser) < ChessBoardBlockEntity.WINNING) return;
			var id = board.player(loser);
			ServerPlayer victim = id == null ? null : level.getServer().getPlayerList().getPlayer(id);
			if (victim != null) {
				int sq = board.lastMovedTo(loser);
				if (sq < 0 || g.board[sq] == ChessGame.EMPTY || ChessGame.isWhite(g.board[sq]) != loser) sq = g.kingSquare(loser);
				summon(victim, board, sq);
			}
			return;
		}
		if (mover == null) return;
		if (g.status == ChessGame.Status.STALEMATE && material >= ChessBoardBlockEntity.WINNING) {
			// stalemated the other side from a winning position
			summon(mover, board, g.lastTo);
		}
	}

	/**
	 * chess.com games: the Grandmaster comes when a "gotham" / Levy Rozman account beats you, or when you stalemate
	 * someone from a winning position. Nothing on the board is lasered there (it isn't in the world), only you.
	 */
	public static boolean chessComSummons(String opponentName, boolean youLost, boolean youStalematedThemWinning) {
		String n = opponentName.toLowerCase(Locale.ROOT);
		boolean gotham = n.contains("gotham") || n.contains("levy rozman") || n.contains("levyrozman");
		return (gotham && youLost) || youStalematedThemWinning;
	}

	/** For chess.com games: summon behind {@code player} without a board. */
	public static void summonChessCom(ServerPlayer player) {
		summon(player, null, -1);
	}

	/** The Grandmaster appears behind {@code player}, facing their back; a tick later it lasers {@code square}. */
	public static @Nullable TheGrandmaster summon(ServerPlayer player, @Nullable ChessBoardBlockEntity board, int square) {
		if (!(player.level() instanceof ServerLevel level) || player.isSpectator() || !player.isAlive()) return null;
		if (TheGrandmaster.hunting(level, player.getUUID())) return null;
		ChessBoardBlockEntity.release(player);
		Vec3 look = player.getLookAngle();
		Vec3 back = new Vec3(look.x, 0, look.z);
		back = back.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : back.normalize();
		Vec3 at = player.position().subtract(back.scale(4.0));
		TheGrandmaster gm = new TheGrandmaster(THE_GRANDMASTER, level);
		float yaw = player.getYRot();
		gm.snapTo(at.x, player.getY(), at.z, yaw, 0);
		gm.setYHeadRot(yaw);
		gm.setYBodyRot(yaw);
		gm.hunt(player, board, square);
		level.addFreshEntity(gm);
		return gm;
	}
}
