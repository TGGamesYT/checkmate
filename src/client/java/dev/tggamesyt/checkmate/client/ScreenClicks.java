package dev.tggamesyt.checkmate.client;

import dev.tggamesyt.checkmate.Checkmate;
import dev.tggamesyt.checkmate.client.render.ScreenRenderer;
import dev.tggamesyt.checkmate.net.Payloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Clicks on a screen's buttons (draw, resign, accept / decline, new game), found where the crosshair hits the display. */
public final class ScreenClicks {
	private ScreenClicks() {}

	/** True if the use click hit a button (and was sent). */
	public static boolean click(BlockHitResult hit) {
		Minecraft mc = Minecraft.getInstance();
		Level level = mc.level;
		if (level == null) return false;
		BlockPos pos = hit.getBlockPos();
		BlockState bs = level.getBlockState(pos);
		Direction dir = hit.getDirection();
		if (!bs.is(Checkmate.CHESS_SCREEN) || dir.getAxis() == Direction.Axis.Y || !ScreenRenderer.shows(level, pos, bs, dir)) return false;
		// the merged display's bottom-left block (as its reader sees it), as the renderer keys it
		Direction right = dir.getCounterClockWise();
		BlockPos origin = pos;
		for (boolean moved = true; moved; ) {
			moved = false;
			if (ScreenRenderer.sameSurface(level, bs, origin.relative(right.getOpposite()), dir)) { origin = origin.relative(right.getOpposite()); moved = true; }
			if (ScreenRenderer.sameSurface(level, bs, origin.below(), dir)) { origin = origin.below(); moved = true; }
		}
		var face = ScreenRenderer.BUTTONS.get(new ScreenRenderer.FaceKey(origin, dir));
		if (face == null || face.buttons().isEmpty()) return false;
		Vec3 at = hit.getLocation();
		double lx = at.x - pos.getX(), lz = at.z - pos.getZ();
		double along = switch (right) {
			case EAST -> lx;
			case WEST -> 1 - lx;
			case SOUTH -> lz;
			default -> 1 - lz;
		};
		BlockPos d = pos.subtract(origin);
		int steps = d.getX() * right.getStepX() + d.getZ() * right.getStepZ();
		double x = steps + along;
		double y = face.height() - (d.getY() + (at.y - pos.getY()));
		for (ScreenRenderer.Button b : face.buttons()) {
			if (x >= b.x0() && x <= b.x1() && y >= b.y0() && y <= b.y1()) {
				ClientPlayNetworking.send(new Payloads.ScreenAction(b.board(), b.white(), b.action()));
				return true;
			}
		}
		return false;
	}
}
