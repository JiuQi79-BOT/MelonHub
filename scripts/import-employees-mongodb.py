"""Build a fresh MongoDB employee dataset from the reviewed source workbooks."""

import argparse
from collections import Counter
from hashlib import sha256
import json
import os
from pathlib import Path
import re
import runpy
import sys
from uuid import NAMESPACE_URL, uuid5
from xml.etree.ElementTree import ParseError


ROOT = Path(__file__).resolve().parent.parent
REVIEW = ROOT / 'review'
PREFLIGHT = ROOT / '.local' / 'preflight'
EXPECTED_EMPLOYEES = 10_000
COURSE = 'course-project-management'
DATASET = 'employee-source-v2'
INDEXES = {
    'departments': [('code',), ('name',)],
    'users': [('externalId',)],
    'memberships': [('userId', 'departmentId')],
    'applications': [('code',)],
    'applicationPermissions': [('applicationId', 'code')],
    'applicationApis': [('applicationId', 'code'), ('applicationId', 'method', 'routeKey')],
    'roles': [('code',)],
    'roleGrants': [('userId', 'roleId'), ('grantId',)],
}


def load_sources(employee_workbook, department_workbook, review):
    """Generate and fingerprint the reviewed dataset directly from the workbooks."""
    prepare = runpy.run_path(str(ROOT / 'scripts' / 'prepare-employee-import.py'))
    preview = prepare['build_preview'](employee_workbook, department_workbook, review)
    if preview['unresolved']:
        raise ValueError('复核预览仍有未匹配的组织。')
    payload = json.dumps(preview, ensure_ascii=False, sort_keys=True, separators=(',', ':')).encode('utf-8')
    return preview, sha256(payload).hexdigest()


def build_documents(preview):
    """Preserve numeric identifiers and normalized membership and role references."""
    source_departments = preview['departments']
    source_employees = preview['employees']
    department_by_name = {row['name']: index for index, row in enumerate(source_departments, 1)}
    department_by_code = {row['code']: department_by_name[row['name']] for row in source_departments}
    if len(department_by_name) != len(source_departments) or len(department_by_code) != len(source_departments):
        raise ValueError('部门名称或编码重复。')
    if len(source_departments) != preview['summary']['departmentCount'] + 1:
        raise ValueError('组织总数与复核预览不一致。')
    course_department = department_by_name.get('学生课程管理部')
    if not course_department or not department_by_name.get('总公司'):
        raise ValueError('缺少总公司或学生课程管理部。')

    departments = []
    for row in source_departments:
        parent = row['parentName']
        department_id = department_by_name[row['name']]
        parent_id = department_by_name[parent] if parent else None
        if parent_id is not None and parent_id >= department_id:
            raise ValueError('部门层级顺序不正确。')
        departments.append({'_id': department_id, 'code': row['code'], 'name': row['name'],
                            'managerName': row['manager'], 'parentId': parent_id})
    headquarters = department_by_name['总公司']
    if sum(department['parentId'] is None for department in departments) != 1 or departments[headquarters - 1]['parentId'] is not None:
        raise ValueError('总公司应为唯一根节点。')
    if departments[course_department - 1]['parentId'] != headquarters:
        raise ValueError('学生课程管理部应归属总公司。')

    roles = [{'_id': 1, 'code': 'teacher', 'name': '教师', 'enabled': True, 'parentIds': [], 'permissionIds': [1]},
             {'_id': 2, 'code': 'student', 'name': '学生', 'enabled': True, 'parentIds': [], 'permissionIds': [1]}]
    course_catalog = json.loads((ROOT / 'deploy' / 'course-project-mgt-api-catalog.json').read_text(encoding='utf-8'))
    permission_nodes = [{'_id': 1, 'applicationId': 1, 'parentId': None, 'code': 'course.login',
                         'name': '课程系统登录', 'kind': 'LOGIN', 'route': None, 'sortOrder': 0, 'enabled': True},
                        {'_id': 2, 'applicationId': 1, 'parentId': 1, 'code': 'course.menus',
                         'name': '课程菜单', 'kind': 'PAGE', 'route': None, 'sortOrder': 1, 'enabled': True},
                        {'_id': 3, 'applicationId': 1, 'parentId': 1, 'code': 'course.api',
                         'name': '课程后端权限', 'kind': 'PAGE', 'route': None, 'sortOrder': 2, 'enabled': True}]
    menu_codes = {'MCO', 'MTR', 'MTE', 'MLG'}
    button_parents = {'MCOR': 'MCO', 'MCOE': 'MCO', 'MCOD': 'MCO', 'MCOT': 'MCO',
                      'MTRC': 'MTR', 'MTRE': 'MTR', 'MTRD': 'MTR', 'MTRM': 'MTR',
                      'MTEC': 'MTE', 'MTEE': 'MTE', 'MTED': 'MTE', 'MTEL': 'MTE'}
    permission_id_by_code = {'course.login': 1}
    for code in sorted(menu_codes):
        node_id = len(permission_nodes) + 1
        permission_nodes.append({'_id': node_id, 'applicationId': 1, 'parentId': 2, 'code': code,
                                 'name': code, 'kind': 'MENU', 'route': None, 'sortOrder': node_id, 'enabled': True})
        permission_id_by_code[code] = node_id
    for code, parent_code in sorted(button_parents.items()):
        node_id = len(permission_nodes) + 1
        permission_nodes.append({'_id': node_id, 'applicationId': 1, 'parentId': permission_id_by_code[parent_code],
                                 'code': code, 'name': code, 'kind': 'BUTTON', 'route': None,
                                 'sortOrder': node_id, 'enabled': True})
        permission_id_by_code[code] = node_id
    authority_codes = sorted({row['authorityCode'] for row in course_catalog['operations']})
    for code in authority_codes:
        node_id = len(permission_nodes) + 1
        permission_nodes.append({'_id': node_id, 'applicationId': 1, 'parentId': 3, 'code': code,
                                 'name': code, 'kind': 'BUTTON', 'route': None, 'sortOrder': node_id, 'enabled': True})
        permission_id_by_code[code] = node_id
    operations = []
    for operation_id, row in enumerate(course_catalog['operations'], 1):
        route_key = re.sub(r'\{[A-Za-z_][A-Za-z0-9_]*\}', '{}', row['route'])
        operations.append({'_id': operation_id, 'applicationId': 1, 'code': row['code'], 'name': row['name'],
                           'method': row['method'], 'route': row['route'], 'routeKey': route_key,
                           'authorityCode': row['authorityCode'], 'enabled': row['enabled'], 'version': 0,
                           'permissionIds': [permission_id_by_code[row['authorityCode']]]})
    role_ids = {row['code']: row['_id'] for row in roles}
    users, memberships, grants = [], [], []
    external_ids = set()
    for user_id, row in enumerate(source_employees, 1):
        external_id = row['externalId']
        role = 'teacher' if row['branch'] == '总公司' else 'student'
        if external_id in external_ids or not re.fullmatch(r'SG[0-9]{1,98}', external_id) or row['courseRoleCode'] != role:
            raise ValueError('员工工号重复、格式不符合 SG 加数字，或角色与分公司规则不一致。')
        external_ids.add(external_id)
        codes = list(dict.fromkeys(row['departmentCodes']))
        if not codes or any(code not in department_by_code for code in codes):
            raise ValueError('员工必须归属至少一个已复核的业务部门。')
        membership_departments = set()
        for code in codes:
            department_id = department_by_code[code]
            ancestors = {department_id}
            parent_id = departments[department_id - 1]['parentId']
            while parent_id is not None:
                ancestors.add(parent_id)
                parent_id = departments[parent_id - 1]['parentId']
            if department_by_name.get(row['branch']) not in ancestors or department_id == course_department:
                raise ValueError('员工的组织映射与员工表分公司不一致。')
            membership_departments.add(department_id)
        membership_departments.add(course_department)
        users.append({'_id': user_id, 'externalId': external_id, 'name': row['name'],
                      'position': row['position'], 'telephone': row['telephone'], 'enabled': True})
        for membership_department in sorted(membership_departments):
            memberships.append({'_id': len(memberships) + 1, 'userId': user_id,
                                'departmentId': membership_department})
        grant_id = uuid5(NAMESPACE_URL, f'melonhub:{DATASET}:{COURSE}:{external_id}:{role}')
        grants.append({'_id': user_id, 'userId': user_id, 'roleId': role_ids[role], 'expiresAt': None,
                       'grantId': str(grant_id), 'grantedBy': 'employee-source-import'})

    counts = dict(Counter(roles[grant['roleId'] - 1]['code'] for grant in grants))
    if len(users) != EXPECTED_EMPLOYEES or counts != preview['summary']['courseRoleCounts']:
        raise ValueError('员工总数或角色计数与复核预览不一致。')
    documents = {'departments': departments, 'users': users, 'memberships': memberships,
                 'applications': [{'_id': 1, 'code': COURSE, 'name': '课程项目管理系统', 'enabled': True}],
                 'roles': roles, 'roleGrants': grants,
                 'applicationPermissions': permission_nodes, 'applicationApis': operations}
    return documents, counts


def verify_documents(database, documents, session):
    """Compare all documents exactly while keeping personal data out of the report."""
    for name, expected in documents.items():
        with database[name].find({}, session=session).sort('_id', 1) as cursor:
            for document in expected:
                if next(cursor, None) != document:
                    raise ValueError(f'{name} 的文档内容或数量与源表不一致。')
            if next(cursor, None) is not None:
                raise ValueError(f'{name} 另有未纳入本次导入的文档。')


def import_documents(database, documents, fingerprint):
    from pymongo import ASCENDING, ReadPreference
    from pymongo.errors import OperationFailure
    from pymongo.read_concern import ReadConcern
    from pymongo.write_concern import WriteConcern

    if not database.client.admin.command('hello').get('setName'):
        raise ValueError('MongoDB 未启用副本集。员工、组织关系及角色需要在同一事务中提交。')
    expected_collections = set(documents) | {'imports'}
    present = set(database.list_collection_names())
    if present - expected_collections:
        raise ValueError('目标库含其他业务集合。请指定本次员工数据专用的空库。')
    existing = database.imports.find_one({'_id': DATASET})
    if existing is None and any(database[name].find_one({}, projection={'_id': True}) is not None for name in present):
        raise ValueError('目标库含已存在的数据，导入需要新库。')
    if existing is not None and existing.get('sourceSha256') != fingerprint:
        raise ValueError('已有导入使用了不同的源数据，请使用新库。')

    for name, keys in INDEXES.items():
        for key in keys:
            database[name].create_index([(field, ASCENDING) for field in key], unique=True)
    if 'imports' not in present:
        try:
            database.create_collection('imports', check_exists=False)
        except OperationFailure as error:
            if error.code != 48:
                raise

    def write(session):
        marker = database.imports.find_one({'_id': DATASET}, session=session)
        if marker is not None:
            if marker.get('sourceSha256') != fingerprint:
                raise ValueError('目标库已导入不同的源数据。')
            verify_documents(database, documents, session)
            return 'verified-existing'
        if any(database[name].find_one({}, projection={'_id': True}, session=session) is not None
               for name in expected_collections):
            raise ValueError('目标库已经包含数据，导入已回滚。')

        database.imports.insert_one({'_id': DATASET, 'sourceSha256': fingerprint}, session=session)
        for name, rows in documents.items():
            for offset in range(0, len(rows), 500):
                database[name].insert_many(rows[offset:offset + 500], session=session)
        verify_documents(database, documents, session)
        return 'inserted'

    with database.client.start_session() as session:
        return session.with_transaction(write, read_concern=ReadConcern('snapshot'),
                                        write_concern=WriteConcern('majority'), read_preference=ReadPreference.PRIMARY)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--employee', type=Path, default=REVIEW / '市政公司员工信息表.xlsx')
    parser.add_argument('--department', type=Path, default=REVIEW / '市政公司部门信息表.xlsx')
    parser.add_argument('--review', type=Path, default=PREFLIGHT / 'employee_department_exception_groups.json')
    parser.add_argument('--database', default='melonhub_employee_import')
    parser.add_argument('--apply', action='store_true', help='提交事务；默认仅验证源表和复核结果')
    args = parser.parse_args()
    if not re.fullmatch(r'melonhub_[a-z0-9_]{1,45}', args.database):
        parser.error('目标库必须是 melonhub_ 前缀的专用 MongoDB 数据库。')
    try:
        preview, fingerprint = load_sources(args.employee, args.department, args.review)
        documents, counts = build_documents(preview)
    except (ValueError, KeyError, TypeError, OSError, IndexError, ParseError) as error:
        detail = str(error) if type(error) is ValueError else '无法读取或验证源表与复核预览。'
        parser.exit(1, detail + '\n')

    summary = {'result': 'validated', 'sourceSha256': fingerprint, 'counts': {k: len(v) for k, v in documents.items()},
               'roleGrants': counts}
    if args.apply:
        uri = os.environ.get('MELONHUB_MONGODB_URI')
        if not uri:
            parser.error('提交导入需要在当前进程的 MELONHUB_MONGODB_URI 中配置专用 MongoDB 连接。')
        try:
            from pymongo import MongoClient
            from pymongo.errors import PyMongoError
        except ImportError:
            parser.exit(1, '提交导入需要安装 PyMongo。\n')
        try:
            with MongoClient(uri, appname='MelonHub employee import', serverSelectionTimeoutMS=8000) as client:
                summary.update(result=import_documents(client[args.database], documents, fingerprint), database=args.database)
        except ValueError as error:
            parser.exit(1, str(error) + '\n')
        except PyMongoError as error:
            parser.exit(1, f'MongoDB 导入未确认提交。使用相同源文件复查或重试。错误类别 {type(error).__name__}。\n')
    print(json.dumps(summary, ensure_ascii=False))


if __name__ == '__main__':
    sys.exit(main())
