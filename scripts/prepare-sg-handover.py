"""只读核对源表，生成按管理范围归集的 SG 工号交接清单。"""

import argparse
from collections import defaultdict
import json
from pathlib import Path
import re
import runpy


ROOT = Path(__file__).resolve().parent.parent
LOCAL = ROOT / '.local' / 'account-handover'


def match_departments(employees, departments):
    by_name = defaultdict(list)
    for user in employees:
        by_name[user['name']].append(user)
    result = {}
    for dept in departments:
        name = dept.get('manager')
        if not name:
            continue
        candidates = [user for user in by_name[name] if dept['code'] in user['departmentCodes']]
        if len(candidates) == 1:
            result[dept['code']] = candidates[0]['externalId']
    # 总公司负责人同时在一个直属部门任职，需两条经理记录和员工分公司相互印证。
    for dept in departments:
        if dept['parentName'] or not dept.get('manager') or dept['code'] in result:
            continue
        candidates = [user for user in by_name[dept['manager']] if user['branch'] == dept['name']]
        if len(candidates) != 1:
            continue
        number = candidates[0]['externalId']
        if any(child['parentName'] == dept['name'] and child['manager'] == dept['manager']
               and result.get(child['code']) == number for child in departments):
            result[dept['code']] = number
    return result


def plan(preview, confirmed):
    departments = preview['departments']
    employees = {row['externalId']: row for row in preview['employees']}
    matched = match_departments(preview['employees'], departments)
    scopes = [('PLATFORM', 'platform', '平台超级管理员'),
              ('APPLICATION', 'melonhub-console', 'MelonHub 控制台'),
              ('APPLICATION', 'course-project-management', '课程项目管理系统')]
    scopes.extend(('DEPARTMENT', item['code'], item['name']) for item in departments)
    if set(confirmed) - {code for _, code, _ in scopes}:
        raise ValueError('指定的管理对象不存在')
    rows = []
    by_number = defaultdict(list)
    for kind, code, name in scopes:
        number = confirmed.get(code, matched.get(code))
        if number is not None:
            if not isinstance(number, str) or not re.fullmatch('SG[0-9]{1,98}', number) or number not in employees:
                raise ValueError('指定的工号不在员工表中')
            if code in matched and matched[code] != number:
                raise ValueError('指定的工号与部门经理核对结果冲突')
            by_number[number].append(kind)
        source = '待核对'
        if code in matched:
            source = '部门经理与本部门成员一致' if code in employees[number]['departmentCodes'] else '总公司与直属部门经理为同一员工'
        elif number:
            source = '已指定工号'
        rows.append({'kind': kind, 'code': code, 'name': name, 'employeeNumber': number,
                     'courseRole': employees[number]['courseRoleCode'] if number else None, 'source': source})
    for kinds in by_number.values():
        if len(kinds) > 1 and set(kinds) != {'DEPARTMENT'}:
            raise ValueError('同一员工的管理范围不能相互覆盖，请核对平台、应用与部门的分工')
    return rows


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--write-plan', action='store_true', help='将不含密码的核对结果保存到 .local/account-handover')
    parser.add_argument('--confirmed', type=Path, help='已确认的管理对象编码到 SG 工号的私有 JSON 对照表')
    args = parser.parse_args()
    importer = runpy.run_path(str(ROOT / 'scripts' / 'import-employees-mongodb.py'))
    preview, fingerprint = importer['load_sources'](
        ROOT / 'review' / '市政公司员工信息表.xlsx', ROOT / 'review' / '市政公司部门信息表.xlsx',
        ROOT / '.local' / 'preflight' / 'employee_department_exception_groups.json')
    importer['build_documents'](preview)
    confirmed = json.loads(args.confirmed.read_text(encoding='utf-8-sig')) if args.confirmed else {}
    rows = plan(preview, confirmed)
    numbers = [row['employeeNumber'] for row in rows if row['employeeNumber']]
    if args.write_plan:
        LOCAL.mkdir(parents=True, exist_ok=True)
        target = LOCAL / 'sg-admin-plan.json'
        temporary = target.with_suffix('.tmp')
        temporary.write_text(json.dumps({'sourceSha256': fingerprint, 'scopes': rows},
                                        ensure_ascii=False, indent=2), encoding='utf-8')
        temporary.replace(target)
    print(json.dumps({'scopes': len(rows), 'matched': len(numbers), 'employees': len(set(numbers)),
                      'unresolved': len(rows) - len(numbers)}))


if __name__ == '__main__':
    main()
