#pragma once

#include "bitboard.hpp"
#include "types.hpp"

#include <string>
#include <string_view>

namespace archon {

struct StateInfo {
    Key key = 0;
    Key pawn_key = 0;
    Bitboard checkers = 0;
    Bitboard blockers_for_king[COLOR_NB]{};
    Bitboard pinners[COLOR_NB]{};
    uint8_t castling = 0;
    Square ep_square = NO_SQ;
    bool ep_hashed = false;
    uint16_t halfmove_clock = 0;
    uint16_t plies_from_null = 0;
    Piece captured = NO_PIECE;
    StateInfo* previous = nullptr;
    DirtyPiece dirty{};
};

class Position {
public:
    Position();

    // Parses a FEN string into `root_state`. Returns false on invalid FEN.
    bool set_fen(std::string_view fen, StateInfo* root_state);
    void set_startpos(StateInfo* root_state);
    std::string to_fen() const;

    // Accessors
    Color side_to_move() const { return stm_; }
    Piece piece_on(Square s) const { return mailbox_[s]; }
    Bitboard pieces() const { return occupied_; }
    Bitboard pieces(Color c) const { return by_color_[c]; }
    Bitboard pieces(PieceType pt) const { return by_type_[pt]; }
    Bitboard pieces(Color c, PieceType pt) const { return by_color_[c] & by_type_[pt]; }
    Square king_sq(Color c) const { return king_sq_[c]; }
    uint8_t castling_rights() const { return st_->castling; }
    Square ep_square() const { return st_->ep_square; }
    uint16_t halfmove_clock() const { return st_->halfmove_clock; }
    uint16_t fullmove_number() const { return fullmove_; }
    int game_ply() const { return game_ply_; }
    Key key() const { return st_->key; }
    Key pawn_key() const { return st_->pawn_key; }
    Bitboard checkers() const { return st_->checkers; }
    bool in_check() const { return st_->checkers != 0; }
    Bitboard blockers_for_king(Color c) const { return st_->blockers_for_king[c]; }
    Bitboard pinners(Color c) const { return st_->pinners[c]; }
    const StateInfo* state() const { return st_; }
    StateInfo* mutable_state() { return st_; }

    // Attack & legality queries
    Bitboard attackers_to(Square s, Bitboard occ) const;
    Bitboard attackers_to(Square s, Color by, Bitboard occ) const;
    bool is_attacked(Square s, Color by, Bitboard occ) const;
    bool is_attacked(Square s, Color by) const { return is_attacked(s, by, occupied_); }

    bool is_pseudo_legal(Move m) const;
    bool is_legal(Move m) const;
    bool gives_check(Move m) const;

    // Make / unmake
    void make_move(Move m, StateInfo* new_st);
    void unmake_move(Move m);
    void make_null_move(StateInfo* new_st);
    void unmake_null_move();

    // Draw detection
    int repetition_count() const;
    bool is_repetition(int search_ply) const;
    bool is_threefold_repetition() const { return repetition_count() >= 3; }
    bool is_fifty_move() const { return st_->halfmove_clock >= 100; }
    bool is_insufficient_material() const;

    // Integrity verification for self-tests
    Key compute_key() const;
    Key compute_pawn_key() const;
    bool consistency_check() const;
    std::string pretty() const;

private:
    void clear();
    void put_piece(Piece p, Square s);
    void remove_piece(Square s);
    void move_piece(Square from, Square to);
    void update_check_info();
    bool has_legal_ep_pawn(Square ep_sq, Color stm) const;

    Bitboard by_type_[PIECE_TYPE_NB]{};
    Bitboard by_color_[COLOR_NB]{};
    Bitboard occupied_ = 0;
    Piece mailbox_[SQUARE_NB]{};
    Square king_sq_[COLOR_NB] = {NO_SQ, NO_SQ};
    Color stm_ = WHITE;
    uint16_t fullmove_ = 1;
    int game_ply_ = 0;
    StateInfo* st_ = nullptr;
};

} // namespace archon
