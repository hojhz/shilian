/* 本地预览：把 .preview/ 里的页面复制成 _p-*.html，并注入
 *   1) 一段 sl.profile.v1 / sl.goal.v1 / 假记录，否则 shell.js 的 gate() 会直接踢去引导页
 *   2) window.SLPH 桩，让 meal-add 在没有 Capacitor 的情况下也能显示照片
 * 只用来看版式，不进 APK。
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const P = path.resolve(HERE, '..', '.preview');

const PNG = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAgAAAAICAYAAADED76LAAAAFUlEQVQoz2P8z8Dwn4GKgIlhFIwCAG3RAQ9n0pM9AAAAAElFTkSuQmCC';

const PROF = { start: '2026-12-13', done: 1, name: '示例用户', sex: 'm', age: 21, h: 178, w: 70, act: 1.375, goalW: 68 };
const GOAL = { kcal: 2100, p: 150, c: 220, f: 60 };
const MEAL = {
  '2026-12-13': [
    { id: 'a1', grp: 'breakfast', time: '08:10', nm: '燕麦 + 鸡蛋', items: [{ nm: '燕麦', g: 60 }, { nm: '鸡蛋', g: 100 }], kcal: 388, p: 20.2, c: 48.6, f: 11.4, g: 160, note: '', photo: 'm20261213-081001.jpg' },
    { id: 'a2', grp: 'lunch', time: '12:30', nm: '鸡胸肉 + 米饭', items: [{ nm: '鸡胸肉', g: 150 }, { nm: '米饭', g: 200 }], kcal: 480, p: 51, c: 52, f: 6, g: 350, note: '', photo: '' },
    { id: 'a3', grp: 'snack', time: '15:40', nm: '酸奶', items: [{ nm: '酸奶', g: 150 }], kcal: 108, p: 5, c: 12, f: 4, g: 150, note: '', photo: '' }
  ]
};
const BASKET = { grp: 'lunch', date: '2026-12-13', items: [{ nm: '鸡胸肉', g: 150, kcal: 248, p: 46, c: 0, f: 5 }, { nm: '米饭', g: 200, kcal: 232, p: 5, c: 52, f: 1 }], photo: 'm20261213-120001.jpg' };
const CF = [
  { id: 'cf1', nm: '老妈牌红烧肉', cat: '菜品', kcal: 472, p: 14, c: 8, f: 42, g: 150 },
  { id: 'cf2', nm: '食堂糖醋里脊', cat: '菜品', kcal: 290, p: 16, c: 22, f: 15, g: 120 }
];

const seed = '<script>(function(){' +
  'localStorage.setItem("sl.profile.v1",' + JSON.stringify(JSON.stringify(PROF)) + ');' +
  'localStorage.setItem("sl.goal.v1",' + JSON.stringify(JSON.stringify(GOAL)) + ');' +
  'localStorage.setItem("sl.meal.v1",' + JSON.stringify(JSON.stringify(MEAL)) + ');' +
  'localStorage.setItem("sl.basket.v1",' + JSON.stringify(JSON.stringify(BASKET)) + ');' +
  'localStorage.setItem("sl.food.custom.v1",' + JSON.stringify(JSON.stringify(CF)) + ');' +
  '})();</script>';

const stub = '<script>window.SLPH={native:function(){return false;},' +
  'urls:function(n){var m={};n.forEach(function(x){m[x]="' + PNG + '";});return Promise.resolve(m);},' +
  'url:function(n){return Promise.resolve("' + PNG + '");},' +
  'shot:function(){return Promise.resolve(null);},album:function(){return Promise.resolve(null);}};<' + '/script>';

const PAGES = [
  ['meal-add.html', '_p-mealadd.html'],
  ['meal-log.html', '_p-meallog.html'],
  ['exercise-picker.html', '_p-expicker.html'],
  ['custom-food.html', '_p-cfood.html']
];

for (const [src, dst] of PAGES) {
  let h = fs.readFileSync(path.join(P, src), 'utf8');
  h = h.replace('<link rel="stylesheet" href="tokens.css">', seed + '\n<link rel="stylesheet" href="tokens.css">');
  if (src.startsWith('meal-')) {
    h = h.replace('<script src="sl-photo.js"></script>', stub);
  }
  fs.writeFileSync(path.join(P, dst), h);
}
console.log('preview seed ok:', PAGES.map((p) => p[1]).join(', '));
