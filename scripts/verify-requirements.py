"""检查需求编号、原子操作、真实测试入口及指定批次的 JUnit 执行证据。"""
from __future__ import annotations

import argparse
from collections import defaultdict
from pathlib import Path
import re
import subprocess
import sys
from xml.etree import ElementTree

ROOT = Path(__file__).resolve().parents[1]
SPEC = ROOT / "doc/requirements.md"
MATRIX = ROOT / "doc/需求追踪矩阵.md"
JAVA_ROOTS = [ROOT / "backend/src/test/java", ROOT / "sdk/java/src/test/java"]
FRONTEND = ROOT / "frontend"
ATOMIC = re.compile(r"^R(\d+)(a?)\.(\d+)$")
TEST_METHOD = re.compile(
    r"@(?:org\.junit\.jupiter\.(?:api|params)\.)?(?:TestFactory|Test|ParameterizedTest|RepeatedTest)\b"
    r"(?:(?![{};]).|\{[^{}]*\})*?\b(?:void|Stream<DynamicTest>|Collection<DynamicTest>)\s+(\w+)\s*\(",
    re.DOTALL,
)
# 这些工厂由整张输入表驱动，不能靠业务测试方法名替代。
INPUT_CHECKS = {"everyFieldHasAnIndependentExpectation", "requestBoundaries", "everyWriteContract"}


def local_path(path):
    # 深层 Windows 工作区中上游测试名和 Surefire XML 有时超过 260 字符。
    if sys.platform == "win32":
        return Path("\\\\?\\" + str(path.resolve()))
    return path


def test_index(errors):
    index = defaultdict(set)
    for directory in JAVA_ROOTS:
        for path in local_path(directory).rglob("*.java"):
            source = path.read_text(encoding="utf-8")
            methods = TEST_METHOD.findall(source)
            if directory == JAVA_ROOTS[0] and path.stem.endswith(("Test", "IT")) and len(methods) != 1:
                errors.append(f"后端每个用例应有一个独立文件 {path.name} 中找到 {len(methods)} 个")
            for name in methods:
                index[name].add(path.stem)
    return index


def read_matrix(index, errors):
    spec = SPEC.read_text(encoding="utf-8")
    required = set(re.findall(r"^\| (R\d+a?)(?= )", spec, re.MULTILINE))
    published = set(re.findall(r"^\| (R\d+a?\.\d+) \|", spec, re.MULTILINE))
    required.update(f"R{number}" for number in range(1, 41))
    required.add("R2a")
    body = MATRIX.read_text(encoding="utf-8").split("## 逐项用例", 1)[-1]
    rows, groups, methods, components = set(), set(), INPUT_CHECKS.copy(), set()
    for line in body.splitlines():
        if not line.startswith("| R"):
            continue
        cells = [value.strip() for value in line.strip("|").split("|")]
        code = cells[0]
        match = ATOMIC.fullmatch(code)
        if not match or len(cells) != 6 or any(item in {"", "—", "-", "TODO"} for item in cells):
            errors.append(f"{code} 行格式不正确或缺少预期")
            continue
        if code in rows:
            errors.append(f"原子编号重复 {code}")
        rows.add(code)
        groups.add(f"R{int(match[1])}{match[2]}")
        references = re.findall(r"\x60([^\x60]+)\x60", cells[-1])
        if not references:
            errors.append(f"{code} 缺测试引用")
        for name in references:
            if name.endswith(".test.mjs"):
                path = FRONTEND / "tests" / name
                if path.name != name or not path.is_file():
                    errors.append(f"{code} 缺前端文件 {name}")
                components.add(name)
            else:
                methods.add(name)
                if name not in index:
                    errors.append(f"{code} 未找到 JUnit 测试 {name}")
    if groups != required:
        errors.append(f"需求编号与规格不一致 {sorted(groups ^ required)}")
    if published - rows:
        errors.append(f"未映射已公布原子操作 {sorted(published - rows)}")
    for name in sorted(index.keys() - methods):
        errors.append(f"测试尚未关联需求 {name}")
    frontend_files = {p.name for p in (FRONTEND / "tests").glob("*.test.mjs")}
    for name in sorted(frontend_files - components):
        errors.append(f"前端测试尚未关联需求 {name}")
    for name in frontend_files:
        source = (FRONTEND / "tests" / name).read_text(encoding="utf-8")
        if len(re.findall(r"^test\s*\(", source, re.MULTILINE)) != 1:
            errors.append(f"前端每个用例应有一个独立文件 {name}")
    if INPUT_CHECKS - index.keys():
        errors.append("缺字段或 HTTP 参数化测试")
    # 重命名、移动文件或在测试前增加参数时，同时检查规格中的直达链接。
    for name, relative, number in re.findall(r"\[(\w+)]\(([^)]+\.java)#L(\d+)\)", spec):
        path = local_path(SPEC.parent / relative)
        source = path.read_text(encoding="utf-8").splitlines() if path.is_file() else []
        if not 1 <= int(number) <= len(source) or name not in source[int(number) - 1]:
            errors.append(f"规格源码定位失效 {name} {relative}#L{number}")
    print(f"{len(groups)} 个需求编号，{len(rows)} 项操作，{len(methods)} 个 JUnit 入口，{len(components)} 个前端文件")
    return methods


def check_reports(paths, index, methods, errors):
    # 一次只核对一种后端策略，可合并同一批次的 SDK 和单独演练报告。
    passed, skipped = set(), set()
    count = 0
    for directory in paths:
        files = sorted(local_path(directory).glob("TEST-*.xml"))
        if not files:
            errors.append(f"缺 Surefire 报告 {directory}")
        for file in files:
            for case in ElementTree.parse(file).getroot().iter("testcase"):
                name = re.split(r"[(\[]", case.get("name", ""), maxsplit=1)[0]
                cls = case.get("classname", "").split(".")[-1].split("$")[0]
                key = (cls, name)
                if case.find("failure") is not None or case.find("error") is not None:
                    errors.append(f"执行失败 {file.name} {name}")
                elif case.find("skipped") is not None:
                    skipped.add(key)
                else:
                    passed.add(key)
                    count += 1
    for name in sorted(methods):
        for cls in index[name]:
            if (cls, name) not in passed:
                errors.append(f"缺通过报告 {cls}.{name}")
    for cls, name in sorted(skipped - passed):
        errors.append(f"跳过后未单独执行 {cls}.{name}")
    print(f"所给目录中通过 {count} 个 JUnit 实例，跳过且无单独通过证据 {len(skipped - passed)} 个入口")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--reports", nargs="+", type=Path, help="单个策略及其补充演练、SDK 的 surefire-reports 目录")
    parser.add_argument("--frontend", action="store_true", help="同时运行全部 Node 测试")
    args = parser.parse_args()
    errors = []
    index = test_index(errors)
    methods = read_matrix(index, errors)
    if args.reports:
        check_reports(args.reports, index, methods, errors)
    else:
        print("仅核对源码与追踪关系，未检查 JUnit 执行结果")
    if args.frontend:
        files = sorted(str(p.relative_to(FRONTEND)) for p in (FRONTEND / "tests").glob("*.test.mjs"))
        if not files or subprocess.run(["node", "--test", *files], cwd=FRONTEND).returncode:
            errors.append("前端测试执行失败")
    for message in errors:
        print(message, file=sys.stderr)
    return int(bool(errors))


if __name__ == "__main__":
    sys.exit(main())
