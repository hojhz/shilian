/* 给 icons.svg 补两个自用版新增的图标：bell / database */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const P = path.resolve(HERE, '..', '..', 'design-diet-fitness', 'icons.svg');

const ADD = [
  [
    'ic-tabler-bell-outline',
    '<path d="M10 5a2 2 0 1 1 4 0a7 7 0 0 1 4 6v3a4 4 0 0 0 2 3h-16a4 4 0 0 0 2 -3v-3a7 7 0 0 1 4 -6"/><path d="M9 17v1a3 3 0 0 0 6 0v-1"/>'
  ],
  [
    'ic-tabler-database-outline',
    '<path d="M4 6a8 3 0 1 0 16 0a8 3 0 1 0 -16 0"/><path d="M4 6v6a8 3 0 0 0 16 0v-6"/><path d="M4 12v6a8 3 0 0 0 16 0v-6"/>'
  ]
];

let t = fs.readFileSync(P, 'utf8');
let added = 0;

for (const [id, body] of ADD) {
  if (t.includes(`id="${id}"`)) continue;
  const sym = `<symbol id="${id}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${body}</symbol>`;
  t = t.replace(/<\/svg>\s*$/, `${sym}</svg>`);
  added++;
}

fs.writeFileSync(P, t);
console.log(`icons.svg 新增 ${added} 个，现有 ${(t.match(/symbol id=/g) || []).length} 个`);
