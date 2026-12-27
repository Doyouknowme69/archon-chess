#include "syzygy.hpp"

#include "bitboard.hpp"
#include "movegen.hpp"

#include <tbprobe.h>

#include <mutex>

namespace archon::syzygy {

namespace {

std::mutex g_init_mutex;
std::string g_path;

WdlResult convert_wdl(unsigned raw) {
    switch (raw) {
        case TB_LOSS:         return WdlResult::Loss;
        case TB_BLESSED_LOSS: return WdlResult::BlessedLoss;
        case TB_DRAW:         return WdlResult::Draw;
        case TB_CURSED_WIN:   return WdlResult::CursedWin;
        case TB_WIN:          return WdlResult::Win;
        default:              return WdlResult::Failed;
    }
}

PieceType convert_promo(unsigned raw) {
    switch (raw) {
        case TB_PROMOTES_QUEEN:  return QUEEN;
        case TB_PROMOTES_ROOK:   return ROOK;
        case TB_PROMOTES_BISHOP: return BISHOP;
        case TB_PROMOTES_KNIGHT: return KNIGHT;
        default:                 return NO_PIECE_TYPE;
    }
}

} // namespace

bool init(const std::string& path) {
    std::lock_guard<std::mutex> lock(g_init_mutex);
    if (path.empty() || path == "<empty>") {
        tb_free();
        g_path.clear();
        return true;
    }
    const bool ok = tb_init(path.c_str());
    g_path = ok ? path : "";
    return ok && TB_LARGEST > 0;
}

void free_tables() {
    std::lock_guard<std::mutex> lock(g_init_mutex);
    tb_free();
    g_path.clear();
}

unsigned max_pieces() {
    return TB_LARGEST;
}

bool is_active() {
    return TB_LARGEST > 0;
}

const std::string& current_path() {
    return g_path;
}

bool probe_wdl(const Position& pos, WdlResult& out_wdl) {
    if (TB_LARGEST == 0) return false;
    if (pos.castling_rights() != CASTLE_NONE || pos.halfmove_clock() != 0) return false;
    if (static_cast<unsigned>(popcount(pos.pieces())) > TB_LARGEST) return false;

    const unsigned ep = (pos.ep_square() == NO_SQ) ? 0U : static_cast<unsigned>(pos.ep_square());
    const unsigned res = tb_probe_wdl(
        pos.pieces(WHITE),
        pos.pieces(BLACK),
        pos.pieces(KING),
        pos.pieces(QUEEN),
        pos.pieces(ROOK),
        pos.pieces(BISHOP),
        pos.pieces(KNIGHT),
        pos.pieces(PAWN),
        pos.halfmove_clock(),
        pos.castling_rights(),
        ep,
        pos.side_to_move() == WHITE);

    if (res == TB_RESULT_FAILED) return false;
    out_wdl = convert_wdl(res);
    return out_wdl != WdlResult::Failed;
}

bool probe_root(const Position& pos, Move& out_move, WdlResult& out_wdl, unsigned& out_dtz) {
    if (TB_LARGEST == 0) return false;
    if (pos.castling_rights() != CASTLE_NONE) return false;
    if (static_cast<unsigned>(popcount(pos.pieces())) > TB_LARGEST) return false;

    const unsigned ep = (pos.ep_square() == NO_SQ) ? 0U : static_cast<unsigned>(pos.ep_square());
    const unsigned res = tb_probe_root(
        pos.pieces(WHITE),
        pos.pieces(BLACK),
        pos.pieces(KING),
        pos.pieces(QUEEN),
        pos.pieces(ROOK),
        pos.pieces(BISHOP),
        pos.pieces(KNIGHT),
        pos.pieces(PAWN),
        pos.halfmove_clock(),
        pos.castling_rights(),
        ep,
        pos.side_to_move() == WHITE,
        nullptr);

    if (res == TB_RESULT_FAILED || res == TB_RESULT_CHECKMATE || res == TB_RESULT_STALEMATE) {
        return false;
    }

    const Square from = static_cast<Square>(TB_GET_FROM(res));
    const Square to = static_cast<Square>(TB_GET_TO(res));
    const PieceType promo = convert_promo(TB_GET_PROMOTES(res));

    MoveList legal;
    generate_legal(pos, legal);
    for (const Move m : legal) {
        if (m.from() == from && m.to() == to) {
            if (m.is_promotion()) {
                if (m.promo_type() == promo) {
                    out_move = m;
                    break;
                }
            } else if (promo == NO_PIECE_TYPE) {
                out_move = m;
                break;
            }
        }
    }
    if (out_move.is_none()) return false;
    out_wdl = convert_wdl(TB_GET_WDL(res));
    out_dtz = TB_GET_DTZ(res);
    return true;
}

} // namespace archon::syzygy
