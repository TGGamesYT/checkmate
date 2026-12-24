package dev.tggamesyt.checkmate.client.render.boss;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.tggamesyt.checkmate.Checkmate;
import dev.tggamesyt.checkmate.boss.GrandmasterLaser;
import dev.tggamesyt.checkmate.boss.TheGrandmaster;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Draws a laser: a glow at each eye (flat, always facing you), a beam from each eye to the end point (a ribbon facing
 * you, the beam texture stretched along it) and a glow where both beams meet. Unlit: the textures' own colours. The
 * glows show over the Grandmaster and the pieces, and the beams over the glows.
 */
public class LaserRenderer extends EntityRenderer<GrandmasterLaser, LaserRenderState> {
	public static final Identifier BEAM = Checkmate.id("textures/entity/grandmaster/beam.png");
	public static final Identifier START = Checkmate.id("textures/entity/grandmaster/start.png");
	public static final Identifier END = Checkmate.id("textures/entity/grandmaster/end.png");
	private static final int FULL_BRIGHT = 0xF000F0;

	public LaserRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public LaserRenderState createRenderState() {
		return new LaserRenderState();
	}

	@Override
	public boolean shouldRender(GrandmasterLaser entity, Frustum culler, double camX, double camY, double camZ, float partialTicks) {
		return true;
	}

	@Override
	public void extractRenderState(GrandmasterLaser laser, LaserRenderState s, float pt) {
		super.extractRenderState(laser, s, pt);
		s.visible = false;
		s.clash = laser.clash() >= 0;
		if (!laser.flashing() && !s.clash) return;
		Entity src = laser.level().getEntity(laser.sourceId());
		if (src == null) return;
		Vec3 end = laser.target();
		if (laser.targetEntityId() >= 0) {
			Entity t = laser.level().getEntity(laser.targetEntityId());
			if (t != null) end = t.getEyePosition(pt);
		}
		Vec3 base = new Vec3(s.x, s.y, s.z);
		Vec3[] eyes;
		Minecraft mc = Minecraft.getInstance();
		if (src instanceof TheGrandmaster gm) {
			eyes = grandmasterEyes(gm, pt);
			s.width = 0.3F;
			s.startSize = 0.8F;
			s.endSize = 1.4F;
		} else {
			float scale = src instanceof LivingEntity le ? le.getScale() : 1.0F;
			boolean firstPerson = src == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
			eyes = playerEyes(src, pt, scale, firstPerson);
			s.width = 0.1F * scale;
			s.startSize = firstPerson ? 0 : 0.3F * scale;
			s.endSize = 0.8F;
		}
		if (s.clash && laser.targetEntityId() >= 0 && laser.level().getEntity(laser.targetEntityId()) instanceof LivingEntity t) {
			// a beam fight: both lasers meet between them, the glow there swelling and throbbing the longer it goes on
			float tScale = t.getScale();
			boolean tFirst = t == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
			Vec3[] back = playerEyes(t, pt, tScale, tFirst);
			Vec3 mid = eyes[0].add(eyes[1]).scale(0.5), theirs = back[0].add(back[1]).scale(0.5);
			end = theirs.lerp(mid, laser.clash());
			s.backA = back[0].subtract(base);
			s.backB = back[1].subtract(base);
			s.backWidth = 0.1F * tScale;
			s.backStartSize = tFirst ? 0 : 0.3F * tScale;
			float age = laser.clashAge() + pt;
			s.endSize = 1.4F + Math.min(3.0F, age / 20 * 0.5F) + 0.25F * Mth.sin(age * 0.9F);
		}
		s.eyeA = eyes[0].subtract(base);
		s.eyeB = eyes[1].subtract(base);
		s.end = end.subtract(base);
		s.alpha = 1.0F;
		s.visible = true;
	}

	/** The middle of each lens of the Grandmaster's glasses, in the world. */
	public static Vec3[] grandmasterEyes(TheGrandmaster gm, float pt) {
		float yaw = Mth.rotLerp(pt, gm.yBodyRotO, gm.yBodyRot);
		float scale = gm.getScale();
		float bob = GrandmasterModel.bob(gm.tickCount + pt);
		Vec3 pos = gm.getPosition(pt);
		Vec3[] out = new Vec3[2];
		for (int i = 0; i < 2; i++) {
			float mx = (i == 0 ? -1 : 1) * GrandmasterModel.EYE_X, my = GrandmasterModel.EYE_Y - bob, mz = GrandmasterModel.EYE_Z;
			// model space to the entity's: what LivingEntityRenderer does (flip x and y, lift by 1.501, turn by the body)
			Vector3f v = new Vector3f(-mx / 16F, 1.501F - my / 16F, mz / 16F).mul(scale).rotateY((180.0F - yaw) * Mth.DEG_TO_RAD);
			out[i] = pos.add(v.x, v.y, v.z);
		}
		return out;
	}

	private static Vec3[] playerEyes(Entity p, float pt, float scale, boolean firstPerson) {
		float yaw = p.getViewYRot(pt) * Mth.DEG_TO_RAD, pitch = p.getViewXRot(pt) * Mth.DEG_TO_RAD;
		Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
		Vec3 look = p.getViewVector(pt);
		if (firstPerson) {
			// start a little ahead and below the eyes so the beams don't fill the view
			Vec3 at = p.getEyePosition(pt).add(look.scale(0.4 * scale)).add(0, -0.15 * scale, 0);
			double half = 0.09 * scale;
			return new Vec3[] {at.add(right.scale(-half)), at.add(right.scale(half))};
		}
		// on the skin's face: the head turns about the neck (the player model is drawn at 15/16 size), the eyes sit
		// 3.5 px above the neck, 2 px either side of the middle, on the face 4 px ahead
		Vec3 up = new Vec3(-Mth.sin(yaw) * Mth.sin(pitch), Mth.cos(pitch), Mth.cos(yaw) * Mth.sin(pitch));
		double px = 0.9375 / 16 * scale;
		boolean crouching = p instanceof LivingEntity le && le.isCrouching();
		Vec3 neck = p.getPosition(pt).add(0, (crouching ? 24 - 4.2 : 24) * px, 0);
		Vec3 face = neck.add(up.scale(3.5 * px)).add(look.scale(4.3 * px));
		return new Vec3[] {face.add(right.scale(-2 * px)), face.add(right.scale(2 * px))};
	}

	/** How far the glows and beam ends are pulled towards the camera, so the head or piece they sit in can't hide them. */
	private static final double START_PULL = 0.4, END_PULL = 1.0;

	@Override
	public void submit(LaserRenderState s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		if (!s.visible) return;
		int color = ARGB.color(Math.round(s.alpha * 255), 255, 255, 255);
		Vec3 cam = camera.pos.subtract(s.x, s.y, s.z);
		Vector3f r = camera.orientation.transform(new Vector3f(1, 0, 0)), u = camera.orientation.transform(new Vector3f(0, 1, 0));
		Vec3 right = new Vec3(r.x, r.y, r.z), up = new Vec3(u.x, u.y, u.z);
		// drawn after everything else: the glows over the Grandmaster and the pieces, the beams over the glows
		var glows = out.order(1);
		var beams = out.order(2);
		if (s.startSize > 0) {
			sprite(pose, glows, START, s.eyeA, s.startSize, right, up, cam, START_PULL, color);
			sprite(pose, glows, START, s.eyeB, s.startSize, right, up, cam, START_PULL, color);
		}
		sprite(pose, glows, END, s.end, s.endSize, right, up, cam, END_PULL, color);
		// unlit and full bright: the textures' own colours, whatever the light or the angle
		RenderType beam = RenderTypes.eyes(BEAM);
		for (Vec3 eye : new Vec3[] {s.eyeA, s.eyeB}) {
			Vec3 from = eye, to = s.end;
			beams.submitCustomGeometry(pose, beam, (p, b) -> ribbon(p, b, from, to, s.width, cam, color));
		}
		if (s.clash) {
			if (s.backStartSize > 0) {
				sprite(pose, glows, START, s.backA, s.backStartSize, right, up, cam, START_PULL, color);
				sprite(pose, glows, START, s.backB, s.backStartSize, right, up, cam, START_PULL, color);
			}
			for (Vec3 eye : new Vec3[] {s.backA, s.backB}) {
				Vec3 from = eye, to = s.end;
				beams.submitCustomGeometry(pose, beam, (p, b) -> ribbon(p, b, from, to, s.backWidth, cam, color));
			}
		}
	}

	/**
	 * Moves {@code v} towards the camera along the line of sight by {@code by} (never past it): it stays exactly where it
	 * is on screen, only in front of what's around it.
	 */
	private static Vec3 pull(Vec3 v, Vec3 cam, double by) {
		Vec3 to = cam.subtract(v);
		double d = to.length();
		if (d < 1.0E-4) return v;
		return v.add(to.scale(Math.min(by, Math.max(0, d - 0.1)) / d));
	}

	/** A flat glow at {@code at}, facing the camera. */
	private static void sprite(PoseStack pose, OrderedSubmitNodeCollector out, Identifier texture, Vec3 at, float size, Vec3 right, Vec3 up,
			Vec3 cam, double pullBy, int color) {
		Vec3 rr = right.scale(size / 2), uu = up.scale(size / 2);
		Vec3 v0 = pull(at.subtract(rr).subtract(uu), cam, pullBy), v1 = pull(at.add(rr).subtract(uu), cam, pullBy);
		Vec3 v2 = pull(at.add(rr).add(uu), cam, pullBy), v3 = pull(at.subtract(rr).add(uu), cam, pullBy);
		out.submitCustomGeometry(pose, RenderTypes.eyes(texture), (p, b) -> quad(b, p, v0, v1, v2, v3, color));
	}

	/** The beam from {@code a} to {@code b}: one quad turned to face the camera, the texture stretched along it. */
	private static void ribbon(PoseStack.Pose p, VertexConsumer buf, Vec3 a, Vec3 b, float width, Vec3 cam, int color) {
		Vec3 axis = b.subtract(a);
		if (axis.lengthSqr() < 1.0E-8) return;
		Vec3 side = axis.cross(cam.subtract(a.add(b).scale(0.5)));
		if (side.lengthSqr() < 1.0E-8) side = axis.cross(new Vec3(0, 1, 0));
		if (side.lengthSqr() < 1.0E-8) side = new Vec3(1, 0, 0);
		side = side.normalize().scale(width / 2);
		// pulled a bit further than the glows at each end so it stays in front of them too
		double atA = START_PULL + 0.05, atB = END_PULL + 0.05;
		quad(buf, p, pull(a.subtract(side), cam, atA), pull(b.subtract(side), cam, atB), pull(b.add(side), cam, atB), pull(a.add(side), cam, atA), color);
	}

	/** Both windings: the glow type culls back faces. */
	private static void quad(VertexConsumer buf, PoseStack.Pose p, Vec3 v0, Vec3 v1, Vec3 v2, Vec3 v3, int color) {
		vertex(buf, p, v0, 0, 1, color);
		vertex(buf, p, v1, 1, 1, color);
		vertex(buf, p, v2, 1, 0, color);
		vertex(buf, p, v3, 0, 0, color);
		vertex(buf, p, v3, 0, 0, color);
		vertex(buf, p, v2, 1, 0, color);
		vertex(buf, p, v1, 1, 1, color);
		vertex(buf, p, v0, 0, 1, color);
	}

	private static void vertex(VertexConsumer buf, PoseStack.Pose p, Vec3 v, float u, float w, int color) {
		vertex(buf, p, (float) v.x, (float) v.y, (float) v.z, u, w, color);
	}

	private static void vertex(VertexConsumer buf, PoseStack.Pose p, float x, float y, float z, float u, float v, int color) {
		buf.addVertex(p, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(p, 0, 1, 0);
	}
}
