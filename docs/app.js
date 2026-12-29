const MODEL_ID = "Qwen2.5-0.5B-Instruct-q4f16_1-MLC";
const $ = id => document.getElementById(id);
let engine = null, enginePromise = null, busy = false, messages = [], webllm = null;
const statusEl=$("engineStatus"), progress=$("downloadProgress"), progressText=$("progressText");
const installButton=$("installModel"), sendButton=$("sendButton"), input=$("prompt"), messagesEl=$("messages"), welcome=$("welcome");
function status(text,kind="neutral"){statusEl.textContent=text;statusEl.dataset.kind=kind;}
function render(){messagesEl.replaceChildren();welcome.hidden=messages.length>0;for(const m of messages){const n=document.createElement("div");n.className="message "+(m.role==="user"?"user":"assistant");n.textContent=m.content;messagesEl.append(n);}messagesEl.scrollTop=messagesEl.scrollHeight;}
function save(){try{localStorage.setItem("nova-gpt-messages-v2",JSON.stringify(messages.slice(-100)));}catch{}}
function buttons(){sendButton.disabled=busy||!engine||!input.value.trim();installButton.disabled=busy;installButton.textContent=engine?"Local model ready":"Download & install local AI";}
async function install(){if(engine)return;if(enginePromise)return enginePromise;if(!navigator.gpu){status("WebGPU is unavailable in this browser. Update Chrome or use a WebGPU-capable device.","error");return;}
enginePromise=(async()=>{busy=true;buttons();status("Preparing local model. Stay on Wi-Fi and keep this page open for the first download.","working");progress.hidden=false;
try{webllm ||= await import("./vendor/webllm.js");engine=await webllm.CreateMLCEngine(MODEL_ID,{initProgressCallback:r=>{progress.value=Math.round((r.progress||0)*100);progressText.textContent=r.text||"Downloading model… "+progress.value+"%";},logLevel:"WARN"});progress.value=100;progressText.textContent="Model downloaded and loaded on this device.";status("Local AI ready — prompts run on this device.","ready");}
catch(e){engine=null;status("Model setup failed: "+(e?.message||String(e)),"error");progressText.textContent="Check free storage and WebGPU support, then retry.";}
finally{busy=false;enginePromise=null;buttons();}})();return enginePromise;}
async function send(text){const prompt=text.trim();if(!prompt||busy)return;if(!engine){await install();if(!engine)return;}
messages.push({role:"user",content:prompt},{role:"assistant",content:""});const answer=messages[messages.length-1];save();render();input.value="";busy=true;buttons();status("Generating locally…","working");
try{const stream=await engine.chat.completions.create({messages:messages.slice(-21),temperature:.7,top_p:.9,max_tokens:512,stream:true});for await(const chunk of stream){answer.content+=chunk.choices?.[0]?.delta?.content||"";render();}if(!answer.content)answer.content="The model returned an empty response. Try a shorter prompt.";status("Local AI ready — no internet is needed for chat.","ready");}
catch(e){answer.content="Generation error: "+(e?.message||String(e));status("Generation failed. Your downloaded model remains on this device.","error");}
finally{busy=false;save();render();buttons();}}
$("composer").addEventListener("submit",e=>{e.preventDefault();send(input.value);});
input.addEventListener("input",buttons);
$("newChat").addEventListener("click",()=>{messages=[];save();render();input.focus();});
installButton.addEventListener("click",install);
$("clearHistory").addEventListener("click",()=>{if(confirm("Delete this device's saved Nova chat history? The downloaded model will remain installed.")){messages=[];save();render();}});
document.querySelectorAll("[data-prompt]").forEach(b=>b.addEventListener("click",()=>{input.value=b.dataset.prompt||"";buttons();input.focus();}));
try{const old=JSON.parse(localStorage.getItem("nova-gpt-messages-v2")||"[]");if(Array.isArray(old))messages=old.filter(m=>m&&["user","assistant"].includes(m.role)&&typeof m.content==="string");}catch{}
render();buttons();if("serviceWorker"in navigator)navigator.serviceWorker.register("./service-worker.js").catch(console.warn);
status(navigator.gpu?"WebGPU available. Install the local model to start.":"WebGPU not detected. Local model inference is unavailable in this browser.",navigator.gpu?"ready":"error");
