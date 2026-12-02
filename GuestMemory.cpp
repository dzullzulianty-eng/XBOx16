#include "GuestMemory.h"

#include <cstring>
#include <limits>
#include <stdexcept>

namespace ogx::cpu::x86 {

GuestMemory::GuestMemory(uint32_t guestBase, size_t byteSize)
    : guestBase_(guestBase), bytes_(byteSize, 0U) {
    if (byteSize == 0U || byteSize > static_cast<size_t>(std::numeric_limits<uint32_t>::max())) {
        throw std::invalid_argument("GuestMemory size must be between 1 byte and 4 GiB - 1.");
    }
    const uint64_t end = static_cast<uint64_t>(guestBase_) + static_cast<uint64_t>(byteSize);
    if (end > (static_cast<uint64_t>(std::numeric_limits<uint32_t>::max()) + 1ULL)) {
        throw std::invalid_argument("GuestMemory range wraps the 32-bit guest address space.");
    }
}

bool GuestMemory::OffsetOf(uint32_t address, size_t length, size_t* offset) const noexcept {
    if (offset == nullptr || address < guestBase_) return false;
    const uint64_t relative = static_cast<uint64_t>(address) - guestBase_;
    if (relative > bytes_.size() || length > bytes_.size() - static_cast<size_t>(relative)) return false;
    *offset = static_cast<size_t>(relative);
    return true;
}

bool GuestMemory::Contains(uint32_t address, size_t length) const noexcept {
    size_t ignored = 0;
    return OffsetOf(address, length, &ignored);
}

bool GuestMemory::Read8(uint32_t address, uint8_t* value) const noexcept {
    size_t offset = 0;
    if (value == nullptr || !OffsetOf(address, 1U, &offset)) return false;
    *value = bytes_[offset];
    return true;
}

bool GuestMemory::Read16(uint32_t address, uint16_t* value) const noexcept {
    size_t offset = 0;
    if (value == nullptr || !OffsetOf(address, 2U, &offset)) return false;
    *value = static_cast<uint16_t>(bytes_[offset])
            | static_cast<uint16_t>(static_cast<uint16_t>(bytes_[offset + 1U]) << 8U);
    return true;
}

bool GuestMemory::Read32(uint32_t address, uint32_t* value) const noexcept {
    size_t offset = 0;
    if (value == nullptr || !OffsetOf(address, 4U, &offset)) return false;
    *value = static_cast<uint32_t>(bytes_[offset])
            | (static_cast<uint32_t>(bytes_[offset + 1U]) << 8U)
            | (static_cast<uint32_t>(bytes_[offset + 2U]) << 16U)
            | (static_cast<uint32_t>(bytes_[offset + 3U]) << 24U);
    return true;
}

bool GuestMemory::Write8(uint32_t address, uint8_t value) noexcept {
    size_t offset = 0;
    if (!OffsetOf(address, 1U, &offset)) return false;
    bytes_[offset] = value;
    return true;
}

bool GuestMemory::Write16(uint32_t address, uint16_t value) noexcept {
    size_t offset = 0;
    if (!OffsetOf(address, 2U, &offset)) return false;
    bytes_[offset] = static_cast<uint8_t>(value & 0xFFU);
    bytes_[offset + 1U] = static_cast<uint8_t>((value >> 8U) & 0xFFU);
    return true;
}

bool GuestMemory::Write32(uint32_t address, uint32_t value) noexcept {
    size_t offset = 0;
    if (!OffsetOf(address, 4U, &offset)) return false;
    bytes_[offset] = static_cast<uint8_t>(value & 0xFFU);
    bytes_[offset + 1U] = static_cast<uint8_t>((value >> 8U) & 0xFFU);
    bytes_[offset + 2U] = static_cast<uint8_t>((value >> 16U) & 0xFFU);
    bytes_[offset + 3U] = static_cast<uint8_t>((value >> 24U) & 0xFFU);
    return true;
}

bool GuestMemory::ReadBytes(uint32_t address, void* destination, size_t length) const noexcept {
    size_t offset = 0;
    if ((destination == nullptr && length != 0U) || !OffsetOf(address, length, &offset)) return false;
    if (length != 0U) std::memcpy(destination, bytes_.data() + offset, length);
    return true;
}

bool GuestMemory::WriteBytes(uint32_t address, const void* source, size_t length) noexcept {
    size_t offset = 0;
    if ((source == nullptr && length != 0U) || !OffsetOf(address, length, &offset)) return false;
    if (length != 0U) std::memcpy(bytes_.data() + offset, source, length);
    return true;
}

}  // namespace ogx::cpu::x86
