"""对构建后的控制台执行浏览器冒烟测试。只提供本机模拟接口，不需要生产凭据。"""
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
import json
import os
from pathlib import Path
import threading
from urllib.parse import parse_qs, urlsplit
from playwright.sync_api import sync_playwright

DIST = Path(__file__).resolve().parents[1] / "frontend" / "dist"
ROOT = "/api/admin/authorization"
ROLE = dict(id=3, name="课程教师", code="teacher", enabled=True, permissionIds=[8], parentIds=[])
PERMISSION = dict(id=8, code="login", name="允许登录", kind="LOGIN", enabled=True, applicationId=2, parentId=None)
USER = dict(id=4, name="示例员工", externalId="sample-04", email="", departmentIds=[1], enabled=True)
LATER_USER = dict(USER, id=81, name="后页员工", externalId="sample-81")
DEPARTMENT = dict(id=1, name="教研室", code="teaching", memberCount=1)
APP = dict(id=2, name="课程管理", enabled=True, code="course-project-management", permissionCount=1)
RESPONSES = {
    "/api/auth/console/me": dict(username="admin", displayName="演示管理员", roleName="平台管理",
        role="SUPER_ADMIN", allApplications=True, allDepartments=True, departmentIds=[], applicationIds=[],
        functions=["org.view", "system.view", "authorization.view", "authorization.assign",
                   "authorization.configure", "authorization.import", "governance.view", "user.manage", "audit.view", "role.manage"]),
    "/api/health": dict(status="UP", database="UP", cache="UP"),
    "/api/admin/system/status": dict(
        counts=dict(users=1, enabledUsers=1, roles=1, permissions=1, assignments=1,
                    departments=1, applications=1, enabledApplications=1),
        database="UP", cache="UP", rateLimit="GLOBAL", uptimeSeconds=100,
        audit=dict(total=0, unsealed=0, lastSeq=0, anchorSeq=0)),
    "/api/admin/audit": dict(items=[], total=0, page=1, size=50),
    "/api/admin/audit/runtime": dict(items=[], available=True),
    ROOT + "/applications/2/api-catalog": [],
    "/api/admin/departments": [DEPARTMENT],
    "/api/admin/applications": [APP],
    "/api/admin/users": dict(items=[USER], total=1, page=1, size=20),
    ROOT + "/roles": [ROLE],
    ROOT + "/constraints": [],
    ROOT + "/governance": dict(items=[], total=0),
    **{ROOT + f"/console-operators/{uid}/scope": None for uid in (4, 81)},
    **{ROOT + f"/users/{uid}/applications/2/audit-scope": dict(departmentIds=[]) for uid in (4, 81)},
    ROOT + "/users/81/roles": [],
    ROOT + "/users/4/roles": [dict(roleId=3, grantId="test", grantedBy="demo", expiresAt=None)],
    ROOT + "/applications/2/permissions": [PERMISSION],
    ROOT + "/users/4/applications/2/permissions": dict(loginAllowed=True, direct=[PERMISSION], inherited=[]),
}
CONSOLE = dict(id=9, name="MelonHub 平台", enabled=True, code="melonhub-console", permissionCount=5)
RESPONSES["/api/admin/applications"].append(CONSOLE)
RESPONSES[ROOT + "/applications/2/permissions"].extend([
    dict(PERMISSION, id=80, parentId=8, name="课程列表", kind="MENU", code="course.list", sortOrder=1),
    dict(PERMISSION, id=81, parentId=80, name="编辑课程", kind="BUTTON", code="course.edit", sortOrder=2),
])

RESPONSES[ROOT + "/roles"].append(dict(ROLE, id=4, name="平台超级管理员", code="platform.superadmin"))
RESPONSES[ROOT + "/applications/9/permissions"] = [
    dict(PERMISSION, applicationId=9, id=90, name="平台登录", sortOrder=0),
    dict(PERMISSION, applicationId=9, id=91, parentId=90, name="授权管理", kind="MENU", code="console.menu.access", sortOrder=1),
    dict(PERMISSION, applicationId=9, id=92, parentId=91, name="查看授权", kind="MENU", code="authorization.view", sortOrder=1),
    dict(PERMISSION, applicationId=9, id=93, parentId=91, name="配置授权", kind="BUTTON", code="authorization.configure", sortOrder=2),
    dict(PERMISSION, applicationId=9, id=94, parentId=91, name="导入授权", kind="BUTTON", code="authorization.import", sortOrder=3),
]
RESPONSES[ROOT + "/applications/9/api-catalog"] = [
    dict(id=11, method="POST", route="/api/admin/authorization/example", name="配置并导入", permissionIds=[93, 94], allRequired=True),
    dict(id=12, method="GET", route="/api/admin/authorization/applications", name="查看授权", permissionIds=[92]),
]
errors = []


class Server(SimpleHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def save_role(self, role_id):
        expected = ROOT + "/roles" + ("" if self.command == "POST" else "/" + str(role_id))
        if self.path != expected:
            errors.append(self.path)
            return self.send_error(404)
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        roles = RESPONSES[ROOT + "/roles"]
        roles[:] = [item for item in roles if item["id"] != role_id]
        roles.append(dict(body, id=role_id))
        self.send_response(201 if self.command == "POST" else 200)
        self.send_header("Content-Type", "application/json")
        self.end_headers()
        self.wfile.write(json.dumps(roles[-1]).encode())

    def do_POST(self):
        self.save_role(42)

    def do_PUT(self):
        self.save_role(42)

    def do_GET(self):
        path = urlsplit(self.path).path
        if not path.startswith("/api/"):
            return super().do_GET()
        if path not in RESPONSES:
            errors.append(path)
            return self.send_error(404)
        data = RESPONSES[path]
        # The user table can find an account outside the picker's first page.
        if path == "/api/admin/users" and parse_qs(urlsplit(self.path).query).get("keyword") == [LATER_USER["externalId"]]:
            data = dict(data, items=[LATER_USER])
        payload = json.dumps(data).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)


def check(page, base):
    page.set_default_timeout(6500)
    page.on("pageerror", lambda error: errors.append(str(error)))
    page.add_init_script("sessionStorage.setItem('melonhub-token','browser-fixture')")
    for width in [1440, 375, 768]:
        page.set_viewport_size(dict(width=width, height=960))
        for path, text in [
            ("/", "权限概览"), ("/authorization", "课程教师"),
            ("/authorization?tab=grants&userId=4", "组合分配"),
            ("/authorization?tab=permissions&applicationId=2", "应用权限树"),
            ("/authorization?tab=catalog&applicationId=2", "API 目录"),
            ("/authorization?tab=governance", "全局申请与复核"),
            ("/audit", "运行日志"), ("/status", "待审批申请"),
            ("/constraints", "新建约束"), ("/users", "示例员工"),
            ("/departments", "教研室"), ("/applications", "课程管理"), ("/integration", "常用接口"),
        ]:
            print("checking", width, path)
            page.goto(base + "/#" + path)
            page.get_by_text(text, exact=True).first.wait_for()
            page.wait_for_load_state("networkidle")
            assert not errors, errors
            if path == "/authorization":
                assert page.get_by_role("tab", selected=True).inner_text().strip() == "全局角色"
            if "tab=" in path:
                assert page.get_by_role("tab", selected=True).inner_text().strip() == (
                    "用户角色" if "tab=grants" in path else text)
            if path == "/audit":
                page.get_by_text("运行日志", exact=True).first.click()
                page.get_by_text("MongoDB 运行日志", exact=True).wait_for()
                page.locator(".ant-modal-close").first.click()
                page.locator(".ant-modal").first.wait_for(state="hidden")
            if "tab=grants" in path:
                audit = page.locator(".ant-select").filter(has_text="选择可读取审计日志的部门")
                audit.click()
                option = page.locator(".ant-select-dropdown:visible .ant-select-item-option-content").filter(has_text="教研室")
                option.wait_for()
                assert option.evaluate("el => el.clientWidth >= el.scrollWidth"), (width, option.bounding_box())
                page.keyboard.press("Escape")
                page.get_by_text("组合分配", exact=True).first.click()
                page.get_by_text("组合分配全局角色", exact=True).wait_for()
                page.locator(".ant-modal-close").first.click()
                page.locator(".ant-modal").first.wait_for(state="hidden")
            if path == "/users":
                page.get_by_text("授权详情", exact=True).first.click()
                page.get_by_text("允许登录此应用", exact=True).wait_for()
                page.locator(".ant-drawer-close").first.click()
                page.locator(".ant-drawer-open").first.wait_for(state="hidden")
                search = page.get_by_placeholder("姓名、外部标识或邮箱", exact=True)
                search.fill(LATER_USER["externalId"])
                search.press("Enter")
                row = page.locator('tr[data-row-key="81"]:visible')
                row.get_by_text("分配角色", exact=True).click()
                page.wait_for_url("**/#/authorization?tab=grants&userId=81")
                page.wait_for_load_state("networkidle")
                picked = page.locator(".ant-tabs-tabpane-active .ant-select-selection-item").first
                assert picked.inner_text() == "后页员工（sample-81）", picked.inner_text()
                assert LATER_USER["externalId"] not in page.url
                page.reload()
                page.wait_for_load_state("networkidle")
                assert picked.inner_text() == "用户 #81（请搜索核对）", picked.inner_text()
                picker = page.locator(".ant-tabs-tabpane-active .ant-select").first
                picker.click()
                picker.locator("input").fill(LATER_USER["externalId"])
                page.locator(".ant-select-item-option:visible").filter(has_text="sample-81").first.click()
                assert picked.inner_text() == "后页员工（sample-81）", picked.inner_text()
            if path == "/departments":
                page.get_by_text("部门成员", exact=True).first.click()
                page.wait_for_url("**/#/users?departmentId=1")
            body = page.locator("body").inner_text()
            assert "隔离域" not in body and "切换部门" not in body and "权限上下文" not in body
            size = page.evaluate("document.documentElement.scrollWidth")
            assert size <= width + 1, (path, width, size)
        print("verified", width)
    page.set_viewport_size(dict(width=1440, height=960))
    page.goto(base + "/#/authorization?tab=roles")
    page.get_by_text("内置恢复角色", exact=True).wait_for()
    page.get_by_text("新建全局角色", exact=True).click()
    dialog = page.locator(".ant-modal:visible")
    tree = dialog.locator(".role-permissions")
    search = dialog.get_by_placeholder("搜索权限名称或编码")

    def toggle(code):
        item = tree.locator(".ant-tree-treenode").filter(has=page.get_by_text(code, exact=True))
        item.locator(".ant-tree-checkbox").click()

    def switch(name):
        button = dialog.locator(".app-item").filter(has_text=name)
        button.click()
        assert button.get_attribute("aria-pressed") == "true"

    dialog.get_by_placeholder("例如 course.manager").fill("cross-app")
    dialog.get_by_placeholder("例如 教学管理员").fill("跨应用验收")
    toggle("authorization.configure")
    toggle("authorization.view")
    assert tree.locator(".ant-tree-checkbox-checked").count() == 2
    search.fill("authorization.configure")
    assert tree.locator(".ant-tree-checkbox-checked").count() == 1
    toggle("authorization.configure")
    search.clear()
    assert tree.locator(".ant-tree-checkbox-checked").count() == 1
    switch("课程管理")
    toggle("course.edit")
    assert tree.locator(".implied").count() == 2
    dialog.get_by_text("仅看已选", exact=True).click()
    assert not tree.get_by_text("course.edit", exact=True).is_hidden()
    assert "2 个应用，共 2 项权限" in dialog.locator(".total").inner_text()
    assert dialog.locator(".app-count").all_inner_texts() == ["1", "1"]
    dialog.locator(".role-fields .ant-select").click()
    page.locator(".ant-select-item-option:visible").filter(has_text="课程教师").first.click()
    dialog.get_by_placeholder("选填").click()
    tree.locator(".inherited").wait_for()
    switch("MelonHub")
    dialog.get_by_text("仅看已选", exact=True).click()
    assert not tree.get_by_text("authorization.configure", exact=True).count()
    assert tree.get_by_text("authorization.view", exact=True).count() == 1
    dialog.get_by_text("权限预览", exact=True).click()
    preview = dialog.locator(".preview")
    assert preview.locator(".preview-group").count() == 2
    assert preview.locator(".direct").count() == 2 and preview.locator(".implied").count() == 3
    assert "角色继承 · 课程教师" in preview.inner_text()
    preview.get_by_text("调整权限", exact=True).last.click()
    tree.get_by_text("course.edit", exact=True).wait_for()
    for width, height in [(375, 700), (1440, 900)]:
        page.set_viewport_size(dict(width=width, height=height))
        page.wait_for_timeout(250)
        box = dialog.locator(".ant-modal-footer").bounding_box()
        assert box and box["y"] + box["height"] <= height, box
        assert tree.evaluate("node => getComputedStyle(node).maxHeight !== 'none'")
        assert dialog.evaluate("el => el.scrollWidth <= el.clientWidth + 1")
        if width == 375:
            dialog.locator(".mobile-app").click()
            page.locator(".ant-select-item-option:visible").filter(has_text="MelonHub").first.click()
            tree.get_by_text("authorization.view", exact=True).wait_for()
    dialog.locator(".ant-modal-footer .ant-btn-primary").click()
    row = page.locator('tr[data-row-key="42"]:visible')
    row.wait_for()
    saved = RESPONSES[ROOT + "/roles"][-1]
    assert sorted(saved["permissionIds"]) == [81, 92] and saved["parentIds"] == [3], saved
    row.locator("button").first.click()
    tree.get_by_text("authorization.view", exact=True).wait_for()
    switch("课程管理")
    toggle("course.edit")
    assert tree.locator(".inherited").count() == 1
    dialog.locator(".ant-modal-footer .ant-btn-primary").click()
    dialog.wait_for(state="hidden")
    saved = RESPONSES[ROOT + "/roles"][-1]
    assert saved["permissionIds"] == [92] and saved["parentIds"] == [3], saved
    print("verified cross-application role creation, preview, filtered edits and persistence")
    page.goto(base + "/#/authorization?tab=permissions&applicationId=9")
    page.get_by_text("平台内置权限", exact=True).wait_for()
    assert not page.get_by_text("新建权限", exact=True).count()
    page.get_by_role("tab", name="API 目录").click()
    page.get_by_text("同时满足", exact=True).wait_for()
    assert not page.get_by_text("登记 API", exact=True).count()
    page.get_by_placeholder("搜索方法、路由、权限名称或编码").fill("authorization.view")
    page.get_by_role("tabpanel", name="API 目录").get_by_text("authorization.view", exact=True).wait_for()
    assert not page.get_by_text("同时满足", exact=True).count()

    # A scoped authorization viewer never needs organization or credential endpoints.
    profile = RESPONSES["/api/auth/console/me"]
    profile.update(functions=["authorization.view"], allApplications=False, role="APP_ADMIN", applicationIds=[9])
    RESPONSES[ROOT + "/applications"] = [CONSOLE]
    del RESPONSES["/api/admin/applications"], RESPONSES["/api/admin/departments"]
    page.goto(base + "/#/authorization?tab=permissions&applicationId=9")
    page.reload()
    page.get_by_text("平台内置权限", exact=True).wait_for()
    page.get_by_text("配置授权 · 按钮", exact=True).wait_for()
    assert not page.get_by_role("tab", name="用户角色").count()
    assert not page.get_by_role("tab", name="全局角色").count()
    profile.update(functions=["governance.view"], allApplications=True, role="ADMIN", applicationIds=[])
    del RESPONSES[ROOT + "/applications"]
    page.reload()
    page.get_by_role("tab", name="全局申请与复核", selected=True).wait_for()
    assert not page.get_by_role("tab", name="应用权限树").count()
    page.wait_for_load_state("networkidle")
    assert not errors, errors
    print("verified console menu, buttons, catalog and restricted profiles")


if __name__ == "__main__":
    assert (DIST / "index.html").is_file(), "请先构建前端"
    with ThreadingHTTPServer(("127.0.0.1", 0), partial(Server, directory=str(DIST))) as server:
        threading.Thread(target=server.serve_forever, daemon=True).start()
        try:
            with sync_playwright() as runner:
                browser = runner.chromium.launch(channel=os.getenv("MELONHUB_BROWSER_CHANNEL") or None)
                try:
                    check(browser.new_page(), "http://127.0.0.1:" + str(server.server_port))
                finally:
                    browser.close()
        finally:
            server.shutdown()
