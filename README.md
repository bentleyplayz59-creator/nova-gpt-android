# Nova GPT

Nova GPT is an independent local-first AI assistant with an Android app and a browser companion.

## Current development status

The project is actively being built. Do not treat a successful CI build or website deployment as proof that every feature works on the target phone.

- Android local inference integrates a pinned llama.kt / llama.cpp runtime for arm64 Android. The app downloads the Qwen2.5-0.5B-Instruct Q4_K_M GGUF model into private app storage, validates its GGUF metadata, loads it with a 2,048-token context, and streams local CPU inference. Device-level performance and airplane-mode behavior still require physical Galaxy A16 5G testing.
- Browser local inference uses WebLLM and WebGPU to download and run Qwen2.5-0.5B Instruct locally. Model artifacts are stored using the browser Cache API. First-time setup requires Wi-Fi, HTTPS, WebGPU support, and sufficient memory/storage. Offline use must be verified on the target browser.
- Chat history is saved locally on Android and in browser local storage.
- MCP is not implemented yet. Streamable HTTP initialization, server discovery, tool execution, and per-tool approvals still need implementation.
- Online fallback and cross-device sync are not implemented.

## Android app

The initial hardware target is a Samsung Galaxy A16 5G with approximately 4 GB RAM. The selected starter model is Qwen2.5-0.5B-Instruct Q4_K_M (about 491 MB). Nova uses CPU inference and a 2,048-token context as a conservative starting configuration. Actual memory use, speed, heat and battery use must be measured on the physical phone.

The native runtime source is pinned to tensai-app/llama.kt commit 4477b48f17f4d5e905f9dab6f9a20b6e5504d178 and bootstrapped during CI. Its Apache-2.0 license and third-party notices are retained with the runtime source when bootstrapped.

To prepare a local Android Studio checkout, install JDK 21, Android SDK 35, NDK 27.2.12479018, CMake 3.22.1, Git and Python 3, then run:

```bash
bash scripts/bootstrap-android-runtime.sh
```

The GitHub Actions workflow performs this setup, builds the debug APK, and uploads nova-gpt-debug-apk when the build succeeds.

## Browser companion

https://bentleyplayz59-creator.github.io/nova-gpt-android/

Open the page over HTTPS in a WebGPU-capable browser. Select Download & install local AI while connected to Wi-Fi. Keep the page open until model download and initialization finish. Browser storage can be evicted by the operating system, so persistence and airplane-mode behavior must be tested on the actual device.

## Model sources

- Android GGUF: Qwen/Qwen2.5-0.5B-Instruct-GGUF, Apache-2.0.
- Browser MLC model: mlc-ai/Qwen2.5-0.5B-Instruct-q4f16_1-MLC.

## Completion checklist

1. Build and install the Android APK on the Galaxy A16 5G.
2. Verify Android model download, resume, metadata validation and inference in airplane mode.
3. Benchmark RAM, speed, thermal behavior and battery use on the physical phone.
4. Verify browser inference in airplane mode after first-time setup.
5. Implement MCP Streamable HTTP initialization, tool discovery, invocation, and explicit per-tool approval.
6. Add optional online lookups without making online access mandatory for basic chat.
7. Test app restarts, interrupted downloads, storage pressure, cache eviction, and model recovery.

Features remain marked unfinished until their tests pass.
