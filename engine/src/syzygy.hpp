#pragma once

#include "position.hpp"
#include "types.hpp"

#include <string>

namespace archon::syzygy {

enum class WdlResult : int {
    Failed      = -1,
    Loss        = 0,
    BlessedLoss = 1,
    Draw        = 2,
    CursedWin   = 3,
    Win         = 4
};

// Initializes Fathom from `path`. Empty/non-existent path clears tables cleanly.
bool init(const std::string& path);
void free_tables();

unsigned max_pieces();
bool is_active();
const std::string& current_path();

// Thread-safe interior WDL probe (returns false when unavailable or > TB_LARGEST).
bool probe_wdl(const Position& pos, WdlResult& out_wdl);

// Root-only DTZ/WDL probe (call before spawning SMP helper threads).
bool probe_root(const Position& pos, Move& out_move, WdlResult& out_wdl, unsigned& out_dtz);

} // namespace archon::syzygy
