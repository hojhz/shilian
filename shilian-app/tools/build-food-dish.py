#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""食练 · 中餐菜品库生成脚本

输入：data/china-recipes-3302.csv
  数据源：Scientific Data (2026) "Comprehensive nutritional, environmental, and economic
  assessment for 3,302 recipes in China"（六个菜系：鲁、苏、浙、闽、湘、徽）
  https://doi.org/10.1038/s41597-026-07432-8  ·  Figshare: 10.6084/m9.figshare.29977027
  我们从 Figshare 的 Nutritional_content-unit.xlsx / Environmental_footprint-unit.xlsx 里
  按 (Cuisine type, Dish_name) 对齐：热量等是整道菜的总量，Weight (g) 是整道菜的重量，
  于是 per100g = 总量 / 重量 * 100；常用份量 g = 重量 / Serving。
  去重后共 3274 道（源表 3302 条，同菜系同名去重、缺失重量/中文名跳过）。
输出：web/food-dish.js → window.SL_FOOD_DISH
  每条：[id, nm, 分类, kcal, 蛋白, 碳水, 脂肪, 常用份量g, 拼音全拼, 拼音首字母, 别名]
"""
import csv
import json
import re
from pathlib import Path

from pypinyin import lazy_pinyin, Style

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / 'data' / 'china-recipes-3302.csv'
OUT = ROOT / 'web' / 'food-dish.js'


def pinyin_of(name):
    clean = re.sub(r'[^\u4e00-\u9fffA-Za-z0-9]', '', name)
    return (''.join(lazy_pinyin(clean, errors='ignore')).lower(),
            ''.join(lazy_pinyin(clean, style=Style.FIRST_LETTER, errors='ignore')).lower())


def main():
    rows = list(csv.DictReader(open(SRC, encoding='utf-8', newline='')))
    items = []
    for r in rows:
        nm = (r.get('dish_name') or '').strip()
        if not nm:
            continue
        cuisine = (r.get('cuisine') or '').strip()
        display = nm + ('（%s）' % cuisine if cuisine else '')
        py, pyi = pinyin_of(display)
        alias = ' '.join(x for x in [cuisine, r.get('dish_en', '')] if x).lower()
        items.append([
            r['id'], display, '菜品', float(r['kcal100']), float(r['p100']),
            float(r['c100']), float(r['f100']), int(r['g']), py, pyi, alias
        ])
    OUT.write_text(
        '/* 食练 · 中餐菜品库（自动生成，勿手改）\n'
        ' * 来源：Scientific Data 3302 recipes in China（DOI 10.1038/s41597-026-07432-8，Figshare 29977027）\n'
        ' * 生成：python tools/build-food-dish.py  →  本文件\n'
        ' * 列：[id, 名称, 分类, kcal, 蛋白, 碳水, 脂肪, 常用份量g, 拼音全拼, 拼音首字母, 别名]\n'
        ' */\n'
        'window.SL_FOOD_DISH = ' + json.dumps(items, ensure_ascii=False, separators=(',', ':')) + ';\n',
        encoding='utf-8'
    )
    print('rows', len(rows), 'written', len(items), '->', OUT)


if __name__ == '__main__':
    main()
