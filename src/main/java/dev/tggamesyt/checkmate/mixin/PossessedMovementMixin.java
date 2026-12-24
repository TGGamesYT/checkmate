package dev.tggamesyt.checkmate.mixin;

import dev.tggamesyt.checkmate.board.ChessBoardBlockEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The sprint-jump push is a fixed 0.2 blocks; scaled with a possessed piece's size so a small player isn't flung. */
@Mixin(LivingEntity.class)
public abstract class PossessedMovementMixin {
	@ModifyArg(method = "jumpFromGround", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/LivingEntity;addDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
	private Vec3 checkmate$scaledSprintJump(Vec3 push) {
		double f = ChessBoardBlockEntity.possessScale((LivingEntity) (Object) this);
		return f == 1.0 ? push : push.scale(f);
	}
}
