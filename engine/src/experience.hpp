#pragma once

#include "types.hpp"

#include <cstdint>
#include <shared_mutex>
#include <string>
#include <unordered_map>

namespace archon {

constexpr uint8_t EXP_FLAG_CORRECTION = 1 << 0;

struct ExpEntry {
    Key key = 0;
    uint16_t move_raw = 0;
    int16_t score = 0;
    uint8_t depth = 0;
    uint8_t flags = 0;
    uint16_t count = 1;

    Move move() const { return Move(move_raw); }
    bool is_correction() const { return (flags & EXP_FLAG_CORRECTION) != 0; }
};

class ExperienceBook {
public:
    ExperienceBook() = default;

    bool load(const std::string& path);
    bool save(const std::string& path) const;
    bool save() const;
    void clear();

    void set_path(const std::string& path);
    std::string path() const;

    bool probe(Key key, ExpEntry& out) const;
    void record(Key key, Move move, Score score, int depth, bool is_correction);
    size_t size() const;

    static uint32_t crc32(const uint8_t* data, size_t len);

private:
    mutable std::shared_mutex mutex_;
    std::unordered_map<Key, ExpEntry> table_;
    std::string file_path_;
};

} // namespace archon
