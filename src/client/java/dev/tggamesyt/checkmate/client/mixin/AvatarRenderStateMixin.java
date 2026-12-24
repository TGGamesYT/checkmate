package dev.tggamesyt.checkmate.client.mixin;

import dev.tggamesyt.checkmate.client.render.PossessedPiece;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AvatarRenderState.class)
public abstract class AvatarRenderStateMixin implements PossessedPiece {
	@Unique private final PossessedPiece.Data checkmate$data = new PossessedPiece.Data();

	@Override
	public PossessedPiece.Data checkmate$piece() {
		return checkmate$data;
	}
}
