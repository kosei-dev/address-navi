# -*- coding: utf-8 -*-
"""
Geolonia 住所データ v2 の市区町村JSONを、アプリの辞書に取り込む。

v2 はデジタル庁のアドレス・ベース・レジストリが元で、
同梱辞書(v1)より町名も小字も充実している。ただし全国分をまとめて配布する
形になっていないので、実際に配るエリアの市だけを差し替えて使う。

■ JSONの取り方
   ブラウザで下記を開き、保存する（市区町村名はURLエンコードされる）。
   https://japanese-addresses-v2.geoloniamaps.com/api/ja/愛知県/岡崎市.json

■ 使い方
   python3 merge_v2.py jp_addresses.tsv.gz 愛知県 岡崎市 岡崎市.json
   python3 merge_v2.py jp_addresses.tsv.gz 愛知県 安城市 安城市.json
   （繰り返し実行すれば市を足していける）

   書き換わった jp_addresses.tsv.gz を
   app/src/main/assets/ に上書きし、Clean してからビルドする。
"""
import sys, json, gzip, os, collections, shutil

def main():
    if len(sys.argv) != 5:
        print(__doc__)
        sys.exit(1)
    dict_path, pref, city, json_path = sys.argv[1:5]
    key = pref + city

    data = json.load(open(json_path, encoding="utf-8"))["data"]

    towns = {}
    koaza = collections.defaultdict(set)
    for x in data:
        o = (x.get("oaza_cho") or "").strip()
        if len(o) < 2:
            continue
        p = x.get("point")
        if p and o not in towns:
            towns[o] = (p[1], p[0])          # v2 は [経度, 緯度] の順
        k = (x.get("koaza") or "").strip().lstrip("字")
        if 1 <= len(k) <= 8:
            koaza[o].add(k)

    if not towns:
        print("町名を1件も取れなかった。JSONの形式を確認すること。")
        sys.exit(1)

    # 座標の無い町名は市の中心で代用する
    lat = sum(v[0] for v in towns.values()) / len(towns)
    lon = sum(v[1] for v in towns.values()) / len(towns)
    for x in data:
        o = (x.get("oaza_cho") or "").strip()
        if len(o) >= 2 and o not in towns:
            towns[o] = (lat, lon)

    out, replaced = [], False
    with gzip.open(dict_path, "rt", encoding="utf-8") as f:
        for line in f:
            p = line.rstrip("\n").split("\t")
            if p[0] == "T" and p[1] == key:
                body = ",".join(f"{t}|{v[0]:.5f}|{v[1]:.5f}" for t, v in sorted(towns.items()))
                out.append(f"T\t{key}\t{p[2]}\t{p[3]}\t{body}")
                for t in sorted(koaza):
                    out.append(f"K\t{key}\t{t}\t" + ",".join(sorted(koaza[t])))
                replaced = True
            elif p[0] == "K" and p[1] == key:
                continue                      # 旧の小字は捨てる
            else:
                out.append(line.rstrip("\n"))

    if not replaced:
        print(f"辞書に「{key}」が見つからなかった。県名・市名の表記を確認すること。")
        print("（政令市は「名古屋市中村区」のように区まで含める）")
        sys.exit(1)

    shutil.copy(dict_path, dict_path + ".bak")
    with gzip.open(dict_path, "wt", encoding="utf-8", compresslevel=9) as g:
        g.write("\n".join(out) + "\n")

    size = os.path.getsize(dict_path) / 1024 / 1024
    print(f"{key} を差し替えた: 町名 {len(towns)}件 / 小字を持つ町名 {len(koaza)}件")
    print(f"辞書サイズ: {size:.2f} MB （元のファイルは .bak に退避）")

if __name__ == "__main__":
    main()
