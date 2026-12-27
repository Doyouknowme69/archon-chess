#include "nnue.hpp"

#include "bitboard.hpp"

#include <algorithm>
#include <atomic>
#include <cstdio>
#include <cstring>
#include <vector>

#if defined(__ARM_NEON)
#include <arm_neon.h>
#endif

namespace archon::nnue {

namespace {

std::atomic<const Network*> g_active_net{nullptr};
std::atomic<bool> g_use_nnue{true};

#if !defined(__ARM_NEON)
int64_t screlu_dot_scalar(const int16_t* stm_acc,
                          const int16_t* nstm_acc,
                          const int16_t* weights) {
    int64_t total = 0;
    for (uint32_t i = 0; i < HIDDEN_SIZE; ++i) {
        const int64_t v = std::clamp<int64_t>(stm_acc[i], 0, QA);
        total += (v * v) * static_cast<int64_t>(weights[i]);
    }
    for (uint32_t i = 0; i < HIDDEN_SIZE; ++i) {
        const int64_t v = std::clamp<int64_t>(nstm_acc[i], 0, QA);
        total += (v * v) * static_cast<int64_t>(weights[HIDDEN_SIZE + i]);
    }
    return total;
}
#endif

#if defined(__ARM_NEON)
// Baseline ARMv8-A NEON (asimd ONLY — NO dotprod / i8mm / sve).
// Fast chunked path: requires |w| <= 127 so v*w fits int16_t (<= 32,385);
// flushes int32x4_t every 64 lanes into int64_t (max 64 * 255^2 * 127 = 528M << INT32_MAX).
int64_t screlu_dot_neon_fast(const int16_t* stm_acc,
                             const int16_t* nstm_acc,
                             const int16_t* weights) {
    const int16x8_t v_zero = vdupq_n_s16(0);
    const int16x8_t v_qa   = vdupq_n_s16(static_cast<int16_t>(QA));
    int64_t total = 0;

    auto process_half = [&](const int16_t* acc, const int16_t* w) {
        // 512 lanes = 8 chunks of 64 lanes (8 * 8 int16x8_t vectors).
        for (uint32_t chunk = 0; chunk < HIDDEN_SIZE; chunk += 64) {
            int32x4_t sum_lo = vdupq_n_s32(0);
            int32x4_t sum_hi = vdupq_n_s32(0);
            for (uint32_t i = 0; i < 64; i += 8) {
                const int16x8_t a = vld1q_s16(acc + chunk + i);
                const int16x8_t c = vminq_s16(vmaxq_s16(a, v_zero), v_qa);
                const int16x8_t wi = vld1q_s16(w + chunk + i);
                const int16x8_t cw = vmulq_s16(c, wi);
                sum_lo = vmlal_s16(sum_lo, vget_low_s16(cw), vget_low_s16(c));
                sum_hi = vmlal_high_s16(sum_hi, cw, c);
            }
            const int32x4_t s = vaddq_s32(sum_lo, sum_hi);
            total += static_cast<int64_t>(vaddvq_s32(s));
        }
    };

    process_half(stm_acc, weights);
    process_half(nstm_acc, weights + HIDDEN_SIZE);
    return total;
}

// Wide fallback NEON path for arbitrary int16_t output weights (|w| > 127).
int64_t screlu_dot_neon_wide(const int16_t* stm_acc,
                             const int16_t* nstm_acc,
                             const int16_t* weights) {
    const int16x8_t v_zero = vdupq_n_s16(0);
    const int16x8_t v_qa   = vdupq_n_s16(static_cast<int16_t>(QA));
    int64x2_t acc64 = vdupq_n_s64(0);

    auto process_half = [&](const int16_t* acc, const int16_t* w) {
        for (uint32_t i = 0; i < HIDDEN_SIZE; i += 8) {
            const int16x8_t a = vld1q_s16(acc + i);
            const int16x8_t c = vminq_s16(vmaxq_s16(a, v_zero), v_qa);
            const int16x8_t wi = vld1q_s16(w + i);

            const int32x4_t sq_lo = vmull_s16(vget_low_s16(c), vget_low_s16(c));
            const int32x4_t sq_hi = vmull_high_s16(c, c);
            const int32x4_t w_lo  = vmovl_s16(vget_low_s16(wi));
            const int32x4_t w_hi  = vmovl_high_s16(wi);

            acc64 = vmlal_s32(acc64, vget_low_s32(sq_lo), vget_low_s32(w_lo));
            acc64 = vmlal_high_s32(acc64, sq_lo, w_lo);
            acc64 = vmlal_s32(acc64, vget_low_s32(sq_hi), vget_low_s32(w_hi));
            acc64 = vmlal_high_s32(acc64, sq_hi, w_hi);
        }
    };

    process_half(stm_acc, weights);
    process_half(nstm_acc, weights + HIDDEN_SIZE);
    return vgetq_lane_s64(acc64, 0) + vgetq_lane_s64(acc64, 1);
}

inline void vec_add_i16(int16_t* dst, const int16_t* src) {
    for (uint32_t i = 0; i < HIDDEN_SIZE; i += 8) {
        vst1q_s16(dst + i, vaddq_s16(vld1q_s16(dst + i), vld1q_s16(src + i)));
    }
}

inline void vec_sub_i16(int16_t* dst, const int16_t* src) {
    for (uint32_t i = 0; i < HIDDEN_SIZE; i += 8) {
        vst1q_s16(dst + i, vsubq_s16(vld1q_s16(dst + i), vld1q_s16(src + i)));
    }
}

inline void vec_add_sub_i16(int16_t* dst, const int16_t* prev,
                            const int16_t* add_w, const int16_t* sub_w) {
    for (uint32_t i = 0; i < HIDDEN_SIZE; i += 8) {
        int16x8_t v = vld1q_s16(prev + i);
        v = vaddq_s16(v, vld1q_s16(add_w + i));
        v = vsubq_s16(v, vld1q_s16(sub_w + i));
        vst1q_s16(dst + i, v);
    }
}
#else
inline void vec_add_i16(int16_t* dst, const int16_t* src) {
    for (uint32_t i = 0; i < HIDDEN_SIZE; ++i) dst[i] = static_cast<int16_t>(dst[i] + src[i]);
}
inline void vec_sub_i16(int16_t* dst, const int16_t* src) {
    for (uint32_t i = 0; i < HIDDEN_SIZE; ++i) dst[i] = static_cast<int16_t>(dst[i] - src[i]);
}
inline void vec_add_sub_i16(int16_t* dst, const int16_t* prev,
                            const int16_t* add_w, const int16_t* sub_w) {
    for (uint32_t i = 0; i < HIDDEN_SIZE; ++i) {
        dst[i] = static_cast<int16_t>(prev[i] + add_w[i] - sub_w[i]);
    }
}
#endif

} // namespace

void set_active_network(const Network* net) {
    g_active_net.store(net, std::memory_order_release);
}

const Network* active_network() {
    return g_active_net.load(std::memory_order_acquire);
}

void set_use_nnue(bool enabled) {
    g_use_nnue.store(enabled, std::memory_order_release);
}

bool use_nnue() {
    return g_use_nnue.load(std::memory_order_acquire);
}

const char* Network::simd_name() {
#if defined(__ARM_NEON)
    return "NEON asimd";
#else
    return "Scalar";
#endif
}

uint32_t Network::crc32(const uint8_t* data, size_t len) {
    uint32_t crc = 0xFFFFFFFFU;
    for (size_t i = 0; i < len; ++i) {
        crc ^= static_cast<uint32_t>(data[i]);
        for (int b = 0; b < 8; ++b) {
            const uint32_t mask = -(crc & 1U);
            crc = (crc >> 1) ^ (0xEDB88320U & mask);
        }
    }
    return ~crc;
}

void Network::unload() {
    loaded_ = false;
    crc32_ = 0;
    label_.clear();
}

bool Network::load_from_file(const std::string& path) {
    FILE* f = std::fopen(path.c_str(), "rb");
    if (!f) return false;
    std::fseek(f, 0, SEEK_END);
    const long fsize = std::ftell(f);
    std::fseek(f, 0, SEEK_SET);
    if (fsize != static_cast<long>(EXPECTED_FILE_SIZE)) {
        std::fclose(f);
        return false;
    }
    std::vector<uint8_t> buf(static_cast<size_t>(fsize));
    const size_t nread = std::fread(buf.data(), 1, buf.size(), f);
    std::fclose(f);
    if (nread != buf.size()) return false;
    return load_from_memory(buf.data(), buf.size(), path);
}

bool Network::load_from_memory(const uint8_t* data, size_t size, const std::string& label) {
    if (!data || size != EXPECTED_FILE_SIZE) return false;

    FileHeader hdr{};
    std::memcpy(&hdr, data, sizeof(hdr));
    if (std::memcmp(hdr.magic, "ARCH", 4) != 0) return false;
    if (hdr.version != FORMAT_VERSION) return false;
    if (hdr.input_size != INPUT_SIZE || hdr.hidden_size != HIDDEN_SIZE ||
        hdr.num_buckets != OUTPUT_BUCKETS) {
        return false;
    }
    if (hdr.qa != static_cast<uint32_t>(QA) || hdr.qb != static_cast<uint32_t>(QB) ||
        hdr.scale != static_cast<uint32_t>(SCALE)) {
        return false;
    }

    const uint8_t* body = data + sizeof(FileHeader);
    const size_t body_bytes = size - sizeof(FileHeader);
    const uint32_t calc_crc = crc32(body, body_bytes);
    if (calc_crc != hdr.crc32) return false;

    size_t off = 0;
    const size_t ft_w_bytes = ft_weights_.size() * sizeof(int16_t);
    const size_t ft_b_bytes = ft_bias_.size() * sizeof(int16_t);
    const size_t out_w_bytes = out_weights_.size() * sizeof(int16_t);
    const size_t out_b_bytes = out_bias_.size() * sizeof(int16_t);

    std::memcpy(ft_weights_.data(), body + off, ft_w_bytes);  off += ft_w_bytes;
    std::memcpy(ft_bias_.data(),    body + off, ft_b_bytes);  off += ft_b_bytes;
    std::memcpy(out_weights_.data(),body + off, out_w_bytes); off += out_w_bytes;
    std::memcpy(out_bias_.data(),   body + off, out_b_bytes); off += out_b_bytes;

    bool fits = true;
    for (int16_t w : out_weights_) {
        if (w > 127 || w < -127) {
            fits = false;
            break;
        }
    }
    out_weights_fit_i16_prod_ = fits;
    crc32_ = calc_crc;
    label_ = label;
    loaded_ = true;
    return true;
}

void Network::refresh_accumulator(const Position& pos, Accumulator& acc) const {
    std::memcpy(acc.values[WHITE], ft_bias_.data(), HIDDEN_SIZE * sizeof(int16_t));
    std::memcpy(acc.values[BLACK], ft_bias_.data(), HIDDEN_SIZE * sizeof(int16_t));

    Bitboard occ = pos.pieces();
    while (occ) {
        const Square sq = pop_lsb(occ);
        const Piece p = pos.piece_on(sq);
        const int wf = feature_index(WHITE, p, sq);
        const int bf = feature_index(BLACK, p, sq);
        vec_add_i16(acc.values[WHITE], &ft_weights_[static_cast<size_t>(wf) * HIDDEN_SIZE]);
        vec_add_i16(acc.values[BLACK], &ft_weights_[static_cast<size_t>(bf) * HIDDEN_SIZE]);
    }
    acc.computed[WHITE] = true;
    acc.computed[BLACK] = true;
}

void Network::update_accumulator(const Accumulator& prev, const DirtyPiece& dirty, Accumulator& out) const {
    for (int ci = 0; ci < COLOR_NB; ++ci) {
        const auto persp = static_cast<Color>(ci);
        int16_t* dst = out.values[ci];
        const int16_t* src = prev.values[ci];

        // Fast fused path for single quiet piece move (most common case).
        if (dirty.dirty_num == 1 && dirty.from[0] != NO_SQ && dirty.to[0] != NO_SQ) {
            const int sub_f = feature_index(persp, dirty.piece[0], dirty.from[0]);
            const int add_f = feature_index(persp, dirty.piece[0], dirty.to[0]);
            vec_add_sub_i16(dst, src,
                            &ft_weights_[static_cast<size_t>(add_f) * HIDDEN_SIZE],
                            &ft_weights_[static_cast<size_t>(sub_f) * HIDDEN_SIZE]);
            out.computed[ci] = true;
            continue;
        }

        std::memcpy(dst, src, HIDDEN_SIZE * sizeof(int16_t));
        for (int i = 0; i < dirty.dirty_num; ++i) {
            if (dirty.from[i] != NO_SQ) {
                const int sub_f = feature_index(persp, dirty.piece[i], dirty.from[i]);
                vec_sub_i16(dst, &ft_weights_[static_cast<size_t>(sub_f) * HIDDEN_SIZE]);
            }
            if (dirty.to[i] != NO_SQ) {
                const int add_f = feature_index(persp, dirty.piece[i], dirty.to[i]);
                vec_add_i16(dst, &ft_weights_[static_cast<size_t>(add_f) * HIDDEN_SIZE]);
            }
        }
        out.computed[ci] = true;
    }
}

int64_t Network::screlu_dot_neon_or_scalar(const int16_t* stm_acc,
                                           const int16_t* nstm_acc,
                                           const int16_t* weights) const {
#if defined(__ARM_NEON)
    if (out_weights_fit_i16_prod_) {
        return screlu_dot_neon_fast(stm_acc, nstm_acc, weights);
    }
    return screlu_dot_neon_wide(stm_acc, nstm_acc, weights);
#else
    return screlu_dot_scalar(stm_acc, nstm_acc, weights);
#endif
}

Score Network::evaluate(const Position& pos, const Accumulator& acc) const {
    const Color stm = pos.side_to_move();
    const Color nstm = ~stm;
    const int bucket = output_bucket(pos);
    const int16_t* w = &out_weights_[static_cast<size_t>(bucket) * HIDDEN_SIZE * 2];

    const int64_t total = screlu_dot_neon_or_scalar(acc.values[stm], acc.values[nstm], w);
    const int64_t eval_raw = (total / QA) + static_cast<int64_t>(out_bias_[bucket]);
    const int64_t scaled = (eval_raw * SCALE) / (QA * QB);
    return static_cast<Score>(std::clamp<int64_t>(scaled, -28000, 28000));
}

Score Network::evaluate_refresh(const Position& pos) const {
    Accumulator acc;
    refresh_accumulator(pos, acc);
    return evaluate(pos, acc);
}

} // namespace archon::nnue
