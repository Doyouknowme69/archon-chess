#include "datagen.hpp"

#include "bitboard.hpp"
#include "eval.hpp"
#include "movegen.hpp"
#include "notation.hpp"
#include "position.hpp"
#include "search.hpp"

#include <algorithm>
#include <atomic>
#include <chrono>
#include <cstdio>
#include <cstring>
#include <iomanip>
#include <iostream>
#include <mutex>
#include <random>
#include <string>
#include <thread>
#include <vector>

namespace archon::datagen {

namespace {

BulletRecord encode_position(const Position& pos, Score score_cp, uint8_t stm_result) {
    BulletRecord rec{};
    const Color stm = pos.side_to_move();
    const bool flip = (stm == BLACK);

    Bitboard occ = pos.pieces();
    int idx = 0;
    while (occ) {
        const Square sq = pop_lsb(occ);
        const Square enc_sq = flip ? flip_rank(sq) : sq;
        rec.occ |= sq_bb(enc_sq);
    }

    // Iterate ascending bits of encoded `rec.occ` so nibbles match bit order exactly.
    Bitboard enc_iter = rec.occ;
    while (enc_iter) {
        const Square enc_sq = pop_lsb(enc_iter);
        const Square orig_sq = flip ? flip_rank(enc_sq) : enc_sq;
        const Piece p = pos.piece_on(orig_sq);
        const uint8_t rel_color = (piece_color(p) == stm) ? 0U : 1U;
        const uint8_t pt = static_cast<uint8_t>(piece_type(p));
        const uint8_t nibble = static_cast<uint8_t>((rel_color << 3) | (pt & 0x07U));

        if ((idx & 1) == 0) {
            rec.pcs[idx >> 1] = nibble;
        } else {
            rec.pcs[idx >> 1] |= static_cast<uint8_t>(nibble << 4);
        }
        ++idx;
    }

    rec.score = static_cast<int16_t>(std::clamp(score_cp, -10000, 10000));
    rec.result = stm_result;
    const Square k_stm = pos.king_sq(stm);
    const Square k_opp = pos.king_sq(~stm);
    rec.ksq = static_cast<uint8_t>(flip ? flip_rank(k_stm) : k_stm);
    rec.opp_ksq = static_cast<uint8_t>(flip ? flip_rank(k_opp) : k_opp);
    rec.extra[0] = static_cast<uint8_t>(std::min(255, pos.game_ply()));
    return rec;
}

struct PendingSample {
    BulletRecord rec;
    Color stm;
};

} // namespace

bool run_datagen(const std::string& out_path,
                 uint64_t target_records,
                 int depth,
                 int threads,
                 uint64_t seed) {
    if (target_records == 0) return true;
    FILE* out = std::fopen(out_path.c_str(), "wb");
    if (!out) {
        std::cerr << "[FAIL] datagen: cannot open output " << out_path << "\n";
        return false;
    }

    threads = std::clamp(threads, 1, 8);
    depth = std::clamp(depth, 1, 12);

    std::atomic<uint64_t> written{0};
    std::atomic<uint64_t> games_played{0};
    std::mutex file_mutex;

    const auto t0 = std::chrono::steady_clock::now();

    auto worker_fn = [&](int tid) {
        std::mt19937_64 rng(seed ^ (static_cast<uint64_t>(tid + 1) * 0x9E3779B97F4A7C15ULL));
        SearchEngine search;
        SearchOptions opts;
        opts.hash_mb = 16;
        opts.threads = 1;
        opts.multi_pv = 1;
        opts.use_exp = false;
        opts.limit_strength = false;
        search.set_options(opts);

        std::vector<PendingSample> game_samples;
        game_samples.reserve(200);
        std::vector<std::string> history;
        std::vector<StateInfo> states;

        while (written.load(std::memory_order_relaxed) < target_records) {
            search.clear_tt();
            history.clear();
            game_samples.clear();

            Position pos;
            SearchEngine::setup_position(pos, states, std::string(STARTPOS_FEN), history);

            // Randomize opening (6..10 plies).
            const int open_plies = 6 + static_cast<int>(rng() % 5);
            bool aborted = false;
            for (int p = 0; p < open_plies; ++p) {
                MoveList legal;
                generate_legal(pos, legal);
                if (legal.empty()) {
                    aborted = true;
                    break;
                }
                const Move m = legal[static_cast<int>(rng() % static_cast<uint64_t>(legal.size()))];
                history.push_back(move_to_uci(m));
                SearchEngine::setup_position(pos, states, std::string(STARTPOS_FEN), history);
            }
            if (aborted) continue;

            int white_result = 1; // 0=Black wins, 1=Draw, 2=White wins
            int high_score_streak = 0;
            int low_score_streak = 0;

            for (int ply = 0; ply < 180; ++ply) {
                MoveList legal;
                generate_legal(pos, legal);
                if (legal.empty()) {
                    if (pos.in_check()) {
                        white_result = (pos.side_to_move() == WHITE) ? 0 : 2;
                    } else {
                        white_result = 1;
                    }
                    break;
                }
                if (pos.is_fifty_move() || pos.is_insufficient_material() || pos.is_threefold_repetition()) {
                    white_result = 1;
                    break;
                }

                SearchLimits lim;
                lim.depth = depth;
                const SearchResult res = search.search(std::string(STARTPOS_FEN), history, lim);
                if (res.best_move.is_none()) {
                    white_result = 1;
                    break;
                }

                // Quiet-position filtering: skip in-check, tactical best moves, and extreme scores.
                const bool is_quiet_best = !res.best_move.is_capture() && !res.best_move.is_promotion();
                const bool reasonable_score = (res.score > -2000 && res.score < 2000);
                if (!pos.in_check() && is_quiet_best && reasonable_score) {
                    game_samples.push_back({encode_position(pos, res.score, 1), pos.side_to_move()});
                }

                // Adjudication for fast balanced self-play.
                const Score white_score = (pos.side_to_move() == WHITE) ? res.score : -res.score;
                if (white_score >= 900) { ++high_score_streak; low_score_streak = 0; }
                else if (white_score <= -900) { ++low_score_streak; high_score_streak = 0; }
                else { high_score_streak = 0; low_score_streak = 0; }

                if (is_mate_score(white_score)) {
                    white_result = (white_score > 0) ? 2 : 0;
                    break;
                }
                if (high_score_streak >= 4) { white_result = 2; break; }
                if (low_score_streak >= 4) { white_result = 0; break; }

                history.push_back(move_to_uci(res.best_move));
                SearchEngine::setup_position(pos, states, std::string(STARTPOS_FEN), history);
            }

            // Backfill STM-relative game result (0=L, 1=D, 2=W).
            if (!game_samples.empty()) {
                std::vector<BulletRecord> batch;
                batch.reserve(game_samples.size());
                for (auto& s : game_samples) {
                    const uint8_t stm_res = (s.stm == WHITE)
                        ? static_cast<uint8_t>(white_result)
                        : static_cast<uint8_t>(2 - white_result);
                    s.rec.result = stm_res;
                    batch.push_back(s.rec);
                }

                std::lock_guard<std::mutex> lock(file_mutex);
                const uint64_t cur = written.load(std::memory_order_relaxed);
                if (cur < target_records) {
                    const size_t take = static_cast<size_t>(
                        std::min<uint64_t>(batch.size(), target_records - cur));
                    std::fwrite(batch.data(), sizeof(BulletRecord), take, out);
                    written.fetch_add(take, std::memory_order_relaxed);
                }
            }
            games_played.fetch_add(1, std::memory_order_relaxed);
        }
    };

    std::vector<std::thread> pool;
    pool.reserve(threads);
    for (int t = 0; t < threads; ++t) pool.emplace_back(worker_fn, t);
    for (auto& th : pool) th.join();

    std::fclose(out);
    const auto t1 = std::chrono::steady_clock::now();
    const double sec = std::chrono::duration<double>(t1 - t0).count();
    const uint64_t total = written.load();
    std::cout << "[PASS] datagen: wrote " << total << " BulletFormat records ("
              << (total * sizeof(BulletRecord)) << " bytes) from "
              << games_played.load() << " games in "
              << std::fixed << std::setprecision(2) << sec << "s -> " << out_path << "\n";
    return total >= target_records;
}

} // namespace archon::datagen
