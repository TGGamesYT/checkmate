package dev.tggamesyt.checkmate;

import dev.tggamesyt.checkmate.board.ChessBoardBlockEntity;
import dev.tggamesyt.checkmate.board.ChessSquareBlock;
import dev.tggamesyt.checkmate.chess.ChessGame;
import dev.tggamesyt.checkmate.net.Payloads;
import dev.tggamesyt.checkmate.screen.ChessScreenBlock;
import dev.tggamesyt.checkmate.screen.ChessScreenBlockEntity;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Function;

public class Checkmate implements ModInitializer {
	public static final String MOD_ID = "checkmate";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	// ------------------------------------------------------------------ blocks

	public static final ChessSquareBlock CHESS_SQUARE = registerBlock("chess_square", ChessSquareBlock::new, BlockBehaviour.Properties.of()
			.mapColor(s -> s.getValue(ChessSquareBlock.DARK) ? MapColor.COLOR_GREEN : MapColor.SAND)
			.strength(0.1F).sound(BlockSoundSets.WOOD).pushReaction(PushReaction.POPPED) // sounds like a wooden board
			// full-bright so the squares show chess.com's exact colours at any time of day
			.emissiveRendering(s -> true));

	public static final BlockEntityType<ChessBoardBlockEntity> CHESS_BOARD_BLOCK_ENTITY = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE, id("chess_board"),
			FabricBlockEntityTypeBuilder.create(ChessBoardBlockEntity::new, CHESS_SQUARE).build());

	public static final ChessScreenBlock CHESS_SCREEN = registerBlock("chess_screen", ChessScreenBlock::new, BlockBehaviour.Properties.of()
			.mapColor(MapColor.COLOR_BLACK).strength(0.5F).sound(BlockSoundSets.METAL).noOcclusion()
			.lightLevel(s -> 4));

	public static final BlockEntityType<ChessScreenBlockEntity> CHESS_SCREEN_BLOCK_ENTITY = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE, id("chess_screen"),
			FabricBlockEntityTypeBuilder.create(ChessScreenBlockEntity::new, CHESS_SCREEN).build());

	// ------------------------------------------------------------------ items

	public static final Item CHESS_SQUARE_ITEM = registerItem("chess_square", p -> new BlockItem(CHESS_SQUARE, p), true);
	public static final Item CHESS_SCREEN_ITEM = registerItem("chess_screen", p -> new BlockItem(CHESS_SCREEN, p), true);

	private static final String[] PIECE_NAMES = {"", "pawn", "knight", "bishop", "rook", "queen", "king"};
	/** Indexed by {@link ChessGame} piece code; index 7 / 15 hold the kings in check. */
	public static final Item[] PIECES = new Item[16];

	static {
		for (int t = ChessGame.PAWN; t <= ChessGame.KING; t++) {
			PIECES[t] = registerItem("white_" + PIECE_NAMES[t], Item::new, false);
			PIECES[t | ChessGame.BLACK] = registerItem("black_" + PIECE_NAMES[t], Item::new, false);
		}
		PIECES[7] = registerItem("white_king_check", Item::new, false);
		PIECES[15] = registerItem("black_king_check", Item::new, false);
	}

	public static final CreativeModeTab TAB = Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id("checkmate"),
			FabricCreativeModeTab.builder()
					.title(Component.translatable("itemGroup.checkmate"))
					.icon(() -> new ItemStack(PIECES[ChessGame.KNIGHT]))
					.displayItems((params, out) -> {
						out.accept(CHESS_SQUARE_ITEM);
						out.accept(CHESS_SCREEN_ITEM);
						for (Item piece : PIECES) if (piece != null) out.accept(piece);
						out.accept(dev.tggamesyt.checkmate.boss.Grandmaster.LASER_ITEM);
					})
					.build());

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.serverboundPlay().register(Payloads.MoveRequest.TYPE, Payloads.MoveRequest.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.ResetRequest.TYPE, Payloads.ResetRequest.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Payloads.MoveRequest.TYPE, (p, ctx) -> {
			ChessBoardBlockEntity board = reachableBoard(ctx.player(), p.board());
			if (board != null) board.tryMove(ctx.player(), ChessGame.Move.decode(p.move()));
		});
		PayloadTypeRegistry.serverboundPlay().register(Payloads.PlaceRequest.TYPE, Payloads.PlaceRequest.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Payloads.PlaceRequest.TYPE, (p, ctx) -> {
			ServerPlayer player = ctx.player();
			ChessBoardBlockEntity board = reachableBoard(player, p.board());
			if (board == null || p.piece() <= 0 || p.piece() >= 15 || p.piece() == 7 || PIECES[p.piece()] == null) return;
			ItemStack held = player.getMainHandItem();
			if (!held.is(PIECES[p.piece()]) && !held.is(PIECES[ChessGame.isWhite(p.piece()) ? 7 : 15])) return;
			int replaced = board.game().board[p.square()];
			if (board.place(player, p.square(), p.piece()) && !player.hasInfiniteMaterials()) {
				held.shrink(1);
				// the piece that stood there goes to the placer
				if (replaced != ChessGame.EMPTY && PIECES[replaced] != null) player.getInventory().placeItemBackInInventory(new ItemStack(PIECES[replaced]), net.minecraft.util.Prediction.SERVER_ONLY);
			}
		});
		net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((dispatcher, registries, env) -> dispatcher.register(
				net.minecraft.commands.Commands.literal("checkmate").then(net.minecraft.commands.Commands.literal("allowplacing")
						.then(net.minecraft.commands.Commands.argument("board", net.minecraft.commands.arguments.coordinates.BlockPosArgument.blockPos())
								.executes(c -> {
									ServerPlayer player = c.getSource().getPlayerOrException();
									BlockPos pos = net.minecraft.commands.arguments.coordinates.BlockPosArgument.getBlockPos(c, "board");
									if (player.level().getBlockEntity(pos) instanceof ChessBoardBlockEntity be) be.allowPlacing(player);
									return 1;
								})))));
		PayloadTypeRegistry.serverboundPlay().register(Payloads.RotateRequest.TYPE, Payloads.RotateRequest.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Payloads.RotateRequest.TYPE, (p, ctx) -> {
			ChessBoardBlockEntity board = reachableBoard(ctx.player(), p.board());
			if (board != null) board.rotate(ctx.player());
		});
		PayloadTypeRegistry.serverboundPlay().register(Payloads.PlaceLoose.TYPE, Payloads.PlaceLoose.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Payloads.PlaceLoose.TYPE, (p, ctx) -> {
			ServerPlayer player = ctx.player();
			if (player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(p.pos())) > 36 * 36) return;
			if (!player.mayBuild()) return;
			if (!player.level().getBlockState(p.pos()).is(CHESS_SQUARE)) return;
			ItemStack held = player.getMainHandItem();
			int piece = pieceCode(held);
			if (piece != ChessGame.EMPTY) dev.tggamesyt.checkmate.board.ChessSquareBlock.placeLoose(player.level(), p.pos(), player, held, piece);
		});
		PayloadTypeRegistry.serverboundPlay().register(Payloads.TakeLoose.TYPE, Payloads.TakeLoose.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Payloads.TakeLoose.TYPE, (p, ctx) -> {
			ServerPlayer player = ctx.player();
			if (player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(p.pos())) > 36 * 36) return;
			if (!(player.level().getBlockEntity(p.pos()) instanceof ChessBoardBlockEntity be) || be.loosePiece() == ChessGame.EMPTY) return;
			if (!player.mayBuild()) return;
			int piece = be.loosePiece();
			be.setLoose(ChessGame.EMPTY);
			if (!player.hasInfiniteMaterials() && PIECES[piece] != null) player.getInventory().placeItemBackInInventory(new ItemStack(PIECES[piece]), net.minecraft.util.Prediction.SERVER_ONLY);
		});
		PayloadTypeRegistry.serverboundPlay().register(Payloads.SelfLaser.TYPE, Payloads.SelfLaser.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Payloads.SelfLaser.TYPE, (p, ctx) -> dev.tggamesyt.checkmate.boss.SelfLaser.selfDoom(ctx.player()));
		PayloadTypeRegistry.serverboundPlay().register(Payloads.Swing.TYPE, Payloads.Swing.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Payloads.Swing.TYPE, (p, ctx) -> ctx.player().swing(net.minecraft.world.InteractionHand.MAIN_HAND,
				ctx.player().getMainHandItem().getInteractAnimation(), false));
		PayloadTypeRegistry.serverboundPlay().register(Payloads.PossessRequest.TYPE, Payloads.PossessRequest.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Payloads.PossessRequest.TYPE, (p, ctx) -> {
			if (p.square() < 0) {
				ChessBoardBlockEntity.release(ctx.player());
				return;
			}
			ChessBoardBlockEntity board = reachableBoard(ctx.player(), p.board());
			if (board != null) board.possess(ctx.player(), p.square());
		});
		PayloadTypeRegistry.serverboundPlay().register(Payloads.ScreenAction.TYPE, Payloads.ScreenAction.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Payloads.ScreenAction.TYPE, (p, ctx) -> {
			// screens may stand up to 8 blocks from the board: allow that much more reach
			if (!(ctx.player().level().getBlockEntity(p.board()) instanceof ChessBoardBlockEntity board) || board.layout() == null) return;
			double cx = p.board().getX() + board.layout().size() / 2.0, cz = p.board().getZ() + board.layout().size() / 2.0;
			double reach = board.layout().clickRange() + 2 + board.layout().size() * 0.75 + 12; // screens are clicked from afar too
			if (ctx.player().distanceToSqr(cx, p.board().getY(), cz) > reach * reach) return;
			board.screenAction(ctx.player(), p.white(), p.action());
		});
		ServerPlayNetworking.registerGlobalReceiver(Payloads.ResetRequest.TYPE, (p, ctx) -> {
			ChessBoardBlockEntity board = reachableBoard(ctx.player(), p.board());
			if (board == null) return;
			// a finished game's board: set up a new game (a game still going on is never reset from here)
			if (board.game().status == ChessGame.Status.ONGOING) return;
			if (board.mayReset(ctx.player())) board.newGame();
			else ctx.player().sendOverlayMessage(Component.translatable("checkmate.seat.not_yours"));
		});
		dev.tggamesyt.checkmate.boss.Grandmaster.init();
		LOGGER.info("Checkmate loaded");
	}

	/** The anchor at {@code pos}, if the player is close enough to the board to play on it. */
	/** The piece code of a piece item (the "in check" kings are kings), or EMPTY. */
	public static int pieceCode(ItemStack stack) {
		for (int i = 1; i < PIECES.length; i++) {
			if (PIECES[i] != null && stack.is(PIECES[i])) return i == 7 ? ChessGame.KING : i == 15 ? (ChessGame.KING | ChessGame.BLACK) : i;
		}
		return ChessGame.EMPTY;
	}

	private static ChessBoardBlockEntity reachableBoard(ServerPlayer player, BlockPos pos) {
		// boards are played from afar: as far as the client picks them, plus some slack
		if (!(player.level().getBlockEntity(pos) instanceof ChessBoardBlockEntity be) || be.layout() == null) return null;
		int size = be.layout().size();
		double cx = pos.getX() + size / 2.0, cz = pos.getZ() + size / 2.0;
		double reach = be.layout().clickRange() + 2 + size * 0.75 + 2;
		return player.distanceToSqr(cx, pos.getY(), cz) <= reach * reach ? be : null;
	}

	// ------------------------------------------------------------------ helpers

	private static <B extends Block> B registerBlock(String name, Function<BlockBehaviour.Properties, B> factory, BlockBehaviour.Properties props) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(props.setId(key)));
	}

	public static Item registerItem(String name, Function<Item.Properties, Item> factory, boolean blockItem) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		Item.Properties props = new Item.Properties().setId(key);
		if (blockItem) props = props.useBlockDescriptionPrefix();
		Item item = factory.apply(props);
		if (item instanceof BlockItem bi) bi.registerBlocks(Item.BY_BLOCK, item);
		return Registry.register(BuiltInRegistries.ITEM, key, item);
	}

}
