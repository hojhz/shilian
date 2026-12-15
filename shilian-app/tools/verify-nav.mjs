import fs from 'node:fs';
const list = await (await fetch('http://127.0.0.1:9223/json/list')).json();
const page = list.find((t) => t.type === 'page' && /^https?:/.test(t.url));
const ws = new WebSocket(page.webSocketDebuggerUrl);
let id = 0; const pending = new Map();
ws.onmessage = (ev) => { const m = JSON.parse(ev.data); if (m.id && pending.has(m.id)) { const p = pending.get(m.id); pending.delete(m.id); m.error ? p.reject(new Error(m.error.message)) : p.resolve(m.result); } };
await new Promise((r) => ws.onopen = r);
function ev(expression) { return new Promise((resolve, reject) => { const n = ++id; pending.set(n, { resolve, reject }); ws.send(JSON.stringify({ id: n, method: 'Runtime.evaluate', params: { expression, returnByValue: true } })); }); }
async function e(expr) { try { const r = await ev(expr); if (r.exceptionDetails) return 'EXC:' + (r.exceptionDetails.exception?.description || ''); return typeof r.result.value === 'string' ? r.result.value : JSON.stringify(r.result.value); } catch (err) { return 'ERR:' + err.message; } }
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const S = `JSON.stringify({url:location.pathname.split('/').pop()+location.search,stack:SLNav.stack()})`;

console.log('=== 同页换日期（不应压栈/不清栈）===');
await e(`SLNav.clear();SLNav.go('meal-log.html')`); await sleep(900);
console.log('meal-log:', await e(S));
await e(`(()=>{var a=Array.from(document.querySelectorAll('a[href]')).find(x=>(x.getAttribute('href')||'').indexOf('meal-log.html?date=2026-12-14')===0);if(a){a.click();return 'clicked'}return 'no link'})()`); await sleep(900);
console.log('换日期后:', await e(S));

console.log('=== tab 切换（应清栈）===');
await e(`SLNav.go('me.html')`); await sleep(900);
console.log('切到me:', await e(S));

console.log('=== 从 me 进 about，再返回（应回 me，一步）===');
await e(`SLNav.go('about.html')`); await sleep(900);
console.log('about:', await e(S));
await e(`SLNav.back()`); await sleep(900);
console.log('back后:', await e(S));

console.log('=== data-trend 同页分栏（不应清栈）===');
await e(`SLNav.go('data-trend.html')`); await sleep(900);
console.log('data-trend:', await e(S));
await e(`SLNav.go('data-trend.html?tab=girth')`); await sleep(900);
console.log('切girth后:', await e(S));
ws.close();
