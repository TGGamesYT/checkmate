package dev.tggamesyt.checkmate.client.sound;

import dev.tggamesyt.checkmate.Checkmate;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * chess.com's own sounds, fetched from their CDN when the game loads (never shipped in the jar).
 * The MP3s are cached in {@code .minecraft/checkmate/sounds}, decoded to mono PCM with JLayer
 * (Minecraft itself only decodes Vorbis) and handed to the sound engine by
 * {@link dev.tggamesyt.checkmate.client.mixin.SoundBufferLibraryMixin}.
 */
public final class ChessSounds {
	public static final String GAME_START = "game-start", GAME_END = "game-end", CAPTURE = "capture", CASTLE = "castle",
			PREMOVE = "premove", MOVE_SELF = "move-self", MOVE_OPPONENT = "move-opponent", MOVE_CHECK = "move-check",
			PROMOTE = "promote", NOTIFY = "notify", ILLEGAL = "illegal", TEN_SECONDS = "tenseconds";
	public static final List<String> ALL = List.of(GAME_START, GAME_END, CAPTURE, CASTLE, PREMOVE, MOVE_SELF,
			MOVE_OPPONENT, MOVE_CHECK, PROMOTE, NOTIFY, ILLEGAL, TEN_SECONDS);

	private static final String CDN = "https://images.chesscomfiles.com/chess-themes/sounds/_MP3_/default/";
	/** Resource path prefix the mixin recognises: {@code checkmate:sounds/chesscom/<name>.ogg}. */
	public static final String PATH_PREFIX = "sounds/chesscom/";

	/** Decoded mono 16-bit little-endian PCM. */
	public record Pcm(byte[] data, int sampleRate) {}

	private static final Map<String, Pcm> DECODED = new ConcurrentHashMap<>();

	private ChessSounds() {}

	public static void loadAsync() {
		Thread t = new Thread(ChessSounds::loadAll, "Checkmate sound download");
		t.setDaemon(true);
		t.start();
	}

	private static void loadAll() {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("checkmate").resolve("sounds");
		HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
				.proxy(java.net.ProxySelector.getDefault()) // honour the JVM's proxy settings
				.followRedirects(HttpClient.Redirect.NORMAL).build();
		for (String name : ALL) {
			try {
				Path file = dir.resolve(name + ".mp3");
				if (!Files.isRegularFile(file) || Files.size(file) == 0) {
					Files.createDirectories(dir);
					HttpRequest req = HttpRequest.newBuilder(URI.create(CDN + name + ".mp3"))
							.timeout(Duration.ofSeconds(20)).header("User-Agent", "checkmate-minecraft-mod").GET().build();
					HttpResponse<byte[]> res = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
					if (res.statusCode() != 200 || res.body().length == 0) {
						Checkmate.LOGGER.warn("chess.com sound {}: HTTP {}", name, res.statusCode());
						continue;
					}
					Path tmp = dir.resolve(name + ".mp3.part");
					Files.write(tmp, res.body());
					Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
				}
				DECODED.put(name, decode(Files.readAllBytes(file)));
			} catch (Exception e) {
				Checkmate.LOGGER.warn("Could not load chess.com sound {}: {}", name, e.toString());
			}
		}
		Checkmate.LOGGER.info("Loaded {}/{} chess.com sounds", DECODED.size(), ALL.size());
	}

	/** MP3 → mono 16-bit PCM (positional sounds in OpenAL must be mono). */
	static Pcm decode(byte[] mp3) throws Exception {
		Bitstream in = new Bitstream(new ByteArrayInputStream(mp3));
		Decoder decoder = new Decoder();
		ByteArrayOutputStream out = new ByteArrayOutputStream(mp3.length * 12);
		int rate = 0;
		try {
			Header h;
			while ((h = in.readFrame()) != null) {
				SampleBuffer buf = (SampleBuffer) decoder.decodeFrame(h, in);
				rate = buf.getSampleFrequency();
				int ch = buf.getChannelCount();
				short[] s = buf.getBuffer();
				int n = buf.getBufferLength();
				for (int i = 0; i + ch - 1 < n; i += ch) {
					int v = 0;
					for (int c = 0; c < ch; c++) v += s[i + c];
					v /= ch;
					out.write(v & 0xFF);
					out.write((v >> 8) & 0xFF);
				}
				in.closeFrame();
			}
		} finally {
			in.close();
		}
		if (rate == 0) throw new IllegalStateException("no MP3 frames");
		return new Pcm(out.toByteArray(), rate);
	}

	public static Pcm pcm(String name) {
		return DECODED.get(name);
	}

	public static boolean ready(String name) {
		return DECODED.containsKey(name);
	}

	/** Sound id {@code checkmate:chesscom/<name>}; the engine asks the buffer library for {@code sounds/chesscom/<name>.ogg}. */
	public static Identifier location(String name) {
		return Checkmate.id("chesscom/" + name);
	}

	/** Name back from a buffer path {@code sounds/chesscom/<name>.ogg}, or null. */
	public static String nameFromPath(Identifier path) {
		if (!path.getNamespace().equals(Checkmate.MOD_ID) || !path.getPath().startsWith(PATH_PREFIX)) return null;
		String p = path.getPath().substring(PATH_PREFIX.length());
		if (p.endsWith(".ogg")) p = p.substring(0, p.length() - 4);
		return p;
	}

	/** Plays a chess.com sound at a world position (silently skipped until it has downloaded). */
	public static void play(String name, double x, double y, double z) {
		if (!ready(name)) return;
		Minecraft mc = Minecraft.getInstance();
		mc.getSoundManager().play(new ChessSoundInstance(name, x, y, z));
	}
}
