#pragma once

#include <cstddef>
#include <cstdint>
#include <vector>

namespace ogx::cpu::x86 {

/** A bounded linear guest-physical/virtual memory window used by the CPU core.
 *  This is a testable Stage 3A memory substrate, not yet the Xbox full memory map.
 */
class GuestMemory {
public:
    GuestMemory(uint32_t guestBase, size_t byteSize);

    uint32_t Base() const noexcept { return guestBase_; }
    size_t Size() const noexcept { return bytes_.size(); }
    bool Contains(uint32_t address, size_t length = 1U) const noexcept;

    bool Read8(uint32_t address, uint8_t* value) const noexcept;
    bool Read16(uint32_t address, uint16_t* value) const noexcept;
    bool Read32(uint32_t address, uint32_t* value) const noexcept;
    bool Write8(uint32_t address, uint8_t value) noexcept;
    bool Write16(uint32_t address, uint16_t value) noexcept;
    bool Write32(uint32_t address, uint32_t value) noexcept;
    bool ReadBytes(uint32_t address, void* destination, size_t length) const noexcept;
    bool WriteBytes(uint32_t address, const void* source, size_t length) noexcept;

private:
    bool OffsetOf(uint32_t address, size_t length, size_t* offset) const noexcept;

    uint32_t guestBase_;
    std::vector<uint8_t> bytes_;
};

}  // namespace ogx::cpu::x86
