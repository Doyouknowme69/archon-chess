#include "eval.hpp"

#include "bitboard.hpp"

#include <algorithm>
#include <cmath>

namespace archon {

namespace pesto {

// Standard PeSTO tapered piece values and PSTs (indexed from a8=0 .. h1=63).
const int kMgValue[6] = {82, 337, 365, 477, 1025, 0};
const int kEgValue[6] = {94, 281, 297, 512, 936, 0};
const int kPhaseInc[6] = {0, 1, 1, 2, 4, 0};

const int kMgPst[6][64] = {
    // PAWN
    {
          0,   0,   0,   0,   0,   0,   0,   0,
         98, 134,  61,  95,  68, 126,  34, -11,
         -6,   7,  26,  31,  65,  56,  25, -20,
        -14,  13,   6,  21,  23,  12,  17, -23,
        -27,  -2,  -5,  12,  17,   6,  10, -25,
        -26,  -4,  -4, -10,   3,   3,  33, -12,
        -35,  -1, -20, -23, -15,  24,  38, -22,
          0,   0,   0,   0,   0,   0,   0,   0
    },
    // KNIGHT
    {
        -167, -89, -34, -49,  61, -97, -15, -107,
         -73, -41,  72,  36,  23,  62,   7,  -17,
         -47,  60,  37,  65,  84, 129,  73,   44,
          -9,  17,  19,  53,  37,  69,  18,   22,
         -13,   4,  16,  13,  28,  19,  21,   -8,
         -23,  -9,  12,  10,  19,  17,  25,  -16,
         -29, -53, -12,  -3,  -1,  18, -14,  -19,
        -105, -21, -58, -33, -17, -28, -19,  -23
    },
    // BISHOP
    {
        -29,   4, -82, -37, -25, -42,   7,  -8,
        -26,  16, -18, -13,  30,  59,  18, -47,
        -16,  37,  43,  40,  35,  50,  37,  -2,
         -4,   5,  19,  50,  37,  37,   7,  -2,
         -6,  13,  13,  26,  34,  12,  10,   4,
          0,  15,  15,  15,  14,  27,  18,  10,
          4,  15,  16,   0,   7,  21,  33,   1,
        -33,  -3, -14, -21, -13, -12, -39, -21
    },
    // ROOK
    {
         32,  42,  32,  51,  63,   9,  31,  43,
         27,  32,  58,  62,  80,  67,  26,  44,
         -5,  19,  26,  36,  17,  45,  61,  16,
        -24, -11,   7,  26,  24,  35,  -8, -20,
        -36, -26, -12,  -1,   9,  -7,   6, -23,
        -45, -25, -16, -17,   3,   0,  -5, -33,
        -44, -16, -20,  -9,  -1,  11,  -6, -71,
        -19, -13,   1,  17,  16,   7, -37, -26
    },
    // QUEEN
    {
        -28,   0,  29,  12,  59,  44,  43,  45,
        -24, -39,  -5,   1, -16,  57,  28,  54,
        -13, -17,   7,   8,  29,  56,  47,  57,
        -27, -27, -16, -16,  -1,  17,  -2,   1,
         -9, -26,  -9, -10,  -2,  -4,   3,  -3,
        -14,   2, -11,  -2,  -5,   2,  14,   5,
        -35,  -8,  11,   2,   8,  15,  -3,   1,
         -1, -18,  -9,  10, -15, -25, -31, -50
    },
    // KING
    {
        -65,  23,  16, -15, -56, -34,   2,  13,
         29,  -1, -20,  -7,  -8,  -4, -38, -29,
         -9,  24,   2, -16, -20,   6,  22, -22,
        -17, -20, -12, -27, -30, -25, -14, -36,
        -49,  -1, -27, -39, -46, -44, -33, -51,
        -14, -14, -22, -46, -44, -30, -15, -27,
          1,   7,  -8, -64, -43, -16,   9,   8,
        -15,  36,  12, -54,   8, -28,  24,  14
    }
};

const int kEgPst[6][64] = {
    // PAWN
    {
          0,   0,   0,   0,   0,   0,   0,   0,
        178, 173, 158, 134, 147, 132, 165, 187,
         94, 100,  85,  67,  56,  53,  82,  84,
         32,  24,  13,   5,  -2,   4,  17,  17,
         13,   9,  -3,  -7,  -7,  -8,   3,  -1,
          4,   7,  -6,   1,   0,  -5,  -1,  -8,
         13,   8,   8,  10,  13,   0,   2,  -7,
          0,   0,   0,   0,   0,   0,   0,   0
    },
    // KNIGHT
    {
        -58, -38, -13, -28, -31, -27, -63, -99,
        -25,  -8, -25,  -2,  -9, -25, -24, -52,
        -24, -20,  10,   9,  -1,  -9, -19, -41,
        -17,   3,  22,  22,  22,  11,   8, -18,
        -18,  -6,  16,  25,  16,  17,   4, -18,
        -23,  -3,  -1,  15,  10,  -3, -20, -22,
        -42, -20, -10,  -5,  -2, -20, -23, -44,
        -29, -51, -23, -15, -22, -18, -50, -64
    },
    // BISHOP
    {
        -14, -21, -11,  -8,  -7,  -9, -17, -24,
         -8,  -4,   7, -12,  -3, -13,  -4, -14,
          2,  -8,   0,  -1,  -2,   6,   0,   4,
         -3,   9,  12,   9,  14,  10,   3,   2,
         -6,   3,  13,  19,   7,  10,  -3,  -9,
        -12,  -3,   8,  10,  13,   3,  -7, -15,
        -14, -18,  -7,  -1,   4,  -9, -15, -27,
        -23,  -9, -23,  -5,  -9, -16,  -5, -17
    },
    // ROOK
    {
        13,  10,  18,  15,  12,  12,   8,   5,
        11,  13,  13,  11,  -3,   3,   8,   3,
         7,   7,   7,   5,   4,  -3,  -5,  -3,
         4,   3,  13,   1,   2,   1,  -1,   2,
         3,   5,   8,   4,  -5,  -6,  -8, -11,
        -4,   0,  -5,  -1,  -7, -12,  -8, -16,
        -6,  -6,   0,   2,  -9,  -9, -11,  -3,
        -9,   2,   3,  -1,  -5, -13,   4, -20
    },
    // QUEEN
    {
         -9,  22,  22,  27,  27,  19,  10,  20,
        -17,  20,  32,  41,  58,  25,  30,   0,
        -20,   6,   9,  49,  47,  35,  19,   9,
          3,  22,  24,  45,  57,  40,  57,  36,
        -18,  28,  19,  47,  31,  34,  39,  23,
        -16, -27,  15,   6,   9,  17,  10,   5,
        -22, -23, -30, -16, -16, -23, -36, -32,
        -33, -28, -22, -43,  -5, -32, -20, -41
    },
    // KING
    {
        -74, -35, -18, -18, -11,  15,   4, -17,
        -12,  17,  14,  17,  17,  38,  23,  11,
         10,  17,  23,  15,  20,  45,  44,  13,
         -8,  22,  24,  27,  26,  33,  26,   3,
        -18,  -4,  21,  24,  27,  23,   9, -11,
        -19,  -3,  11,  21,  23,  16,   7,  -9,
        -27, -11,   4,  13,  14,   4,  -5, -17,
        -53, -34, -21, -11, -28, -14, -24, -43
    }
};

} // namespace pesto

namespace eval {

namespace {

constexpr int kPassedPawnMg[8] = {0, 5, 10, 20, 35, 60, 105, 0};
constexpr int kPassedPawnEg[8] = {0, 10, 18, 34, 62, 105, 170, 0};

constexpr int kKnightMobMg[9]  = {-18, -10, -4, 0, 4, 8, 11, 14, 16};
constexpr int kKnightMobEg[9]  = {-22, -12, -4, 1, 5, 9, 12, 15, 18};
constexpr int kBishopMobMg[14] = {-20, -11, -4, 2, 7, 11, 15, 18, 21, 23, 25, 27, 28, 29};
constexpr int kBishopMobEg[14] = {-24, -12, -4, 2, 8, 13, 17, 21, 24, 26, 28, 30, 31, 32};
constexpr int kRookMobMg[15]   = {-16, -9, -4, 0, 3, 6, 9, 12, 14, 16, 18, 20, 21, 22, 23};
constexpr int kRookMobEg[15]   = {-18, -10, -3, 2, 7, 11, 15, 18, 21, 24, 26, 28, 30, 31, 32};
constexpr int kQueenMobMg[28]  = {
    -12, -8, -5, -2, 0, 2, 4, 6, 7, 8, 9, 10, 11, 12,
     13, 14, 15, 16, 17, 17, 18, 18, 19, 19, 20, 20, 21, 21
};
constexpr int kQueenMobEg[28]  = {
    -16, -10, -6, -3, 0, 3, 6, 8, 10, 12, 14, 15, 17, 18,
     19, 20, 21, 22, 23, 24, 25, 26, 26, 27, 28, 28, 29, 29
};

constexpr int kAttackWeight[6] = {0, 2, 2, 3, 5, 0};

Bitboard passed_mask(Color c, Square sq) {
    const int f = file_of(sq);
    const int r = rank_of(sq);
    Bitboard files = file_bb(f);
    if (f > 0) files |= file_bb(f - 1);
    if (f < 7) files |= file_bb(f + 1);
    Bitboard ahead = 0;
    if (c == WHITE) {
        for (int nr = r + 1; nr < 8; ++nr) ahead |= rank_bb(nr);
    } else {
        for (int nr = r - 1; nr >= 0; --nr) ahead |= rank_bb(nr);
    }
    return files & ahead;
}

Bitboard adjacent_files(int f) {
    Bitboard m = 0;
    if (f > 0) m |= file_bb(f - 1);
    if (f < 7) m |= file_bb(f + 1);
    return m;
}

PieceType least_valuable_attacker(const Position& pos, Bitboard attackers, Color side, Square& out_sq) {
    for (int pt = PAWN; pt <= KING; ++pt) {
        const auto p = static_cast<PieceType>(pt);
        Bitboard subset = attackers & pos.pieces(side, p);
        if (subset) {
            out_sq = lsb(subset);
            return p;
        }
    }
    return NO_PIECE_TYPE;
}

} // namespace

int pesto_score_white(const Position& pos) {
    int mg[2] = {0, 0};
    int eg[2] = {0, 0};
    int phase = 0;

    for (int sq = 0; sq < SQUARE_NB; ++sq) {
        const Piece p = pos.piece_on(static_cast<Square>(sq));
        if (p == NO_PIECE) continue;
        const Color c = piece_color(p);
        const PieceType pt = piece_type(p);
        const int idx = (c == WHITE) ? static_cast<int>(flip_rank(static_cast<Square>(sq))) : sq;
        mg[c] += pesto::kMgValue[pt] + pesto::kMgPst[pt][idx];
        eg[c] += pesto::kEgValue[pt] + pesto::kEgPst[pt][idx];
        phase += pesto::kPhaseInc[pt];
    }

    const int mg_phase = std::min(phase, 24);
    const int eg_phase = 24 - mg_phase;
    const int mg_score = mg[WHITE] - mg[BLACK];
    const int eg_score = eg[WHITE] - eg[BLACK];
    return (mg_score * mg_phase + eg_score * eg_phase) / 24;
}

Score evaluate(const Position& pos, const nnue::Accumulator* acc) {
    if (nnue::use_nnue()) {
        if (const nnue::Network* net = nnue::active_network(); net && net->is_loaded()) {
            if (acc && acc->computed[WHITE] && acc->computed[BLACK]) {
                return net->evaluate(pos, *acc);
            }
            return net->evaluate_refresh(pos);
        }
    }
    return evaluate_hce(pos);
}

Score evaluate_hce(const Position& pos) {
    int mg[2] = {0, 0};
    int eg[2] = {0, 0};
    int phase = 0;

    const Bitboard occ = pos.pieces();
    const Bitboard w_pawns = pos.pieces(WHITE, PAWN);
    const Bitboard b_pawns = pos.pieces(BLACK, PAWN);
    const Bitboard pawns[2] = {w_pawns, b_pawns};
    const Bitboard pawn_att[2] = {
        bitboards::pawn_attacks_bb(WHITE, w_pawns),
        bitboards::pawn_attacks_bb(BLACK, b_pawns)
    };
    const Bitboard king_zone[2] = {
        bitboards::king_attacks(pos.king_sq(WHITE)) | sq_bb(pos.king_sq(WHITE)),
        bitboards::king_attacks(pos.king_sq(BLACK)) | sq_bb(pos.king_sq(BLACK))
    };
    int king_attack_units[2] = {0, 0};
    int king_attackers[2] = {0, 0};

    for (int ci = 0; ci < COLOR_NB; ++ci) {
        const auto c = static_cast<Color>(ci);
        const Color them = ~c;
        const Bitboard own_pawns = pawns[c];
        const Bitboard enemy_pawns = pawns[them];
        const Bitboard mob_mask = ~(pos.pieces(c) | pawn_att[them]);

        // Bishop pair bonus.
        if (popcount(pos.pieces(c, BISHOP)) >= 2) {
            mg[c] += 30;
            eg[c] += 50;
        }

        // Pieces loop: PeSTO + mobility + rook files + king attacks.
        for (int pti = PAWN; pti <= KING; ++pti) {
            const auto pt = static_cast<PieceType>(pti);
            Bitboard bb = pos.pieces(c, pt);
            while (bb) {
                const Square sq = pop_lsb(bb);
                const int pst_idx = (c == WHITE) ? static_cast<int>(flip_rank(sq)) : static_cast<int>(sq);
                mg[c] += pesto::kMgValue[pt] + pesto::kMgPst[pt][pst_idx];
                eg[c] += pesto::kEgValue[pt] + pesto::kEgPst[pt][pst_idx];
                phase += pesto::kPhaseInc[pt];

                if (pt == PAWN) {
                    const int f = file_of(sq);
                    const int r_rel = relative_rank(c, sq);
                    const Bitboard same_file = file_bb(f);
                    // Doubled pawn.
                    if (popcount(own_pawns & same_file) > 1) {
                        mg[c] -= 10;
                        eg[c] -= 18;
                    }
                    // Isolated pawn.
                    if (!(own_pawns & adjacent_files(f))) {
                        mg[c] -= 12;
                        eg[c] -= 18;
                    }
                    // Phalanx / defended pawn.
                    if (bitboards::pawn_attacks(them, sq) & own_pawns) {
                        mg[c] += 7;
                        eg[c] += 6;
                    }
                    // Passed pawn.
                    if (!(enemy_pawns & passed_mask(c, sq))) {
                        mg[c] += kPassedPawnMg[r_rel];
                        eg[c] += kPassedPawnEg[r_rel];
                        // Bonus if friendly king close in endgame.
                        if (r_rel >= 4) {
                            const int f_dist = std::max(
                                std::abs(file_of(pos.king_sq(c)) - f),
                                std::abs(rank_of(pos.king_sq(c)) - rank_of(sq)));
                            const int e_dist = std::max(
                                std::abs(file_of(pos.king_sq(them)) - f),
                                std::abs(rank_of(pos.king_sq(them)) - rank_of(sq)));
                            eg[c] += (e_dist - f_dist) * (r_rel - 3) * 2;
                        }
                    }
                } else if (pt == KNIGHT) {
                    const Bitboard att = bitboards::knight_attacks(sq);
                    const int mob = popcount(att & mob_mask);
                    mg[c] += kKnightMobMg[mob];
                    eg[c] += kKnightMobEg[mob];
                    if (att & king_zone[them]) {
                        king_attack_units[c] += kAttackWeight[KNIGHT];
                        ++king_attackers[c];
                    }
                } else if (pt == BISHOP) {
                    const Bitboard att = bitboards::bishop_attacks(sq, occ);
                    const int mob = popcount(att & mob_mask);
                    mg[c] += kBishopMobMg[mob];
                    eg[c] += kBishopMobEg[mob];
                    if (att & king_zone[them]) {
                        king_attack_units[c] += kAttackWeight[BISHOP];
                        ++king_attackers[c];
                    }
                } else if (pt == ROOK) {
                    const Bitboard att = bitboards::rook_attacks(sq, occ);
                    const int mob = popcount(att & mob_mask);
                    mg[c] += kRookMobMg[mob];
                    eg[c] += kRookMobEg[mob];
                    const Bitboard fbb = file_bb(sq);
                    if (!(own_pawns & fbb)) {
                        if (!(enemy_pawns & fbb)) {
                            mg[c] += 22;
                            eg[c] += 12;
                        } else {
                            mg[c] += 12;
                            eg[c] += 6;
                        }
                    }
                    if (relative_rank(c, sq) == 6 &&
                        (relative_rank(c, pos.king_sq(them)) == 7 || (enemy_pawns & rank_bb(sq)))) {
                        mg[c] += 18;
                        eg[c] += 28;
                    }
                    if (att & king_zone[them]) {
                        king_attack_units[c] += kAttackWeight[ROOK];
                        ++king_attackers[c];
                    }
                } else if (pt == QUEEN) {
                    const Bitboard att = bitboards::queen_attacks(sq, occ);
                    const int mob = std::min(27, popcount(att & mob_mask));
                    mg[c] += kQueenMobMg[mob];
                    eg[c] += kQueenMobEg[mob];
                    if (att & king_zone[them]) {
                        king_attack_units[c] += kAttackWeight[QUEEN];
                        ++king_attackers[c];
                    }
                }
            }
        }

        // King pawn shield (when castled or on corner wings in middlegame).
        const Square ksq = pos.king_sq(c);
        const int kf = file_of(ksq);
        const int kr_rel = relative_rank(c, ksq);
        if (kr_rel <= 1 && (kf <= 2 || kf >= 5)) {
            const int shield_r1 = (c == WHITE) ? 1 : 6;
            const int shield_r2 = (c == WHITE) ? 2 : 5;
            const int start_f = std::max(0, kf - 1);
            const int end_f = std::min(7, kf + 1);
            for (int f = start_f; f <= end_f; ++f) {
                const Bitboard fbb = file_bb(f);
                if (own_pawns & sq_bb(make_square(f, shield_r1))) {
                    mg[c] += 12;
                } else if (own_pawns & sq_bb(make_square(f, shield_r2))) {
                    mg[c] += 6;
                } else if (!(own_pawns & fbb)) {
                    mg[c] -= 18;
                }
            }
        }
    }

    // Apply king danger from coordinated enemy attackers.
    for (int ci = 0; ci < COLOR_NB; ++ci) {
        if (king_attackers[ci] >= 2) {
            const int danger = std::min(300, king_attack_units[ci] * king_attack_units[ci] / 2);
            mg[ci] += danger;
        }
    }

    const int mg_phase = std::min(phase, 24);
    const int eg_phase = 24 - mg_phase;
    const int mg_score = mg[WHITE] - mg[BLACK];
    const int eg_score = eg[WHITE] - eg[BLACK];
    int score = (mg_score * mg_phase + eg_score * eg_phase) / 24;

    if (pos.side_to_move() == BLACK) score = -score;
    score += 12; // tempo bonus
    return static_cast<Score>(std::clamp(score, -SCORE_TB_WIN + 1000, SCORE_TB_WIN - 1000));
}

bool has_non_pawn_material(const Position& pos, Color c) {
    return (pos.pieces(c, KNIGHT) | pos.pieces(c, BISHOP) |
            pos.pieces(c, ROOK) | pos.pieces(c, QUEEN)) != 0;
}

bool see_ge(const Position& pos, Move m, int threshold) {
    if (m.is_castle()) return threshold <= 0;

    const Square from = m.from();
    const Square to = m.to();
    const Piece attacker_piece = pos.piece_on(from);
    if (attacker_piece == NO_PIECE) return false;
    PieceType next_victim = m.is_promotion() ? m.promo_type() : piece_type(attacker_piece);

    int balance = 0;
    if (m.is_ep()) {
        balance = piece_value_see(PAWN);
    } else {
        const Piece target = pos.piece_on(to);
        if (target != NO_PIECE) balance = piece_value_see(piece_type(target));
    }
    if (m.is_promotion()) {
        balance += piece_value_see(m.promo_type()) - piece_value_see(PAWN);
    }
    balance -= threshold;
    if (balance < 0) return false;

    balance -= piece_value_see(next_victim);
    if (balance >= 0) return true;

    const Bitboard bishops = pos.pieces(BISHOP) | pos.pieces(QUEEN);
    const Bitboard rooks = pos.pieces(ROOK) | pos.pieces(QUEEN);

    Bitboard occ = pos.pieces() ^ sq_bb(from) ^ sq_bb(to);
    if (m.is_ep()) {
        const Square cap_sq = static_cast<Square>(piece_color(attacker_piece) == WHITE ? to - 8 : to + 8);
        occ ^= sq_bb(cap_sq);
    }
    Bitboard attackers = pos.attackers_to(to, occ) & occ;

    Color side = ~piece_color(attacker_piece);
    int res = 1;

    while (true) {
        Bitboard my_attackers = attackers & pos.pieces(side);
        if (!my_attackers) break;

        res ^= 1;
        Square lva_sq = NO_SQ;
        const PieceType lva = least_valuable_attacker(pos, my_attackers, side, lva_sq);
        if (lva == KING) {
            if (attackers & pos.pieces(~side)) res ^= 1;
            break;
        }

        balance = -balance - 1 - piece_value_see(lva);
        occ ^= sq_bb(lva_sq);
        if (lva == PAWN || lva == BISHOP || lva == QUEEN) {
            attackers |= bitboards::bishop_attacks(to, occ) & bishops;
        }
        if (lva == ROOK || lva == QUEEN) {
            attackers |= bitboards::rook_attacks(to, occ) & rooks;
        }
        attackers &= occ;

        side = ~side;
        if (balance >= 0) {
            if (lva == KING && (attackers & pos.pieces(side))) {
                res ^= 1;
            }
            break;
        }
    }

    return res != 0;
}

Wdl score_to_wdl(Score score, int game_ply) {
    if (score >= SCORE_TB_WIN_IN_MAX) return {1000, 0, 0};
    if (score <= SCORE_TB_LOSS_IN_MAX) return {0, 0, 1000};

    // Guaranteed-positive smooth logistic model (Stockfish-style game-ply scaling, SCALE = 400).
    // Strictly monotonic in score with a > 0, b > 0 for every ply; W + D + L == 1000 exact.
    const double m = std::clamp(static_cast<double>(game_ply), 16.0, 240.0) / 64.0;
    const double a = std::clamp(340.0 - 45.0 * m, 150.0, 340.0);
    const double b = std::clamp(110.0 - 10.0 * m, 65.0, 110.0);

    const double v = static_cast<double>(score);
    const double win_p  = 1.0 / (1.0 + std::exp((a - v) / b));
    const double loss_p = 1.0 / (1.0 + std::exp((a + v) / b));

    int w = std::clamp(static_cast<int>(std::llround(win_p * 1000.0)), 0, 1000);
    int l = std::clamp(static_cast<int>(std::llround(loss_p * 1000.0)), 0, 1000);
    if (w + l > 1000) {
        const int excess = (w + l) - 1000;
        if (w >= l) w -= excess;
        else l -= excess;
    }
    const int d = 1000 - w - l;
    return {w, d, l};
}

} // namespace eval
} // namespace archon
