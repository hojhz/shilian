# -*- coding: utf-8 -*-
"""
把旧版 web 食物库（food-extra.js / food-dish.js + sl-data.js 内置 62 条）
转成 Android 原生用的 assets/food.json。

用法（在 shilian-native 目录下）：
    python tools/build_food.py

输入（只读，不改旧工程）：
    ../shilian-app/web/sl-data.js     内置 62 条 RAW
    ../shilian-app/web/food-extra.js  window.SL_FOOD_EXTRA / window.SL_FOOD_PY
    ../shilian-app/web/food-dish.js   window.SL_FOOD_DISH

输出：
    app/src/main/assets/food.json

food.json 结构（体积优先，运行时 SlData 加载后转成 Food 对象）：
    {
      "ver": 1,
      "items": [ [id, nm, cat, kcal, p, c, f, g, py, pyi, alias], ... ]
    }
字段与旧版 SLD.FOOD 一致：kcal/p/c/f 都是「每 100g」，g 是常用份量(g)。
"""
import io
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)                      # shilian-native
WEB = os.path.normpath(os.path.join(ROOT, '..', 'shilian-app', 'web'))
OUT = os.path.join(ROOT, 'app', 'src', 'main', 'assets', 'food.json')


def read(name):
    with io.open(os.path.join(WEB, name), 'r', encoding='utf-8') as f:
        return f.read()


def js_assign(text, marker):
    """取出 `window.XXX = ...;` 里的 JSON 字面量（数组或对象）。"""
    at = text.find(marker)
    if at < 0:
        raise SystemExit('找不到 %s' % marker)
    start = at + len(marker)
    while text[start] in ' \t\r\n':
        start += 1
    if text[start] == '[':
        end = text.find('];', start) + 1
    elif text[start] == '{':
        end = text.find('};', start) + 1
    else:
        raise SystemExit('%s 不是数组/对象' % marker)
    return json.loads(text[start:end])


def num(v, nd=1):
    """数值统一：整数就去掉小数，否则保留 1 位。"""
    try:
        x = float(v)
    except Exception:
        x = 0.0
    if x == int(x):
        return int(x)
    return round(x, nd)


def main():
    data_js = read('sl-data.js')
    m = re.search(r'var\s+RAW\s*=\s*(\[.*?\]);', data_js, re.S)
    if not m:
        raise SystemExit('sl-data.js 里找不到 RAW')
    # 去掉注释块（/* ... */ 与行内 // ...）
    body = re.sub(r'/\*.*?\*/', '', m.group(1), flags=re.S)
    body = re.sub(r'//[^\n]*', '', body)
    body = re.sub(r"'([^']*)'", lambda x: json.dumps(x.group(1), ensure_ascii=False), body)
    body = re.sub(r',\s*([\]}])', r'\1', body)
    raw = json.loads(body)

    extra_txt = read('food-extra.js')
    extra = js_assign(extra_txt, 'window.SL_FOOD_EXTRA = ')
    food_py = js_assign(extra_txt, 'window.SL_FOOD_PY = ')
    dish = js_assign(read('food-dish.js'), 'window.SL_FOOD_DISH = ')

    items = []
    seen = set()

    # 1) 内置 62 条：id 原样，拼音从 SL_FOOD_PY 补
    for r in raw:
        fid, nm, cat, kcal, p, c, f, g = r[0], r[1], r[2], r[3], r[4], r[5], r[6], r[7]
        py, pyi = '', ''
        if nm in food_py:
            py = food_py[nm][0] or ''
            pyi = food_py[nm][1] or ''
        items.append([fid, nm, cat, num(kcal), num(p), num(c), num(f), num(g), py, pyi, ''])
        seen.add(fid)

    # 2) 扩展库：id = 'cn-' + foodCode
    for r in extra:
        fid = 'cn-' + str(r[0])
        if fid in seen:
            continue
        items.append([fid, r[1], r[2], num(r[3]), num(r[4]), num(r[5]), num(r[6]), num(r[7]),
                      r[8] or '', r[9] or '', r[10] or ''])
        seen.add(fid)

    # 3) 中餐菜品库：id 已是 cdXXXX
    for r in dish:
        fid = str(r[0])
        if fid in seen:
            continue
        items.append([fid, r[1], r[2], num(r[3]), num(r[4]), num(r[5]), num(r[6]), num(r[7]),
                      r[8] or '', r[9] or '', r[10] or ''])
        seen.add(fid)

    out = {'ver': 1, 'items': items}
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with io.open(OUT, 'w', encoding='utf-8', newline='\n') as f:
        f.write(json.dumps(out, ensure_ascii=False, separators=(',', ':')))

    cats = {}
    for it in items:
        cats[it[2]] = cats.get(it[2], 0) + 1
    print('food.json 写入 %s' % OUT)
    print('共 %d 条（内置 %d + 扩展 %d + 菜品 %d）' % (len(items), len(raw), len(extra), len(dish)))
    print('分类：' + ', '.join('%s=%d' % (k, v) for k, v in sorted(cats.items(), key=lambda x: -x[1])))
    print('体积：%.1f KB' % (os.path.getsize(OUT) / 1024.0))


if __name__ == '__main__':
    main()
