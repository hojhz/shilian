/* 极简 CDP 客户端：连到 127.0.0.1:9223 的页面，执行 JS 并返回结果。
 * 用法：node tools/cdp-eval.mjs "<js expression>"  或  node tools/cdp-eval.mjs --file <path>
 * WebSocket 用 Node 内置（Node 22+ 全局 WebSocket）。
 */
import fs from 'node:fs';
const expr = process.argv[2] === '--file'
  ? fs.readFileSync(process.argv[3], 'utf8')
  : (process.argv[2] || 'document.title');

const list = await (await fetch('http://127.0.0.1:9223/json/list')).json();
const page = list.find((t) => t.type === 'page' && /^https?:/.test(t.url));
if (!page) { console.error('no page target'); process.exit(1); }

const ws = new WebSocket(page.webSocketDebuggerUrl);
let id = 0;
const pending = new Map();
function send(method, params) {
  return new Promise((resolve, reject) => {
    const n = ++id;
    pending.set(n, { resolve, reject });
    ws.send(JSON.stringify({ id: n, method, params }));
  });
}
ws.onmessage = (ev) => {
  const m = JSON.parse(ev.data);
  if (m.id && pending.has(m.id)) {
    const { resolve, reject } = pending.get(m.id);
    pending.delete(m.id);
    if (m.error) reject(new Error(JSON.stringify(m.error)));
    else resolve(m.result);
  }
};
await new Promise((r) => ws.onopen = r);
try {
  const r = await send('Runtime.evaluate', {
    expression: expr,
    returnByValue: true,
    awaitPromise: true
  });
  if (r.exceptionDetails) {
    console.log('EXCEPTION: ' + (r.exceptionDetails.exception?.description || r.exceptionDetails.text));
  } else {
    const v = r.result;
    console.log(typeof v.value === 'string' ? v.value : JSON.stringify(v.value));
  }
} finally {
  ws.close();
}
