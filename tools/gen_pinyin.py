#!/usr/bin/env python3
"""Génère app/src/main/assets/pinyin_chars.txt et pinyin_words.txt (pinyin avec marques de ton) pour l'affichage du pinyin.
Nécessite : pip install pypinyin. À relancer après avoir ajouté / modifié des textes chinois dans les sources .kt.
- pinyin_chars.txt : « caractère<TAB>pinyin » (lecture par défaut) pour les 6763 caractères GB2312 + tous ceux des sources.
- pinyin_words.txt : « mot<TAB>py1 py2 … » pour les mots / fenêtres de 2 à 4 caractères où la lecture dans le contexte des textes
  de l'appli diffère de la lecture par défaut (caractères polyphones : 行, 长, 得, 了, 重…)."""
import re, glob, os
from pypinyin import pinyin, lazy_pinyin, Style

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
