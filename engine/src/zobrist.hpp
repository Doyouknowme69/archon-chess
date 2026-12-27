#pragma once

#include "types.hpp"

namespace archon::zobrist {

extern Key piece_sq[PIECE_NB][SQUARE_NB];
extern Key castling[16];
extern Key ep_file[8];
extern Key side;

void init();

} // namespace archon::zobrist
