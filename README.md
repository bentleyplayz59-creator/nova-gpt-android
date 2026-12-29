# Nova GPT

Nova GPT is an independent, local-first AI assistant project with an Android app and a browser companion.

## Project status

This repository is an early foundation, not a finished AI assistant.

- **Android:** Jetpack Compose starter UI (chat, MCP configuration, settings).
- **Web:** static browser companion deployed from the `docs/` folder with GitHub Pages. It stores its local demo conversation in the browser only.
- **Build:** GitHub Actions builds a debug APK and uploads it as a workflow artifact.

Neither client currently contains a language model, model weights, inference runtime, hosted AI backend, working MCP transport/tool execution, or cross-device conversation sync. The web companion does not fabricate model responses.

## Web companion

After GitHub Pages is enabled, open:

https://bentleyplayz59-creator.github.io/nova-gpt-android/

The web companion can be opened from a browser on a school or other network if that network allows GitHub Pages. It is a static site; it does not bypass school network restrictions. Do not enter secrets into the public site.

## Android build

Open the repository in Android Studio and allow Gradle sync. The GitHub Actions workflow also builds a debug APK on pushes to `main`.

To download the APK: open the repository's **Actions** tab, select a successful **Android debug build**, and download the `nova-gpt-debug-apk` artifact.

## Hardware target

The initial target is a Samsung Galaxy A16 5G with 4 GB RAM. A compact quantized model may be worth testing, but actual model size, context length, speed, and memory use must be benchmarked on-device. No performance guarantee is implied.

## Roadmap

1. Add persistent Android chat and MCP configuration storage.
2. Integrate and benchmark an Android-compatible local inference runtime.
3. Implement MCP Streamable HTTP initialization, discovery, tool calls, credential handling, and per-tool approvals.
4. Add an optional authenticated online model/backend for the web companion.
5. Add secure account-based sync only if explicitly designed and enabled.
