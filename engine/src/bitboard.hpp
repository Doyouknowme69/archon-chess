#pragma once

#include "types.hpp"

#include <bit>

namespace archon {

constexpr Bitboard sq_bb(Square s) {
    return Bitboard{1} << static_cast<int>(s);
}

constexpr Bitboard FILE_A_BB = 0x0101010101010101ULL;
constexpr Bitboard FILE_B_BB = FILE_A_BB << 1;
constexpr Bitboard FILE_C_BB = FILE_A_BB << 2;
constexpr Bitboard FILE_D_BB = FILE_A_BB << 3;
constexpr Bitboard FILE_E_BB = FILE_A_BB << 4;
constexpr Bitboard FILE_F_BB = FILE_A_BB << 5;
constexpr Bitboard FILE_G_BB = FILE_A_BB << 6;
constexpr Bitboard FILE_H_BB = FILE_A_BB << 7;

constexpr Bitboard RANK_1_BB = 0xFFULL;
constexpr Bitboard RANK_2_BB = RANK_1_BB << 8;
constexpr Bitboard RANK_3_BB = RANK_1_BB << 16;
constexpr Bitboard RANK_4_BB = RANK_1_BB << 24;
constexpr Bitboard RANK_5_BB = RANK_1_BB << 32;
constexpr Bitboard RANK_6_BB = RANK_1_BB << 40;
constexpr Bitboard RANK_7_BB = RANK_1_BB << 48;
constexpr Bitboard RANK_8_BB = RANK_1_BB << 56;

constexpr Bitboard file_bb(int file) { return FILE_A_BB << file; }
constexpr Bitboard rank_bb(int rank) { return RANK_1_BB << (rank * 8); }
constexpr Bitboard file_bb(Square s) { return file_bb(file_of(s)); }
constexpr Bitboard rank_bb(Square s) { return rank_bb(rank_of(s)); }

inline int popcount(Bitboard b) {
    return std::popcount(b);
}

inline Square lsb(Bitboard b) {
    return static_cast<Square>(std::countr_zero(b));
}

inline Square msb(Bitboard b) {
    return static_cast<Square>(63 - std::countl_zero(b));
}

inline Square pop_lsb(Bitboard& b) {
    Square s = lsb(b);
    b &= b - 1;
    return s;
}

inline bool more_than_one(Bitboard b) {
    return (b & (b - 1)) != 0;
}

namespace bitboards {

struct Magic {
    Bitboard mask;
    Bitboard magic;
    Bitboard* attacks;
    uint32_t shift;

    uint32_t index(Bitboard occupied) const {
        return static_cast<uint32_t>(((occupied & mask) * magic) >> shift);
    }
};

extern Bitboard pawn_attacks_table[COLOR_NB][SQUARE_NB];
extern Bitboard knight_attacks_table[SQUARE_NB];
extern Bitboard king_attacks_table[SQUARE_NB];
extern Bitboard between_table[SQUARE_NB][SQUARE_NB];
extern Bitboard line_table[SQUARE_NB][SQUARE_NB];
extern Magic bishop_magics[SQUARE_NB];
extern Magic rook_magics[SQUARE_NB];

// Initializes all attack tables and verified Magic Bitboards (idempotent).
void init();

// Returns initialization time in milliseconds from the last real init call.
double init_time_ms();

// Verifies every magic table entry against slow ray generation.
bool verify_magics();

// Slow ray helpers (used for magic init & self-tests).
Bitboard sliding_bishop_slow(Square s, Bitboard occupied);
Bitboard sliding_rook_slow(Square s, Bitboard occupied);

inline Bitboard pawn_attacks(Color c, Square s) {
    return pawn_attacks_table[c][s];
}

inline Bitboard knight_attacks(Square s) {
    return knight_attacks_table[s];
}

inline Bitboard king_attacks(Square s) {
    return king_attacks_table[s];
}

inline Bitboard bishop_attacks(Square s, Bitboard occupied) {
    const Magic& m = bishop_magics[s];
    return m.attacks[m.index(occupied)];
}

inline Bitboard rook_attacks(Square s, Bitboard occupied) {
    const Magic& m = rook_magics[s];
    return m.attacks[m.index(occupied)];
}

inline Bitboard queen_attacks(Square s, Bitboard occupied) {
    return bishop_attacks(s, occupied) | rook_attacks(s, occupied);
}

inline Bitboard between_bb(Square a, Square b) {
    return between_table[a][b];
}

inline Bitboard line_bb(Square a, Square b) {
    return line_table[a][b];
}

inline Bitboard pawn_attacks_bb(Color c, Bitboard pawns) {
    if (c == WHITE) {
        return ((pawns & ~FILE_A_BB) << 7) | ((pawns & ~FILE_H_BB) << 9);
    }
    return ((pawns & ~FILE_H_BB) >> 7) | ((pawns & ~FILE_A_BB) >> 9);
}

inline Bitboard shift_north(Bitboard b) { return b << 8; }
inline Bitboard shift_south(Bitboard b) { return b >> 8; }

} // namespace bitboards
} // namespace archon
