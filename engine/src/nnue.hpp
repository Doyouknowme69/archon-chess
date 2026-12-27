#pragma once

#include "position.hpp"
#include "types.hpp"

#include <array>
#include <cstddef>
#include <cstdint>
#include <string>

namespace archon::nnue {

constexpr uint32_t INPUT_SIZE     = 768;
constexpr uint32_t HIDDEN_SIZE    = 512;
constexpr uint32_t OUTPUT_BUCKETS = 8;
constexpr int32_t  QA             = 255;
constexpr int32_t  QB             = 64;
constexpr int32_t  SCALE          = 400;
constexpr uint32_t FORMAT_VERSION = 1;

// Exact 40-byte header for "ARCH" v1 little-endian binary .nnue files.
struct FileHeader {
    uint8_t magic[4];      // "ARCH"
    uint32_t version;      // 1
    uint32_t input_size;   // 768
    uint32_t hidden_size;  // 512
    uint32_t num_buckets;  // 8
    uint32_t qa;           // 255
    uint32_t qb;           // 64
    uint32_t scale;        // 400
    uint32_t flags;        // 0
    uint32_t crc32;        // IEEE CRC32 over body bytes
};
static_assert(sizeof(FileHeader) == 40, "NNUE FileHeader must be 40 bytes");

constexpr size_t BODY_INT16_COUNT =
    static_cast<size_t>(INPUT_SIZE) * HIDDEN_SIZE +
    HIDDEN_SIZE +
    static_cast<size_t>(OUTPUT_BUCKETS) * (HIDDEN_SIZE * 2) +
    OUTPUT_BUCKETS;
constexpr size_t EXPECTED_FILE_SIZE = sizeof(FileHeader) + BODY_INT16_COUNT * sizeof(int16_t);

struct alignas(16) Accumulator {
    alignas(16) int16_t values[COLOR_NB][HIDDEN_SIZE]{};
    bool computed[COLOR_NB] = {false, false};
};

// Maps piece to perspective-relative input feature index [0..767].
inline int feature_index(Color perspective, Piece p, Square sq) {
    const Color pc = piece_color(p);
    const PieceType pt = piece_type(p);
    const int rel_color = (pc == perspective) ? 0 : 1;
    const int rel_sq = (perspective == WHITE) ? static_cast<int>(sq)
                                              : static_cast<int>(flip_rank(sq));
    return rel_color * 384 + static_cast<int>(pt) * 64 + rel_sq;
}

inline int output_bucket(const Position& pos) {
    const int pc = popcount(pos.pieces());
    const int b = (pc - 2) / 4;
    if (b < 0) return 0;
    if (b >= static_cast<int>(OUTPUT_BUCKETS)) return static_cast<int>(OUTPUT_BUCKETS - 1);
    return b;
}

class Network {
public:
    Network() = default;

    bool load_from_file(const std::string& path);
    bool load_from_memory(const uint8_t* data, size_t size, const std::string& label = "<memory>");
    void unload();

    bool is_loaded() const { return loaded_; }
    const std::string& source_label() const { return label_; }
    uint32_t crc32_value() const { return crc32_; }

    // Full accumulator refresh from board state.
    void refresh_accumulator(const Position& pos, Accumulator& acc) const;

    // O(1) incremental update from parent accumulator using StateInfo::dirty.
    void update_accumulator(const Accumulator& prev, const DirtyPiece& dirty, Accumulator& out) const;

    // Evaluates position from side-to-move perspective using precomputed accumulator.
    Score evaluate(const Position& pos, const Accumulator& acc) const;

    // Convenience full-refresh evaluation (used for parity checks / standalone queries).
    Score evaluate_refresh(const Position& pos) const;

    // Returns active SIMD kernel name ("NEON asimd" or "Scalar").
    static const char* simd_name();

    // Exact IEEE CRC32 helper shared with loaders & tests.
    static uint32_t crc32(const uint8_t* data, size_t len);

private:
    int64_t screlu_dot_neon_or_scalar(const int16_t* stm_acc,
                                      const int16_t* nstm_acc,
                                      const int16_t* weights) const;

    alignas(16) std::array<int16_t, INPUT_SIZE * HIDDEN_SIZE> ft_weights_{};
    alignas(16) std::array<int16_t, HIDDEN_SIZE> ft_bias_{};
    alignas(16) std::array<int16_t, OUTPUT_BUCKETS * HIDDEN_SIZE * 2> out_weights_{};
    std::array<int16_t, OUTPUT_BUCKETS> out_bias_{};
    bool out_weights_fit_i16_prod_ = true;
    bool loaded_ = false;
    uint32_t crc32_ = 0;
    std::string label_;
};

// Global active network binding (optional; HCE fallback when null/unloaded).
void set_active_network(const Network* net);
const Network* active_network();
void set_use_nnue(bool enabled);
bool use_nnue();

} // namespace archon::nnue
