package xxqqyyy.community.modules.notice.service.impl;

import java.time.LocalDateTime;
import java.util.ArrayList;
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
import xxqqyyy.community.modules.file.service.FileAttachmentService;
import xxqqyyy.community.modules.file.service.FileBindingService;
import xxqqyyy.community.modules.notice.dto.NoticeCreateRequest;
import xxqqyyy.community.modules.notice.dto.NoticePageQuery;
import xxqqyyy.community.modules.notice.dto.NoticeScopeItem;
import xxqqyyy.community.modules.notice.dto.NoticeUpdateRequest;
import xxqqyyy.community.modules.notice.entity.BizNotice;
import xxqqyyy.community.modules.notice.entity.BizNoticeRead;
import xxqqyyy.community.modules.notice.entity.BizNoticeScope;
import xxqqyyy.community.modules.notice.enums.NoticeStatusEnum;
import xxqqyyy.community.modules.notice.enums.NoticeTypeEnum;
import xxqqyyy.community.modules.notice.mapper.BizNoticeMapper;
import xxqqyyy.community.modules.notice.mapper.BizNoticeReadMapper;
import xxqqyyy.community.modules.notice.mapper.BizNoticeScopeMapper;
import xxqqyyy.community.modules.notice.service.NoticeService;
import xxqqyyy.community.modules.notice.vo.NoticeReadStatsVO;
import xxqqyyy.community.modules.notice.vo.NoticeVO;
import xxqqyyy.community.modules.notification.service.NotificationService;
import xxqqyyy.community.modules.org.entity.SysOrg;
import xxqqyyy.community.modules.org.enums.OrgTypeEnum;
import xxqqyyy.community.modules.org.mapper.BizComplexPropertyRelMapper;
import xxqqyyy.community.modules.org.mapper.SysOrgMapper;
import xxqqyyy.community.modules.system.enums.DataScopeTypeEnum;
import xxqqyyy.community.modules.system.entity.SysUser;
import xxqqyyy.community.modules.system.mapper.SysUserMapper;
import xxqqyyy.community.modules.system.model.DataScopeResult;
import xxqqyyy.community.modules.system.model.RolePolicy;
import xxqqyyy.community.modules.system.service.DataScopeService;
import xxqqyyy.community.security.SecurityContextHelper;
import xxqqyyy.community.security.model.LoginPrincipal;

/**
 * 公告服务实现。
 *
 * @author xqy
 * @since 1.0.0
 */
@Service
@RequiredArgsConstructor
public class NoticeServiceImpl implements NoticeService {

    private final BizNoticeMapper bizNoticeMapper;
    private final BizNoticeScopeMapper bizNoticeScopeMapper;
    private final BizNoticeReadMapper bizNoticeReadMapper;
    private final DataScopeService dataScopeService;
    private final SysOrgMapper sysOrgMapper;
    private final SysUserMapper sysUserMapper;
    private final BizComplexPropertyRelMapper bizComplexPropertyRelMapper;
    private final FileBindingService fileBindingService;
    private final FileAttachmentService fileAttachmentService;
    private final MarkdownRenderService markdownRenderService;
    private final NotificationService notificationService;

    @Override
    public PageResult<NoticeVO> managePage(NoticePageQuery query) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        normalizeManageTypeFilter(query);
        DataScopeResult scope = dataScopeService.resolveByUserId(principal.getUserId());
        long total = bizNoticeMapper.countManagePage(query, scope.isAllAccess(), scope.getSafeOrgIds());
        if (total == 0) {
            return PageResult.empty(query.getCurrent(), query.getSize());
        }
        long offset = (query.getCurrent() - 1) * query.getSize();
        List<BizNotice> notices = bizNoticeMapper.selectManagePage(query, scope.isAllAccess(), scope.getSafeOrgIds(), offset, query.getSize());
        NoticeDisplayContext context = buildNoticeDisplayContext(notices);
        List<NoticeVO> records = notices.stream().map(notice -> toNoticeVO(notice, context)).toList();
        return PageResult.<NoticeVO>builder()
            .records(records)
            .total(total)
            .current(query.getCurrent())
            .size(query.getSize())
            .build();
    }

    @Override
    public NoticeVO detail(Long noticeId) {
        BizNotice notice = requireNotice(noticeId);
        assertManageReadable(notice);
        NoticeDisplayContext context = buildNoticeDisplayContext(List.of(notice));
        return withReadStats(toNoticeVO(notice, context), noticeId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void create(NoticeCreateRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        String noticeType = normalizeNoticeType(request.getNoticeType(), principal);
        validateScopes(noticeType, request.getScopeItems(), principal);
        fileBindingService.assertFileIdsValid(fileBindingService.collectFileIds(request.getCoverFileId(), request.getAttachmentJson()));
        BizNotice notice = new BizNotice();
        notice.setNoticeType(noticeType);
        notice.setTitle(request.getTitle());
        notice.setContent(request.getContent());
        notice.setCoverFileId(request.getCoverFileId());
        notice.setAttachmentJson(request.getAttachmentJson());
        notice.setTopFlag(request.getTopFlag() == null ? 0 : request.getTopFlag());
        notice.setStatus(NoticeStatusEnum.DRAFT.getCode());
        notice.setPublisherOrgId(principal.getOrgId());
        notice.setCreateBy(principal.getUserId());
        notice.setUpdateBy(principal.getUserId());
        bizNoticeMapper.insert(notice);
        fileBindingService.bindForCreate(
            "NOTICE",
            notice.getId(),
            request.getCoverFileId(),
            request.getAttachmentJson(),
            principal.getUserId()
        );
        saveScopes(notice.getId(), request.getScopeItems());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(NoticeUpdateRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizNotice notice = requireNotice(request.getId());
        assertManageWritable(notice);
        String noticeType = normalizeNoticeType(request.getNoticeType(), principal);
        validateScopes(noticeType, request.getScopeItems(), principal);
        fileBindingService.assertFileIdsValid(fileBindingService.collectFileIds(request.getCoverFileId(), request.getAttachmentJson()));
        Long oldCoverFileId = notice.getCoverFileId();
        String oldAttachmentJson = notice.getAttachmentJson();
        notice.setNoticeType(noticeType);
        notice.setTitle(request.getTitle());
        notice.setContent(request.getContent());
        notice.setCoverFileId(request.getCoverFileId());
        notice.setAttachmentJson(request.getAttachmentJson());
        notice.setTopFlag(request.getTopFlag() == null ? 0 : request.getTopFlag());
        notice.setUpdateBy(principal.getUserId());
        bizNoticeMapper.update(notice);
        fileBindingService.bindForUpdate(
            "NOTICE",
            notice.getId(),
            oldCoverFileId,
            oldAttachmentJson,
            request.getCoverFileId(),
            request.getAttachmentJson(),
            principal.getUserId()
        );
        saveScopes(notice.getId(), request.getScopeItems());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long noticeId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizNotice notice = requireNotice(noticeId);
        assertManageWritable(notice);
        bizNoticeMapper.logicalDelete(noticeId, principal.getUserId());
        bizNoticeScopeMapper.deleteByNoticeId(noticeId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void publish(Long noticeId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizNotice notice = requireNotice(noticeId);
        assertManageWritable(notice);
        if (NoticeStatusEnum.PUBLISHED.getCode().equals(notice.getStatus())) {
            return;
        }
        bizNoticeMapper.updateStatus(noticeId, NoticeStatusEnum.PUBLISHED.getCode(), LocalDateTime.now(), principal.getUserId());
        notificationService.sendToUsers(
            bizNoticeReadMapper.selectVisibleResidentUserIds(noticeId),
            "新公告：" + notice.getTitle(),
            buildNoticeNotificationContent(notice),
            "NOTICE",
            noticeId,
            "/notices/" + noticeId,
            principal.getUserId()
        );
    }

    @Override
    public void recall(Long noticeId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizNotice notice = requireNotice(noticeId);
        assertManageWritable(notice);
        if (!NoticeStatusEnum.PUBLISHED.getCode().equals(notice.getStatus())) {
            throw new BizException(ErrorCode.ILLEGAL_STATE_FLOW, "仅已发布公告可撤回");
        }
        bizNoticeMapper.updateStatus(noticeId, NoticeStatusEnum.RECALLED.getCode(), notice.getPublishTime(), principal.getUserId());
    }

    @Override
    public NoticeReadStatsVO readStats(Long noticeId) {
        BizNotice notice = requireNotice(noticeId);
        assertManageReadable(notice);
        return buildReadStats(noticeId);
    }

    @Override
    public PageResult<NoticeVO> residentPage(NoticePageQuery query) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        SysOrg org = requireOrg(principal.getOrgId());
        long total = bizNoticeMapper.countResidentPage(query, org.getId(), org.getAncestorPath());
        if (total == 0) {
            return PageResult.empty(query.getCurrent(), query.getSize());
        }
        long offset = (query.getCurrent() - 1) * query.getSize();
        List<BizNotice> notices = bizNoticeMapper.selectResidentPage(query, org.getId(), org.getAncestorPath(), offset, query.getSize());
        NoticeDisplayContext context = buildNoticeDisplayContext(notices);
        Map<Long, BizNoticeRead> readMap = queryReadMap(principal.getUserId(), notices);
        List<NoticeVO> records = notices.stream()
            .map(notice -> withReadState(toNoticeVO(notice, context), readMap.get(notice.getId())))
            .toList();
        return PageResult.<NoticeVO>builder()
            .records(records)
            .total(total)
            .current(query.getCurrent())
            .size(query.getSize())
            .build();
    }

    @Override
    public NoticeVO residentDetail(Long noticeId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizNotice notice = requireNotice(noticeId);
        if (!NoticeStatusEnum.PUBLISHED.getCode().equals(notice.getStatus())) {
            throw new BizException(ErrorCode.NOT_FOUND, "公告不存在");
        }
        SysOrg org = requireOrg(principal.getOrgId());
        if (!isVisibleToOrg(noticeId, org.getId(), org.getAncestorPath())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权查看该公告");
        }
        bizNoticeReadMapper.upsertRead(noticeId, principal.getUserId());
        NoticeDisplayContext context = buildNoticeDisplayContext(List.of(notice));
        return withReadState(toNoticeVO(notice, context), bizNoticeReadMapper.selectByNoticeAndUser(noticeId, principal.getUserId()));
    }

    private void saveScopes(Long noticeId, Set<NoticeScopeItem> scopeItems) {
        bizNoticeScopeMapper.deleteByNoticeId(noticeId);
        if (CollectionUtils.isEmpty(scopeItems)) {
            return;
        }
        List<BizNoticeScope> scopes = new ArrayList<>();
        for (NoticeScopeItem item : scopeItems) {
            BizNoticeScope scope = new BizNoticeScope();
            scope.setNoticeId(noticeId);
            scope.setScopeType(item.getScopeType());
            scope.setScopeRefId(item.getScopeRefId());
            scopes.add(scope);
        }
        bizNoticeScopeMapper.batchInsert(scopes);
    }

    private BizNotice requireNotice(Long noticeId) {
        BizNotice notice = bizNoticeMapper.selectById(noticeId);
        if (notice == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "公告不存在");
        }
        return notice;
    }

    private SysOrg requireOrg(Long orgId) {
        SysOrg org = sysOrgMapper.selectById(orgId);
        if (org == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "组织不存在");
        }
        return org;
    }

    private void assertManageReadable(BizNotice notice) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        if (principal.isSuperAdmin()) {
            return;
        }
        try {
            dataScopeService.assertOrgAccessible(principal.getUserId(), notice.getPublisherOrgId());
            return;
        } catch (BizException ignored) {
            // Continue with scope-based readability. Upper-level managers can read
            // child notices targeted to their organization range.
        }
        DataScopeResult scope = dataScopeService.resolveByUserId(principal.getUserId());
        if (isManageScopeReadable(notice.getId(), scope)) {
            return;
        }
        throw new BizException(ErrorCode.DATA_SCOPE_DENIED, "无权访问目标公告");
    }

    private void assertManageWritable(BizNotice notice) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        assertNoticeTypeManageable(notice.getNoticeType(), principal);
        dataScopeService.assertOrgAccessible(principal.getUserId(), notice.getPublisherOrgId());
    }

    private void assertNoticeTypeManageable(String noticeType, LoginPrincipal principal) {
        if (principal.isSuperAdmin()) {
            return;
        }
        Set<String> roles = principal.getRoleCodes() == null ? Set.of() : principal.getRoleCodes();
        if (NoticeTypeEnum.PROPERTY.getCode().equals(noticeType)
            && !roles.contains(RolePolicy.PROPERTY_ADMIN_ROLE_CODE)) {
            throw new BizException(ErrorCode.FORBIDDEN, "No permission to manage property notice");
        }
        if (NoticeTypeEnum.STREET_COMMUNITY.getCode().equals(noticeType)
            && !roles.contains(RolePolicy.STREET_ADMIN_ROLE_CODE)
            && !roles.contains(RolePolicy.COMMUNITY_ADMIN_ROLE_CODE)) {
            throw new BizException(ErrorCode.FORBIDDEN, "No permission to manage street/community notice");
        }
    }

    /**
     * 校验公告范围配置：
     * 1. 非超级管理员必须在自身数据范围内选目标组织；
     * 2. 物业公告仅允许投放到其服务的小区。
     */
    private void validateScopes(String noticeType, Set<NoticeScopeItem> scopeItems, LoginPrincipal principal) {
        if (CollectionUtils.isEmpty(scopeItems)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "公告可见范围不能为空");
        }
        Set<String> scopeTypes = new HashSet<>();
        Set<Long> scopeRefIds = new HashSet<>();
        for (NoticeScopeItem item : scopeItems) {
            if (DataScopeTypeEnum.SELF.getCode().equalsIgnoreCase(item.getScopeType())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "公告范围不支持 SELF 类型");
            }
            if (!DataScopeTypeEnum.valid(item.getScopeType())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "存在非法公告范围类型");
            }
            if (DataScopeTypeEnum.requiresOrgRef(item.getScopeType()) && item.getScopeRefId() == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "组织型公告范围必须指定组织");
            }
            scopeTypes.add(item.getScopeType());
            scopeRefIds.add(item.getScopeRefId());
            dataScopeService.assertOrgAccessible(principal.getUserId(), item.getScopeRefId());
        }
        dataScopeService.assertRoleScopeGrantable(principal.getUserId(), scopeTypes, scopeRefIds);

        if (NoticeTypeEnum.PROPERTY.getCode().equals(noticeType)) {
            for (NoticeScopeItem item : scopeItems) {
                if (!DataScopeTypeEnum.COMPLEX.getCode().equalsIgnoreCase(item.getScopeType())) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "物业公告可见范围仅允许选择小区");
                }
            }
            if (!principal.isSuperAdmin()) {
                DataScopeResult scope = dataScopeService.resolveByUserId(principal.getUserId());
                List<Long> propertyCompanyIds = sysOrgMapper.selectIdsByTypeInIds(OrgTypeEnum.PROPERTY_COMPANY.getCode(), scope.getSafeOrgIds());
                if (CollectionUtils.isEmpty(propertyCompanyIds)) {
                    throw new BizException(ErrorCode.FORBIDDEN, "当前用户无物业公司范围，不能发布物业公告");
                }
                for (NoticeScopeItem item : scopeItems) {
                    boolean matched = propertyCompanyIds.stream()
                        .anyMatch(propertyId -> bizComplexPropertyRelMapper.countActiveByPropertyAndComplex(propertyId, item.getScopeRefId()) > 0);
                    if (!matched) {
                        throw new BizException(ErrorCode.FORBIDDEN, "存在未服务小区，不能发布物业公告");
                    }
                }
            }
        }
        if (NoticeTypeEnum.STREET_COMMUNITY.getCode().equals(noticeType)) {
            if (!principal.isSuperAdmin()) {
                Set<String> roles = principal.getRoleCodes() == null ? Set.of() : principal.getRoleCodes();
                if (roles.contains(RolePolicy.PROPERTY_ADMIN_ROLE_CODE)
                    && !roles.contains(RolePolicy.STREET_ADMIN_ROLE_CODE)
                    && !roles.contains(RolePolicy.COMMUNITY_ADMIN_ROLE_CODE)) {
                    throw new BizException(ErrorCode.FORBIDDEN, "Property admin cannot publish street/community notice");
                }
            }
            boolean hasPropertyCompanyScope = scopeItems.stream()
                .anyMatch(item -> DataScopeTypeEnum.PROPERTY_COMPANY.getCode().equalsIgnoreCase(item.getScopeType()));
            if (hasPropertyCompanyScope) {
                throw new BizException(ErrorCode.BAD_REQUEST, "Street/community notice cannot target property company scope");
            }
        }
    }

    private String normalizeNoticeType(String noticeType, LoginPrincipal principal) {
        String safeType = noticeType == null || noticeType.isBlank()
            ? NoticeTypeEnum.STREET_COMMUNITY.getCode()
            : noticeType.trim().toUpperCase(java.util.Locale.ROOT);
        if (!NoticeTypeEnum.valid(safeType)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Invalid notice type");
        }
        Set<String> roles = principal.getRoleCodes() == null ? Set.of() : principal.getRoleCodes();
        if (!principal.isSuperAdmin()
            && NoticeTypeEnum.PROPERTY.getCode().equals(safeType)
            && !roles.contains(RolePolicy.PROPERTY_ADMIN_ROLE_CODE)) {
            throw new BizException(ErrorCode.FORBIDDEN, "Only property admin can publish property notice");
        }
        return safeType;
    }

    private void normalizeManageTypeFilter(NoticePageQuery query) {
        if (query.getNoticeType() != null && !query.getNoticeType().isBlank()) {
            query.setNoticeType(query.getNoticeType().trim().toUpperCase(java.util.Locale.ROOT));
        }
    }

    private boolean isVisibleToOrg(Long noticeId, Long orgId, String ancestorPath) {
        List<BizNoticeScope> scopes = bizNoticeScopeMapper.selectByNoticeId(noticeId);
        for (BizNoticeScope scope : scopes) {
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

    private boolean isManageScopeReadable(Long noticeId, DataScopeResult dataScope) {
        if (dataScope.isAllAccess()) {
            return true;
        }
        Set<Long> readableOrgIds = dataScope.getSafeOrgIds();
        if (CollectionUtils.isEmpty(readableOrgIds)) {
            return false;
        }
        List<BizNoticeScope> scopes = bizNoticeScopeMapper.selectByNoticeId(noticeId);
        for (BizNoticeScope scope : scopes) {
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

    private boolean isVisibleToPropertyCompanyScope(BizNoticeScope scope, Long orgId) {
        return DataScopeTypeEnum.PROPERTY_COMPANY.getCode().equalsIgnoreCase(scope.getScopeType())
            && scope.getScopeRefId() != null
            && orgId != null
            && bizComplexPropertyRelMapper.countActiveByPropertyAndComplex(scope.getScopeRefId(), orgId) > 0;
    }

    private Map<Long, BizNoticeRead> queryReadMap(Long userId, List<BizNotice> notices) {
        if (CollectionUtils.isEmpty(notices)) {
            return Map.of();
        }
        List<Long> noticeIds = notices.stream().map(BizNotice::getId).toList();
        List<BizNoticeRead> reads = bizNoticeReadMapper.selectByNoticeIdsAndUser(noticeIds, userId);
        if (CollectionUtils.isEmpty(reads)) {
            return Map.of();
        }
        Map<Long, BizNoticeRead> readMap = new HashMap<>();
        for (BizNoticeRead read : reads) {
            readMap.putIfAbsent(read.getNoticeId(), read);
        }
        return readMap;
    }

    private NoticeVO withReadState(NoticeVO noticeVO, BizNoticeRead read) {
        noticeVO.setReadFlag(read != null);
        noticeVO.setReadTime(read == null ? null : read.getReadTime());
        return noticeVO;
    }

    private NoticeVO withReadStats(NoticeVO noticeVO, Long noticeId) {
        NoticeReadStatsVO stats = buildReadStats(noticeId);
        noticeVO.setReadCount(stats.getReadCount());
        noticeVO.setVisibleUserCount(stats.getVisibleUserCount());
        noticeVO.setUnreadCount(stats.getUnreadCount());
        return noticeVO;
    }

    private NoticeReadStatsVO buildReadStats(Long noticeId) {
        long readCount = bizNoticeReadMapper.countReadByNotice(noticeId);
        long visibleUserCount = bizNoticeReadMapper.countVisibleUsersByNotice(noticeId);
        return NoticeReadStatsVO.builder()
            .noticeId(noticeId)
            .readCount(readCount)
            .visibleUserCount(visibleUserCount)
            .unreadCount(Math.max(0L, visibleUserCount - readCount))
            .build();
    }

    private String buildNoticeNotificationContent(BizNotice notice) {
        String content = notice.getContent();
        if (content == null || content.isBlank()) {
            return "请查看公告详情。";
        }
        String normalized = content.replaceAll("\\s+", " ").trim();
        if (normalized.length() <= 120) {
            return normalized;
        }
        return normalized.substring(0, 120) + "...";
    }

    private NoticeDisplayContext buildNoticeDisplayContext(List<BizNotice> notices) {
        if (CollectionUtils.isEmpty(notices)) {
            return new NoticeDisplayContext(Map.of(), Map.of());
        }
        Set<Long> orgIds = new LinkedHashSet<>();
        Set<Long> userIds = new LinkedHashSet<>();
        for (BizNotice notice : notices) {
            addIfPositive(orgIds, notice.getPublisherOrgId());
            addIfPositive(userIds, notice.getCreateBy());
            addIfPositive(userIds, notice.getUpdateBy());
        }
        Map<Long, String> orgNameMap = buildOrgNameMap(orgIds);
        Map<Long, SysUser> userMap = userIds.isEmpty()
            ? Map.of()
            : sysUserMapper.selectByIds(userIds).stream().collect(java.util.stream.Collectors.toMap(SysUser::getId, item -> item));
        return new NoticeDisplayContext(orgNameMap, userMap);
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

    private NoticeVO toNoticeVO(BizNotice notice, NoticeDisplayContext context) {
        Set<NoticeScopeItem> scopeItems = bizNoticeScopeMapper.selectByNoticeId(notice.getId()).stream().map(scope -> {
            NoticeScopeItem item = new NoticeScopeItem();
            item.setScopeType(scope.getScopeType());
            item.setScopeRefId(scope.getScopeRefId());
            return item;
        }).collect(java.util.stream.Collectors.toSet());
        return NoticeVO.builder()
            .id(notice.getId())
            .noticeType(notice.getNoticeType())
            .title(notice.getTitle())
            .content(notice.getContent())
            .contentHtml(markdownRenderService.renderToHtml(notice.getContent()))
            .coverFileId(notice.getCoverFileId())
            .attachmentJson(notice.getAttachmentJson())
            .attachments(fileAttachmentService.listByAttachmentJson(notice.getAttachmentJson()))
            .status(notice.getStatus())
            .topFlag(notice.getTopFlag())
            .publisherOrgId(notice.getPublisherOrgId())
            .publisherOrgName(context.resolveOrgName(notice.getPublisherOrgId()))
            .publisherUserId(notice.getCreateBy())
            .publisherUserName(context.resolveUserName(notice.getCreateBy()))
            .updateBy(notice.getUpdateBy())
            .updateByName(context.resolveUserName(notice.getUpdateBy()))
            .publishTime(notice.getPublishTime())
            .createTime(notice.getCreateTime())
            .scopeItems(scopeItems)
            .build();
    }

    private record NoticeDisplayContext(Map<Long, String> orgNameMap, Map<Long, SysUser> userMap) {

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
