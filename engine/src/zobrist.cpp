#include "zobrist.hpp"

namespace archon::zobrist {

Key piece_sq[PIECE_NB][SQUARE_NB]{};
Key castling[16]{};
Key ep_file[8]{};
Key side = 0;

namespace {

bool initialized = false;

uint64_t splitmix64(uint64_t& state) {
    uint64_t z = (state += 0x9E3779B97F4A7C15ULL);
    z = (z ^ (z >> 30)) * 0xBF58476D1CE4E5B9ULL;
    z = (z ^ (z >> 27)) * 0x94D049BB133111EBULL;
    return z ^ (z >> 31);
}

} // namespace

void init() {
    if (initialized) return;
    uint64_t seed = 0x415243484F4E3031ULL; // "ARCHON01"
    for (int p = 0; p < PIECE_NB; ++p) {
        for (int sq = 0; sq < SQUARE_NB; ++sq) {
            piece_sq[p][sq] = splitmix64(seed);
        }
    }
    for (int c = 0; c < 16; ++c) {
        castling[c] = splitmix64(seed);
    }
    for (int f = 0; f < 8; ++f) {
        ep_file[f] = splitmix64(seed);
    }
    side = splitmix64(seed);
    initialized = true;
}

} // namespace archon::zobrist
