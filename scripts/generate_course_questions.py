#!/usr/bin/env python3
"""按章节批量生成题目：每个章节挑选高重要度、上下文足够的知识点。

用法:
    $env:ADMIN_PASSWORD = "你的管理员密码"
    python scripts/generate_course_questions.py --course 6 --max-chapters 2
    python scripts/generate_course_questions.py --course all --per-chapter 1
"""

from __future__ import annotations

import argparse
import json
import os
import sys
import time
import urllib.error
import urllib.request

BASE = "http://127.0.0.1:10080"
COURSES = {
    2: "系统集成与优化",
    5: "信息技术服务管理",
    6: "操作系统",
    7: "计算机网络",
    8: "软件质量保证与测试",
}
MIN_CONTEXT = 120


def request(path: str, method: str = "GET", body: dict | None = None, token: str | None = None) -> dict:
    data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(BASE + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=300) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        text = exc.read().decode("utf-8", errors="replace")
        try:
            return json.loads(text)
        except Exception:
            raise RuntimeError(f"HTTP {exc.code}: {text[:300]}")


def login() -> str:
    username = os.environ.get("ADMIN_USERNAME", "admin")
    password = os.environ.get("ADMIN_PASSWORD")
    if not password:
        raise RuntimeError("缺少 ADMIN_PASSWORD：请先显式设置管理员密码环境变量")
    result = request("/api/auth/login", "POST", {"username": username, "password": password})
    if result.get("code") != 0:
        raise RuntimeError("登录失败: " + str(result))
    return result["data"]["token"]


def chapter_has_new_question(course_id: int, chapter_id: int, token: str) -> bool:
    result = request(f"/api/questions?page=1&size=100&courseId={course_id}", token=token)
    if result.get("code") != 0:
        return False
    for q in result.get("data", {}).get("records", []):
        if q.get("chapterId") == chapter_id and (q.get("createdAt") or "") >= "2026-12-07T17:00:00":
            return True
    return False


def generate_for_chapter(course_id: int, chapter: dict, token: str, per_chapter: int) -> list[int]:
    chapter_id = chapter["id"]
    knowledge_result = request(f"/api/knowledge/by-course?courseId={course_id}", token=token)
    evidence_result = request(f"/api/knowledge/evidence?courseId={course_id}", token=token)
    if knowledge_result.get("code") != 0 or evidence_result.get("code") != 0:
        return []
    knowledge = [k for k in knowledge_result.get("data") or [] if k.get("chapterId") == chapter_id]
    evidence = evidence_result.get("data") or []
    if not knowledge:
        return []

    by_knowledge = {}
    for ev in evidence:
        text = ev.get("pageText") or ""
        if len(text) >= MIN_CONTEXT and "\ufffd" not in text:
            old = by_knowledge.get(ev.get("knowledgeId"))
            if old is None or len(text) > len(old.get("pageText") or ""):
                by_knowledge[ev.get("knowledgeId")] = ev

    candidates = sorted(
        [k for k in knowledge if k.get("id") in by_knowledge],
        key=lambda k: (-(k.get("importance") or 0), k.get("id") or 0),
    )
    saved: list[int] = []
    used = 0
    for candidate in candidates:
        if used >= per_chapter:
            break
        ev = by_knowledge[candidate["id"]]
        page = ev.get("pageNo")
        context = f"【第 {page} 页】\n{ev.get('pageText')}"
        body = {
            "courseId": course_id,
            "type": "SINGLE",
            "count": 1,
            "materialId": ev.get("materialId"),
            "bloomTarget": "UNDERSTAND,APPLY",
            "knowledge": [{"id": candidate["id"], "name": candidate.get("name")}],
            "evidence": [{
                "knowledgeId": candidate["id"],
                "page": page,
                "quote": ev.get("quote"),
                "signal": ev.get("signalType"),
                "pageText": ev.get("pageText"),
            }],
            "sourceContext": context,
        }
        drafts = request("/api/questions/generate-drafts", "POST", body, token)
        if drafts.get("code") != 0 or not drafts.get("data"):
            print(f"    skip knowledge {candidate['id']} {candidate.get('name')}: {str(drafts.get('message'))[:80]}")
            continue
        save = request(
            f"/api/questions/from-drafts?courseId={course_id}&chapterId={chapter_id}",
            "POST", drafts["data"], token,
        )
        if save.get("code") == 0:
            ids = save.get("data") or []
            saved.extend(ids)
            used += 1
            print(f"    saved chapter={chapter_id} knowledge={candidate['id']} q={ids}")
        else:
            print(f"    save failed knowledge={candidate['id']}: {str(save.get('message'))[:100]}")
    return saved


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--course", default="all", help="all 或 2,5,6,7,8")
    parser.add_argument("--per-chapter", type=int, default=1)
    parser.add_argument("--max-chapters", type=int, default=0)
    parser.add_argument("--chapters", default="", help="逗号分隔的 chapter id，只跑这些章")
    parser.add_argument("--force", action="store_true", help="已有新题的章节也重跑")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    course_ids = list(COURSES) if args.course == "all" else [int(x) for x in args.course.split(",") if x.strip()]
    token = login()
    total = 0
    for course_id in course_ids:
        chapters_result = request(f"/api/courses/{course_id}/chapters", token=token)
        chapters = chapters_result.get("data") or []
        if args.chapters:
            wanted = {int(x) for x in args.chapters.split(",") if x.strip()}
            chapters = [c for c in chapters if c.get("id") in wanted]
        if args.max_chapters:
            chapters = chapters[:args.max_chapters]
        print(f"course={course_id} {COURSES[course_id]} chapters={len(chapters)}")
        for chapter in chapters:
            print(f"  chapter={chapter['id']} {chapter.get('title')}")
            if args.dry_run:
                continue
            if not args.force and chapter_has_new_question(course_id, chapter["id"], token):
                print("    skip: 该章已有新题")
                continue
            ids = generate_for_chapter(course_id, chapter, token, args.per_chapter)
            total += len(ids)
            time.sleep(1)
    print(f"total_saved={total}")


if __name__ == "__main__":
    main()
