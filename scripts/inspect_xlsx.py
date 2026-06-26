import zipfile
import xml.etree.ElementTree as ET
from pathlib import Path

NS = {"m": "http://schemas.openxmlformats.org/spreadsheetml/2006/main"}


def col_index(col: str) -> int:
    n = 0
    for ch in col:
        n = n * 26 + (ord(ch.upper()) - ord("A") + 1)
    return n - 1


def read_xlsx(path):
    path = Path(path)
    with zipfile.ZipFile(path) as z:
        shared = []
        if "xl/sharedStrings.xml" in z.namelist():
            root = ET.fromstring(z.read("xl/sharedStrings.xml"))
            for si in root.findall(".//m:si", NS):
                texts = [t.text or "" for t in si.findall(".//m:t", NS)]
                shared.append("".join(texts))

        sheet = ET.fromstring(z.read("xl/worksheets/sheet1.xml"))
        rows = []
        for row in sheet.findall(".//m:sheetData/m:row", NS):
            cells = {}
            for c in row.findall("m:c", NS):
                ref = c.get("r", "")
                col = "".join(ch for ch in ref if ch.isalpha())
                t = c.get("t")
                v_el = c.find("m:v", NS)
                if v_el is None:
                    val = ""
                elif t == "s":
                    val = shared[int(v_el.text)]
                else:
                    val = v_el.text or ""
                cells[col_index(col)] = val
            if cells:
                max_col = max(cells)
                ordered = [cells.get(i, "") for i in range(max_col + 1)]
                rows.append(ordered)
        return rows


base = Path(r"d:\AAAAA-小学期项目\智能分析工具")
for name in ["国家平台实习数据_脱敏版.xlsx", "CA平台实习数据_脱敏版.xlsx"]:
    p = base / name
    print("=" * 60)
    print(name)
    if not p.exists():
        print("FILE NOT FOUND")
        continue
    rows = read_xlsx(p)
    print(f"total rows: {len(rows)}")
    for i, row in enumerate(rows[:5]):
        print(f"row {i + 1} ({len(row)} cols): {row}")
