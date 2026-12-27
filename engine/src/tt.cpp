#include "tt.hpp"

#include <algorithm>
#include <limits>

namespace archon {

TranspositionTable::TranspositionTable() {
    resize(32);
}

void TranspositionTable::resize(size_t mb) {
    mb = std::clamp<size_t>(mb, 1, 1024);
    const size_t bytes = mb * 1024ULL * 1024ULL;
    const size_t num_clusters = std::max<size_t>(1, bytes / sizeof(TTCluster));
    clusters_ = std::vector<TTCluster>(num_clusters);
    size_mb_ = mb;
    generation_.store(0, std::memory_order_relaxed);
    clear();
}

void TranspositionTable::clear() {
    for (auto& cluster : clusters_) {
        for (auto& e : cluster.entries) {
            e.key_xor_data.store(0, std::memory_order_relaxed);
            e.data.store(0, std::memory_order_relaxed);
        }
    }
    generation_.store(0, std::memory_order_relaxed);
}

void TranspositionTable::new_search() {
    const uint8_t next = static_cast<uint8_t>((generation_.load(std::memory_order_relaxed) + 1) & 0x1FU);
    generation_.store(next, std::memory_order_relaxed);
}

uint64_t TranspositionTable::pack(Move move, Score score, Score eval, int depth,
                                  TTBound bound, bool pv, uint8_t gen) {
    const uint16_t m_bits = move.raw();
    const uint16_t s_bits = static_cast<uint16_t>(static_cast<int16_t>(
        std::clamp(score, -32001, 32000)));
    const uint16_t e_bits = static_cast<uint16_t>(static_cast<int16_t>(
        std::clamp(eval, -32001, 32000)));
    const uint8_t d_bits = static_cast<uint8_t>(std::clamp(depth, 0, 255));
    const uint8_t gb_bits = static_cast<uint8_t>(
        (static_cast<uint8_t>(bound) & 0x03U) |
        (pv ? 0x04U : 0x00U) |
        ((gen & 0x1FU) << 3));

    return static_cast<uint64_t>(m_bits) |
           (static_cast<uint64_t>(s_bits) << 16) |
           (static_cast<uint64_t>(e_bits) << 32) |
           (static_cast<uint64_t>(d_bits) << 48) |
           (static_cast<uint64_t>(gb_bits) << 56);
}

TTData TranspositionTable::unpack(uint64_t raw) {
    TTData out;
    out.move = Move(static_cast<uint16_t>(raw & 0xFFFFU));
    out.score = static_cast<Score>(static_cast<int16_t>((raw >> 16) & 0xFFFFU));
    out.eval = static_cast<Score>(static_cast<int16_t>((raw >> 32) & 0xFFFFU));
    out.depth = static_cast<int>((raw >> 48) & 0xFFU);
    const uint8_t gb = static_cast<uint8_t>((raw >> 56) & 0xFFU);
    out.bound = static_cast<TTBound>(gb & 0x03U);
    out.pv = (gb & 0x04U) != 0;
    out.hit = (out.bound != TT_BOUND_NONE || !out.move.is_none() || out.eval != SCORE_NONE);
    return out;
}

TTData TranspositionTable::probe(Key key) const {
    const TTCluster& cluster = clusters_[cluster_index(key)];
    for (int i = 0; i < 4; ++i) {
        const uint64_t d = cluster.entries[i].data.load(std::memory_order_relaxed);
        const uint64_t kx = cluster.entries[i].key_xor_data.load(std::memory_order_relaxed);
        if (d != 0 && (kx ^ d) == key) {
            return unpack(d);
        }
    }
    return TTData{};
}

void TranspositionTable::store(Key key, Move move, Score score, Score eval,
                               int depth, TTBound bound, bool pv) {
    TTCluster& cluster = clusters_[cluster_index(key)];
    const uint8_t cur_gen = generation_.load(std::memory_order_relaxed);

    int replace_idx = 0;
    int lowest_score = std::numeric_limits<int>::max();

    for (int i = 0; i < 4; ++i) {
        const uint64_t d = cluster.entries[i].data.load(std::memory_order_relaxed);
        const uint64_t kx = cluster.entries[i].key_xor_data.load(std::memory_order_relaxed);

        if (d == 0) {
            replace_idx = i;
            break;
        }
        if ((kx ^ d) == key) {
            const int old_depth = entry_depth(d);
            const Move old_move = Move(static_cast<uint16_t>(d & 0xFFFFU));
            if (move.is_none()) move = old_move;
            if (bound == TT_BOUND_EXACT || depth + 4 > old_depth ||
                entry_gen(d) != cur_gen) {
                const uint64_t packed = pack(move, score, eval, depth, bound, pv, cur_gen);
                cluster.entries[i].data.store(packed, std::memory_order_relaxed);
                cluster.entries[i].key_xor_data.store(key ^ packed, std::memory_order_relaxed);
            }
            return;
        }

        const int age_diff = static_cast<int>((cur_gen - entry_gen(d)) & 0x1FU);
        const int priority = entry_depth(d) - 8 * age_diff + (entry_bound(d) == TT_BOUND_EXACT ? 2 : 0);
        if (priority < lowest_score) {
            lowest_score = priority;
            replace_idx = i;
        }
    }

    const uint64_t packed = pack(move, score, eval, depth, bound, pv, cur_gen);
    cluster.entries[replace_idx].data.store(packed, std::memory_order_relaxed);
    cluster.entries[replace_idx].key_xor_data.store(key ^ packed, std::memory_order_relaxed);
}

int TranspositionTable::hashfull() const {
    const size_t sample = std::min<size_t>(250, clusters_.size());
    const uint8_t cur_gen = generation_.load(std::memory_order_relaxed);
    int used = 0;
    for (size_t i = 0; i < sample; ++i) {
        for (int j = 0; j < 4; ++j) {
            const uint64_t d = clusters_[i].entries[j].data.load(std::memory_order_relaxed);
            if (d != 0 && entry_gen(d) == cur_gen) ++used;
        }
    }
    return sample > 0 ? static_cast<int>((used * 1000) / (sample * 4)) : 0;
}

} // namespace archon
