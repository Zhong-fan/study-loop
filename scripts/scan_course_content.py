#!/usr/bin/env python3
"""扫描五门课程目录，生成可审计的内容 manifest。

不读取/解析文档正文，只做文件级分类、去重和缺口分析。
课程材料根目录由环境变量 CMMR_COURSE_ROOT_DIR 指定，默认是 runtime/course-materials。
用法:
    $env:CMMR_COURSE_ROOT_DIR = "D:/path/to/semester"
    python scripts/scan_course_content.py --out runtime/content-manifest
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import json
import os
import re
from collections import Counter, defaultdict
from dataclasses import asdict, dataclass
from pathlib import Path

COURSE_ROOT = Path(os.environ.get("CMMR_COURSE_ROOT_DIR", "runtime/course-materials"))
COURSE_ROOTS = {
    "操作系统": str(COURSE_ROOT / "AAAAA操作系统"),
    "计算机网络": str(COURSE_ROOT / "AAAAA计算机网络"),
    "软件质量保证与测试": str(COURSE_ROOT / "AAAAA软件质量保证与测试"),
    "系统集成与优化": str(COURSE_ROOT / "AAAAA系统集成与优化"),
    "信息技术服务管理": str(COURSE_ROOT / "AAAAA信息技术服务管理"),
}

# 课程应有章节/讲次，用于发现“尾部缺口”（不能只算 min..max）
EXPECTED = {
    "操作系统": list(range(1, 9)),
    "计算机网络": list(range(1, 10)),
    "软件质量保证与测试": list(range(1, 9)),
    "系统集成与优化": list(range(0, 9)),
    "信息技术服务管理": list(range(1, 12)),
}

DOC_EXT = {".ppt", ".pptx", ".pdf", ".doc", ".docx", ".md", ".txt", ".xls", ".xlsx"}
CODE_EXT = {
    ".java", ".py", ".c", ".cpp", ".h", ".js", ".ts", ".vue", ".php", ".jsp",
    ".sql", ".xml", ".yml", ".yaml", ".json", ".sh", ".bat", ".ps1",
}
IMAGE_EXT = {".png", ".jpg", ".jpeg", ".gif", ".bmp", ".svg", ".webp"}
ARCHIVE_EXT = {".zip", ".rar", ".7z", ".tar", ".gz"}
VIDEO_EXT = {".mp4", ".avi", ".mkv", ".mov", ".wmv"}

# 不进入扫描的依赖/构建目录；tmp 保留，避免把“唯一记录”无声丢掉
SKIP_DIRS = {
    "node_modules", "vendor", ".git", "target", "build", "dist", "out", "bin",
    "obj", ".idea", ".vscode", "__pycache__", ".gradle", "coverage", ".next",
    ".nuxt",
}

TYPE_ORDER = [
    "SYLLABUS", "REVIEW", "LECTURE", "TEXTBOOK", "LAB", "ASSIGNMENT",
    "PROJECT", "VIDEO", "ARCHIVE", "OTHER", "NOISE",
]
TYPE_RANK = {name: i for i, name in enumerate(TYPE_ORDER)}
WEIGHT = {
    "SYLLABUS": 1.0, "REVIEW": 0.8, "LECTURE": 0.9, "TEXTBOOK": 0.7,
    "LAB": 0.3, "ASSIGNMENT": 0.4, "PROJECT": 0.2, "VIDEO": 0.5,
    "ARCHIVE": 0.5, "OTHER": 0.1, "NOISE": 0.0,
}
EXT_RANK = {
    ".pptx": 0, ".ppt": 1, ".pdf": 2, ".docx": 3, ".doc": 4,
    ".md": 5, ".txt": 6, ".xls": 7, ".xlsx": 8,
}
ACTION_RANK = {"INGEST": 0, "CONVERT": 1, "REFERENCE": 2, "SKIP": 3}


@dataclass
class Item:
    course: str
    path: str
    rel_path: str
    name: str
    ext: str
    size: int
    sha256: str
    source_type: str
    action: str
    reason: str
    chapter_hint: int | None
    weight: float
    canonical: bool = True
    duplicate_of: str | None = None


def normalize_name(name: str) -> str:
    stem = Path(name).stem.lower()
    stem = re.sub(r"(压缩版|最终版|已改.*|副本|模板\d*|final|new)$", "", stem)
    stem = re.sub(r"[\s_\-—（）()【】\[\]第章节讲课稿]+", "", stem)
    return stem


def chapter_hint(name: str) -> int | None:
    chinese = {"一": 1, "二": 2, "三": 3, "四": 4, "五": 5, "六": 6, "七": 7, "八": 8, "九": 9, "十": 10}
    match = re.search(r"第([一二三四五六七八九十]+)讲", name)
    if match:
        text = match.group(1)
        if text == "十":
            return 10
        if text.startswith("十"):
            return 10 + chinese.get(text[1:], 0)
        if text.endswith("十"):
            return chinese.get(text[0], 0) * 10
        return chinese.get(text[0], 0) * 10 + chinese.get(text[1:], 0) if len(text) > 1 else chinese.get(text, 0)

    patterns = [
        r"第\s*(\d+)\s*章",
        r"第\s*(\d+)\s*讲",
        r"lecture\s*(\d+)",
        r"topic[\s_-]*(\d+)",
        r"计算机网络2026[_\s-]*(\d+)",
        r"^(\d+)[-_\s]",
    ]
    for pattern in patterns:
        match = re.search(pattern, name, re.IGNORECASE)
        if match:
            value = int(match.group(1))
            # 2020-2021 授课计划不是章节号
            return value if 0 <= value <= 20 else None
    return None


def classify(rel_path: str, name: str, ext: str, size: int) -> tuple[str, str, str]:
    low = rel_path.lower().replace("/", "\\")
    base = Path(rel_path).name.lower()

    # 0. 行政/考务/临时/快捷方式
    if "上课截图" in low or "截图" in low or "screenshot" in low:
        return "NOISE", "SKIP", "截图/杂项，不是知识来源"
    if "考场情况" in low or "考场记录" in low:
        return "NOISE", "SKIP", "考务行政表"
    if base.startswith(".~") or ext == ".lnk":
        return "NOISE", "SKIP", "临时/快捷方式"
    if low.startswith("tmp\\") or low.startswith("_tmp\\") or "\\tmp\\" in low or "\\_tmp\\" in low:
        return "NOISE", "SKIP", "临时核对图/中间产物"

    # 1. 大纲/授课计划是考纲权威，不是实验参考
    if "教学大纲" in base or "授课计划" in base or "课程大纲" in base:
        return "SYLLABUS", "INGEST", "教学大纲/授课计划，考纲主来源"

    # 2. ITIL 教材优先于 iTop 手册路径规则
    if "基于itil" in base or "全球最佳实践" in base:
        return "TEXTBOOK", "REFERENCE", "ITIL 教材，作定义/背景补充"

    # 3. iTop 源码/依赖：只保留 README、部署/使用手册
    if "itop-3-2-源码" in low or "vendor" in low or "node_modules" in low:
        if base in {"readme.md", "readme.txt"} or "手册" in base or "部署" in base:
            return "LAB", "REFERENCE", "项目文档，仅作实验参考"
        return "PROJECT", "SKIP", "项目源码/依赖，不进知识库"
    if "itop" in low and ("相关资料" in low or "运维数据" in low or "操作手册" in low or "使用手册" in low):
        return "LAB", "REFERENCE", "iTop 操作/实验手册，仅作实验参考"
    if "操作手册" in base:
        return "LAB", "REFERENCE", "iTop 操作手册，仅作实验参考"
    if "operating-systems-main" in low and ext in CODE_EXT:
        return "PROJECT", "SKIP", "示例代码，仅作实验参考"

    # 4. deepseek 是 AI 整理副本：不能整目录跳过，唯一内容仍需保留为参考
    if "deepseek" in low:
        if "实验" in low:
            return "LAB", "REFERENCE", "AI 整理实验副本，需与原始资料比对后参考"
        if "作业" in low:
            return "ASSIGNMENT", "REFERENCE", "AI 整理作业副本，需与原始资料比对后参考"
        return "OTHER", "REFERENCE", "AI 整理副本，需人工确认后参考"

    # 5. 压缩包/视频：先登记，不能静默丢
    if ext in VIDEO_EXT or "视频" in base:
        return "VIDEO", "CONVERT", "录播/视频，需抽音频或帧后再入库"
    if ext in ARCHIVE_EXT:
        if any(key in low for key in ("course-demo", "源代码", "源码", "midware", "shop-demo")):
            return "PROJECT", "REFERENCE", "源码/演示压缩包，只登记不解析"
        if "lecture" in base or "topic" in base or "第" in base and "章" in base:
            return "LECTURE", "CONVERT", "课件压缩包，需先解压再入库"
        return "ARCHIVE", "CONVERT", "压缩包，需先解压/列目录再判断"

    # 6. 作业/实验（复习提纲例外）
    if "复习提纲" in base:
        return "REVIEW", "INGEST", "复习提纲，考试范围主来源"
    if "作业" in low and "复习" not in low:
        if ext in IMAGE_EXT:
            return "ASSIGNMENT", "REFERENCE", "作业图片，仅作题型参考"
        return "ASSIGNMENT", "REFERENCE", "作业，仅作题型/易错点参考"
    if "\\实验" in low or low.startswith("实验"):
        if ext in IMAGE_EXT or ext in CODE_EXT:
            return "LAB", "REFERENCE", "实验代码/截图，仅作应用题参考"
        if "报告模板" in base or "空白" in base:
            return "LAB", "REFERENCE", "实验模板，仅作参考"
        return "LAB", "REFERENCE", "实验指导/报告，仅作应用题参考"

    # 7. 教材
    if any(k in base for k in ["operating system concepts", "计算机操作系统", "计算机网络", "谢希仁"]):
        if ext in {".pdf", ".djvu"} and "ppt" not in base:
            return "TEXTBOOK", "REFERENCE", "教材，作定义/背景补充，不逐页切题"

    # 8. 讲授资料
    if "lecture" in base or "topic" in base or ("第" in base and "章" in base):
        if ext in IMAGE_EXT:
            return "LECTURE", "REFERENCE", "课件图示，仅作补充"
        return "LECTURE", "INGEST", "课程讲授资料"
    if "复习" in base or "提纲" in base:
        return "REVIEW", "INGEST", "复习提纲"
    if ext in {".ppt", ".pptx"}:
        return "LECTURE", "INGEST", "幻灯片讲授资料"
    if ext == ".pdf":
        return "LECTURE", "INGEST", "PDF 讲授资料/讲义"
    if ext in {".doc", ".docx"}:
        return "LAB", "REFERENCE", "Word 文档，默认按实验/报告参考处理"
    if ext in {".md", ".txt"}:
        return "OTHER", "REFERENCE", "文本笔记，人工确认后再入库"
    if ext in CODE_EXT:
        return "PROJECT", "SKIP", "源码/配置，不进知识库"
    if ext in IMAGE_EXT:
        return "NOISE", "SKIP", "独立图片，除非是课件缺页，否则不单独入库"
    return "OTHER", "SKIP", "未识别类型"


def sha256(path: Path, limit: int = 64 * 1024 * 1024) -> str:
    if path.stat().st_size > limit:
        return ""
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def canonical_score(item: Item) -> tuple:
    return (
        TYPE_RANK.get(item.source_type, 99),
        EXT_RANK.get(item.ext, 99),
        ACTION_RANK.get(item.action, 9),
        item.rel_path.count("\\"),
        -item.size,
    )


def dedupe(items: list[Item]) -> None:
    """一次聚类：哈希 + 同标题跨格式；所有 duplicate_of 指向最终 canonical。"""
    if not items:
        return
    parent = list(range(len(items)))

    def find(x: int) -> int:
        while parent[x] != x:
            parent[x] = parent[parent[x]]
            x = parent[x]
        return x

    def union(a: int, b: int) -> None:
        ra, rb = find(a), find(b)
        if ra != rb:
            parent[rb] = ra

    by_hash: dict[str, list[int]] = defaultdict(list)
    by_title: dict[str, list[int]] = defaultdict(list)
    for idx, item in enumerate(items):
        if item.sha256:
            by_hash[item.sha256].append(idx)
        if item.ext in DOC_EXT | IMAGE_EXT | ARCHIVE_EXT:
            key = normalize_name(item.name)
            if key:
                by_title[key].append(idx)
    for group in by_hash.values():
        for idx in group[1:]:
            union(group[0], idx)
    for group in by_title.values():
        for idx in group[1:]:
            union(group[0], idx)

    clusters: dict[int, list[int]] = defaultdict(list)
    for idx in range(len(items)):
        clusters[find(idx)].append(idx)
    for group in clusters.values():
        if len(group) < 2:
            continue
        group.sort(key=lambda i: canonical_score(items[i]))
        canonical = items[group[0]]
        for idx in group[1:]:
            duplicate = items[idx]
            duplicate.canonical = False
            duplicate.duplicate_of = canonical.rel_path
            duplicate.action = "SKIP"
            duplicate.reason = "重复/同源文件，保留 " + canonical.rel_path


def scan(root: Path, course: str) -> list[Item]:
    items: list[Item] = []
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d.lower() not in SKIP_DIRS and not d.startswith(".")]
        for filename in filenames:
            path = Path(dirpath) / filename
            ext = path.suffix.lower()
            if ext not in DOC_EXT | CODE_EXT | IMAGE_EXT | ARCHIVE_EXT | VIDEO_EXT:
                continue
            try:
                size = path.stat().st_size
                rel = str(path.relative_to(root))
                source_type, action, reason = classify(rel, filename, ext, size)
                if size > 300 * 1024 * 1024:
                    source_type, action, reason = "ARCHIVE", "SKIP", "超过 300MB 扫描上限，需单独列目录/解压，不能当作不存在"
                items.append(Item(
                    course=course,
                    path=str(path),
                    rel_path=rel,
                    name=filename,
                    ext=ext,
                    size=size,
                    sha256=sha256(path),
                    source_type=source_type,
                    action=action,
                    reason=reason,
                    chapter_hint=chapter_hint(filename),
                    weight=WEIGHT.get(source_type, 0.1),
                ))
            except OSError:
                continue
    dedupe(items)
    return items


def markdown_report(course: str, items: list[Item]) -> str:
    lines = [f"## {course}", ""]
    lines.append("| 类型 | 权重 | 数量 | 处理 |")
    lines.append("|---|---:|---:|---|")
    for source_type in sorted({i.source_type for i in items}, key=lambda x: TYPE_RANK.get(x, 99)):
        group = [i for i in items if i.source_type == source_type]
        actions = Counter(i.action for i in group)
        lines.append(f"| {source_type} | {WEIGHT.get(source_type, 0.1):.1f} | {len(group)} | " + ", ".join(f"{k}={v}" for k, v in actions.items()) + " |")
    lines.append("")

    primary = [i for i in items if i.canonical and i.action in ("INGEST", "CONVERT")
               and i.source_type in ("SYLLABUS", "REVIEW", "LECTURE")]
    primary.sort(key=lambda i: (i.chapter_hint if i.chapter_hint is not None else 99, -i.size))
    lines.append("### 主来源（入库/转换）")
    for item in primary[:40]:
        hint = f"第{item.chapter_hint}讲/章" if item.chapter_hint is not None else "章节未识别"
        lines.append(f"- `{item.rel_path}` · {hint} · {item.size / 1048576:.1f} MB")
    if not primary:
        lines.append("- 无")
    lines.append("")

    refs = [i for i in items if i.canonical and i.action == "REFERENCE"]
    refs.sort(key=lambda i: (-i.size))
    lines.append("### 参考来源（作业/实验/教材，不直接当知识主来源）")
    for item in refs[:15]:
        lines.append(f"- `{item.rel_path}` · {item.source_type} · {item.reason}")
    if not refs:
        lines.append("- 无")
    lines.append("")

    oversize = [i for i in items if "超过 300MB" in i.reason]
    if oversize:
        lines.append("### 被大小上限挡下（需人工处理）")
        for item in oversize:
            lines.append(f"- `{item.rel_path}` · {item.size / 1048576:.0f} MB")
        lines.append("")

    skipped = [i for i in items if i.action == "SKIP" and not i.duplicate_of]
    lines.append(f"### 已跳过：{len(skipped)} 个（另有 {sum(1 for i in items if i.duplicate_of)} 个重复）")
    for item in skipped[:10]:
        lines.append(f"- `{item.rel_path}` · {item.reason}")
    lines.append("")

    nums = sorted({i.chapter_hint for i in primary if i.chapter_hint is not None})
    expected = EXPECTED.get(course, [])
    missing = [n for n in expected if n not in nums]
    if expected:
        lines.append(f"### 章节编号缺口：{missing if missing else '无'}")
        lines.append("")

    return "\n".join(lines)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", default="runtime/content-manifest")
    args = parser.parse_args()

    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)

    all_items: list[Item] = []
    report = ["# 五门课程内容 Manifest", "", "> 由 `scripts/scan_course_content.py` 生成。", ""]
    for course, root in COURSE_ROOTS.items():
        path = Path(root)
        if not path.exists():
            report.append(f"## {course}\n\n目录不存在：`{root}`\n")
            continue
        items = scan(path, course)
        all_items.extend(items)
        report.append(markdown_report(course, items))

    with (out_dir / "manifest.json").open("w", encoding="utf-8") as handle:
        json.dump([asdict(item) for item in all_items], handle, ensure_ascii=False, indent=2)
    with (out_dir / "manifest.csv").open("w", encoding="utf-8-sig", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=list(asdict(all_items[0]).keys()) if all_items else [])
        writer.writeheader()
        writer.writerows(asdict(item) for item in all_items)
    (out_dir / "report.md").write_text("\n".join(report), encoding="utf-8")

    print(f"items={len(all_items)}")
    print(f"report={out_dir / 'report.md'}")
    for course in COURSE_ROOTS:
        course_items = [i for i in all_items if i.course == course]
        primary = [i for i in course_items if i.canonical and i.action in ("INGEST", "CONVERT")
                   and i.source_type in ("SYLLABUS", "REVIEW", "LECTURE")]
        print(f"{course}: all={len(course_items)} primary={len(primary)}")


if __name__ == "__main__":
    main()
