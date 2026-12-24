package dev.tggamesyt.checkmate.client.mixin;

import com.mojang.blaze3d.audio.SoundBuffer;
import dev.tggamesyt.checkmate.client.sound.ChessSounds;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.sound.sampled.AudioFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Serves the downloaded chess.com sounds (decoded PCM) instead of reading a .ogg from a resource pack. */
@Mixin(SoundBufferLibrary.class)
public abstract class SoundBufferLibraryMixin {
	@Shadow @Final private Map<Identifier, CompletableFuture<SoundBuffer>> cache;

	@Inject(method = "getCompleteBuffer", at = @At("HEAD"), cancellable = true)
	private void checkmate$chessComSound(Identifier location, CallbackInfoReturnable<CompletableFuture<SoundBuffer>> cir) {
		String name = ChessSounds.nameFromPath(location);
		if (name == null) return;
		ChessSounds.Pcm pcm = ChessSounds.pcm(name);
		if (pcm == null) return;
		// cached like vanilla buffers, so a resource reload's clear() frees the OpenAL buffer
		cir.setReturnValue(this.cache.computeIfAbsent(location, l -> {
			ByteBuffer data = ByteBuffer.allocateDirect(pcm.data().length).order(ByteOrder.nativeOrder());
			data.put(pcm.data()).flip();
			return CompletableFuture.completedFuture(new SoundBuffer(data, new AudioFormat(pcm.sampleRate(), 16, 1, true, false)));
		}));
	}
}
