package dev.tggamesyt.checkmate.board;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tggamesyt.checkmate.Checkmate;
import dev.tggamesyt.checkmate.chess.ChessGame;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pieces' hitboxes, read from the piece block models themselves ({@code assets/checkmate/models/piece/*.json}, following
 * parents), so a changed model gets matching collision and click boxes. Same data on server and client.
 * Boxes are in model units (0..1 = one square), before the piece is turned to face the opponent.
 */
public final class PieceShapes {
	private PieceShapes() {}

	private static final String[] NAMES = {"", "pawn", "knight", "bishop", "rook", "queen", "king"};
	/** Per piece code: boxes {minX, minY, minZ, maxX, maxY, maxZ}. */
	private static final List<double[]>[] BOXES = load();

	@SuppressWarnings("unchecked")
	private static List<double[]>[] load() {
		List<double[]>[] out = new List[16];
		for (int t = ChessGame.PAWN; t <= ChessGame.KING; t++) {
			out[t] = boxesOf("white_" + NAMES[t]);
			out[t | ChessGame.BLACK] = boxesOf("black_" + NAMES[t]);
		}
		out[7] = boxesOf("white_king_check");
		out[15] = boxesOf("black_king_check");
		for (int i = 1; i < 16; i++) if (out[i] == null) out[i] = List.of();
		return out;
	}

	/** Elements of piece/{@code name}, from the first model up its parent chain that has any. */
	private static List<double[]> boxesOf(String name) {
		Set<String> seen = new HashSet<>();
		String path = "piece/" + name;
		while (path != null && seen.add(path)) {
			JsonObject model = read(path);
			if (model == null) break;
			if (model.has("elements")) return elements(model.getAsJsonArray("elements"));
			String parent = model.has("parent") ? model.get("parent").getAsString() : null;
			path = parent != null && parent.startsWith(Checkmate.MOD_ID + ":") ? parent.substring(Checkmate.MOD_ID.length() + 1) : null;
		}
		Checkmate.LOGGER.warn("No elements in piece model {}: no hitbox", name);
		return List.of();
	}

	private static @Nullable JsonObject read(String path) {
		try (InputStream in = PieceShapes.class.getResourceAsStream("/assets/" + Checkmate.MOD_ID + "/models/" + path + ".json")) {
			if (in == null) return null;
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (Exception e) {
			Checkmate.LOGGER.warn("Can't read piece model {}", path, e);
			return null;
		}
	}

	private static List<double[]> elements(JsonArray elements) {
		List<double[]> boxes = new ArrayList<>();
		for (JsonElement el : elements) {
			JsonObject o = el.getAsJsonObject();
			double[] from = vec(o.getAsJsonArray("from")), to = vec(o.getAsJsonArray("to"));
			double[] box = {Math.min(from[0], to[0]), Math.min(from[1], to[1]), Math.min(from[2], to[2]),
					Math.max(from[0], to[0]), Math.max(from[1], to[1]), Math.max(from[2], to[2])};
			if (o.has("rotation")) box = rotated(box, o.getAsJsonObject("rotation"));
			for (int i = 0; i < 6; i++) box[i] /= 16.0;
			if (box[3] - box[0] > 1.0E-4 && box[4] - box[1] > 1.0E-4 && box[5] - box[2] > 1.0E-4) boxes.add(box);
		}
		return List.copyOf(boxes);
	}

	private static double[] vec(JsonArray a) {
		return new double[] {a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()};
	}

	/** Bounds of a box turned by an element rotation (angle about one axis through origin). */
	private static double[] rotated(double[] b, JsonObject rot) {
		double angle = Math.toRadians(rot.has("angle") ? rot.get("angle").getAsDouble() : 0);
		if (angle == 0) return b;
		double[] origin = rot.has("origin") ? vec(rot.getAsJsonArray("origin")) : new double[] {8, 8, 8};
		int axis = switch (rot.has("axis") ? rot.get("axis").getAsString() : "y") { case "x" -> 0; case "z" -> 2; default -> 1; };
		int i = (axis + 1) % 3, j = (axis + 2) % 3;
		double cos = Math.cos(angle), sin = Math.sin(angle);
		double[] out = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
		for (int c = 0; c < 8; c++) {
			double[] p = {(c & 1) == 0 ? b[0] : b[3], (c & 2) == 0 ? b[1] : b[4], (c & 4) == 0 ? b[2] : b[5]};
			double pi = p[i] - origin[i], pj = p[j] - origin[j];
			p[i] = origin[i] + pi * cos - pj * sin;
			p[j] = origin[j] + pi * sin + pj * cos;
			for (int k = 0; k < 3; k++) {
				out[k] = Math.min(out[k], p[k]);
				out[k + 3] = Math.max(out[k + 3], p[k]);
			}
		}
		return out;
	}

	/** Model boxes of a piece code (7 / 15: king in check). */
	public static List<double[]> boxes(int piece) {
		return piece > 0 && piece < 16 ? BOXES[piece] : List.of();
	}

	/** Tallest point of a piece in model units. */
	public static double height(int piece) {
		double h = 0;
		for (double[] b : boxes(piece)) h = Math.max(h, b[4]);
		return h;
	}

	/** Yaw the piece models are turned by (models face north, -z = forward; white looks towards black). */
	public static float facing(BoardLayout.WhiteSide side, boolean white) {
		float yaw = switch (side) {
			case SOUTH -> 0;
			case WEST -> -90;
			case NORTH -> 180;
			case EAST -> 90;
		};
		return white ? yaw : yaw + 180;
	}

	/** World-space boxes of the piece standing on square {@code sq} of a board. */
	public static List<AABB> worldBoxes(BoardLayout l, int sq, int piece) {
		double c = l.cell();
		double cx = l.anchor().getX() + (l.u(sq & 7, sq >> 3) + 0.5) * c, cz = l.anchor().getZ() + (l.v(sq & 7, sq >> 3) + 0.5) * c;
		double y0 = l.anchor().getY() + l.surface();
		int turns = Math.floorMod(Math.round(facing(l.white(), ChessGame.isWhite(piece == 7 ? ChessGame.KING : piece)) / 90F), 4);
		List<AABB> out = new ArrayList<>();
		for (double[] b : boxes(piece)) {
			// model x/z centred on the square; turned like the renderer's rotateDegrees(Y, yaw): x' = x cos + z sin, z' = -x sin + z cos
			double x0 = b[0] - 0.5, x1 = b[3] - 0.5, z0 = b[2] - 0.5, z1 = b[5] - 0.5;
			double ax0, ax1, az0, az1;
			switch (turns) {
				case 1 -> { ax0 = z0; ax1 = z1; az0 = -x1; az1 = -x0; } // 90
				case 2 -> { ax0 = -x1; ax1 = -x0; az0 = -z1; az1 = -z0; }
				case 3 -> { ax0 = -z1; ax1 = -z0; az0 = x0; az1 = x1; } // 270
				default -> { ax0 = x0; ax1 = x1; az0 = z0; az1 = z1; }
			}
			out.add(new AABB(cx + ax0 * c, y0 + b[1] * c, cz + az0 * c, cx + ax1 * c, y0 + b[4] * c, cz + az1 * c));
		}
		return out;
	}

	/**
	 * Collision shapes of all pieces on boards in {@code level} touching {@code area}. A possessed piece has none (its
	 * player is it), a possessing player passes through the pieces they may capture, to walk onto those squares, and
	 * anything already inside a piece (a player who just let go of it) passes through that piece until it has walked out.
	 */
	public static void collisions(Level level, @Nullable Entity source, AABB area, List<VoxelShape> out) {
		synchronized (ChessBoardBlockEntity.LOOSE) {
			for (ChessBoardBlockEntity be : ChessBoardBlockEntity.LOOSE.keySet()) {
				var p = be.getBlockPos();
				if (be.getLevel() != level || be.isRemoved() || be.loosePiece() == ChessGame.EMPTY) continue;
				if (area.maxX < p.getX() || area.minX > p.getX() + 1 || area.maxZ < p.getZ() || area.minZ > p.getZ() + 1
						|| area.maxY < p.getY() || area.minY > p.getY() + 3) continue;
				List<AABB> boxes = worldBoxes(be.looseLayout(), ChessBoardBlockEntity.LOOSE_SQUARE, be.loosePiece());
				AABB body = source == null ? null : source.getBoundingBox().deflate(1.0E-4);
				if (body != null && boxes.stream().anyMatch(body::intersects)) continue;
				for (AABB box : boxes) if (box.intersects(area)) out.add(Shapes.create(box));
			}
		}
		synchronized (ChessBoardBlockEntity.ANCHORS) {
			if (ChessBoardBlockEntity.ANCHORS.isEmpty()) return;
			for (ChessBoardBlockEntity be : ChessBoardBlockEntity.ANCHORS.keySet()) {
				BoardLayout l = be.layout();
				if (l == null || be.getLevel() != level || be.isRemoved()) continue;
				double x0 = l.anchor().getX(), z0 = l.anchor().getZ(), y0 = l.anchor().getY() + l.surface();
				if (area.maxX < x0 || area.minX > x0 + l.size() || area.maxZ < z0 || area.minZ > z0 + l.size()
						|| area.maxY < y0 || area.minY > y0 + 2 * l.cell()) continue;
				ChessGame g = be.game();
				int possessed = be.possessSquare();
				Set<Integer> passable = Set.of();
				if (possessed >= 0 && source != null && source.getUUID().equals(be.possessor())) {
					Set<Integer> targets = new HashSet<>();
					for (ChessGame.Move m : g.legalMovesFrom(possessed)) targets.add(m.to());
					passable = targets;
				}
				int checked = g.status == ChessGame.Status.ONGOING && g.inCheck(g.whiteToMove) ? g.kingSquare(g.whiteToMove) : -1;
				AABB body = source == null ? null : source.getBoundingBox().deflate(1.0E-4);
				for (int sq = 0; sq < 64; sq++) {
					int piece = g.board[sq];
					if (piece == ChessGame.EMPTY || sq == possessed || passable.contains(sq)) continue;
					if (sq == checked) piece = ChessGame.isWhite(piece) ? 7 : 15;
					List<AABB> boxes = worldBoxes(l, sq, piece);
					if (body != null && boxes.stream().anyMatch(body::intersects)) continue; // inside it: let them walk out
					for (AABB box : boxes) if (box.intersects(area)) out.add(Shapes.create(box));
				}
			}
		}
	}

	/** Distance along the ray to the nearest box of the piece on {@code sq}, or -1. */
	public static double rayHit(BoardLayout l, int sq, int piece, Vec3 from, Vec3 to) {
		double best = -1;
		for (AABB box : worldBoxes(l, sq, piece)) {
			var hit = box.clip(from, to);
			if (hit.isPresent()) {
				double d = hit.get().distanceTo(from);
				if (best < 0 || d < best) best = d;
			} else if (box.contains(from)) {
				return 0;
			}
		}
		return best;
	}
}
