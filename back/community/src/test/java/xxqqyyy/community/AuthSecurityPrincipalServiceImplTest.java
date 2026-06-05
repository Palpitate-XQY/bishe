package xxqqyyy.community;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import xxqqyyy.community.modules.auth.service.impl.AuthSecurityPrincipalServiceImpl;
import xxqqyyy.community.modules.system.entity.SysUser;
import xxqqyyy.community.modules.system.mapper.SysPermissionMapper;
import xxqqyyy.community.modules.system.mapper.SysRoleMapper;
import xxqqyyy.community.modules.system.mapper.SysUserMapper;
import xxqqyyy.community.security.model.LoginPrincipal;

class AuthSecurityPrincipalServiceImplTest {

    private SysUserMapper sysUserMapper;
    private SysRoleMapper sysRoleMapper;
    private SysPermissionMapper sysPermissionMapper;
    private AuthSecurityPrincipalServiceImpl principalService;

    @BeforeEach
    void setUp() {
        sysUserMapper = mock(SysUserMapper.class);
        sysRoleMapper = mock(SysRoleMapper.class);
        sysPermissionMapper = mock(SysPermissionMapper.class);
        principalService = new AuthSecurityPrincipalServiceImpl(sysUserMapper, sysRoleMapper, sysPermissionMapper);
    }

    @Test
    void propertyAdminShouldGetRepairmanUserManagementPolicyPermissions() {
        SysUser user = new SysUser();
        user.setId(7L);
        user.setUsername("property");
        user.setNickname("Property");
        user.setOrgId(4L);
        user.setStatus(1);
        when(sysUserMapper.selectById(7L)).thenReturn(user);
        when(sysRoleMapper.selectRoleCodesByUserId(7L)).thenReturn(List.of("PROPERTY_ADMIN"));
        when(sysPermissionMapper.selectPermissionCodesByUserId(7L)).thenReturn(List.of("sys:user:list", "sys:user:view"));

        LoginPrincipal principal = principalService.loadByUserId(7L);

        assertTrue(principal.getPermissionCodes().contains("sys:user:create"));
        assertTrue(principal.getPermissionCodes().contains("sys:user:assign-role"));
        assertTrue(principal.toAuthorities().stream()
            .anyMatch(authority -> "sys:user:assign-role".equals(authority.getAuthority())));
    }
}
