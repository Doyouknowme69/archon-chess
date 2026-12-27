#pragma once

#include "eval.hpp"
#include "experience.hpp"
#include "nnue.hpp"
#include "position.hpp"
#include "tt.hpp"
#include "types.hpp"

#include <atomic>
#include <chrono>
#include <cstdint>
#include <functional>
#include <string>
#include <vector>

namespace archon {

struct SearchOptions {
    size_t hash_mb = 32;          // Safe 6GB RAM Android default (range 16..256)
    int threads = 2;              // Safe mid-range mobile default (range 1..8)
    int multi_pv = 1;             // 1..5
    bool show_wdl = false;
    bool limit_strength = false;
    int uci_elo = 1500;           // 400..2800+
    int move_overhead_ms = 50;
    bool use_exp = true;
    int syzygy_probe_depth = 1;
};

struct SearchLimits {
    int depth = 0;                // 0 = unlimited (up to MAX_PLY - 4)
    int64_t movetime_ms = 0;
    uint64_t nodes = 0;
    int64_t wtime = 0;
    int64_t btime = 0;
    int64_t winc = 0;
    int64_t binc = 0;
    int movestogo = 0;
    bool infinite = false;
    int mate = 0;
    std::vector<Move> search_moves;
};

struct PvLine {
    int multipv = 1;
    int depth = 0;
    int seldepth = 0;
    Score score = 0;
    uint64_t nodes = 0;
    int64_t time_ms = 0;
    uint64_t nps = 0;
    int hashfull = 0;
    eval::Wdl wdl{};
    std::vector<Move> pv;
    bool lowerbound = false;
    bool upperbound = false;
};

struct SearchResult {
    Move best_move = MOVE_NONE;
    Move ponder_move = MOVE_NONE;
    Score score = 0;
    int depth = 0;
    int seldepth = 0;
    uint64_t nodes = 0;
    int64_t time_ms = 0;
    uint64_t nps = 0;
    std::vector<PvLine> lines;
};

using InfoCallback = std::function<void(const PvLine&)>;

class SearchEngine {
public:
    SearchEngine();

    void set_options(const SearchOptions& opts);
    SearchOptions options() const { return options_; }
    void set_hash_mb(size_t mb);
    void clear_tt();
    void bind_experience(ExperienceBook* exp) { exp_ = exp; }
    ExperienceBook* experience() const { return exp_; }

    // Synchronously searches `start_fen` after applying `history_uci` (preserves repetition).
    SearchResult search(const std::string& start_fen,
                        const std::vector<std::string>& history_uci,
                        const SearchLimits& limits,
                        InfoCallback on_info = nullptr);

    // Requests an immediate stop across all Lazy SMP threads (< 50 ms).
    void stop();
    bool is_stopped() const { return stop_flag_.load(std::memory_order_relaxed); }

    // Scans a game's moves for eval cliffs by `side_to_learn` and stores deeper corrections
    // in the bound ExperienceBook. Returns number of corrections saved.
    int learn_from_game(const std::string& start_fen,
                        const std::vector<std::string>& moves_uci,
                        Color side_to_learn,
                        int drop_threshold_cp = 120,
                        int research_depth = 8);

    // Utility: applies start_fen + history moves into pos/state_stack safely.
    static bool setup_position(Position& pos,
                               std::vector<StateInfo>& states,
                               const std::string& start_fen,
                               const std::vector<std::string>& history_uci);

private:
    struct Worker;

    void search_worker(Worker& w,
                       int thread_id,
                       const SearchLimits& limits,
                       int max_depth,
                       int multi_pv,
                       bool is_main,
                       const InfoCallback& on_info);

    Score negamax(Worker& w,
                  int depth,
                  int ply,
                  Score alpha,
                  Score beta,
                  bool cut_node,
                  Move excluded_move);

    Score qsearch(Worker& w, int ply, Score alpha, Score beta);
    void check_time_and_limits(Worker& w);
    int compute_time_budget_ms(Color stm, const SearchLimits& limits, int64_t& hard_ms) const;
    Move pick_elo_move(const std::vector<PvLine>& lines, int elo, uint64_t seed) const;

    TranspositionTable tt_;
    SearchOptions options_;
    ExperienceBook* exp_ = nullptr;

    std::atomic<bool> stop_flag_{false};
    std::atomic<uint64_t> global_nodes_{0};
    std::chrono::steady_clock::time_point start_time_{};
    int64_t soft_limit_ms_ = 0;
    int64_t hard_limit_ms_ = 0;
    uint64_t node_limit_ = 0;
    bool has_hard_time_ = false;
    bool has_node_limit_ = false;

    // Precomputed LMR table [depth][move_count]
    int lmr_table_[64][64]{};
};

} // namespace archon
