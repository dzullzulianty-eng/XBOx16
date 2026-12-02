# OGX Mobile — Original Xbox Android Project

OGX Mobile is an Android ARM64 project being developed incrementally toward an Original Xbox emulator. The current source is **Stage 3F — x87 precision and deferred-exception foundation**. It contains a Java dashboard, Android game-library shell, native Vulkan/OpenGL ES diagnostic renderers and a correctness-first, explicitly incomplete subset of a 32-bit x86 interpreter. It is **not yet capable of booting or playing Xbox games**.

## Implemented milestones

### Stage 1 — Android foundation

- Java Android dashboard and game-library shell.
- Android Storage Access Framework import of user-selected ISO/XISO/XBE files as library references.
- C++20/JNI bridge for `arm64-v8a`.
- Vulkan capability query and OpenGL ES capability detection.

### Stage 2A/2B — Native renderers and offscreen resolution

- Vulkan renderer with Android surface, physical-device/queue checks, swapchain, render pass, shader modules, graphics pipeline and presentation.
- OpenGL ES 3.x renderer using EGL, GLSL compilation and presentation.
- Both backends render into an offscreen target before presenting to Android.
- OpenGL ES uses an RGBA8 texture-backed framebuffer and `glBlitFramebuffer`.
- Vulkan uses a device-local color image, framebuffer and `vkCmdBlitImage` to a transfer-destination swapchain image.
- Internal diagnostic resolutions range from 520p (924×520) through 4K UHD (3840×2160), subject to GPU and allocation limits.

### Stage 2C — Texture resources and shader/pipeline cache

- Both backends upload and sample a deterministic RGBA8 diagnostic texture.
- OpenGL ES uses a bounded 8 MiB texture residency cache with least-recently-used eviction.
- Vulkan uses a host-visible staging buffer, sampled RGBA8 image, image view, sampler and descriptor set.
- OpenGL program binaries are cached on drivers that expose a program-binary format, keyed by shader source and GL vendor/renderer/version.
- Vulkan graphics pipelines use a persistent `VkPipelineCache`, validated by vendor/device/driver identifiers and `pipelineCacheUUID`.

### Stage 2D — Adaptive performance foundation

- Shared steady-clock frame pacing with drift recovery.
- Optional dynamic resolution scaling using a moving average and hysteresis to avoid rapid oscillation.
- OpenGL ES resizes its offscreen texture and checks framebuffer completeness.
- Vulkan replaces only its offscreen render image/framebuffer when the adaptive resolution changes; it keeps the swapchain and pipeline.
- OGX-owned GPU allocation budget accounting, including Vulkan image allocation requirements.
- A thread-safe, byte-bounded texture upload staging queue with input validation and back-pressure.
- Android overlay reports available system RAM and OS thermal status where supported.
- Portable CMake tests cover the adaptive policy, allocation budget and upload queue.

### Stage 3A/3B — x86-32 interpreter and integer foundation

- Guest CPU state with eight 32-bit general-purpose registers, EIP, EFLAGS and segment base/limit state.
- Bounded little-endian guest memory with checked 8/16/32-bit accesses.
- Correctness-first interpreter for a documented integer instruction subset: MOV, LEA, ADD, OR, AND, SUB, XOR, CMP, TEST, INC, DEC, PUSH, POP, CALL, RET, JMP, conditional branches and HLT.
- ModRM/SIB 32-bit effective-address decoding, signed displacements, 8-bit high registers and 16-bit operand-size override.
- Arithmetic flag handling for CF, PF, AF, ZF, SF and OF.
- Group-2 `ROL`, `ROR`, `RCL`, `RCR`, `SHL/SAL`, `SHR` and `SAR` with immediate, one and CL counts for 8/16/32-bit operands; reserved `/6` is rejected.
- F6/F7 one-operand `MUL`, `IMUL`, `DIV` and `IDIV` for 8/16/32-bit operands, including implicit accumulator/high-half behavior.
- Divide-by-zero and quotient-overflow detection with guest-state preservation on faults.
- Explicit unsupported-instruction and memory-fault reporting; unsupported opcodes are never silently treated as NOP.
- Native CMake integration, Stage 3A regression tests and a separate Stage 3B extended-integer CPU suite.
- JNI diagnostics expose the feature summary and run a combined SHL/MUL/DIV guest micro-program.


### Stage 3C — x86 string instructions and REP engine

- Adds `MOVS` (`A4/A5`), `CMPS` (`A6/A7`), `STOS` (`AA/AB`), `LODS` (`AC/AD`) and `SCAS` (`AE/AF`) for byte, word and doubleword operands.
- Supports `REP`/`REPE` (`F3`) and `REPNE` (`F2`) using the 32-bit count register `ECX`.
- `MOVS`, `STOS` and `LODS` repeat while ECX is nonzero; `CMPS` and `SCAS` additionally stop according to ZF and the repeat prefix.
- Uses `ESI` and `EDI`, honors the Direction Flag for forward/backward index changes, and wraps index arithmetic at 32 bits.
- Source operands use DS by default or the encoded segment override. String destinations always use ES.
- Resolves segment base/limit and guest-memory bounds for every iteration. A faulting iteration does not partially update CPU registers or flags; previously completed REP iterations remain committed and EIP stays at the REP instruction so it can be restarted.
- Bounds each `Step()` call to 1024 REP iterations. When work remains, it returns `Executed` with EIP still at the instruction start and a message indicating that the same EIP must be stepped again. This provides a cooperative execution quantum for the future scheduler.
- Adds a native JNI micro-test for REP MOVSB and a dedicated Stage 3C host regression suite.

### Stage 3D — x86 bit, conditional, double-shift and IMUL extensions

- Adds register and immediate-index `BT`, `BTS`, `BTR` and `BTC`, including signed negative bit offsets for memory bit strings and checked segment/guest-memory address adjustment.
- Adds `BSF`, `BSR`, 32-bit `BSWAP`, all 16 `SETcc` conditions and 16/32-bit `CMOVcc` conditions.
- Adds `SHLD` and `SHRD` immediate-count and CL-count forms for 16/32-bit operands. Undefined oversized counts are explicitly rejected without mutating architectural state.
- Adds two-operand `0F AF` IMUL and three-operand `69`/`6B` IMUL, including sign extension of `imm8` and CF/OF overflow reporting.
- Shares the condition decoder across conditional branches, SETcc and CMOVcc. The test suite validates all condition codes against all combinations of CF/PF/ZF/SF/OF.
- Adds a Stage 3D JNI diagnostic micro-program and Settings self-test action. This is source integration only until an Android NDK build and on-device run are performed.


### Stage 3E — x87 FPU foundation

- Adds an eight-register x87 stack to guest CPU state, with logical ST(0)–ST(7) indexing, TOP, two-bit physical tag state, tag word, control word and status word.
- Initializes the x87 state to the architectural reset defaults (`FCW=037Fh`, empty register tags, `TOP=0`).
- Adds 32-bit, 64-bit and 80-bit extended-real memory conversion. The 80-bit extended format is explicitly encoded/decoded as a 64-bit significand plus sign/exponent word.
- Quantizes x87 stack writes to the binary80 extended representation. Arithmetic uses the host `long double` intermediate; deterministic soft-float rounding and full x87 precision-control semantics remain future work.
- Adds `FLD` m32/m64/m80, `FST` m32/m64, `FSTP` m32/m64/m80, `FLD ST(i)`, `FST ST(i)` and `FSTP ST(i)`.
- Adds basic memory and register forms of `FADD`, `FMUL`, `FSUB`, `FSUBR`, `FDIV`, `FDIVR`, plus `FADDP`, `FMULP`, `FSUBP`, `FSUBRP`, `FDIVP`, `FDIVRP`, `FCOM` and `FCOMP`.
- Adds `FLD1`, `FLDZ`, `FCHS`, `FABS`, `FTST`, `FNOP`, `FLDCW`, `FNSTCW`, `FNSTSW m16`, `FNSTSW AX`, `FNCLEX` and `FNINIT`.
- Tracks x87 invalid-operation, zero-divide and stack-fault status, compare condition bits C0/C1/C2/C3, TOP and tag-word updates. Masked divide by zero produces the expected infinity/indefinite result class; unmasked conditions set the x87 error-summary flag but #MF delivery is not yet connected to the guest exception system.
- Adds an Android Settings self-test that executes `FLD m32; FADD m32; FSTP m32; HLT` through JNI and verifies `2.5 + 1.25 = 3.75` plus balanced stack state.
- Adds a dedicated Stage 3E host suite covering memory forms, arithmetic operand order, stack copies/pops, compare classes, control/status instructions, stack overflow/underflow, divide-by-zero status and guest-memory faults.

### Stage 3F — x87 precision and exception foundation

- Implements x87 precision-control decoding for requested 24-bit, 53-bit and 64-bit significands, plus rounding-control modes: nearest-even, toward negative infinity, toward positive infinity and toward zero.
- Arithmetic results are rounded to the effective precision selected by the x87 control word. The implementation reports the host `long double` significand width and caps effective precision at that width; this is deliberately not described as a portable, bit-exact binary80 implementation.
- Adds denormal-operand detection for binary32/binary64 and extended80 loads, sticky precision/denormal/zero-divide/invalid/overflow/underflow flags, exception-summary recomputation when `FLDCW` unmasks a sticky exception, and pending-unmasked-exception state.
- Adds rounding-aware binary32/binary64 stores. Inexact stores set PE; tiny inexact results set UE; finite values outside the destination format set OE. An unmasked store exception suppresses the memory write and `FSTP` pop.
- Prevents arithmetic destination updates and stack push/pop completion when a newly raised exception is unmasked.
- Implements `FWAIT` pending-exception reporting and blocks subsequent waiting x87 instructions while an unmasked exception is pending. No-wait forms `FNSTCW`, `FNSTSW`, `FNCLEX` and `FNINIT` remain usable for status inspection/clearing.
- The interpreter surfaces `StepStatus::FpuExceptionPending` and holds EIP at the waiting instruction. Actual guest #MF vector delivery, exception priority arbitration and full restart/environment semantics remain unimplemented.
- Adds an Android Settings self-test that runs a precision-control micro-program through JNI and checks PC=24 nearest-even tie handling plus the PE flag.
- Adds a dedicated Stage 3F host suite for PC/RC modes, denormal operands, `FWAIT`, no-wait instructions, sticky-exception unmasking, and masked/unmasked store overflow/underflow.

## Important limits and terminology

- The adaptive controller measures the render iteration through `eglSwapBuffers` / Vulkan present submission completion. This is not GPU-only hardware timestamp telemetry.
- The memory ceiling is a conservative OGX-owned allocation policy, not exact VRAM or driver-wide memory telemetry. Integrated mobile Mali/Adreno GPUs commonly share system memory.
- The texture upload queue is staging/back-pressure infrastructure. Background asset decoding, asynchronous GPU streaming, mip streaming and game texture streaming are not yet implemented.
- The 520p–4K selector is an internal diagnostic render-target size. It is not a promise that an Xbox game will render or run at that resolution.
- The diagnostic triangle/texture proves only that a graphics backend can create a context/swapchain, render to an offscreen target, scale and present frames.
- Stage 3F is still only an x87 foundation subset. Control-word PC/RC behavior is approximated with host `long double` and capped by `std::numeric_limits<long double>::digits`; arithmetic is not bit-exact binary80 and host exponent range can affect extreme values. Transcendental operations, BCD, environment save/restore, full x87 exception priority, guest #MF vector delivery, and complete restart semantics are unavailable. MMX/SSE, 16-bit address-size mode, precise Pentium III behavior, paging, general exception/interrupt delivery and ARM64 JIT remain unavailable.
- No Xbox kernel compatibility, XBE execution, NV2A GPU emulation, Xbox Direct3D translation, MCPX audio emulation or Xbox game execution exists yet.

## Project configuration

- Package: `com.ogx.mobile`
- App label: `OGX Mobile`
- Minimum Android: API 29 (Android 10)
- Compile SDK: API 37
- Target SDK: API 35
- Native ABI: `arm64-v8a`
- Java language compatibility: 17
- Native code: C++20
- Android Gradle Plugin: 9.4.0
- Gradle: 9.6
- Android NDK: `30.0.16248370`
- CMake: 3.22.1 or newer

## Build APK

Install JDK 17 or newer compatible with the configured Android Gradle Plugin, Android SDK Platform 37, Build-Tools 36.0.0, NDK `30.0.16248370`, and CMake 3.22.1 or newer. Set `ANDROID_HOME` or add `sdk.dir` to a local-only `local.properties` file.

```sh
chmod +x gradlew
./gradlew assembleDebug
```

Expected APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Run portable Stage 2D and Stage 3A–3F tests

These tests do not need Android SDK/NDK or a graphics driver. They run the Stage 2D policy suite and CPU regression suites for Stage 3A through Stage 3F:

```sh
cmake -S app/src/main/cpp -B build-stage3f \
  -DOGX_BUILD_HOST_TESTS=ON -DCMAKE_BUILD_TYPE=Release
cmake --build build-stage3f --parallel
ctest --test-dir build-stage3f --output-on-failure
```

## Physical-device test

1. Install the debug APK.
2. Open Settings → Run Native Graphics Test.
3. Test Auto Detect, Vulkan and OpenGL ES separately.
4. Try DRS Off and DRS On at 520p and 1080p base resolutions.
5. Read FPS, frame duration, current internal resolution and OGX allocation accounting in the live status.
6. Open Settings → Experimental x86-32 CPU Core and run the CPU, extended-integer, string/REP, bit/conditional and x87 FPU precision/exception self-tests.
7. Repeat pause/resume and surface recreation on at least one Mali and one Adreno device.

A Vulkan loader being present does not prove a working Vulkan renderer can create and present a surface. OpenGL ES is the fallback where supported.

## Build/test honesty

The Stage 2D, Stage 3A, Stage 3B, Stage 3C, Stage 3D, Stage 3E and Stage 3F portable CMake suites passed with strict warnings under GCC 14.2 and Clang 17. All seven suites also passed an AddressSanitizer + UndefinedBehaviorSanitizer run. The Stage 3F x87 precision/exception executable contains 128 assertions; the updated Stage 3E regression executable contains 187 assertions. The Android JNI bridge, EGL/OpenGL ES renderer, Vulkan renderer and APK have **not** been compiled or device-tested in this environment because Android SDK/NDK variables and toolchains are unavailable here. Passing the CPU tests proves only the listed instruction cases; it does not prove complete x86 or Xbox compatibility.

See `docs/STAGE2D_ADAPTIVE_PERFORMANCE.md`, the Stage 3A–3F design notes and test reports under `docs/` for implementation scope, constraints and validation plans. Earlier milestone notes remain under `docs/`.

## Current milestone boundary

The interpreter is an embeddable core component and is not yet connected to the app's imported game files. The next CPU milestones must add x87 environment/transcendental coverage, MMX/SSE and missing integer/system behavior, then differential-test the interpreter before considering an ARM64 dynamic recompiler. Do not label a game playable based on this milestone.
