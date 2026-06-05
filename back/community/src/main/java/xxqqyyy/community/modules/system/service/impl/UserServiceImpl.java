package xxqqyyy.community.modules.system.service.impl;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import xxqqyyy.community.common.api.PageResult;
import xxqqyyy.community.common.enums.ErrorCode;
import xxqqyyy.community.common.exception.BizException;
import xxqqyyy.community.modules.org.entity.SysOrg;
import xxqqyyy.community.modules.org.enums.OrgTypeEnum;
import xxqqyyy.community.modules.org.mapper.SysOrgMapper;
import xxqqyyy.community.modules.system.dto.UserCreateRequest;
import xxqqyyy.community.modules.system.dto.UserPageQuery;
import xxqqyyy.community.modules.system.dto.UserRoleAssignmentRequest;
import xxqqyyy.community.modules.system.dto.UserRoleAssignRequest;
import xxqqyyy.community.modules.system.dto.UserRoleScopeConfigItem;
import xxqqyyy.community.modules.system.dto.UserUpdateRequest;
import xxqqyyy.community.modules.system.entity.SysRole;
import xxqqyyy.community.modules.system.entity.SysRoleScope;
import xxqqyyy.community.modules.system.entity.SysUser;
import xxqqyyy.community.modules.system.entity.SysUserRoleScope;
import xxqqyyy.community.modules.system.enums.DataScopeTypeEnum;
import xxqqyyy.community.modules.system.mapper.SysPermissionMapper;
import xxqqyyy.community.modules.system.mapper.SysRoleMapper;
import xxqqyyy.community.modules.system.mapper.SysRolePermissionMapper;
import xxqqyyy.community.modules.system.mapper.SysRoleScopeMapper;
import xxqqyyy.community.modules.system.mapper.SysUserMapper;
import xxqqyyy.community.modules.system.mapper.SysUserRoleMapper;
import xxqqyyy.community.modules.system.mapper.SysUserRoleScopeMapper;
import xxqqyyy.community.modules.system.model.DataScopeResult;
import xxqqyyy.community.modules.system.model.RolePolicy;
import xxqqyyy.community.modules.system.service.DataScopeService;
import xxqqyyy.community.modules.system.service.UserService;
import xxqqyyy.community.modules.system.vo.UserRoleAssignmentVO;
import xxqqyyy.community.modules.system.vo.UserVO;
import xxqqyyy.community.security.SecurityContextHelper;
import xxqqyyy.community.security.model.LoginPrincipal;

/**
 * User management service implementation.
 */
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final SysUserMapper sysUserMapper;
    private final SysUserRoleMapper sysUserRoleMapper;
    private final SysRoleMapper sysRoleMapper;
    private final SysRolePermissionMapper sysRolePermissionMapper;
    private final SysRoleScopeMapper sysRoleScopeMapper;
    private final SysUserRoleScopeMapper sysUserRoleScopeMapper;
    private final SysPermissionMapper sysPermissionMapper;
    private final SysOrgMapper sysOrgMapper;
    private final DataScopeService dataScopeService;
    private final PasswordEncoder passwordEncoder;

    @Override
    public PageResult<UserVO> page(UserPageQuery query) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        DataScopeResult scope = dataScopeService.resolveByUserId(principal.getUserId());
        long total = sysUserMapper.countPage(query, scope.isAllAccess(), scope.getSafeOrgIds());
        if (total == 0) {
            return PageResult.empty(query.getCurrent(), query.getSize());
        }
        long offset = (query.getCurrent() - 1) * query.getSize();
        List<SysUser> users = sysUserMapper.selectPage(query, scope.isAllAccess(), scope.getSafeOrgIds(), offset, query.getSize());
        Set<Long> orgIds = users.stream().map(SysUser::getOrgId).collect(Collectors.toSet());
        Map<Long, String> orgNameMap = buildOrgNameMap(orgIds);
        Map<Long, Set<UserRoleAssignmentVO>> assignmentMap = buildUserRoleAssignmentMap(
            users.stream().map(SysUser::getId).collect(Collectors.toSet())
        );
        List<UserVO> records = users.stream().map(user -> UserVO.builder()
            .id(user.getId())
            .username(user.getUsername())
            .nickname(user.getNickname())
            .phone(user.getPhone())
            .email(user.getEmail())
            .status(user.getStatus())
            .orgId(user.getOrgId())
            .orgName(orgNameMap.get(user.getOrgId()))
            .roleIds(Set.copyOf(sysUserRoleMapper.selectRoleIdsByUserId(user.getId())))
            .roleCodes(Set.copyOf(sysRoleMapper.selectRoleCodesByUserId(user.getId())))
            .roleAssignments(assignmentMap.getOrDefault(user.getId(), Set.of()))
            .createTime(user.getCreateTime())
            .build()).toList();
        return PageResult.<UserVO>builder()
            .records(records)
            .total(total)
            .current(query.getCurrent())
            .size(query.getSize())
            .build();
    }

    @Override
    public UserVO getById(Long userId) {
        SysUser user = requireUser(userId);
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        dataScopeService.assertOrgAccessible(principal.getUserId(), user.getOrgId());
        SysOrg org = sysOrgMapper.selectById(user.getOrgId());
        return UserVO.builder()
            .id(user.getId())
            .username(user.getUsername())
            .nickname(user.getNickname())
            .phone(user.getPhone())
            .email(user.getEmail())
            .status(user.getStatus())
            .orgId(user.getOrgId())
            .orgName(org == null ? null : org.getOrgName())
            .roleIds(Set.copyOf(sysUserRoleMapper.selectRoleIdsByUserId(userId)))
            .roleCodes(Set.copyOf(sysRoleMapper.selectRoleCodesByUserId(userId)))
            .roleAssignments(buildUserRoleAssignmentMap(Set.of(userId)).getOrDefault(userId, Set.of()))
            .createTime(user.getCreateTime())
            .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void create(UserCreateRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        dataScopeService.assertOrgAccessible(principal.getUserId(), request.getOrgId());
        Set<UserRoleAssignmentRequest> assignments = normalizeAssignments(request.getRoleAssignments(), request.getRoleIds());
        validateGrantableRoles(principal, request.getOrgId(), assignments);
        if (sysUserMapper.countByUsername(request.getUsername(), null) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "Username already exists");
        }

        SysUser user = new SysUser();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setNickname(request.getNickname());
        user.setPhone(request.getPhone());
        user.setEmail(request.getEmail());
        user.setOrgId(request.getOrgId());
        user.setStatus(request.getStatus());
        user.setMustChangePassword(1);
        user.setCreateBy(principal.getUserId());
        user.setUpdateBy(principal.getUserId());
        sysUserMapper.insert(user);
        assignRolesInternal(user.getId(), assignments);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(UserUpdateRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        SysUser user = requireUser(request.getId());
        dataScopeService.assertOrgAccessible(principal.getUserId(), user.getOrgId());
        dataScopeService.assertOrgAccessible(principal.getUserId(), request.getOrgId());
        Set<UserRoleAssignmentRequest> assignments = normalizeAssignments(request.getRoleAssignments(), request.getRoleIds());
        validateGrantableRoles(principal, request.getOrgId(), assignments);

        user.setNickname(request.getNickname());
        user.setPhone(request.getPhone());
        user.setEmail(request.getEmail());
        user.setStatus(request.getStatus());
        user.setOrgId(request.getOrgId());
        user.setUpdateBy(principal.getUserId());
        sysUserMapper.update(user);
        assignRolesInternal(user.getId(), assignments);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long userId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        if (!principal.isSuperAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "Only super admin can delete users");
        }
        SysUser user = requireUser(userId);
        dataScopeService.assertOrgAccessible(principal.getUserId(), user.getOrgId());
        sysUserMapper.logicalDelete(userId, principal.getUserId());
        sysUserRoleMapper.deleteByUserId(userId);
        sysUserRoleScopeMapper.deleteByUserId(userId);
    }

    @Override
    public void updateStatus(Long userId, Integer status) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        SysUser user = requireUser(userId);
        dataScopeService.assertOrgAccessible(principal.getUserId(), user.getOrgId());
        sysUserMapper.updateStatus(userId, status, principal.getUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignRoles(UserRoleAssignRequest request) {
        SysUser user = requireUser(request.getUserId());
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        dataScopeService.assertOrgAccessible(principal.getUserId(), user.getOrgId());
        Set<UserRoleAssignmentRequest> assignments = normalizeAssignments(request.getRoleAssignments(), request.getRoleIds());
        validateGrantableRoles(principal, user.getOrgId(), assignments);
        assignRolesInternal(request.getUserId(), assignments);
    }

    private void validateGrantableRoles(LoginPrincipal principal, Long targetOrgId, Set<UserRoleAssignmentRequest> assignments) {
        if (CollectionUtils.isEmpty(assignments)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "At least one role must be assigned");
        }
        Set<Long> roleIds = assignments.stream().map(UserRoleAssignmentRequest::getRoleId).collect(Collectors.toSet());
        List<SysRole> targetRoles = sysRoleMapper.selectByIds(roleIds);
        if (targetRoles.size() != roleIds.size()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Invalid role id");
        }
        Map<Long, SysRole> roleMap = targetRoles.stream().collect(Collectors.toMap(SysRole::getId, item -> item));
        boolean hasDisabledRole = targetRoles.stream().anyMatch(role -> role.getStatus() == null || role.getStatus() != 1);
        if (hasDisabledRole) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Disabled role cannot be assigned");
        }

        for (UserRoleAssignmentRequest assignment : assignments) {
            SysRole role = roleMap.get(assignment.getRoleId());
            if (!principal.isSuperAdmin() && !isRoleGrantableByPrincipal(principal, role)) {
                throw new BizException(ErrorCode.FORBIDDEN, "Current user cannot assign role " + role.getRoleCode());
            }
            validateAssignmentScope(assignment, role, principal, targetOrgId);
        }
    }

    private Set<UserRoleAssignmentRequest> normalizeAssignments(
        Set<UserRoleAssignmentRequest> roleAssignments,
        Set<Long> roleIds
    ) {
        if (!CollectionUtils.isEmpty(roleAssignments)) {
            return roleAssignments.stream()
                .filter(item -> item != null && item.getRoleId() != null)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        }
        if (CollectionUtils.isEmpty(roleIds)) {
            return Set.of();
        }
        return roleIds.stream()
            .filter(java.util.Objects::nonNull)
            .map(roleId -> {
                UserRoleAssignmentRequest item = new UserRoleAssignmentRequest();
                item.setRoleId(roleId);
                item.setScopeConfigs(toUserScopeItems(sysRoleScopeMapper.selectByRoleId(roleId)));
                return item;
            })
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private void validateAssignmentScope(
        UserRoleAssignmentRequest assignment,
        SysRole role,
        LoginPrincipal principal,
        Long targetOrgId
    ) {
        Set<UserRoleScopeConfigItem> scopes = assignment.getScopeConfigs();
        if (CollectionUtils.isEmpty(scopes)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Role data scope cannot be empty");
        }

        Set<String> scopeTypes = scopes.stream().map(UserRoleScopeConfigItem::getScopeType).collect(Collectors.toSet());
        Set<Long> scopeRefIds = scopes.stream().map(UserRoleScopeConfigItem::getScopeRefId).collect(Collectors.toSet());
        dataScopeService.assertRoleScopeGrantable(principal.getUserId(), scopeTypes, scopeRefIds);

        for (UserRoleScopeConfigItem scope : scopes) {
            if (!DataScopeTypeEnum.valid(scope.getScopeType())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "Invalid data scope type");
            }
            if (DataScopeTypeEnum.requiresOrgRef(scope.getScopeType()) && scope.getScopeRefId() == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "Data scope organization is required");
            }
            validateRoleScopeType(role.getRoleCode(), scope.getScopeType());
            validateScopeReferenceType(scope);
        }

        if (!principal.isSuperAdmin() && targetOrgId != null) {
            dataScopeService.assertOrgAccessible(principal.getUserId(), targetOrgId);
        }
    }

    private void validateRoleScopeType(String roleCode, String scopeType) {
        if (RolePolicy.STREET_ADMIN_ROLE_CODE.equals(roleCode)
            && !DataScopeTypeEnum.STREET.getCode().equalsIgnoreCase(scopeType)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Street admin must use STREET scope");
        }
        if (RolePolicy.COMMUNITY_ADMIN_ROLE_CODE.equals(roleCode)
            && !DataScopeTypeEnum.COMMUNITY.getCode().equalsIgnoreCase(scopeType)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Community admin must use COMMUNITY scope");
        }
        if (RolePolicy.PROPERTY_ADMIN_ROLE_CODE.equals(roleCode)
            && !DataScopeTypeEnum.PROPERTY_COMPANY.getCode().equalsIgnoreCase(scopeType)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Property admin must use PROPERTY_COMPANY scope");
        }
        if (RolePolicy.isMaintainerRole(roleCode)
            && !DataScopeTypeEnum.COMPLEX.getCode().equalsIgnoreCase(scopeType)
            && !DataScopeTypeEnum.PROPERTY_COMPANY.getCode().equalsIgnoreCase(scopeType)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Maintainer must use COMPLEX or PROPERTY_COMPANY scope");
        }
    }

    private void validateScopeReferenceType(UserRoleScopeConfigItem scope) {
        if (scope.getScopeRefId() == null || !DataScopeTypeEnum.requiresOrgRef(scope.getScopeType())) {
            return;
        }
        SysOrg org = sysOrgMapper.selectById(scope.getScopeRefId());
        if (org == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Data scope organization does not exist");
        }
        String expectedOrgType = expectedOrgType(scope.getScopeType());
        if (expectedOrgType != null && !expectedOrgType.equalsIgnoreCase(org.getOrgType())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Data scope type does not match organization type");
        }
    }

    private String expectedOrgType(String scopeType) {
        if (DataScopeTypeEnum.STREET.getCode().equalsIgnoreCase(scopeType)) {
            return OrgTypeEnum.STREET.getCode();
        }
        if (DataScopeTypeEnum.COMMUNITY.getCode().equalsIgnoreCase(scopeType)) {
            return OrgTypeEnum.COMMUNITY.getCode();
        }
        if (DataScopeTypeEnum.COMPLEX.getCode().equalsIgnoreCase(scopeType)) {
            return OrgTypeEnum.COMPLEX.getCode();
        }
        if (DataScopeTypeEnum.PROPERTY_COMPANY.getCode().equalsIgnoreCase(scopeType)) {
            return OrgTypeEnum.PROPERTY_COMPANY.getCode();
        }
        return null;
    }

    private boolean isRoleGrantableByPrincipal(LoginPrincipal principal, SysRole role) {
        Set<String> roleCodes = principal.getRoleCodes() == null ? Set.of() : principal.getRoleCodes();
        if (roleCodes.contains(RolePolicy.STREET_ADMIN_ROLE_CODE)) {
            return RolePolicy.COMMUNITY_ADMIN_ROLE_CODE.equals(role.getRoleCode());
        }
        if (roleCodes.contains(RolePolicy.PROPERTY_ADMIN_ROLE_CODE)) {
            return RolePolicy.isMaintainerRole(role.getRoleCode());
        }
        return false;
    }

    private void assignRolesInternal(Long userId, Set<UserRoleAssignmentRequest> assignments) {
        sysUserRoleMapper.deleteByUserId(userId);
        sysUserRoleScopeMapper.deleteByUserId(userId);
        if (CollectionUtils.isEmpty(assignments)) {
            return;
        }

        Set<Long> roleIds = assignments.stream().map(UserRoleAssignmentRequest::getRoleId).collect(Collectors.toSet());
        sysUserRoleMapper.batchInsert(userId, roleIds);
        List<SysUserRoleScope> scopes = assignments.stream()
            .flatMap(assignment -> assignment.getScopeConfigs().stream().map(scopeItem -> {
                SysUserRoleScope scope = new SysUserRoleScope();
                scope.setUserId(userId);
                scope.setRoleId(assignment.getRoleId());
                scope.setScopeType(scopeItem.getScopeType());
                scope.setScopeRefId(scopeItem.getScopeRefId());
                return scope;
            }))
            .toList();
        if (!scopes.isEmpty()) {
            sysUserRoleScopeMapper.batchInsert(scopes);
        }
    }

    private Set<UserRoleScopeConfigItem> toUserScopeItems(List<SysRoleScope> roleScopes) {
        if (CollectionUtils.isEmpty(roleScopes)) {
            return Set.of();
        }
        return roleScopes.stream().map(scope -> {
            UserRoleScopeConfigItem item = new UserRoleScopeConfigItem();
            item.setScopeType(scope.getScopeType());
            item.setScopeRefId(scope.getScopeRefId());
            return item;
        }).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private Map<Long, Set<UserRoleAssignmentVO>> buildUserRoleAssignmentMap(Set<Long> userIds) {
        if (CollectionUtils.isEmpty(userIds)) {
            return Map.of();
        }
        Map<Long, Set<Long>> userRoleIds = new HashMap<>();
        sysUserRoleMapper.selectByUserIds(userIds).forEach(rel ->
            userRoleIds.computeIfAbsent(rel.getUserId(), key -> new LinkedHashSet<>()).add(rel.getRoleId())
        );

        Map<String, Set<UserRoleScopeConfigItem>> scopeMap = new HashMap<>();
        sysUserRoleScopeMapper.selectByUserIds(userIds).forEach(scope -> {
            UserRoleScopeConfigItem item = new UserRoleScopeConfigItem();
            item.setScopeType(scope.getScopeType());
            item.setScopeRefId(scope.getScopeRefId());
            scopeMap.computeIfAbsent(scope.getUserId() + ":" + scope.getRoleId(), key -> new LinkedHashSet<>()).add(item);
        });

        Map<Long, Set<UserRoleAssignmentVO>> result = new HashMap<>();
        for (Map.Entry<Long, Set<Long>> entry : userRoleIds.entrySet()) {
            Set<UserRoleAssignmentVO> assignments = entry.getValue().stream()
                .map(roleId -> UserRoleAssignmentVO.builder()
                    .roleId(roleId)
                    .scopeConfigs(scopeMap.getOrDefault(entry.getKey() + ":" + roleId, Set.of()))
                    .build())
                .collect(Collectors.toCollection(LinkedHashSet::new));
            result.put(entry.getKey(), assignments);
        }
        return result;
    }

    private SysUser requireUser(Long userId) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "User not found");
        }
        return user;
    }

    private Map<Long, String> buildOrgNameMap(Set<Long> orgIds) {
        if (CollectionUtils.isEmpty(orgIds)) {
            return Collections.emptyMap();
        }
        List<SysOrg> orgs = sysOrgMapper.selectByIds(orgIds);
        Map<Long, String> map = new HashMap<>(orgs.size());
        for (SysOrg org : orgs) {
            map.put(org.getId(), org.getOrgName());
        }
        return map;
    }
}
