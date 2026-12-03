"""Build an idempotent MySQL import batch from pinned public English resources."""

from __future__ import annotations

import argparse
import ast
import hashlib
import json
import re
from collections import defaultdict
from html.parser import HTMLParser
from pathlib import Path

from openpyxl import load_workbook


ENGLISH_COMMIT = "6996d60339f21501efb7796a959165e083b5a7f5"
IELTS_COMMIT = "5cef573933663c4673c6e0093f1df04e68018b1a"
CONTENT_CHUNK_CHARS = 400
MAX_EMBEDDING_TEXT_CHARS = 520


def clean(value: object) -> str:
    if value is None:
        return ""
    return re.sub(r"\s+", " ", str(value)).strip()


def sql_string(value: str) -> str:
    return "'" + value.replace("'", "''") + "'"


def add_term(target: dict, exam: str, word: str, pronunciation: str,
             meaning: str, details: str, source_file: str) -> None:
    word = clean(word)
    meaning = clean(meaning)
    if not word or meaning.casefold() in {"无", "-", "--"}:
        return
    key = (word.casefold(), clean(pronunciation).casefold(), meaning.casefold(), clean(details).casefold())
    item = target[exam].setdefault(key, {
        "word": word,
        "pronunciation": clean(pronunciation),
        "meaning": meaning,
        "details": clean(details),
        "sources": set(),
    })
    item["sources"].add(source_file)


def classify_book(relative: Path) -> list[str]:
    folder, filename = relative.parts[0], relative.name
    if folder == "3.四级":
        return ["CET4", "CET6"] if "四六级" in filename else ["CET4"]
    if folder == "4.六级":
        if "专四" in filename or "专业4级" in filename:
            return []
        if "四级" in filename or "4级" in filename:
            return ["CET4", "CET6"] if "四六级" in filename else ["CET4"]
        return ["CET6"]
    if folder == "7.雅思":
        return ["IELTS"]
    return []


def read_spreadsheets(source_root: Path) -> tuple[dict, int, int]:
    books = source_root / "lilinji" / "English"
    terms: dict = defaultdict(dict)
    book_count = row_count = 0
    for path in sorted(books.rglob("*.xlsx")):
        relative = path.relative_to(books)
        exams = classify_book(relative)
        if not exams:
            continue
        book_count += 1
        workbook = load_workbook(path, read_only=True, data_only=True)
        for sheet in workbook.worksheets:
            for row in sheet.iter_rows(values_only=True):
                values = list(row)
                if not values or clean(values[0]).casefold() in {"单词", "词汇", "词组", "词条", "word", "phrase"}:
                    continue
                word = clean(values[0])
                if not word:
                    continue
                pronunciation = " / ".join(filter(None, (clean(values[1]) if len(values) > 1 else "",
                                                         clean(values[2]) if len(values) > 2 else "")))
                meaning = clean(values[3]) if len(values) > 3 else ""
                details = clean(" ".join(clean(value) for value in values[4:] if value is not None))
                for exam in exams:
                    before = len(terms[exam])
                    add_term(terms, exam, word, pronunciation, meaning, details, relative.as_posix())
                    if len(terms[exam]) != before:
                        row_count += 1
    return terms, book_count, row_count


def chunked(items: list, size: int):
    for start in range(0, len(items), size):
        yield start, items[start:start + size]


def pack_lines(lines: list[str], max_chars: int = CONTENT_CHUNK_CHARS):
    group = []
    length = 0
    for line in lines:
        pieces = [line] if len(line) <= max_chars else line.split()
        for piece in pieces:
            if group and length + len(piece) + 1 > max_chars:
                yield group
                group = []
                length = 0
            group.append(piece)
            length += len(piece) + 1
    if group:
        yield group


def material(title: str, material_type: str, content: str, category: str,
             topic: str, source: str, source_url: str, tags: list[str],
             difficulty: int = 3) -> dict:
    return {
        "title": title,
        "material_type": material_type,
        "content": content,
        "category": category,
        "topic": topic[:255],
        "source": source[:255],
        "source_url": source_url[:1000],
        "tags": tags,
        "difficulty": difficulty,
    }


def vocabulary_materials(terms: dict) -> list[dict]:
    result = []
    folders = {"CET4": "3.%E5%9B%9B%E7%BA%A7", "CET6": "4.%E5%85%AD%E7%BA%A7", "IELTS": "7.%E9%9B%85%E6%80%9D"}
    for exam in ("CET4", "CET6", "IELTS"):
        ordered = sorted(terms.get(exam, {}).values(), key=lambda row: (row["word"].casefold(), row["meaning"].casefold()))
        entries = []
        for row in ordered:
            line = f"{row['word']} {row['pronunciation']} {row['meaning']} {row['details']}".strip()
            if len(line) <= CONTENT_CHUNK_CHARS:
                entries.append((line, row))
            else:
                pieces = (" ".join(group) for group in
                          pack_lines(line.split(), CONTENT_CHUNK_CHARS - len(row["word"]) - 16))
                entries.extend((f"{row['word']} [continued] {part}", row) for part in pieces)
        by_line = {line: row for line, row in entries}
        offset = 0
        for packed in pack_lines([line for line, _ in entries]):
            group = packed
            rows = [by_line[part] for part in group]
            end = offset + len(rows)
            books = sorted({name for row in rows for name in row["sources"]})
            tags = [f"exam:{exam}", "source-repo:lilinji/English",
                    f"source-commit:{ENGLISH_COMMIT}", "license-claim:CC-BY-NC-SA-4.0",
                    "personal-noncommercial-only", "underlying-book-rights-unverified",
                    "source-files:" + "|".join(books)]
            url = f"https://github.com/lilinji/English/tree/{ENGLISH_COMMIT}/{folders[exam]}"
            body = f"{exam} 英语词汇与释义\n词条 {offset + 1}-{end}\n" + "\n".join(group)
            result.append(material(
                f"{exam}词汇 {offset + 1:05d}-{end:05d} @{ENGLISH_COMMIT[:8]}",
                "VOCABULARY", body, exam, f"{exam}词汇 {offset + 1}-{end}",
                "GitHub lilinji/English; 仅个人非商业使用；原书权利归原作者/出版社，授权未核实",
                url, tags,
            ))
            offset = end
    return result


def parse_ielts_vocabulary(path: Path) -> list[dict]:
    grouped: dict[str, list[dict]] = defaultdict(list)
    topic = "IELTS 综合词汇"
    for raw in path.read_text(encoding="utf-8-sig").splitlines():
        line = raw.strip()
        if not line or line in {"+++", "---"}:
            continue
        fields = [part.strip() for part in line.split("|")]
        if len(fields) < 3:
            topic = line[:120]
            continue
        word, pos, meaning = fields[:3]
        example = fields[3] if len(fields) > 3 else ""
        note = " | ".join(fields[4:]) if len(fields) > 4 else ""
        if word and meaning:
            grouped[topic].append({"word": word, "pos": pos, "meaning": meaning,
                                   "example": example, "note": note})
    result = []
    source = "GitHub hefengxian/my-ielts; README 禁止商业用途；原始资料权利未核实"
    url = f"https://github.com/hefengxian/my-ielts/blob/{IELTS_COMMIT}/src/pages/vocabulary/vocabulary.txt"
    for topic, rows in grouped.items():
        lines = [" ".join(filter(None, (r["word"], r["pos"], r["meaning"], r["example"], r["note"]))) for r in rows]
        for part, group in enumerate(pack_lines(lines), start=1):
            number = len(result) + 1
            result.append(material(
                f"IELTS 主题词汇 {number:04d}.{part} @{IELTS_COMMIT[:8]}", "VOCABULARY",
                f"IELTS {topic} 主题词汇\n" + "\n".join(group), "IELTS", topic,
                source, url, ["exam:IELTS", "source-repo:hefengxian/my-ielts",
                              f"source-commit:{IELTS_COMMIT}", "personal-noncommercial-only",
                              "rights-unverified", f"topic:{topic}", f"topic-part:{part}"],
            ))
    return result


def parse_listening(path: Path) -> list[dict]:
    data = json.loads(path.read_text(encoding="utf-8-sig"))
    result = []
    source = "GitHub hefengxian/my-ielts; README 禁止商业用途；原始资料权利未核实"
    url = f"https://github.com/hefengxian/my-ielts/blob/{IELTS_COMMIT}/src/pages/listening/listening179.json"
    lines = []
    for row in data:
        replacements = ", ".join(row.get("replace", []))
        lines.append(f"{row.get('word', '')} ({row.get('type', '')})：{row.get('meaning', '')}；听力替换：{replacements}")
    for part, group in enumerate(pack_lines(lines), start=1):
        result.append(material(
            f"IELTS 听力同义替换 第{part}部分 @{IELTS_COMMIT[:8]}", "LISTENING",
            "IELTS 听力题干与录音常见同义替换\n" + "\n".join(group), "IELTS",
            f"听力同义替换 第{part}部分", source, url,
            ["exam:IELTS", "skill:listening", "source-repo:hefengxian/my-ielts",
             f"source-commit:{IELTS_COMMIT}", "personal-noncommercial-only", "rights-unverified"],
        ))
    return result


def parse_reading_js(path: Path) -> list[dict]:
    raw = path.read_text(encoding="utf-8-sig").strip()
    data = json.loads(re.sub(r"^export\s+default\s+", "", raw).rstrip(";"))
    result = []
    source = "GitHub hefengxian/my-ielts; README 禁止商业用途；原始资料权利未核实"
    url = f"https://github.com/hefengxian/my-ielts/blob/{IELTS_COMMIT}/src/pages/reading/reading538words.js"
    for section in data:
        rows = section.get("words", [])
        lines = []
        for row in rows:
            if len(row) < 5:
                continue
            _, word, pos, meaning, synonyms, *rest = row
            lines.append(f"{word} {'/'.join(pos)} {','.join(meaning)}；同义替换：{', '.join(synonyms)}")
        if not lines:
            continue
        title = section.get("title", "IELTS 阅读考点词")
        for part, group in enumerate(pack_lines(lines), start=1):
            result.append(material(
                f"IELTS 阅读同义替换 {title} 第{part}部分 @{IELTS_COMMIT[:8]}",
                "READING", f"IELTS 阅读高频考点词与同义替换\n{title}\n" + "\n".join(group),
                "IELTS", title, source, url,
                ["exam:IELTS", "skill:reading", "source-repo:hefengxian/my-ielts",
                 f"source-commit:{IELTS_COMMIT}", "personal-noncommercial-only", "rights-unverified",
                 f"section-part:{part}"],
            ))
    return result


def parse_writing(path: Path) -> list[dict]:
    text = path.read_text(encoding="utf-8-sig")
    result = []
    field_pattern = re.compile(r"^\s*(sentence|translationFromBook|chatgpt|remark)\s*:\s*('(?:\\.|[^'\\])*'|\"(?:\\.|[^\"\\])*\")\s*,?\s*$", re.M)
    objects = re.findall(r"\{(.*?)\}", text, re.S)
    rows = []
    for block in objects:
        fields = {}
        for match in field_pattern.finditer(block):
            try:
                fields[match.group(1)] = ast.literal_eval(match.group(2))
            except (SyntaxError, ValueError):
                continue
        if fields.get("sentence") and (fields.get("translationFromBook") or fields.get("chatgpt")):
            rows.append(fields)
    source = "GitHub hefengxian/my-ielts; README 禁止商业用途；标注书名内容的原始资料权利未核实"
    url = f"https://github.com/hefengxian/my-ielts/blob/{IELTS_COMMIT}/src/pages/writing/100sentences.js"
    lines = [f"中文：{row['sentence']}\n参考表达：{row.get('translationFromBook', '')}\n改写：{row.get('chatgpt', '')}\n备注：{row.get('remark', '')}" for row in rows]
    for part, group in enumerate(pack_lines(lines), start=1):
        result.append(material(
            f"IELTS 写作句型与翻译练习 第{part}部分 @{IELTS_COMMIT[:8]}",
            "GRAMMAR", "IELTS 写作句子表达、翻译与改写练习\n" + "\n".join(group),
            "IELTS", "写作句型与翻译练习", source, url,
            ["exam:IELTS", "skill:writing", "source-repo:hefengxian/my-ielts",
             f"source-commit:{IELTS_COMMIT}", "personal-noncommercial-only", "rights-unverified",
             f"section-part:{part}"],
        ))
    return result


class VisibleText(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.parts: list[str] = []
        self.skip_depth = 0

    def handle_starttag(self, tag, attrs):
        if tag in {"script", "style", "iframe"}:
            self.skip_depth += 1
        elif tag in {"p", "h1", "h2", "h3", "h4", "li", "br"}:
            self.parts.append("\n")

    def handle_endtag(self, tag):
        if tag in {"script", "style", "iframe"} and self.skip_depth:
            self.skip_depth -= 1
        elif tag in {"p", "h1", "h2", "h3", "h4", "li"}:
            self.parts.append("\n")

    def handle_data(self, data):
        if not self.skip_depth:
            text = clean(data)
            if text:
                self.parts.append(text)


def parse_grammar(path: Path) -> list[dict]:
    parser = VisibleText()
    parser.feed(path.read_text(encoding="utf-8-sig"))
    body = re.sub(r"\n{3,}", "\n\n", "\n".join(parser.parts)).strip()
    body = re.sub(r"[ \t]+", " ", body)
    if len(body) < 120:
        return []
    source = "GitHub hefengxian/my-ielts; README 禁止商业用途；讲义来源及授权未核实"
    url = f"https://github.com/hefengxian/my-ielts/blob/{IELTS_COMMIT}/src/pages/grammar/index.vue"
    return [material(
        f"IELTS 基础语法与长难句导学 第{part}部分 @{IELTS_COMMIT[:8]}", "GRAMMAR",
        "IELTS 基础语法、长难句分析与原页面导学资料摘录\n" + "\n".join(group),
        "IELTS", "语法与长难句", source, url,
        ["exam:IELTS", "skill:grammar", "source-repo:hefengxian/my-ielts",
         f"source-commit:{IELTS_COMMIT}", "personal-noncommercial-only", "rights-unverified",
         f"section-part:{part}"],
    ) for part, group in enumerate(pack_lines(body.split("\n")), start=1)]


def parse_grammar_pdf(path: Path) -> list[dict]:
    if not path.exists():
        return []
    import pymupdf

    document = pymupdf.open(path)
    pages = []
    for page_number, page in enumerate(document, start=1):
        text = re.sub(r"[ \t]+", " ", page.get_text()).strip()
        text = re.sub(r"\n{2,}", "\n", text)
        if text:
            pages.append((page_number, text))

    groups = []
    page_parts = defaultdict(int)
    current_pages = []
    current_texts = []
    current_length = 0
    for page_number, text in pages:
        if len(text) > CONTENT_CHUNK_CHARS:
            if current_texts:
                groups.append((current_pages, "\n".join(current_texts)))
                current_pages, current_texts, current_length = [], [], 0
            for part, group in enumerate(pack_lines(text.split("\n")), start=1):
                groups.append(([page_number], "\n".join(group)))
            continue
        if current_texts and current_length + len(text) + 1 > CONTENT_CHUNK_CHARS:
            groups.append((current_pages, "\n".join(current_texts)))
            current_pages, current_texts, current_length = [], [], 0
        current_pages.append(page_number)
        current_texts.append(text)
        current_length += len(text) + 1
    if current_texts:
        groups.append((current_pages, "\n".join(current_texts)))

    source = "GitHub hefengxian/my-ielts; README 禁止商业用途；讲义含原书/真题内容，具体授权未核实"
    url = f"https://github.com/hefengxian/my-ielts/blob/{IELTS_COMMIT}/public/grammar/%E9%9B%85%E6%80%9D%E5%9F%BA%E7%A1%80%E8%AF%AD%E6%B3%95%E9%85%8D%E5%A5%97%E8%AF%BE%E7%A8%8B%E8%AE%B2%E4%B9%89.pdf"
    materials = []
    for page_numbers, text in groups:
        first_page = page_numbers[0]
        page_parts[first_page] += 1
        part = page_parts[first_page]
        suffix = "" if part == 1 else f" 补充{part}"
        materials.append(material(
            f"IELTS 基础语法讲义 第{page_numbers[0]}-{page_numbers[-1]}页{suffix} @{IELTS_COMMIT[:8]}",
            "GRAMMAR", f"IELTS 基础语法与长难句讲义（PDF 第{page_numbers[0]}-{page_numbers[-1]}页，第{part}块）\n{text}",
            "IELTS", "语法与长难句", source, url,
            ["exam:IELTS", "skill:grammar", "source-repo:hefengxian/my-ielts",
             f"source-commit:{IELTS_COMMIT}", "personal-noncommercial-only", "rights-unverified",
             f"pdf-pages:{page_numbers[0]}-{page_numbers[-1]}", f"pdf-page-part:{part}"],
        ))
    for row in materials:
        if len(row["content"]) > MAX_EMBEDDING_TEXT_CHARS:
            raise ValueError(f"语法讲义分块仍超过向量模型限制: {row['title']} ({len(row['content'])} chars)")
    return materials


def sql_for(row: dict) -> str:
    tags_json = json.dumps(row["tags"], ensure_ascii=False, separators=(",", ":"))
    fields = [
        sql_string(row["title"]), sql_string(row["material_type"]), sql_string(row["content"]),
        str(row["difficulty"]), sql_string(row["category"]), sql_string(row["topic"]),
        f"CAST({sql_string(tags_json)} AS JSON)", sql_string(row["source"]),
        sql_string(row["source_url"]), "1", "0", "0",
    ]
    columns = "title, material_type, content, difficulty, category, topic, tags, source, source_url, is_published, usage_count, view_count"
    identity = " AND ".join(f"{column}={sql_string(row[column])}" for column in ("title", "source", "source_url"))
    return (f"INSERT INTO learning_material ({columns}) SELECT {', '.join(fields)} "
            f"FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM learning_material WHERE {identity});")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source-root", type=Path, required=True,
                        help="directory containing lilinji/English and hefengxian/my-ielts")
    parser.add_argument("--output", type=Path, required=True, help="output SQL path outside the repository")
    args = parser.parse_args()

    terms, books, rows = read_spreadsheets(args.source_root)
    materials = vocabulary_materials(terms)
    ielts_pages = args.source_root / "hefengxian" / "my-ielts" / "src" / "pages"
    materials += parse_ielts_vocabulary(ielts_pages / "vocabulary" / "vocabulary.txt")
    materials += parse_listening(ielts_pages / "listening" / "listening179.json")
    materials += parse_reading_js(ielts_pages / "reading" / "reading538words.js")
    materials += parse_writing(ielts_pages / "writing" / "100sentences.js")
    materials += parse_grammar(ielts_pages / "grammar" / "index.vue")
    materials += parse_grammar_pdf(
        args.source_root / "hefengxian" / "my-ielts" / "public" / "grammar"
        / "雅思基础语法配套课程讲义.pdf"
    )
    oversized = [
        (row["title"], len(row["title"] + " " + row["content"] + " " + row["topic"]))
        for row in materials
        if len(row["title"] + " " + row["content"] + " " + row["topic"]) > MAX_EMBEDDING_TEXT_CHARS
    ]
    if oversized:
        examples = ", ".join(f"{title} ({length})" for title, length in oversized[:5])
        raise SystemExit(f"{len(oversized)} materials exceed {MAX_EMBEDDING_TEXT_CHARS} chars after embedding fields: {examples}")

    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("w", encoding="utf-8", newline="\n") as output:
        output.write("SET NAMES utf8mb4;\n")
        output.write("SET SESSION sql_mode = CONCAT(@@sql_mode, ',NO_BACKSLASH_ESCAPES');\n")
        output.write("CREATE TEMPORARY TABLE rag_import_canonical_keys (identity_hash BINARY(16) NOT NULL PRIMARY KEY) ENGINE=InnoDB;\n")
        output.write("START TRANSACTION;\n")
        identity_hashes = sorted({
            hashlib.md5("\x1f".join((row["title"], row["source"], row["source_url"])).encode("utf-8")).hexdigest()
            for row in materials
        })
        for _, group in chunked(identity_hashes, 250):
            values = ", ".join(f"(UNHEX('{value}'))" for value in group)
            output.write(f"INSERT INTO rag_import_canonical_keys (identity_hash) VALUES {values};\n")
        output.write(
            "UPDATE learning_material m LEFT JOIN rag_import_canonical_keys k "
            "ON k.identity_hash = UNHEX(MD5(CONCAT_WS(CHAR(31), m.title, m.source, m.source_url))) "
            "SET m.is_published = 0 "
            "WHERE (m.source LIKE 'GitHub hefengxian/my-ielts;%' "
            "OR m.source LIKE 'GitHub lilinji/English;%') AND k.identity_hash IS NULL;\n"
        )
        for row in materials:
            output.write(sql_for(row) + "\n")
        output.write(
            "UPDATE learning_material m JOIN rag_import_canonical_keys k "
            "ON k.identity_hash = UNHEX(MD5(CONCAT_WS(CHAR(31), m.title, m.source, m.source_url))) "
            "SET m.is_published = 1, m.updated_at = NOW() "
            "WHERE m.source LIKE 'GitHub hefengxian/my-ielts;%' "
            "OR m.source LIKE 'GitHub lilinji/English;%';\n"
        )
        output.write("COMMIT;\n")
    counts = defaultdict(int)
    for row in materials:
        counts[f"{row['category']}:{row['material_type']}"] += 1
    summary = {"workbooks": books, "parsed_unique_exam_terms": rows,
                      "unique_terms_by_exam": {key: len(value) for key, value in terms.items()},
                      "material_count": len(materials), "material_groups": dict(counts),
                      "source_commits": {"lilinji/English": ENGLISH_COMMIT,
                                         "hefengxian/my-ielts": IELTS_COMMIT},
                      "sql_bytes": args.output.stat().st_size, "output": str(args.output)}
    manifest_path = args.output.with_suffix(".manifest.json")
    manifest_path.write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
    summary["manifest"] = str(manifest_path)
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
