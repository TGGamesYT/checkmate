package dev.tggamesyt.checkmate.client.render;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * How a possessing player moves, frame by frame, so their piece can lean and trail a light streak like a sliding
 * piece does: the faster they go, the further the piece tips back and the longer the streak.
 */
public final class PossessMotion {
	private static final Map<UUID, PossessMotion> MOTIONS = new HashMap<>();
	/** The streak reaches back this far in time (longer than a slide's: walking is slower than a slide). */
	public static final long STREAK_LAG_NANOS = 110_000_000L;

	private long lastNanos = -1;
	private double lastX, lastZ;
	/** Smoothed speed in squares per second, and the last direction of travel. */
	private float speed;
	public float dirX = 0, dirZ = 1;
	/** Lean in degrees (top trailing), and its rate of change: a damped spring like the slide's. */
	public float lean, leanVel;
	private final ArrayDeque<double[]> trail = new ArrayDeque<>(); // {x, z, nanos}

	public static PossessMotion of(UUID player) {
		return MOTIONS.computeIfAbsent(player, k -> new PossessMotion());
	}

	/** Feeds the player's position (world coordinates) at {@code now}; {@code cell} = square size in blocks. */
	public void update(Vec3 pos, float cell, long now) {
		if (lastNanos < 0 || now - lastNanos > 500_000_000L) {
			lastNanos = now;
			lastX = pos.x;
			lastZ = pos.z;
			trail.clear();
			lean = leanVel = speed = 0;
		}
		if (now == lastNanos) return;
		float dt = (now - lastNanos) / 1.0E9F;
		double dx = pos.x - lastX, dz = pos.z - lastZ;
		float raw = (float) Math.sqrt(dx * dx + dz * dz) / dt / cell;
		float k = 1 - (float) Math.exp(-dt / 0.06F);
		speed += (raw - speed) * k;
		if (dx * dx + dz * dz > 1.0E-8) {
			float len = (float) Math.sqrt(dx * dx + dz * dz);
			dirX += ((float) dx / len - dirX) * Math.min(1, k * 2);
			dirZ += ((float) dz / len - dirZ) * Math.min(1, k * 2);
			float n = (float) Math.sqrt(dirX * dirX + dirZ * dirZ);
			if (n > 1.0E-4F) { dirX /= n; dirZ /= n; }
		}
		float target = BoardRenderer.LEAN_MAX_DEG * (float) Math.tanh(speed / BoardRenderer.PLAYER_LEAN_SPEED_REF);
		for (float t = 0; t < dt; t += 0.001F) {
			float step = Math.min(0.001F, dt - t);
			float acc = BoardRenderer.LEAN_OMEGA * BoardRenderer.LEAN_OMEGA * (target - lean) - 2 * BoardRenderer.LEAN_DAMPING * BoardRenderer.LEAN_OMEGA * leanVel;
			leanVel += acc * step;
			lean += leanVel * step;
		}
		trail.addLast(new double[] {pos.x, pos.z, now});
		while (trail.size() > 2 && now - (long) trail.peekFirst()[2] > STREAK_LAG_NANOS * 2) trail.removeFirst();
		lastNanos = now;
		lastX = pos.x;
		lastZ = pos.z;
	}

	/** Where the player was {@link #STREAK_LAG_NANOS} ago: {x, z}. */
	public double[] tail(long now) {
		long at = now - STREAK_LAG_NANOS;
		double[] prev = null;
		for (double[] p : trail) {
			if (p[2] >= at) {
				if (prev == null) return new double[] {p[0], p[1]};
				double f = (at - prev[2]) / Math.max(1, p[2] - prev[2]);
				return new double[] {prev[0] + (p[0] - prev[0]) * f, prev[1] + (p[1] - prev[1]) * f};
			}
			prev = p;
		}
		return prev == null ? new double[] {lastX, lastZ} : new double[] {prev[0], prev[1]};
	}
}
