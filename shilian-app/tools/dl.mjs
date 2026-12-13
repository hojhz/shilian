// 断点续传下载器：node dl.mjs <url> <outfile>
import fs from 'node:fs';
import path from 'node:path';

const [url, out] = process.argv.slice(2);
if (!url || !out) { console.error('usage: node dl.mjs <url> <outfile>'); process.exit(2); }

fs.mkdirSync(path.dirname(out), { recursive: true });

async function head(u) {
  const r = await fetch(u, { method: 'HEAD', redirect: 'follow' });
  return { status: r.status, len: Number(r.headers.get('content-length') || 0), final: r.url };
}

const h = await head(url);
const total = h.len;
let have = fs.existsSync(out) ? fs.statSync(out).size : 0;
if (total && have === total) { console.log(`SKIP already complete ${out} (${total} bytes)`); process.exit(0); }
if (have > 0 && total && have > total) { fs.rmSync(out); have = 0; }

console.log(`GET ${url}\n  -> ${out}\n  total=${total} have=${have}`);

const headers = {};
if (have > 0) headers.Range = `bytes=${have}-`;

const res = await fetch(url, { headers, redirect: 'follow' });
if (!res.ok && res.status !== 206) { console.error(`HTTP ${res.status}`); process.exit(1); }

const fh = fs.openSync(out, have > 0 ? 'a' : 'w');
const reader = res.body.getReader();
let got = have;
let lastLog = 0;
const t0 = Date.now();
try {
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    fs.writeSync(fh, Buffer.from(value));
    got += value.length;
    const now = Date.now();
    if (now - lastLog > 3000) {
      lastLog = now;
      const mb = (got / 1048576).toFixed(1);
      const pct = total ? ((got / total) * 100).toFixed(1) + '%' : '?';
      const spd = (got - have) / 1048576 / ((now - t0) / 1000);
      console.log(`  ${mb}MB ${pct} ${spd.toFixed(2)}MB/s`);
    }
  }
} finally {
  fs.closeSync(fh);
}
const size = fs.statSync(out).size;
console.log(`DONE ${out} ${size} bytes`);
if (total && size !== total) { console.error(`SIZE MISMATCH expected ${total}`); process.exit(3); }
