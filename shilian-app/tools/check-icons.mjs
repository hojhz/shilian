/* 校验 www/ 里引用的图标都在 icons.svg 里，反过来也列出没被用到的 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const WWW = path.resolve(HERE, '..', 'www');

const svg = fs.readFileSync(path.join(WWW, 'icons.svg'), 'utf8');
const have = new Set([...svg.matchAll(/symbol id="([^"]+)"/g)].map((m) => m[1]));

const used = new Set();
for (const f of fs.readdirSync(WWW)) {
  if (!/\.(html|js|css)$/.test(f)) continue;
  const t = fs.readFileSync(path.join(WWW, f), 'utf8');
  for (const m of t.matchAll(/icons\.svg#([\w-]+)/g)) used.add(m[1]);
}
for (const f of fs.readdirSync(path.join(WWW, 'pages'))) {
  const t = fs.readFileSync(path.join(WWW, 'pages', f), 'utf8');
  for (const m of t.matchAll(/icons\.svg#([\w-]+)/g)) used.add(m[1]);
}

const missing = [...used].filter((u) => !have.has(u));
const unused = [...have].filter((h) => !used.has(h));

console.log('图标总数', have.size, '· 被引用', used.size);
console.log('缺失:', missing.length ? missing.join(', ') : '(无)');
console.log('未使用:', unused.length ? unused.join(', ') : '(无)');
if (missing.length) process.exitCode = 1;
