param(
    [string]$BaseUrl = 'http://127.0.0.1:8080',
    [Parameter(Mandatory = $true)][string]$UsersFile,
    [string]$DepartmentName = '课程项目管理',
    [string]$DepartmentCode = 'course',
    [string]$ApplicationName = '课程项目管理系统',
    [string]$ApplicationCode = 'course-project-management'
)

$ErrorActionPreference = 'Stop'

function Read-RootConfiguration {
    $path = Join-Path $PSScriptRoot '..\.env'
    if (-not (Test-Path -LiteralPath $path)) { throw '根目录 .env 不存在。' }
    $values = @{}
    foreach ($line in Get-Content -LiteralPath $path -Encoding UTF8) {
        if ($line -match '^\s*#' -or $line -notmatch '=') { continue }
        $pair = $line -split '=', 2
        $values[$pair[0]] = $pair[1]
    }
    return $values
}

function Invoke-MelonApi {
    param(
        [string]$Method,
        [string]$Path,
        [string]$Token,
        [object]$Body,
        [hashtable]$Query
    )
    $uri = $BaseUrl.TrimEnd('/') + $Path
    if ($Query) {
        $items = foreach ($entry in $Query.GetEnumerator()) {
            if ($null -ne $entry.Value -and "$($entry.Value)" -ne '') {
                [Uri]::EscapeDataString([string]$entry.Key) + '=' + [Uri]::EscapeDataString([string]$entry.Value)
            }
        }
        if ($items.Count -gt 0) { $uri += '?' + ($items -join '&') }
    }
    $headers = @{ 'Accept' = 'application/json' }
    if ($Token) { $headers.Authorization = 'Bearer ' + $Token }
    $params = @{ Method = $Method; Uri = $uri; Headers = $headers; ErrorAction = 'Stop' }
    if ($null -ne $Body) {
        $params.ContentType = 'application/json'
        $params.Body = [Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Depth 20 -Compress))
    }
    $result = Invoke-RestMethod @params
    return $result
}

function Get-OrCreateDepartment {
    param([string]$Token)
    $rows = @(Invoke-MelonApi -Method GET -Path '/api/admin/departments' -Token $Token)
    $existing = $rows | Where-Object { $_.code -eq $DepartmentCode } | Select-Object -First 1
    if ($existing) { return [long]$existing.id }
    $created = Invoke-MelonApi -Method POST -Path '/api/admin/departments' -Token $Token -Body @{ name = $DepartmentName; code = $DepartmentCode }
    return [long]$created.id
}

function Get-OrCreateApplication {
    param([string]$Token)
    $rows = @(Invoke-MelonApi -Method GET -Path '/api/admin/applications' -Token $Token)
    $existing = $rows | Where-Object { $_.code -eq $ApplicationCode } | Select-Object -First 1
    if ($existing) { return [long]$existing.id }
    $created = Invoke-MelonApi -Method POST -Path '/api/admin/applications' -Token $Token -Body @{
        name = $ApplicationName
        code = $ApplicationCode
        description = '课程项目管理系统统一身份与权限'
        owner = 'course-project'
    }
    return [long]$created.id
}


function Get-CoursePermission {
    param([string]$Code, [string]$Label, [string]$Kind, [Nullable[long]]$ParentId)
    if ($permissionByCode.ContainsKey($Code)) {
        $current = $permissionByCode[$Code]
        if ($current.kind -ne $Kind -or -not $current.enabled) { throw "请先核对已有应用权限 $Code 的类型与状态" }
        return [long]$current.id
    }
    $item = Invoke-MelonApi -Method POST -Token $token -Path "$applicationPath/permissions" -Body @{
        code = $Code; name = $Label; kind = $Kind; enabled = $true; sortOrder = 0; parentId = $ParentId
    }
    $permissionByCode[$Code] = $item
    return [long]$item.id
}

function Initialize-CourseCatalog {
    $loginId = Get-CoursePermission 'course.login' '登录课程系统' 'LOGIN' $null
    $apiRoot = Get-CoursePermission 'course.api' '课程接口' 'PAGE' $loginId
    $menuRoot = Get-CoursePermission 'course.menus' '课程导航' 'PAGE' $loginId
    $definitions = @(
        @('课程查看', 'CV', 'course', 'view'), @('课程审核', 'CR', 'course', 'review'), @('课程恢复申请', 'CRS', 'course', 'reset'),
        @('课程编辑', 'CE', 'course', 'edit'), @('课程删除', 'CD', 'course', 'delete'), @('课程拷贝', 'CC', 'course', 'copy'),
        @('课程团队管理', 'CTM', 'course', 'team'), @('学期创建', 'TC', 'term', 'create'), @('学期编辑', 'TE', 'term', 'edit'),
        @('学期删除', 'TD', 'term', 'delete'), @('当前学期管理', 'TCM', 'term', 'current'), @('教师查看', 'TV', 'teacher', 'view'),
        @('教师创建', 'TEC', 'teacher', 'create'), @('教师编辑', 'TEE', 'teacher', 'edit'), @('教师删除', 'TED', 'teacher', 'delete'),
        @('审计查看', 'AV', 'audit', 'view'), @('用户查询', 'UL', 'user', 'lookup'), @('组织查看', 'ORG_VIEW', 'organization', 'view'),
        @('课程菜单', 'MCO', 'menu', 'course'), @('学期菜单', 'MTR', 'menu', 'term'), @('教师菜单', 'MTE', 'menu', 'teacher'),
        @('审计菜单', 'MLG', 'menu', 'audit'), @('课程审核按钮', 'MCOR', 'button', 'course-review'),
        @('课程编辑按钮', 'MCOE', 'button', 'course-edit'), @('课程删除按钮', 'MCOD', 'button', 'course-delete'),
        @('课程团队按钮', 'MCOT', 'button', 'course-team'), @('学期创建按钮', 'MTRC', 'button', 'term-create'),
        @('学期编辑按钮', 'MTRE', 'button', 'term-edit'), @('学期删除按钮', 'MTRD', 'button', 'term-delete'),
        @('当前学期按钮', 'MTRM', 'button', 'term-current'), @('教师创建按钮', 'MTEC', 'button', 'teacher-create'),
        @('教师编辑按钮', 'MTEE', 'button', 'teacher-edit'), @('教师删除按钮', 'MTED', 'button', 'teacher-delete'),
        @('用户查询按钮', 'MTEL', 'button', 'user-lookup')
    )

    foreach ($definition in $definitions) {
        $kind = if ($definition[2] -eq 'menu') { 'MENU' } else { 'BUTTON' }
        $parent = if ($definition[2] -in @('menu','button')) { $menuRoot } else { $apiRoot }
        Get-CoursePermission $definition[1] $definition[0] $kind $parent | Out-Null
    }
    $operations = @(
        'listAuditLogs GET /audit-logs AV', 'listAdminCourses GET /admin/courses CV',
        'refreshCourseSummary PUT /courses/{courseId}/summary CE', 'updateCourse PATCH /courses/{courseId} CE',
        'resetCourseToApplication POST /courses/{courseId}/reset-to-application CRS', 'reviewCourse POST /courses/{courseId}/review CR',
        'deleteCourse DELETE /courses/{courseId} CD', 'setCourseLeaders PUT /courses/{courseId}/leaders CTM',
        'listTeachers GET /teachers TV', 'createTeacher POST /teachers TEC', 'updateTeacher PATCH /teachers/{teacherId} TEE',
        'deleteTeacher DELETE /teachers/{teacherId} TED', 'setClassTeachers PUT /classes/{classId}/teachers CTM',
        'replaceCurrentTerm PUT /current-term TCM', 'clearCurrentTerm DELETE /current-term TCM', 'createTerm POST /terms TC',
        'updateTerm PATCH /terms/{termId} TE', 'deleteTerm DELETE /terms/{termId} TD', 'lookupIdentityUser GET /auth/users/{userId} UL'
    )
    $existing = @(Invoke-MelonApi -Method GET -Token $token -Path "$applicationPath/api-catalog")
    foreach ($item in $operations) {
        $code, $method, $route, $authority = $item.Split(' ')
        if ($existing | Where-Object { $_.code -ceq $code }) { continue }
        $created = Invoke-MelonApi -Method POST -Token $token -Path "$applicationPath/api-catalog" -Body @{
            code = $code; name = $code; method = $method; route = $route; authorityCode = $authority; enabled = $true
        }
        Invoke-MelonApi -Method PUT -Token $token -Path "$applicationPath/api-catalog/$($created.id)/permissions" -Body @{
            permissionIds = @([long]$permissionByCode[$authority].id)
        } | Out-Null
    }
}

$rows = @(Import-Csv -LiteralPath $UsersFile -Encoding UTF8)
if (-not $rows.Count) { throw '用户 CSV 为空' }
$names = @{ teacher = '教师'; student = '学生'; admin = '课程管理员' }
foreach ($row in $rows) {
    if ($row.role -cnotin @('teacher','student','admin') -or -not $row.username -or -not $row.password -or -not $row.name) {
        throw '请核对 CSV 的姓名、账号、登录凭据及角色编码'
    }
}
if (@($rows | Group-Object username | Where-Object Count -gt 1).Count) { throw 'CSV 用户名重复' }
$configuration = Read-RootConfiguration
$session = Invoke-MelonApi -Method POST -Path '/api/auth/console/login' -Body @{
    username = $configuration.ADMIN_USERNAME; password = $configuration.ADMIN_PASSWORD
}
$token = [string]$session.accessToken
try {
    $root = '/api/admin/authorization'
    $applicationId = Get-OrCreateApplication -Token $token
    $applicationPath = "$root/applications/$applicationId"
    $permissionByCode = @{}
    foreach ($item in (Invoke-MelonApi -Method GET -Token $token -Path "$applicationPath/permissions")) {
        $permissionByCode[$item.code] = $item
    }
    Initialize-CourseCatalog
    $permissionIds = @($permissionByCode.Values | ForEach-Object { [long]$_.id })
    $roles = @(Invoke-MelonApi -Method GET -Token $token -Path "$root/roles")
    foreach ($code in ($rows.role | Sort-Object -Unique)) {
        $role = $roles | Where-Object { $_.code -ceq $code } | Select-Object -First 1
        if ($role) {
            if (-not $role.enabled -or $role.parentIds.Count -or -not $role.permissionIds.Count -or
                @($role.permissionIds | Where-Object { $_ -notin $permissionIds }).Count) {
                throw "已有全局角色 $code 涉及继承、停用或非课程权限，请先人工审核"
            }
            continue
        }
        $ids = @([long]$permissionByCode['course.login'].id)
        if ($code -eq 'admin') { $ids = $permissionIds }
        Invoke-MelonApi -Method POST -Token $token -Path "$root/roles" -Body @{
            code = $code; name = $names[$code]; enabled = $true; parentIds = @(); permissionIds = $ids
        } | Out-Null
    }
    $departmentId = Get-OrCreateDepartment -Token $token
    for ($offset = 0; $offset -lt $rows.Count; $offset += 500) {
        $batch = $rows[$offset..([Math]::Min($offset + 499, $rows.Count - 1))]
        $payload = @{ users = @($batch | ForEach-Object {
            @{ name = $_.name; username = $_.username; password = $_.password; email = $_.email; departmentIds = @($departmentId) }
        }) }
        $result = Invoke-MelonApi -Method POST -Path '/api/admin/identity/users/import' -Token $token -Body $payload
        if ($result.failed.Count) { throw "用户导入存在失败项，起始行 $($offset + 2)，该批未授予角色" }
        $assignments = @($batch | ForEach-Object { @{ externalId = $_.username; roleCode = $_.role } })
        Invoke-MelonApi -Method POST -Token $token -Path "$root/role-grants/import" -Body @{ grants = $assignments } | Out-Null
    }
    Write-Output ("课程联调完成。用户 {0}，部门 ID {1}，应用 ID {2}" -f $rows.Count, $departmentId, $applicationId)
} finally {
    Invoke-MelonApi -Method POST -Path '/api/auth/console/logout' -Token $token | Out-Null
}
