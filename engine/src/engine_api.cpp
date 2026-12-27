#include "engine_api.hpp"

#include "bitboard.hpp"
#include "notation.hpp"
#include "syzygy.hpp"
#include "zobrist.hpp"

#include <cstring>
#include <sstream>

namespace archon {

namespace {

std::vector<std::string> split_moves(const char* moves_str) {
    std::vector<std::string> out;
    if (!moves_str || moves_str[0] == '\0') return out;
    std::istringstream iss(moves_str);
    std::string tok;
    while (iss >> tok) out.push_back(tok);
    return out;
}

} // namespace

ArchonEngine::ArchonEngine() {
    bitboards::init();
    zobrist::init();
    search_.bind_experience(&exp_);
    SearchOptions defaults;
    defaults.hash_mb = 32;
    defaults.threads = 2;
    defaults.multi_pv = 1;
    search_.set_options(defaults);
}

void ArchonEngine::new_game() {
    std::lock_guard<std::mutex> lock(config_mutex_);
    search_.clear_tt();
}

void ArchonEngine::set_options(const SearchOptions& opts) {
    std::lock_guard<std::mutex> lock(config_mutex_);
    search_.set_options(opts);
}

SearchOptions ArchonEngine::options() const {
    std::lock_guard<std::mutex> lock(config_mutex_);
    return search_.options();
}

SearchResult ArchonEngine::analyze(const std::string& fen,
                                   const std::vector<std::string>& history_uci,
                                   const SearchLimits& limits,
                                   InfoCallback on_info) {
    return search_.search(fen, history_uci, limits, std::move(on_info));
}

void ArchonEngine::stop() {
    search_.stop();
}

bool ArchonEngine::load_exp_file(const std::string& path) {
    exp_.set_path(path);
    return exp_.load(path);
}

bool ArchonEngine::save_exp_file(const std::string& path) {
    if (!path.empty()) exp_.set_path(path);
    return exp_.save(path);
}

size_t ArchonEngine::exp_entry_count() const {
    return exp_.size();
}

int ArchonEngine::teach_from_game(const std::string& start_fen,
                                  const std::vector<std::string>& moves_uci,
                                  Color side_to_learn,
                                  int drop_threshold_cp,
                                  int research_depth) {
    std::lock_guard<std::mutex> lock(config_mutex_);
    return search_.learn_from_game(start_fen, moves_uci, side_to_learn,
                                   drop_threshold_cp, research_depth);
}

bool ArchonEngine::set_syzygy_path(const std::string& path) {
    return syzygy::init(path);
}

unsigned ArchonEngine::syzygy_max_pieces() const {
    return syzygy::max_pieces();
}

bool ArchonEngine::load_nnue_file(const std::string& path) {
    std::lock_guard<std::mutex> lock(config_mutex_);
    if (path.empty() || path == "<empty>") {
        nnue::set_active_network(nullptr);
        nnue_.unload();
        return true;
    }
    nnue::Network tmp;
    if (!tmp.load_from_file(path)) return false;
    nnue::set_active_network(nullptr);
    nnue_ = std::move(tmp);
    nnue::set_active_network(&nnue_);
    nnue::set_use_nnue(true);
    search_.clear_tt();
    return true;
}

bool ArchonEngine::load_nnue_bytes(const uint8_t* data, size_t size, const std::string& label) {
    std::lock_guard<std::mutex> lock(config_mutex_);
    nnue::Network tmp;
    if (!tmp.load_from_memory(data, size, label)) return false;
    nnue::set_active_network(nullptr);
    nnue_ = std::move(tmp);
    nnue::set_active_network(&nnue_);
    nnue::set_use_nnue(true);
    search_.clear_tt();
    return true;
}

void ArchonEngine::set_use_nnue(bool enabled) {
    std::lock_guard<std::mutex> lock(config_mutex_);
    nnue::set_use_nnue(enabled);
    search_.clear_tt();
}

bool ArchonEngine::is_nnue_loaded() const {
    std::lock_guard<std::mutex> lock(config_mutex_);
    return nnue_.is_loaded();
}

std::string ArchonEngine::nnue_info() const {
    std::lock_guard<std::mutex> lock(config_mutex_);
    std::ostringstream oss;
    oss << "SIMD=" << nnue::Network::simd_name();
    if (nnue_.is_loaded()) {
        oss << " active=" << (nnue::use_nnue() ? "NNUE" : "HCE")
            << " src=" << nnue_.source_label()
            << " crc=" << std::hex << nnue_.crc32_value();
    } else {
        oss << " active=HCE (no .nnue loaded)";
    }
    return oss.str();
}

uint64_t ArchonEngine::benchmark_nps(int depth) {
    static constexpr const char* kBenchFens[] = {
        "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
        "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
        "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1",
        "r1bqk2r/pp2bppp/2n1pn2/3p4/2PP4/2N2NP1/PP2PPBP/R1BQK2R w KQkq - 2 7",
        "2rr3k/pp3pp1/1nnqbN1p/3pN3/2pP4/2P3Q1/PPB4P/R4RK1 w - - 0 1"
    };
    const SearchOptions prev = options();
    SearchOptions b = prev;
    b.threads = 1;
    b.multi_pv = 1;
    b.limit_strength = false;
    b.use_exp = false;
    set_options(b);
    new_game();

    uint64_t total_nodes = 0;
    int64_t total_ms = 0;
    for (const char* fen : kBenchFens) {
        SearchLimits lim;
        lim.depth = depth;
        const SearchResult res = analyze(fen, {}, lim);
        total_nodes += res.nodes;
        total_ms += res.time_ms;
    }
    set_options(prev);
    return total_ms > 0 ? (total_nodes * 1000ULL) / static_cast<uint64_t>(total_ms) : total_nodes;
}

} // namespace archon

using namespace archon;

extern "C" {

ArchonHandle archon_create(void) {
    return new ArchonEngine();
}

void archon_destroy(ArchonHandle handle) {
    delete static_cast<ArchonEngine*>(handle);
}

void archon_new_game(ArchonHandle handle) {
    if (!handle) return;
    static_cast<ArchonEngine*>(handle)->new_game();
}

void archon_set_option_int(ArchonHandle handle, const char* name, int value) {
    if (!handle || !name) return;
    auto* eng = static_cast<ArchonEngine*>(handle);
    SearchOptions opts = eng->options();
    if (std::strcmp(name, "Hash") == 0) opts.hash_mb = static_cast<size_t>(std::max(16, value));
    else if (std::strcmp(name, "Threads") == 0) opts.threads = value;
    else if (std::strcmp(name, "MultiPV") == 0) opts.multi_pv = value;
    else if (std::strcmp(name, "UCI_Elo") == 0) opts.uci_elo = value;
    else if (std::strcmp(name, "Move Overhead") == 0) opts.move_overhead_ms = value;
    else if (std::strcmp(name, "SyzygyProbeDepth") == 0) opts.syzygy_probe_depth = value;
    eng->set_options(opts);
}

void archon_set_option_bool(ArchonHandle handle, const char* name, int value) {
    if (!handle || !name) return;
    auto* eng = static_cast<ArchonEngine*>(handle);
    SearchOptions opts = eng->options();
    const bool b = (value != 0);
    if (std::strcmp(name, "UCI_ShowWDL") == 0) opts.show_wdl = b;
    else if (std::strcmp(name, "UCI_LimitStrength") == 0) opts.limit_strength = b;
    else if (std::strcmp(name, "UseExp") == 0) opts.use_exp = b;
    eng->set_options(opts);
}

int archon_set_syzygy_path(ArchonHandle handle, const char* path) {
    if (!handle) return 0;
    return static_cast<ArchonEngine*>(handle)->set_syzygy_path(path ? path : "") ? 1 : 0;
}

int archon_load_exp(ArchonHandle handle, const char* path) {
    if (!handle || !path) return 0;
    return static_cast<ArchonEngine*>(handle)->load_exp_file(path) ? 1 : 0;
}

int archon_save_exp(ArchonHandle handle, const char* path) {
    if (!handle || !path) return 0;
    return static_cast<ArchonEngine*>(handle)->save_exp_file(path) ? 1 : 0;
}

uint64_t archon_exp_count(ArchonHandle handle) {
    if (!handle) return 0;
    return static_cast<uint64_t>(static_cast<ArchonEngine*>(handle)->exp_entry_count());
}

int archon_teach_game(ArchonHandle handle,
                      const char* start_fen,
                      const char* moves_uci_space_sep,
                      int side_to_learn,
                      int drop_threshold_cp,
                      int research_depth) {
    if (!handle || !start_fen) return 0;
    return static_cast<ArchonEngine*>(handle)->teach_from_game(
        start_fen,
        split_moves(moves_uci_space_sep),
        side_to_learn == 0 ? WHITE : BLACK,
        drop_threshold_cp,
        research_depth);
}

void archon_search(ArchonHandle handle,
                   const char* fen,
                   const char* moves_uci_space_sep,
                   int depth,
                   int64_t movetime_ms,
                   int multipv,
                   ArchonInfoCallback cb,
                   void* user_data,
                   char* out_bestmove_buf,
                   int out_buf_size) {
    if (!handle || !fen) return;
    auto* eng = static_cast<ArchonEngine*>(handle);
    SearchOptions opts = eng->options();
    if (multipv >= 1 && multipv <= 5 && opts.multi_pv != multipv) {
        opts.multi_pv = multipv;
        eng->set_options(opts);
    }
    SearchLimits lim;
    lim.depth = depth;
    lim.movetime_ms = movetime_ms;
    lim.infinite = (depth <= 0 && movetime_ms <= 0);

    const SearchResult res = eng->analyze(
        fen,
        split_moves(moves_uci_space_sep),
        lim,
        [cb, user_data](const PvLine& pv) {
            if (!cb) return;
            std::string pv_str;
            for (size_t i = 0; i < pv.pv.size(); ++i) {
                if (i > 0) pv_str.push_back(' ');
                pv_str += move_to_uci(pv.pv[i]);
            }
            const bool mate = is_mate_score(pv.score);
            int mate_moves = 0;
            if (mate) {
                const int plies = (pv.score > 0) ? (SCORE_MATE - pv.score) : (SCORE_MATE + pv.score);
                mate_moves = (plies + 1) / 2;
                if (pv.score < 0) mate_moves = -mate_moves;
            }
            cb(pv.multipv, pv.depth, pv.seldepth, pv.score, mate ? 1 : 0, mate_moves,
               pv.wdl.win, pv.wdl.draw, pv.wdl.loss, pv.nodes, pv.nps, pv_str.c_str(), user_data);
        });

    if (out_bestmove_buf && out_buf_size > 0) {
        const std::string bm = move_to_uci(res.best_move);
        std::strncpy(out_bestmove_buf, bm.c_str(), static_cast<size_t>(out_buf_size - 1));
        out_bestmove_buf[out_buf_size - 1] = '\0';
    }
}

void archon_stop(ArchonHandle handle) {
    if (!handle) return;
    static_cast<ArchonEngine*>(handle)->stop();
}

uint64_t archon_benchmark_nps(ArchonHandle handle, int depth) {
    if (!handle) return 0;
    return static_cast<ArchonEngine*>(handle)->benchmark_nps(depth);
}

int archon_load_nnue_file(ArchonHandle handle, const char* path) {
    if (!handle || !path) return 0;
    return static_cast<ArchonEngine*>(handle)->load_nnue_file(path) ? 1 : 0;
}

int archon_load_nnue_bytes(ArchonHandle handle, const uint8_t* data, size_t len, const char* label) {
    if (!handle || !data || len == 0) return 0;
    return static_cast<ArchonEngine*>(handle)->load_nnue_bytes(data, len, label ? label : "<memory>") ? 1 : 0;
}

void archon_set_use_nnue(ArchonHandle handle, int enabled) {
    if (!handle) return;
    static_cast<ArchonEngine*>(handle)->set_use_nnue(enabled != 0);
}

int archon_is_nnue_loaded(ArchonHandle handle) {
    if (!handle) return 0;
    return static_cast<ArchonEngine*>(handle)->is_nnue_loaded() ? 1 : 0;
}

const char* archon_nnue_simd(void) {
    return nnue::Network::simd_name();
}

void archon_nnue_info(ArchonHandle handle, char* out_buf, int out_buf_size) {
    if (!handle || !out_buf || out_buf_size <= 0) return;
    const std::string info = static_cast<ArchonEngine*>(handle)->nnue_info();
    std::strncpy(out_buf, info.c_str(), static_cast<size_t>(out_buf_size - 1));
    out_buf[out_buf_size - 1] = '\0';
}

} // extern "C"
