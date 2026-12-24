package dev.tggamesyt.checkmate.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.tggamesyt.checkmate.client.render.BoardRenderer;
import dev.tggamesyt.checkmate.client.render.PossessedPiece;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Players possessing a piece: the piece (leaning, with its light streak) instead of the player model. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At("HEAD"), cancellable = true)
	private void checkmate$submitPiece(LivingEntityRenderState state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera, CallbackInfo ci) {
		if (!(state instanceof PossessedPiece pp)) return;
		if (!pp.checkmate$piece().active) return;
		BoardRenderer.submitPossessed(pp.checkmate$piece(), pose, out);
		ci.cancel();
	}
}
