package xxqqyyy.community.modules.activity.service.impl;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import xxqqyyy.community.common.api.PageResult;
import xxqqyyy.community.common.enums.ErrorCode;
import xxqqyyy.community.common.exception.BizException;
import xxqqyyy.community.common.util.MarkdownRenderService;
import xxqqyyy.community.infrastructure.redis.ActivitySignupLimiter;
import xxqqyyy.community.modules.activity.dto.ActivityCreateRequest;
import xxqqyyy.community.modules.activity.dto.ActivityPageQuery;
import xxqqyyy.community.modules.activity.dto.ActivityScopeItem;
import xxqqyyy.community.modules.activity.dto.ActivityUpdateRequest;
import xxqqyyy.community.modules.activity.entity.BizActivity;
import xxqqyyy.community.modules.activity.entity.BizActivityScope;
import xxqqyyy.community.modules.activity.entity.BizActivitySignup;
import xxqqyyy.community.modules.activity.enums.ActivitySignupStatusEnum;
import xxqqyyy.community.modules.activity.enums.ActivityStatusEnum;
import xxqqyyy.community.modules.activity.enums.ActivityTypeEnum;
import xxqqyyy.community.modules.activity.mapper.BizActivityMapper;
import xxqqyyy.community.modules.activity.mapper.BizActivityScopeMapper;
import xxqqyyy.community.modules.activity.mapper.BizActivitySignupMapper;
import xxqqyyy.community.modules.activity.service.ActivityService;
import xxqqyyy.community.modules.activity.vo.ActivitySignupVO;
import xxqqyyy.community.modules.activity.vo.ActivityStatsVO;
import xxqqyyy.community.modules.activity.vo.ActivityVO;
import xxqqyyy.community.modules.file.service.FileAttachmentService;
import xxqqyyy.community.modules.file.service.FileBindingService;
import xxqqyyy.community.modules.notification.service.NotificationService;
import xxqqyyy.community.modules.org.entity.SysOrg;
import xxqqyyy.community.modules.org.enums.OrgTypeEnum;
import xxqqyyy.community.modules.org.mapper.BizComplexPropertyRelMapper;
import xxqqyyy.community.modules.org.mapper.SysOrgMapper;
import xxqqyyy.community.modules.system.enums.DataScopeTypeEnum;
import xxqqyyy.community.modules.system.entity.SysUser;
import xxqqyyy.community.modules.system.mapper.SysUserMapper;
import xxqqyyy.community.modules.system.model.DataScopeResult;
import xxqqyyy.community.modules.system.service.DataScopeService;
import xxqqyyy.community.modules.system.model.RolePolicy;
import xxqqyyy.community.security.SecurityContextHelper;
import xxqqyyy.community.security.model.LoginPrincipal;

/**
 * 活动服务实现。
 *
 * @author xqy
 * @since 1.0.0
 */
@Service
@RequiredArgsConstructor
public class ActivityServiceImpl implements ActivityService {

    private final BizActivityMapper bizActivityMapper;
    private final BizActivityScopeMapper bizActivityScopeMapper;
    private final BizActivitySignupMapper bizActivitySignupMapper;
    private final DataScopeService dataScopeService;
    private final SysOrgMapper sysOrgMapper;
    private final SysUserMapper sysUserMapper;
    private final BizComplexPropertyRelMapper bizComplexPropertyRelMapper;
    private final ActivitySignupLimiter activitySignupLimiter;
    private final FileBindingService fileBindingService;
    private final FileAttachmentService fileAttachmentService;
    private final MarkdownRenderService markdownRenderService;
    private final NotificationService notificationService;

    @Override
    public PageResult<ActivityVO> managePage(ActivityPageQuery query) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        normalizeManageTypeFilter(query);
        DataScopeResult scope = dataScopeService.resolveByUserId(principal.getUserId());
        long total = bizActivityMapper.countManagePage(query, scope.isAllAccess(), scope.getSafeOrgIds());
        if (total == 0) {
            return PageResult.empty(query.getCurrent(), query.getSize());
        }
        long offset = (query.getCurrent() - 1) * query.getSize();
        List<BizActivity> activities = bizActivityMapper.selectManagePage(query, scope.isAllAccess(), scope.getSafeOrgIds(), offset, query.getSize());
        ActivityDisplayContext context = buildActivityDisplayContext(activities);
        List<ActivityVO> records = activities.stream().map(activity -> toActivityVO(activity, null, context)).toList();
        return PageResult.<ActivityVO>builder()
            .records(records)
            .total(total)
            .current(query.getCurrent())
            .size(query.getSize())
            .build();
    }

    @Override
    public ActivityVO detail(Long activityId) {
        BizActivity activity = requireActivity(activityId);
        assertManageReadable(activity);
        ActivityDisplayContext context = buildActivityDisplayContext(List.of(activity));
        return toActivityVO(activity, null, context);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void create(ActivityCreateRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        validateTimeRange(request.getSignupStartTime(), request.getSignupEndTime(), request.getActivityStartTime(), request.getActivityEndTime());
        String activityType = normalizeActivityType(request.getActivityType(), principal);
        validateScopes(activityType, request.getScopeItems(), principal);
        fileBindingService.assertFileIdsValid(fileBindingService.collectFileIds(request.getCoverFileId(), request.getAttachmentJson()));
        BizActivity activity = new BizActivity();
        activity.setActivityType(activityType);
        activity.setTitle(request.getTitle());
        activity.setContent(request.getContent());
        activity.setCoverFileId(request.getCoverFileId());
        activity.setAttachmentJson(request.getAttachmentJson());
        activity.setActivityStartTime(request.getActivityStartTime());
        activity.setActivityEndTime(request.getActivityEndTime());
        activity.setSignupStartTime(request.getSignupStartTime());
        activity.setSignupEndTime(request.getSignupEndTime());
        activity.setLocation(request.getLocation());
        activity.setMaxParticipants(request.getMaxParticipants());
        activity.setStatus(ActivityStatusEnum.DRAFT.getCode());
        activity.setPublisherOrgId(principal.getOrgId());
        activity.setCreateBy(principal.getUserId());
        activity.setUpdateBy(principal.getUserId());
        bizActivityMapper.insert(activity);
        fileBindingService.bindForCreate(
            "ACTIVITY",
            activity.getId(),
            request.getCoverFileId(),
            request.getAttachmentJson(),
            principal.getUserId()
        );
        saveScopes(activity.getId(), request.getScopeItems());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(ActivityUpdateRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizActivity activity = requireActivity(request.getId());
        assertManageWritable(activity);
        validateTimeRange(request.getSignupStartTime(), request.getSignupEndTime(), request.getActivityStartTime(), request.getActivityEndTime());
        String activityType = normalizeActivityType(request.getActivityType(), principal);
        validateScopes(activityType, request.getScopeItems(), principal);
        fileBindingService.assertFileIdsValid(fileBindingService.collectFileIds(request.getCoverFileId(), request.getAttachmentJson()));
        Long oldCoverFileId = activity.getCoverFileId();
        String oldAttachmentJson = activity.getAttachmentJson();
        activity.setActivityType(activityType);
        activity.setTitle(request.getTitle());
        activity.setContent(request.getContent());
        activity.setCoverFileId(request.getCoverFileId());
        activity.setAttachmentJson(request.getAttachmentJson());
        activity.setActivityStartTime(request.getActivityStartTime());
        activity.setActivityEndTime(request.getActivityEndTime());
        activity.setSignupStartTime(request.getSignupStartTime());
        activity.setSignupEndTime(request.getSignupEndTime());
        activity.setLocation(request.getLocation());
        activity.setMaxParticipants(request.getMaxParticipants());
        activity.setUpdateBy(principal.getUserId());
        bizActivityMapper.update(activity);
        fileBindingService.bindForUpdate(
            "ACTIVITY",
            activity.getId(),
            oldCoverFileId,
            oldAttachmentJson,
            request.getCoverFileId(),
            request.getAttachmentJson(),
            principal.getUserId()
        );
        saveScopes(activity.getId(), request.getScopeItems());
        activitySignupLimiter.evict(activity.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long activityId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizActivity activity = requireActivity(activityId);
        assertManageWritable(activity);
        bizActivityMapper.logicalDelete(activityId, principal.getUserId());
        bizActivityScopeMapper.deleteByActivityId(activityId);
        activitySignupLimiter.evict(activityId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void publish(Long activityId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizActivity activity = requireActivity(activityId);
        assertManageWritable(activity);
        if (ActivityStatusEnum.PUBLISHED.getCode().equals(activity.getStatus())) {
            return;
        }
        bizActivityMapper.updateStatus(activityId, ActivityStatusEnum.PUBLISHED.getCode(), LocalDateTime.now(), principal.getUserId());
        activitySignupLimiter.evict(activityId);
        notificationService.sendToUsers(
            bizActivityScopeMapper.selectVisibleResidentUserIds(activityId),
            "新活动：" + activity.getTitle(),
            buildActivityNotificationContent(activity),
            "ACTIVITY",
            activityId,
            "/activities/" + activityId,
            principal.getUserId()
        );
    }

    @Override
    public void recall(Long activityId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizActivity activity = requireActivity(activityId);
        assertManageWritable(activity);
        if (!ActivityStatusEnum.PUBLISHED.getCode().equals(activity.getStatus())) {
            throw new BizException(ErrorCode.ILLEGAL_STATE_FLOW, "仅已发布活动可撤回");
        }
        bizActivityMapper.updateStatus(activityId, ActivityStatusEnum.RECALLED.getCode(), activity.getPublishTime(), principal.getUserId());
        activitySignupLimiter.evict(activityId);
    }

    @Override
    public PageResult<ActivityVO> residentPage(ActivityPageQuery query) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        SysOrg org = requireOrg(principal.getOrgId());
        long total = bizActivityMapper.countResidentPage(query, org.getId(), org.getAncestorPath());
        if (total == 0) {
            return PageResult.empty(query.getCurrent(), query.getSize());
        }
        long offset = (query.getCurrent() - 1) * query.getSize();
        List<BizActivity> activities = bizActivityMapper.selectResidentPage(query, org.getId(), org.getAncestorPath(), offset, query.getSize());
        ActivityDisplayContext context = buildActivityDisplayContext(activities);
        Map<Long, BizActivitySignup> signupMap = querySignupStateMap(principal.getUserId(), activities);
        List<ActivityVO> records = activities.stream()
            .map(activity -> toActivityVO(activity, signupMap.get(activity.getId()), context))
            .toList();
        return PageResult.<ActivityVO>builder()
            .records(records)
            .total(total)
            .current(query.getCurrent())
            .size(query.getSize())
            .build();
    }

    @Override
    public PageResult<ActivityVO> myPage(ActivityPageQuery query) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        long total = bizActivityMapper.countMyPage(query, principal.getUserId());
        if (total == 0) {
            return PageResult.empty(query.getCurrent(), query.getSize());
        }
        long offset = (query.getCurrent() - 1) * query.getSize();
        List<BizActivity> activities = bizActivityMapper.selectMyPage(query, principal.getUserId(), offset, query.getSize());
        ActivityDisplayContext context = buildActivityDisplayContext(activities);
        Map<Long, BizActivitySignup> signupMap = querySignupStateMap(principal.getUserId(), activities);
        List<ActivityVO> records = activities.stream()
            .map(activity -> toActivityVO(activity, signupMap.get(activity.getId()), context))
            .toList();
        return PageResult.<ActivityVO>builder()
            .records(records)
            .total(total)
            .current(query.getCurrent())
            .size(query.getSize())
            .build();
    }

    @Override
    public ActivityVO residentDetail(Long activityId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizActivity activity = requireActivity(activityId);
        if (!ActivityStatusEnum.PUBLISHED.getCode().equals(activity.getStatus())) {
            throw new BizException(ErrorCode.NOT_FOUND, "活动不存在");
        }
        SysOrg org = requireOrg(principal.getOrgId());
        if (!isVisibleToOrg(activityId, org.getId(), org.getAncestorPath())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权查看活动");
        }
        BizActivitySignup signup = bizActivitySignupMapper.selectByActivityAndUser(activityId, principal.getUserId());
        ActivityDisplayContext context = buildActivityDisplayContext(List.of(activity));
        return toActivityVO(activity, signup, context);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void signup(Long activityId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizActivity activity = requireActivity(activityId);
        assertSignupAllowed(activity);
        SysOrg org = requireOrg(principal.getOrgId());
        if (!isVisibleToOrg(activityId, org.getId(), org.getAncestorPath())) {
            throw new BizException(ErrorCode.FORBIDDEN, "活动不可见，不能报名");
        }
        BizActivitySignup existing = bizActivitySignupMapper.selectByActivityAndUser(activityId, principal.getUserId());
        if (existing != null && ActivitySignupStatusEnum.SIGNED.getCode().equals(existing.getSignupStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "请勿重复报名");
        }
        long currentCount = bizActivitySignupMapper.countSignedByActivity(activityId);
        if (currentCount >= activity.getMaxParticipants()) {
            throw new BizException(ErrorCode.CONFLICT, "活动名额已满");
        }
        boolean reserved = activitySignupLimiter.reserve(activityId, currentCount, activity.getMaxParticipants());
        if (!reserved) {
            throw new BizException(ErrorCode.CONFLICT, "活动名额已满");
        }
        try {
            if (existing == null) {
                BizActivitySignup signup = new BizActivitySignup();
                signup.setActivityId(activityId);
                signup.setUserId(principal.getUserId());
                signup.setSignupStatus(ActivitySignupStatusEnum.SIGNED.getCode());
                signup.setSignupTime(LocalDateTime.now());
                signup.setCreateBy(principal.getUserId());
                signup.setUpdateBy(principal.getUserId());
                bizActivitySignupMapper.insert(signup);
            } else {
                bizActivitySignupMapper.updateStatus(existing.getId(), ActivitySignupStatusEnum.SIGNED.getCode(), null, principal.getUserId());
            }
        } catch (Exception ex) {
            activitySignupLimiter.release(activityId, currentCount + 1);
            throw ex;
        }
        notificationService.sendToUser(
            principal.getUserId(),
            "活动报名成功：" + activity.getTitle(),
            "您已成功报名该社区活动。",
            "ACTIVITY_SIGNUP",
            activityId,
            "/activities/" + activityId,
            principal.getUserId()
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelSignup(Long activityId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizActivity activity = requireActivity(activityId);
        BizActivitySignup signup = bizActivitySignupMapper.selectByActivityAndUser(activityId, principal.getUserId());
        if (signup == null || !ActivitySignupStatusEnum.SIGNED.getCode().equals(signup.getSignupStatus())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "当前用户未报名，无法取消");
        }
        long currentCount = bizActivitySignupMapper.countSignedByActivity(activityId);
        bizActivitySignupMapper.updateStatus(signup.getId(), ActivitySignupStatusEnum.CANCELED.getCode(), LocalDateTime.now(), principal.getUserId());
        activitySignupLimiter.release(activityId, currentCount);
        notificationService.sendToUser(
            principal.getUserId(),
            "活动报名已取消：" + activity.getTitle(),
            "您已取消该社区活动报名。",
            "ACTIVITY_SIGNUP",
            activityId,
            "/activities/" + activityId,
            principal.getUserId()
        );
    }

    @Override
    public List<ActivitySignupVO> signupList(Long activityId) {
        BizActivity activity = requireActivity(activityId);
        assertManageReadable(activity);
        return bizActivitySignupMapper.selectSignedListByActivity(activityId).stream().map(signup -> ActivitySignupVO.builder()
            .id(signup.getId())
            .activityId(signup.getActivityId())
            .userId(signup.getUserId())
            .signupStatus(signup.getSignupStatus())
            .signupTime(signup.getSignupTime())
            .cancelTime(signup.getCancelTime())
            .build()).toList();
    }

    @Override
    public ActivityStatsVO stats(Long activityId) {
        BizActivity activity = requireActivity(activityId);
        assertManageReadable(activity);
        long signupCount = bizActivitySignupMapper.countSignedByActivity(activityId);
        return ActivityStatsVO.builder()
            .activityId(activityId)
            .signupCount(signupCount)
            .maxParticipants(activity.getMaxParticipants())
            .remainingSlots(Math.max(0, activity.getMaxParticipants() - signupCount))
            .build();
    }

    private void saveScopes(Long activityId, Set<ActivityScopeItem> scopeItems) {
        bizActivityScopeMapper.deleteByActivityId(activityId);
        List<BizActivityScope> scopes = new ArrayList<>();
        for (ActivityScopeItem item : scopeItems) {
            BizActivityScope scope = new BizActivityScope();
            scope.setActivityId(activityId);
            scope.setScopeType(item.getScopeType());
            scope.setScopeRefId(item.getScopeRefId());
            scopes.add(scope);
        }
        bizActivityScopeMapper.batchInsert(scopes);
    }

    private void validateScopes(String activityType, Set<ActivityScopeItem> scopeItems, LoginPrincipal principal) {
        if (CollectionUtils.isEmpty(scopeItems)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "活动可见范围不能为空");
        }
        Set<String> scopeTypes = new HashSet<>();
        Set<Long> scopeIds = new HashSet<>();
        for (ActivityScopeItem item : scopeItems) {
            if (DataScopeTypeEnum.SELF.getCode().equalsIgnoreCase(item.getScopeType())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "活动范围不支持 SELF 类型");
            }
            if (!DataScopeTypeEnum.valid(item.getScopeType())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "存在非法活动范围类型");
            }
            if (DataScopeTypeEnum.requiresOrgRef(item.getScopeType()) && item.getScopeRefId() == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "组织型活动范围必须指定组织");
            }
            scopeTypes.add(item.getScopeType());
            scopeIds.add(item.getScopeRefId());
            dataScopeService.assertOrgAccessible(principal.getUserId(), item.getScopeRefId());
        }
        dataScopeService.assertRoleScopeGrantable(principal.getUserId(), scopeTypes, scopeIds);
        validateActivityTypeScopes(activityType, scopeItems, principal);
    }

    private void validateActivityTypeScopes(String activityType, Set<ActivityScopeItem> scopeItems, LoginPrincipal principal) {
        if (ActivityTypeEnum.PROPERTY.getCode().equals(activityType)) {
            for (ActivityScopeItem item : scopeItems) {
                if (!DataScopeTypeEnum.COMPLEX.getCode().equalsIgnoreCase(item.getScopeType())) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "Property activity can only target complexes");
                }
            }
            if (!principal.isSuperAdmin()) {
                DataScopeResult scope = dataScopeService.resolveByUserId(principal.getUserId());
                List<Long> propertyCompanyIds = sysOrgMapper.selectIdsByTypeInIds(OrgTypeEnum.PROPERTY_COMPANY.getCode(), scope.getSafeOrgIds());
                if (CollectionUtils.isEmpty(propertyCompanyIds)) {
                    throw new BizException(ErrorCode.FORBIDDEN, "Current user has no property company scope");
                }
                for (ActivityScopeItem item : scopeItems) {
                    boolean matched = propertyCompanyIds.stream()
                        .anyMatch(propertyId -> bizComplexPropertyRelMapper.countActiveByPropertyAndComplex(propertyId, item.getScopeRefId()) > 0);
                    if (!matched) {
                        throw new BizException(ErrorCode.FORBIDDEN, "Activity scope contains unserved complex");
                    }
                }
            }
            return;
        }

        boolean hasPropertyCompanyScope = scopeItems.stream()
            .anyMatch(item -> DataScopeTypeEnum.PROPERTY_COMPANY.getCode().equalsIgnoreCase(item.getScopeType()));
        if (hasPropertyCompanyScope) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Street/community activity cannot target property company scope");
        }
    }

    private String normalizeActivityType(String activityType, LoginPrincipal principal) {
        String safeType = activityType == null || activityType.isBlank()
            ? ActivityTypeEnum.STREET_COMMUNITY.getCode()
            : activityType.trim().toUpperCase(java.util.Locale.ROOT);
        if (!ActivityTypeEnum.valid(safeType)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Invalid activity type");
        }
        Set<String> roles = principal.getRoleCodes() == null ? Set.of() : principal.getRoleCodes();
        if (!principal.isSuperAdmin()
            && ActivityTypeEnum.PROPERTY.getCode().equals(safeType)
            && !roles.contains(RolePolicy.PROPERTY_ADMIN_ROLE_CODE)) {
            throw new BizException(ErrorCode.FORBIDDEN, "Only property admin can publish property activity");
        }
        if (!principal.isSuperAdmin()
            && ActivityTypeEnum.STREET_COMMUNITY.getCode().equals(safeType)
            && roles.contains(RolePolicy.PROPERTY_ADMIN_ROLE_CODE)
            && !roles.contains(RolePolicy.STREET_ADMIN_ROLE_CODE)
            && !roles.contains(RolePolicy.COMMUNITY_ADMIN_ROLE_CODE)) {
            throw new BizException(ErrorCode.FORBIDDEN, "Property admin cannot publish street/community activity");
        }
        return safeType;
    }

    private void normalizeManageTypeFilter(ActivityPageQuery query) {
        if (query.getActivityType() != null && !query.getActivityType().isBlank()) {
            query.setActivityType(query.getActivityType().trim().toUpperCase(java.util.Locale.ROOT));
        }
    }

    private void validateTimeRange(
        LocalDateTime signupStartTime,
        LocalDateTime signupEndTime,
        LocalDateTime activityStartTime,
        LocalDateTime activityEndTime
    ) {
        if (signupStartTime.isAfter(signupEndTime)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "报名开始时间不能晚于报名结束时间");
        }
        if (activityStartTime.isAfter(activityEndTime)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "活动开始时间不能晚于活动结束时间");
        }
        if (signupEndTime.isAfter(activityEndTime)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "报名结束时间不能晚于活动结束时间");
        }
    }

    private void assertSignupAllowed(BizActivity activity) {
        if (!ActivityStatusEnum.PUBLISHED.getCode().equals(activity.getStatus())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "活动未发布，不能报名");
        }
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(activity.getSignupStartTime()) || now.isAfter(activity.getSignupEndTime())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "当前不在报名时间范围内");
        }
    }

    private void assertManageReadable(BizActivity activity) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        if (principal.isSuperAdmin()) {
            return;
        }
        try {
            dataScopeService.assertOrgAccessible(principal.getUserId(), activity.getPublisherOrgId());
            return;
        } catch (BizException ignored) {
            // Continue with scope-based readability. Upper-level managers can read
            // child activities targeted to their organization range.
        }
        DataScopeResult scope = dataScopeService.resolveByUserId(principal.getUserId());
        if (isManageScopeReadable(activity.getId(), scope)) {
            return;
        }
        throw new BizException(ErrorCode.DATA_SCOPE_DENIED, "无权访问目标活动");
    }

    private void assertManageWritable(BizActivity activity) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        assertActivityTypeManageable(activity.getActivityType(), principal);
        dataScopeService.assertOrgAccessible(principal.getUserId(), activity.getPublisherOrgId());
    }

    private void assertActivityTypeManageable(String activityType, LoginPrincipal principal) {
        if (principal.isSuperAdmin()) {
            return;
        }
        Set<String> roles = principal.getRoleCodes() == null ? Set.of() : principal.getRoleCodes();
        if (ActivityTypeEnum.PROPERTY.getCode().equals(activityType)
            && !roles.contains(RolePolicy.PROPERTY_ADMIN_ROLE_CODE)) {
            throw new BizException(ErrorCode.FORBIDDEN, "No permission to manage property activity");
        }
        if (ActivityTypeEnum.STREET_COMMUNITY.getCode().equals(activityType)
            && !roles.contains(RolePolicy.STREET_ADMIN_ROLE_CODE)
            && !roles.contains(RolePolicy.COMMUNITY_ADMIN_ROLE_CODE)) {
            throw new BizException(ErrorCode.FORBIDDEN, "No permission to manage street/community activity");
        }
    }

    private BizActivity requireActivity(Long activityId) {
        BizActivity activity = bizActivityMapper.selectById(activityId);
        if (activity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "活动不存在");
        }
        return activity;
    }

    private SysOrg requireOrg(Long orgId) {
        SysOrg org = sysOrgMapper.selectById(orgId);
        if (org == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "组织不存在");
        }
        return org;
    }

    private boolean isVisibleToOrg(Long activityId, Long orgId, String ancestorPath) {
        List<BizActivityScope> scopes = bizActivityScopeMapper.selectByActivityId(activityId);
        for (BizActivityScope scope : scopes) {
            if ("ALL".equalsIgnoreCase(scope.getScopeType())) {
                return true;
            }
            if (scope.getScopeRefId() == null) {
                continue;
            }
            if (scope.getScopeRefId().equals(orgId)) {
                return true;
            }
            if (isVisibleToPropertyCompanyScope(scope, orgId)) {
                return true;
            }
            if (ancestorPath != null && ancestorPath.contains("/" + scope.getScopeRefId() + "/")) {
                return true;
            }
        }
        return false;
    }

    private boolean isManageScopeReadable(Long activityId, DataScopeResult dataScope) {
        if (dataScope.isAllAccess()) {
            return true;
        }
        Set<Long> readableOrgIds = dataScope.getSafeOrgIds();
        if (CollectionUtils.isEmpty(readableOrgIds)) {
            return false;
        }
        List<BizActivityScope> scopes = bizActivityScopeMapper.selectByActivityId(activityId);
        for (BizActivityScope scope : scopes) {
            if ("ALL".equalsIgnoreCase(scope.getScopeType())) {
                return true;
            }
            Long scopeRefId = scope.getScopeRefId();
            if (scopeRefId == null) {
                continue;
            }
            if (readableOrgIds.contains(scopeRefId)) {
                return true;
            }
            if (DataScopeTypeEnum.PROPERTY_COMPANY.getCode().equalsIgnoreCase(scope.getScopeType())
                && readableOrgIds.stream()
                    .anyMatch(orgId -> bizComplexPropertyRelMapper.countActiveByPropertyAndComplex(scopeRefId, orgId) > 0)) {
                return true;
            }
        }
        return false;
    }

    private boolean isVisibleToPropertyCompanyScope(BizActivityScope scope, Long orgId) {
        return DataScopeTypeEnum.PROPERTY_COMPANY.getCode().equalsIgnoreCase(scope.getScopeType())
            && scope.getScopeRefId() != null
            && orgId != null
            && bizComplexPropertyRelMapper.countActiveByPropertyAndComplex(scope.getScopeRefId(), orgId) > 0;
    }

    private Map<Long, BizActivitySignup> querySignupStateMap(Long userId, List<BizActivity> activities) {
        if (CollectionUtils.isEmpty(activities)) {
            return Collections.emptyMap();
        }
        List<Long> activityIds = activities.stream().map(BizActivity::getId).toList();
        if (CollectionUtils.isEmpty(activityIds)) {
            return Collections.emptyMap();
        }
        List<BizActivitySignup> signups = bizActivitySignupMapper.selectByUserAndActivityIds(userId, activityIds);
        if (CollectionUtils.isEmpty(signups)) {
            return Collections.emptyMap();
        }
        Map<Long, BizActivitySignup> signupMap = new HashMap<>();
        for (BizActivitySignup signup : signups) {
            signupMap.putIfAbsent(signup.getActivityId(), signup);
        }
        return signupMap;
    }

    private String buildActivityNotificationContent(BizActivity activity) {
        String location = activity.getLocation() == null || activity.getLocation().isBlank()
            ? "待定"
            : activity.getLocation();
        return "活动地点：" + location + "，请查看活动详情并按时报名。";
    }

    private ActivityDisplayContext buildActivityDisplayContext(List<BizActivity> activities) {
        if (CollectionUtils.isEmpty(activities)) {
            return new ActivityDisplayContext(Map.of(), Map.of());
        }
        Set<Long> orgIds = new LinkedHashSet<>();
        Set<Long> userIds = new LinkedHashSet<>();
        for (BizActivity activity : activities) {
            addIfPositive(orgIds, activity.getPublisherOrgId());
            addIfPositive(userIds, activity.getCreateBy());
            addIfPositive(userIds, activity.getUpdateBy());
        }
        Map<Long, String> orgNameMap = buildOrgNameMap(orgIds);
        Map<Long, SysUser> userMap = userIds.isEmpty()
            ? Map.of()
            : sysUserMapper.selectByIds(userIds).stream().collect(java.util.stream.Collectors.toMap(SysUser::getId, item -> item));
        return new ActivityDisplayContext(orgNameMap, userMap);
    }

    private Map<Long, String> buildOrgNameMap(Set<Long> orgIds) {
        if (CollectionUtils.isEmpty(orgIds)) {
            return Map.of();
        }
        return sysOrgMapper.selectByIds(orgIds).stream()
            .collect(java.util.stream.Collectors.toMap(SysOrg::getId, SysOrg::getOrgName, (a, b) -> a));
    }

    private void addIfPositive(Set<Long> target, Long value) {
        if (value != null && value > 0) {
            target.add(value);
        }
    }

    private ActivityVO toActivityVO(BizActivity activity, BizActivitySignup signup, ActivityDisplayContext context) {
        boolean signedByMe = signup != null && ActivitySignupStatusEnum.SIGNED.getCode().equals(signup.getSignupStatus());
        Set<ActivityScopeItem> scopeItems = bizActivityScopeMapper.selectByActivityId(activity.getId()).stream().map(scope -> {
            ActivityScopeItem item = new ActivityScopeItem();
            item.setScopeType(scope.getScopeType());
            item.setScopeRefId(scope.getScopeRefId());
            return item;
        }).collect(java.util.stream.Collectors.toSet());
        return ActivityVO.builder()
            .id(activity.getId())
            .activityType(activity.getActivityType())
            .title(activity.getTitle())
            .content(activity.getContent())
            .contentHtml(markdownRenderService.renderToHtml(activity.getContent()))
            .coverFileId(activity.getCoverFileId())
            .attachmentJson(activity.getAttachmentJson())
            .attachments(fileAttachmentService.listByAttachmentJson(activity.getAttachmentJson()))
            .activityStartTime(activity.getActivityStartTime())
            .activityEndTime(activity.getActivityEndTime())
            .signupStartTime(activity.getSignupStartTime())
            .signupEndTime(activity.getSignupEndTime())
            .location(activity.getLocation())
            .maxParticipants(activity.getMaxParticipants())
            .status(activity.getStatus())
            .publisherOrgId(activity.getPublisherOrgId())
            .publisherOrgName(context.resolveOrgName(activity.getPublisherOrgId()))
            .publisherUserId(activity.getCreateBy())
            .publisherUserName(context.resolveUserName(activity.getCreateBy()))
            .updateBy(activity.getUpdateBy())
            .updateByName(context.resolveUserName(activity.getUpdateBy()))
            .publishTime(activity.getPublishTime())
            .createTime(activity.getCreateTime())
            .signedByMe(signedByMe)
            .signupStatus(signup == null ? null : signup.getSignupStatus())
            .mySignupTime(signup == null ? null : signup.getSignupTime())
            .scopeItems(scopeItems)
            .build();
    }

    private record ActivityDisplayContext(Map<Long, String> orgNameMap, Map<Long, SysUser> userMap) {

        String resolveOrgName(Long orgId) {
            if (orgId == null) {
                return null;
            }
            return orgNameMap.getOrDefault(orgId, "组织#" + orgId);
        }

        String resolveUserName(Long userId) {
            if (userId == null) {
                return null;
            }
            SysUser user = userMap.get(userId);
            if (user == null) {
                return "用户#" + userId;
            }
            if (user.getNickname() != null && !user.getNickname().isBlank()) {
                return user.getNickname();
            }
            if (user.getUsername() != null && !user.getUsername().isBlank()) {
                return user.getUsername();
            }
            return "用户#" + userId;
        }
    }
}
