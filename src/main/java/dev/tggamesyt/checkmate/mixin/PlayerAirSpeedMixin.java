package dev.tggamesyt.checkmate.mixin;

import dev.tggamesyt.checkmate.board.ChessBoardBlockEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A player's steering in the air is a fixed speed; scaled with a possessed piece's size, like their walking speed. */
@Mixin(Player.class)
public abstract class PlayerAirSpeedMixin {
	@Inject(method = "getFlyingSpeed", at = @At("RETURN"), cancellable = true)
	private void checkmate$scaledAirSpeed(CallbackInfoReturnable<Float> cir) {
		double f = ChessBoardBlockEntity.possessScale((Player) (Object) this);
		if (f != 1.0) cir.setReturnValue((float) (cir.getReturnValueF() * f));
	}
}
