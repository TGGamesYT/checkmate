package dev.tggamesyt.checkmate.chess;

import java.util.ArrayList;
import java.util.List;

/**
 * Full chess rules: legal move generation, castling, en passant, promotion, check/mate/stalemate,
 * 50-move rule, threefold repetition and insufficient material.
 * Squares are 0..63, index = rank * 8 + file (a1 = 0, h8 = 63).
 * Pieces: 0 empty, 1..6 white P N B R Q K, 9..14 black (8 | type).
 */
public final class ChessGame {
	public static final int EMPTY = 0, PAWN = 1, KNIGHT = 2, BISHOP = 3, ROOK = 4, QUEEN = 5, KING = 6, BLACK = 8;
	public static final int WK = 1, WQ = 2, BK = 4, BQ = 8;
	public static final String START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

	public enum Status { ONGOING, CHECKMATE, STALEMATE, DRAW_FIFTY, DRAW_REPETITION, DRAW_MATERIAL,
		/** The side to move ran out of time and lost; set by the board's clock, not by the rules. */
		TIMEOUT,
		/** The side to move ran out of time but the other side cannot mate: a draw. */
		DRAW_TIMEOUT,
		/** A player resigned (from a screen's resign button). */
		WHITE_RESIGNED, BLACK_RESIGNED,
		/** A draw offer was accepted. */
		DRAW_AGREED }

	public final int[] board = new int[64];
	public boolean whiteToMove = true;
	public int castling = WK | WQ | BK | BQ;
	public int epSquare = -1;
	public int halfmove = 0, fullmove = 1;
	public Status status = Status.ONGOING;
	/** Position keys since the last irreversible move, for threefold repetition. */
	public final List<String> history = new ArrayList<>();

	/** Last move, for highlights, animation and sound. ply counts every move made since the game started. */
	public int ply = 0;
	public int lastFrom = -1, lastTo = -1;
	public int lastMoved = EMPTY;      // piece that moved (pawn for promotions)
	public int lastCaptured = EMPTY;
	public int lastCaptureSquare = -1; // differs from lastTo for en passant
	public int lastRookFrom = -1, lastRookTo = -1;
	public int lastPromotion = EMPTY;
	public boolean lastCheck = false;

	public ChessGame() {
		reset();
	}

	private ChessGame(boolean blank) {}

	public static boolean isWhite(int piece) { return piece != EMPTY && (piece & BLACK) == 0; }
	public static int type(int piece) { return piece & 7; }
	public static int file(int sq) { return sq & 7; }
	public static int rank(int sq) { return sq >> 3; }
	public static int sq(int file, int rank) { return rank * 8 + file; }

	// ------------------------------------------------------------------ moves

	/** A move: from, to, promotion piece type (0 if none). */
	public record Move(int from, int to, int promotion) {
		public int encode() { return from | to << 6 | promotion << 12; }
		public static Move decode(int v) { return new Move(v & 63, v >> 6 & 63, v >> 12 & 7); }
	}

	private static final int[] KNIGHT_D = {-17, -15, -10, -6, 6, 10, 15, 17};
	private static final int[] KING_D = {-9, -8, -7, -1, 1, 7, 8, 9};
	private static final int[] BISHOP_D = {-9, -7, 7, 9};
	private static final int[] ROOK_D = {-8, -1, 1, 8};

	/** Stepping {@code d} from {@code from} stays on the board without wrapping round a file edge. */
	private static boolean step(int from, int d) {
		int to = from + d;
		if (to < 0 || to > 63) return false;
		return Math.abs(file(to) - file(from)) <= 2;
	}

	public boolean isAttacked(int square, boolean byWhite) {
		int pawn = byWhite ? PAWN : PAWN | BLACK;
		int f = file(square), r = rank(square);
		int pr = byWhite ? r - 1 : r + 1;
		if (pr >= 0 && pr < 8) {
			if (f > 0 && board[sq(f - 1, pr)] == pawn) return true;
			if (f < 7 && board[sq(f + 1, pr)] == pawn) return true;
		}
		int side = byWhite ? 0 : BLACK;
		for (int d : KNIGHT_D) if (step(square, d) && board[square + d] == (KNIGHT | side)) return true;
		for (int d : KING_D) if (step(square, d) && board[square + d] == (KING | side)) return true;
		for (int d : BISHOP_D) {
			int s = square;
			while (step(s, d) && Math.abs(file(s + d) - file(s)) == 1) {
				s += d;
				int p = board[s];
				if (p != EMPTY) {
					if (p == (BISHOP | side) || p == (QUEEN | side)) return true;
					break;
				}
			}
		}
		for (int d : ROOK_D) {
			int s = square;
			while (step(s, d) && (d == 8 || d == -8 || rank(s + d) == rank(s))) {
				s += d;
				int p = board[s];
				if (p != EMPTY) {
					if (p == (ROOK | side) || p == (QUEEN | side)) return true;
					break;
				}
			}
		}
		return false;
	}

	public int kingSquare(boolean white) {
		int k = white ? KING : KING | BLACK;
		for (int i = 0; i < 64; i++) if (board[i] == k) return i;
		return -1;
	}

	public boolean inCheck(boolean white) {
		int k = kingSquare(white);
		return k >= 0 && isAttacked(k, !white);
	}

	private void pseudoMoves(List<Move> out) {
		boolean w = whiteToMove;
		for (int from = 0; from < 64; from++) {
			int p = board[from];
			if (p == EMPTY || isWhite(p) != w) continue;
			int t = type(p);
			switch (t) {
				case PAWN -> {
					int dir = w ? 8 : -8;
					int startRank = w ? 1 : 6, lastRank = w ? 7 : 0;
					int one = from + dir;
					if (one >= 0 && one < 64 && board[one] == EMPTY) {
						addPawn(out, from, one, lastRank);
						int two = one + dir;
						if (rank(from) == startRank && board[two] == EMPTY) out.add(new Move(from, two, 0));
					}
					for (int df : new int[] {-1, 1}) {
						int f = file(from) + df;
						if (f < 0 || f > 7 || one < 0 || one > 63) continue;
						int to = sq(f, rank(one));
						int target = board[to];
						if ((target != EMPTY && isWhite(target) != w) || to == epSquare) addPawn(out, from, to, lastRank);
					}
				}
				case KNIGHT -> { for (int d : KNIGHT_D) if (step(from, d)) addIfFree(out, from, from + d); }
				case KING -> {
					for (int d : KING_D) if (step(from, d)) addIfFree(out, from, from + d);
					castles(out, from);
				}
				case BISHOP, ROOK, QUEEN -> {
					int[][] sets = t == BISHOP ? new int[][] {BISHOP_D} : t == ROOK ? new int[][] {ROOK_D} : new int[][] {BISHOP_D, ROOK_D};
					for (int[] set : sets) for (int d : set) {
						int s = from;
						while (step(s, d) && (d == 8 || d == -8 || (Math.abs(d) == 1 ? rank(s + d) == rank(s) : Math.abs(file(s + d) - file(s)) == 1))) {
							s += d;
							if (board[s] == EMPTY) out.add(new Move(from, s, 0));
							else {
								if (isWhite(board[s]) != w) out.add(new Move(from, s, 0));
								break;
							}
						}
					}
				}
				default -> {}
			}
		}
	}

	private void addPawn(List<Move> out, int from, int to, int lastRank) {
		if (rank(to) == lastRank) {
			for (int promo : new int[] {QUEEN, KNIGHT, ROOK, BISHOP}) out.add(new Move(from, to, promo));
		} else out.add(new Move(from, to, 0));
	}

	private void addIfFree(List<Move> out, int from, int to) {
		int target = board[to];
		if (target == EMPTY || isWhite(target) != whiteToMove) out.add(new Move(from, to, 0));
	}

	private void castles(List<Move> out, int from) {
		boolean w = whiteToMove;
		int home = w ? 4 : 60;
		if (from != home || inCheck(w)) return;
		int rook = w ? ROOK : ROOK | BLACK;
		if ((castling & (w ? WK : BK)) != 0 && board[home + 1] == EMPTY && board[home + 2] == EMPTY && board[home + 3] == rook
				&& !isAttacked(home + 1, !w) && !isAttacked(home + 2, !w)) out.add(new Move(from, home + 2, 0));
		if ((castling & (w ? WQ : BQ)) != 0 && board[home - 1] == EMPTY && board[home - 2] == EMPTY && board[home - 3] == EMPTY && board[home - 4] == rook
				&& !isAttacked(home - 1, !w) && !isAttacked(home - 2, !w)) out.add(new Move(from, home - 2, 0));
	}

	public List<Move> legalMoves() {
		List<Move> pseudo = new ArrayList<>();
		pseudoMoves(pseudo);
		List<Move> legal = new ArrayList<>();
		for (Move m : pseudo) {
			ChessGame copy = copyPosition();
			copy.applyRaw(m);
			if (!copy.inCheck(whiteToMove)) legal.add(m);
		}
		return legal;
	}

	/** A move the piece could make if it were not for check (chess.com plays its "illegal" sound for those). */
	public boolean isPseudoMove(int from, int to) {
		List<Move> pseudo = new ArrayList<>();
		pseudoMoves(pseudo);
		for (Move m : pseudo) if (m.from() == from && m.to() == to) return true;
		return false;
	}

	/** Whether {@code white} still has mating material (for "timeout vs insufficient material"). */
	public boolean hasMatingMaterial(boolean white) {
		int minors = 0;
		for (int i = 0; i < 64; i++) {
			int p = board[i];
			if (p == EMPTY || isWhite(p) != white) continue;
			int t = type(p);
			if (t == PAWN || t == ROOK || t == QUEEN) return true;
			if (t == KNIGHT || t == BISHOP) minors++;
		}
		return minors >= 2;
	}

	public List<Move> legalMovesFrom(int from) {
		List<Move> out = new ArrayList<>();
		if (status != Status.ONGOING) return out;
		for (Move m : legalMoves()) if (m.from() == from) out.add(m);
		return out;
	}

	public Move findLegal(int from, int to, int promotion) {
		if (status != Status.ONGOING) return null;
		for (Move m : legalMoves()) {
			if (m.from() == from && m.to() == to && (m.promotion() == 0 || m.promotion() == promotion)) return m;
		}
		return null;
	}

	/** Pieces were put on the board by hand: castling and en passant only where still possible, status anew. */
	public void edited() {
		if (board[4] != KING) castling &= ~(WK | WQ);
		if (board[60] != (KING | BLACK)) castling &= ~(BK | BQ);
		if (board[7] != ROOK) castling &= ~WK;
		if (board[0] != ROOK) castling &= ~WQ;
		if (board[63] != (ROOK | BLACK)) castling &= ~BK;
		if (board[56] != (ROOK | BLACK)) castling &= ~BQ;
		epSquare = -1;
		history.clear();
		history.add(positionKey());
		lastCheck = inCheck(whiteToMove);
		updateStatus();
	}

	/** Material of {@code white} minus the other side's, in pawns (minor 3, rook 5, queen 9). */
	public int materialBalance(boolean white) {
		int[] value = {0, 1, 3, 3, 5, 9, 0};
		int sum = 0;
		for (int p : board) if (p != EMPTY) sum += isWhite(p) == white ? value[type(p)] : -value[type(p)];
		return sum;
	}

	private ChessGame copyPosition() {
		ChessGame g = new ChessGame(true);
		System.arraycopy(board, 0, g.board, 0, 64);
		g.whiteToMove = whiteToMove;
		g.castling = castling;
		g.epSquare = epSquare;
		return g;
	}

	/** Moves pieces and updates castling/en passant/side to move; records last-move info. No legality check. */
	private void applyRaw(Move m) {
		int p = board[m.from()];
		int captured = board[m.to()];
		int captureSquare = captured != EMPTY ? m.to() : -1;
		lastRookFrom = lastRookTo = -1;
		if (type(p) == PAWN && m.to() == epSquare && captured == EMPTY) {
			captureSquare = sq(file(m.to()), rank(m.from()));
			captured = board[captureSquare];
			board[captureSquare] = EMPTY;
		}
		board[m.to()] = m.promotion() != 0 ? (m.promotion() | (p & BLACK)) : p;
		board[m.from()] = EMPTY;
		if (type(p) == KING && Math.abs(m.to() - m.from()) == 2) {
			boolean kingside = m.to() > m.from();
			int rf = kingside ? m.from() + 3 : m.from() - 4, rt = kingside ? m.from() + 1 : m.from() - 1;
			board[rt] = board[rf];
			board[rf] = EMPTY;
			lastRookFrom = rf;
			lastRookTo = rt;
		}
		epSquare = type(p) == PAWN && Math.abs(m.to() - m.from()) == 16 ? (m.from() + m.to()) / 2 : -1;
		for (int s : new int[] {m.from(), m.to()}) {
			if (s == 4) castling &= ~(WK | WQ);
			if (s == 60) castling &= ~(BK | BQ);
			if (s == 0) castling &= ~WQ;
			if (s == 7) castling &= ~WK;
			if (s == 56) castling &= ~BQ;
			if (s == 63) castling &= ~BK;
		}
		whiteToMove = !whiteToMove;
		lastFrom = m.from();
		lastTo = m.to();
		lastMoved = p;
		lastCaptured = captured;
		lastCaptureSquare = captureSquare;
		lastPromotion = m.promotion();
	}

	/** Plays a legal move (caller checks with {@link #findLegal}). */
	public void play(Move m) {
		int p = board[m.from()];
		boolean irreversible = type(p) == PAWN || board[m.to()] != EMPTY || (type(p) == PAWN && m.to() == epSquare);
		applyRaw(m);
		halfmove = irreversible || lastCaptured != EMPTY ? 0 : halfmove + 1;
		if (whiteToMove) fullmove++;
		if (irreversible || lastCaptured != EMPTY) history.clear();
		history.add(positionKey());
		ply++;
		lastCheck = inCheck(whiteToMove);
		updateStatus();
	}

	private void updateStatus() {
		if (legalMoves().isEmpty()) status = lastCheck ? Status.CHECKMATE : Status.STALEMATE;
		else if (insufficientMaterial()) status = Status.DRAW_MATERIAL;
		else if (halfmove >= 100) status = Status.DRAW_FIFTY;
		else {
			String key = positionKey();
			int n = 0;
			for (String k : history) if (k.equals(key)) n++;
			status = n >= 3 ? Status.DRAW_REPETITION : Status.ONGOING;
		}
	}

	private boolean insufficientMaterial() {
		int minors = 0, bishopsLight = 0, bishopsDark = 0;
		for (int i = 0; i < 64; i++) {
			int t = type(board[i]);
			if (t == PAWN || t == ROOK || t == QUEEN) return false;
			if (t == KNIGHT) minors++;
			if (t == BISHOP) {
				minors++;
				if ((file(i) + rank(i)) % 2 == 0) bishopsDark++; else bishopsLight++;
			}
		}
		if (minors <= 1) return true;
		// only bishops, all on one colour
		return minors == bishopsLight + bishopsDark && (bishopsLight == 0 || bishopsDark == 0);
	}

	/** White won (true), black won (false); only meaningful for CHECKMATE. */
	public boolean whiteWon() { return !whiteToMove; }

	// ------------------------------------------------------------------ FEN

	private String positionKey() {
		String fen = toFen();
		int cut = fen.lastIndexOf(' ', fen.lastIndexOf(' ') - 1);
		return fen.substring(0, cut);
	}

	public String toFen() {
		StringBuilder sb = new StringBuilder();
		for (int r = 7; r >= 0; r--) {
			int empty = 0;
			for (int f = 0; f < 8; f++) {
				int p = board[sq(f, r)];
				if (p == EMPTY) { empty++; continue; }
				if (empty > 0) { sb.append(empty); empty = 0; }
				char c = " pnbrqk".charAt(type(p));
				sb.append(isWhite(p) ? Character.toUpperCase(c) : c);
			}
			if (empty > 0) sb.append(empty);
			if (r > 0) sb.append('/');
		}
		sb.append(whiteToMove ? " w " : " b ");
		String c = ((castling & WK) != 0 ? "K" : "") + ((castling & WQ) != 0 ? "Q" : "") + ((castling & BK) != 0 ? "k" : "") + ((castling & BQ) != 0 ? "q" : "");
		sb.append(c.isEmpty() ? "-" : c);
		sb.append(' ').append(epSquare < 0 ? "-" : "" + (char) ('a' + file(epSquare)) + (rank(epSquare) + 1));
		sb.append(' ').append(halfmove).append(' ').append(fullmove);
		return sb.toString();
	}

	public void load(String fen) {
		String[] parts = fen.trim().split("\\s+");
		java.util.Arrays.fill(board, EMPTY);
		int r = 7, f = 0;
		for (char ch : parts[0].toCharArray()) {
			if (ch == '/') { r--; f = 0; }
			else if (Character.isDigit(ch)) f += ch - '0';
			else {
				int t = " pnbrqk".indexOf(Character.toLowerCase(ch));
				if (t > 0 && r >= 0 && f < 8) board[sq(f++, r)] = Character.isUpperCase(ch) ? t : t | BLACK;
			}
		}
		whiteToMove = parts.length < 2 || parts[1].equals("w");
		castling = 0;
		if (parts.length > 2) for (char ch : parts[2].toCharArray()) castling |= switch (ch) { case 'K' -> WK; case 'Q' -> WQ; case 'k' -> BK; case 'q' -> BQ; default -> 0; };
		epSquare = parts.length > 3 && !parts[3].equals("-") ? sq(parts[3].charAt(0) - 'a', parts[3].charAt(1) - '1') : -1;
		halfmove = parts.length > 4 ? Integer.parseInt(parts[4]) : 0;
		fullmove = parts.length > 5 ? Integer.parseInt(parts[5]) : 1;
	}

	public void reset() {
		load(START_FEN);
		status = Status.ONGOING;
		history.clear();
		history.add(positionKey());
		ply = 0;
		lastFrom = lastTo = lastCaptureSquare = lastRookFrom = lastRookTo = -1;
		lastMoved = lastCaptured = lastPromotion = EMPTY;
		lastCheck = false;
	}
}
