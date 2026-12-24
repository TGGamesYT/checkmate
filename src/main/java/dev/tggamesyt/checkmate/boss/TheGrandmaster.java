package dev.tggamesyt.checkmate.boss;

import dev.tggamesyt.checkmate.board.ChessBoardBlockEntity;
import dev.tggamesyt.checkmate.chess.ChessGame;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The boss. It hunts one player: a tick after appearing it lasers the piece they last moved, eight seconds later
 * them (or a second after they look at it, if that's sooner): they "did not survive chess", there and then. Then it
 * lasers every piece left on the board, one by one; after that, like a creaking, it stays while any player looks at it
 * and is gone as soon as nobody does. Hit it and it lasers you as well, creative or not.
 * Laser it with its own laser and it lasers back: a beam fight (see {@link #laseredBy}); win that and it dies and drops
 * its laser. One summoned by hand (/summon) hunts nobody: it stays, watches the nearest player and only lasers whoever
 * hits it.
 */
public class TheGrandmaster extends Mob {
	/** Ticks from appearing to lasering the player, at the latest. */
	public static final int DOOM_AT = 1 + 8 * 20;
	/** Look at it and it lasers you this many ticks later (if that's sooner). */
	public static final int DOOM_AFTER_LOOK = 20;
	/** Ticks between lasering the board's pieces, one by one, after the player. */
	public static final int SWEEP_EVERY = 4;

	public final AnimationState idle = new AnimationState();

	private @Nullable UUID target;
	private @Nullable BlockPos board;
	private int firstSquare = -1;
	private int age;
	private final List<Integer> sweep = new ArrayList<>();
	private int nextSweep;
	/** When it lasers its player: eight seconds in, or a second after they look at it, whichever comes first. */
	private int doomAt = DOOM_AT;

	// the beam fight: who it's fighting, where the beams meet (0 = at the player .. 1 = at the Grandmaster), the laser
	// drawing it, and when the player's laser last hit it
	private @Nullable UUID clashWith;
	private float clash;
	private int lastHit;
	private @Nullable GrandmasterLaser clashLaser;
	/** Chunks it keeps loaded while it sweeps the board (its player is dead and may have been the last one around). */
	private final List<Long> forced = new ArrayList<>();
	/** Each tick the player's laser hits it pushes the meeting point this much towards it. */
	private static final float CLASH_PUSH = 0.022F;
	/** It pushes back this much a tick on average, in surges (so the meeting point sways), a bit less than the player. */
	private static final float CLASH_PULL = 0.0175F, CLASH_SURGE = 0.011F;
	/** The player's laser off it for this many ticks: its laser gets through. */
	private static final int CLASH_GIVE_UP = 8;

	public TheGrandmaster(EntityType<? extends TheGrandmaster> type, Level level) {
		super(type, level);
		this.setNoGravity(true);
		this.setNoAi(true);
		this.setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 200.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.ARMOR, 4.0);
	}

	/** Whether a Grandmaster in {@code level} is already after {@code player}. */
	public static boolean hunting(ServerLevel level, UUID player) {
		for (TheGrandmaster gm : level.getEntities(Grandmaster.THE_GRANDMASTER, e -> e.isAlive())) {
			if (player.equals(gm.target) || player.equals(gm.clashWith)) return true;
		}
		return false;
	}

	void hunt(ServerPlayer player, @Nullable ChessBoardBlockEntity board, int square) {
		this.target = player.getUUID();
		this.board = board == null ? null : board.getBlockPos();
		this.firstSquare = square;
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide()) {
			idle.startIfStopped(tickCount);
			return;
		}
		ServerLevel level = (ServerLevel) level();
		if (isDeadOrDying()) {
			endClash();
			return;
		}
		age++;
		tickClash(level);
		if (!isAlive()) return;
		if (target == null) {
			// summoned by hand (or loaded from a save): hunts nobody, watches the nearest player, lasers whoever hits it
			ServerPlayer fighting = clashPlayer(level);
			var near = fighting != null ? fighting : level.getNearestPlayer(this, 32);
			if (near != null) lookAt(near.position());
			return;
		}
		ServerPlayer victim = level.getServer().getPlayerList().getPlayer(target);
		if (victim != null && victim.level() == level) lookAt(victim.position());

		if (age == 1 && firstSquare >= 0) laserSquare(level, firstSquare);
		if (age < doomAt && victim != null && doomAt == DOOM_AT && seenBy(victim)) doomAt = Math.min(DOOM_AT, age + DOOM_AFTER_LOOK);
		if (age < doomAt && clashWith == null && (victim == null || !victim.isAlive() || victim.level() != level)) {
			discard();
			return;
		}
		if (age == doomAt) {
			ChessBoardBlockEntity be = board();
			if (be != null) {
				for (int sq = 0; sq < 64; sq++) if (be.game().board[sq] != ChessGame.EMPTY) sweep.add(sq);
			}
			nextSweep = age + 10;
			if (!sweep.isEmpty()) {
				keepLoaded(level, blockPosition());
				keepLoaded(level, board);
			}
		}
		// its player: lasered at doomAt (unless they're fighting it off right now; then the fight decides)
		if (age >= doomAt && victim != null && victim.isAlive() && victim.level() == level && !victim.getUUID().equals(clashWith)) {
			laserDead(level, victim);
		}
		if (!sweep.isEmpty() && age >= nextSweep) {
			laserSquare(level, sweep.removeFirst());
			nextSweep = age + SWEEP_EVERY;
		}
		// done: like a creaking, it stays while anyone looks at it, and is gone the moment nobody does
		if (age > doomAt && sweep.isEmpty() && clashWith == null && !watched(level)) discard();
	}

	/** Lasers a player: they don't survive chess. */
	private void laserDead(ServerLevel level, ServerPlayer p) {
		ChessBoardBlockEntity.release(p);
		GrandmasterLaser.fire(level, this, p.getEyePosition(), p, GrandmasterLaser.DOOM_FLASH_TICKS, true);
		Grandmaster.playLaser(level, p.getEyePosition());
		p.hurtServer(level, Grandmaster.chessDamage(level, null), Float.MAX_VALUE);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		boolean hurt = super.hurtServer(level, source, damage);
		// hit it and it lasers you, creative or not
		if (isAlive() && source.getEntity() instanceof ServerPlayer attacker && !attacker.isSpectator()) {
			lookAt(attacker.position());
			if (attacker.getUUID().equals(clashWith)) endClash();
			laserDead(level, attacker);
		}
		return hurt;
	}

	@Override
	protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
		super.dropCustomDeathLoot(level, source, killedByPlayer);
		spawnAtLocation(level, new ItemStack(Grandmaster.LASER_ITEM));
	}

	private void keepLoaded(ServerLevel level, BlockPos pos) {
		long chunk = net.minecraft.world.level.ChunkPos.pack(pos);
		if (forced.contains(chunk) || level.getForceLoadedChunks().contains(chunk)) return;
		level.setChunkForced(pos.getX() >> 4, pos.getZ() >> 4, true);
		forced.add(chunk);
	}

	@Override
	public void remove(RemovalReason reason) {
		endClash();
		if (level() instanceof ServerLevel level) {
			for (long chunk : forced) level.setChunkForced(net.minecraft.world.level.ChunkPos.getX(chunk), net.minecraft.world.level.ChunkPos.getZ(chunk), false);
			forced.clear();
		}
		// unloaded mid-sweep (its player died and was the last one around): the rest of the board is lasered at once
		if (!level().isClientSide() && !sweep.isEmpty()) {
			ChessBoardBlockEntity be = board();
			if (be != null) for (int sq : sweep) be.vaporize(sq);
			sweep.clear();
		}
		super.remove(reason);
	}

	/** A hunting one is gone with its hunt: never saved (only one summoned by hand stays). */
	@Override
	public boolean shouldBeSaved() {
		return target == null && super.shouldBeSaved();
	}

	/**
	 * {@code p}'s laser (the item) hit it: it lasers back, and the two beams meet between them. Every tick the player
	 * keeps their laser on it pushes the meeting point towards it; it pushes back in surges, a little weaker on average.
	 * Meeting point at the Grandmaster: it's lasered and dies. At the player, or their laser off it for a moment: the
	 * player is lasered.
	 */
	public void laseredBy(ServerLevel level, ServerPlayer p) {
		if (!isAlive() || p.isSpectator()) return;
		if (clashWith != null && !clashWith.equals(p.getUUID())) {
			// already fighting someone else: this one is simply lasered
			lookAt(p.position());
			laserDead(level, p);
			return;
		}
		if (clashWith == null) {
			clashWith = p.getUUID();
			clash = 0.5F;
			lookAt(p.position());
			clashLaser = GrandmasterLaser.fire(level, this, p.getEyePosition(), p, 1, false);
			clashLaser.startClash(clash);
			Grandmaster.playLaser(level, getEyePosition());
		} else {
			clash += CLASH_PUSH;
		}
		lastHit = age;
		if (clash >= 1) {
			// pushed all the way: it's lasered itself
			endClash();
			GrandmasterLaser.fire(level, p, getEyePosition(), null, GrandmasterLaser.DOOM_FLASH_TICKS, false);
			Grandmaster.playLaser(level, getEyePosition());
			hurtServer(level, Grandmaster.chessDamage(level, p), Float.MAX_VALUE);
			if (isAlive()) kill(level);
			return;
		}
		if (clashLaser != null) clashLaser.setClash(clash);
	}

	private @Nullable ServerPlayer clashPlayer(ServerLevel level) {
		return clashWith == null ? null : level.getServer().getPlayerList().getPlayer(clashWith);
	}

	private void tickClash(ServerLevel level) {
		if (clashWith == null) return;
		ServerPlayer p = clashPlayer(level);
		if (p == null || !p.isAlive() || p.level() != level) {
			endClash();
			return;
		}
		lookAt(p.position());
		clash -= CLASH_PULL + CLASH_SURGE * Mth.sin(age * 0.12F);
		if (clash <= 0 || age - lastHit > CLASH_GIVE_UP) {
			// its laser got through
			endClash();
			laserDead(level, p);
			return;
		}
		if (clashLaser != null) clashLaser.setClash(clash);
		if (age % 3 == 0) {
			Vec3 meet = p.getEyePosition().lerp(getEyePosition(), clash);
			level.playSound(null, meet.x, meet.y, meet.z, Grandmaster.LASER_SOUND, net.minecraft.sounds.SoundSource.HOSTILE, 1.5F, 0.7F + clash * 0.8F);
		}
	}

	private void endClash() {
		clashWith = null;
		if (clashLaser != null) clashLaser.discard();
		clashLaser = null;
	}

	/** Some player around (alive, not spectating) is looking at it. */
	private boolean watched(ServerLevel level) {
		for (ServerPlayer p : level.players()) {
			if (p.isAlive() && !p.isSpectator() && p.distanceToSqr(this) < 96 * 96 && seenBy(p)) return true;
		}
		return false;
	}

	/** {@code p} is looking at it: their line of sight hits its body or passes within 10 degrees of its face, nothing in between. */
	private boolean seenBy(ServerPlayer p) {
		if (p.level() != level()) return false;
		Vec3 eye = p.getEyePosition(), view = p.getViewVector(1.0F);
		var box = getBoundingBox().inflate(0.5);
		boolean aimed = box.contains(eye) || box.clip(eye, eye.add(view.scale(96))).isPresent();
		if (!aimed) {
			Vec3 toFace = getEyePosition().subtract(eye);
			aimed = toFace.lengthSqr() > 1.0E-4 && view.dot(toFace.normalize()) > Math.cos(Math.toRadians(10));
		}
		return aimed && p.hasLineOfSight(this);
	}

	private void lookAt(Vec3 at) {
		double dx = at.x - getX(), dz = at.z - getZ();
		if (dx * dx + dz * dz < 1.0E-4) return;
		float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
		setYRot(yaw);
		setYHeadRot(yaw);
		setYBodyRot(yaw);
	}

	private @Nullable ChessBoardBlockEntity board() {
		return board != null && level().getBlockEntity(board) instanceof ChessBoardBlockEntity be && be.layout() != null ? be : null;
	}

	/** Lasers the piece on {@code sq} of our board: it's gone right as the laser hits. */
	private void laserSquare(ServerLevel level, int sq) {
		ChessBoardBlockEntity be = board();
		if (be == null || be.game().board[sq] == ChessGame.EMPTY) return;
		Vec3 at = be.squareCenter(sq).add(0, be.layout().cell() * 0.5, 0);
		GrandmasterLaser.fire(level, this, at, null, GrandmasterLaser.FLASH_TICKS, false);
		be.vaporize(sq);
		Grandmaster.playLaser(level, at);
	}

	@Override
	public boolean removeWhenFarAway(double distSqr) {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void doPush(net.minecraft.world.entity.Entity entity) {
	}

	@Override
	public boolean causeFallDamage(double fallDistance, float damageModifier, DamageSource source) {
		return false;
	}
}
