#include "movegen.hpp"

#include "bitboard.hpp"

namespace archon {

namespace {

inline void emit_promotions(MoveList& list, Square from, Square to, bool is_capture) {
    if (is_capture) {
        list.push_back(Move(from, to, FLAG_CAP_PROMO_Q));
        list.push_back(Move(from, to, FLAG_CAP_PROMO_R));
        list.push_back(Move(from, to, FLAG_CAP_PROMO_B));
        list.push_back(Move(from, to, FLAG_CAP_PROMO_N));
    } else {
        list.push_back(Move(from, to, FLAG_PROMO_Q));
        list.push_back(Move(from, to, FLAG_PROMO_R));
        list.push_back(Move(from, to, FLAG_PROMO_B));
        list.push_back(Move(from, to, FLAG_PROMO_N));
    }
}

template <Color Us, GenType Type>
void generate_pawn_moves(const Position& pos, Bitboard target, MoveList& list) {
    constexpr Color Them = ~Us;
    constexpr int Up = (Us == WHITE) ? 8 : -8;
    constexpr int UpLeft = (Us == WHITE) ? 7 : -9;
    constexpr int UpRight = (Us == WHITE) ? 9 : -7;
    constexpr Bitboard PromoRank = (Us == WHITE) ? RANK_7_BB : RANK_2_BB;
    constexpr Bitboard StartRank = (Us == WHITE) ? RANK_2_BB : RANK_7_BB;
    constexpr Bitboard LeftMask = ~FILE_A_BB;
    constexpr Bitboard RightMask = ~FILE_H_BB;

    const Bitboard pawns = pos.pieces(Us, PAWN);
    const Bitboard pawns_promo = pawns & PromoRank;
    const Bitboard pawns_regular = pawns & ~PromoRank;
    const Bitboard empty = ~pos.pieces();
    const Bitboard enemies = pos.pieces(Them);

    auto shift_up = [](Bitboard b) {
        return (Us == WHITE) ? (b << 8) : (b >> 8);
    };
    auto shift_left_cap = [](Bitboard b) {
        b &= LeftMask;
        return (Us == WHITE) ? (b << 7) : (b >> 9);
    };
    auto shift_right_cap = [](Bitboard b) {
        b &= RightMask;
        return (Us == WHITE) ? (b << 9) : (b >> 7);
    };

    if constexpr (Type != GEN_CAPTURES) {
        Bitboard push1 = shift_up(pawns_regular) & empty;
        Bitboard push2 = shift_up(push1 & ((Us == WHITE) ? RANK_3_BB : RANK_6_BB)) & empty & target;
        push1 &= target;

        while (push1) {
            const Square to = pop_lsb(push1);
            list.push_back(Move(static_cast<Square>(to - Up), to, FLAG_QUIET));
        }
        while (push2) {
            const Square to = pop_lsb(push2);
            list.push_back(Move(static_cast<Square>(to - 2 * Up), to, FLAG_DOUBLE_PUSH));
        }
        (void)StartRank;
    }

    if (pawns_promo) {
        if constexpr (Type != GEN_QUIETS) {
            Bitboard cap_l = shift_left_cap(pawns_promo) & enemies & target;
            Bitboard cap_r = shift_right_cap(pawns_promo) & enemies & target;
            while (cap_l) {
                const Square to = pop_lsb(cap_l);
                emit_promotions(list, static_cast<Square>(to - UpLeft), to, true);
            }
            while (cap_r) {
                const Square to = pop_lsb(cap_r);
                emit_promotions(list, static_cast<Square>(to - UpRight), to, true);
            }
        }
        // Note: Queen/under-promotions are generated in GEN_CAPTURES too so search never misses them.
        Bitboard push_promo = shift_up(pawns_promo) & empty & target;
        while (push_promo) {
            const Square to = pop_lsb(push_promo);
            if constexpr (Type == GEN_CAPTURES) {
                list.push_back(Move(static_cast<Square>(to - Up), to, FLAG_PROMO_Q));
            } else {
                emit_promotions(list, static_cast<Square>(to - Up), to, false);
            }
        }
    }

    if constexpr (Type != GEN_QUIETS) {
        Bitboard cap_l = shift_left_cap(pawns_regular) & enemies & target;
        Bitboard cap_r = shift_right_cap(pawns_regular) & enemies & target;
        while (cap_l) {
            const Square to = pop_lsb(cap_l);
            list.push_back(Move(static_cast<Square>(to - UpLeft), to, FLAG_CAPTURE));
        }
        while (cap_r) {
            const Square to = pop_lsb(cap_r);
            list.push_back(Move(static_cast<Square>(to - UpRight), to, FLAG_CAPTURE));
        }

        const Square ep = pos.ep_square();
        if (ep != NO_SQ) {
            Bitboard ep_pawns = pawns_regular & bitboards::pawn_attacks(Them, ep);
            const Square cap_sq = static_cast<Square>(Us == WHITE ? ep - 8 : ep + 8);
            if (Type != GEN_EVASIONS || (target & sq_bb(cap_sq)) || (target & sq_bb(ep))) {
                while (ep_pawns) {
                    const Square from = pop_lsb(ep_pawns);
                    list.push_back(Move(from, ep, FLAG_EP_CAPTURE));
                }
            }
        }
    }
}

template <PieceType Pt>
void generate_piece_moves(const Position& pos, Color us, Bitboard target, MoveList& list) {
    const Bitboard occ = pos.pieces();
    const Bitboard enemies = pos.pieces(~us);
    Bitboard pieces = pos.pieces(us, Pt);

    while (pieces) {
        const Square from = pop_lsb(pieces);
        Bitboard attacks = 0;
        if constexpr (Pt == KNIGHT) attacks = bitboards::knight_attacks(from);
        if constexpr (Pt == BISHOP) attacks = bitboards::bishop_attacks(from, occ);
        if constexpr (Pt == ROOK)   attacks = bitboards::rook_attacks(from, occ);
        if constexpr (Pt == QUEEN)  attacks = bitboards::queen_attacks(from, occ);
        attacks &= target;

        while (attacks) {
            const Square to = pop_lsb(attacks);
            const MoveFlag flag = (enemies & sq_bb(to)) ? FLAG_CAPTURE : FLAG_QUIET;
            list.push_back(Move(from, to, flag));
        }
    }
}

template <Color Us, GenType Type>
void generate_all_impl(const Position& pos, MoveList& list) {
    constexpr Color Them = ~Us;
    const Bitboard us_bb = pos.pieces(Us);
    const Bitboard them_bb = pos.pieces(Them);
    const Square ksq = pos.king_sq(Us);

    Bitboard target = 0;
    if constexpr (Type == GEN_EVASIONS) {
        if (!more_than_one(pos.checkers())) {
            const Square checker = lsb(pos.checkers());
            target = bitboards::between_bb(ksq, checker) | pos.checkers();
        }
    } else if constexpr (Type == GEN_CAPTURES) {
        target = them_bb;
    } else if constexpr (Type == GEN_QUIETS) {
        target = ~pos.pieces();
    } else {
        target = ~us_bb;
    }

    if (Type != GEN_EVASIONS || !more_than_one(pos.checkers())) {
        generate_pawn_moves<Us, Type>(pos, target, list);
        generate_piece_moves<KNIGHT>(pos, Us, target, list);
        generate_piece_moves<BISHOP>(pos, Us, target, list);
        generate_piece_moves<ROOK>(pos, Us, target, list);
        generate_piece_moves<QUEEN>(pos, Us, target, list);
    }

    // King moves.
    Bitboard king_target = (Type == GEN_CAPTURES) ? them_bb
                         : (Type == GEN_QUIETS)   ? ~pos.pieces()
                                                  : ~us_bb;
    Bitboard k_moves = bitboards::king_attacks(ksq) & king_target;
    while (k_moves) {
        const Square to = pop_lsb(k_moves);
        const MoveFlag flag = (them_bb & sq_bb(to)) ? FLAG_CAPTURE : FLAG_QUIET;
        list.push_back(Move(ksq, to, flag));
    }

    // Castling (only when not in check and generating quiets/all).
    if constexpr (Type == GEN_ALL || Type == GEN_QUIETS) {
        if (!pos.in_check()) {
            const uint8_t cr = pos.castling_rights();
            const Bitboard occ = pos.pieces();
            if constexpr (Us == WHITE) {
                if ((cr & WHITE_OO) &&
                    !(occ & (sq_bb(SQ_F1) | sq_bb(SQ_G1))) &&
                    !pos.is_attacked(SQ_F1, BLACK) && !pos.is_attacked(SQ_G1, BLACK)) {
                    list.push_back(Move(SQ_E1, SQ_G1, FLAG_CASTLE_KING));
                }
                if ((cr & WHITE_OOO) &&
                    !(occ & (sq_bb(SQ_B1) | sq_bb(SQ_C1) | sq_bb(SQ_D1))) &&
                    !pos.is_attacked(SQ_D1, BLACK) && !pos.is_attacked(SQ_C1, BLACK)) {
                    list.push_back(Move(SQ_E1, SQ_C1, FLAG_CASTLE_QUEEN));
                }
            } else {
                if ((cr & BLACK_OO) &&
                    !(occ & (sq_bb(SQ_F8) | sq_bb(SQ_G8))) &&
                    !pos.is_attacked(SQ_F8, WHITE) && !pos.is_attacked(SQ_G8, WHITE)) {
                    list.push_back(Move(SQ_E8, SQ_G8, FLAG_CASTLE_KING));
                }
                if ((cr & BLACK_OOO) &&
                    !(occ & (sq_bb(SQ_B8) | sq_bb(SQ_C8) | sq_bb(SQ_D8))) &&
                    !pos.is_attacked(SQ_D8, WHITE) && !pos.is_attacked(SQ_C8, WHITE)) {
                    list.push_back(Move(SQ_E8, SQ_C8, FLAG_CASTLE_QUEEN));
                }
            }
        }
    }
}

} // namespace

void generate_moves(const Position& pos, GenType type, MoveList& out) {
    out.clear();
    if (pos.side_to_move() == WHITE) {
        switch (type) {
            case GEN_ALL:      generate_all_impl<WHITE, GEN_ALL>(pos, out); break;
            case GEN_CAPTURES: generate_all_impl<WHITE, GEN_CAPTURES>(pos, out); break;
            case GEN_QUIETS:   generate_all_impl<WHITE, GEN_QUIETS>(pos, out); break;
            case GEN_EVASIONS: generate_all_impl<WHITE, GEN_EVASIONS>(pos, out); break;
        }
    } else {
        switch (type) {
            case GEN_ALL:      generate_all_impl<BLACK, GEN_ALL>(pos, out); break;
            case GEN_CAPTURES: generate_all_impl<BLACK, GEN_CAPTURES>(pos, out); break;
            case GEN_QUIETS:   generate_all_impl<BLACK, GEN_QUIETS>(pos, out); break;
            case GEN_EVASIONS: generate_all_impl<BLACK, GEN_EVASIONS>(pos, out); break;
        }
    }
}

void generate_legal(const Position& pos, MoveList& out) {
    MoveList pseudo;
    generate_moves(pos, pos.in_check() ? GEN_EVASIONS : GEN_ALL, pseudo);
    out.clear();

    const Color us = pos.side_to_move();
    const Bitboard pinned = pos.blockers_for_king(us) & pos.pieces(us);
    const Square ksq = pos.king_sq(us);

    for (const Move m : pseudo) {
        const Square from = m.from();
        if ((pinned & sq_bb(from)) || from == ksq || m.is_ep()) {
            if (!pos.is_legal(m)) continue;
        }
        out.push_back(m);
    }
}

bool has_legal_move(const Position& pos) {
    MoveList list;
    generate_legal(pos, list);
    return !list.empty();
}

} // namespace archon
