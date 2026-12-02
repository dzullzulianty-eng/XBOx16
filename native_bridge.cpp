#include <jni.h>
#include <android/asset_manager.h>
#include <android/asset_manager_jni.h>
#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <vulkan/vulkan.h>

#include "graphics/RendererTypes.h"
#include "emulator/cpu/x86/X86Interpreter.h"
#include "emulator/cpu/x86/X87Fpu.h"

#include <algorithm>
#include <array>
#include <bit>
#include <atomic>
#include <cstdint>
#include <cstring>
#include <cmath>
#include <exception>
#include <memory>
#include <mutex>
#include <string>
#include <thread>
#include <utility>
#include <vector>

namespace {

constexpr const char* kLogTag = "OGXNativeBridge";

jstring ToJavaString(JNIEnv* env, const std::string& value) {
    return env->NewStringUTF(value.c_str());
}

struct RenderSession {
    std::atomic<bool> stopRequested{false};
    std::thread worker;
    std::mutex statusMutex;
    std::string status = "STARTING | Preparing native renderer…";
};

std::mutex gSessionMutex;
std::shared_ptr<RenderSession> gSession;
std::mutex gLastStatusMutex;
std::string gLastStatus = "IDLE | No active render test.";

void SetLastStatus(const std::string& value) {
    std::lock_guard<std::mutex> lock(gLastStatusMutex);
    gLastStatus = value;
}

void SetSessionStatus(const std::shared_ptr<RenderSession>& session, const std::string& value) {
    {
        std::lock_guard<std::mutex> lock(session->statusMutex);
        session->status = value;
    }
    SetLastStatus(value);
    __android_log_print(ANDROID_LOG_INFO, kLogTag, "%s", value.c_str());
}

bool LoadSpirvAsset(AAssetManager* manager,
                    const char* assetName,
                    std::vector<uint32_t>* output,
                    std::string* error) {
    if (manager == nullptr) {
        *error = "Android AssetManager is unavailable.";
        return false;
    }

    AAsset* asset = AAssetManager_open(manager, assetName, AASSET_MODE_BUFFER);
    if (asset == nullptr) {
        *error = std::string("Shader asset not found: ") + assetName;
        return false;
    }

    const off_t length = AAsset_getLength(asset);
    if (length <= 0 || (length % static_cast<off_t>(sizeof(uint32_t))) != 0) {
        AAsset_close(asset);
        *error = std::string("Invalid SPIR-V file length: ") + assetName;
        return false;
    }

    output->resize(static_cast<size_t>(length) / sizeof(uint32_t));
    const int64_t bytesRead = AAsset_read(asset, output->data(), static_cast<size_t>(length));
    AAsset_close(asset);
    if (bytesRead != length) {
        output->clear();
        *error = std::string("Failed to read complete SPIR-V file: ") + assetName;
        return false;
    }
    if (output->empty() || output->front() != 0x07230203U) {
        output->clear();
        *error = std::string("SPIR-V magic validation failed: ") + assetName;
        return false;
    }
    return true;
}

void StopCurrentSession() {
    std::shared_ptr<RenderSession> oldSession;
    {
        std::lock_guard<std::mutex> lock(gSessionMutex);
        oldSession = gSession;
        if (oldSession) oldSession->stopRequested.store(true, std::memory_order_release);
    }
    if (oldSession && oldSession->worker.joinable()) {
        oldSession->worker.join();
    }
    {
        std::lock_guard<std::mutex> lock(gSessionMutex);
        if (gSession == oldSession) gSession.reset();
    }
    SetLastStatus("STOPPED | Renderer session closed.");
}

}  // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_ogx_mobile_NativeBridge_nativeGetBuildInfo(JNIEnv* env, jclass) {
    return ToJavaString(env,
        "OGX Native Bridge | C++20 | ARM64 build target | Stage 3F\n"
        "Graphics foundation plus x86-32 integer/string/bit/conditional operations and x87 precision/exception foundations. Full binary80 soft-float, complete #MF vector delivery, MMX/SSE, JIT, Xbox kernel, NV2A and game boot are not implemented.");
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_ogx_mobile_NativeBridge_nativeGetCpuCoreInfo(JNIEnv* env, jclass) {
    return ToJavaString(env, std::string(ogx::cpu::x86::X86Interpreter::FeatureSummary())
            + "\n" + ogx::cpu::x86::X87FeatureSummary()
            + "\n" + ogx::cpu::x86::X87PrecisionModelSummary());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_ogx_mobile_NativeBridge_nativeRunCpuCoreSelfTest(JNIEnv* env, jclass) {
    using ogx::cpu::x86::CpuState;
    using ogx::cpu::x86::GuestMemory;
    using ogx::cpu::x86::Gpr;
    using ogx::cpu::x86::StepStatus;
    using ogx::cpu::x86::X86Interpreter;

    try {
        GuestMemory memory(0x1000U, 0x200U);
        constexpr std::array<uint8_t, 11> program = {
            0xB8U, 0x07U, 0x00U, 0x00U, 0x00U,  // mov eax, 7
            0x05U, 0x05U, 0x00U, 0x00U, 0x00U,  // add eax, 5
            0xF4U                                // hlt
        };
        if (!memory.WriteBytes(0x1000U, program.data(), program.size())) {
            return ToJavaString(env, "FAIL | Could not install x86 self-test program into guest memory.");
        }
        CpuState state;
        state.Reset(0x1000U, 0x11F0U);
        X86Interpreter interpreter;
        const auto mov = interpreter.Step(state, memory);
        const auto add = interpreter.Step(state, memory);
        const auto hlt = interpreter.Step(state, memory);
        const bool passed = mov.status == StepStatus::Executed
                && add.status == StepStatus::Executed
                && hlt.status == StepStatus::Halted
                && state.halted
                && state.Reg(Gpr::Eax) == 12U
                && state.eip == 0x100BU;
        return ToJavaString(env, passed
                ? "PASS | Native x86 interpreter executed MOV EAX,7; ADD EAX,5; HLT. EAX=12."
                : "FAIL | Native x86 interpreter micro-program returned an unexpected state.");
    } catch (const std::exception& error) {
        return ToJavaString(env, std::string("FAIL | x86 self-test exception: ") + error.what());
    } catch (...) {
        return ToJavaString(env, "FAIL | Unknown x86 interpreter self-test failure.");
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_ogx_mobile_NativeBridge_nativeRunCpuExtendedSelfTest(JNIEnv* env, jclass) {
    using ogx::cpu::x86::CpuState;
    using ogx::cpu::x86::GuestMemory;
    using ogx::cpu::x86::Gpr;
    using ogx::cpu::x86::StepStatus;
    using ogx::cpu::x86::X86Interpreter;

    try {
        GuestMemory memory(0x1000U, 0x400U);
        // MOV EAX,7; MOV EBX,5; SHL EAX,1; MUL EBX;
        // MOV EBX,10; DIV EBX; HLT. Expected EAX=7, EDX=0.
        constexpr std::array<uint8_t, 23> program = {
            0xB8U, 0x07U, 0x00U, 0x00U, 0x00U,
            0xBBU, 0x05U, 0x00U, 0x00U, 0x00U,
            0xC1U, 0xE0U, 0x01U,
            0xF7U, 0xE3U,
            0xBBU, 0x0AU, 0x00U, 0x00U, 0x00U,
            0xF7U, 0xF3U,
            0xF4U
        };
        if (!memory.WriteBytes(0x1000U, program.data(), program.size())) {
            return ToJavaString(env, "FAIL | Could not install extended x86 program into guest memory.");
        }

        CpuState state;
        state.Reset(0x1000U, 0x13F0U);
        X86Interpreter interpreter;
        StepStatus lastStatus = StepStatus::Executed;
        unsigned executed = 0;
        for (; executed < 16U; ++executed) {
            const auto step = interpreter.Step(state, memory);
            lastStatus = step.status;
            if (step.status == StepStatus::Halted) break;
            if (step.status != StepStatus::Executed) {
                return ToJavaString(env, std::string("FAIL | Extended x86 guest program stopped: ") + step.message);
            }
        }
        const bool passed = lastStatus == StepStatus::Halted
                && state.halted
                && state.Reg(Gpr::Eax) == 7U
                && state.Reg(Gpr::Edx) == 0U
                && state.eip == 0x1017U;
        return ToJavaString(env, passed
                ? "PASS | SHL + MUL + DIV executed in the native x86 interpreter. EAX=7, EDX=0."
                : "FAIL | Extended x86 program returned an unexpected CPU state.");
    } catch (const std::exception& error) {
        return ToJavaString(env, std::string("FAIL | Extended x86 self-test exception: ") + error.what());
    } catch (...) {
        return ToJavaString(env, "FAIL | Unknown extended x86 interpreter self-test failure.");
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_ogx_mobile_NativeBridge_nativeGetVulkanDeviceInfo(JNIEnv* env, jclass) {
    VkApplicationInfo appInfo{};
    appInfo.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
    appInfo.pApplicationName = "OGX Mobile Capability Query";
    appInfo.apiVersion = VK_API_VERSION_1_0;

    const char* extensions[] = {
        VK_KHR_SURFACE_EXTENSION_NAME,
        VK_KHR_ANDROID_SURFACE_EXTENSION_NAME
    };
    VkInstanceCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    createInfo.pApplicationInfo = &appInfo;
    createInfo.enabledExtensionCount = 2;
    createInfo.ppEnabledExtensionNames = extensions;

    VkInstance instance = VK_NULL_HANDLE;
    VkResult createResult = vkCreateInstance(&createInfo, nullptr, &instance);
    if (createResult != VK_SUCCESS) {
        return ToJavaString(env, std::string("Vulkan loader detected, but vkCreateInstance failed: ")
                + std::to_string(static_cast<int>(createResult)));
    }

    uint32_t count = 0;
    VkResult result = vkEnumeratePhysicalDevices(instance, &count, nullptr);
    if (result != VK_SUCCESS || count == 0) {
        vkDestroyInstance(instance, nullptr);
        return ToJavaString(env, result == VK_SUCCESS
                ? "Vulkan instance created, but no physical device was enumerated."
                : "Vulkan physical device enumeration failed.");
    }

    std::vector<VkPhysicalDevice> devices(count);
    result = vkEnumeratePhysicalDevices(instance, &count, devices.data());
    if (result != VK_SUCCESS) {
        vkDestroyInstance(instance, nullptr);
        return ToJavaString(env, "Vulkan device list query failed.");
    }

    std::string report = "Vulkan physical devices: " + std::to_string(count);
    for (uint32_t i = 0; i < count; ++i) {
        VkPhysicalDeviceProperties properties{};
        vkGetPhysicalDeviceProperties(devices[i], &properties);
        report += "\n" + std::to_string(i + 1) + ". " + properties.deviceName
                + " | API " + std::to_string(VK_VERSION_MAJOR(properties.apiVersion))
                + "." + std::to_string(VK_VERSION_MINOR(properties.apiVersion));
    }
    vkDestroyInstance(instance, nullptr);
    return ToJavaString(env, report);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_ogx_mobile_NativeBridge_nativeRunCpuStringSelfTest(JNIEnv* env, jclass) {
    using ogx::cpu::x86::CpuState;
    using ogx::cpu::x86::GuestMemory;
    using ogx::cpu::x86::Gpr;
    using ogx::cpu::x86::Segment;
    using ogx::cpu::x86::StepStatus;
    using ogx::cpu::x86::X86Interpreter;

    try {
        GuestMemory memory(0x1000U, 0x3000U);
        // REP MOVSB copies three bytes from DS:ESI to ES:EDI, then HLT.
        constexpr std::array<uint8_t, 3> program = {0xF3U, 0xA4U, 0xF4U};
        constexpr std::array<uint8_t, 3> source = {0x12U, 0x34U, 0x56U};
        if (!memory.WriteBytes(0x1000U, program.data(), program.size())
                || !memory.WriteBytes(0x1200U, source.data(), source.size())) {
            return ToJavaString(env, "FAIL | Could not install string instruction self-test program/data.");
        }

        CpuState state;
        state.Reset(0x1000U, 0x3FF0U);
        state.segmentBases[static_cast<size_t>(Segment::Ds)] = 0x1000U;
        state.segmentBases[static_cast<size_t>(Segment::Es)] = 0x1000U;
        state.Reg(Gpr::Esi) = 0x200U;
        state.Reg(Gpr::Edi) = 0x400U;
        state.Reg(Gpr::Ecx) = 3U;

        X86Interpreter interpreter;
        const auto rep = interpreter.Step(state, memory);
        const auto hlt = interpreter.Step(state, memory);
        std::array<uint8_t, 3> destination{};
        const bool readDestination = memory.ReadBytes(0x1400U, destination.data(), destination.size());
        const bool passed = rep.status == StepStatus::Executed
                && hlt.status == StepStatus::Halted
                && state.halted
                && state.Reg(Gpr::Ecx) == 0U
                && state.Reg(Gpr::Esi) == 0x203U
                && state.Reg(Gpr::Edi) == 0x403U
                && readDestination
                && destination == source;
        return ToJavaString(env, passed
                ? "PASS | REP MOVSB copied 3 bytes through the native x86 interpreter; ECX=0."
                : "FAIL | REP MOVSB self-test returned an unexpected CPU or memory state.");
    } catch (const std::exception& error) {
        return ToJavaString(env, std::string("FAIL | x86 string self-test exception: ") + error.what());
    } catch (...) {
        return ToJavaString(env, "FAIL | Unknown x86 string self-test failure.");
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_ogx_mobile_NativeBridge_nativeRunCpuBitOpsSelfTest(JNIEnv* env, jclass) {
    using ogx::cpu::x86::CpuState;
    using ogx::cpu::x86::GuestMemory;
    using ogx::cpu::x86::Gpr;
    using ogx::cpu::x86::StepStatus;
    using ogx::cpu::x86::X86Interpreter;

    try {
        GuestMemory memory(0x1000U, 0x1000U);
        // MOV EAX,80h; MOV ECX,7; BTS EAX,ECX; BSF EBX,EAX; BSWAP EAX; HLT.
        constexpr std::array<uint8_t, 19> program = {
            0xB8U, 0x80U, 0x00U, 0x00U, 0x00U,
            0xB9U, 0x07U, 0x00U, 0x00U, 0x00U,
            0x0FU, 0xABU, 0xC8U,
            0x0FU, 0xBCU, 0xD8U,
            0x0FU, 0xC8U,
            0xF4U
        };
        if (!memory.WriteBytes(0x1000U, program.data(), program.size())) {
            return ToJavaString(env, "FAIL | Could not install Stage 3D bit-operation guest program.");
        }

        CpuState state;
        state.Reset(0x1000U, 0x1FF0U);
        X86Interpreter interpreter;
        StepStatus lastStatus = StepStatus::Executed;
        unsigned executed = 0U;
        for (; executed < 8U; ++executed) {
            const auto step = interpreter.Step(state, memory);
            lastStatus = step.status;
            if (step.status == StepStatus::Halted) break;
            if (step.status != StepStatus::Executed) {
                return ToJavaString(env, std::string("FAIL | Stage 3D guest program stopped: ") + step.message);
            }
        }
        const bool passed = lastStatus == StepStatus::Halted && state.halted
                && state.Reg(Gpr::Eax) == 0x80000000U
                && state.Reg(Gpr::Ebx) == 7U
                && state.TestFlag(ogx::cpu::x86::flag::Carry)
                && state.eip == 0x1013U;
        return ToJavaString(env, passed
                ? "PASS | BTS + BSF + BSWAP executed in native x86 interpreter. EAX=80000000h, EBX=7."
                : "FAIL | Stage 3D bit-operation program returned an unexpected CPU state.");
    } catch (const std::exception& error) {
        return ToJavaString(env, std::string("FAIL | Stage 3D CPU self-test exception: ") + error.what());
    } catch (...) {
        return ToJavaString(env, "FAIL | Unknown Stage 3D CPU self-test failure.");
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_ogx_mobile_NativeBridge_nativeRunCpuX87SelfTest(JNIEnv* env, jclass) {
    using ogx::cpu::x86::CpuState;
    using ogx::cpu::x86::GuestMemory;
    using ogx::cpu::x86::StepStatus;
    using ogx::cpu::x86::X86Interpreter;

    try {
        GuestMemory memory(0x1000U, 0x3000U);
        // FLD dword [2000h]; FADD dword [2004h]; FSTP dword [2008h]; HLT.
        constexpr std::array<uint8_t, 19> program = {
            0xD9U, 0x05U, 0x00U, 0x20U, 0x00U, 0x00U,
            0xD8U, 0x05U, 0x04U, 0x20U, 0x00U, 0x00U,
            0xD9U, 0x1DU, 0x08U, 0x20U, 0x00U, 0x00U,
            0xF4U
        };
        const uint32_t twoPointFive = std::bit_cast<uint32_t>(2.5F);
        const uint32_t onePointTwoFive = std::bit_cast<uint32_t>(1.25F);
        if (!memory.WriteBytes(0x1000U, program.data(), program.size())
                || !memory.Write32(0x2000U, twoPointFive)
                || !memory.Write32(0x2004U, onePointTwoFive)) {
            return ToJavaString(env, "FAIL | Could not install x87 self-test program or operands.");
        }

        CpuState state;
        state.Reset(0x1000U, 0x3FF0U);
        X86Interpreter interpreter;
        StepStatus last = StepStatus::Executed;
        for (unsigned i = 0; i < 4U; ++i) {
            const auto result = interpreter.Step(state, memory);
            last = result.status;
            if (result.status != StepStatus::Executed && result.status != StepStatus::Halted) {
                return ToJavaString(env, std::string("FAIL | x87 guest test stopped: ") + result.message);
            }
        }
        uint32_t storedBits = 0U;
        const bool readResult = memory.Read32(0x2008U, &storedBits);
        const uint32_t expectedBits = std::bit_cast<uint32_t>(3.75F);
        const bool passed = last == StepStatus::Halted && state.halted && readResult
                && storedBits == expectedBits && state.x87.top == 0U
                && state.x87.tagWord == 0xFFFFU;
        return ToJavaString(env, passed
                ? "PASS | x87 FLD + FADD + FSTP executed natively. 2.5 + 1.25 = 3.75; stack balanced."
                : "FAIL | x87 guest program returned an unexpected result or stack state.");
    } catch (const std::exception& error) {
        return ToJavaString(env, std::string("FAIL | x87 self-test exception: ") + error.what());
    } catch (...) {
        return ToJavaString(env, "FAIL | Unknown x87 self-test failure.");
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_ogx_mobile_NativeBridge_nativeRunCpuX87PrecisionSelfTest(JNIEnv* env, jclass) {
    using ogx::cpu::x86::CpuState;
    using ogx::cpu::x86::GuestMemory;
    using ogx::cpu::x86::StepStatus;
    using ogx::cpu::x86::X86Interpreter;

    try {
        GuestMemory memory(0x1000U, 0x3000U);
        // FLDCW PC=24/nearest; FLD1; FADD m32 [2004] with exact half-ULP;
        // FSTP m32 [2008]; HLT. Nearest-even must retain 1.0 and set PE.
        constexpr std::array<uint8_t, 21> program = {
            0xD9U, 0x2DU, 0x00U, 0x20U, 0x00U, 0x00U,
            0xD9U, 0xE8U,
            0xD8U, 0x05U, 0x04U, 0x20U, 0x00U, 0x00U,
            0xD9U, 0x1DU, 0x08U, 0x20U, 0x00U, 0x00U,
            0xF4U
        };
        const uint32_t halfwayUlp = std::bit_cast<uint32_t>(std::ldexp(1.0F, -24));
        if (!memory.WriteBytes(0x1000U, program.data(), program.size())
                || !memory.Write16(0x2000U, 0x007FU)
                || !memory.Write32(0x2004U, halfwayUlp)) {
            return ToJavaString(env, "FAIL | Could not install x87 precision test program or operands.");
        }

        CpuState state;
        state.Reset(0x1000U, 0x3FF0U);
        X86Interpreter interpreter;
        StepStatus last = StepStatus::Executed;
        for (unsigned i = 0; i < 5U; ++i) {
            const auto result = interpreter.Step(state, memory);
            last = result.status;
            if (result.status != StepStatus::Executed && result.status != StepStatus::Halted) {
                return ToJavaString(env, std::string("FAIL | x87 precision guest program stopped: ") + result.message);
            }
        }
        uint32_t storedBits = 0U;
        const bool readResult = memory.Read32(0x2008U, &storedBits);
        const bool passed = last == StepStatus::Halted && state.halted && readResult
                && storedBits == std::bit_cast<uint32_t>(1.0F)
                && (state.x87.statusWord & (1U << 5U)) != 0U
                && state.x87.top == 0U;
        return ToJavaString(env, passed
                ? std::string("PASS | x87 PC=24, round-nearest-even produced 1.0 from a halfway sum and set PE. ")
                        + ogx::cpu::x86::X87PrecisionModelSummary()
                : "FAIL | x87 precision guest program returned unexpected result, status or stack state.");
    } catch (const std::exception& error) {
        return ToJavaString(env, std::string("FAIL | x87 precision self-test exception: ") + error.what());
    } catch (...) {
        return ToJavaString(env, "FAIL | Unknown x87 precision self-test failure.");
    }
}

extern "C" JNIEXPORT jint JNICALL
Java_com_ogx_mobile_NativeBridge_nativeSelfTest(JNIEnv*, jclass) {
    return sizeof(void*) == 8 ? 1 : 0;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_ogx_mobile_NativeBridge_nativeStartRenderer(
        JNIEnv* env, jclass, jobject surface, jobject javaAssetManager,
        jstring backendString, jint fpsLimit, jint internalWidth, jint internalHeight,
        jstring cacheDirectoryString, jboolean dynamicResolutionEnabled,
        jlong gpuMemoryBudgetBytes) {
    StopCurrentSession();

    if (surface == nullptr) return ToJavaString(env, "ERROR | Android Surface is null.");
    ANativeWindow* window = ANativeWindow_fromSurface(env, surface);
    if (window == nullptr) return ToJavaString(env, "ERROR | Could not acquire Android native window.");

    const char* backendChars = backendString != nullptr
            ? env->GetStringUTFChars(backendString, nullptr) : nullptr;
    std::string backend = backendChars != nullptr ? backendChars : "AUTO";
    if (backendChars != nullptr) env->ReleaseStringUTFChars(backendString, backendChars);

    const char* cacheChars = cacheDirectoryString != nullptr
            ? env->GetStringUTFChars(cacheDirectoryString, nullptr) : nullptr;
    const std::string cacheBaseDirectory = cacheChars != nullptr ? cacheChars : "";
    if (cacheChars != nullptr) env->ReleaseStringUTFChars(cacheDirectoryString, cacheChars);

    std::vector<uint32_t> vertexSpirv;
    std::vector<uint32_t> fragmentSpirv;
    std::string shaderError;
    AAssetManager* assetManager = javaAssetManager != nullptr
            ? AAssetManager_fromJava(env, javaAssetManager) : nullptr;
    const bool vertexLoaded = LoadSpirvAsset(assetManager,
            "shaders/triangle.vert.spv", &vertexSpirv, &shaderError);
    if (!vertexLoaded) {
        __android_log_print(ANDROID_LOG_WARN, kLogTag, "%s", shaderError.c_str());
    }
    std::string fragmentError;
    const bool fragmentLoaded = LoadSpirvAsset(assetManager,
            "shaders/triangle.frag.spv", &fragmentSpirv, &fragmentError);
    if (!fragmentLoaded) {
        __android_log_print(ANDROID_LOG_WARN, kLogTag, "%s", fragmentError.c_str());
    }
    if (!vertexLoaded || !fragmentLoaded) {
        vertexSpirv.clear();
        fragmentSpirv.clear();
        if (backend == "VULKAN") {
            ANativeWindow_release(window);
            return ToJavaString(env, "ERROR | Vulkan SPIR-V assets unavailable. Check Android Gradle shader compilation.");
        }
    }

    auto session = std::make_shared<RenderSession>();
    {
        std::lock_guard<std::mutex> lock(gSessionMutex);
        gSession = session;
    }
    SetSessionStatus(session, "STARTING | Requested backend: " + backend);

    ogx::graphics::RendererConfig config;
    config.fpsLimit = fpsLimit >= 15 && fpsLimit <= 120 ? fpsLimit : 30;
    config.internalWidth = internalWidth >= 320 && internalWidth <= 3840 ? internalWidth : 924;
    config.internalHeight = internalHeight >= 180 && internalHeight <= 2160 ? internalHeight : 520;
    config.enableFramePacing = true;
    config.dynamicResolutionEnabled = dynamicResolutionEnabled == JNI_TRUE;
    constexpr jlong kMinimumGpuBudget = 8LL * 1024LL * 1024LL;
    constexpr jlong kMaximumGpuBudget = 256LL * 1024LL * 1024LL;
    const jlong requestedBudget = gpuMemoryBudgetBytes > 0 ? gpuMemoryBudgetBytes
            : 64LL * 1024LL * 1024LL;
    config.gpuMemoryBudgetBytes = static_cast<size_t>(std::clamp(
            requestedBudget, kMinimumGpuBudget, kMaximumGpuBudget));
    config.cacheDirectory = cacheBaseDirectory;

    try {
        session->worker = std::thread([session, window, backend, config,
                vertex = std::move(vertexSpirv), fragment = std::move(fragmentSpirv)]() mutable {
        const auto shouldStop = [session]() {
            return session->stopRequested.load(std::memory_order_acquire);
        };
        std::string latestRendererStatus;
        const auto status = [session, &latestRendererStatus](const std::string& value) {
            latestRendererStatus = value;
            SetSessionStatus(session, value);
        };

        bool completed = false;
        bool usedVulkan = false;
        if (backend == "OPENGL ES" || backend == "OPENGL_ES" || backend == "GLES") {
            ogx::graphics::OpenGLESRenderer renderer;
            completed = renderer.Run(window, config, vertex, fragment, shouldStop, status);
        } else {
            ogx::graphics::VulkanRenderer renderer;
            usedVulkan = true;
            completed = renderer.Run(window, config, vertex, fragment, shouldStop, status);
            if (!completed && !shouldStop() && backend != "VULKAN") {
                status("Vulkan unavailable on this surface/driver. Trying OpenGL ES 3.x fallback…");
                ogx::graphics::OpenGLESRenderer fallback;
                completed = fallback.Run(window, config, vertex, fragment, shouldStop, status);
                usedVulkan = false;
            }
        }

        if (shouldStop()) {
            status("STOPPED | Native renderer shut down cleanly.");
        } else if (!completed) {
            const std::string detail = latestRendererStatus.empty()
                    ? (usedVulkan ? "Vulkan renderer failed." : "OpenGL ES renderer failed.")
                    : latestRendererStatus;
            status("ERROR | " + detail);
        }
        ANativeWindow_release(window);
        });
    } catch (const std::exception& error) {
        ANativeWindow_release(window);
        {
            std::lock_guard<std::mutex> lock(gSessionMutex);
            if (gSession == session) gSession.reset();
        }
        const std::string message = std::string("ERROR | Could not create renderer thread: ") + error.what();
        SetLastStatus(message);
        return ToJavaString(env, message);
    }

    return ToJavaString(env, "STARTED | Native render worker launched.");
}

extern "C" JNIEXPORT void JNICALL
Java_com_ogx_mobile_NativeBridge_nativeStopRenderer(JNIEnv*, jclass) {
    StopCurrentSession();
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_ogx_mobile_NativeBridge_nativeGetRendererStatus(JNIEnv* env, jclass) {
    std::shared_ptr<RenderSession> session;
    {
        std::lock_guard<std::mutex> lock(gSessionMutex);
        session = gSession;
    }
    if (session) {
        std::lock_guard<std::mutex> lock(session->statusMutex);
        return ToJavaString(env, session->status);
    }
    std::lock_guard<std::mutex> lock(gLastStatusMutex);
    return ToJavaString(env, gLastStatus);
}
