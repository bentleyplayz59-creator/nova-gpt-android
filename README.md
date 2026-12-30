# Nova GPT

Nova GPT is an independent local-first AI assistant with an Android client and a browser companion.

## Honest project status

This repository is under active development. A green deployment is not proof that on-device inference works on every phone.

- **Browser:** uses WebLLM and WebGPU to download and run the Qwen2.5 0.5B Instruct model locally. Model files use the browser Cache API. First-time setup requires Wi-Fi, HTTPS, WebGPU support, and enough available memory/storage. Offline use must be tested on the target browser after the model finishes downloading.
- **Android:** Jetpack Compose application shell. The native model runtime and model manager are not integrated yet. A successful APK build will only verify that the current Android source compiles; it will not mean native offline inference is complete.
- **MCP:** server configuration UI exists in the Android shell, but MCP initialization, discovery, tool execution, approvals, and persistent credential storage are not implemented yet.
- **Online fallback and account sync:** not implemented.

## Browser companion

https://bentleyplayz59-creator.github.io/nova-gpt-android/

Open the page over HTTPS in a WebGPU-capable browser. Select **Download & install local AI** while connected to Wi-Fi. Keep the page open until the download and model initialization finish. The browser stores model artifacts locally; browser storage can still be evicted by the operating system, so persistence and airplane-mode behavior must be tested on the actual device.

The initial browser model is Qwen2.5-0.5B-Instruct-q4f16_1-MLC. Its published estimated VRAM requirement is about 945 MB. Actual memory use and speed vary by browser, GPU driver, and device.

## Android target

The initial target is a Samsung Galaxy A16 5G with approximately 4 GB RAM. The app must use a compact quantized model and conservative context settings. Model size, memory use, thermal behavior, and token speed must be benchmarked on the physical phone before declaring it supported.

## Build

The Android GitHub Actions workflow builds a debug APK and uploads it as the `nova-gpt-debug-apk` artifact when the build succeeds.

The browser workflow bundles the WebLLM runtime into the deployed app. It does not include the model weights in the website bundle; those are downloaded by the browser during first-time setup.

## Completion checklist

1. Build and install the Android APK on the Galaxy A16 5G.
2. Integrate a native on-device inference runtime and model download/management.
3. Verify Android inference in airplane mode after first-time model setup.
4. Verify browser inference in airplane mode after first-time model setup.
5. Add persistent Android chat and MCP configuration storage.
6. Implement MCP Streamable HTTP initialization, tool discovery, invocation, and explicit per-tool approval.
7. Add optional online lookups without making online access mandatory for basic chat.
8. Run device tests for memory pressure, app restarts, interrupted downloads, cache eviction, and model recovery.

Features remain marked unfinished until their tests pass.
