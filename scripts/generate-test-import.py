"""为本机员工导入演练生成可复现的虚构数据，不覆盖已准备的来源。"""
from pathlib import Path
import json


def generate():
    root = Path(__file__).resolve().parents[1] / ".local" / "preflight"
    preview = root / "employee-import-preview.json"
    batches = root / "user-import-batches"
    if preview.exists() or batches.exists():
        raise SystemExit("目标已存在，保留现有导入数据")
    batches.mkdir(parents=True)
    departments = [
        dict(name=f"虚构部门{i}", code=f"src-demo-{i}", manager=f"模拟负责人{i}",
             parentName="虚构部门0" if i else None) for i in range(111)
    ]
    departments.append(dict(name="模拟课程部", code="integration-student-course-management",
                            manager="", parentName="虚构部门0"))
    employees = [
        dict(externalId=f"sample-{i:05d}", name=f"虚构员工{i}", position="测试岗位",
             telephone=f"100000{i:05d}", courseRoleCode="teacher" if i < 190 else "student",
             departmentCodes=[departments[i % 111]["code"], departments[-1]["code"]]) for i in range(10000)
    ]
    with preview.open("x", encoding="utf8") as output:
        json.dump(dict(departments=departments, employees=employees, unresolved=[]), output, ensure_ascii=False)
    for i in range(100):
        users = [dict(name=e["name"], externalId=e["externalId"], email=None, departmentCodes=[])
                 for e in employees[i * 100:i * 100 + 100]]
        with (batches / f"{i:03d}.json").open("x", encoding="utf8") as output:
            json.dump(dict(users=users), output, ensure_ascii=False)


if __name__ == "__main__":
    generate()
