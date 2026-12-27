#pragma once

#include <string>

namespace archon {

// Runs the full Milestone 2 Gate 2 verification suite.
bool run_gate2_tests();

// Runs deterministic fixed-depth benchmark (prints node signature and NPS).
int run_bench(int depth = 8, const std::string& nnue_path = "");

} // namespace archon
