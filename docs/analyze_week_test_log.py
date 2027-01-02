#!/usr/bin/env python3
"""
Zero-dependency 1-week server test log analyzer for Aether & Ash (v7.2.0).
Parses Minecraft Fabric server latest.log (or a directory of .log / .log.gz files)
and summarizes exceptions, /aether perf metrics, Ashen Frontier AI ticks,
leader transitions, mandate events, pack reloads, and frontline encounters.

Usage:
    python docs/analyze_week_test_log.py path/to/latest.log
    python docs/analyze_week_test_log.py path/to/server/logs/ --md docs/week_test_report.md
"""

import argparse
import gzip
import os
import re
import sys
from collections import Counter
from pathlib import Path
from typing import Iterable, List, Tuple


RE_TIME = re.compile(r"^\[(\d{2}:\d{2}:\d{2})\]")
RE_LEVEL = re.compile(r"^\[[^\]]+\]\s+\[[^/]+/(INFO|WARN|ERROR|FATAL)\]:\s*(.*)$")
RE_PERF = re.compile(
    r"MSPT[=:\s]+([0-9.]+)\s*ms.*?TPS[=:\s]+([0-9.]+).*?"
    r"(?:在线|players?)[=:\s]+(\d+).*?(?:区块|chunks?)[=:\s]+(\d+).*?"
    r"(?:内存|heap|RAM)[=:\s]+(\d+)\s*/\s*(\d+)\s*MB",
    re.IGNORECASE,
)
RE_PERF_SIMPLE = re.compile(r"MSPT[^0-9]*([0-9.]+)\s*ms.*?TPS[^0-9]*([0-9.]+)", re.IGNORECASE)
RE_EXCEPTION = re.compile(r"([a-zA-Z0-9_.$]+(?:Exception|Error)(?::\s*[^\r\n]{0,120})?)")


def iter_log_files(target: Path) -> List[Path]:
    if target.is_file():
        return [target]
    if target.is_dir():
        files = []
        for p in sorted(target.iterdir()):
            if p.is_file() and (p.name.endswith(".log") or p.name.endswith(".log.gz")):
                files.append(p)
        return files
    return []


def read_lines(path: Path) -> Iterable[str]:
    if path.name.endswith(".gz"):
        with gzip.open(path, "rt", encoding="utf-8", errors="replace") as f:
            for line in f:
                yield line.rstrip("\r\n")
    else:
        with open(path, "r", encoding="utf-8", errors="replace") as f:
            for line in f:
                yield line.rstrip("\r\n")


def normalize_signature(msg: str) -> str:
    msg = re.sub(r"@[0-9a-fA-F]{4,}", "@HEX", msg)
    msg = re.sub(r"\b\d{3,}\b", "<N>", msg)
    msg = re.sub(r"\(-?\d+,\s*-?\d+,\s*-?\d+\)", "(X,Y,Z)", msg)
    return msg[:140].strip()


def analyze(files: List[Path]) -> dict:
    stats = {
        "files": [f.name for f in files],
        "total_lines": 0,
        "first_ts": None,
        "last_ts": None,
        "startups": 0,
        "errors": Counter(),
        "warns": Counter(),
        "exceptions": Counter(),
        "error_samples": {},
        "perf_samples": [],  # (mspt, tps, players, chunks, used_mb, max_mb)
        "pack_reloads": [],
        "frontier_events": Counter(),
        "encounter_logs": [],
        "stronghold_logs": [],
        "mod_init_lines": [],
    }

    for path in files:
        for line in read_lines(path):
            stats["total_lines"] += 1
            tm = RE_TIME.match(line)
            if tm:
                ts = tm.group(1)
                if stats["first_ts"] is None:
                    stats["first_ts"] = ts
                stats["last_ts"] = ts

            m = RE_LEVEL.match(line)
            level = m.group(1) if m else ""
            body = m.group(2) if m else line

            if "Starting minecraft server version" in body or "Done (" in body and "For help, type" in body:
                if "Starting minecraft server version" in body:
                    stats["startups"] += 1

            if any(tag in body for tag in ("[AetherCore", "[Relic & Ruin", "[ArcaneForge", "[AetherTech", "[WildsPeril")):
                if "Initialized" in body or "loaded" in body.lower():
                    stats["mod_init_lines"].append(body[:160])

            # Exceptions & Errors
            exc_m = RE_EXCEPTION.search(body)
            if exc_m:
                sig = normalize_signature(exc_m.group(1))
                stats["exceptions"][sig] += 1

            if level in ("ERROR", "FATAL"):
                sig = normalize_signature(body)
                stats["errors"][sig] += 1
                stats["error_samples"].setdefault(sig, line[:220])
            elif level == "WARN":
                if any(k in body.lower() for k in ("aether", "relic", "frontier", "arcane", "wilds", "can't keep up", "lag")):
                    sig = normalize_signature(body)
                    stats["warns"][sig] += 1

            # /aether perf parsing
            pm = RE_PERF.search(body)
            if pm:
                stats["perf_samples"].append((
                    float(pm.group(1)),
                    float(pm.group(2)),
                    int(pm.group(3)),
                    int(pm.group(4)),
                    int(pm.group(5)),
                    int(pm.group(6)),
                ))
            else:
                ps = RE_PERF_SIMPLE.search(body)
                if ps:
                    stats["perf_samples"].append((float(ps.group(1)), float(ps.group(2)), -1, -1, -1, -1))

            # Frontier / Leader / Pack / Encounter tracking
            if "[FrontierLeaderManager]" in body or "Portable pack loaded" in body or "AI便携包" in body:
                stats["pack_reloads"].append(body[:180])
                stats["frontier_events"]["pack_reload"] += 1
            if "换届" in body or "新任领袖" in body or "任满卸任" in body:
                stats["frontier_events"]["leader_transition"] += 1
            if "国策" in body or "Mandate" in body:
                stats["frontier_events"]["mandate_mention"] += 1
            if "矿脉回涌" in body or "矿脉再生" in body:
                stats["frontier_events"]["vein_regen"] += 1
            if "[FrontierEncounter]" in body or "前线遭遇" in body or "铁送给谁" in body:
                stats["frontier_events"]["encounter_event"] += 1
                if len(stats["encounter_logs"]) < 30:
                    stats["encounter_logs"].append(body[:180])
            if "StrongholdBuildQueue" in body or "前线哨堡" in body or "选址保护" in body:
                stats["frontier_events"]["stronghold_event"] += 1
                if len(stats["stronghold_logs"]) < 20:
                    stats["stronghold_logs"].append(body[:180])

    return stats


def format_markdown(stats: dict) -> str:
    lines: List[str] = []
    lines.append("# 《苍穹与灰烬》7.2.0 测试服日志体检报告")
    lines.append("")
    lines.append(f"- **分析文件**：{', '.join(stats['files']) if stats['files'] else '无'}")
    lines.append(f"- **总日志行数**：{stats['total_lines']:,} | **时间范围**：{stats['first_ts'] or '-'} ~ {stats['last_ts'] or '-'}")
    lines.append(f"- **服务端启动次数**：{stats['startups']}")
    lines.append(f"- **ERROR/FATAL 总计**：{sum(stats['errors'].values())}（{len(stats['errors'])} 类） | **异常栈签名数**：{len(stats['exceptions'])}")
    lines.append("")

    lines.append("## 1. 性能指标汇总 (`/aether perf`)")
    perf = stats["perf_samples"]
    if perf:
        mspts = [p[0] for p in perf]
        tpss = [p[1] for p in perf]
        lines.append(f"- **采样次数**：{len(perf)}")
        lines.append(f"- **MSPT**：均值 `{sum(mspts)/len(mspts):.2f} ms` | 最小 `{min(mspts):.2f} ms` | 峰值 `{max(mspts):.2f} ms`")
        lines.append(f"- **TPS**：均值 `{sum(tpss)/len(tpss):.2f}` | 最低 `{min(tpss):.2f}`")
        full = [p for p in perf if p[2] >= 0]
        if full:
            lines.append(
                f"- **在线人数峰值**：`{max(p[2] for p in full)}` | "
                f"**加载区块峰值**：`{max(p[3] for p in full)}` | "
                f"**堆内存峰值**：`{max(p[4] for p in full)} MB`"
            )
    else:
        lines.append("- 日志中暂未检测到 `/aether perf` 输出（建议服主每天执行 1~2 次 `/aether perf` 留档）。")
    lines.append("")

    lines.append("## 2. 灰烬边疆与 AI 事件统计")
    fe = stats["frontier_events"]
    if fe:
        for k, v in fe.most_common():
            lines.append(f"- `{k}`：{v} 次")
    else:
        lines.append("- 暂未检测到灰烬边疆相关日志条目。")
    if stats["pack_reloads"]:
        lines.append("")
        lines.append("**最近 AI 便携包加载记录（最多 5 条）**：")
        for item in stats["pack_reloads"][-5:]:
            lines.append(f"- `{item}`")
    lines.append("")

    lines.append("## 3. ERROR / 异常归类（Top 15）")
    if stats["errors"]:
        for sig, cnt in stats["errors"].most_common(15):
            lines.append(f"- **[{cnt}次]** `{sig}`")
    else:
        lines.append("- 无 ERROR/FATAL 记录。")
    if stats["exceptions"]:
        lines.append("")
        lines.append("**Java 异常签名（Top 10）**：")
        for sig, cnt in stats["exceptions"].most_common(10):
            lines.append(f"- **[{cnt}次]** `{sig}`")
    lines.append("")

    lines.append("## 4. 模组相关 WARN / 卡顿警告（Top 10）")
    if stats["warns"]:
        for sig, cnt in stats["warns"].most_common(10):
            lines.append(f"- **[{cnt}次]** `{sig}`")
    else:
        lines.append("- 无模组相关 WARN 或 `Can't keep up` 警告。")

    return "\n".join(lines) + "\n"


def main() -> int:
    parser = argparse.ArgumentParser(description="Analyze Aether & Ash Fabric server logs.")
    parser.add_argument("target", help="Path to latest.log or logs/ directory")
    parser.add_argument("--md", dest="md_out", default="", help="Optional output Markdown report path")
    args = parser.parse_args()

    target = Path(args.target)
    files = iter_log_files(target)
    if not files:
        print(f"[ERROR] No .log or .log.gz files found at: {target}", file=sys.stderr)
        return 1

    stats = analyze(files)
    report = format_markdown(stats)
    print(report)

    if args.md_out:
        out_path = Path(args.md_out)
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(report, encoding="utf-8")
        print(f"[OK] Saved Markdown report to: {out_path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
