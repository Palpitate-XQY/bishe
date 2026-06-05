package xxqqyyy.community;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import xxqqyyy.community.modules.org.entity.SysOrg;
import xxqqyyy.community.modules.org.enums.OrgTypeEnum;
import xxqqyyy.community.modules.org.mapper.SysOrgMapper;
import xxqqyyy.community.modules.system.entity.SysRole;
import xxqqyyy.community.modules.system.mapper.SysPermissionMapper;
import xxqqyyy.community.modules.system.mapper.SysRoleMapper;
import xxqqyyy.community.modules.system.mapper.SysRolePermissionMapper;
import xxqqyyy.community.modules.system.mapper.SysRoleScopeMapper;
import xxqqyyy.community.modules.system.model.DataScopeResult;
import xxqqyyy.community.modules.system.service.DataScopeService;
import xxqqyyy.community.modules.system.service.impl.RoleServiceImpl;
import xxqqyyy.community.modules.system.vo.AssignableRoleVO;
import xxqqyyy.community.security.model.LoginPrincipal;

class RoleServiceAssignableRolesTest {

    private SysRoleMapper sysRoleMapper;
    private SysRolePermissionMapper sysRolePermissionMapper;
    private SysRoleScopeMapper sysRoleScopeMapper;
    private SysPermissionMapper sysPermissionMapper;
    private DataScopeService dataScopeService;
    private SysOrgMapper sysOrgMapper;
    private RoleServiceImpl roleService;

    @BeforeEach
    void setUp() {
        sysRoleMapper = mock(SysRoleMapper.class);
        sysRolePermissionMapper = mock(SysRolePermissionMapper.class);
        sysRoleScopeMapper = mock(SysRoleScopeMapper.class);
        sysPermissionMapper = mock(SysPermissionMapper.class);
        dataScopeService = mock(DataScopeService.class);
        sysOrgMapper = mock(SysOrgMapper.class);
        roleService = new RoleServiceImpl(
            sysRoleMapper,
            sysRolePermissionMapper,
            sysRoleScopeMapper,
            sysPermissionMapper,
            dataScopeService,
            sysOrgMapper
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void superAdminShouldSeeAllAssignableBuiltinRolesExceptSelf() {
        setSuperAdminPrincipal();
        when(dataScopeService.resolveByUserId(1L)).thenReturn(DataScopeResult.builder().allAccess(true).build());
        when(sysRoleMapper.countPage(null)).thenReturn(6L);
        when(sysRoleMapper.selectPage(null, 0, 100L)).thenReturn(List.of(
            role(1L, "SUPER_ADMIN", 1),
            role(2L, "STREET_ADMIN", 1),
            role(3L, "COMMUNITY_ADMIN", 1),
            role(4L, "PROPERTY_ADMIN", 1),
            role(5L, "MAINTAINER", 1),
            role(6L, "RESIDENT", 1)
        ));
        when(sysOrgMapper.selectByType(OrgTypeEnum.STREET.getCode())).thenReturn(List.of(org(10L, OrgTypeEnum.STREET.getCode())));
        when(sysOrgMapper.selectByType(OrgTypeEnum.COMMUNITY.getCode())).thenReturn(List.of(org(20L, OrgTypeEnum.COMMUNITY.getCode())));
        when(sysOrgMapper.selectByType(OrgTypeEnum.PROPERTY_COMPANY.getCode())).thenReturn(List.of(org(30L, OrgTypeEnum.PROPERTY_COMPANY.getCode())));
        when(sysOrgMapper.selectByType(OrgTypeEnum.COMPLEX.getCode())).thenReturn(List.of(org(40L, OrgTypeEnum.COMPLEX.getCode())));

        List<AssignableRoleVO> roles = roleService.assignableRoles(null);

        Set<String> codes = roles.stream().map(AssignableRoleVO::getRoleCode).collect(Collectors.toSet());
        assertEquals(Set.of("STREET_ADMIN", "COMMUNITY_ADMIN", "PROPERTY_ADMIN", "MAINTAINER", "RESIDENT"), codes);
        AssignableRoleVO residentRole = roles.stream()
            .filter(role -> "RESIDENT".equals(role.getRoleCode()))
            .findFirst()
            .orElseThrow();
        assertTrue(residentRole.getScopeOptions().stream()
            .anyMatch(scope -> "SELF".equals(scope.getScopeType()) && scope.getScopeRefId() == null));
    }

    @Test
    void propertyAdminShouldSeeMaintainerAliasesAsAssignableRoles() {
        setPropertyAdminPrincipal();
        when(dataScopeService.resolveByUserId(7L)).thenReturn(
            DataScopeResult.builder().allAccess(false).orgIds(Set.of(30L, 40L)).build()
        );
        doNothing().when(dataScopeService).assertOrgAccessible(7L, 40L);
        when(sysRoleMapper.countPage(null)).thenReturn(7L);
        when(sysRoleMapper.selectPage(null, 0, 100L)).thenReturn(List.of(
            role(1L, "SUPER_ADMIN", 1),
            role(2L, "STREET_ADMIN", 1),
            role(3L, "COMMUNITY_ADMIN", 1),
            role(4L, "PROPERTY_ADMIN", 1),
            role(5L, "MAINTAINER", 1),
            role(6L, "REFIXX_MAN", 1),
            role(7L, "RESIDENT", 1)
        ));
        when(sysOrgMapper.selectByIds(Set.of(30L, 40L))).thenReturn(List.of(
            org(30L, OrgTypeEnum.PROPERTY_COMPANY.getCode()),
            org(40L, OrgTypeEnum.COMPLEX.getCode())
        ));

        List<AssignableRoleVO> roles = roleService.assignableRoles(40L);

        Set<String> codes = roles.stream().map(AssignableRoleVO::getRoleCode).collect(Collectors.toSet());
        assertEquals(Set.of("REFIXX_MAN"), codes);
        roles.forEach(role -> assertTrue(role.getScopeOptions().stream()
            .anyMatch(scope -> "COMPLEX".equals(scope.getScopeType()) && Long.valueOf(40L).equals(scope.getScopeRefId()))));
    }

    private void setSuperAdminPrincipal() {
        LoginPrincipal principal = LoginPrincipal.builder()
            .userId(1L)
            .username("admin")
            .roleCodes(Set.of("SUPER_ADMIN"))
            .permissionCodes(Set.of("sys:user:assign-role"))
            .superAdmin(true)
            .build();
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(principal, null, List.of())
        );
    }

    private void setPropertyAdminPrincipal() {
        LoginPrincipal principal = LoginPrincipal.builder()
            .userId(7L)
            .username("property")
            .roleCodes(Set.of("PROPERTY_ADMIN"))
            .permissionCodes(Set.of("sys:user:assign-role"))
            .superAdmin(false)
            .build();
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(principal, null, List.of())
        );
    }

    private SysRole role(Long id, String roleCode, Integer status) {
        SysRole role = new SysRole();
        role.setId(id);
        role.setRoleCode(roleCode);
        role.setRoleName(roleCode);
        role.setStatus(status);
        return role;
    }

    private SysOrg org(Long id, String orgType) {
        SysOrg org = new SysOrg();
        org.setId(id);
        org.setOrgType(orgType);
        return org;
    }
}
