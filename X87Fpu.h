#pragma once

#include "CpuState.h"
#include "GuestMemory.h"

#include <cstdint>

namespace ogx::cpu::x86 {

enum class X87ExecStatus : uint8_t {
    Executed,
    UnsupportedInstruction,
    InvalidOpcode,
    MemoryFault,
    UnmaskedException
};

/** Execute the documented x87 subset after ModRM/address decoding.
 *  `isRegister` and `registerIndex` describe ModRM.mod == 3; otherwise
 *  `memoryAddress` points at the checked, segment-translated guest operand.
 *  The Stage 3F control-word precision/rounding model is bounded by the host
 *  long-double significand. This is not a deterministic software binary80 core.
 */
X87ExecStatus ExecuteX87(uint8_t opcode, uint8_t modrm,
                         bool isRegister, uint8_t registerIndex,
                         uint32_t memoryAddress, CpuState& state,
                         GuestMemory& memory) noexcept;

const char* X87FeatureSummary() noexcept;
const char* X87PrecisionModelSummary() noexcept;
bool X87InstructionIsNoWait(uint8_t opcode, uint8_t modrm, bool isRegister) noexcept;

}  // namespace ogx::cpu::x86
