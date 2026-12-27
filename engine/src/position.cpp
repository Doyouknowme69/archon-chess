#include "position.hpp"

#include "movegen.hpp"
#include "zobrist.hpp"

#include <algorithm>
#include <cctype>
#include <sstream>

namespace archon {

namespace {

constexpr uint8_t make_castling_mask(Square sq) {
    uint8_t mask = CASTLE_ALL;
    if (sq == SQ_A1) mask &= static_cast<uint8_t>(~WHITE_OOO);
    if (sq == SQ_E1) mask &= static_cast<uint8_t>(~(WHITE_OO | WHITE_OOO));
    if (sq == SQ_H1) mask &= static_cast<uint8_t>(~WHITE_OO);
    if (sq == SQ_A8) mask &= static_cast<uint8_t>(~BLACK_OOO);
    if (sq == SQ_E8) mask &= static_cast<uint8_t>(~(BLACK_OO | BLACK_OOO));
    if (sq == SQ_H8) mask &= static_cast<uint8_t>(~BLACK_OO);
    return mask;
}

constexpr auto kCastlingMasks = []() {
    std::array<uint8_t, SQUARE_NB> arr{};
    for (int sq = 0; sq < SQUARE_NB; ++sq) {
        arr[sq] = make_castling_mask(static_cast<Square>(sq));
    }
    return arr;
}();

} // namespace

Position::Position() {
    clear();
}

void Position::clear() {
    for (auto& bb : by_type_) bb = 0;
    for (auto& bb : by_color_) bb = 0;
    occupied_ = 0;
    for (auto& p : mailbox_) p = NO_PIECE;
    king_sq_[WHITE] = NO_SQ;
    king_sq_[BLACK] = NO_SQ;
    stm_ = WHITE;
    fullmove_ = 1;
    game_ply_ = 0;
    st_ = nullptr;
}

void Position::put_piece(Piece p, Square s) {
    const Color c = piece_color(p);
    const PieceType pt = piece_type(p);
    const Bitboard bb = sq_bb(s);
    mailbox_[s] = p;
    by_type_[pt] |= bb;
    by_color_[c] |= bb;
    occupied_ |= bb;
    if (pt == KING) {
        king_sq_[c] = s;
    }
}

void Position::remove_piece(Square s) {
    const Piece p = mailbox_[s];
    const Color c = piece_color(p);
    const PieceType pt = piece_type(p);
    const Bitboard bb = sq_bb(s);
    mailbox_[s] = NO_PIECE;
    by_type_[pt] ^= bb;
    by_color_[c] ^= bb;
    occupied_ ^= bb;
}

void Position::move_piece(Square from, Square to) {
    const Piece p = mailbox_[from];
    const Color c = piece_color(p);
    const PieceType pt = piece_type(p);
    const Bitboard move_bb = sq_bb(from) | sq_bb(to);
    mailbox_[from] = NO_PIECE;
    mailbox_[to] = p;
    by_type_[pt] ^= move_bb;
    by_color_[c] ^= move_bb;
    occupied_ ^= move_bb;
    if (pt == KING) {
        king_sq_[c] = to;
    }
}

bool Position::has_legal_ep_pawn(Square ep_sq, Color stm) const {
    if (ep_sq == NO_SQ) return false;
    return (bitboards::pawn_attacks(~stm, ep_sq) & pieces(stm, PAWN)) != 0;
}

void Position::set_startpos(StateInfo* root_state) {
    set_fen(STARTPOS_FEN, root_state);
}

bool Position::set_fen(std::string_view fen, StateInfo* root_state) {
    if (!root_state) return false;
    bitboards::init();
    zobrist::init();

    clear();
    *root_state = StateInfo{};
    st_ = root_state;

    // Trim leading whitespace.
    size_t pos = 0;
    while (pos < fen.size() && std::isspace(static_cast<unsigned char>(fen[pos]))) ++pos;
    auto next_token = [&]() -> std::string_view {
        while (pos < fen.size() && std::isspace(static_cast<unsigned char>(fen[pos]))) ++pos;
        const size_t start = pos;
        while (pos < fen.size() && !std::isspace(static_cast<unsigned char>(fen[pos]))) ++pos;
        return fen.substr(start, pos - start);
    };

    const std::string_view board_tok = next_token();
    const std::string_view stm_tok = next_token();
    const std::string_view castle_tok = next_token();
    const std::string_view ep_tok = next_token();
    const std::string_view half_tok = next_token();
    const std::string_view full_tok = next_token();

    if (board_tok.empty() || stm_tok.empty()) return false;

    int rank = 7;
    int file = 0;
    for (char ch : board_tok) {
        if (ch == '/') {
            if (file != 8 || rank == 0) return false;
            --rank;
            file = 0;
        } else if (ch >= '1' && ch <= '8') {
            file += (ch - '0');
            if (file > 8) return false;
        } else {
            const Piece p = char_to_piece(ch);
            if (p == NO_PIECE || file >= 8) return false;
            const Square sq = make_square(file, rank);
            if (piece_type(p) == KING && king_sq_[piece_color(p)] != NO_SQ) return false;
            put_piece(p, sq);
            ++file;
        }
    }
    if (rank != 0 || file != 8) return false;
    if (king_sq_[WHITE] == NO_SQ || king_sq_[BLACK] == NO_SQ) return false;

    if (stm_tok == "w") {
        stm_ = WHITE;
    } else if (stm_tok == "b") {
        stm_ = BLACK;
    } else {
        return false;
    }

    uint8_t castling = CASTLE_NONE;
    if (!castle_tok.empty() && castle_tok != "-") {
        for (char ch : castle_tok) {
            switch (ch) {
                case 'K': castling |= WHITE_OO; break;
                case 'Q': castling |= WHITE_OOO; break;
                case 'k': castling |= BLACK_OO; break;
                case 'q': castling |= BLACK_OOO; break;
                default: return false;
            }
        }
    }
    // Validate castling rights against actual king/rook positions.
    if ((castling & WHITE_OO) &&
        (piece_on(SQ_E1) != W_KING || piece_on(SQ_H1) != W_ROOK)) {
        return false;
    }
    if ((castling & WHITE_OOO) &&
        (piece_on(SQ_E1) != W_KING || piece_on(SQ_A1) != W_ROOK)) {
        return false;
    }
    if ((castling & BLACK_OO) &&
        (piece_on(SQ_E8) != B_KING || piece_on(SQ_H8) != B_ROOK)) {
        return false;
    }
    if ((castling & BLACK_OOO) &&
        (piece_on(SQ_E8) != B_KING || piece_on(SQ_A8) != B_ROOK)) {
        return false;
    }
    st_->castling = castling;

    if (!ep_tok.empty() && ep_tok != "-") {
        if (ep_tok.size() != 2) return false;
        const int ef = ep_tok[0] - 'a';
        const int er = ep_tok[1] - '1';
        if (!is_valid_sq(ef, er)) return false;
        if ((stm_ == WHITE && er != 5) || (stm_ == BLACK && er != 2)) return false;
        st_->ep_square = make_square(ef, er);
    } else {
        st_->ep_square = NO_SQ;
    }

    if (!half_tok.empty()) {
        int val = 0;
        for (char ch : half_tok) {
            if (ch < '0' || ch > '9') return false;
            val = val * 10 + (ch - '0');
            if (val > 10000) return false;
        }
        st_->halfmove_clock = static_cast<uint16_t>(val);
    }

    if (!full_tok.empty()) {
        int val = 0;
        for (char ch : full_tok) {
            if (ch < '0' || ch > '9') return false;
            val = val * 10 + (ch - '0');
            if (val > 10000) return false;
        }
        if (val < 1) return false;
        fullmove_ = static_cast<uint16_t>(val);
    } else {
        fullmove_ = 1;
    }

    // Side not to move cannot already be in check.
    if (is_attacked(king_sq_[~stm_], stm_)) return false;

    st_->ep_hashed = has_legal_ep_pawn(st_->ep_square, stm_);
    st_->key = compute_key();
    st_->pawn_key = compute_pawn_key();
    update_check_info();
    return true;
}

std::string Position::to_fen() const {
    std::string out;
    out.reserve(80);
    for (int r = 7; r >= 0; --r) {
        int empty = 0;
        for (int f = 0; f < 8; ++f) {
            const Piece p = mailbox_[make_square(f, r)];
            if (p == NO_PIECE) {
                ++empty;
            } else {
                if (empty > 0) {
                    out.push_back(static_cast<char>('0' + empty));
                    empty = 0;
                }
                out.push_back(piece_to_char(p));
            }
        }
        if (empty > 0) out.push_back(static_cast<char>('0' + empty));
        if (r > 0) out.push_back('/');
    }

    out.push_back(' ');
    out.push_back(stm_ == WHITE ? 'w' : 'b');
    out.push_back(' ');

    if (st_->castling == CASTLE_NONE) {
        out.push_back('-');
    } else {
        if (st_->castling & WHITE_OO)  out.push_back('K');
        if (st_->castling & WHITE_OOO) out.push_back('Q');
        if (st_->castling & BLACK_OO)  out.push_back('k');
        if (st_->castling & BLACK_OOO) out.push_back('q');
    }

    out.push_back(' ');
    if (st_->ep_square == NO_SQ) {
        out.push_back('-');
    } else {
        out.push_back(static_cast<char>('a' + file_of(st_->ep_square)));
        out.push_back(static_cast<char>('1' + rank_of(st_->ep_square)));
    }

    out.push_back(' ');
    out += std::to_string(st_->halfmove_clock);
    out.push_back(' ');
    out += std::to_string(fullmove_);
    return out;
}

Bitboard Position::attackers_to(Square s, Bitboard occ) const {
    return (bitboards::pawn_attacks(BLACK, s) & pieces(WHITE, PAWN)) |
           (bitboards::pawn_attacks(WHITE, s) & pieces(BLACK, PAWN)) |
           (bitboards::knight_attacks(s) & by_type_[KNIGHT]) |
           (bitboards::king_attacks(s) & by_type_[KING]) |
           (bitboards::bishop_attacks(s, occ) & (by_type_[BISHOP] | by_type_[QUEEN])) |
           (bitboards::rook_attacks(s, occ) & (by_type_[ROOK] | by_type_[QUEEN]));
}

Bitboard Position::attackers_to(Square s, Color by, Bitboard occ) const {
    return attackers_to(s, occ) & by_color_[by];
}

bool Position::is_attacked(Square s, Color by, Bitboard occ) const {
    if (bitboards::pawn_attacks(~by, s) & pieces(by, PAWN)) return true;
    if (bitboards::knight_attacks(s) & pieces(by, KNIGHT)) return true;
    if (bitboards::king_attacks(s) & pieces(by, KING)) return true;
    if (bitboards::bishop_attacks(s, occ) & (pieces(by, BISHOP) | pieces(by, QUEEN))) return true;
    if (bitboards::rook_attacks(s, occ) & (pieces(by, ROOK) | pieces(by, QUEEN))) return true;
    return false;
}

void Position::update_check_info() {
    st_->checkers = attackers_to(king_sq_[stm_], ~stm_, occupied_);

    for (int ci = 0; ci < COLOR_NB; ++ci) {
        const auto c = static_cast<Color>(ci);
        const Color them = ~c;
        const Square ksq = king_sq_[c];
        Bitboard blockers = 0;
        Bitboard pinners = 0;

        Bitboard snipers =
            (bitboards::rook_attacks(ksq, 0) & (pieces(them, ROOK) | pieces(them, QUEEN))) |
            (bitboards::bishop_attacks(ksq, 0) & (pieces(them, BISHOP) | pieces(them, QUEEN)));

        while (snipers) {
            const Square sniper_sq = pop_lsb(snipers);
            const Bitboard between = bitboards::between_bb(ksq, sniper_sq) & occupied_;
            if (between && !more_than_one(between)) {
                blockers |= between;
                if (between & by_color_[c]) {
                    pinners |= sq_bb(sniper_sq);
                }
            }
        }
        st_->blockers_for_king[c] = blockers;
        st_->pinners[c] = pinners;
    }
}

bool Position::is_pseudo_legal(Move m) const {
    if (m.is_none()) return false;
    const Square from = m.from();
    const Square to = m.to();
    const Piece p = mailbox_[from];
    if (p == NO_PIECE || piece_color(p) != stm_) return false;

    const Color us = stm_;
    const Color them = ~us;
    const PieceType pt = piece_type(p);
    const MoveFlag flag = m.flag();

    if (flag == FLAG_CASTLE_KING || flag == FLAG_CASTLE_QUEEN) {
        if (pt != KING || in_check()) return false;
        if (us == WHITE) {
            if (flag == FLAG_CASTLE_KING) {
                return from == SQ_E1 && to == SQ_G1 && (st_->castling & WHITE_OO) &&
                       mailbox_[SQ_F1] == NO_PIECE && mailbox_[SQ_G1] == NO_PIECE &&
                       mailbox_[SQ_H1] == W_ROOK &&
                       !is_attacked(SQ_F1, BLACK) && !is_attacked(SQ_G1, BLACK);
            }
            return from == SQ_E1 && to == SQ_C1 && (st_->castling & WHITE_OOO) &&
                   mailbox_[SQ_B1] == NO_PIECE && mailbox_[SQ_C1] == NO_PIECE &&
                   mailbox_[SQ_D1] == NO_PIECE && mailbox_[SQ_A1] == W_ROOK &&
                   !is_attacked(SQ_D1, BLACK) && !is_attacked(SQ_C1, BLACK);
        }
        if (flag == FLAG_CASTLE_KING) {
            return from == SQ_E8 && to == SQ_G8 && (st_->castling & BLACK_OO) &&
                   mailbox_[SQ_F8] == NO_PIECE && mailbox_[SQ_G8] == NO_PIECE &&
                   mailbox_[SQ_H8] == B_ROOK &&
                   !is_attacked(SQ_F8, WHITE) && !is_attacked(SQ_G8, WHITE);
        }
        return from == SQ_E8 && to == SQ_C8 && (st_->castling & BLACK_OOO) &&
               mailbox_[SQ_B8] == NO_PIECE && mailbox_[SQ_C8] == NO_PIECE &&
               mailbox_[SQ_D8] == NO_PIECE && mailbox_[SQ_A8] == B_ROOK &&
               !is_attacked(SQ_D8, WHITE) && !is_attacked(SQ_C8, WHITE);
    }

    const Piece target = mailbox_[to];
    if (target != NO_PIECE && piece_color(target) == us) return false;
    if (target != NO_PIECE && piece_type(target) == KING) return false;

    if (flag == FLAG_EP_CAPTURE) {
        if (pt != PAWN || to != st_->ep_square || target != NO_PIECE) return false;
        const Square cap_sq = static_cast<Square>(us == WHITE ? to - 8 : to + 8);
        if (mailbox_[cap_sq] != make_piece(them, PAWN)) return false;
        return (bitboards::pawn_attacks(us, from) & sq_bb(to)) != 0;
    }

    if (pt == PAWN) {
        const int dir = (us == WHITE) ? 8 : -8;
        const int start_rank = (us == WHITE) ? 1 : 6;
        const int promo_rank = (us == WHITE) ? 7 : 0;
        const bool is_promo_dest = (rank_of(to) == promo_rank);
        if (m.is_promotion() != is_promo_dest) return false;

        if (m.is_capture()) {
            return target != NO_PIECE && (bitboards::pawn_attacks(us, from) & sq_bb(to)) != 0;
        }
        if (target != NO_PIECE) return false;
        if (flag == FLAG_DOUBLE_PUSH) {
            return rank_of(from) == start_rank &&
                   to == static_cast<Square>(from + 2 * dir) &&
                   mailbox_[static_cast<Square>(from + dir)] == NO_PIECE;
        }
        return to == static_cast<Square>(from + dir);
    }

    if (m.is_promotion() || flag == FLAG_DOUBLE_PUSH) return false;
    if (m.is_capture() != (target != NO_PIECE)) return false;

    Bitboard attacks = 0;
    switch (pt) {
        case KNIGHT: attacks = bitboards::knight_attacks(from); break;
        case BISHOP: attacks = bitboards::bishop_attacks(from, occupied_); break;
        case ROOK:   attacks = bitboards::rook_attacks(from, occupied_); break;
        case QUEEN:  attacks = bitboards::queen_attacks(from, occupied_); break;
        case KING:   attacks = bitboards::king_attacks(from); break;
        default:     return false;
    }
    return (attacks & sq_bb(to)) != 0;
}

bool Position::is_legal(Move m) const {
    const Color us = stm_;
    const Color them = ~us;
    const Square from = m.from();
    const Square to = m.to();
    const Square ksq = king_sq_[us];

    if (m.is_ep()) {
        const Square cap_sq = static_cast<Square>(us == WHITE ? to - 8 : to + 8);
        const Bitboard occ_after = (occupied_ ^ sq_bb(from) ^ sq_bb(cap_sq)) | sq_bb(to);
        return (attackers_to(ksq, them, occ_after) & ~sq_bb(cap_sq)) == 0;
    }

    if (m.is_castle()) {
        if (in_check()) return false;
        const Square mid = static_cast<Square>((static_cast<int>(from) + static_cast<int>(to)) / 2);
        return !is_attacked(mid, them) && !is_attacked(to, them);
    }

    if (from == ksq) {
        return !is_attacked(to, them, occupied_ ^ sq_bb(from));
    }

    if (st_->checkers) {
        if (more_than_one(st_->checkers)) return false;
        const Square checker_sq = lsb(st_->checkers);
        if (!((bitboards::between_bb(ksq, checker_sq) | st_->checkers) & sq_bb(to))) {
            return false;
        }
    }

    if (st_->blockers_for_king[us] & sq_bb(from)) {
        return (bitboards::line_bb(ksq, from) & sq_bb(to)) != 0;
    }
    return true;
}

bool Position::gives_check(Move m) const {
    const Color us = stm_;
    const Color them = ~us;
    const Square from = m.from();
    const Square to = m.to();
    const Square enemy_ksq = king_sq_[them];
    const Piece p = mailbox_[from];
    const PieceType pt = m.is_promotion() ? m.promo_type() : piece_type(p);

    Bitboard occ = occupied_ ^ sq_bb(from);
    if (!m.is_capture()) {
        occ |= sq_bb(to);
    } else if (m.is_ep()) {
        const Square cap_sq = static_cast<Square>(us == WHITE ? to - 8 : to + 8);
        occ ^= sq_bb(cap_sq);
        occ |= sq_bb(to);
    }

    // Direct check from moved (or promoted) piece.
    switch (pt) {
        case PAWN:
            if (bitboards::pawn_attacks(us, to) & sq_bb(enemy_ksq)) return true;
            break;
        case KNIGHT:
            if (bitboards::knight_attacks(to) & sq_bb(enemy_ksq)) return true;
            break;
        case BISHOP:
            if (bitboards::bishop_attacks(to, occ) & sq_bb(enemy_ksq)) return true;
            break;
        case ROOK:
            if (bitboards::rook_attacks(to, occ) & sq_bb(enemy_ksq)) return true;
            break;
        case QUEEN:
            if (bitboards::queen_attacks(to, occ) & sq_bb(enemy_ksq)) return true;
            break;
        case KING:
            break;
        default:
            break;
    }

    // Discovered check from moving piece.
    if ((st_->blockers_for_king[them] & sq_bb(from)) &&
        !(bitboards::line_bb(enemy_ksq, from) & sq_bb(to))) {
        return true;
    }

    // Castling rook check.
    if (m.is_castle()) {
        const Square rook_to = (m.flag() == FLAG_CASTLE_KING)
            ? static_cast<Square>(to - 1)
            : static_cast<Square>(to + 1);
        const Square rook_from = (m.flag() == FLAG_CASTLE_KING)
            ? static_cast<Square>(to + 1)
            : static_cast<Square>(to - 2);
        const Bitboard castle_occ = (occ ^ sq_bb(rook_from)) | sq_bb(rook_to);
        return (bitboards::rook_attacks(rook_to, castle_occ) & sq_bb(enemy_ksq)) != 0;
    }

    // En passant discovered check via captured pawn square.
    if (m.is_ep()) {
        if (bitboards::bishop_attacks(enemy_ksq, occ) & (pieces(us, BISHOP) | pieces(us, QUEEN))) {
            return true;
        }
        if (bitboards::rook_attacks(enemy_ksq, occ) & (pieces(us, ROOK) | pieces(us, QUEEN))) {
            return true;
        }
    }

    return false;
}

void Position::make_move(Move m, StateInfo* new_st) {
    new_st->key = st_->key;
    new_st->pawn_key = st_->pawn_key;
    new_st->castling = st_->castling;
    new_st->halfmove_clock = static_cast<uint16_t>(st_->halfmove_clock + 1);
    new_st->plies_from_null = static_cast<uint16_t>(st_->plies_from_null + 1);
    new_st->ep_square = NO_SQ;
    new_st->ep_hashed = false;
    new_st->captured = NO_PIECE;
    new_st->previous = st_;
    new_st->dirty.clear();

    if (st_->ep_hashed) {
        new_st->key ^= zobrist::ep_file[file_of(st_->ep_square)];
    }

    const Color us = stm_;
    const Color them = ~us;
    const Square from = m.from();
    const Square to = m.to();
    const Piece moved = mailbox_[from];
    const PieceType moved_pt = piece_type(moved);
    const MoveFlag flag = m.flag();

    if (moved_pt == PAWN) {
        new_st->halfmove_clock = 0;
    }

    // Handle capture (excluding en passant, handled below).
    if (flag == FLAG_EP_CAPTURE) {
        const Square cap_sq = static_cast<Square>(us == WHITE ? to - 8 : to + 8);
        const Piece cap_piece = make_piece(them, PAWN);
        new_st->captured = cap_piece;
        new_st->halfmove_clock = 0;
        remove_piece(cap_sq);
        new_st->key ^= zobrist::piece_sq[cap_piece][cap_sq];
        new_st->pawn_key ^= zobrist::piece_sq[cap_piece][cap_sq];
        new_st->dirty.add_change(cap_piece, cap_sq, NO_SQ);
    } else if (m.is_capture()) {
        const Piece cap_piece = mailbox_[to];
        new_st->captured = cap_piece;
        new_st->halfmove_clock = 0;
        remove_piece(to);
        new_st->key ^= zobrist::piece_sq[cap_piece][to];
        if (piece_type(cap_piece) == PAWN) {
            new_st->pawn_key ^= zobrist::piece_sq[cap_piece][to];
        }
        new_st->dirty.add_change(cap_piece, to, NO_SQ);
    }

    // Move piece (or promote).
    if (m.is_promotion()) {
        const Piece promo_piece = make_piece(us, m.promo_type());
        remove_piece(from);
        put_piece(promo_piece, to);
        new_st->key ^= zobrist::piece_sq[moved][from] ^ zobrist::piece_sq[promo_piece][to];
        new_st->pawn_key ^= zobrist::piece_sq[moved][from];
        new_st->dirty.add_change(moved, from, NO_SQ);
        new_st->dirty.add_change(promo_piece, NO_SQ, to);
    } else {
        move_piece(from, to);
        new_st->key ^= zobrist::piece_sq[moved][from] ^ zobrist::piece_sq[moved][to];
        if (moved_pt == PAWN) {
            new_st->pawn_key ^= zobrist::piece_sq[moved][from] ^ zobrist::piece_sq[moved][to];
        }
        new_st->dirty.add_change(moved, from, to);
    }

    // Handle castling rook move.
    if (flag == FLAG_CASTLE_KING || flag == FLAG_CASTLE_QUEEN) {
        Square r_from, r_to;
        if (flag == FLAG_CASTLE_KING) {
            r_from = (us == WHITE) ? SQ_H1 : SQ_H8;
            r_to   = (us == WHITE) ? SQ_F1 : SQ_F8;
        } else {
            r_from = (us == WHITE) ? SQ_A1 : SQ_A8;
            r_to   = (us == WHITE) ? SQ_D1 : SQ_D8;
        }
        const Piece rook = make_piece(us, ROOK);
        move_piece(r_from, r_to);
        new_st->key ^= zobrist::piece_sq[rook][r_from] ^ zobrist::piece_sq[rook][r_to];
        new_st->dirty.add_change(rook, r_from, r_to);
    }

    // Update castling rights.
    const uint8_t new_castling = static_cast<uint8_t>(
        new_st->castling & kCastlingMasks[from] & kCastlingMasks[to]);
    if (new_castling != new_st->castling) {
        new_st->key ^= zobrist::castling[new_st->castling] ^ zobrist::castling[new_castling];
        new_st->castling = new_castling;
    }

    // Flip side to move.
    stm_ = them;
    new_st->key ^= zobrist::side;
    if (stm_ == WHITE) ++fullmove_;
    ++game_ply_;

    // Handle double pawn push en passant square.
    if (flag == FLAG_DOUBLE_PUSH) {
        const Square ep_sq = static_cast<Square>(us == WHITE ? from + 8 : from - 8);
        new_st->ep_square = ep_sq;
        if (has_legal_ep_pawn(ep_sq, stm_)) {
            new_st->ep_hashed = true;
            new_st->key ^= zobrist::ep_file[file_of(ep_sq)];
        }
    }

    st_ = new_st;
    update_check_info();
}

void Position::unmake_move(Move m) {
    const Color them = stm_;
    const Color us = ~them;
    stm_ = us;
    if (them == WHITE) --fullmove_;
    --game_ply_;

    const Square from = m.from();
    const Square to = m.to();
    const MoveFlag flag = m.flag();
    const Piece captured = st_->captured;

    if (m.is_promotion()) {
        remove_piece(to);
        put_piece(make_piece(us, PAWN), from);
    } else {
        move_piece(to, from);
    }

    if (flag == FLAG_CASTLE_KING || flag == FLAG_CASTLE_QUEEN) {
        Square r_from, r_to;
        if (flag == FLAG_CASTLE_KING) {
            r_from = (us == WHITE) ? SQ_H1 : SQ_H8;
            r_to   = (us == WHITE) ? SQ_F1 : SQ_F8;
        } else {
            r_from = (us == WHITE) ? SQ_A1 : SQ_A8;
            r_to   = (us == WHITE) ? SQ_D1 : SQ_D8;
        }
        move_piece(r_to, r_from);
    }

    if (flag == FLAG_EP_CAPTURE) {
        const Square cap_sq = static_cast<Square>(us == WHITE ? to - 8 : to + 8);
        put_piece(captured, cap_sq);
    } else if (captured != NO_PIECE) {
        put_piece(captured, to);
    }

    st_ = st_->previous;
}

void Position::make_null_move(StateInfo* new_st) {
    new_st->key = st_->key ^ zobrist::side;
    new_st->pawn_key = st_->pawn_key;
    new_st->castling = st_->castling;
    new_st->halfmove_clock = static_cast<uint16_t>(st_->halfmove_clock + 1);
    new_st->plies_from_null = 0;
    new_st->ep_square = NO_SQ;
    new_st->ep_hashed = false;
    new_st->captured = NO_PIECE;
    new_st->previous = st_;
    new_st->dirty.clear();

    if (st_->ep_hashed) {
        new_st->key ^= zobrist::ep_file[file_of(st_->ep_square)];
    }

    stm_ = ~stm_;
    if (stm_ == WHITE) ++fullmove_;
    ++game_ply_;
    st_ = new_st;
    update_check_info();
}

void Position::unmake_null_move() {
    if (stm_ == WHITE) --fullmove_;
    --game_ply_;
    stm_ = ~stm_;
    st_ = st_->previous;
}

int Position::repetition_count() const {
    const int limit = std::min<int>(st_->halfmove_clock, st_->plies_from_null);
    int count = 1;
    const StateInfo* cur = st_;
    for (int dist = 2; dist <= limit; dist += 2) {
        if (!cur->previous || !cur->previous->previous) break;
        cur = cur->previous->previous;
        if (cur->key == st_->key) ++count;
    }
    return count;
}

bool Position::is_repetition(int search_ply) const {
    const int limit = std::min<int>(st_->halfmove_clock, st_->plies_from_null);
    int seen_before = 0;
    const StateInfo* cur = st_;
    for (int dist = 2; dist <= limit; dist += 2) {
        if (!cur->previous || !cur->previous->previous) break;
        cur = cur->previous->previous;
        if (cur->key == st_->key) {
            if (dist < search_ply) return true;
            ++seen_before;
            if (seen_before >= 2) return true;
        }
    }
    return false;
}

bool Position::is_insufficient_material() const {
    if (by_type_[PAWN] | by_type_[ROOK] | by_type_[QUEEN]) return false;
    const int knights = popcount(by_type_[KNIGHT]);
    const int bishops = popcount(by_type_[BISHOP]);
    const int minors = knights + bishops;
    if (minors <= 1) return true; // KvK, KBvK, KNvK
    if (knights == 0 && bishops == 2) {
        const Bitboard wb = pieces(WHITE, BISHOP);
        const Bitboard bb = pieces(BLACK, BISHOP);
        if (wb && bb) {
            return is_light_square(lsb(wb)) == is_light_square(lsb(bb));
        }
    }
    return false;
}

Key Position::compute_key() const {
    Key k = 0;
    for (int sq = 0; sq < SQUARE_NB; ++sq) {
        const Piece p = mailbox_[sq];
        if (p != NO_PIECE) k ^= zobrist::piece_sq[p][sq];
    }
    k ^= zobrist::castling[st_->castling];
    if (has_legal_ep_pawn(st_->ep_square, stm_)) {
        k ^= zobrist::ep_file[file_of(st_->ep_square)];
    }
    if (stm_ == BLACK) k ^= zobrist::side;
    return k;
}

Key Position::compute_pawn_key() const {
    Key k = 0;
    Bitboard pawns = by_type_[PAWN];
    while (pawns) {
        const Square sq = pop_lsb(pawns);
        k ^= zobrist::piece_sq[mailbox_[sq]][sq];
    }
    return k;
}

bool Position::consistency_check() const {
    Bitboard calc_occ = 0;
    Bitboard calc_type[PIECE_TYPE_NB]{};
    Bitboard calc_color[COLOR_NB]{};
    for (int sq = 0; sq < SQUARE_NB; ++sq) {
        const Piece p = mailbox_[sq];
        if (p == NO_PIECE) continue;
        const Bitboard b = sq_bb(static_cast<Square>(sq));
        calc_occ |= b;
        calc_type[piece_type(p)] |= b;
        calc_color[piece_color(p)] |= b;
    }
    if (calc_occ != occupied_) return false;
    for (int pt = 0; pt < PIECE_TYPE_NB; ++pt) {
        if (calc_type[pt] != by_type_[pt]) return false;
    }
    for (int c = 0; c < COLOR_NB; ++c) {
        if (calc_color[c] != by_color_[c]) return false;
        if (popcount(pieces(static_cast<Color>(c), KING)) != 1) return false;
        if (king_sq_[c] != lsb(pieces(static_cast<Color>(c), KING))) return false;
    }
    if (st_->key != compute_key()) return false;
    if (st_->pawn_key != compute_pawn_key()) return false;
    if (st_->checkers != attackers_to(king_sq_[stm_], ~stm_, occupied_)) return false;
    if (is_attacked(king_sq_[~stm_], stm_)) return false;
    return true;
}

std::string Position::pretty() const {
    std::ostringstream oss;
    oss << "\n  +---+---+---+---+---+---+---+---+\n";
    for (int r = 7; r >= 0; --r) {
        oss << (r + 1) << " |";
        for (int f = 0; f < 8; ++f) {
            const Piece p = mailbox_[make_square(f, r)];
            oss << ' ' << (p == NO_PIECE ? ' ' : piece_to_char(p)) << " |";
        }
        oss << "\n  +---+---+---+---+---+---+---+---+\n";
    }
    oss << "    a   b   c   d   e   f   g   h\n";
    oss << "FEN: " << to_fen() << "\n";
    return oss.str();
}

} // namespace archon
