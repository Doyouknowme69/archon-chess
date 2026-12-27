#include "bitboard.hpp"
#include "datagen.hpp"
#include "eval.hpp"
#include "movegen.hpp"
#include "nnue.hpp"
#include "notation.hpp"
#include "perft.hpp"
#include "position.hpp"
#include "tests.hpp"
#include "uci.hpp"
#include "zobrist.hpp"

#include <cstdio>
#include <cstdlib>
#include <iomanip>
#include <iostream>
#include <random>
#include <string>
#include <vector>

namespace {

using namespace archon;

bool verify_walk(const char* label, const char* fen, int depth) {
    Position pos;
    StateInfo root{};
    if (!pos.set_fen(fen, &root)) {
        std::cerr << "[FAIL] " << label << ": failed to parse FEN\n";
        return false;
    }
    if (pos.to_fen() != fen) {
        std::cerr << "[FAIL] " << label << ": FEN round-trip mismatch\n"
                  << "  in : " << fen << "\n"
                  << "  out: " << pos.to_fen() << "\n";
        return false;
    }
    if (!pos.consistency_check()) {
        std::cerr << "[FAIL] " << label << ": initial consistency check failed\n";
        return false;
    }

    auto dfs = [&](auto&& self, int d) -> bool {
        if (d == 0) return true;
        MoveList legal;
        generate_legal(pos, legal);
        const Key before_key = pos.key();
        for (const Move m : legal) {
            const std::string uci = move_to_uci(m);
            if (uci_to_move(pos, uci) != m) {
                std::cerr << "[FAIL] " << label << ": UCI round-trip failed for " << uci << "\n";
                return false;
            }
            const std::string san = move_to_san(pos, m);
            if (san_to_move(pos, san) != m) {
                std::cerr << "[FAIL] " << label << ": SAN round-trip failed for " << san
                          << " (" << uci << ") in " << pos.to_fen() << "\n";
                return false;
            }
            const bool pred_check = pos.gives_check(m);
            StateInfo next{};
            pos.make_move(m, &next);
            if (pred_check != pos.in_check()) {
                std::cerr << "[FAIL] " << label << ": gives_check mismatch for " << uci << "\n";
                return false;
            }
            if (!pos.consistency_check()) {
                std::cerr << "[FAIL] " << label << ": consistency failed after " << uci << "\n";
                return false;
            }
            if (!self(self, d - 1)) return false;
            pos.unmake_move(m);
            if (pos.key() != before_key || !pos.consistency_check()) {
                std::cerr << "[FAIL] " << label << ": unmake mismatch after " << uci << "\n";
                return false;
            }
        }
        return true;
    };

    return dfs(dfs, depth);
}

bool run_selftest() {
    std::cout << "=== ARCHON Core Self-Test ===\n";
    std::cout << "Bitboard/Magic init: " << std::fixed << std::setprecision(2)
              << bitboards::init_time_ms() << " ms\n";

    if (!bitboards::verify_magics()) {
        std::cerr << "[FAIL] Magic bitboard verification failed\n";
        return false;
    }
    std::cout << "[PASS] Magic bitboards verified against slow rays\n";

    const bool walk_ok =
        verify_walk("Startpos", "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", 3) &&
        verify_walk("Kiwipete", "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1", 2) &&
        verify_walk("EP pin", "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1", 3) &&
        verify_walk("Promo/castle", "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1", 2);
    if (!walk_ok) return false;
    std::cout << "[PASS] FEN/Zobrist/UCI/SAN/gives_check/consistency walk\n";

    Position pos;
    StateInfo states[16]{};
    pos.set_startpos(&states[0]);
    const char* seq[] = {"g1f3", "g8f6", "f3g1", "f6g8", "g1f3", "g8f6", "f3g1", "f6g8"};
    for (int i = 0; i < 8; ++i) {
        const Move m = uci_to_move(pos, seq[i]);
        if (m.is_none()) return false;
        pos.make_move(m, &states[i + 1]);
    }
    if (!pos.is_threefold_repetition()) return false;

    Position half_pos;
    StateInfo half_st{};
    half_pos.set_fen("4k3/8/8/8/8/8/8/4K2R w - - 100 60", &half_st);
    if (!half_pos.is_fifty_move()) return false;
    std::cout << "[PASS] Threefold repetition & 50-move rule\n";

    Position p;
    StateInfo s{};
    p.set_fen("4k3/8/8/8/8/8/8/4K3 w - - 0 1", &s);
    if (!p.is_insufficient_material()) return false;
    p.set_fen("4k3/8/8/8/8/8/4N3/4K3 w - - 0 1", &s);
    if (!p.is_insufficient_material()) return false;
    p.set_fen("4k3/2b5/8/8/8/4B3/8/4K3 w - - 0 1", &s);
    if (!p.is_insufficient_material()) return false;
    p.set_fen("4k3/3b4/8/8/8/4B3/8/4K3 w - - 0 1", &s);
    if (p.is_insufficient_material()) return false;
    std::cout << "[PASS] Insufficient material draw detection\n";
    return true;
}

} // namespace

int main(int argc, char** argv) {
    bitboards::init();
    zobrist::init();

    if (argc < 2) {
        run_uci_loop();
        return 0;
    }

    const std::string cmd = argv[1];
    if (cmd == "uci") {
        run_uci_loop();
        return 0;
    }
    if (cmd == "selftest") {
        return run_selftest() ? 0 : 1;
    }
    if (cmd == "test") {
        return run_gate2_tests() ? 0 : 1;
    }
    if (cmd == "bench") {
        const int depth = (argc >= 3) ? std::atoi(argv[2]) : 8;
        const std::string nnue_path = (argc >= 4) ? argv[3] : "";
        return run_bench(depth, nnue_path);
    }
    if (cmd == "datagen") {
        if (argc < 4) {
            std::cerr << "Usage: archon-cli datagen <out.bin> <records> [depth] [threads]\n";
            return 1;
        }
        const std::string out_path = argv[2];
        const uint64_t records = std::strtoull(argv[3], nullptr, 10);
        const int depth = (argc >= 5) ? std::atoi(argv[4]) : 4;
        const int threads = (argc >= 6) ? std::atoi(argv[5]) : 2;
        return datagen::run_datagen(out_path, records, depth, threads) ? 0 : 1;
    }
    if (cmd == "nnue-eval") {
        if (argc < 4) {
            std::cerr << "Usage: archon-cli nnue-eval <path.nnue> <fen>\n";
            return 1;
        }
        nnue::Network net;
        if (!net.load_from_file(argv[2])) {
            std::cerr << "Failed to load NNUE: " << argv[2] << "\n";
            return 1;
        }
        Position pos;
        StateInfo root{};
        if (!pos.set_fen(argv[3], &root)) {
            std::cerr << "Invalid FEN: " << argv[3] << "\n";
            return 1;
        }
        std::cout << net.evaluate_refresh(pos) << "\n";
        return 0;
    }
    if (cmd == "pgn-to-uci") {
        // Reads whitespace-separated SAN tokens from stdin; prints "<fen>\t<uci>" per ply.
        const std::string start_fen = (argc >= 3) ? argv[2] : std::string(STARTPOS_FEN);
        Position pos;
        std::vector<StateInfo> states(2048);
        if (!pos.set_fen(start_fen, &states[0])) {
            std::cerr << "Invalid FEN: " << start_fen << "\n";
            return 1;
        }
        int ply = 0;
        std::string tok;
        while (std::cin >> tok) {
            const Move m = san_to_move(pos, tok);
            if (m.is_none()) {
                // Also accept UCI fallback.
                const Move mu = uci_to_move(pos, tok);
                if (mu.is_none()) break;
                std::cout << pos.to_fen() << '\t' << move_to_uci(mu) << '\n';
                if (static_cast<size_t>(ply + 2) >= states.size()) states.resize(states.size() * 2);
                pos.make_move(mu, &states[ply + 1]);
                ++ply;
                continue;
            }
            std::cout << pos.to_fen() << '\t' << move_to_uci(m) << '\n';
            if (static_cast<size_t>(ply + 2) >= states.size()) states.resize(states.size() * 2);
            pos.make_move(m, &states[ply + 1]);
            ++ply;
        }
        return 0;
    }
    if (cmd == "nnue-eval-batch") {
        if (argc < 3) {
            std::cerr << "Usage: archon-cli nnue-eval-batch <path.nnue>\n";
            return 1;
        }
        nnue::Network net;
        if (!net.load_from_file(argv[2])) {
            std::cerr << "Failed to load NNUE: " << argv[2] << "\n";
            return 1;
        }
        std::string fen;
        while (std::getline(std::cin, fen)) {
            if (fen.empty()) continue;
            Position pos;
            StateInfo root{};
            if (!pos.set_fen(fen, &root)) {
                std::cerr << "Invalid FEN: " << fen << "\n";
                return 1;
            }
            std::cout << net.evaluate_refresh(pos) << "\n";
        }
        return 0;
    }
    if (cmd == "nnue-check") {
        if (argc < 3) {
            std::cerr << "Usage: archon-cli nnue-check <path.nnue>\n";
            return 1;
        }
        const std::string path = argv[2];
        std::cout << "=== ARCHON Gate 3: NNUE Verification ===\n";
        std::cout << "SIMD Kernel: " << nnue::Network::simd_name() << "\n";

        // 1. Load from file path.
        nnue::Network net_file;
        if (!net_file.load_from_file(path)) {
            std::cerr << "[FAIL] Failed to load NNUE from file: " << path << "\n";
            return 1;
        }
        std::cout << "[PASS] Loaded from file (" << nnue::EXPECTED_FILE_SIZE
                  << " bytes, crc=0x" << std::hex << net_file.crc32_value() << std::dec << ")\n";

        // 2. Load from raw memory bytes + CRC32 corruption rejection.
        FILE* f = std::fopen(path.c_str(), "rb");
        if (!f) return 1;
        std::vector<uint8_t> raw(nnue::EXPECTED_FILE_SIZE);
        const size_t nread = std::fread(raw.data(), 1, raw.size(), f);
        std::fclose(f);
        if (nread != raw.size()) return 1;

        nnue::Network net_mem;
        if (!net_mem.load_from_memory(raw.data(), raw.size(), "<bytes>")) {
            std::cerr << "[FAIL] Failed to load NNUE from memory bytes\n";
            return 1;
        }
        raw[nnue::EXPECTED_FILE_SIZE / 2] ^= 0x55;
        nnue::Network net_bad;
        if (net_bad.load_from_memory(raw.data(), raw.size(), "<corrupt>")) {
            std::cerr << "[FAIL] Corrupt NNUE bytes were accepted!\n";
            return 1;
        }
        std::cout << "[PASS] Loaded from memory bytes & rejected corrupt CRC32\n";

        // 3. 1,000-move incremental-vs-full-refresh check (exact 0 error required).
        const char* kSeedFens[] = {
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
            "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1",
            "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1"
        };
        std::mt19937_64 rng(0x20261227ULL);
        int moves_checked = 0;
        int max_acc_err = 0;
        int max_eval_err = 0;

        for (int s = 0; moves_checked < 1000; ++s) {
            const char* fen = kSeedFens[s % 4];
            Position pos;
            std::vector<StateInfo> states(256);
            std::vector<nnue::Accumulator> accs(256);
            if (!pos.set_fen(fen, &states[0])) return 1;
            net_mem.refresh_accumulator(pos, accs[0]);

            int ply = 0;
            while (ply < 80 && moves_checked < 1000) {
                MoveList legal;
                generate_legal(pos, legal);
                if (legal.empty()) break;
                const Move m = legal[static_cast<int>(rng() % static_cast<uint64_t>(legal.size()))];
                pos.make_move(m, &states[ply + 1]);
                net_mem.update_accumulator(accs[ply], states[ply + 1].dirty, accs[ply + 1]);
                ++ply;

                nnue::Accumulator ref;
                net_mem.refresh_accumulator(pos, ref);
                for (int c = 0; c < COLOR_NB; ++c) {
                    for (uint32_t i = 0; i < nnue::HIDDEN_SIZE; ++i) {
                        const int err = std::abs(static_cast<int>(accs[ply].values[c][i]) -
                                                 static_cast<int>(ref.values[c][i]));
                        if (err > max_acc_err) max_acc_err = err;
                    }
                }
                const int e_inc = net_mem.evaluate(pos, accs[ply]);
                const int e_ref = net_mem.evaluate(pos, ref);
                const int e_err = std::abs(e_inc - e_ref);
                if (e_err > max_eval_err) max_eval_err = e_err;
                ++moves_checked;
            }
        }
        const bool inc_ok = (max_acc_err == 0 && max_eval_err == 0 && moves_checked >= 1000);
        std::cout << (inc_ok ? "[PASS] " : "[FAIL] ")
                  << "Incremental vs refresh over " << moves_checked
                  << " moves: max_acc_err=" << max_acc_err
                  << " max_eval_err=" << max_eval_err << "\n";

        // 4. Material sanity check (startpos ~0, +Q >> 0, +N > 0, +P > 0).
        auto eval_fen = [&](const char* fen) -> Score {
            Position p;
            StateInfo r{};
            if (!p.set_fen(fen, &r)) return -99999;
            return net_mem.evaluate_refresh(p);
        };
        const Score s_start = eval_fen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1");
        const Score s_up_q  = eval_fen("4k3/8/8/8/8/8/3Q4/4K3 w - - 0 1");
        const Score s_up_n  = eval_fen("4k3/8/8/8/8/4N3/8/4K3 w - - 0 1");
        const Score s_up_p  = eval_fen("4k3/8/8/8/4P3/8/8/4K3 w - - 0 1");
        const Score s_dn_q  = eval_fen("4k3/8/8/8/8/8/3Q4/4K3 b - - 0 1");
        const bool mat_ok = (std::abs(s_start) <= 30) && (s_up_q >= 700) &&
                            (s_up_n >= 200) && (s_up_p >= 60) && (s_dn_q <= -700);
        std::cout << (mat_ok ? "[PASS] " : "[FAIL] ")
                  << "Material sanity: start=" << s_start
                  << " +Q=" << s_up_q << " +N=" << s_up_n
                  << " +P=" << s_up_p << " -Q=" << s_dn_q << "\n";

        return (inc_ok && mat_ok) ? 0 : 1;
    }
    if (cmd == "eval") {
        const std::string fen = (argc >= 3) ? argv[2] : std::string(STARTPOS_FEN);
        Position pos;
        StateInfo root{};
        if (!pos.set_fen(fen, &root)) {
            std::cerr << "Invalid FEN: " << fen << "\n";
            return 1;
        }
        const Score s = eval::evaluate(pos);
        const auto wdl = eval::score_to_wdl(s, pos.game_ply());
        std::cout << "eval cp " << s << " wdl " << wdl.win << ' ' << wdl.draw << ' ' << wdl.loss << "\n";
        return 0;
    }
    if (cmd == "perft") {
        if (argc == 2) {
            return run_perft_gate() ? 0 : 1;
        }
        const int depth = std::atoi(argv[2]);
        const std::string fen = (argc >= 4) ? argv[3] : std::string(STARTPOS_FEN);
        Position pos;
        StateInfo root{};
        if (!pos.set_fen(fen, &root)) {
            std::cerr << "Invalid FEN: " << fen << "\n";
            return 1;
        }
        const PerftResult res = run_perft(pos, depth);
        std::cout << "Depth " << depth << ": " << res.nodes
                  << " nodes in " << res.elapsed_sec << "s ("
                  << res.nps << " NPS)\n";
        return 0;
    }
    if (cmd == "divide") {
        if (argc < 3) {
            std::cerr << "Usage: archon-cli divide <depth> [fen]\n";
            return 1;
        }
        const int depth = std::atoi(argv[2]);
        const std::string fen = (argc >= 4) ? argv[3] : std::string(STARTPOS_FEN);
        Position pos;
        StateInfo root{};
        if (!pos.set_fen(fen, &root)) {
            std::cerr << "Invalid FEN: " << fen << "\n";
            return 1;
        }
        run_divide(pos, depth);
        return 0;
    }

    std::cerr << "Unknown command: " << cmd << "\n";
    return 1;
}
