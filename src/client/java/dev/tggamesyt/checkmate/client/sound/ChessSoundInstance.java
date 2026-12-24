package dev.tggamesyt.checkmate.client.sound;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;

/** A chess.com sound that bypasses sounds.json: it resolves to its own {@link Sound} without the registry. */
public class ChessSoundInstance extends AbstractSoundInstance {
	/** Audible over a whole 64x64 board. */
	private static final int RANGE = 48;

	public ChessSoundInstance(String name, double x, double y, double z) {
		super(ChessSounds.location(name), SoundSource.BLOCKS, RandomSource.create());
		this.x = x;
		this.y = y;
		this.z = z;
	}

	@Override
	public boolean resolveAndSelectSound(SoundManager soundManager) {
		this.sound = new Sound(this.identifier, ConstantFloat.of(1.0F), ConstantFloat.of(1.0F), 1, Sound.Type.FILE, false, false, RANGE);
		this.soundEvent = new WeighedSoundEvents(Component.translatable("subtitles.checkmate.chess"));
		this.soundEvent.addSound(this.sound);
		return true;
	}
}
