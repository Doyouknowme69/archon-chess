#include "experience.hpp"

#include <algorithm>
#include <cstdio>
#include <cstring>
#include <mutex>
#include <unistd.h>
#include <vector>

namespace archon {

namespace {

constexpr uint8_t kMagic[4] = {'A', 'E', 'X', 'P'};
constexpr uint32_t kVersion = 1;

struct ExpHeader {
    uint8_t magic[4];
    uint32_t version;
    uint32_t count;
    uint32_t crc;
};
static_assert(sizeof(ExpHeader) == 16, "ExpHeader must be 16 bytes");
static_assert(sizeof(ExpEntry) == 16, "ExpEntry must be 16 bytes");

} // namespace

uint32_t ExperienceBook::crc32(const uint8_t* data, size_t len) {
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

void ExperienceBook::set_path(const std::string& path) {
    std::unique_lock<std::shared_mutex> lock(mutex_);
    file_path_ = path;
}

std::string ExperienceBook::path() const {
    std::shared_lock<std::shared_mutex> lock(mutex_);
    return file_path_;
}

void ExperienceBook::clear() {
    std::unique_lock<std::shared_mutex> lock(mutex_);
    table_.clear();
}

size_t ExperienceBook::size() const {
    std::shared_lock<std::shared_mutex> lock(mutex_);
    return table_.size();
}

bool ExperienceBook::probe(Key key, ExpEntry& out) const {
    std::shared_lock<std::shared_mutex> lock(mutex_);
    const auto it = table_.find(key);
    if (it == table_.end()) return false;
    out = it->second;
    return true;
}

void ExperienceBook::record(Key key, Move move, Score score, int depth, bool is_correction) {
    if (move.is_none()) return;
    std::unique_lock<std::shared_mutex> lock(mutex_);
    auto it = table_.find(key);
    const int16_t clamped_score = static_cast<int16_t>(std::clamp(score, -32000, 32000));
    const uint8_t clamped_depth = static_cast<uint8_t>(std::clamp(depth, 0, 255));
    const uint8_t new_flags = is_correction ? EXP_FLAG_CORRECTION : 0;

    if (it == table_.end()) {
        ExpEntry entry;
        entry.key = key;
        entry.move_raw = move.raw();
        entry.score = clamped_score;
        entry.depth = clamped_depth;
        entry.flags = new_flags;
        entry.count = 1;
        table_.emplace(key, entry);
        return;
    }

    ExpEntry& cur = it->second;
    if (cur.count < 65535U) ++cur.count;

    const bool replace =
        (is_correction && !cur.is_correction()) ||
        (clamped_depth > cur.depth) ||
        (clamped_depth == cur.depth && is_correction && cur.move_raw != move.raw());
    if (replace) {
        cur.move_raw = move.raw();
        cur.score = clamped_score;
        cur.depth = clamped_depth;
        cur.flags = static_cast<uint8_t>(cur.flags | new_flags);
    }
}

bool ExperienceBook::load(const std::string& path) {
    FILE* f = std::fopen(path.c_str(), "rb");
    if (!f) return false;

    ExpHeader header{};
    if (std::fread(&header, sizeof(header), 1, f) != 1) {
        std::fclose(f);
        return false;
    }
    if (std::memcmp(header.magic, kMagic, 4) != 0 || header.version != kVersion) {
        std::fclose(f);
        return false;
    }
    if (header.count > 2000000U) {
        std::fclose(f);
        return false;
    }

    std::vector<ExpEntry> entries(header.count);
    if (header.count > 0) {
        if (std::fread(entries.data(), sizeof(ExpEntry), header.count, f) != header.count) {
            std::fclose(f);
            return false;
        }
    }
    std::fclose(f);

    const uint32_t expected_crc = crc32(
        reinterpret_cast<const uint8_t*>(entries.data()),
        entries.size() * sizeof(ExpEntry));
    if (expected_crc != header.crc) {
        return false;
    }

    std::unique_lock<std::shared_mutex> lock(mutex_);
    table_.clear();
    table_.reserve(entries.size());
    for (const auto& e : entries) {
        table_[e.key] = e;
    }
    file_path_ = path;
    return true;
}

bool ExperienceBook::save() const {
    const std::string p = path();
    if (p.empty()) return false;
    return save(p);
}

bool ExperienceBook::save(const std::string& path) const {
    if (path.empty()) return false;

    std::vector<ExpEntry> entries;
    {
        std::shared_lock<std::shared_mutex> lock(mutex_);
        entries.reserve(table_.size());
        for (const auto& kv : table_) {
            entries.push_back(kv.second);
        }
    }

    ExpHeader header{};
    std::memcpy(header.magic, kMagic, 4);
    header.version = kVersion;
    header.count = static_cast<uint32_t>(entries.size());
    header.crc = crc32(
        reinterpret_cast<const uint8_t*>(entries.data()),
        entries.size() * sizeof(ExpEntry));

    const std::string tmp_path = path + ".tmp";
    FILE* f = std::fopen(tmp_path.c_str(), "wb");
    if (!f) return false;

    bool ok = (std::fwrite(&header, sizeof(header), 1, f) == 1);
    if (ok && !entries.empty()) {
        ok = (std::fwrite(entries.data(), sizeof(ExpEntry), entries.size(), f) == entries.size());
    }
    if (ok) ok = (std::fflush(f) == 0);
    if (ok) ok = (::fsync(fileno(f)) == 0);
    if (std::fclose(f) != 0) ok = false;

    if (!ok) {
        std::remove(tmp_path.c_str());
        return false;
    }
    if (std::rename(tmp_path.c_str(), path.c_str()) != 0) {
        std::remove(tmp_path.c_str());
        return false;
    }
    return true;
}

} // namespace archon
