package dev.tggamesyt.checkmate.boss;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A laser, from both eyes of its source (the Grandmaster, or a player holding its laser) to one point, shown for
 * {@link #FLASH_TICKS}. Only drawn; whatever it hits is dealt with when it's fired. A "doom" laser ends on a player
 * (the one that kills them): during its flash their screen is all laser. A beam fight's laser stays until the fight ends.
 */
public class GrandmasterLaser extends Entity {
	private static final EntityDataAccessor<Integer> SOURCE = SynchedEntityData.defineId(GrandmasterLaser.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> TARGET_ENTITY = SynchedEntityData.defineId(GrandmasterLaser.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Vector3fc> TARGET = SynchedEntityData.defineId(GrandmasterLaser.class, EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Integer> BEAM_TICKS = SynchedEntityData.defineId(GrandmasterLaser.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DOOM = SynchedEntityData.defineId(GrandmasterLaser.class, EntityDataSerializers.BOOLEAN);
	/** A beam fight: where the beams meet (0 = at the target .. 1 = at the source), -1 = none; and when it started. */
	private static final EntityDataAccessor<Float> CLASH = SynchedEntityData.defineId(GrandmasterLaser.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> CLASH_START = SynchedEntityData.defineId(GrandmasterLaser.class, EntityDataSerializers.INT);

	/** Every laser shows for one tick, then it's gone. */
	public static final int FLASH_TICKS = 1;
	/** The laser that lasers a player shows a little longer, so they see it hit them. */
	public static final int DOOM_FLASH_TICKS = 2;

	/** Client side: entity id of each lasered player, to the laser that hit them. */
	public static final Map<Integer, GrandmasterLaser> DOOMED = new ConcurrentHashMap<>();

	public GrandmasterLaser(EntityType<? extends GrandmasterLaser> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	/** Fires a laser from {@code source}'s eyes to {@code to} (or to {@code target}'s eyes, following them). */
	public static GrandmasterLaser fire(ServerLevel level, Entity source, Vec3 to, @Nullable Entity target, int beamTicks, boolean doom) {
		GrandmasterLaser l = new GrandmasterLaser(Grandmaster.LASER, level);
		l.setPos(source.getEyePosition());
		l.entityData.set(SOURCE, source.getId());
		l.entityData.set(TARGET_ENTITY, target == null ? -1 : target.getId());
		l.entityData.set(TARGET, new Vector3f((float) to.x, (float) to.y, (float) to.z));
		l.entityData.set(BEAM_TICKS, beamTicks);
		l.entityData.set(DOOM, doom);
		level.addFreshEntity(l);
		return l;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(SOURCE, -1);
		builder.define(TARGET_ENTITY, -1);
		builder.define(TARGET, new Vector3f());
		builder.define(BEAM_TICKS, 10);
		builder.define(DOOM, false);
		builder.define(CLASH, -1.0F);
		builder.define(CLASH_START, 0);
	}

	public int sourceId() { return entityData.get(SOURCE); }
	public int targetEntityId() { return entityData.get(TARGET_ENTITY); }
	public Vec3 target() {
		Vector3fc v = entityData.get(TARGET);
		return new Vec3(v.x(), v.y(), v.z());
	}
	public int beamTicks() { return entityData.get(BEAM_TICKS); }
	public boolean doom() { return entityData.get(DOOM); }
	public float clash() { return entityData.get(CLASH); }
	/** Ticks the beam fight has been going on. */
	public int clashAge() { return tickCount - entityData.get(CLASH_START); }
	public void setClash(float at) { entityData.set(CLASH, at); }
	public void startClash(float at) {
		entityData.set(CLASH_START, tickCount);
		entityData.set(CLASH, at);
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide()) {
			if (doom() && targetEntityId() >= 0) DOOMED.put(targetEntityId(), this);
			return;
		}
		// a plain laser fades by itself; a doom laser is taken away by the Grandmaster (this is only a backstop)
		if (tickCount > (clash() >= 0 ? 20 * 60 : beamTicks() + 2)) discard(); // a beam fight's laser is taken away by the Grandmaster
	}

	@Override
	public void onClientRemoval() {
		super.onClientRemoval();
		DOOMED.values().removeIf(l -> l == this);
	}

	/** Client side: the entity with this id is being hit by its laser right now (its tick of laser). */
	public static boolean isFlashing(int entityId) {
		GrandmasterLaser l = DOOMED.get(entityId);
		return l != null && !l.isRemoved() && l.flashing();
	}

	/** Client side: this laser is still showing. */
	public boolean flashing() {
		return tickCount < beamTicks();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false;
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 256 * 256;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
