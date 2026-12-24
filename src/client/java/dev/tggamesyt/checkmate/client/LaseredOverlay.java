package dev.tggamesyt.checkmate.client;

import dev.tggamesyt.checkmate.boss.GrandmasterLaser;
import dev.tggamesyt.checkmate.client.render.boss.LaserRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Lasered by the Grandmaster: the laser's end glow fills the screen for the laser's two ticks (as you die). */
public final class LaseredOverlay {
	private LaseredOverlay() {}

	/** Seconds of lasering your own face (front view) it takes to laser yourself; it fades out twice as fast. */
	private static final float SELF_SECONDS = 3;
	private static float exposure, exposureO;

	/** Front view with the laser item firing: the lasered screen fades in; all the way, and you've lasered yourself. */
	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		exposureO = exposure;
		if (mc.player == null) { exposure = exposureO = 0; return; }
		boolean aiming = mc.options.getCameraType() == net.minecraft.client.CameraType.THIRD_PERSON_FRONT && mc.player.isUsingItem()
				&& mc.player.getUseItem().is(dev.tggamesyt.checkmate.boss.Grandmaster.LASER_ITEM) ;
		exposure = Math.clamp(exposure + (aiming ? 1 : -2) / (SELF_SECONDS * 20), 0, 1);
		if (exposure >= 1) {
			net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new dev.tggamesyt.checkmate.net.Payloads.SelfLaser());
			exposure = exposureO = 0;
		}
	}

	/** The laser's tick: its end glow fills the screen. Lasering yourself: the same, fading in. */
	public static void extract(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		float alpha = GrandmasterLaser.isFlashing(mc.player.getId()) ? 1
				: exposureO + (exposure - exposureO) * mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		if (alpha <= 0.001F) return;
		int a = Math.round(alpha * 255);
		int w = g.guiWidth(), h = g.guiHeight();
		// the glow is round: scale it past the screen's corners so its red covers everything
		int size = Math.round(Math.max(w, h) * 1.9F);
		int x = (w - size) / 2, y = (h - size) / 2;
		g.fill(0, 0, w, h, (a << 24) | 0xD0101A);
		g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, LaserRenderer.END, x, y, 0, 0, size, size, size, size, (a << 24) | 0xFFFFFF);
	}
}
