import runpy
from pathlib import Path
import unittest


handover = runpy.run_path(str(Path(__file__).resolve().parents[1] / 'prepare-sg-handover.py'))


class EmployeeHandoverTest(unittest.TestCase):
    def setUp(self):
        self.data = {
            'employees': [
                dict(name='经理甲', externalId='SG000001', branch='总公司', departmentCodes=['lead'], courseRoleCode='teacher'),
                dict(name='经理甲', externalId='SG000002', branch='分公司', departmentCodes=['other'], courseRoleCode='student'),
                dict(name='员工乙', externalId='SG000003', branch='总公司', departmentCodes=['lead'], courseRoleCode='teacher'),
            ],
            'departments': [
                dict(name='总公司', parentName=None, code='root', manager='经理甲'),
                dict(name='领导', parentName='总公司', code='lead', manager='经理甲'),
                dict(name='分公司', parentName='总公司', code='other', manager='经理甲'),
                dict(name='新增部', parentName='总公司', code='new', manager=''),
            ],
        }

    def test_preserves_two_scopes_without_merging_namesakes(self):
        rows = handover['plan'](self.data, {})
        self.assertEqual([r['employeeNumber'] for r in rows], [None, None, None, 'SG000001', 'SG000001', 'SG000002', None])

    def test_ambiguous_department_does_not_grant_privileges(self):
        self.data['employees'][2]['name'] = '经理甲'
        self.assertFalse(any(r['employeeNumber'] for r in handover['plan'](self.data, {}) if r['code'] in {'root', 'lead'}))

    def test_requires_verified_employee_and_rejects_conflicting_kinds(self):
        self.assertEqual(handover['plan'](self.data, {'platform': 'SG000003'})[0]['employeeNumber'], 'SG000003')
        for mapping in ({'platform': 'SG000001'}, {'platform': 'admin'}, {'platform': 'SG000999'},
                        {'lead': 'SG000002'}, {'unknown': 'SG000003'}):
            with self.assertRaises(ValueError):
                handover['plan'](self.data, mapping)
