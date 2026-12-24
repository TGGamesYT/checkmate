package dev.tggamesyt.checkmate.client.mixin;

import dev.tggamesyt.checkmate.client.BoardInput;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Routes clicks on a board to {@link BoardInput} instead of placing / breaking blocks. */
@Mixin(Minecraft.class)
public abstract class MinecraftInputMixin {
	@Shadow private int rightClickDelay;

	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void checkmate$use(CallbackInfo ci) {
		if (BoardInput.onUse()) {
			rightClickDelay = 4;
			ci.cancel();
		}
	}

	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void checkmate$attack(CallbackInfoReturnable<Boolean> cir) {
		if (BoardInput.onAttackStart()) cir.setReturnValue(false);
	}

	@Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
	private void checkmate$continueAttack(boolean down, CallbackInfo ci) {
		if (down && BoardInput.blocksContinueAttack()) ci.cancel();
	}
}
