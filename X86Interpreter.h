#pragma once

#include "CpuState.h"
#include "GuestMemory.h"

#include <cstdint>
#include <string>

namespace ogx::cpu::x86 {

enum class StepStatus : uint8_t {
    Executed,
    Halted,
    UnsupportedInstruction,
    InvalidOpcode,
    MemoryFault,
    DivideError,
    FpuExceptionPending
};

struct StepResult {
    StepStatus status = StepStatus::Executed;
    uint32_t instructionAddress = 0;
    uint8_t instructionLength = 0;
    std::string message;

    bool Ok() const noexcept {
        return status == StepStatus::Executed || status == StepStatus::Halted;
    }
};

/** Correctness-first 32-bit x86 interpreter subset through Stage 3F.
 * Implemented families and deliberate omissions are listed in the milestone docs.
 */
class X86Interpreter {
public:
    StepResult Step(CpuState& state, GuestMemory& memory) const;
    static const char* FeatureSummary() noexcept;
};

}  // namespace ogx::cpu::x86
