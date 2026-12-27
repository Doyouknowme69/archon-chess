#pragma once

#include "eval.hpp"
#include "types.hpp"

#include <atomic>
#include <cstddef>
#include <cstdint>
#include <vector>

namespace archon {

enum TTBound : uint8_t {
    TT_BOUND_NONE  = 0,
    TT_BOUND_UPPER = 1,
    TT_BOUND_LOWER = 2,
    TT_BOUND_EXACT = 3
};

struct TTData {
    Move move = MOVE_NONE;
    Score score = SCORE_NONE;
    Score eval = SCORE_NONE;
    int depth = 0;
    TTBound bound = TT_BOUND_NONE;
    bool pv = false;
    bool hit = false;
};

// Lockless XOR-keyed entry (16 bytes). Four entries = 64-byte exact cache line.
struct TTEntry {
    std::atomic<uint64_t> key_xor_data{0};
    std::atomic<uint64_t> data{0};
};

struct alignas(64) TTCluster {
    TTEntry entries[4];
};
static_assert(sizeof(TTCluster) == 64, "TTCluster must be exactly one 64-byte cache line");

class TranspositionTable {
public:
    TranspositionTable();

    // Resizes table to `mb` megabytes (clamped to [1, 1024], mobile default 32 MB).
    void resize(size_t mb);
    void clear();
    void new_search();

    TTData probe(Key key) const;
    void store(Key key, Move move, Score score, Score eval, int depth, TTBound bound, bool pv);
    int hashfull() const;
    size_t size_mb() const { return size_mb_; }

private:
    size_t cluster_index(Key key) const {
        // Fast Lemire multiply-shift range reduction (supports arbitrary non-power-of-2 MB).
        return static_cast<size_t>((static_cast<unsigned __int128>(key) * clusters_.size()) >> 64);
    }

    static uint64_t pack(Move move, Score score, Score eval, int depth, TTBound bound, bool pv, uint8_t gen);
    static TTData unpack(uint64_t raw);
    static uint8_t entry_gen(uint64_t raw) { return static_cast<uint8_t>((raw >> 59) & 0x1FU); }
    static int entry_depth(uint64_t raw) { return static_cast<int>((raw >> 48) & 0xFFU); }
    static TTBound entry_bound(uint64_t raw) { return static_cast<TTBound>((raw >> 56) & 0x03U); }

    std::vector<TTCluster> clusters_;
    size_t size_mb_ = 0;
    std::atomic<uint8_t> generation_{0};
};

} // namespace archon
