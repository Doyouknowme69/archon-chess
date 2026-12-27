#pragma once

#include <cstdint>
#include <string>

namespace archon::datagen {

// Exact 32-byte BulletFormat record (compatible with PyTorch trainer & jw1912/bullet).
#pragma pack(push, 1)
struct BulletRecord {
    uint64_t occ = 0;         // Occupied bitboard (rank-flipped when original STM is Black)
    uint8_t pcs[16]{};        // 4-bit piece nibbles (color_bit<<3 | piece_type), STM-relative
    int16_t score = 0;        // Centipawns from STM perspective
    uint8_t result = 1;       // 0 = loss, 1 = draw, 2 = win (STM perspective)
    uint8_t ksq = 0;          // STM king square (flipped if Black)
    uint8_t opp_ksq = 0;      // NSTM king square (flipped if Black)
    uint8_t extra[3]{};       // Reserved/metadata
};
#pragma pack(pop)
static_assert(sizeof(BulletRecord) == 32, "BulletRecord must be exactly 32 bytes");

// Generates `target_records` quiet self-play BulletFormat positions into `out_path`.
bool run_datagen(const std::string& out_path,
                 uint64_t target_records,
                 int depth = 4,
                 int threads = 2,
                 uint64_t seed = 0xA2C4072026ULL);

} // namespace archon::datagen
