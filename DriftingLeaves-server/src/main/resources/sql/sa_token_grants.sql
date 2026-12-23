-- 只读取启用账号。保留无角色的账号和无权限的角色，分别用于登录、角色和权限校验。
SELECT r.role_code, r.data_scope, p.permission_code
FROM sys_user u
LEFT JOIN sys_user_role ur ON ur.user_id = u.user_id
LEFT JOIN sys_role r ON r.role_id = ur.role_id AND r.status = 1
LEFT JOIN sys_role_permission rp ON rp.role_id = r.role_id
LEFT JOIN sys_permission p ON p.permission_id = rp.permission_id AND p.status = 1
WHERE u.user_id = ? AND u.status = 1
