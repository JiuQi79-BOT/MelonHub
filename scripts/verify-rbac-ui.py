"""在本机空白演练库运行真实浏览器写入验证。应用、角色、规则和用户将保留在演练库。"""

import argparse
import getpass
import re
from pathlib import Path
from urllib.parse import urlsplit
from playwright.sync_api import sync_playwright


def run(p, port, admin, passwd, evidence=None, mode="local"):
    if not 1024 <= port <= 65535:
        raise ValueError("需要本机演练服务端口")
    base = "http://127.0.0.1:" + str(port)
    dist = (Path(__file__).resolve().parents[1] / "frontend" / "dist").resolve()
    if not (dist / "index.html").is_file():
        raise RuntimeError("请先构建 frontend")
    p.set_default_timeout(20000)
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
            assert r.status == 409 and r.json()["code"] == "CONSTRAINT_MUTUAL_EXCLUSION", (endpoint, r.status)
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
    dlg.locator("input").first.fill("实验室预约")
    dlg.get_by_placeholder("例如：oa").fill("lab-booking")
    dlg.get_by_placeholder("团队或联系人").fill("验收小组")
    post("/admin/applications", dlg.locator(".ant-modal-footer .ant-btn-primary").click)
    exact("我已妥善保存").click()
    exact("新建权限").wait_for()
    assert "tab=permissions" in p.url and "实验室预约" in panel.inner_text()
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

    login = permission("lab.login", "登录实验室", "登录")
    menu = permission("lab.booking", "预约管理", "菜单", "登录实验室")
    page_id = permission("lab.requests", "预约列表", "页面", "预约管理")
    apply_id = permission("lab.apply", "提交预约", "按钮", "预约列表")
    approve_id = permission("lab.approve", "审核预约", "按钮", "预约列表")
    p.reload(wait_until="networkidle")
    assert panel.locator("tr[data-row-key]").count() == 5
    shot("permissions", panel)
    print("permissions OK", login, menu, page_id, apply_id, approve_id)

    def role_draft(code, name, buttons, parent=None):
        exact("新建全局角色").click()
        dlg.get_by_placeholder("例如 course.manager").fill(code)
        dlg.get_by_placeholder("例如 教学管理员").fill(name)
        if parent:
            choose(dlg.locator(".role-fields .ant-select"), parent)
            dlg.get_by_placeholder("选填").click()
        dlg.locator(".app-item").filter(has_text="实验室预约").click()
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
    reader = add_role("lab-reader", "预约查询", ["lab.requests"])
    applicant = add_role("lab-applicant", "预约申请员", ["lab.apply"], "预约查询")
    reviewer = add_role("lab-reviewer", "预约审核员", ["lab.approve"], "预约查询")
    p.reload(wait_until="networkidle")
    panel.locator("tr[data-row-key]").filter(has_text="lab-applicant").locator("button").first.click()
    exact("权限预览", dlg).click()
    exact("角色继承 · 预约查询", dlg).wait_for()
    assert dlg.locator(".preview .direct").count() == 1
    assert "lab.apply" in dlg.locator(".preview").inner_text()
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
    role_draft("lab-direct", "不能直接同时授予", ["lab.apply", "lab.approve"])
    submit("/roles", conflict=True)
    dlg.locator(".ant-alert-message").filter(has_text="互斥").first.wait_for()
    dlg.locator(".ant-modal-close").click()
    dlg.wait_for(state="hidden")
    role_draft("lab-invalid", "违规角色", ["lab.approve"], "预约申请员")
    submit("/roles", conflict=True)
    dlg.locator(".ant-alert-message").filter(has_text="互斥").first.wait_for()
    shot("permission-rejected", dlg)
    dlg.locator(".ant-modal-close").click()
    p.reload(wait_until="networkidle")
    assert panel.locator("tr[data-row-key]").filter(has_text=re.compile("lab-invalid|lab-direct")).count() == 0
    print("role-permission exclusion OK")
    go("departments")
    exact("新建部门").click()
    dlg.get_by_placeholder("例如：研发中心").fill("实验中心")
    dlg.get_by_placeholder("例如：rd-center").fill("lab-team")
    submit("/admin/departments")
    go("users")
    exact("新建用户").click()
    dlg.locator("input").first.fill("预约测试员")
    dlg.get_by_placeholder("与业务系统的用户 ID 一致").fill("demo-worker")
    choose(dlg.locator(".ant-select"), "实验中心")
    dlg.locator("input").first.click()
    submit("/admin/users")
    person = p.locator("tr[data-row-key]:visible").filter(has_text="demo-worker")
    exact("分配角色", person).click()
    exact("保存分配").wait_for()

    def assign(title, rid, conflict=False):
        choose(
            panel.locator(".ant-select")
            .filter(has_text=re.compile("选择全局角色|预约申请员|预约审核员"))
            .first,
            title,
        )
        post("/roles/" + str(rid), exact("保存分配").click, "PUT", conflict)

    assign("预约申请员", applicant)
    panel.locator("tr").filter(has_text="预约申请员").first.wait_for()
    assign("预约审核员", reviewer, True)
    p.locator(".ant-alert-message").filter(has_text="互斥").first.wait_for()
    shot("user-rejected")
    p.reload(wait_until="networkidle")
    assert panel.locator("tr").filter(has_text="预约申请员").count() == 1
    assert panel.locator("tr").filter(has_text="预约审核员").count() == 0
    assert not errors
    assert [code for _, _, code in events if code >= 400] == [409, 409, 409]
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
