#!/usr/bin/env python3
"""Builds app/src/main/assets/hi_translit.tsv, the lookup behind Hindi transliteration typing.

People write Hindi in Latin letters loosely: "karna" for करना, "nahi" for नहीं, "acha" or "accha" for अच्छा. A
letter-by-letter conversion cannot get those right, so typing goes through a lookup instead: every word of a Hindi
word-frequency list is reduced to a rough consonant "skeleton", and what is typed is reduced the same way
(HindiTransliterator.skeleton in the app, which must stay in step with latin_skeleton below). When several words
share a skeleton, the most frequent one wins.

Usage: make_lexicon.py hi_full.txt
The word list is hi_full.txt from https://github.com/hermitdave/FrequencyWords (content/2018/hi), word counts from
film and TV subtitles, licensed CC BY-SA 4.0. Lines are "word count".
"""
import itertools
import re
import sys
from pathlib import Path

# Every sound is one character, so that "kh" (ख, written K) cannot be confused with k then h (as in कहना).
CONSONANTS = {
    "क": "k", "ख": "K", "ग": "g", "घ": "G", "ङ": "n", "च": "c", "छ": "c", "ज": "j", "झ": "J", "ञ": "n",
    "ट": "t", "ठ": "T", "ड": "d", "ढ": "D", "ण": "n", "त": "t", "थ": "T", "द": "d", "ध": "D", "न": "n",
    "प": "p", "फ": "f", "ब": "b", "भ": "B", "म": "m", "य": "y", "र": "r", "ल": "l", "व": "v",
    "श": "S", "ष": "S", "स": "s", "ह": "h",
}
# Letters written with a dot below (nukta). A tuple lists the ways people spell the sound.
NUKTA = {"क": "k", "ख": "K", "ग": "g", "ज": ("z", "j"), "ड": ("r", "d"), "ढ": "D", "फ": "f"}
PRECOMPOSED_NUKTA = {"क़": "क", "ख़": "ख", "ग़": "ग", "ज़": "ज", "ड़": "ड", "ढ़": "ढ", "फ़": "फ"}
VOWELS = {
    "इ": "i", "ई": "i", "उ": "u", "ऊ": "u", "ए": "e", "ऐ": "E", "ओ": "o", "औ": "O", "ऑ": "o",
    "ि": "i", "ी": "i", "ु": "u", "ू": "u", "े": "e", "ै": "E", "ो": "o", "ौ": "O", "ॉ": "o", "ॅ": "e",
}
LONG_A, NASAL = "<aa>", "<n>"
VOWEL_TOKENS = {"A", "E", "O", "i", "u", "e", "o"}
LABIALS = {"p", "f", "b", "B"}


def devanagari_tokens(word):
    """The word as skeleton tokens; a tuple in the list is a choice between spellings. None if not plain Hindi."""
    for precomposed, base in PRECOMPOSED_NUKTA.items():
        word = word.replace(precomposed, base + "़")
    word = word.replace("ज्ञ", "\x01")   # "gy" as in ज्ञान, gyan
    tokens = []
    i = 0
    while i < len(word):
        ch = word[i]
        following = word[i + 1] if i + 1 < len(word) else ""
        if ch == "\x01":
            tokens.append("Y")
        elif ch in CONSONANTS:
            if following == "़" and ch in NUKTA:
                tokens.append(NUKTA[ch])
                i += 1
            elif ch == "म" and following == "्" and CONSONANTS.get(word[i + 2:i + 3]) in LABIALS:
                tokens.append("n")   # the nasal of सम्भव is spelled n or m; n is the common form
            else:
                tokens.append(CONSONANTS[ch])
        elif ch in ("अ", "आ"):
            tokens.append("A" if not tokens else LONG_A)
        elif ch == "ा":
            tokens.append(LONG_A)
        elif ch in ("ऋ", "ृ"):
            tokens += ["r", "i"]
        elif ch in VOWELS:
            tokens.append(VOWELS[ch])
        elif ch in ("ं", "ँ"):
            tokens.append(NASAL)
        elif ch in ("्", "ः", "़", "\u200c", "\u200d"):
            pass
        else:
            return None
        i += 1
    return tokens


def finish(tokens):
    """Shared by both sides: drops the y of "iya"/"iye", and joins."""
    out = []
    for index, token in enumerate(tokens):
        following = tokens[index + 1] if index + 1 < len(tokens) else ""
        if token == "y" and out and out[-1] == "i" and following in VOWEL_TOKENS:
            continue
        out.append(token)
    return "".join(out)


def without_doubles(skeleton):
    """A doubled consonant written once: "acha" for "accha"."""
    return re.sub(r"([^AEOiueo])\1", r"\1", skeleton)


def devanagari_skeletons(word):
    """(exact, loose): the skeletons of a word written carefully ("kaam"), and of looser spellings ("kam")."""
    tokens = devanagari_tokens(word)
    if not tokens:
        return set(), set()
    last = len(tokens) - 1

    def spellings(medial_long_a):
        choices = []
        for index, token in enumerate(tokens):
            if isinstance(token, tuple):
                choices.append(token)
            elif token == LONG_A:
                # A long a at the end of a word is always written ("mera"); inside, as "aa" or just "a".
                choices.append(("A",) if index == last else medial_long_a)
            elif token == NASAL:
                choices.append(("n", "") if index == last else ("n",))
            else:
                choices.append((token,))
        return {finish([t for t in combination if t]) for combination in itertools.islice(itertools.product(*choices), 32)}

    exact = spellings(("A",))
    loose = spellings(("A", ""))
    # "bhai" for भाई and "chai" for चाय: a long a running into i or y is written "ai"; likewise "au".
    loose |= {re.sub(r"A(i|y$)", "E", k) for k in loose} | {re.sub(r"Au", "O", k) for k in loose}
    loose |= {without_doubles(k) for k in loose}
    return exact, loose - exact


LATIN_TOKENS = [
    ("cchh", "cc"), ("chh", "c"), ("cch", "cc"), ("ch", "c"),
    ("kh", "K"), ("gh", "G"), ("jh", "J"), ("th", "T"), ("dh", "D"), ("bh", "B"), ("sh", "S"), ("ph", "f"),
    ("gy", "Y"),
    ("aa", "A"), ("ai", "E"), ("au", "O"), ("ou", "O"), ("ee", "i"), ("ii", "i"), ("oo", "u"), ("uu", "u"), ("ei", "e"),
    ("a", "a"), ("i", "i"), ("u", "u"), ("e", "e"), ("o", "o"),
    ("c", "k"), ("q", "k"), ("w", "v"), ("x", "ks"),
]


def latin_skeleton(text):
    """What HindiTransliterator.skeleton does in the app; used here only to check the lexicon."""
    text = re.sub(r"[^a-z]", "", text.lower())
    tokens = []
    i = 0
    while i < len(text):
        for spelling, token in LATIN_TOKENS:
            if text.startswith(spelling, i):
                tokens.append(token)
                i += len(spelling)
                break
        else:
            tokens.append(text[i])
            i += 1
    for index in range(len(tokens) - 1):
        if tokens[index] == "m" and tokens[index + 1] in LABIALS:
            tokens[index] = "n"
    last = len(tokens) - 1
    kept = []
    for index, token in enumerate(tokens):
        if token == "a":
            # An a that starts or ends a word, or runs into another vowel ("jao"), is a long a. Elsewhere inside a
            # word it may be the silent vowel every consonant carries, so it says nothing.
            if index == 0 or index == last or tokens[index + 1] in VOWEL_TOKENS:
                kept.append("A")
        else:
            kept.append(token)
    return finish(kept)


MINIMUM_COUNT = 3
MUCH_MORE_COMMON = 20

CHECKS = {
    "namaste": "नमस्ते", "kya": "क्या", "hai": "है", "hain": "हैं", "nahi": "नहीं", "nahin": "नहीं", "main": "मैं",
    "mera": "मेरा", "karna": "करना", "aap": "आप", "aur": "और", "bahut": "बहुत", "accha": "अच्छा", "acha": "अच्छा",
    "theek": "ठीक", "kaise": "कैसे", "dost": "दोस्त", "pyaar": "प्यार", "pyar": "प्यार", "ghar": "घर", "pani": "पानी",
    "paani": "पानी", "kiya": "किया", "liye": "लिए", "shukriya": "शुक्रिया", "dhanyavaad": "धन्यवाद", "tum": "तुम",
    "mein": "में", "bhi": "भी", "raha": "रहा", "kaam": "काम", "kam": "कम", "hindi": "हिंदी", "tha": "था", "thi": "थी",
    "kuch": "कुछ", "koi": "कोई", "yahan": "यहाँ", "kahan": "कहाँ", "phir": "फिर", "sab": "सब", "mujhe": "मुझे",
    "tumhara": "तुम्हारा", "bhai": "भाई", "chai": "चाय", "papa": "पापा", "sunna": "सुनना", "pakka": "पक्का",
    "padhai": "पढ़ाई", "jao": "जाओ", "achha": "अच्छा", "zaroor": "ज़रूर", "khana": "खाना", "chalo": "चलो", "dekho": "देखो", "sunno": "सुनो",
    "kripya": "कृपया", "samay": "समय", "log": "लोग", "baat": "बात", "abhi": "अभी", "kyonki": "क्योंकि",
}


def main():
    source = Path(sys.argv[1])
    exact_best, loose_best = {}, {}   # skeleton -> (frequency, word)

    def offer(best, skeleton, frequency, word):
        current = best.get(skeleton)
        # ties go to the shorter word, the plainer spelling
        if skeleton and (current is None or (frequency, -len(word)) > (current[0], -len(current[1]))):
            best[skeleton] = (frequency, word)

    for line in source.read_text(encoding="utf-8").splitlines():
        parts = line.split()
        if len(parts) != 2 or not parts[1].isdigit():
            continue
        word, frequency = parts[0], int(parts[1])
        if frequency < MINIMUM_COUNT:
            continue   # words seen once or twice are mostly typing mistakes
        exact, loose = devanagari_skeletons(word)
        for skeleton in exact:
            offer(exact_best, skeleton, frequency, word)
        for skeleton in loose:
            offer(loose_best, skeleton, frequency, word)

    target = Path(__file__).resolve().parents[2] / "app/src/main/assets/hi_translit.tsv"
    # A carefully spelled word wins over a loose match; a loose line is marked with "~" and is only consulted
    # when there is no exact line for the skeleton.
    # The exception: a rare word must not shadow a very common one that is merely spelled loosely (तुमहरा, seen
    # a handful of times, against तुम्हारा for "tumhara").
    for skeleton, (frequency, word) in loose_best.items():
        if skeleton in exact_best and frequency > MUCH_MORE_COMMON * exact_best[skeleton][0]:
            exact_best[skeleton] = (frequency, word)
    lines = [f"{skeleton}\t{word}" for skeleton, (_, word) in sorted(exact_best.items())]
    lines += [f"~{skeleton}\t{word}" for skeleton, (_, word) in sorted(loose_best.items()) if skeleton not in exact_best]
    target.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"{len(lines)} skeletons -> {target}")

    def lookup(typed):
        for skeleton in (latin_skeleton(typed), without_doubles(latin_skeleton(typed))):
            found = exact_best.get(skeleton) or loose_best.get(skeleton)
            if found:
                return found[1]
        return None

    wrong = {typed: (lookup(typed), expected) for typed, expected in CHECKS.items() if lookup(typed) != expected}
    print(f"checks: {len(CHECKS) - len(wrong)}/{len(CHECKS)} right")
    for typed, (got, expected) in wrong.items():
        print(f"  {typed} [{latin_skeleton(typed)}] -> {got}, expected {expected}")


if __name__ == "__main__":
    main()
