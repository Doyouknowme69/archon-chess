#pragma once

#include "position.hpp"
#include "types.hpp"

#include <string>
#include <string_view>

namespace archon {

std::string square_to_string(Square s);
Square string_to_square(std::string_view s);

std::string move_to_uci(Move m);
Move uci_to_move(const Position& pos, std::string_view uci);

std::string move_to_san(const Position& pos, Move m);
Move san_to_move(const Position& pos, std::string_view san);

} // namespace archon
