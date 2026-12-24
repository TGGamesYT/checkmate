package dev.tggamesyt.checkmate.client.render.boss;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.phys.Vec3;

public class LaserRenderState extends EntityRenderState {
	public boolean visible;
	public float alpha;
	/** Beam width, size of the glow at each eye (0 = none) and at the end, in blocks. */
	public float width, startSize, endSize;
	/** Both eyes and the end point, relative to the entity's position. */
	public Vec3 eyeA = Vec3.ZERO, eyeB = Vec3.ZERO, end = Vec3.ZERO;
	/** A beam fight: the lasered player's beams from their eyes back to the end point (where the beams meet). */
	public boolean clash;
	public Vec3 backA = Vec3.ZERO, backB = Vec3.ZERO;
	public float backWidth, backStartSize;
}
