#include "notation.hpp"

#include "movegen.hpp"

#include <cctype>

namespace archon {

std::string square_to_string(Square s) {
    if (s == NO_SQ) return "-";
    std::string out(2, ' ');
    out[0] = static_cast<char>('a' + file_of(s));
    out[1] = static_cast<char>('1' + rank_of(s));
    return out;
}

Square string_to_square(std::string_view s) {
    if (s.size() != 2) return NO_SQ;
    const int f = s[0] - 'a';
    const int r = s[1] - '1';
    if (!is_valid_sq(f, r)) return NO_SQ;
    return make_square(f, r);
}

std::string move_to_uci(Move m) {
    if (m.is_none()) return "0000";
    std::string out;
    out.reserve(5);
    out += static_cast<char>('a' + file_of(m.from()));
    out += static_cast<char>('1' + rank_of(m.from()));
    out += static_cast<char>('a' + file_of(m.to()));
    out += static_cast<char>('1' + rank_of(m.to()));
    if (m.is_promotion()) {
        out += piece_type_char_lower(m.promo_type());
    }
    return out;
}

Move uci_to_move(const Position& pos, std::string_view uci) {
    if (uci.size() < 4 || uci.size() > 5) return MOVE_NONE;
    const Square from = string_to_square(uci.substr(0, 2));
    const Square to = string_to_square(uci.substr(2, 2));
    if (from == NO_SQ || to == NO_SQ) return MOVE_NONE;

    PieceType promo = NO_PIECE_TYPE;
    if (uci.size() == 5) {
        const char pc = static_cast<char>(std::tolower(static_cast<unsigned char>(uci[4])));
        switch (pc) {
            case 'n': promo = KNIGHT; break;
            case 'b': promo = BISHOP; break;
            case 'r': promo = ROOK; break;
            case 'q': promo = QUEEN; break;
            default: return MOVE_NONE;
        }
    }

    MoveList legal;
    generate_legal(pos, legal);
    for (const Move m : legal) {
        if (m.from() == from && m.to() == to) {
            if (m.is_promotion()) {
                if (m.promo_type() == promo) return m;
            } else if (promo == NO_PIECE_TYPE) {
                return m;
            }
        }
    }
    return MOVE_NONE;
}

std::string move_to_san(const Position& pos, Move m) {
    if (m.is_none()) return "";

    std::string out;
    const Square from = m.from();
    const Square to = m.to();
    const Piece p = pos.piece_on(from);
    const PieceType pt = piece_type(p);

    if (m.flag() == FLAG_CASTLE_KING) {
        out = "O-O";
    } else if (m.flag() == FLAG_CASTLE_QUEEN) {
        out = "O-O-O";
    } else if (pt == PAWN) {
        if (m.is_capture()) {
            out.push_back(static_cast<char>('a' + file_of(from)));
            out.push_back('x');
        }
        out += square_to_string(to);
        if (m.is_promotion()) {
            out.push_back('=');
            out.push_back(piece_type_char_upper(m.promo_type()));
        }
    } else {
        out.push_back(piece_type_char_upper(pt));

        // Disambiguation across legal moves of the same piece type targeting `to`.
        MoveList legal;
        generate_legal(pos, legal);
        bool conflict = false;
        bool same_file = false;
        bool same_rank = false;
        for (const Move other : legal) {
            if (other == m) continue;
            if (other.to() == to && piece_type(pos.piece_on(other.from())) == pt) {
                conflict = true;
                if (file_of(other.from()) == file_of(from)) same_file = true;
                if (rank_of(other.from()) == rank_of(from)) same_rank = true;
            }
        }
        if (conflict) {
            if (!same_file) {
                out.push_back(static_cast<char>('a' + file_of(from)));
            } else if (!same_rank) {
                out.push_back(static_cast<char>('1' + rank_of(from)));
            } else {
                out += square_to_string(from);
            }
        }
        if (m.is_capture()) out.push_back('x');
        out += square_to_string(to);
    }

    // Check / checkmate suffix.
    if (pos.gives_check(m)) {
        Position tmp;
        StateInfo tmp_root{};
        StateInfo next_st{};
        tmp.set_fen(pos.to_fen(), &tmp_root);
        tmp.make_move(m, &next_st);
        out.push_back(has_legal_move(tmp) ? '+' : '#');
    }
    return out;
}

Move san_to_move(const Position& pos, std::string_view san) {
    // Strip trailing check/mate/annotation glyphs.
    std::string clean;
    clean.reserve(san.size());
    for (char ch : san) {
        if (ch == '+' || ch == '#' || ch == '!' || ch == '?') continue;
        clean.push_back(ch);
    }
    if (clean.empty()) return MOVE_NONE;

    // Normalize castling ("0-0" / "O-O").
    if (clean == "O-O" || clean == "0-0") {
        MoveList legal;
        generate_legal(pos, legal);
        for (const Move m : legal) {
            if (m.flag() == FLAG_CASTLE_KING) return m;
        }
        return MOVE_NONE;
    }
    if (clean == "O-O-O" || clean == "0-0-0") {
        MoveList legal;
        generate_legal(pos, legal);
        for (const Move m : legal) {
            if (m.flag() == FLAG_CASTLE_QUEEN) return m;
        }
        return MOVE_NONE;
    }

    PieceType promo = NO_PIECE_TYPE;
    const size_t eq_pos = clean.find('=');
    if (eq_pos != std::string::npos) {
        if (eq_pos + 1 >= clean.size()) return MOVE_NONE;
        const char pc = static_cast<char>(std::toupper(static_cast<unsigned char>(clean[eq_pos + 1])));
        switch (pc) {
            case 'N': promo = KNIGHT; break;
            case 'B': promo = BISHOP; break;
            case 'R': promo = ROOK; break;
            case 'Q': promo = QUEEN; break;
            default: return MOVE_NONE;
        }
        clean.resize(eq_pos);
    } else if (clean.size() >= 3) {
        // Handle promotion without '=' (e.g. "e8Q").
        const char last = clean.back();
        if (last == 'Q' || last == 'R' || last == 'B' || last == 'N') {
            switch (last) {
                case 'N': promo = KNIGHT; break;
                case 'B': promo = BISHOP; break;
                case 'R': promo = ROOK; break;
                case 'Q': promo = QUEEN; break;
                default: break;
            }
            clean.pop_back();
        }
    }

    // Remove capture marker.
    std::string stripped;
    stripped.reserve(clean.size());
    for (char ch : clean) {
        if (ch != 'x' && ch != 'X' && ch != ':' && ch != '-') stripped.push_back(ch);
    }
    if (stripped.size() < 2) return MOVE_NONE;

    const Square to = string_to_square(std::string_view(stripped).substr(stripped.size() - 2, 2));
    if (to == NO_SQ) return MOVE_NONE;
    stripped.resize(stripped.size() - 2);

    PieceType pt = PAWN;
    size_t idx = 0;
    if (!stripped.empty()) {
        switch (stripped[0]) {
            case 'N': pt = KNIGHT; idx = 1; break;
            case 'B': pt = BISHOP; idx = 1; break;
            case 'R': pt = ROOK;   idx = 1; break;
            case 'Q': pt = QUEEN;  idx = 1; break;
            case 'K': pt = KING;   idx = 1; break;
            default:  pt = PAWN;   idx = 0; break;
        }
    }

    int disamb_file = -1;
    int disamb_rank = -1;
    for (; idx < stripped.size(); ++idx) {
        const char ch = stripped[idx];
        if (ch >= 'a' && ch <= 'h') disamb_file = ch - 'a';
        else if (ch >= '1' && ch <= '8') disamb_rank = ch - '1';
        else return MOVE_NONE;
    }

    MoveList legal;
    generate_legal(pos, legal);
    Move found = MOVE_NONE;
    for (const Move m : legal) {
        if (m.to() != to) continue;
        if (piece_type(pos.piece_on(m.from())) != pt) continue;
        if (disamb_file != -1 && file_of(m.from()) != disamb_file) continue;
        if (disamb_rank != -1 && rank_of(m.from()) != disamb_rank) continue;
        if (m.is_promotion() != (promo != NO_PIECE_TYPE)) continue;
        if (promo != NO_PIECE_TYPE && m.promo_type() != promo) continue;
        if (!found.is_none()) return MOVE_NONE; // ambiguous
        found = m;
    }
    return found;
}

} // namespace archon
