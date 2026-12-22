"""在本机空白演练库运行真实浏览器写入验证。应用、角色、规则和用户将保留在演练库。"""

import argparse
import getpass
import re
from pathlib import Path
from urllib.parse import urlsplit
from playwright.sync_api import sync_playwright


# 仅在一次性本机库里造数，所有名称和编码都局限于此测试。
TIMEOUT_MS = 30_000
APP_NAME, APP_CODE, OWNER = "外部系统测试", "test-external", "验收小组"
TEAM_NAME, TEAM_CODE = "测试部门", "test-team"
EMPLOYEE_NAME, EMPLOYEE_CODE = "测试人员", "test-member"
ROOT, MENU, PAGE = "系统登录", "业务管理", "条目列表"
VIEW_CODE, APPLY_CODE, APPROVE_CODE = "test.list", "test.submit", "test.review"
PERMISSIONS = (
    ("test.login", ROOT, "登录"),
    ("test.manage", MENU, "菜单", ROOT),
    (VIEW_CODE, PAGE, "页面", MENU),
    (APPLY_CODE, "提交", "按钮", PAGE),
    (APPROVE_CODE, "审核", "按钮", PAGE),
)
READER, APPLICANT, REVIEWER = "查询角色", "提交角色", "审核角色"
APPLICANT_CODE = "test-applicant"
ROLES = (
    ("test-reader", READER, [VIEW_CODE]),
    (APPLICANT_CODE, APPLICANT, [APPLY_CODE], READER),
    ("test-reviewer", REVIEWER, [APPROVE_CODE], READER),
)
DIRECT_CONFLICT, INHERITED_CONFLICT = "test-direct", "test-invalid"
INVALID_ROLES = (
    (DIRECT_CONFLICT, "互斥按钮", [APPLY_CODE, APPROVE_CODE]),
    (INHERITED_CONFLICT, "继承冲突", [APPROVE_CODE], APPLICANT),
)
CONFLICT_CODE = "CONSTRAINT_MUTUAL_EXCLUSION"
EXPECTED_REJECTIONS = [409, 409, 409]


def run(p, port, admin, passwd, evidence=None, mode="local"):
    if not 1024 <= port <= 65535:
        raise ValueError("需要本机演练服务端口")
    base = "http://127.0.0.1:" + str(port)
    dist = (Path(__file__).resolve().parents[1] / "frontend" / "dist").resolve()
    if not (dist / "index.html").is_file():
        raise RuntimeError("请先构建 frontend")
    p.set_default_timeout(TIMEOUT_MS)
    events = []
    errors = []

    def serve(route):
        url = urlsplit(route.request.url)
        if url.netloc != urlsplit(base).netloc:
            return route.abort()
        if url.path.startswith("/api/"):
            return route.continue_()
        file = (dist / (url.path.lstrip("/") or "index.html")).resolve()
        if file.is_file() and dist in file.parents:
            return route.fulfill(path=str(file))
        return route.abort()

    def on_response(r):
        url = urlsplit(r.url)
        if url.path.startswith("/api/"):
            events.append((r.request.method, url.path, r.status))

    p.on("pageerror", lambda e: errors.append(type(e).__name__))
    p.on("response", on_response)
    p.route("**/*", serve)
    dlg = p.locator(".ant-modal:visible").last
    panel = p.locator(".ant-tabs-tabpane-active:visible")

    def go(path):
        p.goto(base + "/#/" + path)
        p.wait_for_load_state("networkidle")

    def exact(text, loc=p):
        return loc.get_by_text(text, exact=True).filter(visible=True).first

    def choose(group, text):
        group.locator(".ant-select-selector").click()
        p.locator(".ant-select-item-option:visible").filter(has_text=text).first.click()

    def post(endpoint, action, method="POST", conflict=False):
        with p.expect_response(
            lambda r: r.request.method == method and urlsplit(r.url).path.endswith(endpoint)
        ) as event:
            action()
        r = event.value
        if conflict:
            assert r.status == 409 and r.json()["code"] == CONFLICT_CODE, (endpoint, r.status)
        else:
            assert r.ok, (endpoint, r.status)
        if r.status != 204:
            r.body()
        return r

    def submit(endpoint, method="POST", conflict=False):
        response = post(endpoint, dlg.locator(".ant-modal-footer .ant-btn-primary").click, method, conflict)
        if not conflict:
            dlg.wait_for(state="hidden")
        return response

    def shot(name, loc=None):
        if evidence is not None:
            (loc if loc is not None else p).screenshot(
                path=evidence / (mode + "-" + name + ".png"), animations="disabled"
            )

    go("applications")
    p.locator("input[type=text]:visible").first.fill(admin)
    p.locator("input[type=password]:visible").first.fill(passwd)
    p.locator("button:visible").filter(has_text=re.compile(r"登\s*录")).last.click()
    p.locator("input[type=password]:visible").first.wait_for(state="hidden")
    go("applications")
    # 仅允许刚初始化的本机测试库，不在已有接入系统的环境运行。
    rows = p.locator("tr[data-row-key]:visible")
    rows.first.wait_for()
    if rows.count() != 1 or "melonhub-console" not in rows.first.inner_text():
        raise RuntimeError("只允许刚初始化且仅有内置控制台的本机测试环境")
    exact("接入软件").click()
    dlg.locator("input").first.fill(APP_NAME)
    dlg.get_by_placeholder("例如：oa").fill(APP_CODE)
    dlg.get_by_placeholder("团队或联系人").fill(OWNER)
    post("/admin/applications", dlg.locator(".ant-modal-footer .ant-btn-primary").click)
    exact("我已妥善保存").click()
    exact("新建权限").wait_for()
    assert "tab=permissions" in p.url and APP_NAME in panel.inner_text()
    print("app OK")

    def permission(code, label, kind, parent=None):
        exact("新建权限").click()
        dlg.locator("input").nth(0).fill(code)
        dlg.locator("input").nth(1).fill(label)
        select = dlg.locator(".ant-select")
        choose(select.first, kind)
        if parent:
            choose(select.nth(1), parent)
        submit("/permissions")
        row = panel.locator("tr[data-row-key]").filter(has_text=code)
        row.wait_for()
        return int(row.get_attribute("data-row-key"))

    login, menu, page_id, apply_id, approve_id = [permission(*row) for row in PERMISSIONS]
    p.reload(wait_until="networkidle")
    assert panel.locator("tr[data-row-key]").count() == len(PERMISSIONS)
    shot("permissions", panel)
    print("permissions OK", login, menu, page_id, apply_id, approve_id)

    def role_draft(code, name, buttons, parent=None):
        exact("新建全局角色").click()
        dlg.get_by_placeholder("例如 course.manager").fill(code)
        dlg.get_by_placeholder("例如 教学管理员").fill(name)
        if parent:
            choose(dlg.locator(".role-fields .ant-select"), parent)
            dlg.get_by_placeholder("选填").click()
        dlg.locator(".app-item").filter(has_text=APP_NAME).click()
        for code in buttons:
            dlg.locator(".ant-tree-treenode").filter(has=p.get_by_text(code, exact=True)).locator(
                ".ant-tree-checkbox"
            ).click()

    def add_role(code, name, buttons, parent=None):
        role_draft(code, name, buttons, parent)
        submit("/roles")
        row = panel.locator("tr[data-row-key]").filter(has_text=code)
        row.wait_for()
        return int(row.get_attribute("data-row-key"))

    go("authorization?tab=roles")
    reader, applicant, reviewer = [add_role(*row) for row in ROLES]
    p.reload(wait_until="networkidle")
    panel.locator("tr[data-row-key]").filter(has_text=APPLICANT_CODE).locator("button").first.click()
    exact("权限预览", dlg).click()
    exact(f"角色继承 · {READER}", dlg).wait_for()
    assert dlg.locator(".preview .direct").count() == 1
    assert APPLY_CODE in dlg.locator(".preview").inner_text()
    shot("inherit", dlg)
    dlg.locator(".ant-modal-close").click()
    dlg.wait_for(state="hidden")
    print("role inheritance OK", reader, applicant, reviewer)

    def mutex(scope, left, right):
        exact("新建约束").click()
        exact(scope, dlg).click()
        exact("互斥", dlg).click()
        inputs = dlg.locator("input.ant-input-number-input")
        inputs.nth(0).fill(str(left))
        inputs.nth(1).fill(str(right))
        submit("/constraints")
        p.wait_for_load_state("networkidle")

    go("constraints")
    mutex("角色与权限", apply_id, approve_id)
    mutex("用户与角色", applicant, reviewer)
    p.reload(wait_until="networkidle")
    assert p.locator("tr[data-row-key]").filter(has_text="互斥").count() == 2
    shot("constraints", p.locator(".ant-card").last)
    go("authorization?tab=roles")
    role_draft(*INVALID_ROLES[0])
    submit("/roles", conflict=True)
    dlg.locator(".ant-alert-message").filter(has_text="互斥").first.wait_for()
    dlg.locator(".ant-modal-close").click()
    dlg.wait_for(state="hidden")
    role_draft(*INVALID_ROLES[1])
    submit("/roles", conflict=True)
    dlg.locator(".ant-alert-message").filter(has_text="互斥").first.wait_for()
    shot("permission-rejected", dlg)
    dlg.locator(".ant-modal-close").click()
    p.reload(wait_until="networkidle")
    assert panel.locator("tr[data-row-key]").filter(has_text=re.compile(f"{INHERITED_CONFLICT}|{DIRECT_CONFLICT}")).count() == 0
    print("role-permission exclusion OK")
    go("departments")
    exact("新建部门").click()
    dlg.get_by_placeholder("例如：研发中心").fill(TEAM_NAME)
    dlg.get_by_placeholder("例如：rd-center").fill(TEAM_CODE)
    submit("/admin/departments")
    go("users")
    exact("新建用户").click()
    dlg.locator("input").first.fill(EMPLOYEE_NAME)
    dlg.get_by_placeholder("与业务系统的用户 ID 一致").fill(EMPLOYEE_CODE)
    choose(dlg.locator(".ant-select"), TEAM_NAME)
    dlg.locator("input").first.click()
    submit("/admin/users")
    person = p.locator("tr[data-row-key]:visible").filter(has_text=EMPLOYEE_CODE)
    exact("分配角色", person).click()
    exact("保存分配").wait_for()

    def assign(title, rid, conflict=False):
        choose(
            panel.locator(".ant-select")
            .filter(has_text=re.compile(f"选择全局角色|{APPLICANT}|{REVIEWER}"))
            .first,
            title,
        )
        post("/roles/" + str(rid), exact("保存分配").click, "PUT", conflict)

    assign(APPLICANT, applicant)
    panel.locator("tr").filter(has_text=APPLICANT).first.wait_for()
    assign(REVIEWER, reviewer, True)
    p.locator(".ant-alert-message").filter(has_text="互斥").first.wait_for()
    shot("user-rejected")
    p.reload(wait_until="networkidle")
    assert panel.locator("tr").filter(has_text=APPLICANT).count() == 1
    assert panel.locator("tr").filter(has_text=REVIEWER).count() == 0
    assert not errors
    assert [code for _, _, code in events if code >= 400] == EXPECTED_REJECTIONS
    print("user-role exclusion OK")
    p.locator("button.account:visible").hover()
    post("/auth/console/logout", exact("退出登录").click)
    p.locator("input[type=password]:visible").wait_for()
    assert not errors


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--local-test-port", type=int, required=True)
    parser.add_argument("--username", required=True)
    parser.add_argument("--evidence", type=Path)
    args = parser.parse_args()
    if args.evidence:
        args.evidence.mkdir(parents=True, exist_ok=True)
    password = getpass.getpass("本机测试管理员密码 ")
    with sync_playwright() as pw:
        browser = pw.chromium.launch(channel="msedge")
        try:
            run(
                browser.new_page(locale="zh-CN", viewport={"width": 1470, "height": 1010}),
                args.local_test_port,
                args.username,
                password,
                args.evidence,
            )
        finally:
            browser.close()
