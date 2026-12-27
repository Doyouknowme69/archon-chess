#include "search.hpp"

#include "movegen.hpp"
#include "notation.hpp"
#include "syzygy.hpp"

#include <algorithm>
#include <array>
#include <cmath>
#include <cstring>
#include <limits>
#include <memory>
#include <random>
#include <thread>

namespace archon {

namespace {

constexpr int16_t kHistMax = 16384;

void update_gravity(int16_t& entry, int bonus) {
    const int clamped = std::clamp(bonus, -400, 400);
    entry = static_cast<int16_t>(
        entry + clamped - (static_cast<int>(entry) * std::abs(clamped)) / kHistMax);
}

int mvv_lva_score(const Position& pos, Move m) {
    PieceType victim = PAWN;
    if (!m.is_ep()) {
        const Piece vp = pos.piece_on(m.to());
        victim = (vp == NO_PIECE) ? PAWN : piece_type(vp);
    }
    const Piece attacker = pos.piece_on(m.from());
    const PieceType att_pt = (attacker == NO_PIECE) ? PAWN : piece_type(attacker);
    return piece_value_see(victim) * 16 - piece_value_see(att_pt);
}

constexpr int kLmpLimits[2][5] = {
    {0, 4, 7, 12, 18}, // not improving
    {0, 6, 10, 17, 25} // improving
};

constexpr int kMaxStateStack = MAX_GAME_PLY + MAX_PLY + 64;

uint64_t elo_to_node_budget(int elo) {
    const double e = std::clamp(static_cast<double>(elo), 400.0, 2800.0);
    // Exponential curve: 400->200, 800->650, 1200->2100, 1600->7000, 2000->24000, 2400->80000, 2800->260000.
    return static_cast<uint64_t>(200.0 * std::pow(10.0, (e - 400.0) / 770.0));
}

double elo_to_temperature_cp(int elo) {
    const double e = std::clamp(static_cast<double>(elo), 400.0, 2800.0);
    return std::clamp(420.0 * std::exp(-(e - 400.0) / 720.0), 10.0, 420.0);
}

} // namespace

struct SearchEngine::Worker {
    Position pos;
    std::vector<StateInfo> states;
    std::vector<nnue::Accumulator> acc_stack;
    int state_top = 0;
    int acc_top = 0;
    const nnue::Network* net = nullptr;

    Move pv_table[MAX_PLY + 2][MAX_PLY + 2]{};
    int pv_length[MAX_PLY + 2]{};
    Score static_evals[MAX_PLY + 2]{};
    Move move_stack[MAX_PLY + 2]{};
    Piece piece_stack[MAX_PLY + 2]{};

    Move killers[MAX_PLY + 2][2]{};
    Move countermoves[COLOR_NB][SQUARE_NB][SQUARE_NB]{};
    int16_t history[COLOR_NB][SQUARE_NB][SQUARE_NB]{};
    int16_t capture_history[PIECE_NB][SQUARE_NB][PIECE_TYPE_NB]{};
    // 1-ply continuation history: [prev_piece][prev_to][curr_piece][curr_to] (heap inside Worker).
    int16_t cont_history[PIECE_NB][SQUARE_NB][PIECE_NB][SQUARE_NB]{};

    uint64_t nodes = 0;
    int seldepth = 0;
    int root_depth = 1;
    int double_exts = 0;
    std::vector<Move> excluded_root_moves;
    std::vector<Move> search_moves_filter;
    std::vector<PvLine> completed_lines;
    std::vector<PvLine> current_lines;
    int completed_depth = 0;
    bool aborted = false;
    bool has_exp_correction = false;
    ExpEntry exp_entry{};

    Worker() {
        states.resize(kMaxStateStack);
        acc_stack.resize(MAX_PLY + 16);
    }

    inline Score eval_current() const {
        return eval::evaluate(pos, net ? &acc_stack[acc_top] : nullptr);
    }

    inline void do_move(Move m, StateInfo& next_st) {
        pos.make_move(m, &next_st);
        if (net) {
            net->update_accumulator(acc_stack[acc_top], next_st.dirty, acc_stack[acc_top + 1]);
            ++acc_top;
        }
    }

    inline void undo_move(Move m) {
        if (net) --acc_top;
        pos.unmake_move(m);
    }

    void clear_heuristics() {
        std::memset(killers, 0, sizeof(killers));
        std::memset(countermoves, 0, sizeof(countermoves));
        std::memset(history, 0, sizeof(history));
        std::memset(capture_history, 0, sizeof(capture_history));
        std::memset(cont_history, 0, sizeof(cont_history));
    }

    void clear_ply_state() {
        std::memset(pv_length, 0, sizeof(pv_length));
        std::memset(move_stack, 0, sizeof(move_stack));
        for (auto& p : piece_stack) p = NO_PIECE;
        for (auto& e : static_evals) e = SCORE_NONE;
        double_exts = 0;
    }

    bool is_excluded_root(Move m) const {
        for (const Move ex : excluded_root_moves) {
            if (ex == m) return true;
        }
        return false;
    }

    bool allowed_root_move(Move m) const {
        if (search_moves_filter.empty()) return true;
        for (const Move sm : search_moves_filter) {
            if (sm == m) return true;
        }
        return false;
    }

    int score_quiet(Color us, Move m, int ply) const {
        int s = history[us][m.from()][m.to()];
        const Piece p = pos.piece_on(m.from());
        if (p != NO_PIECE) {
            if (ply >= 1 && !move_stack[ply - 1].is_none() && piece_stack[ply - 1] != NO_PIECE) {
                s += cont_history[piece_stack[ply - 1]][move_stack[ply - 1].to()][p][m.to()];
            }
            if (ply >= 2 && !move_stack[ply - 2].is_none() && piece_stack[ply - 2] != NO_PIECE) {
                s += cont_history[piece_stack[ply - 2]][move_stack[ply - 2].to()][p][m.to()] / 2;
            }
        }
        return s;
    }

    void update_quiet_histories(Color us, Move best, const Move* quiets_tried, int num_quiets,
                                int depth, int ply) {
        const int bonus = std::min(350, depth * depth * 10);
        const Piece best_p = pos.piece_on(best.from());
        update_gravity(history[us][best.from()][best.to()], bonus);
        if (best_p != NO_PIECE) {
            if (ply >= 1 && !move_stack[ply - 1].is_none() && piece_stack[ply - 1] != NO_PIECE) {
                update_gravity(cont_history[piece_stack[ply - 1]][move_stack[ply - 1].to()][best_p][best.to()], bonus);
                countermoves[us][move_stack[ply - 1].from()][move_stack[ply - 1].to()] = best;
            }
            if (ply >= 2 && !move_stack[ply - 2].is_none() && piece_stack[ply - 2] != NO_PIECE) {
                update_gravity(cont_history[piece_stack[ply - 2]][move_stack[ply - 2].to()][best_p][best.to()], bonus);
            }
        }

        if (killers[ply][0] != best) {
            killers[ply][1] = killers[ply][0];
            killers[ply][0] = best;
        }

        for (int i = 0; i < num_quiets; ++i) {
            const Move q = quiets_tried[i];
            if (q == best) continue;
            update_gravity(history[us][q.from()][q.to()], -bonus);
            const Piece qp = pos.piece_on(q.from());
            if (qp != NO_PIECE) {
                if (ply >= 1 && !move_stack[ply - 1].is_none() && piece_stack[ply - 1] != NO_PIECE) {
                    update_gravity(cont_history[piece_stack[ply - 1]][move_stack[ply - 1].to()][qp][q.to()], -bonus);
                }
                if (ply >= 2 && !move_stack[ply - 2].is_none() && piece_stack[ply - 2] != NO_PIECE) {
                    update_gravity(cont_history[piece_stack[ply - 2]][move_stack[ply - 2].to()][qp][q.to()], -bonus);
                }
            }
        }
    }

    int score_move(Move m, Move tt_move, int ply, bool in_qsearch = false) const {
        if (m == tt_move) return 2000000;
        const Color us = pos.side_to_move();

        if (m.is_capture() || m.is_promotion()) {
            const Piece att = pos.piece_on(m.from());
            PieceType victim_pt = PAWN;
            if (!m.is_ep()) {
                const Piece vp = pos.piece_on(m.to());
                victim_pt = (vp == NO_PIECE) ? PAWN : piece_type(vp);
            }
            const int mvv = mvv_lva_score(pos, m);
            const int cap_h = (att != NO_PIECE) ? capture_history[att][m.to()][victim_pt] : 0;
            const int promo_boost = (m.is_promotion() && m.promo_type() == QUEEN) ? 500000 : 0;
            if (in_qsearch || eval::see_ge(pos, m, 0)) {
                return 1000000 + promo_boost + mvv + cap_h;
            }
            return -1000000 + mvv + cap_h;
        }

        if (ply == 0 && has_exp_correction && exp_entry.move() == m) {
            return 1800000;
        }
        if (m == killers[ply][0]) return 900000;
        if (m == killers[ply][1]) return 850000;
        if (ply >= 1 && !move_stack[ply - 1].is_none() &&
            m == countermoves[us][move_stack[ply - 1].from()][move_stack[ply - 1].to()]) {
            return 800000;
        }
        return score_quiet(us, m, ply);
    }
};

SearchEngine::SearchEngine() {
    tt_.resize(options_.hash_mb);
    for (int d = 1; d < 64; ++d) {
        for (int m = 1; m < 64; ++m) {
            lmr_table_[d][m] = static_cast<int>(0.77 + (std::log(d) * std::log(m)) / 2.36);
        }
    }
}

void SearchEngine::set_options(const SearchOptions& opts) {
    const size_t new_hash = std::clamp<size_t>(opts.hash_mb, 16, 256);
    if (new_hash != tt_.size_mb()) {
        tt_.resize(new_hash);
    }
    options_ = opts;
    options_.hash_mb = new_hash;
    options_.threads = std::clamp(opts.threads, 1, 8);
    options_.multi_pv = std::clamp(opts.multi_pv, 1, 5);
    options_.uci_elo = std::clamp(opts.uci_elo, 400, 2800);
    options_.move_overhead_ms = std::clamp(opts.move_overhead_ms, 0, 5000);
}

void SearchEngine::set_hash_mb(size_t mb) {
    options_.hash_mb = std::clamp<size_t>(mb, 16, 256);
    tt_.resize(options_.hash_mb);
}

void SearchEngine::clear_tt() {
    tt_.clear();
}

void SearchEngine::stop() {
    stop_flag_.store(true, std::memory_order_relaxed);
}

bool SearchEngine::setup_position(Position& pos,
                                  std::vector<StateInfo>& states,
                                  const std::string& start_fen,
                                  const std::vector<std::string>& history_uci) {
    if (states.size() < history_uci.size() + MAX_PLY + 8) {
        states.resize(history_uci.size() + MAX_PLY + 64);
    }
    if (!pos.set_fen(start_fen, &states[0])) return false;
    int top = 1;
    for (const auto& uci : history_uci) {
        const Move m = uci_to_move(pos, uci);
        if (m.is_none()) return false;
        pos.make_move(m, &states[top++]);
    }
    return true;
}

int SearchEngine::compute_time_budget_ms(Color stm, const SearchLimits& limits, int64_t& hard_ms) const {
    if (limits.movetime_ms > 0) {
        const int64_t budget = std::max<int64_t>(5, limits.movetime_ms - options_.move_overhead_ms);
        hard_ms = budget;
        return static_cast<int>(budget);
    }
    const int64_t time_left = (stm == WHITE) ? limits.wtime : limits.btime;
    const int64_t inc = (stm == WHITE) ? limits.winc : limits.binc;
    if (time_left <= 0) {
        hard_ms = 0;
        return 0;
    }
    const int64_t usable = std::max<int64_t>(10, time_left - options_.move_overhead_ms);
    const int moves_to_go = (limits.movestogo > 0) ? std::min(limits.movestogo, 40) : 28;
    const int64_t soft = std::clamp<int64_t>(
        usable / moves_to_go + (inc * 3) / 4,
        10,
        usable / 3);
    hard_ms = std::clamp<int64_t>(soft * 3, soft, std::max<int64_t>(10, usable / 2));
    return static_cast<int>(soft);
}

void SearchEngine::check_time_and_limits(Worker& w) {
    if (stop_flag_.load(std::memory_order_relaxed)) {
        w.aborted = true;
        return;
    }
    if (has_node_limit_) {
        const uint64_t total = global_nodes_.load(std::memory_order_relaxed);
        if (total >= node_limit_) {
            stop_flag_.store(true, std::memory_order_relaxed);
            w.aborted = true;
            return;
        }
    }
    if (has_hard_time_) {
        const auto elapsed = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - start_time_).count();
        if (elapsed >= hard_limit_ms_) {
            stop_flag_.store(true, std::memory_order_relaxed);
            w.aborted = true;
        }
    }
}

Score SearchEngine::qsearch(Worker& w, int ply, Score alpha, Score beta) {
    w.pv_length[ply] = ply;

    if ((w.nodes & 1023ULL) == 0) {
        check_time_and_limits(w);
        if (w.aborted) return SCORE_DRAW;
    }
    ++w.nodes;
    global_nodes_.fetch_add(1, std::memory_order_relaxed);

    if (ply > w.seldepth) w.seldepth = ply;
    if (ply >= MAX_PLY - 1) return w.eval_current();

    if (w.pos.is_repetition(ply) || w.pos.is_fifty_move() || w.pos.is_insufficient_material()) {
        return SCORE_DRAW;
    }

    const bool in_check = w.pos.in_check();
    const TTData tt = tt_.probe(w.pos.key());
    const Move tt_move = tt.hit ? tt.move : MOVE_NONE;
    if (tt.hit) {
        const Score tt_score = score_from_tt(tt.score, ply);
        if (tt.bound == TT_BOUND_EXACT ||
            (tt.bound == TT_BOUND_LOWER && tt_score >= beta) ||
            (tt.bound == TT_BOUND_UPPER && tt_score <= alpha)) {
            return tt_score;
        }
    }

    Score stand_pat = SCORE_NONE;
    if (!in_check) {
        stand_pat = (tt.hit && tt.eval != SCORE_NONE) ? tt.eval : w.eval_current();
        if (stand_pat >= beta) return stand_pat;
        if (stand_pat > alpha) alpha = stand_pat;
    }

    MoveList moves;
    generate_moves(w.pos, in_check ? GEN_EVASIONS : GEN_CAPTURES, moves);
    int scores[MAX_MOVES]{};
    for (int i = 0; i < moves.size(); ++i) {
        scores[i] = w.score_move(moves[i], tt_move, ply, true);
    }

    const Score orig_alpha = alpha;
    Move best_move = MOVE_NONE;
    Score best_score = in_check ? mated_in(ply) : stand_pat;
    int legal_count = 0;

    for (int i = 0; i < moves.size(); ++i) {
        // Selection sort next best move.
        int best_idx = i;
        for (int j = i + 1; j < moves.size(); ++j) {
            if (scores[j] > scores[best_idx]) best_idx = j;
        }
        std::swap(moves.moves[i], moves.moves[best_idx]);
        std::swap(scores[i], scores[best_idx]);

        const Move m = moves[i];
        if (!w.pos.is_legal(m)) continue;

        if (!in_check) {
            // Delta pruning.
            int gain = 0;
            if (m.is_ep()) gain = piece_value_see(PAWN);
            else if (m.is_capture()) {
                const Piece vp = w.pos.piece_on(m.to());
                if (vp != NO_PIECE) gain = piece_value_see(piece_type(vp));
            }
            if (m.is_promotion()) gain += piece_value_see(m.promo_type()) - piece_value_see(PAWN);
            if (!m.is_promotion() && stand_pat + gain + 200 < alpha) {
                continue;
            }
            // SEE pruning for losing captures in QSearch.
            if (!m.is_promotion() && !eval::see_ge(w.pos, m, 0)) {
                continue;
            }
        }

        ++legal_count;
        w.move_stack[ply] = m;
        w.piece_stack[ply] = w.pos.piece_on(m.from());
        StateInfo& next_st = w.states[w.state_top++];
        w.do_move(m, next_st);
        const Score score = -qsearch(w, ply + 1, -beta, -alpha);
        w.undo_move(m);
        --w.state_top;

        if (w.aborted) return SCORE_DRAW;

        if (score > best_score) {
            best_score = score;
            best_move = m;
            if (score > alpha) {
                alpha = score;
                w.pv_table[ply][ply] = m;
                for (int k = ply + 1; k < w.pv_length[ply + 1]; ++k) {
                    w.pv_table[ply][k] = w.pv_table[ply + 1][k];
                }
                w.pv_length[ply] = w.pv_length[ply + 1];
                if (alpha >= beta) break;
            }
        }
    }

    if (in_check && legal_count == 0) {
        return mated_in(ply);
    }

    const TTBound bound = (best_score >= beta) ? TT_BOUND_LOWER
                        : (best_score > orig_alpha) ? TT_BOUND_EXACT
                                                    : TT_BOUND_UPPER;
    tt_.store(w.pos.key(), best_move, score_to_tt(best_score, ply),
              in_check ? SCORE_NONE : stand_pat, 0, bound, false);
    return best_score;
}

Score SearchEngine::negamax(Worker& w,
                            int depth,
                            int ply,
                            Score alpha,
                            Score beta,
                            bool cut_node,
                            Move excluded_move) {
    w.pv_length[ply] = ply;
    const bool is_root = (ply == 0);
    const bool is_pv = (beta - alpha > 1);

    if ((w.nodes & 1023ULL) == 0) {
        check_time_and_limits(w);
        if (w.aborted) return SCORE_DRAW;
    }

    if (ply > w.seldepth) w.seldepth = ply;
    if (ply >= MAX_PLY - 2) return w.eval_current();

    const bool in_check = w.pos.in_check();
    // Check extension (capped to prevent runaway recursion).
    if (in_check && ply < 2 * w.root_depth) {
        ++depth;
    }

    if (depth <= 0) {
        return qsearch(w, ply, alpha, beta);
    }

    ++w.nodes;
    global_nodes_.fetch_add(1, std::memory_order_relaxed);

    if (!is_root) {
        if (w.pos.is_repetition(ply) || w.pos.is_fifty_move() || w.pos.is_insufficient_material()) {
            return SCORE_DRAW;
        }
        // Mate distance pruning.
        alpha = std::max(alpha, mated_in(ply));
        beta = std::min(beta, mate_in(ply + 1));
        if (alpha >= beta) return alpha;
    }

    const Key key = w.pos.key();
    const TTData tt = excluded_move.is_none() ? tt_.probe(key) : TTData{};
    const Move tt_move = tt.hit ? tt.move : MOVE_NONE;
    const Score tt_score = tt.hit ? score_from_tt(tt.score, ply) : SCORE_NONE;

    if (!is_pv && !is_root && tt.hit && tt.depth >= depth && excluded_move.is_none()) {
        if (tt.bound == TT_BOUND_EXACT ||
            (tt.bound == TT_BOUND_LOWER && tt_score >= beta) ||
            (tt.bound == TT_BOUND_UPPER && tt_score <= alpha)) {
            return tt_score;
        }
    }

    // Syzygy WDL tablebase probing (thread-safe via Fathom mutex; skips cleanly when unset).
    if (!is_root && excluded_move.is_none() && depth >= options_.syzygy_probe_depth) {
        syzygy::WdlResult tb_wdl = syzygy::WdlResult::Failed;
        if (syzygy::probe_wdl(w.pos, tb_wdl)) {
            Score tb_score = SCORE_DRAW;
            TTBound tb_bound = TT_BOUND_EXACT;
            if (tb_wdl == syzygy::WdlResult::Loss) {
                tb_score = -SCORE_TB_WIN + ply;
                tb_bound = TT_BOUND_UPPER;
            } else if (tb_wdl == syzygy::WdlResult::Win) {
                tb_score = SCORE_TB_WIN - ply;
                tb_bound = TT_BOUND_LOWER;
            } else {
                tb_score = SCORE_DRAW;
                tb_bound = TT_BOUND_EXACT;
            }
            if (tb_bound == TT_BOUND_EXACT ||
                (tb_bound == TT_BOUND_LOWER && tb_score >= beta) ||
                (tb_bound == TT_BOUND_UPPER && tb_score <= alpha)) {
                tt_.store(key, MOVE_NONE, score_to_tt(tb_score, ply), SCORE_NONE,
                          std::min(depth + 6, MAX_PLY - 1), tb_bound, is_pv);
                return tb_score;
            }
        }
    }

    // Static evaluation & improving flag.
    Score static_eval = SCORE_NONE;
    bool improving = false;
    if (!in_check) {
        static_eval = (tt.hit && tt.eval != SCORE_NONE) ? tt.eval : w.eval_current();
        w.static_evals[ply] = static_eval;
        if (ply >= 2 && w.static_evals[ply - 2] != SCORE_NONE) {
            improving = (static_eval > w.static_evals[ply - 2]);
        }
    } else {
        w.static_evals[ply] = SCORE_NONE;
    }

    // Pruning techniques (non-PV, not in check, no excluded move).
    if (!is_pv && !in_check && excluded_move.is_none() && !is_mate_score(beta)) {
        // Reverse Futility Pruning (Static Null Move).
        if (depth <= 7 && static_eval - 75 * depth + (improving ? 20 : 0) >= beta) {
            return static_eval;
        }

        // Razoring.
        if (depth <= 2 && static_eval + 250 * depth <= alpha) {
            const Score q = qsearch(w, ply, alpha, beta);
            if (q <= alpha) return q;
        }

        // Null Move Pruning (with non-pawn zugzwang guard + verification at high depth).
        if (depth >= 3 &&
            static_eval >= beta &&
            w.pos.state()->plies_from_null > 0 &&
            eval::has_non_pawn_material(w.pos, w.pos.side_to_move())) {
            const int r = 3 + depth / 6 + std::min(3, (static_eval - beta) / 200);
            w.move_stack[ply] = MOVE_NONE;
            w.piece_stack[ply] = NO_PIECE;
            StateInfo& null_st = w.states[w.state_top++];
            w.pos.make_null_move(&null_st);
            Score null_score = -negamax(w, depth - 1 - r, ply + 1, -beta, -beta + 1, !cut_node, MOVE_NONE);
            w.pos.unmake_null_move();
            --w.state_top;
            if (w.aborted) return SCORE_DRAW;

            if (null_score >= beta) {
                if (null_score >= SCORE_TB_WIN_IN_MAX) null_score = beta;
                if (depth < 12) {
                    return null_score;
                }
                // High-depth verification search against zugzwang.
                const Score ver = negamax(w, depth - r, ply, beta - 1, beta, false, MOVE_NONE);
                if (ver >= beta) return null_score;
            }
        }
    }

    // Internal Iterative Reduction (IIR) when no hash move is available.
    if (depth >= 4 && tt_move.is_none() && excluded_move.is_none() && !in_check) {
        --depth;
    }

    MoveList moves;
    generate_moves(w.pos, in_check ? GEN_EVASIONS : GEN_ALL, moves);
    int scores[MAX_MOVES]{};
    for (int i = 0; i < moves.size(); ++i) {
        scores[i] = w.score_move(moves[i], tt_move, ply, false);
    }

    Move quiets_tried[MAX_MOVES]{};
    int num_quiets = 0;
    const Color us = w.pos.side_to_move();
    const Score orig_alpha = alpha;
    Score best_score = -SCORE_INFINITE;
    Move best_move = MOVE_NONE;
    int legal_moves = 0;

    for (int i = 0; i < moves.size(); ++i) {
        int best_idx = i;
        for (int j = i + 1; j < moves.size(); ++j) {
            if (scores[j] > scores[best_idx]) best_idx = j;
        }
        std::swap(moves.moves[i], moves.moves[best_idx]);
        std::swap(scores[i], scores[best_idx]);

        const Move m = moves[i];
        if (m == excluded_move) continue;
        if (is_root && (w.is_excluded_root(m) || !w.allowed_root_move(m))) continue;
        if (!w.pos.is_legal(m)) continue;

        const bool is_capture = m.is_capture();
        const bool is_promo = m.is_promotion();
        const bool is_quiet = !is_capture && !is_promo;
        const bool gives_check = w.pos.gives_check(m);
        ++legal_moves;

        // Move-loop pruning (non-root, non-PV, non-check, non-mate).
        if (!is_root && !is_pv && !in_check && !gives_check &&
            legal_moves > 1 && best_score > SCORE_MATED_IN_MAX) {
            if (is_quiet) {
                // Late Move Pruning (LMP).
                if (depth <= 4 && legal_moves >= kLmpLimits[improving ? 1 : 0][depth]) {
                    continue;
                }
                // Futility Pruning.
                if (depth <= 5 && static_eval + 110 * depth <= alpha) {
                    continue;
                }
                // Quiet SEE Pruning at shallow depths.
                if (depth <= 4 && !eval::see_ge(w.pos, m, -20 * depth * depth)) {
                    continue;
                }
            } else if (!is_promo && depth <= 4 && !eval::see_ge(w.pos, m, -80 * depth)) {
                continue;
            }
        }

        // Singular Extensions.
        int extension = 0;
        if (!is_root &&
            depth >= 8 &&
            m == tt_move &&
            excluded_move.is_none() &&
            !is_mate_score(tt_score) &&
            (tt.bound & TT_BOUND_LOWER) &&
            tt.depth >= depth - 3) {
            const Score singular_beta = tt_score - 2 * depth;
            const int singular_depth = (depth - 1) / 2;
            const Score s_score = negamax(w, singular_depth, ply, singular_beta - 1, singular_beta,
                                          cut_node, m);
            if (w.aborted) return SCORE_DRAW;
            if (s_score < singular_beta) {
                extension = 1;
                if (!is_pv && s_score < singular_beta - 25 && w.double_exts < 6) {
                    extension = 2;
                    ++w.double_exts;
                }
            } else if (singular_beta >= beta) {
                return singular_beta; // Multi-cut
            } else if (tt_score >= beta) {
                extension = -1;
            }
        }

        const int new_depth = depth - 1 + extension;
        const Piece moved_piece = w.pos.piece_on(m.from());
        w.move_stack[ply] = m;
        w.piece_stack[ply] = moved_piece;

        StateInfo& next_st = w.states[w.state_top++];
        w.do_move(m, next_st);

        Score score = SCORE_DRAW;
        if (legal_moves == 1) {
            score = -negamax(w, new_depth, ply + 1, -beta, -alpha, false, MOVE_NONE);
        } else {
            // Logarithmic Late Move Reduction (LMR).
            int r = 0;
            if (depth >= 3 && legal_moves >= (is_pv ? 5 : 3) && is_quiet && !in_check && !gives_check) {
                const int d_idx = std::min(depth, 63);
                const int m_idx = std::min(legal_moves, 63);
                r = lmr_table_[d_idx][m_idx];
                if (is_pv) --r;
                if (!improving) ++r;
                if (cut_node) ++r;
                if (m == w.killers[ply][0] || m == w.killers[ply][1]) --r;
                const int hist_val = w.score_quiet(us, m, ply);
                r -= hist_val / 6000;
                r = std::clamp(r, 0, new_depth - 1);
            }

            // PVS zero-window probe (with optional LMR).
            score = -negamax(w, new_depth - r, ply + 1, -alpha - 1, -alpha, true, MOVE_NONE);
            if (score > alpha && r > 0) {
                score = -negamax(w, new_depth, ply + 1, -alpha - 1, -alpha, !cut_node, MOVE_NONE);
            }
            if (score > alpha && score < beta) {
                score = -negamax(w, new_depth, ply + 1, -beta, -alpha, false, MOVE_NONE);
            }
        }

        w.undo_move(m);
        --w.state_top;

        if (w.aborted) return SCORE_DRAW;

        if (score > best_score) {
            best_score = score;
            best_move = m;
            if (score > alpha) {
                alpha = score;
                w.pv_table[ply][ply] = m;
                for (int k = ply + 1; k < w.pv_length[ply + 1]; ++k) {
                    w.pv_table[ply][k] = w.pv_table[ply + 1][k];
                }
                w.pv_length[ply] = w.pv_length[ply + 1];

                if (alpha >= beta) {
                    if (is_quiet) {
                        w.update_quiet_histories(us, m, quiets_tried, num_quiets, depth, ply);
                    } else if (is_capture && moved_piece != NO_PIECE) {
                        const PieceType cap_vpt = m.is_ep()
                            ? PAWN
                            : (next_st.captured != NO_PIECE ? piece_type(next_st.captured) : PAWN);
                        update_gravity(w.capture_history[moved_piece][m.to()][cap_vpt],
                                       std::min(350, depth * depth * 10));
                    }
                    break;
                }
            }
        }

        if (is_quiet && num_quiets < MAX_MOVES) {
            quiets_tried[num_quiets++] = m;
        }
    }

    if (legal_moves == 0) {
        if (!excluded_move.is_none()) return alpha;
        return in_check ? mated_in(ply) : SCORE_DRAW;
    }

    if (excluded_move.is_none()) {
        const TTBound bound = (best_score >= beta) ? TT_BOUND_LOWER
                            : (best_score > orig_alpha) ? TT_BOUND_EXACT
                                                        : TT_BOUND_UPPER;
        tt_.store(key, best_move, score_to_tt(best_score, ply),
                  in_check ? SCORE_NONE : static_eval, depth, bound, is_pv);
    }

    return best_score;
}

void SearchEngine::search_worker(Worker& w,
                                 int thread_id,
                                 const SearchLimits& limits,
                                 int max_depth,
                                 int multi_pv,
                                 bool is_main,
                                 const InfoCallback& on_info) {
    MoveList root_legal;
    generate_legal(w.pos, root_legal);
    int allowed_count = 0;
    for (const Move m : root_legal) {
        if (w.allowed_root_move(m)) ++allowed_count;
    }
    const int effective_pv = std::max(1, std::min(multi_pv, allowed_count));
    if (allowed_count == 0) return;

    w.completed_lines.clear();
    w.completed_depth = 0;
    w.seldepth = 0;

    std::vector<Score> prev_scores(effective_pv, SCORE_NONE);

    for (int depth = 1; depth <= max_depth; ++depth) {
        // Stagger helper threads slightly for Lazy SMP diversity.
        if (!is_main && depth > 1 && ((depth + thread_id) % 2 == 0) && depth < max_depth) {
            continue;
        }
        w.root_depth = depth;
        w.excluded_root_moves.clear();
        w.current_lines.clear();
        w.double_exts = 0;

        bool iter_aborted = false;
        for (int pv_idx = 0; pv_idx < effective_pv; ++pv_idx) {
            Score alpha = -SCORE_INFINITE;
            Score beta = SCORE_INFINITE;
            Score delta = 18;

            if (depth >= 5 && prev_scores[pv_idx] != SCORE_NONE && !is_mate_score(prev_scores[pv_idx])) {
                alpha = std::max(-SCORE_INFINITE, prev_scores[pv_idx] - delta);
                beta  = std::min(SCORE_INFINITE,  prev_scores[pv_idx] + delta);
            }

            Score score = SCORE_DRAW;
            while (true) {
                score = negamax(w, depth, 0, alpha, beta, false, MOVE_NONE);
                if (w.aborted) {
                    iter_aborted = true;
                    break;
                }
                if (score <= alpha) {
                    beta = (alpha + beta) / 2;
                    alpha = std::max(-SCORE_INFINITE, score - delta);
                    delta += delta / 2 + 10;
                } else if (score >= beta) {
                    beta = std::min(SCORE_INFINITE, score + delta);
                    delta += delta / 2 + 10;
                } else {
                    break;
                }
                if (delta > 1200) {
                    alpha = -SCORE_INFINITE;
                    beta = SCORE_INFINITE;
                }
            }

            if (iter_aborted) break;

            prev_scores[pv_idx] = score;
            PvLine line;
            line.multipv = pv_idx + 1;
            line.depth = depth;
            line.seldepth = w.seldepth;
            line.score = score;
            line.nodes = global_nodes_.load(std::memory_order_relaxed);
            const auto elapsed_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
                std::chrono::steady_clock::now() - start_time_).count();
            line.time_ms = elapsed_ms;
            line.nps = elapsed_ms > 0 ? (line.nodes * 1000ULL) / static_cast<uint64_t>(elapsed_ms) : line.nodes;
            line.hashfull = tt_.hashfull();
            if (options_.show_wdl) {
                line.wdl = eval::score_to_wdl(score, w.pos.game_ply());
            }
            for (int k = 0; k < w.pv_length[0]; ++k) {
                if (!w.pv_table[0][k].is_none()) line.pv.push_back(w.pv_table[0][k]);
            }
            if (!line.pv.empty()) {
                w.excluded_root_moves.push_back(line.pv[0]);
            }
            w.current_lines.push_back(std::move(line));
        }

        if (iter_aborted) break;

        // Strictly sort MultiPV lines descending by score and renumber multipv 1..K.
        std::sort(w.current_lines.begin(), w.current_lines.end(),
                  [](const PvLine& a, const PvLine& b) { return a.score > b.score; });
        for (size_t i = 0; i < w.current_lines.size(); ++i) {
            w.current_lines[i].multipv = static_cast<int>(i + 1);
            prev_scores[i] = w.current_lines[i].score;
        }

        w.completed_lines = w.current_lines;
        w.completed_depth = depth;

        if (is_main && on_info) {
            for (const auto& l : w.completed_lines) {
                on_info(l);
            }
        }

        // Check mate limit early stop.
        if (limits.mate > 0 && !w.completed_lines.empty()) {
            const Score s = w.completed_lines[0].score;
            if (s >= mate_in(2 * limits.mate)) {
                stop_flag_.store(true, std::memory_order_relaxed);
                break;
            }
        }

        // Soft time check (main thread stops cleanly between depths).
        if (is_main && soft_limit_ms_ > 0 && !limits.infinite) {
            const auto elapsed_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
                std::chrono::steady_clock::now() - start_time_).count();
            if (elapsed_ms >= soft_limit_ms_) {
                stop_flag_.store(true, std::memory_order_relaxed);
                break;
            }
        }

        if (is_main && has_node_limit_ && global_nodes_.load(std::memory_order_relaxed) >= node_limit_) {
            stop_flag_.store(true, std::memory_order_relaxed);
            break;
        }
    }
}

Move SearchEngine::pick_elo_move(const std::vector<PvLine>& lines, int elo, uint64_t seed) const {
    if (lines.empty() || lines[0].pv.empty()) return MOVE_NONE;
    if (lines.size() == 1) return lines[0].pv[0];

    // Never miss mate-in-1 at intermediate/advanced Elo.
    if (elo >= 1600 && lines[0].score >= mate_in(1)) {
        return lines[0].pv[0];
    }

    const double temp = elo_to_temperature_cp(elo);
    const double best_s = static_cast<double>(std::clamp(lines[0].score, -1500, 1500));
    std::vector<double> weights;
    weights.reserve(lines.size());
    double sum = 0.0;
    for (const auto& l : lines) {
        if (l.pv.empty()) continue;
        const double s = static_cast<double>(std::clamp(l.score, -1500, 1500));
        const double w = std::exp(std::max(-20.0, (s - best_s) / temp));
        weights.push_back(w);
        sum += w;
    }
    if (sum <= 0.0) return lines[0].pv[0];

    std::mt19937_64 rng(seed);
    std::uniform_real_distribution<double> dist(0.0, sum);
    double r = dist(rng);
    for (size_t i = 0; i < weights.size(); ++i) {
        r -= weights[i];
        if (r <= 0.0) return lines[i].pv[0];
    }
    return lines[0].pv[0];
}

SearchResult SearchEngine::search(const std::string& start_fen,
                                  const std::vector<std::string>& history_uci,
                                  const SearchLimits& limits,
                                  InfoCallback on_info) {
    SearchResult result;
    std::vector<StateInfo> root_states;
    Position root_pos;
    if (!setup_position(root_pos, root_states, start_fen, history_uci)) {
        return result;
    }

    MoveList legal;
    generate_legal(root_pos, legal);
    if (legal.empty()) {
        result.score = root_pos.in_check() ? mated_in(0) : SCORE_DRAW;
        return result;
    }

    // Root Syzygy DTZ/WDL probe before spawning worker threads.
    if (options_.multi_pv == 1 && !options_.limit_strength && limits.search_moves.empty()) {
        Move tb_move = MOVE_NONE;
        syzygy::WdlResult tb_wdl = syzygy::WdlResult::Failed;
        unsigned tb_dtz = 0;
        if (syzygy::probe_root(root_pos, tb_move, tb_wdl, tb_dtz)) {
            Score tb_score = SCORE_DRAW;
            if (tb_wdl == syzygy::WdlResult::Win) tb_score = SCORE_TB_WIN - 1;
            else if (tb_wdl == syzygy::WdlResult::Loss) tb_score = -SCORE_TB_WIN + 1;
            PvLine line;
            line.multipv = 1;
            line.depth = 1;
            line.seldepth = 1;
            line.score = tb_score;
            line.pv.push_back(tb_move);
            if (options_.show_wdl) line.wdl = eval::score_to_wdl(tb_score, root_pos.game_ply());
            if (on_info) on_info(line);
            result.best_move = tb_move;
            result.score = tb_score;
            result.depth = 1;
            result.lines.push_back(std::move(line));
            return result;
        }
    }

    tt_.new_search();
    stop_flag_.store(false, std::memory_order_relaxed);
    global_nodes_.store(0, std::memory_order_relaxed);
    start_time_ = std::chrono::steady_clock::now();

    int64_t hard_ms = 0;
    if (limits.infinite) {
        soft_limit_ms_ = 0;
        hard_limit_ms_ = 0;
        has_hard_time_ = false;
    } else {
        soft_limit_ms_ = compute_time_budget_ms(root_pos.side_to_move(), limits, hard_ms);
        hard_limit_ms_ = hard_ms;
        has_hard_time_ = (hard_ms > 0);
    }

    uint64_t effective_node_limit = limits.nodes;
    int effective_multi_pv = options_.multi_pv;
    int effective_threads = options_.threads;
    if (options_.limit_strength && options_.uci_elo < 2800) {
        const uint64_t elo_nodes = elo_to_node_budget(options_.uci_elo);
        effective_node_limit = (effective_node_limit == 0)
            ? elo_nodes
            : std::min(effective_node_limit, elo_nodes);
        effective_multi_pv = std::max(effective_multi_pv, 5);
        effective_threads = 1;
    }

    node_limit_ = effective_node_limit;
    has_node_limit_ = (node_limit_ > 0);

    const int max_depth = (limits.depth > 0)
        ? std::min(limits.depth, MAX_PLY - 4)
        : (MAX_PLY - 4);

    // Check archon.exp for a legal correction at root.
    bool has_exp = false;
    ExpEntry exp_entry{};
    if (exp_ && options_.use_exp && (!options_.limit_strength || options_.uci_elo >= 1800)) {
        ExpEntry cand{};
        if (exp_->probe(root_pos.key(), cand)) {
            const Move cm = cand.move();
            for (const Move lm : legal) {
                if (lm == cm) {
                    has_exp = true;
                    exp_entry = cand;
                    break;
                }
            }
        }
    }

    const nnue::Network* active_net = (nnue::use_nnue() ? nnue::active_network() : nullptr);
    if (active_net && !active_net->is_loaded()) active_net = nullptr;

    auto make_worker = [&]() {
        auto w = std::make_unique<Worker>();
        w->clear_heuristics();
        w->clear_ply_state();
        setup_position(w->pos, w->states, start_fen, history_uci);
        w->state_top = static_cast<int>(history_uci.size()) + 1;
        w->net = active_net;
        w->acc_top = 0;
        if (w->net) {
            w->net->refresh_accumulator(w->pos, w->acc_stack[0]);
        }
        w->search_moves_filter = limits.search_moves;
        w->has_exp_correction = has_exp;
        w->exp_entry = exp_entry;
        return w;
    };

    const int num_threads = std::max(1, effective_threads);
    auto main_worker = make_worker();

    std::vector<std::unique_ptr<Worker>> helper_workers;
    std::vector<std::thread> helper_threads;
    for (int t = 1; t < num_threads; ++t) {
        helper_workers.push_back(make_worker());
    }

    for (int t = 1; t < num_threads; ++t) {
        Worker* hw = helper_workers[t - 1].get();
        helper_threads.emplace_back([this, hw, t, &limits, max_depth, effective_multi_pv]() {
            search_worker(*hw, t, limits, max_depth, effective_multi_pv, false, InfoCallback{});
        });
    }

    search_worker(*main_worker, 0, limits, max_depth, effective_multi_pv, true, on_info);

    stop_flag_.store(true, std::memory_order_relaxed);
    for (auto& th : helper_threads) {
        if (th.joinable()) th.join();
    }

    const auto total_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
        std::chrono::steady_clock::now() - start_time_).count();

    result.nodes = global_nodes_.load(std::memory_order_relaxed);
    result.time_ms = total_ms;
    result.nps = total_ms > 0 ? (result.nodes * 1000ULL) / static_cast<uint64_t>(total_ms) : result.nodes;
    result.depth = main_worker->completed_depth;
    result.seldepth = main_worker->seldepth;
    result.lines = main_worker->completed_lines;

    if (result.lines.empty()) {
        // Fallback when stopped before depth 1 finished.
        Move chosen = legal[0];
        if (!limits.search_moves.empty()) chosen = limits.search_moves[0];
        result.best_move = chosen;
        result.score = eval::evaluate(root_pos);
    } else {
        result.best_move = result.lines[0].pv.empty() ? legal[0] : result.lines[0].pv[0];
        result.score = result.lines[0].score;
        if (result.lines[0].pv.size() >= 2) {
            result.ponder_move = result.lines[0].pv[1];
        }

        // Apply saved archon.exp mistake correction when it was verified deeper than current search
        // and no forced mate refutation was found at the current depth.
        if (has_exp && exp_entry.is_correction() &&
            exp_entry.depth > result.depth &&
            !is_mate_score(result.score)) {
            const Move corr = exp_entry.move();
            if (corr != result.best_move) {
                result.best_move = corr;
                result.score = exp_entry.score;
                if (!result.lines.empty()) {
                    result.lines[0].pv.clear();
                    result.lines[0].pv.push_back(corr);
                    result.lines[0].score = exp_entry.score;
                }
            }
        } else if (options_.limit_strength && options_.uci_elo < 2800 && result.lines.size() > 1) {
            const uint64_t seed = root_pos.key() ^ static_cast<uint64_t>(
                std::chrono::steady_clock::now().time_since_epoch().count());
            const Move elo_move = pick_elo_move(result.lines, options_.uci_elo, seed);
            if (!elo_move.is_none()) {
                result.best_move = elo_move;
                for (const auto& l : result.lines) {
                    if (!l.pv.empty() && l.pv[0] == elo_move) {
                        result.score = l.score;
                        break;
                    }
                }
            }
        }
    }

    return result;
}

int SearchEngine::learn_from_game(const std::string& start_fen,
                                  const std::vector<std::string>& moves_uci,
                                  Color side_to_learn,
                                  int drop_threshold_cp,
                                  int research_depth) {
    if (!exp_) return 0;

    const SearchOptions saved_opts = options_;
    SearchOptions learn_opts = options_;
    learn_opts.limit_strength = false;
    learn_opts.multi_pv = 1;
    learn_opts.use_exp = false; // Re-evaluate fresh without circular bias.
    learn_opts.threads = 1;
    set_options(learn_opts);

    int saved_count = 0;
    std::vector<std::string> history;
    std::vector<StateInfo> states;
    Position pos;
    if (!setup_position(pos, states, start_fen, history)) {
        set_options(saved_opts);
        return 0;
    }

    for (size_t i = 0; i < moves_uci.size(); ++i) {
        const Move played = uci_to_move(pos, moves_uci[i]);
        if (played.is_none()) break;

        if (pos.side_to_move() == side_to_learn) {
            SearchLimits lim_best;
            lim_best.depth = std::max(4, research_depth);
            const SearchResult best_res = search(start_fen, history, lim_best);

            if (!best_res.best_move.is_none() && best_res.best_move != played) {
                std::vector<std::string> after_played = history;
                after_played.push_back(moves_uci[i]);
                SearchLimits lim_after;
                lim_after.depth = std::max(3, research_depth - 1);
                const SearchResult after_res = search(start_fen, after_played, lim_after);
                const Score played_score = -after_res.score;
                const int drop = best_res.score - played_score;

                if (drop >= drop_threshold_cp) {
                    exp_->record(pos.key(), best_res.best_move, best_res.score,
                                 best_res.depth, true);
                    ++saved_count;
                }
            }
        }

        history.push_back(moves_uci[i]);
        if (states.size() <= history.size() + 4) {
            states.resize(history.size() + 64);
        }
        setup_position(pos, states, start_fen, history);
    }

    if (saved_count > 0 && !exp_->path().empty()) {
        exp_->save();
    }
    set_options(saved_opts);
    return saved_count;
}

} // namespace archon
