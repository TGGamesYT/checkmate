package dev.tggamesyt.checkmate.client;

import dev.tggamesyt.checkmate.Checkmate;
import dev.tggamesyt.checkmate.board.BoardLayout;
import dev.tggamesyt.checkmate.board.ChessBoardBlockEntity;
import dev.tggamesyt.checkmate.chess.ChessGame;
import dev.tggamesyt.checkmate.client.render.BoardRenderer;
import dev.tggamesyt.checkmate.client.render.ScreenRenderer;
import dev.tggamesyt.checkmate.client.sound.ChessSounds;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.WritableRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class CheckmateClient implements ClientModInitializer {
	@Override
	@SuppressWarnings("unchecked")
	public void onInitializeClient() {
		var registry = (WritableRegistry<BlockEntityRendererProvider<?, ?>>) BuiltInClientRegistries.BLOCK_ENTITY_RENDERER;
		BlockEntityRenderers.register(registry, Checkmate.CHESS_BOARD_BLOCK_ENTITY, BoardRenderer::new);
		BlockEntityRenderers.register(registry, Checkmate.CHESS_SCREEN_BLOCK_ENTITY, ScreenRenderer::new);
		// the Grandmaster
		var entities = (WritableRegistry<net.minecraft.client.renderer.entity.EntityRendererProvider<?>>) BuiltInClientRegistries.ENTITY_RENDERER;
		net.minecraft.client.renderer.entity.EntityRenderers.register(entities, dev.tggamesyt.checkmate.boss.Grandmaster.THE_GRANDMASTER,
				dev.tggamesyt.checkmate.client.render.boss.GrandmasterRenderer::new);
		net.minecraft.client.renderer.entity.EntityRenderers.register(entities, dev.tggamesyt.checkmate.boss.Grandmaster.LASER,
				dev.tggamesyt.checkmate.client.render.boss.LaserRenderer::new);
		net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(
				dev.tggamesyt.checkmate.client.render.boss.GrandmasterModel.LAYER_LOCATION,
				dev.tggamesyt.checkmate.client.render.boss.GrandmasterModel::createBodyLayer);
		net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(Checkmate.id("lasered"), LaseredOverlay::extract);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			BoardInput.tick();
			LaseredOverlay.tick();
			clockTick(mc);
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
			ClientBoardState.clearAll();
			dev.tggamesyt.checkmate.boss.GrandmasterLaser.DOOMED.clear();
		});
		ChessBoardBlockEntity.clientUpdated = CheckmateClient::onBoardUpdate;
		// chess.com's sounds come from their CDN (cached after the first download), never from the mod jar
		ChessSounds.loadAsync();
	}

	/** A board's state changed on the client: chess.com's sounds. */
	private static void onBoardUpdate(ChessBoardBlockEntity be) {
		ClientBoardState s = ClientBoardState.of(be.getBlockPos());
		ChessGame g = be.game();
		ChessGame.Status before = s.lastStatus;
		s.lastStatus = g.status;
		if (be.freshGame) {
			BoardInput.onBoardChanged(be);
			play(be, ChessSounds.GAME_START);
			return;
		}
		if (!be.animate) {
			// no move: a flag fell (or a seat / time control changed)
			if (before == ChessGame.Status.ONGOING && g.status != ChessGame.Status.ONGOING) {
				BoardInput.onBoardChanged(be);
				play(be, ChessSounds.GAME_END);
			}
			return;
		}
		boolean mine = s.sentFrom == g.lastFrom && s.sentTo == g.lastTo;
		if (mine && s.dropped) be.sliding = false; // dropped there by hand: no slide
		s.dropped = false;
		s.sentFrom = s.sentTo = -1;
		BoardInput.onBoardChanged(be);
		String sound;
		if (g.lastCheck) sound = ChessSounds.MOVE_CHECK;
		else if (g.lastPromotion != ChessGame.EMPTY) sound = ChessSounds.PROMOTE;
		else if (g.lastRookFrom >= 0) sound = ChessSounds.CASTLE;
		else if (g.lastCaptured != ChessGame.EMPTY) sound = ChessSounds.CAPTURE;
		else sound = mine ? ChessSounds.MOVE_SELF : ChessSounds.MOVE_OPPONENT;
		play(be, sound);
		// checkmate on chess.com = move-check followed by game-end
		if (g.status != ChessGame.Status.ONGOING) play(be, ChessSounds.GAME_END);
	}

	/** chess.com's "tenseconds" warning when your own clock drops to ten seconds. */
	private static void clockTick(Minecraft mc) {
		if (mc.level == null || mc.player == null || mc.isPaused()) return;
		UUID me = mc.player.getUUID();
		List<ChessBoardBlockEntity> boards;
		synchronized (ChessBoardBlockEntity.ANCHORS) {
			boards = new ArrayList<>(ChessBoardBlockEntity.ANCHORS.keySet());
		}
		for (ChessBoardBlockEntity be : boards) {
			if (be.getLevel() != mc.level || be.isRemoved() || !be.clockRunning()) continue;
			boolean white = be.game().whiteToMove;
			ClientBoardState s = ClientBoardState.of(be.getBlockPos());
			long left = be.timeLeft(white, mc.level.getGameTime());
			long prev = white ? s.whiteLeft : s.blackLeft;
			if (white) s.whiteLeft = left; else s.blackLeft = left;
			if (me.equals(be.player(white)) && prev > 10_000 && left <= 10_000) play(be, ChessSounds.TEN_SECONDS);
		}
	}

	public static void play(ChessBoardBlockEntity be, String sound) {
		BoardLayout l = be.layout();
		if (l == null) return;
		double half = l.size() / 2.0;
		ChessSounds.play(sound, l.anchor().getX() + half, l.anchor().getY() + 0.5, l.anchor().getZ() + half);
	}
}
