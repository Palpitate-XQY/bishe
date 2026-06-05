package xxqqyyy.community.modules.system.service.impl;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import xxqqyyy.community.common.api.PageResult;
import xxqqyyy.community.common.enums.ErrorCode;
import xxqqyyy.community.common.exception.BizException;
import xxqqyyy.community.modules.org.entity.SysOrg;
import xxqqyyy.community.modules.org.enums.OrgTypeEnum;
import xxqqyyy.community.modules.org.mapper.SysOrgMapper;
import xxqqyyy.community.modules.system.dto.RoleCreateRequest;
import xxqqyyy.community.modules.system.dto.RoleScopeConfigItem;
import xxqqyyy.community.modules.system.dto.RoleUpdateRequest;
import xxqqyyy.community.modules.system.dto.UserRoleScopeConfigItem;
import xxqqyyy.community.modules.system.entity.SysRole;
import xxqqyyy.community.modules.system.entity.SysRoleScope;
import xxqqyyy.community.modules.system.enums.DataScopeTypeEnum;
import xxqqyyy.community.modules.system.mapper.SysPermissionMapper;
import xxqqyyy.community.modules.system.mapper.SysRoleMapper;
import xxqqyyy.community.modules.system.mapper.SysRolePermissionMapper;
import xxqqyyy.community.modules.system.mapper.SysRoleScopeMapper;
import xxqqyyy.community.modules.system.model.RolePolicy;
import xxqqyyy.community.modules.system.model.DataScopeResult;
import xxqqyyy.community.modules.system.service.DataScopeService;
import xxqqyyy.community.modules.system.service.RoleService;
import xxqqyyy.community.modules.system.vo.AssignableRoleVO;
import xxqqyyy.community.modules.system.vo.RoleVO;
import xxqqyyy.community.security.SecurityContextHelper;
import xxqqyyy.community.security.model.LoginPrincipal;

/**
 * Role service implementation.
 */
@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements RoleService {

    private final SysRoleMapper sysRoleMapper;
    private final SysRolePermissionMapper sysRolePermissionMapper;
    private final SysRoleScopeMapper sysRoleScopeMapper;
    private final SysPermissionMapper sysPermissionMapper;
    private final DataScopeService dataScopeService;
    private final SysOrgMapper sysOrgMapper;

    @Override
    public PageResult<RoleVO> page(String keyword, long current, long size) {
        long total = sysRoleMapper.countPage(keyword);
        if (total == 0) {
            return PageResult.empty(current, size);
        }
        long offset = (current - 1) * size;
        List<RoleVO> records = sysRoleMapper.selectPage(keyword, offset, size).stream()
            .map(this::toRoleVO)
            .toList();
        return PageResult.<RoleVO>builder()
            .records(records)
            .total(total)
            .current(current)
            .size(size)
            .build();
    }

    @Override
    public RoleVO getById(Long roleId) {
        SysRole role = requireRole(roleId);
        return toRoleVO(role);
    }

    @Override
    public List<AssignableRoleVO> assignableRoles(Long targetOrgId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        DataScopeResult scope = dataScopeService.resolveByUserId(principal.getUserId());
        if (targetOrgId != null) {
            dataScopeService.assertOrgAccessible(principal.getUserId(), targetOrgId);
        }
        List<SysRole> roles = loadAssignableRoleTemplates(principal);
        return roles.stream()
            .map(role -> AssignableRoleVO.builder()
                .roleId(role.getId())
                .roleCode(role.getRoleCode())
                .roleName(role.getRoleName())
                .scopeOptions(buildAssignableScopeOptions(role, scope, targetOrgId))
                .build())
            .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void create(RoleCreateRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        assertSuperAdminRoleDefinitionMaintainer(principal);
        validateRoleCodeForCreate(request.getRoleCode());
        validateParentRoleGrant(principal, request.getParentRoleId());
        validatePermissionGrant(principal, request.getPermissionIds());
        validateScopeGrant(principal, request.getScopeConfigs());
        if (sysRoleMapper.countByCode(request.getRoleCode(), null) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "Role code already exists");
        }

        SysRole role = new SysRole();
        role.setRoleCode(request.getRoleCode());
        role.setRoleName(request.getRoleName());
        role.setParentRoleId(request.getParentRoleId());
        role.setAllowCreateChild(request.getAllowCreateChild());
        role.setStatus(request.getStatus());
        role.setSort(request.getSort() == null ? 0 : request.getSort());
        role.setRemark(request.getRemark());
        role.setCreateBy(principal.getUserId());
        role.setUpdateBy(principal.getUserId());
        sysRoleMapper.insert(role);
        saveRolePermissionsAndScopes(role.getId(), request.getPermissionIds(), request.getScopeConfigs());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(RoleUpdateRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        assertSuperAdminRoleDefinitionMaintainer(principal);
        SysRole role = requireRole(request.getId());
        assertRoleEditable(principal, role);
        validateSuperAdminInvariant(role, request.getStatus(), request.getAllowCreateChild(), request.getScopeConfigs());
        validatePermissionGrant(principal, request.getPermissionIds());
        validateScopeGrant(principal, request.getScopeConfigs());

        role.setRoleName(request.getRoleName());
        role.setStatus(request.getStatus());
        role.setAllowCreateChild(request.getAllowCreateChild());
        role.setSort(request.getSort() == null ? 0 : request.getSort());
        role.setRemark(request.getRemark());
        role.setUpdateBy(principal.getUserId());
        sysRoleMapper.update(role);
        saveRolePermissionsAndScopes(role.getId(), request.getPermissionIds(), request.getScopeConfigs());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long roleId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        assertSuperAdminRoleDefinitionMaintainer(principal);
        SysRole role = requireRole(roleId);
        assertRoleDeletable(principal, role);
        if (sysRoleMapper.countChildren(roleId) > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "存在子角色，不能删除");
        }
        if (sysRoleMapper.countUserBindings(roleId) > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "角色已分配给用户，不能删除");
        }
        sysRoleMapper.logicalDelete(roleId, principal.getUserId());
        sysRolePermissionMapper.deleteByRoleId(roleId);
        sysRoleScopeMapper.deleteByRoleId(roleId);
    }

    private void saveRolePermissionsAndScopes(Long roleId, Set<Long> permissionIds, Set<RoleScopeConfigItem> scopeConfigs) {
        sysRolePermissionMapper.deleteByRoleId(roleId);
        if (!CollectionUtils.isEmpty(permissionIds)) {
            sysRolePermissionMapper.batchInsert(roleId, permissionIds);
        }

        sysRoleScopeMapper.deleteByRoleId(roleId);
        if (!CollectionUtils.isEmpty(scopeConfigs)) {
            Set<SysRoleScope> scopes = scopeConfigs.stream()
                .filter(java.util.Objects::nonNull)
                .map(item -> {
                    SysRoleScope scope = new SysRoleScope();
                    scope.setRoleId(roleId);
                    scope.setScopeType(item.getScopeType());
                    scope.setScopeRefId(item.getScopeRefId());
                    return scope;
                })
                .collect(java.util.stream.Collectors.toSet());
            if (!scopes.isEmpty()) {
                sysRoleScopeMapper.batchInsert(scopes);
            }
        }
    }

    private void validatePermissionGrant(LoginPrincipal principal, Set<Long> permissionIds) {
        if (CollectionUtils.isEmpty(permissionIds)) {
            return;
        }

        Set<String> targetPermissionCodes = new HashSet<>(sysPermissionMapper.selectCodesByIds(permissionIds));
        if (targetPermissionCodes.size() != permissionIds.size()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Invalid permission IDs");
        }

        if (principal.isSuperAdmin()) {
            return;
        }

        Set<String> requesterPermissions = principal.getPermissionCodes() == null
            ? Collections.emptySet()
            : principal.getPermissionCodes();
        if (!requesterPermissions.containsAll(targetPermissionCodes)) {
            throw new BizException(ErrorCode.FORBIDDEN, "Permission grant out of range");
        }
    }

    private void assertSuperAdminRoleDefinitionMaintainer(LoginPrincipal principal) {
        if (principal == null || !principal.isSuperAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "Only super admin can maintain role definitions");
        }
    }

    private void validateScopeGrant(LoginPrincipal principal, Set<RoleScopeConfigItem> scopeConfigs) {
        if (CollectionUtils.isEmpty(scopeConfigs)) {
            return;
        }

        Set<String> scopeTypes = scopeConfigs.stream()
            .filter(java.util.Objects::nonNull)
            .map(RoleScopeConfigItem::getScopeType)
            .collect(java.util.stream.Collectors.toSet());
        Set<Long> scopeRefIds = scopeConfigs.stream()
            .filter(java.util.Objects::nonNull)
            .map(RoleScopeConfigItem::getScopeRefId)
            .collect(java.util.stream.Collectors.toSet());

        for (RoleScopeConfigItem item : scopeConfigs) {
            if (item == null) {
                continue;
            }
            String scopeType = item.getScopeType();
            if (!DataScopeTypeEnum.valid(scopeType)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "存在非法数据范围类型");
            }
            if (DataScopeTypeEnum.requiresOrgRef(scopeType) && item.getScopeRefId() == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "组织型数据范围必须指定组织");
            }
        }
        dataScopeService.assertRoleScopeGrantable(principal.getUserId(), scopeTypes, scopeRefIds);
    }

    private void validateRoleCodeForCreate(String roleCode) {
        if (RolePolicy.isBuiltinRole(roleCode)) {
            throw new BizException(ErrorCode.CONFLICT, "内置角色编码不可作为自定义角色编码");
        }
    }

    private void validateParentRoleGrant(LoginPrincipal principal, Long parentRoleId) {
        if (parentRoleId == null) {
            if (!principal.isSuperAdmin()) {
                throw new BizException(ErrorCode.FORBIDDEN, "非超级管理员只能创建子角色");
            }
            return;
        }

        SysRole parentRole = requireRole(parentRoleId);
        if (parentRole.getStatus() == null || parentRole.getStatus() != 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Parent role is disabled");
        }
        if (parentRole.getAllowCreateChild() == null || parentRole.getAllowCreateChild() == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "Parent role does not allow child creation");
        }

        if (principal.isSuperAdmin()) {
            return;
        }

        List<Long> currentRoleIds = sysRoleMapper.selectRoleIdsByUserId(principal.getUserId());
        if (CollectionUtils.isEmpty(currentRoleIds) || !currentRoleIds.contains(parentRoleId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "Child role can only be created under owned parent role");
        }
    }

    private void assertRoleEditable(LoginPrincipal principal, SysRole role) {
        if (principal.isSuperAdmin()) {
            return;
        }
        if (RolePolicy.isBuiltinRole(role.getRoleCode())) {
            throw new BizException(ErrorCode.FORBIDDEN, "内置角色只能由超级管理员维护");
        }
        validateParentRoleGrant(principal, role.getParentRoleId());
    }

    private void assertRoleDeletable(LoginPrincipal principal, SysRole role) {
        if (RolePolicy.isBuiltinRole(role.getRoleCode())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "内置角色不能删除");
        }
        if (!principal.isSuperAdmin()) {
            validateParentRoleGrant(principal, role.getParentRoleId());
        }
    }

    private void validateSuperAdminInvariant(
        SysRole role,
        Integer status,
        Integer allowCreateChild,
        Set<RoleScopeConfigItem> scopeConfigs
    ) {
        if (!RolePolicy.isSuperAdminRole(role.getRoleCode())) {
            return;
        }
        if (status == null || status != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "超级管理员角色必须保持启用");
        }
        if (allowCreateChild == null || allowCreateChild != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "超级管理员角色必须允许创建子角色");
        }
        boolean hasAllScope = !CollectionUtils.isEmpty(scopeConfigs)
            && scopeConfigs.stream()
                .filter(java.util.Objects::nonNull)
                .anyMatch(item -> "ALL".equalsIgnoreCase(item.getScopeType()));
        if (!hasAllScope) {
            throw new BizException(ErrorCode.BIZ_ERROR, "超级管理员角色必须保留全部数据范围");
        }
    }

    private SysRole requireRole(Long roleId) {
        SysRole role = sysRoleMapper.selectById(roleId);
        if (role == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "Role not found");
        }
        return role;
    }

    private List<SysRole> loadAssignableRoleTemplates(LoginPrincipal principal) {
        if (principal.isSuperAdmin()) {
            return loadAllEnabledAssignableRoles().stream()
                .filter(role -> !RolePolicy.isSuperAdminRole(role.getRoleCode()))
                .toList();
        }

        Set<String> roleCodes = principal.getRoleCodes() == null ? Set.of() : principal.getRoleCodes();
        Set<String> targetCodes = new LinkedHashSet<>();
        if (roleCodes.contains(RolePolicy.STREET_ADMIN_ROLE_CODE)) {
            targetCodes.add(RolePolicy.COMMUNITY_ADMIN_ROLE_CODE);
        } else if (roleCodes.contains(RolePolicy.PROPERTY_ADMIN_ROLE_CODE)) {
            targetCodes.add(RolePolicy.MAINTAINER_ROLE_CODE);
            targetCodes.add(RolePolicy.LEGACY_MAINTAINER_ROLE_CODE);
        }
        if (targetCodes.isEmpty()) {
            return List.of();
        }
        List<SysRole> roles = loadAllEnabledAssignableRoles().stream()
            .filter(role -> targetCodes.contains(role.getRoleCode()))
            .toList();
        if (roleCodes.contains(RolePolicy.PROPERTY_ADMIN_ROLE_CODE)
            && roles.stream().anyMatch(role -> RolePolicy.LEGACY_MAINTAINER_ROLE_CODE.equals(role.getRoleCode()))) {
            return roles.stream()
                .filter(role -> RolePolicy.LEGACY_MAINTAINER_ROLE_CODE.equals(role.getRoleCode()))
                .toList();
        }
        return roles;
    }

    private List<SysRole> loadAllEnabledAssignableRoles() {
        long total = sysRoleMapper.countPage(null);
        if (total <= 0) {
            return List.of();
        }
        return sysRoleMapper.selectPage(null, 0, Math.max(total, 100L)).stream()
            .filter(role -> role.getStatus() != null && role.getStatus() == 1)
            .toList();
    }

    private Set<UserRoleScopeConfigItem> buildAssignableScopeOptions(SysRole role, DataScopeResult scope, Long targetOrgId) {
        if (scope.isAllAccess()) {
            Set<UserRoleScopeConfigItem> scopeOptions = buildSuperAdminScopeOptions(role);
            return scopeOptions.isEmpty() ? buildRoleTemplateScopeOptions(role.getId()) : scopeOptions;
        }
        Set<Long> orgIds = new LinkedHashSet<>(scope.getSafeOrgIds());
        if (targetOrgId != null) {
            orgIds.add(targetOrgId);
        }
        if (orgIds.isEmpty()) {
            return Set.of();
        }
        List<SysOrg> orgs = sysOrgMapper.selectByIds(orgIds);
        Set<UserRoleScopeConfigItem> options = new LinkedHashSet<>();
        if (RolePolicy.COMMUNITY_ADMIN_ROLE_CODE.equals(role.getRoleCode())) {
            orgs.stream()
                .filter(org -> OrgTypeEnum.COMMUNITY.getCode().equals(org.getOrgType()))
                .forEach(org -> options.add(scopeOption(DataScopeTypeEnum.COMMUNITY.getCode(), org.getId())));
        } else if (RolePolicy.isMaintainerRole(role.getRoleCode())) {
            orgs.stream()
                .filter(org -> OrgTypeEnum.PROPERTY_COMPANY.getCode().equals(org.getOrgType()))
                .forEach(org -> options.add(scopeOption(DataScopeTypeEnum.PROPERTY_COMPANY.getCode(), org.getId())));
            orgs.stream()
                .filter(org -> OrgTypeEnum.COMPLEX.getCode().equals(org.getOrgType()))
                .forEach(org -> options.add(scopeOption(DataScopeTypeEnum.COMPLEX.getCode(), org.getId())));
        } else if (RolePolicy.RESIDENT_ROLE_CODE.equals(role.getRoleCode())) {
            options.add(scopeOption(DataScopeTypeEnum.SELF.getCode(), null));
        }
        return options;
    }

    private Set<UserRoleScopeConfigItem> buildSuperAdminScopeOptions(SysRole role) {
        String scopeType = null;
        String orgType = null;
        if (RolePolicy.STREET_ADMIN_ROLE_CODE.equals(role.getRoleCode())) {
            scopeType = DataScopeTypeEnum.STREET.getCode();
            orgType = OrgTypeEnum.STREET.getCode();
        } else if (RolePolicy.PROPERTY_ADMIN_ROLE_CODE.equals(role.getRoleCode())) {
            scopeType = DataScopeTypeEnum.PROPERTY_COMPANY.getCode();
            orgType = OrgTypeEnum.PROPERTY_COMPANY.getCode();
        } else if (RolePolicy.COMMUNITY_ADMIN_ROLE_CODE.equals(role.getRoleCode())) {
            scopeType = DataScopeTypeEnum.COMMUNITY.getCode();
            orgType = OrgTypeEnum.COMMUNITY.getCode();
        } else if (RolePolicy.isMaintainerRole(role.getRoleCode())) {
            scopeType = DataScopeTypeEnum.COMPLEX.getCode();
            orgType = OrgTypeEnum.COMPLEX.getCode();
        } else if (RolePolicy.RESIDENT_ROLE_CODE.equals(role.getRoleCode())) {
            return Set.of(scopeOption(DataScopeTypeEnum.SELF.getCode(), null));
        }
        if (scopeType == null) {
            return Set.of();
        }
        final String safeScopeType = scopeType;
        final String safeOrgType = orgType;
        Set<UserRoleScopeConfigItem> options = sysOrgMapper.selectByType(orgType).stream()
            .filter(org -> safeOrgType.equals(org.getOrgType()))
            .map(org -> scopeOption(safeScopeType, org.getId()))
            .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        if (RolePolicy.isMaintainerRole(role.getRoleCode())) {
            sysOrgMapper.selectByType(OrgTypeEnum.PROPERTY_COMPANY.getCode()).stream()
                .filter(org -> OrgTypeEnum.PROPERTY_COMPANY.getCode().equals(org.getOrgType()))
                .map(org -> scopeOption(DataScopeTypeEnum.PROPERTY_COMPANY.getCode(), org.getId()))
                .forEach(options::add);
        }
        return options;
    }

    private UserRoleScopeConfigItem scopeOption(String scopeType, Long scopeRefId) {
        UserRoleScopeConfigItem item = new UserRoleScopeConfigItem();
        item.setScopeType(scopeType);
        item.setScopeRefId(scopeRefId);
        return item;
    }

    private Set<UserRoleScopeConfigItem> buildRoleTemplateScopeOptions(Long roleId) {
        List<SysRoleScope> scopes = sysRoleScopeMapper.selectByRoleId(roleId);
        if (CollectionUtils.isEmpty(scopes)) {
            return Set.of();
        }
        return scopes.stream()
            .map(scope -> scopeOption(scope.getScopeType(), scope.getScopeRefId()))
            .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    private RoleVO toRoleVO(SysRole role) {
        List<Long> permissionIds = sysRolePermissionMapper.selectPermissionIdsByRoleId(role.getId());
        if (permissionIds == null) {
            permissionIds = List.of();
        }

        List<SysRoleScope> scopes = sysRoleScopeMapper.selectByRoleId(role.getId());
        if (scopes == null) {
            scopes = List.of();
        }

        Set<RoleScopeConfigItem> scopeItems = scopes.stream()
            .map(scope -> {
                RoleScopeConfigItem item = new RoleScopeConfigItem();
                item.setScopeType(scope.getScopeType());
                item.setScopeRefId(scope.getScopeRefId());
                return item;
            })
            .collect(java.util.stream.Collectors.toSet());

        return RoleVO.builder()
            .id(role.getId())
            .roleCode(role.getRoleCode())
            .roleName(role.getRoleName())
            .builtin(RolePolicy.isBuiltinRole(role.getRoleCode()))
            .status(role.getStatus())
            .parentRoleId(role.getParentRoleId())
            .allowCreateChild(role.getAllowCreateChild())
            .sort(role.getSort())
            .remark(role.getRemark())
            .permissionIds(new HashSet<>(permissionIds))
            .scopeConfigs(scopeItems)
            .createTime(role.getCreateTime())
            .build();
    }
}
