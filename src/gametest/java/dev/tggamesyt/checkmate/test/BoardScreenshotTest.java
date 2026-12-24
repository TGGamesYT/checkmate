package dev.tggamesyt.checkmate.test;

import dev.tggamesyt.checkmate.board.ChessBoardBlockEntity;
import dev.tggamesyt.checkmate.chess.ChessGame;
import dev.tggamesyt.checkmate.client.ClientBoardState;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Builds boards, plays moves and drives the real mouse input, taking screenshots along the way. */
public class BoardScreenshotTest implements FabricClientGameTest {
	private static final int Y = -60;

	@Override
	public void runTest(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			server.runCommand("time set noon");
			server.runCommand("weather clear");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamemode creative @a");
			server.runCommand("attribute @p minecraft:gravity base set 0");
			server.runCommand("fill 0 " + Y + " 0 7 " + Y + " 7 checkmate:chess_square");
			server.runCommand("fill 20 " + Y + " 0 35 " + Y + " 15 checkmate:chess_square");
			server.runCommand("fill -12 " + Y + " 0 -9 " + Y + " 3 checkmate:chess_square");
			server.runCommand("fill -12 " + Y + " 8 -10 " + Y + " 10 checkmate:chess_square"); // 3x3: not a board
			// screens around the 8x8 (white sits west): both player bars and two clock displays
			server.runCommand("fill -2 " + Y + " 2 -2 " + Y + " 5 checkmate:chess_screen[facing=east]");
			server.runCommand("fill 9 " + Y + " 2 9 " + Y + " 5 checkmate:chess_screen[facing=west]");
			server.runCommand("fill 2 " + Y + " -2 5 " + Y + " -2 checkmate:chess_screen[facing=south]");
			server.runCommand("fill 3 " + Y + " 10 4 " + (Y + 1) + " 10 checkmate:chess_screen[facing=north]");
			ctx.waitTicks(5);
			// squares in a board's shape only become a board when clicked
			server.runOnServer(s -> {
				for (BlockPos anchor : new BlockPos[] {new BlockPos(0, Y, 0), new BlockPos(20, Y, 0), new BlockPos(-12, Y, 0)})
					dev.tggamesyt.checkmate.board.Boards.assemble(s.overworld(), anchor);
			});
			ctx.waitTicks(2);

			// 8x8: an Italian opening
			play(server, new BlockPos(0, Y, 0), "e2e4", "e7e5", "g1f3", "b8c6", "f1c4");
			// 16x16: fool's mate
			play(server, new BlockPos(20, Y, 0), "f2f3", "e7e5", "g2g4", "d8h4");

			// stand west of the 8x8 (white's side on this board) and use the real mouse
			ctx.getInput().pressKey(o -> o.keyToggleGui); // hide the HUD
			fly(ctx, server);
			server.runCommand("tp @a 5.0 " + (Y + 1.5) + " 4.0 -90 30"); // above the pieces, to see the squares behind them
			sp.getConnection().waitForChunksRender();
			ctx.waitTicks(10);
			lookAt(ctx, 6.5, Y + 0.3, 3.5); // d7 pawn (black to move)
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(3);
			camera(ctx, server, -3.5, Y + 6.5, 4, 4, Y, 4);
			ctx.takeScreenshot("board_8x8_selected");
			camera(ctx, server, 4, Y + 9.5, 4.01, 4, Y, 4);
			ctx.takeScreenshot("board_8x8_top_down");

			// play the selected pawn with the real mouse: d7 -> d5 (the click also clears marks and arrows)
			server.runCommand("tp @a 5.0 " + (Y + 0.5) + " 4.0 -90 30");
			ctx.waitTicks(5);
			ctx.runOnClient(mc -> {
				var st = ClientBoardState.of(new BlockPos(0, Y, 0));
				if (st.selected != 51) throw new AssertionError("d7 not selected, selected=" + st.selected);
			});
			lookAt(ctx, 4.5, Y + 0.07, 3.5); // d5
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(1);
			camera(ctx, server, 4, Y + 9.5, 4.01, 4, Y, 4);
			ctx.takeScreenshot("board_8x8_after_d5");
			server.runOnServer(s -> {
				var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(new BlockPos(0, Y, 0));
				if (be.game().board[35] != (ChessGame.PAWN | ChessGame.BLACK)) throw new AssertionError("d5 was not played by mouse");
			});

			// screens: black bar shows this player (seated by the mouse move), white is still free
			server.runOnServer(s -> {
				var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(new BlockPos(0, Y, 0));
				var me = s.getPlayerList().getPlayers().getFirst();
				if (!me.getUUID().equals(be.player(false))) throw new AssertionError("mouse move did not seat the player as black");
				if (be.player(true) != null) throw new AssertionError("white seat should be free");
				if (!be.clockRunning()) throw new AssertionError("clock should run after both first moves");
			});
			camera(ctx, server, 5.5, Y + 2.2, 3.5, 9, Y + 0.5, 3.5);
			ctx.takeScreenshot("screen_black_bar");
			camera(ctx, server, 1.5, Y + 2.2, 3.5, -2, Y + 0.5, 3.5);
			ctx.takeScreenshot("screen_white_bar");
			camera(ctx, server, 3.5, Y + 2.2, 2.5, 3.5, Y + 0.5, -2);
			ctx.takeScreenshot("screen_clocks_4x1");
			camera(ctx, server, 4, Y + 2.5, 6.5, 4, Y + 1, 10);
			ctx.takeScreenshot("screen_clocks_2x2");

			// slide animation, frozen halfway: white castles short (king and rook both slide)
			ctx.runOnClient(mc -> dev.tggamesyt.checkmate.client.render.BoardRenderer.debugAnimProgress = 0.55F);
			play(server, new BlockPos(0, Y, 0), "e1g1");
			camera(ctx, server, 4, Y + 9.5, 4.01, 4, Y, 4);
			ctx.takeScreenshot("board_8x8_castle_mid_slide");
			camera(ctx, server, -1.8, Y + 1.6, 2.2, 1, Y, 5.5);
			ctx.takeScreenshot("board_8x8_castle_mid_slide_close");
			ctx.runOnClient(mc -> dev.tggamesyt.checkmate.client.render.BoardRenderer.debugAnimProgress = -1);

			// illegal click: black's king blinks red (black to move, Bf8-a3?? style move along a blocked line: f8 -> f6)
			lookAt(ctx, 4, Y, 4);
			ctx.runOnClient(mc -> {
				var st = ClientBoardState.of(new BlockPos(0, Y, 0));
				st.flashSquare = 60; // e8
				st.flashStart = System.nanoTime();
			});
			ctx.takeScreenshot("board_8x8_illegal_flash");

			// possession: shift + use on the h7 pawn (black to move, our seat) makes us that pawn
			BlockPos anchor8 = new BlockPos(0, Y, 0);
			server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(p -> {
				p.getAbilities().flying = false;
				p.onUpdateAbilities();
				var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(anchor8);
				Vec3 from = be.squareCenter(47); // h6, next to h7
				p.teleportTo(from.x, from.y, from.z);
			}));
			ctx.runOnClient(mc -> mc.player.getAbilities().flying = false);
			ctx.waitTicks(5);
			Vec3[] e7 = new Vec3[1];
			server.runOnServer(s -> e7[0] = ((ChessBoardBlockEntity) s.overworld().getBlockEntity(anchor8)).squareCenter(55));
			lookAt(ctx, e7[0].x, e7[0].y + 0.3, e7[0].z);
			ctx.getInput().holdKey(o -> o.keyShift);
			ctx.waitTicks(2);
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(2);
			ctx.getInput().releaseKey(o -> o.keyShift);
			ctx.waitTicks(5);
			server.runOnServer(s -> {
				var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(anchor8);
				var me = s.getPlayerList().getPlayers().getFirst();
				if (!me.getUUID().equals(be.possessor()) || be.possessSquare() != 55) throw new AssertionError("shift + use did not possess h7: " + be.possessor() + " " + be.possessSquare());
				if (me.position().distanceTo(be.squareCenter(55)) > 0.3) throw new AssertionError("possessor not put on h7: " + me.position());
			});
			ctx.runOnClient(mc -> {
				var st = ClientBoardState.of(anchor8);
				if (st.selected != 55 || st.legal.isEmpty()) throw new AssertionError("possessed pawn not selected with its dots: " + st.selected);
				if (!Boolean.FALSE.equals(dev.tggamesyt.checkmate.client.Possession.localWhite())) throw new AssertionError("not possessing a black piece");
				if (!dev.tggamesyt.checkmate.client.Possession.isPossessed(mc.player)) throw new AssertionError("player still drawn as a player");
			});
			// first person: the hand is the black piece's colour, the pawn's dots are shown
			lookAt(ctx, e7[0].x - 2.5, e7[0].y, e7[0].z);
			ctx.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
			ctx.waitTicks(2);
			ctx.takeScreenshot("possessed_first_person");
			ctx.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
			// third person while walking: the piece leans back and trails a light streak
			ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
			lookAt(ctx, e7[0].x, e7[0].y + 1.0, e7[0].z + 6); // facing off the board's edge, strafing down the h-file
			ctx.getInput().holdKey(o -> o.keyRight);
			ctx.waitTicks(9);
			ctx.takeScreenshot("possessed_walking_third_person");
			ctx.getInput().releaseKey(o -> o.keyRight);
			ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
			// stand on h5 (a dot) and sneak: the pawn goes there and we let go
			server.runOnServer(s -> {
				var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(anchor8);
				var me = s.getPlayerList().getPlayers().getFirst();
				if (!me.getUUID().equals(be.possessor())) throw new AssertionError("walking let go of the piece");
				Vec3 to = be.squareCenter(39);
				me.teleportTo(to.x, to.y, to.z);
			});
			ctx.waitTicks(5);
			ctx.getInput().holdKey(o -> o.keyShift);
			ctx.waitTicks(3);
			ctx.getInput().releaseKey(o -> o.keyShift);
			ctx.waitTicks(5);
			server.runOnServer(s -> {
				var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(anchor8);
				if (be.game().board[39] != (ChessGame.PAWN | ChessGame.BLACK)) throw new AssertionError("sneaking on h5 did not play h7-h5");
				if (be.possessor() == null || be.possessSquare() != 39) throw new AssertionError("possession should follow the pawn to h5: " + be.possessSquare());
				var scale = s.getPlayerList().getPlayers().getFirst().getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
				if (Math.abs(scale - 1) > 0.01) throw new AssertionError("possessing player on the 8x8 should be normal size: " + scale);
				var jump = s.getPlayerList().getPlayers().getFirst().getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH);
				if (Math.abs(jump - 0.42) > 0.01) throw new AssertionError("jump on the 8x8 should be normal: " + jump);
			});
			// white's seat is free: possess the b1 knight, then sneak on its own square to let go again
			server.runOnServer(s -> {
				var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(anchor8);
				var me = s.getPlayerList().getPlayers().getFirst();
				if (!be.possess(me, 1)) throw new AssertionError("could not possess b1");
			});
			ctx.waitTicks(5);
			ctx.getInput().holdKey(o -> o.keyShift);
			ctx.waitTicks(3);
			ctx.getInput().releaseKey(o -> o.keyShift);
			ctx.waitTicks(5);
			server.runOnServer(s -> {
				var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(anchor8);
				if (be.possessor() != null) throw new AssertionError("sneaking on the starting square did not let go");
				var me = s.getPlayerList().getPlayers().getFirst();
				// still standing in the knight, but it doesn't hold them: no collision until they walk out
				if (me.position().distanceTo(be.squareCenter(1)) > 0.3) throw new AssertionError("moved off the piece when letting go: " + me.position());
				if (!s.overworld().noCollision(me, me.getBoundingBox())) throw new AssertionError("the piece we stand in collides");
				if (be.game().board[1] != ChessGame.KNIGHT) throw new AssertionError("knight moved");
			});
			ctx.runOnClient(mc -> {
				if (dev.tggamesyt.checkmate.client.Possession.isPossessed(mc.player)) throw new AssertionError("client still sees possession");
				if (ClientBoardState.of(anchor8).selected >= 0) throw new AssertionError("selection kept after letting go");
			});

			// chess.com's sounds were downloaded and decoded at startup
			ctx.runOnClient(mc -> {
				for (String n : dev.tggamesyt.checkmate.client.sound.ChessSounds.ALL)
					if (!dev.tggamesyt.checkmate.client.sound.ChessSounds.ready(n)) throw new AssertionError("chess.com sound not loaded: " + n);
			});

			camera(ctx, server, 28, Y + 19, 8.01, 28, Y, 8);
			ctx.takeScreenshot("board_16x16_checkmate");

			camera(ctx, server, -10, Y + 7, 5.5, -10.5, Y, 4.5);
			ctx.takeScreenshot("board_4x4_and_3x3");

			// shapes: the 8x8 is mid-game, so its squares and screens refuse to change; the fresh 4x4 switches to full blocks
			server.runCommand("fill -14 " + Y + " 1 -14 " + Y + " 2 checkmate:chess_screen[facing=east]");
			ctx.waitTicks(3);
			server.runOnServer(s -> {
				var lvl = s.overworld();
				var me = s.getPlayerList().getPlayers().getFirst();
				dev.tggamesyt.checkmate.board.Forms.toggleSquares(lvl, new BlockPos(3, Y, 3), me);
				dev.tggamesyt.checkmate.board.Forms.toggleScreens(lvl, new BlockPos(3, Y, 10), me);
				if (lvl.getBlockState(new BlockPos(3, Y, 3)).getValue(dev.tggamesyt.checkmate.board.ChessSquareBlock.FULL)) throw new AssertionError("8x8 changed shape mid-game");
				if (lvl.getBlockState(new BlockPos(3, Y + 1, 10)).getValue(dev.tggamesyt.checkmate.screen.ChessScreenBlock.FULL)) throw new AssertionError("screen changed shape mid-game");
				me.teleportTo(-10.5, Y + 1 / 16.0, 1.5); // standing on the carpet 4x4
				dev.tggamesyt.checkmate.board.Forms.toggleSquares(lvl, new BlockPos(-10, Y, 2), me);
				if (Math.abs(me.getY() - (Y + 1)) > 1.0E-3) throw new AssertionError("not lifted onto the full squares: " + me.position());
				dev.tggamesyt.checkmate.board.Forms.toggleScreens(lvl, new BlockPos(-14, Y, 1), me);
				for (int x = -12; x <= -9; x++) for (int z = 0; z <= 3; z++)
					if (!lvl.getBlockState(new BlockPos(x, Y, z)).getValue(dev.tggamesyt.checkmate.board.ChessSquareBlock.FULL)) throw new AssertionError("4x4 square not full at " + x + "," + z);
				if (!lvl.getBlockState(new BlockPos(-14, Y, 2)).getValue(dev.tggamesyt.checkmate.screen.ChessScreenBlock.FULL)) throw new AssertionError("screen group not full");
				var be = (ChessBoardBlockEntity) lvl.getBlockEntity(new BlockPos(-12, Y, 0));
				if (be.layout() == null || !be.layout().full()) throw new AssertionError("4x4 layout not full: " + be.layout());
			});
			ctx.waitTicks(5);
			camera(ctx, server, -6.5, Y + 3.5, 1.5, -14, Y + 0.5, 2);
			ctx.takeScreenshot("board_4x4_full_and_full_screen");
			camera(ctx, server, -18.5, Y + 1.8, 2, -14, Y + 0.5, 2);
			ctx.takeScreenshot("full_screen_from_behind");
			// a panel read from behind: the 8x8's black bar, from outside the board
			camera(ctx, server, 13, Y + 2.2, 3.5, 9, Y + 0.5, 3.5);
			ctx.takeScreenshot("panel_back_side");

			// promotion picker on the 4x4 board
			play(server, new BlockPos(-12, Y, 0), "h2h4", "g7g5", "h4g5", "h7h6", "g5h6", "g8f6", "h6h7", "f6e4");
			ctx.waitTicks(5);
			ctx.runOnClient(mc -> {
				ClientBoardState s = ClientBoardState.of(new BlockPos(-12, Y, 0));
				s.promoFrom = 55; // h7
				s.promoTo = 62;   // g8
			});
			camera(ctx, server, -10, Y + 5.5, 2.01, -10, Y, 2);
			ctx.takeScreenshot("board_4x4_promotion");

			// pieces collide with their model's boxes, at every board size, on both sides
			for (BlockPos anchor : new BlockPos[] {new BlockPos(0, Y, 0), new BlockPos(20, Y, 0), new BlockPos(-12, Y, 0)}) {
				server.runOnServer(s -> checkCollision(s.overworld(), anchor));
				ctx.runOnClient(mc -> checkCollision(mc.level, anchor));
			}
			// walking into the a2 pawn from a3 stops at it
			BlockPos a8 = new BlockPos(0, Y, 0);
			server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(p -> {
				p.getAbilities().flying = false;
				p.onUpdateAbilities();
				Vec3 at = ((ChessBoardBlockEntity) s.overworld().getBlockEntity(a8)).squareCenter(16);
				p.teleportTo(at.x, at.y, at.z);
			}));
			ctx.runOnClient(mc -> mc.player.getAbilities().flying = false);
			ctx.waitTicks(5);
			Vec3[] a2 = new Vec3[1];
			server.runOnServer(s -> a2[0] = ((ChessBoardBlockEntity) s.overworld().getBlockEntity(a8)).squareCenter(8));
			lookAt(ctx, a2[0].x, a2[0].y + 1.62, a2[0].z);
			ctx.getInput().holdKey(o -> o.keyUp);
			ctx.waitTicks(20);
			ctx.getInput().releaseKey(o -> o.keyUp);
			ctx.waitTicks(3);
			ctx.runOnClient(mc -> {
				var be = (ChessBoardBlockEntity) mc.level.getBlockEntity(a8);
				AABB pawn = dev.tggamesyt.checkmate.board.PieceShapes.worldBoxes(be.layout(), 8, be.game().board[8]).stream().reduce(AABB::minmax).orElseThrow();
				if (mc.player.getBoundingBox().deflate(0.01).intersects(pawn)) throw new AssertionError("walked into the a2 pawn: " + mc.player.position() + " pawn " + pawn);
				if (mc.player.position().distanceTo(a2[0]) > 1.0) throw new AssertionError("didn't walk up to the pawn: " + mc.player.position());
			});

			// possession on other board sizes: 16x16 (2 blocks per square) and the full-block 4x4 (half a block per square)
			for (BlockPos anchor : new BlockPos[] {new BlockPos(20, Y, 0), new BlockPos(-12, Y, 0)}) {
				server.runOnServer(s -> ((ChessBoardBlockEntity) s.overworld().getBlockEntity(anchor)).newGame());
				ctx.waitTicks(3);
				server.runOnServer(s -> {
					var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(anchor);
					var me = s.getPlayerList().getPlayers().getFirst();
					if (!be.possess(me, 12)) throw new AssertionError("could not possess e2 on " + be.layout());
				});
				ctx.waitTicks(5);
				ctx.runOnClient(mc -> {
					var st = ClientBoardState.of(anchor);
					if (st.selected != 12 || st.legal.size() != 2) throw new AssertionError("e2 pawn dots on " + anchor + ": " + st.selected + " " + st.legal);
				});
				// walk (teleport) onto e4 and sneak
				server.runOnServer(s -> {
					var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(anchor);
					Vec3 to = be.squareCenter(28);
					s.getPlayerList().getPlayers().getFirst().teleportTo(to.x, to.y, to.z);
				});
				ctx.waitTicks(5);
				ctx.getInput().holdKey(o -> o.keyShift);
				ctx.waitTicks(3);
				ctx.getInput().releaseKey(o -> o.keyShift);
				ctx.waitTicks(5);
				server.runOnServer(s -> {
					var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(anchor);
					if (be.game().board[28] != ChessGame.PAWN) throw new AssertionError("sneaking on e4 did not play e2-e4 on " + be.layout());
					if (be.possessSquare() != 28) throw new AssertionError("possession didn't follow to e4 on " + be.layout());
					ChessBoardBlockEntity.release(s.getPlayerList().getPlayers().getFirst());
				});
			}
			camera(ctx, server, -10, Y + 4, 3.5, -10, Y, 1);
			ctx.takeScreenshot("board_4x4_after_possessed_e4");

			// screens: black (us) offers a draw; white's bar shows the offer with accept / decline
			server.runOnServer(s -> {
				var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(a8);
				be.screenAction(s.getPlayerList().getPlayers().getFirst(), false, dev.tggamesyt.checkmate.net.Payloads.ScreenAction.Action.OFFER_DRAW);
				if (be.drawOffer() != 2) throw new AssertionError("draw offer not standing: " + be.drawOffer());
			});
			camera(ctx, server, 1.5, Y + 2.2, 3.5, -2, Y + 0.5, 3.5);
			ctx.takeScreenshot("screen_white_bar_draw_offered");
			// resign by clicking black's resign button: a hit on the display where the button was drawn
			camera(ctx, server, 5.5, Y + 2.2, 3.5, 9, Y + 0.5, 3.5);
			ctx.takeScreenshot("screen_black_bar_buttons");
			ctx.runOnClient(mc -> {
				var key = new dev.tggamesyt.checkmate.client.render.ScreenRenderer.FaceKey(new BlockPos(9, Y, 2), net.minecraft.core.Direction.WEST);
				var face = dev.tggamesyt.checkmate.client.render.ScreenRenderer.BUTTONS.get(key);
				if (face == null) throw new AssertionError("black bar's buttons not recorded: " + dev.tggamesyt.checkmate.client.render.ScreenRenderer.BUTTONS.keySet());
				var resign = face.buttons().stream().filter(b -> b.action() == dev.tggamesyt.checkmate.net.Payloads.ScreenAction.Action.RESIGN).findFirst().orElseThrow();
				double x = (resign.x0() + resign.x1()) / 2, y = (resign.y0() + resign.y1()) / 2;
				// display x runs south along z from the origin; y down from the top
				Vec3 at = new Vec3(9.2, Y + face.height() - y, 2 + x);
				var hit = new net.minecraft.world.phys.BlockHitResult(at, net.minecraft.core.Direction.WEST, BlockPos.containing(9, at.y, at.z), false);
				if (!dev.tggamesyt.checkmate.client.ScreenClicks.click(hit)) throw new AssertionError("resign button not hit at " + at);
			});
			ctx.waitTicks(5);
			server.runOnServer(s -> {
				var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(a8);
				if (be.game().status != ChessGame.Status.BLACK_RESIGNED) throw new AssertionError("resign click did nothing: " + be.game().status);
			});
			// the result card goes on the middle (clocks) screens
			camera(ctx, server, 3.5, Y + 2.2, 2.5, 3.5, Y + 0.5, -2);
			ctx.takeScreenshot("screen_clocks_game_over");
			// clicking the finished board starts a new game
			lookAt(ctx, 3.5, Y + 0.07, 4.5);
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(5);
			server.runOnServer(s -> {
				var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(a8);
				if (be.game().status != ChessGame.Status.ONGOING || be.game().ply != 0) throw new AssertionError("clicking the finished board did not reset it");
			});

			// ---------------------------------------------------------------- the Grandmaster's laser (item)
			server.runCommand("fill -30 " + (Y + 1) + " 20 -20 " + (Y + 1) + " 20 minecraft:stone");
			server.runCommand("tp @a -34.5 " + (Y + 1 - 1.62 + 0.5) + " 20.5 -90 0");
			ctx.waitTicks(5);
			ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
			server.runOnServer(s -> {
				if (!s.overworld().getBlockState(new BlockPos(-25, Y + 1, 20)).is(net.minecraft.world.level.block.Blocks.STONE)) throw new AssertionError("no wall to laser");
				var me = s.getPlayerList().getPlayers().getFirst();
				me.snapTo(-34.5, Y + 1 + 0.5 - me.getEyeHeight(), 20.5, -90, 0);
				dev.tggamesyt.checkmate.boss.LaserItem.fire(s.overworld(), me);
				// real lasers last one tick: a long one along the same line, to be seen in the screenshot
				dev.tggamesyt.checkmate.boss.GrandmasterLaser.fire(s.overworld(), me, new Vec3(-19.5, Y + 1.5, 20.5), null, 40, false);
			});
			// turn away a little so the beam isn't seen end-on from behind
			ctx.runOnClient(mc -> {
				mc.player.setYRot(-140);
				mc.player.yRotO = -140;
				mc.player.setXRot(10);
				mc.player.xRotO = 10;
			});
			ctx.waitTicks(2);
			ctx.takeScreenshot("laser_item_wall");
			server.runOnServer(s -> {
				for (int x = -30; x <= -20; x++) {
					if (!s.overworld().getBlockState(new BlockPos(x, Y + 1, 20)).isAir()) throw new AssertionError("laser left the block at x=" + x);
				}
			});
			ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
			// a real (one tick) laser is gone right after, on both sides
			server.runOnServer(s -> dev.tggamesyt.checkmate.boss.LaserItem.fire(s.overworld(), s.getPlayerList().getPlayers().getFirst()));
			ctx.waitTicks(45);
			server.runOnServer(s -> {
				int n = s.overworld().getEntities(dev.tggamesyt.checkmate.boss.Grandmaster.LASER, e -> true).size();
				if (n != 0) throw new AssertionError(n + " lasers left on the server");
			});
			ctx.runOnClient(mc -> {
				for (var e : mc.level.entitiesForRendering()) {
					if (e instanceof dev.tggamesyt.checkmate.boss.GrandmasterLaser l && l.flashing()) throw new AssertionError("a laser still showing on the client, tick " + l.tickCount);
				}
			});
			// holding use fires every tick, straight through bedrock, but not through a chess board's squares
			server.runCommand("fill -30 " + (Y + 1) + " 24 -26 " + (Y + 1) + " 24 minecraft:bedrock");
			server.runCommand("item replace entity @p weapon.mainhand with checkmate:grandmaster_laser");
			server.runCommand("tp @a -34.5 " + (Y + 1 - 1.62 + 0.5) + " 24.5 -90 0");
			ctx.waitTicks(5);
			lookAt(ctx, -28, Y + 1.5, 24.5);
			ctx.getInput().holdKey(o -> o.keyUse);
			ctx.waitTicks(6);
			server.runOnServer(s -> {
				var me = s.getPlayerList().getPlayers().getFirst();
				if (!me.isUsingItem()) throw new AssertionError("not firing while use is held");
				for (int x = -30; x <= -26; x++) {
					if (!s.overworld().getBlockState(new BlockPos(x, Y + 1, 24)).isAir()) throw new AssertionError("bedrock left at x=" + x);
				}
			});
			ctx.getInput().releaseKey(o -> o.keyUse);
			server.runCommand("item replace entity @p weapon.mainhand with minecraft:air");
			ctx.waitTicks(3);
			// /summon: an idle Grandmaster that stays
			server.runCommand("summon checkmate:the_grandmaster -40 " + (Y + 1) + " 30");
			ctx.waitTicks(20);
			server.runOnServer(s -> {
				var all = s.overworld().getEntities(dev.tggamesyt.checkmate.boss.Grandmaster.THE_GRANDMASTER, e -> true);
				if (all.size() != 1) throw new AssertionError("/summon'd Grandmaster gone");
				all.getFirst().discard();
			});

			// beam fight: laser it with its own laser and it lasers back; keep the laser on it and it's the one lasered
			server.runCommand("summon checkmate:the_grandmaster -40 " + (Y + 1) + " 30");
			ctx.waitTicks(5);
			for (int i = 0; i < 400; i++) {
				final int tick = i;
				boolean[] over = {false};
				server.runOnServer(s -> {
					var all = s.overworld().getEntities(dev.tggamesyt.checkmate.boss.Grandmaster.THE_GRANDMASTER, e -> e.isAlive());
					var me = s.getPlayerList().getPlayers().getFirst();
					if (!me.isAlive()) throw new AssertionError("lost the beam fight while holding the laser on it");
					if (all.isEmpty()) { over[0] = true; return; }
					all.getFirst().laseredBy(s.overworld(), me);
				});
				if (over[0]) break;
				if (tick == 20) {
					server.runCommand("tp @a -40 " + (Y + 2) + " 24 0 0");
					ctx.waitTick();
					ctx.takeScreenshot("grandmaster_beam_fight");
				}
				if (tick == 399) throw new AssertionError("beam fight never won");
				ctx.waitTick();
			}

			// ---------------------------------------------------------------- the Grandmaster
			// white, a queen up, stalemates black (Qg5-g6 with Kf7 vs Kh8): in comes the Grandmaster
			server.runCommand("tp @a -4.5 " + (Y + 1) + " 3.5 -90 20");
			ctx.waitTicks(5);
			server.runOnServer(s -> {
				var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(a8);
				be.newGame();
				var me = s.getPlayerList().getPlayers().getFirst();
				var g = be.game();
				java.util.Arrays.fill(g.board, ChessGame.EMPTY);
				g.board[63] = ChessGame.KING | ChessGame.BLACK; // h8
				g.board[53] = ChessGame.KING;                   // f7
				g.board[38] = ChessGame.QUEEN;                  // g5
				g.board[8] = ChessGame.PAWN;                    // a2, for the sweep
				g.whiteToMove = true;
				g.edited();
				if (!be.tryMove(me, new ChessGame.Move(38, 46, 0))) throw new AssertionError("Qg6 refused");
				if (be.game().status != ChessGame.Status.STALEMATE) throw new AssertionError("not stalemate: " + be.game().status);
				if (s.overworld().getEntities(dev.tggamesyt.checkmate.boss.Grandmaster.THE_GRANDMASTER, e -> true).isEmpty()) throw new AssertionError("no Grandmaster");
			});
			// look from the side: the Grandmaster behind the player, lasering the g6 queen
			server.runCommand("tp @a -6.5 " + (Y + 3) + " -9.5");
			ctx.waitTick();
			lookAt(ctx, -8.5, Y + 4.5, 3.5); // at his face
			ctx.waitTicks(2);
			ctx.takeScreenshot("grandmaster_first_laser");
			server.runOnServer(s -> {
				var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(a8);
				if (be.game().board[46] != ChessGame.EMPTY) throw new AssertionError("the lasered g6 queen is still there");
			});
			ctx.waitTicks(8);
			ctx.takeScreenshot("grandmaster_idle");
			// looked at it: a second later (not eight) it lasers the player, dead right away
			ctx.waitTicks(16);
			server.runOnServer(s -> {
				var me = s.getPlayerList().getPlayers().getFirst();
				if (me.isAlive()) throw new AssertionError("survived chess a second after looking at it");
			});
			// then it lasers the rest of the board, piece by piece, and is gone
			ctx.waitTicks(160);
			server.runOnServer(s -> {
				var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(a8);
				for (int sq = 0; sq < 64; sq++) if (be.game().board[sq] != ChessGame.EMPTY) throw new AssertionError("piece left on " + sq);
			});
			ctx.waitTicks(30);
			ctx.takeScreenshot("grandmaster_death_screen");
			server.runOnServer(s -> {
				if (!s.overworld().getEntities(dev.tggamesyt.checkmate.boss.Grandmaster.THE_GRANDMASTER, e -> true).isEmpty()) throw new AssertionError("the Grandmaster stayed");
			});
		}
	}

	/** Model boxes block a player-sized box on a piece's square, nothing just above it or on an empty square. */
	private static void checkCollision(net.minecraft.world.level.Level level, BlockPos anchor) {
		var be = (ChessBoardBlockEntity) level.getBlockEntity(anchor);
		var l = be.layout();
		int piece = -1, empty = -1;
		for (int sq = 0; sq < 64; sq++) {
			if (be.game().board[sq] != ChessGame.EMPTY && piece < 0 && sq != be.game().kingSquare(be.game().whiteToMove)) piece = sq;
			if (be.game().board[sq] == ChessGame.EMPTY && empty < 0) empty = sq;
		}
		Vec3 p = be.squareCenter(piece), e = be.squareCenter(empty);
		double top = dev.tggamesyt.checkmate.board.PieceShapes.height(be.game().board[piece]) * l.cell();
		if (top <= 0) throw new AssertionError("piece model has no boxes");
		AABB body = new AABB(-0.05, 0.01, -0.05, 0.05, 1.8, 0.05);
		if (level.noCollision(body.move(p))) throw new AssertionError("no collision on the piece at " + piece + " of " + l);
		if (!level.noCollision(body.move(p.add(0, top + 0.01, 0)))) throw new AssertionError("collision above the piece at " + piece + " of " + l);
		if (!level.noCollision(body.move(e))) throw new AssertionError("collision on empty square " + empty + " of " + l);
	}

	private static void fly(ClientGameTestContext ctx, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server) {
		server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(p -> {
			p.getAbilities().flying = true;
			p.onUpdateAbilities();
		}));
		ctx.waitTicks(2);
		ctx.runOnClient(mc -> mc.player.getAbilities().flying = true);
	}

	/** Puts the player at (x, y, z) (eye height ignored) looking at a point, waits for the view to settle. */
	private static void camera(ClientGameTestContext ctx, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server,
			double x, double y, double z, double tx, double ty, double tz) {
		fly(ctx, server);
		server.runCommand("tp @a " + x + " " + y + " " + z);
		ctx.waitTicks(8);
		lookAt(ctx, tx, ty, tz);
		ctx.waitTicks(12);
	}

	private static void lookAt(ClientGameTestContext ctx, double x, double y, double z) {
		ctx.runOnClient(mc -> {
			Vec3 eye = mc.player.getEyePosition();
			double dx = x - eye.x, dy = y - eye.y, dz = z - eye.z;
			float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
			float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
			mc.player.setYRot(yaw);
			mc.player.setXRot(pitch);
			mc.player.yRotO = yaw;
			mc.player.xRotO = pitch;
		});
		ctx.waitTick();
	}

	private static void play(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, BlockPos anchor, String... moves) {
		server.runOnServer(s -> {
			var be = (ChessBoardBlockEntity) s.overworld().getBlockEntity(anchor);
			if (be == null || be.layout() == null) throw new AssertionError("no board at " + anchor);
			for (String m : moves) {
				int from = (m.charAt(0) - 'a') + (m.charAt(1) - '1') * 8, to = (m.charAt(2) - 'a') + (m.charAt(3) - '1') * 8;
				if (!be.tryMove(new ChessGame.Move(from, to, 0))) throw new AssertionError("illegal " + m + " at " + anchor);
			}
		});
	}
}
