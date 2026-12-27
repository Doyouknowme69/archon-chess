#pragma once

#include "nnue.hpp"
#include "position.hpp"
#include "types.hpp"

namespace archon {

constexpr Score SCORE_NONE          = -32001;
constexpr Score SCORE_INFINITE      = 32000;
constexpr Score SCORE_MATE          = 31000;
constexpr Score SCORE_MATE_IN_MAX   = SCORE_MATE - MAX_PLY;
constexpr Score SCORE_MATED_IN_MAX  = -SCORE_MATE + MAX_PLY;
constexpr Score SCORE_TB_WIN        = 29000;
constexpr Score SCORE_TB_WIN_IN_MAX = SCORE_TB_WIN - MAX_PLY;
constexpr Score SCORE_TB_LOSS_IN_MAX = -SCORE_TB_WIN + MAX_PLY;
constexpr Score SCORE_DRAW          = 0;

constexpr Score mate_in(int ply) { return SCORE_MATE - ply; }
constexpr Score mated_in(int ply) { return -SCORE_MATE + ply; }
constexpr bool is_mate_score(Score s) {
    return s >= SCORE_MATE_IN_MAX || s <= SCORE_MATED_IN_MAX;
}
constexpr bool is_tb_score(Score s) {
    return (s >= SCORE_TB_WIN_IN_MAX && s < SCORE_MATE_IN_MAX) ||
           (s <= SCORE_TB_LOSS_IN_MAX && s > SCORE_MATED_IN_MAX);
}

inline Score score_to_tt(Score s, int ply) {
    if (s >= SCORE_TB_WIN_IN_MAX) return s + ply;
    if (s <= SCORE_TB_LOSS_IN_MAX) return s - ply;
    return s;
}

inline Score score_from_tt(Score s, int ply) {
    if (s >= SCORE_TB_WIN_IN_MAX) return s - ply;
    if (s <= SCORE_TB_LOSS_IN_MAX) return s + ply;
    return s;
}

// Piece values for SEE, MVV-LVA, and delta pruning.
constexpr int piece_value_see(PieceType pt) {
    constexpr int kVals[8] = {100, 320, 330, 500, 900, 20000, 0, 0};
    return kVals[static_cast<int>(pt)];
}

// PeSTO tapered evaluation tables (exposed for M3 NNUE bootstrapping).
namespace pesto {
extern const int kMgValue[6];
extern const int kEgValue[6];
extern const int kMgPst[6][64];
extern const int kEgPst[6][64];
extern const int kPhaseInc[6];
} // namespace pesto

namespace eval {

// Evaluates position from the side-to-move's perspective in centipawns.
// Uses active ARM NEON NNUE when enabled & loaded (with optional incremental accumulator),
// falling back automatically to PeSTO tapered HCE otherwise.
Score evaluate(const Position& pos, const nnue::Accumulator* acc = nullptr);

// Hand-crafted PeSTO + positional evaluation (always ignores NNUE).
Score evaluate_hce(const Position& pos);

// Pure PeSTO + material tapered score from White's perspective (ignoring extra terms).
int pesto_score_white(const Position& pos);

// Returns true if `c` has at least one non-pawn, non-king piece (zugzwang guard).
bool has_non_pawn_material(const Position& pos, Color c);

// Static Exchange Evaluation: returns true if capture/move achieves >= threshold centipawns.
bool see_ge(const Position& pos, Move m, int threshold);

// Computes WDL probabilities (per-mille, guaranteed W + D + L == 1000) from side-to-move view.
struct Wdl {
    int win = 0;
    int draw = 1000;
    int loss = 0;
};
Wdl score_to_wdl(Score score, int game_ply);

} // namespace eval

} // namespace archon
