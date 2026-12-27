#pragma once

#include "position.hpp"
#include "types.hpp"

namespace archon {

enum GenType : uint8_t {
    GEN_ALL,
    GEN_CAPTURES,
    GEN_QUIETS,
    GEN_EVASIONS
};

// Generates all pseudo-legal moves of the requested type.
void generate_moves(const Position& pos, GenType type, MoveList& out);

// Generates strictly legal moves (fast check/pin-aware filtering).
void generate_legal(const Position& pos, MoveList& out);

// Returns true if the side to move has at least one legal move.
bool has_legal_move(const Position& pos);

} // namespace archon
