package dev.tggamesyt.checkmate.client.mixin;

import dev.tggamesyt.checkmate.Checkmate;
import dev.tggamesyt.checkmate.client.Possession;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.tggamesyt.checkmate.board.ChessBoardBlockEntity;
import dev.tggamesyt.checkmate.board.PieceShapes;
import dev.tggamesyt.checkmate.chess.ChessGame;
import dev.tggamesyt.checkmate.client.render.PossessMotion;
import dev.tggamesyt.checkmate.client.render.PossessedPiece;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * A player possessing a piece is drawn as that piece, wherever players are drawn (world, third person, inventory, the
 * screens' avatars); their first-person hands take the piece's colour instead of the skin.
 */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
	private static final Identifier WHITE = Checkmate.id("textures/entity/possessed_white.png");
	private static final Identifier BLACK = Checkmate.id("textures/entity/possessed_black.png");

	@ModifyVariable(method = "submitHand", at = @At("HEAD"), argsOnly = true)
	private Identifier checkmate$pieceSkin(Identifier skin) {
		Boolean white = Possession.localWhite();
		return white == null ? skin : white ? WHITE : BLACK;
	}

	@ModifyVariable(method = "submitHand", at = @At("HEAD"), argsOnly = true)
	private boolean checkmate$noSleeve(boolean hasSleeve) {
		return hasSleeve && Possession.localWhite() == null;
	}

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
	private void checkmate$extractPiece(Avatar entity, AvatarRenderState state, float partialTicks, CallbackInfo ci) {
		PossessedPiece.Data d = ((PossessedPiece) state).checkmate$piece();
		d.active = false;
		d.streak = false;
		if (!(entity instanceof Player player)) return;
		ChessBoardBlockEntity be = Possession.boardOf(player.getUUID(), player.level());
		if (be == null || be.layout() == null) return;
		var l = be.layout();
		ChessGame g = be.game();
		int sq = be.possessSquare();
		int piece = g.board[sq];
		if (piece == ChessGame.EMPTY || Checkmate.PIECES[piece] == null) return;
		if (g.inCheck(ChessGame.isWhite(piece)) && sq == g.kingSquare(ChessGame.isWhite(piece))) piece = ChessGame.isWhite(piece) ? 7 : 15;
		Minecraft.getInstance().getItemModelResolver().updateForTopItem(d.item, new ItemStack(Checkmate.PIECES[piece]), ItemDisplayContext.NONE, player.level(), null, 0);
		d.active = true;
		d.cell = l.cell();
		d.yaw = PieceShapes.facing(l.white(), ChessGame.isWhite(piece == 7 ? ChessGame.KING : piece));
		long now = System.nanoTime();
		Vec3 pos = player.getPosition(partialTicks);
		PossessMotion m = PossessMotion.of(player.getUUID());
		m.update(pos, d.cell, now);
		d.lean = m.lean;
		d.dirX = m.dirX;
		d.dirZ = m.dirZ;
		double surface = l.anchor().getY() + l.surface();
		if (Math.abs(pos.y - surface) < 0.3) {
			double[] tail = m.tail(now);
			d.streak = true;
			d.tailX = (float) (tail[0] - pos.x);
			d.tailZ = (float) (tail[1] - pos.z);
			d.streakY = (float) (surface - pos.y);
		}
		state.shadowRadius = 0;
	}
}
