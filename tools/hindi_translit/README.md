# Hindi transliteration data

`make_lexicon.py` builds `app/src/main/assets/hi_translit.tsv`, the lookup that turns Hindi typed in Latin letters
("namaste") into Devanagari (नमस्ते). The script explains how.

```bash
python3 make_lexicon.py hi_full.txt
```

`hi_full.txt` is the Hindi word-count list from [FrequencyWords](https://github.com/hermitdave/FrequencyWords)
(`content/2018/hi/hi_full.txt`) by Hermit Dave, built from OpenSubtitles and licensed
[CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). The generated lookup is derived from it and is
distributed under the same terms as the rest of TinyKey (GPL-3.0, which CC BY-SA 4.0 material may be adapted into).

The script ends by checking a list of everyday words; all of them should come out right.
