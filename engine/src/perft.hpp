#pragma once

#include "position.hpp"

#include <cstdint>
#include <string_view>

namespace archon {

struct PerftResult {
    uint64_t nodes = 0;
    double elapsed_sec = 0.0;
    uint64_t nps = 0;
};

uint64_t perft_nodes(Position& pos, int depth);
PerftResult run_perft(Position& pos, int depth);
PerftResult run_divide(Position& pos, int depth);

// Runs the complete Milestone 1 Gate 1 verification suite. Returns true if all match exactly.
bool run_perft_gate();

} // namespace archon
