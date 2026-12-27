#pragma once

#include <array>
#include <cstdint>
#include <string_view>

namespace archon {

using Bitboard = uint64_t;
using Key = uint64_t;
using Score = int32_t;

constexpr int MAX_PLY = 128;
constexpr int MAX_MOVES = 256;
constexpr int MAX_GAME_PLY = 1024;

enum Color : uint8_t {
    WHITE = 0,
    BLACK = 1,
    COLOR_NB = 2
};

constexpr Color operator~(Color c) {
    return static_cast<Color>(c ^ 1);
}

enum PieceType : uint8_t {
    PAWN = 0,
    KNIGHT = 1,
    BISHOP = 2,
    ROOK = 3,
    QUEEN = 4,
    KING = 5,
    PIECE_TYPE_NB = 6,
    NO_PIECE_TYPE = 7
};

enum Piece : uint8_t {
    W_PAWN = 0,
    W_KNIGHT = 1,
    W_BISHOP = 2,
    W_ROOK = 3,
    W_QUEEN = 4,
    W_KING = 5,
    B_PAWN = 6,
    B_KNIGHT = 7,
    B_BISHOP = 8,
    B_ROOK = 9,
    B_QUEEN = 10,
    B_KING = 11,
    NO_PIECE = 12,
    PIECE_NB = 12
};

constexpr Piece make_piece(Color c, PieceType pt) {
    return static_cast<Piece>(static_cast<int>(c) * 6 + static_cast<int>(pt));
}

constexpr Color piece_color(Piece p) {
    return static_cast<Color>(p >= B_PAWN);
}

constexpr PieceType piece_type(Piece p) {
    if (p == NO_PIECE) return NO_PIECE_TYPE;
    return static_cast<PieceType>(p % 6);
}

constexpr char piece_to_char(Piece p) {
    constexpr char kChars[] = "PNBRQKpnbrqk.";
    return kChars[static_cast<int>(p)];
}

constexpr char piece_type_char_upper(PieceType pt) {
    constexpr char kChars[] = "PNBRQK??";
    return kChars[static_cast<int>(pt)];
}

constexpr char piece_type_char_lower(PieceType pt) {
    constexpr char kChars[] = "pnbrqk??";
    return kChars[static_cast<int>(pt)];
}

constexpr Piece char_to_piece(char ch) {
    switch (ch) {
        case 'P': return W_PAWN;
        case 'N': return W_KNIGHT;
        case 'B': return W_BISHOP;
        case 'R': return W_ROOK;
        case 'Q': return W_QUEEN;
        case 'K': return W_KING;
        case 'p': return B_PAWN;
        case 'n': return B_KNIGHT;
        case 'b': return B_BISHOP;
        case 'r': return B_ROOK;
        case 'q': return B_QUEEN;
        case 'k': return B_KING;
        default:  return NO_PIECE;
    }
}

enum Square : uint8_t {
    SQ_A1 = 0,  SQ_B1, SQ_C1, SQ_D1, SQ_E1, SQ_F1, SQ_G1, SQ_H1,
    SQ_A2,      SQ_B2, SQ_C2, SQ_D2, SQ_E2, SQ_F2, SQ_G2, SQ_H2,
    SQ_A3,      SQ_B3, SQ_C3, SQ_D3, SQ_E3, SQ_F3, SQ_G3, SQ_H3,
    SQ_A4,      SQ_B4, SQ_C4, SQ_D4, SQ_E4, SQ_F4, SQ_G4, SQ_H4,
    SQ_A5,      SQ_B5, SQ_C5, SQ_D5, SQ_E5, SQ_F5, SQ_G5, SQ_H5,
    SQ_A6,      SQ_B6, SQ_C6, SQ_D6, SQ_E6, SQ_F6, SQ_G6, SQ_H6,
    SQ_A7,      SQ_B7, SQ_C7, SQ_D7, SQ_E7, SQ_F7, SQ_G7, SQ_H7,
    SQ_A8,      SQ_B8, SQ_C8, SQ_D8, SQ_E8, SQ_F8, SQ_G8, SQ_H8,
    NO_SQ = 64,
    SQUARE_NB = 64
};

constexpr int file_of(Square s) { return static_cast<int>(s) & 7; }
constexpr int rank_of(Square s) { return static_cast<int>(s) >> 3; }
constexpr Square make_square(int file, int rank) {
    return static_cast<Square>((rank << 3) | file);
}
constexpr bool is_valid_sq(int file, int rank) {
    return file >= 0 && file < 8 && rank >= 0 && rank < 8;
}
constexpr int relative_rank(Color c, Square s) {
    return c == WHITE ? rank_of(s) : (7 - rank_of(s));
}
constexpr Square flip_rank(Square s) {
    return static_cast<Square>(static_cast<int>(s) ^ 56);
}
constexpr bool is_light_square(Square s) {
    return ((file_of(s) + rank_of(s)) & 1) != 0;
}

enum CastleRights : uint8_t {
    CASTLE_NONE = 0,
    WHITE_OO    = 1 << 0,
    WHITE_OOO   = 1 << 1,
    BLACK_OO    = 1 << 2,
    BLACK_OOO   = 1 << 3,
    CASTLE_ALL  = 0x0F
};

// 16-bit packed Move:
// bits  0..5:  from square (0..63)
// bits  6..11: to square (0..63)
// bits 12..15: flag
//   bit 2 (0x4): capture (including en passant & capture promotions)
//   bit 3 (0x8): promotion (promo type = KNIGHT + (flag & 3))
enum MoveFlag : uint16_t {
    FLAG_QUIET           = 0,
    FLAG_DOUBLE_PUSH     = 1,
    FLAG_CASTLE_KING     = 2,
    FLAG_CASTLE_QUEEN    = 3,
    FLAG_CAPTURE         = 4,
    FLAG_EP_CAPTURE      = 5,
    FLAG_PROMO_N         = 8,
    FLAG_PROMO_B         = 9,
    FLAG_PROMO_R         = 10,
    FLAG_PROMO_Q         = 11,
    FLAG_CAP_PROMO_N     = 12,
    FLAG_CAP_PROMO_B     = 13,
    FLAG_CAP_PROMO_R     = 14,
    FLAG_CAP_PROMO_Q     = 15
};

class Move {
public:
    constexpr Move() = default;
    constexpr explicit Move(uint16_t raw) : data_(raw) {}
    constexpr Move(Square from, Square to, MoveFlag flag = FLAG_QUIET)
        : data_(static_cast<uint16_t>(
              (static_cast<uint16_t>(from)) |
              (static_cast<uint16_t>(to) << 6) |
              (static_cast<uint16_t>(flag) << 12))) {}

    static constexpr Move none() { return Move(0); }

    constexpr uint16_t raw() const { return data_; }
    constexpr Square from() const { return static_cast<Square>(data_ & 0x3FU); }
    constexpr Square to() const { return static_cast<Square>((data_ >> 6) & 0x3FU); }
    constexpr MoveFlag flag() const { return static_cast<MoveFlag>((data_ >> 12) & 0x0FU); }

    constexpr bool is_none() const { return data_ == 0; }
    constexpr bool is_capture() const { return (data_ & (0x4U << 12)) != 0; }
    constexpr bool is_promotion() const { return (data_ & (0x8U << 12)) != 0; }
    constexpr bool is_ep() const { return flag() == FLAG_EP_CAPTURE; }
    constexpr bool is_castle() const {
        return flag() == FLAG_CASTLE_KING || flag() == FLAG_CASTLE_QUEEN;
    }
    constexpr bool is_double_push() const { return flag() == FLAG_DOUBLE_PUSH; }
    constexpr PieceType promo_type() const {
        return is_promotion() ? static_cast<PieceType>(KNIGHT + (flag() & 3)) : NO_PIECE_TYPE;
    }

    constexpr bool operator==(const Move& other) const { return data_ == other.data_; }
    constexpr bool operator!=(const Move& other) const { return data_ != other.data_; }
    constexpr explicit operator bool() const { return data_ != 0; }

private:
    uint16_t data_ = 0;
};

constexpr Move MOVE_NONE = Move::none();

struct MoveList {
    std::array<Move, MAX_MOVES> moves{};
    int count = 0;

    constexpr void push_back(Move m) { moves[count++] = m; }
    constexpr void clear() { count = 0; }
    constexpr int size() const { return count; }
    constexpr bool empty() const { return count == 0; }
    constexpr Move operator[](int idx) const { return moves[idx]; }
    constexpr Move* begin() { return moves.data(); }
    constexpr Move* end() { return moves.data() + count; }
    constexpr const Move* begin() const { return moves.data(); }
    constexpr const Move* end() const { return moves.data() + count; }
};

inline constexpr std::string_view STARTPOS_FEN =
    "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

// Tracks up to 3 piece changes on a single ply for O(1) NNUE incremental updates (Milestone 3).
struct DirtyPiece {
    int dirty_num = 0;
    Piece piece[3] = {NO_PIECE, NO_PIECE, NO_PIECE};
    Square from[3] = {NO_SQ, NO_SQ, NO_SQ};
    Square to[3]   = {NO_SQ, NO_SQ, NO_SQ};

    void clear() { dirty_num = 0; }
    void add_change(Piece p, Square f, Square t) {
        piece[dirty_num] = p;
        from[dirty_num] = f;
        to[dirty_num] = t;
        ++dirty_num;
    }
};

} // namespace archon
