#pragma once

#include <array>
#include <cstddef>
#include <cstdint>

namespace ogx::cpu::x86 {

enum class Gpr : uint8_t { Eax, Ecx, Edx, Ebx, Esp, Ebp, Esi, Edi };
enum class Segment : uint8_t { Es, Cs, Ss, Ds, Fs, Gs };

enum class X87Tag : uint8_t { Valid = 0U, Zero = 1U, Special = 2U, Empty = 3U };

/** Architectural x87 register-stack state.
 *  The stack is quantized to the x87 80-bit extended format after each
 *  architectural write. Arithmetic uses a host `long double` intermediate;
 *  complete bit-exact x87 exception/rounding semantics still require soft-float.
 */
struct X87State {
    std::array<long double, 8> registers{};
    std::array<X87Tag, 8> tags{
        X87Tag::Empty, X87Tag::Empty, X87Tag::Empty, X87Tag::Empty,
        X87Tag::Empty, X87Tag::Empty, X87Tag::Empty, X87Tag::Empty
    };
    uint8_t top = 0U;
    uint16_t controlWord = 0x037FU;
    uint16_t statusWord = 0U;
    uint16_t tagWord = 0xFFFFU;
    // Sticky x87 exception flags remain in statusWord. This flag records that
    // at least one currently-unmasked exception is pending for WAIT/#MF.
    bool pendingUnmaskedException = false;

    void Reset() noexcept {
        registers.fill(0.0L);
        tags.fill(X87Tag::Empty);
        top = 0U;
        controlWord = 0x037FU;
        statusWord = 0U;
        tagWord = 0xFFFFU;
        pendingUnmaskedException = false;
    }
};

namespace flag {
constexpr uint32_t Carry = 1U << 0U;
constexpr uint32_t Reserved = 1U << 1U;
constexpr uint32_t Parity = 1U << 2U;
constexpr uint32_t AuxiliaryCarry = 1U << 4U;
constexpr uint32_t Zero = 1U << 6U;
constexpr uint32_t Sign = 1U << 7U;
constexpr uint32_t Trap = 1U << 8U;
constexpr uint32_t InterruptEnable = 1U << 9U;
constexpr uint32_t Direction = 1U << 10U;
constexpr uint32_t Overflow = 1U << 11U;
constexpr uint32_t Arithmetic = Carry | Parity | AuxiliaryCarry | Zero | Sign | Overflow;
}  // namespace flag

/** Architectural state for the 32-bit x86 guest CPU.
 *  Xbox uses a largely flat 32-bit address model; segment bases are retained
 *  so the interpreter does not hard-code that assumption into memory access.
 */
struct CpuState {
    std::array<uint32_t, 8> gpr{};
    std::array<uint16_t, 6> segmentSelectors{};
    std::array<uint32_t, 6> segmentBases{};
    std::array<uint32_t, 6> segmentLimits{};
    uint32_t eip = 0;
    uint32_t eflags = flag::Reserved;
    bool halted = false;
    X87State x87{};

    void Reset(uint32_t entryPoint = 0, uint32_t stackPointer = 0) noexcept {
        gpr.fill(0);
        segmentSelectors.fill(0);
        segmentBases.fill(0);
        segmentLimits.fill(0xFFFFFFFFU);
        gpr[static_cast<size_t>(Gpr::Esp)] = stackPointer;
        eip = entryPoint;
        eflags = flag::Reserved;
        halted = false;
        x87.Reset();
    }

    uint32_t& Reg(Gpr index) noexcept { return gpr[static_cast<size_t>(index)]; }
    const uint32_t& Reg(Gpr index) const noexcept { return gpr[static_cast<size_t>(index)]; }
    bool TestFlag(uint32_t mask) const noexcept { return (eflags & mask) != 0U; }
};

}  // namespace ogx::cpu::x86
