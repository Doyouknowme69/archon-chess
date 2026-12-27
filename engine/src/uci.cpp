#include "uci.hpp"

#include "eval.hpp"
#include "notation.hpp"
#include "perft.hpp"
#include "syzygy.hpp"

#include <atomic>
#include <cctype>
#include <iostream>
#include <sstream>
#include <string>
#include <thread>
#include <vector>

namespace archon {

namespace {

std::string to_lower(std::string s) {
    for (char& ch : s) ch = static_cast<char>(std::tolower(static_cast<unsigned char>(ch)));
    return s;
}

void print_uci_info(const PvLine& line, bool show_wdl) {
    std::cout << "info depth " << line.depth
              << " seldepth " << line.seldepth
              << " multipv " << line.multipv;
    if (is_mate_score(line.score)) {
        const int plies = (line.score > 0) ? (SCORE_MATE - line.score) : (SCORE_MATE + line.score);
        const int mate_moves = (plies + 1) / 2;
        std::cout << " score mate " << (line.score > 0 ? mate_moves : -mate_moves);
    } else {
        std::cout << " score cp " << line.score;
    }
    if (show_wdl) {
        std::cout << " wdl " << line.wdl.win << ' ' << line.wdl.draw << ' ' << line.wdl.loss;
    }
    std::cout << " nodes " << line.nodes
              << " nps " << line.nps
              << " hashfull " << line.hashfull
              << " time " << line.time_ms
              << " pv";
    for (const Move m : line.pv) {
        std::cout << ' ' << move_to_uci(m);
    }
    std::cout << std::endl;
}

} // namespace

void run_uci_loop() {
    ArchonEngine engine;
    std::string start_fen = std::string(STARTPOS_FEN);
    std::vector<std::string> history_uci;
    std::thread search_thread;
    std::atomic<bool> searching{false};

    auto join_search = [&]() {
        engine.stop();
        if (search_thread.joinable()) search_thread.join();
        searching.store(false);
    };

    std::string line;
    while (std::getline(std::cin, line)) {
        std::istringstream iss(line);
        std::string cmd;
        if (!(iss >> cmd)) continue;

        if (cmd == "uci") {
            std::cout << "id name ARCHON 1.0\n"
                      << "id author ARCHON Chess Team\n"
                      << "option name Hash type spin default 32 min 16 max 256\n"
                      << "option name Threads type spin default 2 min 1 max 8\n"
                      << "option name MultiPV type spin default 1 min 1 max 5\n"
                      << "option name UCI_ShowWDL type check default false\n"
                      << "option name UCI_LimitStrength type check default false\n"
                      << "option name UCI_Elo type spin default 1500 min 400 max 2800\n"
                      << "option name Move Overhead type spin default 50 min 0 max 5000\n"
                      << "option name ExpFile type string default <empty>\n"
                      << "option name UseExp type check default true\n"
                      << "option name UseNNUE type check default true\n"
                      << "option name EvalFile type string default <empty>\n"
                      << "option name SyzygyPath type string default <empty>\n"
                      << "option name SyzygyProbeDepth type spin default 1 min 1 max 10\n"
                      << "uciok" << std::endl;
        } else if (cmd == "isready") {
            std::cout << "readyok" << std::endl;
        } else if (cmd == "ucinewgame") {
            join_search();
            engine.new_game();
            start_fen = std::string(STARTPOS_FEN);
            history_uci.clear();
        } else if (cmd == "setoption") {
            std::string tok;
            std::string name;
            std::string value;
            bool in_name = false;
            bool in_val = false;
            while (iss >> tok) {
                if (tok == "name") { in_name = true; in_val = false; continue; }
                if (tok == "value") { in_val = true; in_name = false; continue; }
                if (in_name) {
                    if (!name.empty()) name.push_back(' ');
                    name += tok;
                } else if (in_val) {
                    if (!value.empty()) value.push_back(' ');
                    value += tok;
                }
            }
            const std::string lname = to_lower(name);
            SearchOptions opts = engine.options();
            if (lname == "hash") {
                opts.hash_mb = static_cast<size_t>(std::max(16, std::stoi(value)));
                engine.set_options(opts);
            } else if (lname == "threads") {
                opts.threads = std::stoi(value);
                engine.set_options(opts);
            } else if (lname == "multipv") {
                opts.multi_pv = std::stoi(value);
                engine.set_options(opts);
            } else if (lname == "uci_showwdl") {
                opts.show_wdl = (to_lower(value) == "true");
                engine.set_options(opts);
            } else if (lname == "uci_limitstrength") {
                opts.limit_strength = (to_lower(value) == "true");
                engine.set_options(opts);
            } else if (lname == "uci_elo") {
                opts.uci_elo = std::stoi(value);
                engine.set_options(opts);
            } else if (lname == "move overhead") {
                opts.move_overhead_ms = std::stoi(value);
                engine.set_options(opts);
            } else if (lname == "useexp") {
                opts.use_exp = (to_lower(value) == "true");
                engine.set_options(opts);
            } else if (lname == "usennue") {
                engine.set_use_nnue(to_lower(value) == "true");
            } else if (lname == "evalfile") {
                const bool ok = engine.load_nnue_file(value == "<empty>" ? "" : value);
                std::cout << "info string EvalFile " << (ok ? "loaded: " : "failed: ")
                          << engine.nnue_info() << std::endl;
            } else if (lname == "expfile") {
                if (value != "<empty>" && !value.empty()) {
                    engine.load_exp_file(value);
                }
            } else if (lname == "syzygypath") {
                engine.set_syzygy_path(value == "<empty>" ? "" : value);
            } else if (lname == "syzygyprobedepth") {
                opts.syzygy_probe_depth = std::stoi(value);
                engine.set_options(opts);
            }
        } else if (cmd == "position") {
            join_search();
            std::string tok;
            if (!(iss >> tok)) continue;
            if (tok == "startpos") {
                start_fen = std::string(STARTPOS_FEN);
                iss >> tok; // optional "moves"
            } else if (tok == "fen") {
                start_fen.clear();
                while (iss >> tok && tok != "moves") {
                    if (!start_fen.empty()) start_fen.push_back(' ');
                    start_fen += tok;
                }
            }
            history_uci.clear();
            if (tok == "moves") {
                while (iss >> tok) history_uci.push_back(tok);
            }
        } else if (cmd == "go") {
            join_search();
            SearchLimits limits;
            std::string tok;
            while (iss >> tok) {
                if (tok == "depth") iss >> limits.depth;
                else if (tok == "movetime") iss >> limits.movetime_ms;
                else if (tok == "nodes") iss >> limits.nodes;
                else if (tok == "wtime") iss >> limits.wtime;
                else if (tok == "btime") iss >> limits.btime;
                else if (tok == "winc") iss >> limits.winc;
                else if (tok == "binc") iss >> limits.binc;
                else if (tok == "movestogo") iss >> limits.movestogo;
                else if (tok == "mate") iss >> limits.mate;
                else if (tok == "infinite") limits.infinite = true;
                else if (tok == "searchmoves") {
                    Position pos;
                    std::vector<StateInfo> states;
                    SearchEngine::setup_position(pos, states, start_fen, history_uci);
                    while (iss >> tok) {
                        const Move m = uci_to_move(pos, tok);
                        if (!m.is_none()) limits.search_moves.push_back(m);
                    }
                }
            }

            const std::string fen_copy = start_fen;
            const std::vector<std::string> hist_copy = history_uci;
            const bool show_wdl = engine.options().show_wdl;
            searching.store(true);
            search_thread = std::thread([&engine, fen_copy, hist_copy, limits, show_wdl, &searching]() {
                const SearchResult res = engine.analyze(
                    fen_copy, hist_copy, limits,
                    [show_wdl](const PvLine& pv) { print_uci_info(pv, show_wdl); });
                std::cout << "bestmove " << move_to_uci(res.best_move);
                if (!res.ponder_move.is_none()) {
                    std::cout << " ponder " << move_to_uci(res.ponder_move);
                }
                std::cout << std::endl;
                searching.store(false);
            });
        } else if (cmd == "stop") {
            join_search();
        } else if (cmd == "eval") {
            Position pos;
            std::vector<StateInfo> states;
            if (SearchEngine::setup_position(pos, states, start_fen, history_uci)) {
                const Score s = eval::evaluate(pos);
                const auto wdl = eval::score_to_wdl(s, pos.game_ply());
                std::cout << "eval cp " << s << " wdl " << wdl.win << ' ' << wdl.draw << ' ' << wdl.loss << std::endl;
            }
        } else if (cmd == "perft") {
            int depth = 1;
            iss >> depth;
            Position pos;
            std::vector<StateInfo> states;
            if (SearchEngine::setup_position(pos, states, start_fen, history_uci)) {
                run_divide(pos, depth);
            }
        } else if (cmd == "quit") {
            join_search();
            break;
        }
    }

    join_search();
}

} // namespace archon
