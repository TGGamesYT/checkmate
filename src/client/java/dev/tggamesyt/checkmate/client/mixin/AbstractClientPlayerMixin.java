package dev.tggamesyt.checkmate.client.mixin;

import dev.tggamesyt.checkmate.board.ChessBoardBlockEntity;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The speed-based FOV change ignores the speed a possessed piece gets from its size: a shrunk (or grown) player sees
 * the world with the FOV a normal player would at that speed, not narrowed (or widened) by the scaling.
 */
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin {
	@Redirect(method = "getFieldOfViewModifier", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/player/AbstractClientPlayer;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
	private double checkmate$unscaledSpeed(AbstractClientPlayer self, Holder<Attribute> attribute) {
		double value = self.getAttributeValue(attribute);
		if (attribute != Attributes.MOVEMENT_SPEED) return value;
		AttributeInstance inst = self.getAttribute(attribute);
		var mod = inst == null ? null : inst.getModifier(ChessBoardBlockEntity.POSSESSED_SCALE);
		return mod == null ? value : value / (1 + mod.amount());
	}

	/** Walking bob (first-person hand and view) goes by distance walked: counted in the player's own size. */
	@org.spongepowered.asm.mixin.injection.ModifyVariable(method = "addWalkedDistance", at = @At("HEAD"), argsOnly = true)
	private float checkmate$scaledWalk(float distance) {
		return (float) (distance / ChessBoardBlockEntity.possessScale((AbstractClientPlayer) (Object) this));
	}

	@org.spongepowered.asm.mixin.injection.ModifyArg(method = "updateBob", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/entity/ClientAvatarState;updateBob(F)V"))
	private float checkmate$scaledBob(float bob) {
		double f = ChessBoardBlockEntity.possessScale((AbstractClientPlayer) (Object) this);
		return f == 1.0 ? bob : (float) Math.min(0.1, bob / f);
	}
}
