#include "perft.hpp"

#include "movegen.hpp"
#include "notation.hpp"

#include <chrono>
#include <iomanip>
#include <iostream>

namespace archon {

namespace {

uint64_t perft_impl(Position& pos, int depth) {
    if (depth <= 0) return 1;

    MoveList list;
    generate_legal(pos, list);
    if (depth == 1) {
        return static_cast<uint64_t>(list.size());
    }

    uint64_t nodes = 0;
    StateInfo st{};
    for (const Move m : list) {
        pos.make_move(m, &st);
        nodes += perft_impl(pos, depth - 1);
        pos.unmake_move(m);
    }
    return nodes;
}

} // namespace

uint64_t perft_nodes(Position& pos, int depth) {
    return perft_impl(pos, depth);
}

PerftResult run_perft(Position& pos, int depth) {
    const auto t0 = std::chrono::steady_clock::now();
    const uint64_t nodes = perft_impl(pos, depth);
    const auto t1 = std::chrono::steady_clock::now();
    const double sec = std::chrono::duration<double>(t1 - t0).count();
    const uint64_t nps = sec > 0.0 ? static_cast<uint64_t>(static_cast<double>(nodes) / sec) : 0;
    return {nodes, sec, nps};
}

PerftResult run_divide(Position& pos, int depth) {
    const auto t0 = std::chrono::steady_clock::now();
    MoveList list;
    generate_legal(pos, list);
    uint64_t total = 0;
    StateInfo st{};
    for (const Move m : list) {
        uint64_t child = 1;
        if (depth > 1) {
            pos.make_move(m, &st);
            child = perft_impl(pos, depth - 1);
            pos.unmake_move(m);
        }
        std::cout << move_to_uci(m) << ": " << child << '\n';
        total += child;
    }
    const auto t1 = std::chrono::steady_clock::now();
    const double sec = std::chrono::duration<double>(t1 - t0).count();
    const uint64_t nps = sec > 0.0 ? static_cast<uint64_t>(static_cast<double>(total) / sec) : 0;
    std::cout << "\nTotal: " << total << " nodes in "
              << std::fixed << std::setprecision(3) << sec << "s ("
              << nps << " NPS)\n";
    return {total, sec, nps};
}

bool run_perft_gate() {
    struct TestCase {
        const char* name;
        const char* fen;
        int depth;
        uint64_t expected;
    };

    constexpr TestCase kCases[] = {
        {"Startpos",     "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", 5, 4865609ULL},
        {"Startpos",     "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", 6, 119060324ULL},
        {"Kiwipete",     "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1", 4, 4085603ULL},
        {"Kiwipete",     "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1", 5, 193690690ULL},
        {"EP pin",       "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1", 5, 674624ULL},
        {"Promo/castle", "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1", 5, 15833292ULL},
    };

    std::cout << "=== ARCHON Gate 1: Perft Verification ===\n";
    std::cout << "Bitboard/Magic init: " << std::fixed << std::setprecision(2)
              << bitboards::init_time_ms() << " ms\n";

    bool all_pass = true;
    uint64_t total_nodes = 0;
    double total_sec = 0.0;

    for (const auto& tc : kCases) {
        Position pos;
        StateInfo root{};
        if (!pos.set_fen(tc.fen, &root)) {
            std::cout << "[FAIL] " << tc.name << " D" << tc.depth << ": invalid FEN\n";
            all_pass = false;
            continue;
        }
        const PerftResult res = run_perft(pos, tc.depth);
        total_nodes += res.nodes;
        total_sec += res.elapsed_sec;
        const bool ok = (res.nodes == tc.expected);
        all_pass = all_pass && ok;
        std::cout << (ok ? "[PASS] " : "[FAIL] ")
                  << std::left << std::setw(13) << tc.name
                  << " D" << tc.depth
                  << "  nodes=" << res.nodes
                  << "  expected=" << tc.expected
                  << "  time=" << std::fixed << std::setprecision(3) << res.elapsed_sec << "s"
                  << "  nps=" << res.nps << '\n';
    }

    const uint64_t agg_nps = total_sec > 0.0
        ? static_cast<uint64_t>(static_cast<double>(total_nodes) / total_sec)
        : 0;
    std::cout << "-----------------------------------------\n";
    std::cout << "Aggregate: " << total_nodes << " nodes in "
              << std::fixed << std::setprecision(3) << total_sec << "s ("
              << agg_nps << " NPS) — " << (all_pass ? "ALL PASSED" : "FAILED") << "\n";
    return all_pass;
}

} // namespace archon
