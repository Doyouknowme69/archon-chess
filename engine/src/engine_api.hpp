#pragma once

#include "experience.hpp"
#include "nnue.hpp"
#include "search.hpp"

#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

namespace archon {

// Thread-safe engine facade shared by archon-cli and Android JNI (libarchon.so).
class ArchonEngine {
public:
    ArchonEngine();

    void new_game();
    void set_options(const SearchOptions& opts);
    SearchOptions options() const;

    SearchResult analyze(const std::string& fen,
                         const std::vector<std::string>& history_uci,
                         const SearchLimits& limits,
                         InfoCallback on_info = nullptr);
    void stop();

    bool load_exp_file(const std::string& path);
    bool save_exp_file(const std::string& path);
    size_t exp_entry_count() const;
    int teach_from_game(const std::string& start_fen,
                        const std::vector<std::string>& moves_uci,
                        Color side_to_learn,
                        int drop_threshold_cp = 120,
                        int research_depth = 8);

    bool set_syzygy_path(const std::string& path);
    unsigned syzygy_max_pieces() const;

    bool load_nnue_file(const std::string& path);
    bool load_nnue_bytes(const uint8_t* data, size_t size, const std::string& label = "<memory>");
    void set_use_nnue(bool enabled);
    bool is_nnue_loaded() const;
    std::string nnue_info() const;
    const char* nnue_simd_name() const { return nnue::Network::simd_name(); }

    uint64_t benchmark_nps(int depth = 7);

private:
    mutable std::mutex config_mutex_;
    SearchEngine search_;
    ExperienceBook exp_;
    nnue::Network nnue_;
};

} // namespace archon

// Pure C ABI for clean JNI / FFI binding.
#ifdef __cplusplus
extern "C" {
#endif

typedef void* ArchonHandle;
typedef void (*ArchonInfoCallback)(int multipv,
                                   int depth,
                                   int seldepth,
                                   int score_cp,
                                   int is_mate,
                                   int mate_in_moves,
                                   int wdl_w,
                                   int wdl_d,
                                   int wdl_l,
                                   uint64_t nodes,
                                   uint64_t nps,
                                   const char* pv_uci,
                                   void* user_data);

ArchonHandle archon_create(void);
void archon_destroy(ArchonHandle handle);
void archon_new_game(ArchonHandle handle);
void archon_set_option_int(ArchonHandle handle, const char* name, int value);
void archon_set_option_bool(ArchonHandle handle, const char* name, int value);
int archon_set_syzygy_path(ArchonHandle handle, const char* path);
int archon_load_exp(ArchonHandle handle, const char* path);
int archon_save_exp(ArchonHandle handle, const char* path);
uint64_t archon_exp_count(ArchonHandle handle);
int archon_teach_game(ArchonHandle handle,
                      const char* start_fen,
                      const char* moves_uci_space_sep,
                      int side_to_learn,
                      int drop_threshold_cp,
                      int research_depth);
void archon_search(ArchonHandle handle,
                   const char* fen,
                   const char* moves_uci_space_sep,
                   int depth,
                   int64_t movetime_ms,
                   int multipv,
                   ArchonInfoCallback cb,
                   void* user_data,
                   char* out_bestmove_buf,
                   int out_buf_size);
void archon_stop(ArchonHandle handle);
uint64_t archon_benchmark_nps(ArchonHandle handle, int depth);
int archon_load_nnue_file(ArchonHandle handle, const char* path);
int archon_load_nnue_bytes(ArchonHandle handle, const uint8_t* data, size_t len, const char* label);
void archon_set_use_nnue(ArchonHandle handle, int enabled);
int archon_is_nnue_loaded(ArchonHandle handle);
const char* archon_nnue_simd(void);
void archon_nnue_info(ArchonHandle handle, char* out_buf, int out_buf_size);

#ifdef __cplusplus
}
#endif
