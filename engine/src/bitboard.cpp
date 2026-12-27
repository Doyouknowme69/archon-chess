#include "bitboard.hpp"

#include <chrono>
#include <cstdlib>
#include <cstring>

namespace archon::bitboards {

Bitboard pawn_attacks_table[COLOR_NB][SQUARE_NB]{};
Bitboard knight_attacks_table[SQUARE_NB]{};
Bitboard king_attacks_table[SQUARE_NB]{};
Bitboard between_table[SQUARE_NB][SQUARE_NB]{};
Bitboard line_table[SQUARE_NB][SQUARE_NB]{};
Magic bishop_magics[SQUARE_NB]{};
Magic rook_magics[SQUARE_NB]{};

namespace {

constexpr size_t BISHOP_TABLE_SIZE = 5248;
constexpr size_t ROOK_TABLE_SIZE = 102400;

Bitboard bishop_attacks_storage[BISHOP_TABLE_SIZE]{};
Bitboard rook_attacks_storage[ROOK_TABLE_SIZE]{};
bool initialized = false;
double last_init_ms = 0.0;

Bitboard bishop_mask(Square s) {
    Bitboard result = 0;
    const int f = file_of(s);
    const int r = rank_of(s);
    constexpr int df[4] = {1, 1, -1, -1};
    constexpr int dr[4] = {1, -1, 1, -1};
    for (int d = 0; d < 4; ++d) {
        int nf = f + df[d];
        int nr = r + dr[d];
        while (nf > 0 && nf < 7 && nr > 0 && nr < 7) {
            result |= sq_bb(make_square(nf, nr));
            nf += df[d];
            nr += dr[d];
        }
    }
    return result;
}

Bitboard rook_mask(Square s) {
    Bitboard result = 0;
    const int f = file_of(s);
    const int r = rank_of(s);
    for (int nr = r + 1; nr < 7; ++nr) result |= sq_bb(make_square(f, nr));
    for (int nr = r - 1; nr > 0; --nr) result |= sq_bb(make_square(f, nr));
    for (int nf = f + 1; nf < 7; ++nf) result |= sq_bb(make_square(nf, r));
    for (int nf = f - 1; nf > 0; --nf) result |= sq_bb(make_square(nf, r));
    return result;
}

void init_leapers() {
    constexpr int kKnightDf[8] = {-2, -2, -1, -1, 1, 1, 2, 2};
    constexpr int kKnightDr[8] = {-1, 1, -2, 2, -2, 2, -1, 1};
    constexpr int kKingDf[8]   = {-1, -1, -1, 0, 0, 1, 1, 1};
    constexpr int kKingDr[8]   = {-1, 0, 1, -1, 1, -1, 0, 1};

    for (int sq = 0; sq < SQUARE_NB; ++sq) {
        const auto s = static_cast<Square>(sq);
        const int f = file_of(s);
        const int r = rank_of(s);

        Bitboard w_pawn = 0;
        if (is_valid_sq(f - 1, r + 1)) w_pawn |= sq_bb(make_square(f - 1, r + 1));
        if (is_valid_sq(f + 1, r + 1)) w_pawn |= sq_bb(make_square(f + 1, r + 1));
        pawn_attacks_table[WHITE][sq] = w_pawn;

        Bitboard b_pawn = 0;
        if (is_valid_sq(f - 1, r - 1)) b_pawn |= sq_bb(make_square(f - 1, r - 1));
        if (is_valid_sq(f + 1, r - 1)) b_pawn |= sq_bb(make_square(f + 1, r - 1));
        pawn_attacks_table[BLACK][sq] = b_pawn;

        Bitboard knight = 0;
        for (int i = 0; i < 8; ++i) {
            if (is_valid_sq(f + kKnightDf[i], r + kKnightDr[i])) {
                knight |= sq_bb(make_square(f + kKnightDf[i], r + kKnightDr[i]));
            }
        }
        knight_attacks_table[sq] = knight;

        Bitboard king = 0;
        for (int i = 0; i < 8; ++i) {
            if (is_valid_sq(f + kKingDf[i], r + kKingDr[i])) {
                king |= sq_bb(make_square(f + kKingDf[i], r + kKingDr[i]));
            }
        }
        king_attacks_table[sq] = king;
    }
}

void init_lines() {
    for (int a = 0; a < SQUARE_NB; ++a) {
        for (int b = 0; b < SQUARE_NB; ++b) {
            between_table[a][b] = 0;
            line_table[a][b] = 0;
            if (a == b) continue;
            const auto sa = static_cast<Square>(a);
            const auto sb = static_cast<Square>(b);
            const int df = file_of(sb) - file_of(sa);
            const int dr = rank_of(sb) - rank_of(sa);
            const bool same_rank = (dr == 0);
            const bool same_file = (df == 0);
            const bool same_diag = (std::abs(df) == std::abs(dr));
            if (!same_rank && !same_file && !same_diag) continue;

            const int step_f = (df == 0) ? 0 : (df > 0 ? 1 : -1);
            const int step_r = (dr == 0) ? 0 : (dr > 0 ? 1 : -1);

            int f = file_of(sa) + step_f;
            int r = rank_of(sa) + step_r;
            while (f != file_of(sb) || r != rank_of(sb)) {
                between_table[a][b] |= sq_bb(make_square(f, r));
                f += step_f;
                r += step_r;
            }

            Bitboard line = sq_bb(sa) | sq_bb(sb) | between_table[a][b];
            f = file_of(sa) - step_f;
            r = rank_of(sa) - step_r;
            while (is_valid_sq(f, r)) {
                line |= sq_bb(make_square(f, r));
                f -= step_f;
                r -= step_r;
            }
            f = file_of(sb) + step_f;
            r = rank_of(sb) + step_r;
            while (is_valid_sq(f, r)) {
                line |= sq_bb(make_square(f, r));
                f += step_f;
                r += step_r;
            }
            line_table[a][b] = line;
        }
    }
}

constexpr Bitboard kBishopMagics[SQUARE_NB] = {
    0x2004101000408086ULL, 0x1030106083094404ULL, 0x0810042080240200ULL, 0x0104042080102014ULL,
    0x0081104008260004ULL, 0x2046901008232180ULL, 0x0208440464C00000ULL, 0x80A2008400829080ULL,
    0x140818B001260418ULL, 0xA0140801012C0100ULL, 0x000208A20A420000ULL, 0x0050080681020210ULL,
    0x0000011040400000ULL, 0x0610042420080000ULL, 0x1008040101109000ULL, 0x0420002108021018ULL,
    0x8040200408880108ULL, 0x0010004401020410ULL, 0x01010050040C8210ULL, 0xE208040404200800ULL,
    0x086A000412024000ULL, 0x000A000409110800ULL, 0x502400510082102BULL, 0x002080820A010150ULL,
    0x01020A0020208418ULL, 0x0A08120128104540ULL, 0x8008080A09020421ULL, 0x0310040020401220ULL,
    0x1019010002104010ULL, 0x4004810002806018ULL, 0x2001285001080800ULL, 0xF228808004242400ULL,
    0x1010041000200268ULL, 0x0000882040090200ULL, 0x0001824049940C00ULL, 0x5034020080080082ULL,
    0x0021020200040050ULL, 0x1008880043060103ULL, 0x0008850400204230ULL, 0x0C48020090E02080ULL,
    0x020D143040000404ULL, 0x0000510410082008ULL, 0x4008820801040200ULL, 0x0000220202001420ULL,
    0x2001310202002422ULL, 0x0020010220220200ULL, 0x3C10500081100484ULL, 0x001000B200408080ULL,
    0x1804010802102000ULL, 0xC001004210042000ULL, 0x0C04882201106108ULL, 0x190010C02088288EULL,
    0x0040049042020000ULL, 0x0080080208420000ULL, 0xC004200431020002ULL, 0x40200410A0831080ULL,
    0x0082104802082000ULL, 0x2001102082082000ULL, 0x44380882022F0419ULL, 0x8008000400840C44ULL,
    0x0100068809210104ULL, 0x0008C00928100428ULL, 0x00A05052100400A8ULL, 0x082008210C440048ULL
};

constexpr Bitboard kRookMagics[SQUARE_NB] = {
    0x1200108020420102ULL, 0x1080104008802000ULL, 0x8100110008402004ULL, 0x0100040810002100ULL,
    0x0500080051000412ULL, 0x0100020400010008ULL, 0x0400140822100091ULL, 0x0080028000592100ULL,
    0x0800800483604000ULL, 0xA001002100804000ULL, 0x4004802000100480ULL, 0x0020040042010080ULL,
    0x4300800800800400ULL, 0x8022000450490200ULL, 0x7002008408214200ULL, 0x00A0800100004080ULL,
    0x0100808000400020ULL, 0x0008850020401100ULL, 0x0122020010284080ULL, 0x0051010008100322ULL,
    0x0024008080040800ULL, 0x4000808002000400ULL, 0x0C02440021028810ULL, 0x0400020021008044ULL,
    0x8000400480008031ULL, 0x00C0008080200040ULL, 0x0010002020040800ULL, 0x0003420200200910ULL,
    0x0802000A00200410ULL, 0x0004000480020080ULL, 0x2009004100820004ULL, 0x0C80008200005124ULL,
    0xA280400285800028ULL, 0x0030802001804000ULL, 0x8080200080801002ULL, 0x008621000D001001ULL,
    0x1000800800800400ULL, 0x0002000802000410ULL, 0x4100812844000210ULL, 0x0800138442002104ULL,
    0x4001004200820021ULL, 0x3000201000424000ULL, 0x0009002000470010ULL, 0x0140081022020040ULL,
    0x8001008800110004ULL, 0x808C000201004040ULL, 0x0012011A080C0030ULL, 0x00080241068A0004ULL,
    0x0050418002610100ULL, 0xA4C0004421108100ULL, 0x0001004010200100ULL, 0x1408100080080080ULL,
    0x1001001008008500ULL, 0x2801000804000300ULL, 0x8000081001820400ULL, 0x20051040A1041200ULL,
    0x0043031380002041ULL, 0x0340084220108101ULL, 0x0004201008804202ULL, 0x6203002008051001ULL,
    0x0802000420081102ULL, 0x8401000400020801ULL, 0x118028100A8E0904ULL, 0x0401204900248406ULL
};

void init_magic_table(bool is_rook, Magic magics[SQUARE_NB], Bitboard* storage, size_t capacity) {
    const Bitboard* fixed_magics = is_rook ? kRookMagics : kBishopMagics;

    // True 3-step Kogge-Stone fill (branchless parallel doubling -> minimal ops per subset).
    auto rook_rays = [](Bitboard gen, Bitboard occ) -> Bitboard {
        const Bitboard empty = ~occ;
        Bitboard att = 0;
        Bitboard g, p;

        // North
        g = gen; p = empty;
        g |= p & (g << 8); p &= (p << 8);
        g |= p & (g << 16); p &= (p << 16);
        g |= p & (g << 32);
        att |= (g << 8);

        // South
        g = gen; p = empty;
        g |= p & (g >> 8); p &= (p >> 8);
        g |= p & (g >> 16); p &= (p >> 16);
        g |= p & (g >> 32);
        att |= (g >> 8);

        // East (+1): H wraps into A, so clear A on destination (p = empty & not_a).
        const Bitboard not_a = ~FILE_A_BB;
        const Bitboard not_h = ~FILE_H_BB;
        g = gen; p = empty & not_a;
        g |= p & (g << 1); p &= (p << 1);
        g |= p & (g << 2); p &= (p << 2);
        g |= p & (g << 4);
        att |= (g << 1) & not_a;

        // West (-1): A wraps into H, so clear H on destination (p = empty & not_h).
        g = gen; p = empty & not_h;
        g |= p & (g >> 1); p &= (p >> 1);
        g |= p & (g >> 2); p &= (p >> 2);
        g |= p & (g >> 4);
        att |= (g >> 1) & not_h;

        return att;
    };

    auto bishop_rays = [](Bitboard gen, Bitboard occ) -> Bitboard {
        const Bitboard empty = ~occ;
        const Bitboard not_a = ~FILE_A_BB;
        const Bitboard not_h = ~FILE_H_BB;
        Bitboard att = 0;
        Bitboard g, p;

        // NE (+9): H wraps into A -> clear A
        g = gen; p = empty & not_a;
        g |= p & (g << 9); p &= (p << 9);
        g |= p & (g << 18); p &= (p << 18);
        g |= p & (g << 36);
        att |= (g << 9) & not_a;

        // NW (+7): A wraps into H -> clear H
        g = gen; p = empty & not_h;
        g |= p & (g << 7); p &= (p << 7);
        g |= p & (g << 14); p &= (p << 14);
        g |= p & (g << 28);
        att |= (g << 7) & not_h;

        // SE (-7): H wraps into A -> clear A
        g = gen; p = empty & not_a;
        g |= p & (g >> 7); p &= (p >> 7);
        g |= p & (g >> 14); p &= (p >> 14);
        g |= p & (g >> 28);
        att |= (g >> 7) & not_a;

        // SW (-9): A wraps into H -> clear H
        g = gen; p = empty & not_h;
        g |= p & (g >> 9); p &= (p >> 9);
        g |= p & (g >> 18); p &= (p >> 18);
        g |= p & (g >> 36);
        att |= (g >> 9) & not_h;

        return att;
    };

    size_t offset = 0;
    for (int sq = 0; sq < SQUARE_NB; ++sq) {
        const auto s = static_cast<Square>(sq);
        const Bitboard gen = sq_bb(s);
        const Bitboard mask = is_rook ? rook_mask(s) : bishop_mask(s);
        const int bits = popcount(mask);
        const uint32_t count = 1U << bits;
        const uint32_t shift = static_cast<uint32_t>(64 - bits);

        Magic& m = magics[sq];
        m.mask = mask;
        m.magic = fixed_magics[sq];
        m.shift = shift;
        m.attacks = storage + offset;
        offset += count;
        if (offset > capacity) {
            std::abort();
        }

        Bitboard occ = 0;
        if (is_rook) {
            do {
                m.attacks[(occ * m.magic) >> shift] = rook_rays(gen, occ);
                occ = (occ - mask) & mask;
            } while (occ != 0);
        } else {
            do {
                m.attacks[(occ * m.magic) >> shift] = bishop_rays(gen, occ);
                occ = (occ - mask) & mask;
            } while (occ != 0);
        }
    }
}

} // namespace

Bitboard sliding_bishop_slow(Square s, Bitboard occupied) {
    Bitboard attacks = 0;
    const int f = file_of(s);
    const int r = rank_of(s);
    constexpr int df[4] = {1, 1, -1, -1};
    constexpr int dr[4] = {1, -1, 1, -1};
    for (int d = 0; d < 4; ++d) {
        int nf = f + df[d];
        int nr = r + dr[d];
        while (is_valid_sq(nf, nr)) {
            const Bitboard b = sq_bb(make_square(nf, nr));
            attacks |= b;
            if (occupied & b) break;
            nf += df[d];
            nr += dr[d];
        }
    }
    return attacks;
}

Bitboard sliding_rook_slow(Square s, Bitboard occupied) {
    Bitboard attacks = 0;
    const int f = file_of(s);
    const int r = rank_of(s);
    constexpr int df[4] = {1, -1, 0, 0};
    constexpr int dr[4] = {0, 0, 1, -1};
    for (int d = 0; d < 4; ++d) {
        int nf = f + df[d];
        int nr = r + dr[d];
        while (is_valid_sq(nf, nr)) {
            const Bitboard b = sq_bb(make_square(nf, nr));
            attacks |= b;
            if (occupied & b) break;
            nf += df[d];
            nr += dr[d];
        }
    }
    return attacks;
}

void init() {
    if (initialized) return;
    const auto t0 = std::chrono::steady_clock::now();
    init_leapers();
    init_lines();
    init_magic_table(false, bishop_magics, bishop_attacks_storage, BISHOP_TABLE_SIZE);
    init_magic_table(true, rook_magics, rook_attacks_storage, ROOK_TABLE_SIZE);
    const auto t1 = std::chrono::steady_clock::now();
    last_init_ms = std::chrono::duration<double, std::milli>(t1 - t0).count();
    initialized = true;
}

double init_time_ms() {
    return last_init_ms;
}

bool verify_magics() {
    init();
    for (int sq = 0; sq < SQUARE_NB; ++sq) {
        const auto s = static_cast<Square>(sq);
        const Bitboard bmask = bishop_magics[sq].mask;
        Bitboard occ = 0;
        do {
            if (bishop_attacks(s, occ) != sliding_bishop_slow(s, occ)) return false;
            occ = (occ - bmask) & bmask;
        } while (occ != 0);

        const Bitboard rmask = rook_magics[sq].mask;
        occ = 0;
        do {
            if (rook_attacks(s, occ) != sliding_rook_slow(s, occ)) return false;
            occ = (occ - rmask) & rmask;
        } while (occ != 0);
    }
    return true;
}

} // namespace archon::bitboards
