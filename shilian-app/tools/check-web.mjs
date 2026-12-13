import fs from 'node:fs';
import path from 'node:path';

const dir = path.resolve(import.meta.dirname, '..', 'www');
const h = fs.readFileSync(path.join(dir, 'index.html'), 'utf8');

const show = (label, s, n = 600) => console.log(`--- ${label} ---\n${s.slice(0, n)}\n`);

console.log('utf8 ok:', h.includes('今日'));

const a = h.indexOf('<span class="mp-left">');
show('mp-left', h.slice(a, a + 70), 70);

const b = h.indexOf('<nav class="mp-tabbar">');
show('tabbar', h.slice(b, b + 900), 900);

// 检查所有页面：不该残留未替换的占位
let bad = [];
for (const f of fs.readdirSync(dir).filter((x) => x.endsWith('.html'))) {
  const t = fs.readFileSync(path.join(dir, f), 'utf8');
  if (/\{\{|<c-mp-|data-if=/.test(t)) bad.push(f);
  if (!t.includes('store.js')) bad.push(f + ' (缺 store.js)');
}
console.log('异常页面:', bad.length ? bad : '无');

// 统计每页脚本延后数量
const rows = [];
for (const f of fs.readdirSync(dir).filter((x) => x.endsWith('.html'))) {
  const t = fs.readFileSync(path.join(dir, f), 'utf8');
  const n = (t.match(/text\/sl-deferred/g) || []).length;
  const title = (/<title>([^<]*)<\/title>/.exec(t) || [])[1] || '';
  rows.push([f, title, n]);
}
console.log('\n文件 | 标题 | 延后脚本数');
rows.forEach((r) => console.log(r.join(' | ')));
