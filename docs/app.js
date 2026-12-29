(() => {
  const storageKey = "nova-gpt-web-preview-messages-v1";
  const form = document.getElementById("composer");
  const input = document.getElementById("prompt");
  const messagesEl = document.getElementById("messages");
  const welcome = document.getElementById("welcome");
  let messages = [];
  try { messages = JSON.parse(localStorage.getItem(storageKey) || "[]"); } catch { messages = []; }
  if (!Array.isArray(messages)) messages = [];

  function render() {
    messagesEl.replaceChildren();
    welcome.hidden = messages.length > 0;
    for (const item of messages) {
      const node = document.createElement("div");
      node.className = "message " + (item.role === "user" ? "user" : "system");
      node.textContent = item.text;
      messagesEl.appendChild(node);
    }
  }
  function save() {
    try { localStorage.setItem(storageKey, JSON.stringify(messages.slice(-100))); } catch {}
  }
  function send(text) {
    const value = text.trim();
    if (!value) return;
    messages.push({role:"user",text:value});
    messages.push({role:"system",text:"Your message is saved in this browser. Nova's AI engine is not connected in this preview, so no generated answer is available yet."});
    save();
    render();
    input.value = "";
    input.focus();
  }
  form.addEventListener("submit", event => { event.preventDefault(); send(input.value); });
  document.getElementById("newChat").addEventListener("click", () => {
    messages = [];
    save();
    render();
    input.focus();
  });
  document.querySelectorAll("[data-prompt]").forEach(button => {
    button.addEventListener("click", () => send(button.dataset.prompt || ""));
  });
  input.addEventListener("keydown", event => {
    if (event.key === "Enter" && !event.shiftKey) {
      event.preventDefault();
      send(input.value);
    }
  });
  render();
})();