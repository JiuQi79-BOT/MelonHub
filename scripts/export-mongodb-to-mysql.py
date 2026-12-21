"""Build a MySQL reconciliation script from a private MongoDB Extended JSON backup."""

import argparse
from datetime import datetime, timezone
import gzip
import json
from pathlib import Path


TABLES = {
    'departments': ('departments', ('id', 'name', 'code', 'parent_id', 'manager_name')),
    'applications': ('applications', ('id', 'name', 'code', 'enabled', 'description', 'owner', 'created_at')),
    'users': ('users', ('id', 'external_id', 'name', 'email', 'position', 'telephone', 'enabled', 'created_at')),
    'memberships': ('memberships', ('user_id', 'department_id')),
    'applicationKeys': ('application_keys', ('id', 'application_id', 'name', 'key_prefix', 'key_hash', 'created_by',
                                            'created_at', 'expires_at', 'last_used_at', 'revoked_at')),
    'applicationPermissions': ('application_permissions', ('id', 'application_id', 'parent_id', 'code', 'name', 'kind',
                                                            'route', 'sort_order', 'enabled')),
    'applicationApis': ('application_apis', ('id', 'application_id', 'code', 'name', 'method', 'route', 'route_key',
                                              'authority_code', 'enabled', 'version')),
    'roles': ('global_roles', ('id', 'code', 'name', 'description', 'enabled')),
    'roleGrants': ('global_role_grants', ('id', 'user_id', 'role_id', 'grant_id', 'granted_by', 'expires_at')),
    'identityCredentials': ('identity_credentials', ('user_id', 'username', 'password_hash', 'enabled',
                                                      'mfa_secret', 'mfa_pending_secret', 'mfa_last_step', 'created_at')),
    'consoleOperatorScopes': ('console_operator_scopes', ('user_id', 'scope_kind', 'department_id', 'application_id')),
    'auditEvents': ('audit_events', ('id', 'actor', 'action', 'target', 'department_id', 'application_id', 'detail',
                                     'source_ip', 'request_id', 'identity_type', 'identity_object_type',
                                     'identity_object_id', 'created_at', 'seal_seq', 'prev_hash', 'chain_hash')),
}

EMPTY_COLLECTIONS = {'identitySessions', 'applicationAuditScopes', 'roleGovernance', 'webhooks', 'webhookDeliveries'}
METADATA_COLLECTIONS = {'imports', 'managementSequences', 'authorizationSequences', 'webhookSequences'}
ALIASES = {'id': '_id', 'key_prefix': 'prefix', 'scope_kind': 'kind', 'seal_seq': 'sealSequence',
           'prev_hash': 'previousHash'}
DEFAULTS = {'description': '', 'owner': ''}
DATE_COLUMNS = {'created_at', 'expires_at', 'last_used_at', 'revoked_at', 'updated_at'}
PRIMARY_KEYS = {'memberships': ('user_id', 'department_id'),
                'application_api_permissions': ('api_id', 'permission_id'),
                'global_role_permissions': ('role_id', 'permission_id'),
                'global_role_inheritances': ('role_id', 'parent_id'),
                'identity_credentials': ('user_id',), 'console_operator_scopes': ('user_id',)}


def source_field(collection, column):
    if column == 'user_id' and collection in {'identityCredentials', 'consoleOperatorScopes'}:
        return '_id'
    first, *rest = column.split('_')
    return ALIASES.get(column, first + ''.join(word.title() for word in rest))


def load(path):
    from bson import json_util

    collections = {}
    with gzip.open(path, 'rt', encoding='utf-8') as source:
        for line in source:
            entry = json_util.loads(line)
            name = entry['name']
            if name in collections:
                raise ValueError('备份中有重复集合。')
            collections[name] = entry['documents']
    required = set(TABLES) | {'auditSeals'}
    supported = required | EMPTY_COLLECTIONS | METADATA_COLLECTIONS
    if required - collections.keys() or collections.keys() - supported:
        raise ValueError('备份缺少已知集合或含未识别的集合。')
    if any(collections.get(name) for name in EMPTY_COLLECTIONS):
        raise ValueError('该备份包含本脚本尚未映射的会话、治理范围或 Webhook 业务记录。')
    return collections


def literal(value, column):
    if value is None:
        return 'NULL'
    if isinstance(value, datetime):
        if value.tzinfo:
            value = value.astimezone(timezone.utc).replace(tzinfo=None)
        if column != 'expires_at':
            value = value.replace(microsecond=0)
        return "'" + value.isoformat(sep=' ', timespec='microseconds') + "'"
    if isinstance(value, bool):
        return str(int(value))
    if isinstance(value, int):
        return str(value)
    if isinstance(value, str):
        return 'CONVERT(0x' + value.encode('utf-8').hex() + ' USING utf8mb4)' if value else "''"
    raise ValueError('备份含未支持的字段类型。')


def relational_rows(collections):
    result = {}
    for collection, (table, columns) in TABLES.items():
        rows = []
        for document in collections[collection]:
            row = {column: document.get(source_field(collection, column)) for column in columns}
            for column in DEFAULTS.keys() & row.keys():
                if row[column] is None:
                    row[column] = DEFAULTS[column]
            rows.append(row)
        result[table] = columns, rows
    for table, collection, owner, target, field in (
        ('application_api_permissions', 'applicationApis', 'api_id', 'permission_id', 'permissionIds'),
        ('global_role_permissions', 'roles', 'role_id', 'permission_id', 'permissionIds'),
        ('global_role_inheritances', 'roles', 'role_id', 'parent_id', 'parentIds'),
    ):
        result[table] = (owner, target), [
            {owner: document['_id'], target: child}
            for document in collections[collection] for child in document[field]
        ]
    seal, = collections['auditSeals']
    seq = seal['lastSequence']
    row = {'id': 1, 'last_id': seq, 'last_seq': seq, 'sealed_count': seq, 'last_hash': seal['lastHash'],
           'updated_at': seal['updatedAt'], 'anchor_seq': 0, 'anchor_hash': '0' * 64,
           'v2_from_seq': 1, 'identity_audit_from_seq': 1}
    result['audit_seal'] = tuple(row), [row]
    return result


def reconcile_sql(tables):
    yield "SET NAMES utf8mb4;"
    yield "SET SESSION time_zone = '+00:00';"
    for table, (columns, _) in tables.items():
        nullable_columns = ', '.join(
            f'CAST(NULL AS DATETIME(6)) AS {column}' if column in DATE_COLUMNS
            else f'NULLIF({column}, NULL) AS {column}'
            for column in columns
        )
        yield f'CREATE TEMPORARY TABLE expected_{table} AS SELECT {nullable_columns} FROM {table} WHERE FALSE;'
    yield "START TRANSACTION READ ONLY;"
    for table, (columns, rows) in tables.items():
        staging = f'expected_{table}'
        column_list = ', '.join(columns)
        for offset in range(0, len(rows), 500):
            values = [
                '(' + ', '.join(literal(row[column], column) for column in columns) + ')'
                for row in rows[offset:offset + 500]
            ]
            yield f'INSERT INTO {staging} ({column_list}) VALUES\n' + ',\n'.join(values) + ';'
        keys = PRIMARY_KEYS.get(table, ('id',))
        match_key = ' AND '.join(f'expected.{key} = actual.{key}' for key in keys)
        same_row = ' AND '.join(
            f'(expected.{column} IS NULL OR expected.{column} <=> actual.{column})'
            if column == 'created_at' and table in {'users', 'applications', 'identity_credentials'}
            else f'(expected.{column} <=> actual.{column})' if column in DATE_COLUMNS
            else f'(BINARY expected.{column} <=> BINARY actual.{column})' for column in columns
        )
        yield (f"SELECT '{table}', COUNT(*), (SELECT COUNT(*) FROM {table}), "
               f'COUNT(CASE WHEN actual.{keys[0]} IS NOT NULL AND {same_row} THEN 1 END) '
               f'FROM {staging} expected LEFT JOIN {table} actual ON {match_key};')
    yield 'ROLLBACK;'


def import_missing_sql(tables):
    """仅用于密文迁移之前的离线副本。对已有主键不做 UPDATE，其他冲突立即失败。"""
    yield "SET NAMES utf8mb4;"
    yield "SET SESSION time_zone = '+00:00';"
    yield "START TRANSACTION;"
    for table, (columns, rows) in tables.items():
        keys = PRIMARY_KEYS.get(table, ('id',))
        if 'parent_id' in columns and 'id' in columns:
            remaining = {r['id']: r for r in rows}
            ordered = []
            while remaining:
                roots = [r for r in remaining.values() if r['parent_id'] not in remaining]
                if not roots:
                    raise ValueError('父子关系存在环。')
                ordered.extend(remaining.pop(r['id']) for r in roots)
            rows = ordered
        names = ', '.join(columns)
        yield f"SELECT '{table}' AS table_name, COUNT(*) AS before_count FROM {table};"
        for row in rows:
            values = ', '.join(literal(row[c], c) for c in columns)
            match = ' AND '.join(f'{k} = {literal(row[k], k)}' for k in keys)
            yield (f'INSERT INTO {table} ({names}) SELECT {values} FROM DUAL '
                   f'WHERE NOT EXISTS (SELECT 1 FROM {table} WHERE {match});')
        yield f"SELECT '{table}' AS table_name, COUNT(*) AS after_count FROM {table};"
    yield 'COMMIT;'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('backup', type=Path)
    parser.add_argument('--reconcile', type=Path, help='新建私有 SQL 文件。对账结果仅含表名与计数。')
    parser.add_argument('--import-missing', type=Path, help='新建私有 SQL 文件，仅向 V34–V36 副本补缺失主键。')
    args = parser.parse_args()
    try:
        tables = relational_rows(load(args.backup))
        if args.import_missing:
            import os
            with os.fdopen(os.open(args.import_missing, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600),
                           'w', encoding='utf-8') as output:
                for statement in import_missing_sql(tables):
                    output.write(statement + '\n')
        if args.reconcile:
            with args.reconcile.open('x', encoding='utf-8') as output:
                for statement in reconcile_sql(tables):
                    output.write(statement + '\n')
    except (ValueError, OSError, ImportError, KeyError, TypeError) as error:
        parser.exit(1, f'备份验证失败：{type(error).__name__}。没有执行数据库操作。\n')
    print(json.dumps({table: len(rows) for table, (_, rows) in tables.items()}))


if __name__ == '__main__':
    main()
