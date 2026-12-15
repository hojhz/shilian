/* 分步真机验证：每步用独立的 CDP evaluate，避开 location.replace 销毁上下文的问题。
 * node tools/verify-flow.mjs
 */
import fs from 'node:fs';

const list = await (await fetch('http://127.0.0.1:9223/json/list')).json();
const page = list.find((t) => t.type === 'page' && /^https?:/.test(t.url));
if (!page) { console.error('no page'); process.exit(1); }

const ws = new WebSocket(page.webSocketDebuggerUrl);
let id = 0;
const pending = new Map();
ws.onmessage = (ev) => {
  const m = JSON.parse(ev.data);
  if (m.id && pending.has(m.id)) {
    const p = pending.get(m.id); pending.delete(m.id);
    m.error ? p.reject(new Error(JSON.stringify(m.error))) : p.resolve(m.result);
  }
};
await new Promise((r) => ws.onopen = r);
function evalJs(expression) {
  return new Promise((resolve, reject) => {
    const n = ++id;
    pending.set(n, { resolve, reject });
    ws.send(JSON.stringify({ id: n, method: 'Runtime.evaluate',
      params: { expression, returnByValue: true, awaitPromise: true } }));
  });
}
async function ev(expr) {
  try {
    const r = await evalJs(expr);
    if (r.exceptionDetails) return 'EXC: ' + (r.exceptionDetails.exception?.description || r.exceptionDetails.text);
    return typeof r.result.value === 'string' ? r.result.value : JSON.stringify(r.result.value);
  } catch (e) { return 'ERR: ' + e.message; }
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const snap = `JSON.stringify({url:location.pathname.split('/').pop()+location.search,stack:SLNav.stack(),basket:localStorage.getItem('sl.basket.v1'),picks:document.querySelectorAll('[data-pick]').length,quick:document.querySelectorAll('[data-quick]').length,cta:(document.querySelector('.ms-portion .cta')||{}).textContent})`;

console.log('=== 准备：清数据 ===');
await ev(`localStorage.removeItem('sl.meal.v1');localStorage.removeItem('sl.basket.v1');SLNav.clear();'ok'`);

console.log('=== 去 meal-log ===');
await ev(`SLNav.go('meal-log.html')`);
await sleep(1000);
console.log(await ev(snap));

for (let round = 1; round <= 2; round++) {
  console.log(`=== 第 ${round} 轮 ===`);
  await ev(`SLNav.go('meal-add.html?grp=lunch&date=2026-12-15')`);
  await sleep(1000);
  await ev(`Array.from(document.querySelectorAll('button')).find(b=>b.textContent.trim()==='搜索食物').click()`);
  await sleep(1000);
  console.log('搜索页:', await ev(snap));
  const picked = await ev(`(()=>{var p=document.querySelector('[data-pick]');if(!p)return 'NO PICK';p.click();return 'picked '+p.dataset.pick})()`);
  console.log('  ', picked);
  await sleep(300);
  const added = await ev(`(()=>{var c=document.querySelector('.ms-portion .cta');if(!c)return 'NO CTA';c.click();return 'added'})()`);
  console.log('  ', added);
  await sleep(1000);
  console.log('加入后:', await ev(snap));
  await ev(`(()=>{var c=Array.from(document.querySelectorAll('.cta')).find(x=>(x.textContent||'').includes('确认记录'));if(c)c.click();return 'confirm clicked'})()`);
  await sleep(1000);
  console.log('确认后:', await ev(snap));
  console.log('  餐记录天数:', await ev(`Object.keys(JSON.parse(localStorage.getItem('sl.meal.v1')||'{}')).length`));
  await ev(`SLNav.go('meal-log.html')`);
  await sleep(900);
}
ws.close();
