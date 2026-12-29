#!/usr/bin/env python3
"""Génère app/src/main/assets/pinyin_chars.txt et pinyin_words.txt (pinyin avec marques de ton) pour l'affichage du pinyin.
Nécessite : pip install pypinyin==0.55.0. À relancer après avoir ajouté / modifié des textes chinois dans les sources .kt.
- pinyin_chars.txt : « caractère<TAB>pinyin » (lecture par défaut) pour les 6763 caractères GB2312 + tous ceux des sources.
- pinyin_words.txt : « mot<TAB>py1 py2 … » pour les mots / fenêtres de 2 à 4 caractères où la lecture dans le contexte des textes
  de l'appli diffère de la lecture par défaut (caractères polyphones : 行, 长, 得, 了, 重…)."""
import re, glob, os
from pypinyin import pinyin, lazy_pinyin, Style, load_single_dict, load_phrases_dict

# Corrections des lectures fausses de pypinyin sur les textes de l'appli (assets produits avec pypinyin 0.55.0).
# Lecture par défaut changée (la première de la liste) ; les mots connus de pypinyin (增长, 因为…) gardent la leur.
load_single_dict({ord("长"): "cháng,zhǎng", ord("为"): "wéi,wèi"})
# Mots absents ou mal découpés (长按, 为 sont réglés par les lectures par défaut ci-dessus).
FIXES = """重置 chóng zhì
重来 chóng lái
都会 dōu huì
切换 qiē huàn
可调 kě tiáo
调短 tiáo duǎn
请调高 qǐng tiáo gāo
转环 zhuàn huán
靠得 kào de
更易 gèng yì
丢失 diū shī
当前 dāng qián
项目 xiàng mù
两行 liǎng háng
各行 gè háng
行宽 háng kuān
圈次行 quān cì háng
标准差 biāo zhǔn chā
用时差 yòng shí chā
选中 xuǎn zhòng
每行 měi háng
子菜单 zǐ cài dān"""
load_phrases_dict({l.split()[0]: [[p] for p in l.split()[1:]] for l in FIXES.splitlines()})

root = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
src = os.path.join(root, "app/src/main/java/com/example/chrono")
out = os.path.join(root, "app/src/main/assets")
os.makedirs(out, exist_ok=True)
cjk = re.compile(r"[一-鿿]+")
runs = []
chars = set()
for f in glob.glob(src + "/*.kt"):
    t = open(f, encoding="utf-8").read()
    for m in cjk.finditer(t):
        runs.append(m.group()); chars.update(m.group())
for hi in range(0xB0, 0xF8):
    for lo in range(0xA1, 0xFF):
        try: chars.add(bytes([hi, lo]).decode("gb2312"))
        except Exception: pass

def default(c):
    return pinyin(c, style=Style.TONE, heteronym=False)[0][0]

dflt = {c: default(c) for c in sorted(chars)}
with open(out + "/pinyin_chars.txt", "w", encoding="utf-8") as fo:
    for c, p in dflt.items(): fo.write(f"{c}\t{p}\n")

words = {}
for run in set(runs):
    ctx = lazy_pinyin(run, style=Style.TONE)
    if len(ctx) != len(run): continue
    for i, c in enumerate(run):
        if ctx[i] == dflt.get(c): continue
        for n in (2, 3, 4):
            ok = False
            for s in range(max(0, i - n + 1), i + 1):
                w = run[s:s + n]
                if len(w) < n: continue
                if lazy_pinyin(w, style=Style.TONE)[i - s] == ctx[i]:
                    words[w] = " ".join(lazy_pinyin(w, style=Style.TONE)); ok = True; break
            if ok: break
        else:
            words[run[i:i+1]] = ctx[i]
with open(out + "/pinyin_words.txt", "w", encoding="utf-8") as fo:
    for w, p in sorted(words.items()): fo.write(f"{w}\t{p}\n")
print(len(dflt), "caractères,", len(words), "mots")
