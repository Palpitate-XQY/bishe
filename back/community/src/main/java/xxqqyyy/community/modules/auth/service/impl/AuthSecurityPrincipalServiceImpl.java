package xxqqyyy.community.modules.auth.service.impl;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import xxqqyyy.community.modules.system.entity.SysUser;
import xxqqyyy.community.modules.system.enums.UserStatusEnum;
import xxqqyyy.community.modules.system.mapper.SysPermissionMapper;
import xxqqyyy.community.modules.system.mapper.SysRoleMapper;
import xxqqyyy.community.modules.system.model.RolePolicy;
import xxqqyyy.community.modules.system.mapper.SysUserMapper;
import xxqqyyy.community.security.model.LoginPrincipal;
import xxqqyyy.community.security.service.SecurityPrincipalService;

/**
 * 登录主体加载实现。
 *
 * @author xqy
 * @since 1.0.0
 */
@Service
@RequiredArgsConstructor
public class AuthSecurityPrincipalServiceImpl implements SecurityPrincipalService {

    private static final Set<String> PROPERTY_USER_MANAGEMENT_PERMISSIONS = Set.of(
        "sys:user:create",
        "sys:user:assign-role"
    );

    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final SysPermissionMapper sysPermissionMapper;

    @Override
    public LoginPrincipal loadByUserId(Long userId) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null || user.getStatus() == null || user.getStatus() != UserStatusEnum.ENABLED.getCode()) {
            return null;
        }
        List<String> roleCodes = sysRoleMapper.selectRoleCodesByUserId(userId);
        List<String> permissionCodes = sysPermissionMapper.selectPermissionCodesByUserId(userId);
        Set<String> roleCodeSet = new HashSet<>(roleCodes);
        Set<String> permissionCodeSet = new HashSet<>(permissionCodes);
        enrichRolePolicyPermissions(roleCodeSet, permissionCodeSet);
        boolean superAdmin = roleCodeSet.stream().anyMatch(RolePolicy::isSuperAdminRole);
        return LoginPrincipal.builder()
            .userId(user.getId())
            .username(user.getUsername())
            .nickname(user.getNickname())
            .orgId(user.getOrgId())
            .roleCodes(roleCodeSet)
            .permissionCodes(permissionCodeSet)
            .superAdmin(superAdmin)
            .build();
    }

    private void enrichRolePolicyPermissions(Set<String> roleCodes, Set<String> permissionCodes) {
        if (roleCodes.stream().anyMatch(RolePolicy.PROPERTY_ADMIN_ROLE_CODE::equalsIgnoreCase)) {
            permissionCodes.addAll(PROPERTY_USER_MANAGEMENT_PERMISSIONS);
        }
    }
}
