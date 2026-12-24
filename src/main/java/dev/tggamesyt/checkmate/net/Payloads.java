package dev.tggamesyt.checkmate.net;

import dev.tggamesyt.checkmate.Checkmate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class Payloads {
	private Payloads() {}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String path) {
		return new CustomPacketPayload.Type<>(Checkmate.id(path));
	}

	/** The player clicked something of the mod's (a piece, a square, a screen button): show their arm swing to others. */
	/** Stand the held piece item on this square block (no board), from afar. */
	public record PlaceLoose(BlockPos pos) implements CustomPacketPayload {
		public static final Type<PlaceLoose> TYPE = Payloads.type("place_loose");
		public static final StreamCodec<RegistryFriendlyByteBuf, PlaceLoose> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC.cast(), PlaceLoose::pos, PlaceLoose::new);
		@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	/** Take the loose piece standing on this square block. */
	public record TakeLoose(BlockPos pos) implements CustomPacketPayload {
		public static final Type<TakeLoose> TYPE = Payloads.type("take_loose");
		public static final StreamCodec<RegistryFriendlyByteBuf, TakeLoose> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC.cast(), TakeLoose::pos, TakeLoose::new);
		@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	/** The player lasered their own face long enough (front view, laser item held). */
	public record SelfLaser() implements CustomPacketPayload {
		public static final Type<SelfLaser> TYPE = Payloads.type("self_laser");
		public static final StreamCodec<RegistryFriendlyByteBuf, SelfLaser> CODEC = StreamCodec.unit(new SelfLaser());
		@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	public record Swing() implements CustomPacketPayload {
		public static final Type<Swing> TYPE = Payloads.type("swing");
		public static final StreamCodec<RegistryFriendlyByteBuf, Swing> CODEC = StreamCodec.unit(new Swing());
		@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	/** Put {@code piece} (a {@link dev.tggamesyt.checkmate.chess.ChessGame} piece code) from the held item on {@code square}. */
	public record PlaceRequest(BlockPos board, int square, int piece) implements CustomPacketPayload {
		public static final Type<PlaceRequest> TYPE = Payloads.type("place");
		public static final StreamCodec<RegistryFriendlyByteBuf, PlaceRequest> CODEC = StreamCodec.composite(
				BlockPos.STREAM_CODEC.cast(), PlaceRequest::board, ByteBufCodecs.VAR_INT.cast(), PlaceRequest::square,
				ByteBufCodecs.VAR_INT.cast(), PlaceRequest::piece, PlaceRequest::new);
		@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	/** Turn the board anchored at {@code board} a quarter (a click on one of its corners). */
	public record RotateRequest(BlockPos board) implements CustomPacketPayload {
		public static final Type<RotateRequest> TYPE = Payloads.type("rotate");
		public static final StreamCodec<RegistryFriendlyByteBuf, RotateRequest> CODEC = StreamCodec.composite(
				BlockPos.STREAM_CODEC.cast(), RotateRequest::board, RotateRequest::new);
		@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	/** Play a move on the board anchored at {@code board} ({@link dev.tggamesyt.checkmate.chess.ChessGame.Move#encode()}). */
	public record MoveRequest(BlockPos board, int move) implements CustomPacketPayload {
		public static final Type<MoveRequest> TYPE = Payloads.type("move");
		public static final StreamCodec<RegistryFriendlyByteBuf, MoveRequest> CODEC = StreamCodec.composite(
				BlockPos.STREAM_CODEC.cast(), MoveRequest::board, ByteBufCodecs.VAR_INT.cast(), MoveRequest::move, MoveRequest::new);
		@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	/** Possess the piece on {@code square} of the board anchored at {@code board}; square -1 = let go. */
	public record PossessRequest(BlockPos board, int square) implements CustomPacketPayload {
		public static final Type<PossessRequest> TYPE = Payloads.type("possess");
		public static final StreamCodec<RegistryFriendlyByteBuf, PossessRequest> CODEC = StreamCodec.composite(
				BlockPos.STREAM_CODEC.cast(), PossessRequest::board, ByteBufCodecs.VAR_INT.cast(), PossessRequest::square, PossessRequest::new);
		@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	/** A button on a screen's player bar (or the game-over card) for {@code white}'s side of the board at {@code board}. */
	public record ScreenAction(BlockPos board, boolean white, Action action) implements CustomPacketPayload {
		public enum Action { OFFER_DRAW, RESIGN, ACCEPT_DRAW, DECLINE_DRAW, NEW_GAME }

		public static final Type<ScreenAction> TYPE = Payloads.type("screen_action");
		public static final StreamCodec<RegistryFriendlyByteBuf, ScreenAction> CODEC = StreamCodec.composite(
				BlockPos.STREAM_CODEC.cast(), ScreenAction::board, ByteBufCodecs.BOOL.cast(), ScreenAction::white,
				ByteBufCodecs.VAR_INT.cast().map(i -> Action.values()[Math.floorMod(i, Action.values().length)], Action::ordinal), ScreenAction::action,
				ScreenAction::new);
		@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	/** Start a new game on the board anchored at {@code board}. */
	public record ResetRequest(BlockPos board) implements CustomPacketPayload {
		public static final Type<ResetRequest> TYPE = Payloads.type("reset");
		public static final StreamCodec<RegistryFriendlyByteBuf, ResetRequest> CODEC = StreamCodec.composite(
				BlockPos.STREAM_CODEC.cast(), ResetRequest::board, ResetRequest::new);
		@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}
}
