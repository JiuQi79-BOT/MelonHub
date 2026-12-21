"""Validate the two review workbooks and build a local employee import preview."""

from collections import Counter
from hashlib import sha256
from pathlib import Path
import argparse
import json
import re
import xml.etree.ElementTree as ET
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parent.parent
LOCAL = ROOT / ".local" / "preflight"
COURSE_DEPARTMENT_CODE = "integration-student-course-management"
EMPLOYEE_HEADERS = ("姓名", "用户名", "分公司", "部门", "岗位", "电话号码")
DEPARTMENT_HEADERS = ("部门名称", "部门经理", "上级部门")
NS = {
    "s": "http://schemas.openxmlformats.org/spreadsheetml/2006/main",
    "r": "http://schemas.openxmlformats.org/officeDocument/2006/relationships",
}


def sheet_rows(path, headers):
    with ZipFile(path) as source:
        strings = []
        if "xl/sharedStrings.xml" in source.namelist():
            table = ET.fromstring(source.read("xl/sharedStrings.xml"))
            strings = [cell_text(item) for item in table.findall("s:si", NS)]
        workbook = ET.fromstring(source.read("xl/workbook.xml"))
        sheet = workbook.find("s:sheets/s:sheet", NS)
        reference = sheet.attrib[f'{{{NS["r"]}}}id']
        relationships = ET.fromstring(source.read("xl/_rels/workbook.xml.rels"))
        member = next(item.attrib["Target"] for item in relationships if item.attrib["Id"] == reference)
        member = member.lstrip("/") if member.startswith("/") else "xl/" + member
        rows = ET.fromstring(source.read(member)).findall("s:sheetData/s:row", NS)

    def values(row):
        result = {}
        for cell in row.findall("s:c", NS):
            value = cell.findtext("s:v", default="", namespaces=NS)
            kind = cell.get("t")
            if kind == "s":
                value = strings[int(value)]
            elif kind == "inlineStr":
                value = cell_text(cell)
            result[re.sub(r"\d+$", "", cell.attrib["r"])] = value
        return tuple(result.get(chr(65 + index), "") for index in range(len(headers)))

    if not rows or values(rows[0]) != headers:
        raise ValueError("工作表的表头与原始导入契约不一致")
    for row in rows[1:]:
        data = values(row)
        if any(data):
            yield int(row.attrib["r"]), data


def cell_text(cell):
    return "".join(text.text or "" for text in cell.findall(".//s:t", NS))


def organization(path):
    entries = {}
    for row, (name, manager, parent) in sheet_rows(path, DEPARTMENT_HEADERS):
        if not name.strip() or not manager.strip() or name in entries:
            raise ValueError(f"部门表第 {row} 行缺失名称、经理或名称重复")
        entries[name] = {"sourceRow": row, "name": name, "manager": manager, "parentName": parent or None,
                         "code": "src-" + sha256(name.encode("utf-8")).hexdigest()[:48]}

    ordered = {}
    pending = entries.copy()
    if sum(item["parentName"] is None for item in entries.values()) != 1:
        raise ValueError("部门表应有且仅有一个根节点")
    while pending:
        ready = [name for name, item in pending.items() if item["parentName"] is None or item["parentName"] in ordered]
        if not ready:
            raise ValueError("部门表含孤立父部门或层级循环")
        for name in ready:
            ordered[name] = pending.pop(name)
    return ordered


def within_branch(entries, department, branch):
    parent = entries[department]["parentName"]
    while parent:
        if parent == branch:
            return True
        parent = entries[parent]["parentName"]
    return False


def confirmed_mappings(path, entries):
    result = {}
    if not path:
        return result
    groups = json.loads(path.read_text(encoding="utf-8"))
    for index, item in enumerate(groups, 1):
        target = item.get("confirmedDepartmentName")
        if not target:
            continue
        key = (item["branch"], item["department"])
        if key in result or target not in entries or target != key[0] and not within_branch(entries, target, key[0]):
            raise ValueError(f"异常复核文件第 {index} 组的确认部门无效或重复")
        result[key] = target
    return result


def employees(path, entries, confirmed):
    found = set()
    output = []
    unresolved = Counter()
    used_confirmations = set()
    for row, (name, username, branch, department, position, telephone) in sheet_rows(path, EMPLOYEE_HEADERS):
        if any(not value.strip() for value in (name, username, branch, department, position, telephone)):
            raise ValueError(f"员工表第 {row} 行存在空字段")
        if len(name) > 100 or len(username) > 100 or username in found:
            raise ValueError(f"员工表第 {row} 行姓名或用户名过长，或用户名重复")
        found.add(username)
        key = (branch, department)
        if key in confirmed:
            target = confirmed[key]
            used_confirmations.add(key)
        else:
            if department == branch and branch in entries:
                target = branch
            else:
                candidates = [branch + separator + department for separator in ("", "-", " / ")]
                matches = [candidate for candidate in candidates if candidate in entries and within_branch(entries, candidate, branch)]
                target = matches[0] if len(matches) == 1 else None
        if not target:
            unresolved[key] += 1
        output.append({
            "sourceRow": row, "name": name, "externalId": username, "branch": branch, "department": department,
            "position": position, "telephone": telephone,
            "departmentCodes": [entries[target]["code"]] if target else [],
            "courseRoleCode": "teacher" if branch == "总公司" else "student",
        })
    if set(confirmed) - used_confirmations:
        raise ValueError("异常复核文件含源表中不存在的组织组合")
    return output, unresolved


def write_json(path, value):
    payload = (json.dumps(value, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    temporary = path.with_suffix(".json.tmp")
    temporary.write_bytes(payload)
    temporary.replace(path)
    return sha256(payload).hexdigest()


def write_batches(preview, size):
    directory = LOCAL / "complete-import"
    directory.mkdir(parents=True, exist_ok=True)
    departments = preview["departments"]
    codes = {row["name"]: row["code"] for row in departments}
    organization = {"departments": [
        {"name": row["name"], "code": row["code"], "managerName": row["manager"],
         "parentCode": codes.get(row["parentName"])} for row in departments
    ]}
    files = [{"file": "departments.json", "endpoint": "/api/admin/departments/import",
              "sha256": write_json(directory / "departments.json", organization)}]
    rows = preview["employees"]
    for start in range(0, len(rows), size):
        batch = rows[start:start + size]
        number = start // size + 1
        profiles = {"users": [
            {"name": row["name"], "externalId": row["externalId"],
             "departmentCodes": list(dict.fromkeys([*row["departmentCodes"], COURSE_DEPARTMENT_CODE])),
             "position": row["position"], "telephone": row["telephone"]}
            for row in batch
        ]}
        grants = {"grants": [
            {"externalId": row["externalId"], "roleCode": row["courseRoleCode"]} for row in batch
        ]}
        for name, path, body in (
            ("profiles", "/api/admin/users/import", profiles),
            ("roles", "/api/admin/authorization/role-grants/import", grants),
        ):
            filename = f"{number:03d}-{name}.json"
            files.append({"file": filename, "endpoint": path, "sha256": write_json(directory / filename, body),
                          "firstSourceRow": batch[0]["sourceRow"], "lastSourceRow": batch[-1]["sourceRow"]})
    write_json(directory / "manifest.json", {"summary": preview["summary"], "requests": files})


def build_preview(employee_workbook, department_workbook, review):
    entries = organization(department_workbook)
    confirmed = confirmed_mappings(review, entries)
    users, unresolved = employees(employee_workbook, entries, confirmed)
    course_roles = Counter(user["courseRoleCode"] for user in users)
    root = next(name for name, item in entries.items() if item["parentName"] is None)
    course_department = {
        "sourceRow": None,
        "name": "学生课程管理部",
        "manager": "",
        "parentName": root,
        "code": COURSE_DEPARTMENT_CODE,
    }
    if course_department["name"] in entries:
        raise ValueError("源部门表已包含学生课程管理部，需先核对重复部门")

    result = {
        "employeeSha256": sha256(employee_workbook.read_bytes()).hexdigest(),
        "departmentSha256": sha256(department_workbook.read_bytes()).hexdigest(),
        "departmentCount": len(entries),
        "employeeCount": len(users),
        "mappedEmployees": len(users) - sum(unresolved.values()),
        "unresolvedEmployees": sum(unresolved.values()),
        "unresolvedGroups": len(unresolved),
        "courseDepartmentCount": 1,
        "courseRoleCounts": dict(sorted(course_roles.items())),
    }
    return {
        "summary": result,
        "departments": [*entries.values(), course_department],
        "employees": users,
        "unresolved": [{"branch": branch, "department": department, "employees": count}
                       for (branch, department), count in sorted(unresolved.items())],
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--employee", type=Path, default=ROOT / "review" / "市政公司员工信息表.xlsx")
    parser.add_argument("--department", type=Path, default=ROOT / "review" / "市政公司部门信息表.xlsx")
    parser.add_argument("--review", type=Path, help="含 confirmedDepartmentName 的本地异常分组文件")
    parser.add_argument("--batches", action="store_true", help="生成完整组织、用户资料与课程角色请求文件")
    parser.add_argument("--batch-size", type=int, default=50, metavar="1..500", help="每个员工资料和角色请求的行数，默认 50")
    args = parser.parse_args()
    if not 1 <= args.batch_size <= 500:
        parser.error("--batch-size 必须介于 1 和 500 之间")
    try:
        preview = build_preview(args.employee, args.department, args.review)
    except (ValueError, OSError, KeyError, TypeError, IndexError, ET.ParseError) as error:
        parser.exit(2, f"预检失败。{type(error).__name__}。{str(error) if isinstance(error, ValueError) and not isinstance(error, json.JSONDecodeError) else ''}\n")
    LOCAL.mkdir(parents=True, exist_ok=True)
    write_json(LOCAL / "employee-import-preview.json", preview)
    if args.batches:
        if preview["unresolved"]:
            parser.exit(2, "仍有未映射员工。请先复核预览，再生成完整导入请求。\n")
        write_batches(preview, args.batch_size)
    print(json.dumps(preview["summary"], ensure_ascii=False))


if __name__ == "__main__":
    main()
