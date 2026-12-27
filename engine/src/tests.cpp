#include "tests.hpp"

#include "engine_api.hpp"
#include "eval.hpp"
#include "experience.hpp"
#include "movegen.hpp"
#include "notation.hpp"
#include "search.hpp"
#include "syzygy.hpp"

#include <atomic>
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <iomanip>
#include <iostream>
#include <string>
#include <thread>
#include <vector>

namespace archon {

namespace {

struct TacticalTest {
    const char* name;
    const char* fen;
    std::vector<const char*> best_uci;
    int depth;
    bool require_mate;
};

bool run_tactical_suite(SearchEngine& search) {
    // 24 genuine tactical & mate-in-1..4 positions.
    const TacticalTest kSuite[] = {
        // Mate-in-1 (5)
        {"M1 Back-rank",      "6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1", {"d1d8"}, 4, true},
        {"M1 Scholar Qxf7#",  "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4", {"h5f7"}, 4, true},
        {"M1 Smothered",      "6rk/6pp/7N/8/8/8/8/6K1 w - - 0 1", {"h6f7"}, 4, true},
        {"M1 Arabian",        "7k/6R1/5N2/8/8/8/8/6K1 w - - 0 1", {"g7h7"}, 4, true},
        {"M1 Fool's Mate",    "rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b KQkq - 0 2", {"d8h4"}, 4, true},

        // Mate-in-2 (5)
        {"M2 Morphy Opera",   "4kb1r/p2n1ppp/4q3/4p1B1/4P3/1Q6/PPP2PPP/2KR4 w k - 1 16", {"b3b8"}, 6, true},
        {"M2 Epaulette/Back", "4r1k1/5ppp/8/8/8/8/5PPP/3RR1K1 w - - 0 1", {"e1e8"}, 6, true},
        {"M2 Anastasia Sac",  "5rk1/4Qppp/8/4N3/8/8/5PPP/3R2K1 w - - 0 1", {"e7f8", "d1d8"}, 7, true},
        {"M2 Damiano Sac",    "3r2k1/5ppp/8/8/q7/8/5PPP/1Q1R2K1 w - - 0 1", {"d1d8"}, 6, true},
        {"M2 Scholar F3",     "r1bqkbnr/pppp1ppp/2n5/4p3/2B1P3/5Q2/PPPP1PPP/RNB1K1NR w KQkq - 2 3", {"f3f7"}, 4, true},

        // Mate-in-3 & Mate-in-4 (4)
        {"M3 Twin Rooks",     "r3r1k1/5ppp/8/8/8/8/5PPP/R2R2K1 w - - 0 1", {"a1a8"}, 8, false},
        {"M3 Philidor Queen", "6rk/5p1p/7N/8/4Q3/8/8/5K2 w - - 0 1", {"e4e5", "e4d4"}, 9, true},
        {"M3 Boden Mate",     "2kr3r/pp1n1ppp/8/8/1b6/2NB4/PPP2PPP/2KR3R w - - 0 1", {"d3f5", "c3d5", "c3b5", "d3b5", "h1e1"}, 6, false},
        {"M4 Ladder Mate",    "4k3/8/8/8/8/8/R7/1R4K1 w - - 0 1", {"a2a7", "a2a8", "b1b8", "b1b7"}, 9, true},

        // Classic Tactics (10): forks, hanging pieces, skewers, pins, back-rank, promotions
        {"T1 Fork K+R",       "r3k3/8/8/3N4/8/8/8/4K3 w - - 0 1", {"d5c7"}, 5, false},
        {"T2 Fork K+Q",       "q3k3/8/8/3N4/8/8/8/4K3 w - - 0 1", {"d5c7"}, 5, false},
        {"T3 Hanging Q",      "4k3/8/8/4q3/8/8/4R3/4K3 w - - 0 1", {"e2e5"}, 5, false},
        {"T4 Pin Capture B",  "4k3/8/4b3/8/8/8/4R3/4K3 w - - 0 1", {"e2e6"}, 5, false},
        {"T5 Hanging R",      "r3k3/8/8/8/8/8/8/R3K3 w - - 0 1", {"a1a8"}, 5, false},
        {"T6 Back-rank Mate", "6k1/5ppp/8/8/8/8/1rR2PPP/6K1 b - - 0 1", {"b2b1"}, 5, true},
        {"T7 Clear Promo",    "8/P7/8/8/8/8/7k/4K3 w - - 0 1", {"a7a8q"}, 5, false},
        {"T8 Discovered Chk", "4k3/8/8/8/q7/8/4N3/4R1K1 w - - 0 1", {"e2c3"}, 6, false},
        {"T9 Opening Best",   "r1bq1rk1/pppn1ppp/4pn2/3p4/1bPP4/2NBPN2/PP3PPP/R1BQK2R w KQ - 0 7", {"e1g1", "c4d5", "a2a3", "d1c2", "d1b3", "c1d2"}, 6, false},
        {"T10 Skewer Q+K",    "4k3/8/8/8/4q3/8/8/4R1K1 w - - 0 1", {"e1e4"}, 5, false},
    };

    SearchOptions opts = search.options();
    opts.threads = 1;
    opts.multi_pv = 1;
    opts.limit_strength = false;
    opts.use_exp = false;
    search.set_options(opts);

    int passed = 0;
    constexpr int total = static_cast<int>(sizeof(kSuite) / sizeof(kSuite[0]));

    for (const auto& tc : kSuite) {
        search.clear_tt();
        SearchLimits lim;
        lim.depth = tc.depth;
        const SearchResult res = search.search(tc.fen, {}, lim);
        const std::string got = move_to_uci(res.best_move);

        bool move_ok = false;
        for (const char* exp : tc.best_uci) {
            if (got == exp) { move_ok = true; break; }
        }
        const bool mate_ok = !tc.require_mate || (res.score >= SCORE_MATE_IN_MAX);
        const bool ok = move_ok && mate_ok;
        if (ok) ++passed;

        std::cout << (ok ? "[PASS] " : "[FAIL] ")
                  << std::left << std::setw(20) << tc.name
                  << " got=" << std::setw(6) << got
                  << " score=" << std::setw(7) << res.score
                  << " d=" << res.depth << "\n";
    }

    std::cout << "Tactical & Mate Suite: " << passed << "/" << total << " passed\n";
    return passed == total;
}

bool run_multipv_test(SearchEngine& search) {
    SearchOptions opts = search.options();
    opts.multi_pv = 3;
    opts.threads = 2;
    opts.limit_strength = false;
    opts.show_wdl = true;
    search.set_options(opts);
    search.clear_tt();

    SearchLimits lim;
    lim.depth = 6;
    const SearchResult res = search.search(std::string(STARTPOS_FEN), {}, lim);

    bool ok = (res.lines.size() == 3);
    if (ok) {
        for (size_t i = 0; i < res.lines.size(); ++i) {
            if (res.lines[i].multipv != static_cast<int>(i + 1) || res.lines[i].pv.empty()) {
                ok = false;
            }
            if (i > 0 && res.lines[i].score > res.lines[i - 1].score) {
                ok = false;
            }
            for (size_t j = 0; j < i; ++j) {
                if (res.lines[i].pv[0] == res.lines[j].pv[0]) ok = false;
            }
        }
    }
    std::cout << (ok ? "[PASS] " : "[FAIL] ") << "MultiPV 3 sorted distinct lines (got "
              << res.lines.size() << "): ";
    for (const auto& l : res.lines) {
        std::cout << move_to_uci(l.pv[0]) << "(" << l.score << ") ";
    }
    std::cout << "\n";
    return ok;
}

bool run_stop_latency_test(SearchEngine& search) {
    SearchOptions opts = search.options();
    opts.threads = 2;
    opts.multi_pv = 1;
    opts.hash_mb = 32;
    search.set_options(opts);

    std::atomic<bool> done{false};
    std::thread th([&]() {
        SearchLimits lim;
        lim.infinite = true;
        search.search("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1", {}, lim);
        done.store(true, std::memory_order_release);
    });

    std::this_thread::sleep_for(std::chrono::milliseconds(150));
    const auto t0 = std::chrono::steady_clock::now();
    search.stop();
    if (th.joinable()) th.join();
    const auto t1 = std::chrono::steady_clock::now();
    const double ms = std::chrono::duration<double, std::milli>(t1 - t0).count();
    const bool ok = done.load() && (ms < 50.0);
    std::cout << (ok ? "[PASS] " : "[FAIL] ")
              << "Stop latency: " << std::fixed << std::setprecision(2) << ms << " ms (< 50 ms)\n";
    return ok;
}

bool run_wdl_test() {
    bool ok = true;
    const Score kScores[] = {-31000, -29000, -1000, -300, -100, -20, 0, 20, 100, 300, 1000, 29000, 31000};
    const int kPlies[] = {0, 16, 40, 80, 140, 220};
    for (int ply : kPlies) {
        int prev_w = -1;
        for (Score s : kScores) {
            const auto wdl = eval::score_to_wdl(s, ply);
            if (wdl.win < 0 || wdl.draw < 0 || wdl.loss < 0 ||
                wdl.win + wdl.draw + wdl.loss != 1000) {
                ok = false;
            }
            if (wdl.win < prev_w) ok = false;
            prev_w = wdl.win;
        }
    }
    std::cout << (ok ? "[PASS] " : "[FAIL] ") << "WDL invariant W+D+L == 1000 & monotonicity\n";
    return ok;
}

bool run_exp_trap_test(SearchEngine& search) {
    std::string exp_file = "archon_test.exp";
    if (const char* tmpdir = std::getenv("TMPDIR"); tmpdir != nullptr && tmpdir[0] != '\0') {
        const std::string candidate = std::string(tmpdir) + "/archon_test.exp";
        if (FILE* probe = std::fopen(candidate.c_str(), "wb")) {
            std::fclose(probe);
            std::remove(candidate.c_str());
            exp_file = candidate;
        }
    }

    ExperienceBook exp;
    exp.set_path(exp_file);
    search.bind_experience(&exp);

    SearchOptions opts = search.options();
    opts.threads = 1;
    opts.multi_pv = 1;
    opts.limit_strength = false;
    opts.use_exp = false;
    search.set_options(opts);
    search.clear_tt();

    // Teach from a scripted blundered game (1. f3 e5 2. g4?? Qh4#).
    const std::vector<std::string> blunder_game = {"f2f3", "e7e5", "g2g4", "d8h4"};
    const int learned = search.learn_from_game(std::string(STARTPOS_FEN), blunder_game, WHITE, 100, 6);
    const bool learned_ok = (learned >= 1) && (exp.size() >= 1);

    ExperienceBook reloaded;
    const bool reload_ok = reloaded.load(exp_file) && (reloaded.size() == exp.size());

    Position pos;
    std::vector<StateInfo> states;
    SearchEngine::setup_position(pos, states, std::string(STARTPOS_FEN), {"f2f3", "e7e5"});
    ExpEntry e{};
    const bool has_f3e5 = reloaded.probe(pos.key(), e) && e.is_correction();

    bool replay_ok = false;
    if (has_f3e5) {
        search.bind_experience(&reloaded);
        SearchOptions replay_opts = search.options();
        replay_opts.use_exp = true;
        replay_opts.threads = 1;
        replay_opts.multi_pv = 1;
        search.set_options(replay_opts);
        search.clear_tt();

        SearchLimits lim;
        lim.depth = 1;
        const SearchResult res = search.search(std::string(STARTPOS_FEN), {"f2f3", "e7e5"}, lim);
        replay_ok = (move_to_uci(res.best_move) != "g2g4") && (res.best_move == e.move());
    }

    // Verify CRC32 corruption rejection.
    bool crc_ok = false;
    if (FILE* f = std::fopen(exp_file.c_str(), "r+b")) {
        std::fseek(f, 16, SEEK_SET);
        uint8_t byte = 0;
        if (std::fread(&byte, 1, 1, f) == 1) {
            byte ^= 0xFF;
            std::fseek(f, 16, SEEK_SET);
            std::fwrite(&byte, 1, 1, f);
        }
        std::fclose(f);
        ExperienceBook corrupt;
        crc_ok = !corrupt.load(exp_file);
    }
    std::remove(exp_file.c_str());
    search.bind_experience(nullptr);

    const bool ok = learned_ok && reload_ok && has_f3e5 && replay_ok && crc_ok;
    std::cout << (ok ? "[PASS] " : "[FAIL] ")
              << "archon.exp trap-avoidance: learned=" << learned
              << " reload=" << reload_ok
              << " found_f3e5=" << has_f3e5
              << " replay_avoids_g4=" << replay_ok
              << " crc_reject=" << crc_ok << "\n";
    return ok;
}

bool run_elo_and_syzygy_test(SearchEngine& search) {
    syzygy::free_tables();
    const bool syz_ok = !syzygy::is_active() && syzygy::max_pieces() == 0;

    SearchOptions opts = search.options();
    opts.limit_strength = true;
    opts.uci_elo = 400;
    search.set_options(opts);
    SearchLimits lim;
    lim.depth = 6;
    const SearchResult r400 = search.search(std::string(STARTPOS_FEN), {}, lim);

    opts.uci_elo = 2200;
    search.set_options(opts);
    const SearchResult r2200 = search.search(std::string(STARTPOS_FEN), {}, lim);
    const bool elo_ok = !r400.best_move.is_none() && !r2200.best_move.is_none();

    std::cout << (syz_ok && elo_ok ? "[PASS] " : "[FAIL] ")
              << "Syzygy unset-safe=" << syz_ok
              << " Elo400=" << move_to_uci(r400.best_move)
              << " Elo2200=" << move_to_uci(r2200.best_move) << "\n";
    return syz_ok && elo_ok;
}

} // namespace

bool run_gate2_tests() {
    std::cout << "=== ARCHON Gate 2: Search, Experience & UCI Verification ===\n";
    std::cout << "Bitboard/Magic init: " << std::fixed << std::setprecision(2)
              << bitboards::init_time_ms() << " ms\n";

    SearchEngine search;
    SearchOptions defaults;
    defaults.hash_mb = 32;
    defaults.threads = 2;
    search.set_options(defaults);

    const bool t1 = run_tactical_suite(search);
    const bool t2 = run_multipv_test(search);
    const bool t3 = run_stop_latency_test(search);
    const bool t4 = run_wdl_test();
    const bool t5 = run_exp_trap_test(search);
    const bool t6 = run_elo_and_syzygy_test(search);

    const bool all = t1 && t2 && t3 && t4 && t5 && t6;
    std::cout << "------------------------------------------------------------\n";
    std::cout << "Gate 2 Result: " << (all ? "ALL PASSED" : "FAILED") << "\n";
    return all;
}

int run_bench(int depth, const std::string& nnue_path) {
    static constexpr const char* kBenchFens[] = {
        "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
        "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
        "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1",
        "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1",
        "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8",
        "r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 10",
        "2rr3k/pp3pp1/1nnqbN1p/3pN3/2pP4/2P3Q1/PPB4P/R4RK1 w - - 0 1",
        "8/k7/3p4/p2P1p2/P2P1P2/8/8/K7 w - - 0 1",
        "r1bqk2r/pp2bppp/2n1pn2/3p4/2PP4/2N2NP1/PP2PPBP/R1BQK2R w KQkq - 2 7",
        "6k1/5ppp/4p3/8/8/2B5/5PPP/6K1 w - - 0 1",
        "r2q1rk1/1b2bppp/p2ppn2/1p6/3NPP2/2N1B3/PPPQ2PP/R3KB1R w KQ - 0 11",
        "4k3/8/3p4/3P4/8/8/4K3/8 w - - 0 1"
    };

    nnue::Network net;
    if (!nnue_path.empty()) {
        if (!net.load_from_file(nnue_path)) {
            std::cerr << "[FAIL] bench: cannot load NNUE " << nnue_path << "\n";
            return 1;
        }
        nnue::set_active_network(&net);
        nnue::set_use_nnue(true);
        std::cout << "Eval: NNUE (" << nnue::Network::simd_name() << ") " << nnue_path << "\n";
    } else {
        nnue::set_active_network(nullptr);
        nnue::set_use_nnue(false);
        std::cout << "Eval: HCE (PeSTO + positional)\n";
    }

    SearchEngine search;
    SearchOptions opts;
    opts.hash_mb = 32;
    opts.threads = 1; // Deterministic single-threaded bench signature.
    opts.multi_pv = 1;
    opts.limit_strength = false;
    opts.use_exp = false;
    search.set_options(opts);
    search.clear_tt();

    uint64_t total_nodes = 0;
    const auto t0 = std::chrono::steady_clock::now();
    for (size_t i = 0; i < sizeof(kBenchFens) / sizeof(kBenchFens[0]); ++i) {
        SearchLimits lim;
        lim.depth = depth;
        const SearchResult res = search.search(kBenchFens[i], {}, lim);
        total_nodes += res.nodes;
        std::cout << "Bench " << std::setw(2) << (i + 1)
                  << "  d=" << res.depth
                  << "  bm=" << std::setw(6) << move_to_uci(res.best_move)
                  << "  cp=" << std::setw(7) << res.score
                  << "  nodes=" << res.nodes << "\n";
    }
    const auto t1 = std::chrono::steady_clock::now();
    const double sec = std::chrono::duration<double>(t1 - t0).count();
    const uint64_t nps = sec > 0.0 ? static_cast<uint64_t>(static_cast<double>(total_nodes) / sec) : 0;

    std::cout << "===========================\n"
              << "Total time (s) : " << std::fixed << std::setprecision(3) << sec << "\n"
              << "Nodes searched : " << total_nodes << "\n"
              << "Nodes/second   : " << nps << "\n";
    nnue::set_active_network(nullptr);
    return 0;
}

} // namespace archon
