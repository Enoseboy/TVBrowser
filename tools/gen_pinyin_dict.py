# -*- coding: utf-8 -*-
"""Generate the pinyin dictionary asset for TVBrowser's built-in IME.

Sources:
  - jieba dict.txt (word + frequency) for ranking: https://raw.githubusercontent.com/fxsjy/jieba/master/jieba/dict.txt
    (put it next to this script as jieba_dict.txt, or edit DICT_TXT below)
  - pypinyin (pip install pypinyin) for readings (phrase-aware, no tones)

Usage:
  python tools/gen_pinyin_dict.py app/src/main/assets/pinyin.txt 6500 30000

Output format (assets/pinyin.txt):
  #syllables: a ai an ...            standard 412 syllables (ü written as v)
  <char>:<py1>,<py2> ...             chars, ordered by frequency; first reading = primary
  ---
  <word>:<syl1> <syl2> ...           phrases, syllables space separated, ordered by frequency

PinyinDict.java indexes phrases by joined pinyin, by initials (简拼) and by syllable-aligned prefix.
"""
import io
import os
import sys

from pypinyin import pinyin, Style

HERE = os.path.dirname(os.path.abspath(__file__))
DICT_TXT = os.path.join(HERE, "jieba_dict.txt")
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, "pinyin.txt")
MAX_CHARS = int(sys.argv[2]) if len(sys.argv) > 2 else 6500
MAX_WORDS = int(sys.argv[3]) if len(sys.argv) > 3 else 20000

CJK = lambda ch: "\u4e00" <= ch <= "\u9fff"
OK_PY = lambda s: s and all("a" <= c <= "z" for c in s)


def norm(s):
    return s.replace("ü", "v").lower()


def readings_of(ch):
    out = []
    for r in pinyin(ch, style=Style.NORMAL, heteronym=True)[0]:
        r = norm(r)
        if OK_PY(r) and r not in out:
            out.append(r)
    return out


# 1. standard hanyu pinyin syllables (419 without tones; ü written as v)
STANDARD = """a ai an ang ao ba bai ban bang bao bei ben beng bi bian biao bie bin bing bo bu ca cai can cang cao ce cen ceng cha chai chan chang chao che chen cheng chi chong chou chu chua chuai chuan chuang chui chun chuo ci cong cou cu cuan cui cun cuo da dai dan dang dao de dei den deng di dia dian diao die ding diu dong dou du duan dui dun duo e ei en eng er fa fan fang fei fen feng fo fou fu ga gai gan gang gao ge gei gen geng gong gou gu gua guai guan guang gui gun guo ha hai han hang hao he hei hen heng hong hou hu hua huai huan huang hui hun huo ji jia jian jiang jiao jie jin jing jiong jiu ju juan jue jun ka kai kan kang kao ke ken keng kong kou ku kua kuai kuan kuang kui kun kuo la lai lan lang lao le lei leng li lia lian liang liao lie lin ling liu lo long lou lu luan lue lun luo lv lve ma mai man mang mao me mei men meng mi mian miao mie min ming miu mo mou mu na nai nan nang nao ne nei nen neng ni nian niang niao nie nin ning niu nong nou nu nuan nue nun nuo nv nve o ou pa pai pan pang pao pei pen peng pi pian piao pie pin ping po pou pu qi qia qian qiang qiao qie qin qing qiong qiu qu quan que qun ran rang rao re ren reng ri rong rou ru rua ruan rui run ruo sa sai san sang sao se sen seng sha shai shan shang shao she shei shen sheng shi shou shu shua shuai shuan shuang shui shun shuo si song sou su suan sui sun suo ta tai tan tang tao te teng ti tian tiao tie ting tong tou tu tuan tui tun tuo wa wai wan wang wei wen weng wo wu xi xia xian xiang xiao xie xin xing xiong xiu xu xuan xue xun ya yan yang yao ye yi yin ying yo yong you yu yuan yue yun za zai zan zang zao ze zei zen zeng zha zhai zhan zhang zhao zhe zhei zhen zheng zhi zhong zhou zhu zhua zhuai zhuan zhuang zhui zhun zhuo zi zong zou zu zuan zui zun zuo""".split()
syllables = set(STANDARD)
print("syllables:", len(syllables))

# 2. load jieba words + frequencies
chars = []
words = []
with io.open(DICT_TXT, "r", encoding="utf-8") as f:
    for line in f:
        parts = line.split()
        if len(parts) < 2:
            continue
        w = parts[0]
        try:
            freq = int(parts[1])
        except ValueError:
            continue
        if not all(CJK(c) for c in w):
            continue
        if len(w) == 1:
            chars.append((freq, w))
        elif 2 <= len(w) <= 4:
            words.append((freq, w))

chars.sort(key=lambda x: (-x[0], x[1]))
words.sort(key=lambda x: (-x[0], x[1]))

# dedupe (jieba may list a word once, but be safe)
seen = set()
char_lines = []
for freq, ch in chars:
    if ch in seen:
        continue
    seen.add(ch)
    rd = [r for r in readings_of(ch) if r in syllables]
    if not rd:
        continue
    char_lines.append(ch + ":" + ",".join(rd))
    if len(char_lines) >= MAX_CHARS:
        break

seen = set()
word_lines = []
for freq, w in words:
    if w in seen:
        continue
    seen.add(w)
    syls = [norm(x[0]) for x in pinyin(w, style=Style.NORMAL)]
    if len(syls) != len(w) or any(s not in syllables for s in syls):
        continue
    if len("".join(syls)) > 24:
        continue
    word_lines.append(w + ":" + " ".join(syls))
    if len(word_lines) >= MAX_WORDS:
        break

with io.open(OUT, "w", encoding="utf-8", newline="\n") as f:
    f.write("#syllables: " + " ".join(sorted(syllables)) + "\n")
    f.write("\n".join(char_lines))
    f.write("\n---\n")
    f.write("\n".join(word_lines))
    f.write("\n")

print("chars:", len(char_lines), "words:", len(word_lines), "bytes:", os.path.getsize(OUT))
