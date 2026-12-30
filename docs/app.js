const MODEL_ID = "Qwen2.5-0.5B-Instruct-q4f16_1-MLC";
const MAX_HISTORY_MESSAGES = 20;
const MAX_OUTPUT_TOKENS = 384;
const SYSTEM_PROMPT = "You are Nova, a helpful, honest, concise AI assistant. If you are unsure, say so. Do not claim to have used tools, searched the web, or accessed information unless that actually happened.";

const $ = (id) => document.getElementById(id);

let engine = null;
let enginePromise = null;
let busy = false;
let messages = [];
let webllm = null;

const statusEl = $("engineStatus");
const progress = $("downloadProgress");
const progressText = $("progressText");
const installButton = $("installModel");
const sendButton = $("sendButton");
const input = $("prompt");
const messagesEl = $("messages");
const welcome = $("welcome");

function status(text, kind = "neutral") {
  statusEl.textContent = text;
  statusEl.dataset.kind = kind;
}

function render() {
  messagesEl.replaceChildren();
  welcome.hidden = messages.length > 0;

  for (const message of messages) {
    const node = document.createElement("div");
    node.className = "message " + (message.role === "user" ? "user" : "assistant");
    node.textContent = message.content;
    messagesEl.append(node);
  }

  messagesEl.scrollTop = messagesEl.scrollHeight;
}

function save() {
  try {
    localStorage.setItem("nova-gpt-messages-v3", JSON.stringify(messages.slice(-100)));
  } catch (error) {
    status("Chat history could not be saved in this browser.", "error");
  }
}

function updateControls() {
  sendButton.disabled = busy || !engine || !input.value.trim();
  installButton.disabled = busy || Boolean(engine);
  installButton.textContent = engine ? "Local model ready" : "Download & install local AI";
}

async function loadWebLLM() {
  if (webllm) return webllm;
  webllm = await import("@mlc-ai/web-llm");
  return webllm;
}

async function install() {
  if (engine) return engine;
  if (enginePromise) return enginePromise;

  if (!window.isSecureContext) {
    status("Nova needs a secure HTTPS page before it can use local browser storage and WebGPU.", "error");
    return null;
  }

  if (!navigator.gpu) {
    status("This browser or device does not expose WebGPU. Local model inference cannot start here.", "error");
    return null;
  }

  enginePromise = (async () => {
    busy = true;
    updateControls();
    progress.hidden = false;
    progress.value = 0;
    status("Preparing Nova's local AI. Keep Wi-Fi enabled until the first download finishes.", "working");

    try {
      const runtime = await loadWebLLM();
      const record = runtime.prebuiltAppConfig.model_list.find(
        (item) => item.model_id === MODEL_ID
      );

      if (!record) {
        throw new Error("The selected model is not included in this WebLLM package.");
      }

      let persistentStorage = false;
      try {
        if (navigator.storage?.persist) {
          persistentStorage = await navigator.storage.persist();
        }
      } catch {
        persistentStorage = false;
      }

      const appConfig = {
        ...runtime.prebuiltAppConfig,
        cacheBackend: "cache",
        model_list: runtime.prebuiltAppConfig.model_list.map((item) =>
          item.model_id === MODEL_ID
            ? {
                ...item,
                overrides: {
                  ...item.overrides,
                  context_window_size: 2048
                }
              }
            : item
        )
      };

      engine = await runtime.CreateMLCEngine(MODEL_ID, {
        appConfig,
        logLevel: "WARN",
        initProgressCallback: (report) => {
          if (Number.isFinite(report.progress)) {
            progress.value = Math.max(0, Math.min(100, Math.round(report.progress * 100)));
          }
          progressText.textContent = report.text || "Downloading and preparing the local model…";
        }
      });

      progress.value = 100;
      progressText.textContent = persistentStorage
        ? "Model is installed. Browser storage persistence was granted."
        : "Model is loaded. Browser storage may be cleared automatically by the device.";
      status("Local AI ready. Prompts are processed on this device.", "ready");
      return engine;
    } catch (error) {
      engine = null;
      const message = error?.message || String(error);
      status("Local model setup failed: " + message, "error");
      progressText.textContent = "Check WebGPU support, available device memory and storage, then retry.";
      return null;
    } finally {
      busy = false;
      enginePromise = null;
      updateControls();
    }
  })();

  return enginePromise;
}

async function send(text) {
  const prompt = text.trim();
  if (!prompt || busy) return;

  if (!engine) {
    const loaded = await install();
    if (!loaded) return;
  }

  messages.push({ role: "user", content: prompt });
  const answer = { role: "assistant", content: "" };
  messages.push(answer);
  input.value = "";
  save();
  render();

  busy = true;
  updateControls();
  status("Generating locally…", "working");

  try {
    const history = messages.slice(-MAX_HISTORY_MESSAGES);
    const requestMessages = [
      { role: "system", content: SYSTEM_PROMPT },
      ...history
    ];

    const stream = await engine.chat.completions.create({
      messages: requestMessages,
      temperature: 0.7,
      top_p: 0.9,
      max_tokens: MAX_OUTPUT_TOKENS,
      stream: true
    });

    for await (const chunk of stream) {
      answer.content += chunk.choices?.[0]?.delta?.content || "";
      render();
    }

    if (!answer.content.trim()) {
      answer.content = "The local model returned an empty response. Try a shorter message.";
    }

    status("Local AI ready. No internet connection is needed for chat.", "ready");
  } catch (error) {
    answer.content = "Generation failed: " + (error?.message || String(error));
    status("Local generation failed. Your downloaded model is still cached if storage permits.", "error");
  } finally {
    busy = false;
    save();
    render();
    updateControls();
  }
}

$("composer").addEventListener("submit", (event) => {
  event.preventDefault();
  send(input.value);
});

input.addEventListener("input", updateControls);

$("newChat").addEventListener("click", () => {
  if (busy) return;
  messages = [];
  save();
  render();
  input.focus();
});

installButton.addEventListener("click", install);

$("clearHistory").addEventListener("click", () => {
  if (busy) return;
  if (confirm("Delete this device's saved Nova chat history? The downloaded model will remain installed.")) {
    messages = [];
    save();
    render();
  }
});

document.querySelectorAll("[data-prompt]").forEach((button) => {
  button.addEventListener("click", () => {
    input.value = button.dataset.prompt || "";
    updateControls();
    input.focus();
  });
});

try {
  const saved = JSON.parse(localStorage.getItem("nova-gpt-messages-v3") || "[]");
  if (Array.isArray(saved)) {
    messages = saved.filter(
      (message) =>
        message &&
        ["user", "assistant"].includes(message.role) &&
        typeof message.content === "string"
    );
  }
} catch {
  messages = [];
}

render();
updateControls();

if ("serviceWorker" in navigator && window.isSecureContext) {
  navigator.serviceWorker.register("./service-worker.js").catch((error) => {
    console.warn("Nova service worker registration failed:", error);
  });
}

if (!window.isSecureContext) {
  status("Open Nova over HTTPS to enable secure local model storage and WebGPU.", "error");
} else if (navigator.gpu) {
  status("WebGPU detected. Install the local model to begin.", "ready");
} else {
  status("WebGPU was not detected. This browser cannot run Nova's local model.", "error");
}
