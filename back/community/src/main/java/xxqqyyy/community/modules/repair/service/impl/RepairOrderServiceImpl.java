package xxqqyyy.community.modules.repair.service.impl;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import xxqqyyy.community.common.api.PageResult;
import xxqqyyy.community.common.enums.ErrorCode;
import xxqqyyy.community.common.exception.BizException;
import xxqqyyy.community.modules.file.service.FileAttachmentService;
import xxqqyyy.community.modules.file.service.FileBindingService;
import xxqqyyy.community.modules.file.vo.FileAttachmentVO;
import xxqqyyy.community.modules.org.entity.BizComplexPropertyRel;
import xxqqyyy.community.modules.org.entity.SysOrg;
import xxqqyyy.community.modules.org.enums.OrgTypeEnum;
import xxqqyyy.community.modules.org.mapper.BizComplexPropertyRelMapper;
import xxqqyyy.community.modules.org.mapper.SysOrgMapper;
import xxqqyyy.community.modules.repair.config.RepairAutoCloseProperties;
import xxqqyyy.community.modules.repair.config.RepairSlaProperties;
import xxqqyyy.community.modules.repair.dto.RepairAcceptRequest;
import xxqqyyy.community.modules.repair.dto.RepairAssignRequest;
import xxqqyyy.community.modules.repair.dto.RepairCloseRequest;
import xxqqyyy.community.modules.repair.dto.RepairConfirmRequest;
import xxqqyyy.community.modules.repair.dto.RepairCreateRequest;
import xxqqyyy.community.modules.repair.dto.RepairEvaluateRequest;
import xxqqyyy.community.modules.repair.dto.RepairPageQuery;
import xxqqyyy.community.modules.repair.dto.RepairProcessRequest;
import xxqqyyy.community.modules.repair.dto.RepairRejectRequest;
import xxqqyyy.community.modules.repair.dto.RepairReopenRequest;
import xxqqyyy.community.modules.repair.dto.RepairSubmitRequest;
import xxqqyyy.community.modules.repair.dto.RepairTakeRequest;
import xxqqyyy.community.modules.repair.dto.RepairUrgeRequest;
import xxqqyyy.community.modules.repair.entity.BizRepairAttachment;
import xxqqyyy.community.modules.repair.entity.BizRepairOrder;
import xxqqyyy.community.modules.repair.entity.BizRepairOrderLog;
import xxqqyyy.community.modules.repair.enums.RepairAttachmentTypeEnum;
import xxqqyyy.community.modules.repair.enums.RepairOperationTypeEnum;
import xxqqyyy.community.modules.repair.enums.RepairStatusEnum;
import xxqqyyy.community.modules.repair.mapper.BizRepairAttachmentMapper;
import xxqqyyy.community.modules.repair.mapper.BizRepairOrderLogMapper;
import xxqqyyy.community.modules.repair.mapper.BizRepairOrderMapper;
import xxqqyyy.community.modules.repair.service.RepairOrderService;
import xxqqyyy.community.modules.repair.service.RepairStateMachine;
import xxqqyyy.community.modules.repair.vo.RepairAssignCandidatesVO;
import xxqqyyy.community.modules.repair.vo.RepairAssignRoleVO;
import xxqqyyy.community.modules.repair.vo.RepairAssignUserVO;
import xxqqyyy.community.modules.repair.vo.RepairActionStateVO;
import xxqqyyy.community.modules.repair.vo.RepairAttachmentVO;
import xxqqyyy.community.modules.repair.vo.RepairOrderLogVO;
import xxqqyyy.community.modules.repair.vo.RepairOrderVO;
import xxqqyyy.community.modules.notification.service.NotificationService;
import xxqqyyy.community.modules.system.dto.UserPageQuery;
import xxqqyyy.community.modules.system.entity.SysRole;
import xxqqyyy.community.modules.system.entity.SysUser;
import xxqqyyy.community.modules.system.entity.SysUserRole;
import xxqqyyy.community.modules.system.enums.UserStatusEnum;
import xxqqyyy.community.modules.system.mapper.SysRoleMapper;
import xxqqyyy.community.modules.system.mapper.SysUserMapper;
import xxqqyyy.community.modules.system.mapper.SysUserRoleMapper;
import xxqqyyy.community.modules.system.model.DataScopeResult;
import xxqqyyy.community.modules.system.model.RolePolicy;
import xxqqyyy.community.modules.system.service.DataScopeService;
import xxqqyyy.community.security.SecurityContextHelper;
import xxqqyyy.community.security.model.LoginPrincipal;

/**
 * 报修工单服务实现。
 *
 * @author xqy
 * @since 1.0.0
 */
@Service
@RequiredArgsConstructor
public class RepairOrderServiceImpl implements RepairOrderService {

    private static final DateTimeFormatter ORDER_NO_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");
    private static final long ROLE_FETCH_PAGE_SIZE = 200L;
    private static final long USER_FETCH_PAGE_SIZE = 100L;
    private static final String REASON_PERMISSION = "permission";
    private static final String REASON_STATUS = "status";
    private static final String REASON_ACTOR = "actor";
    private static final String REASON_BUSINESS = "business";
    private static final String SLA_NORMAL = "NORMAL";
    private static final String SLA_WARNING = "WARNING";
    private static final String SLA_OVERDUE = "OVERDUE";
    private static final String SLA_DONE = "DONE";

    private static final List<RepairActionDefinition> ACTION_DEFINITIONS = List.of(
        new RepairActionDefinition("accept", "受理", "repair:accept", Set.of(RepairStatusEnum.PENDING_ACCEPT), RepairActorRule.ANY),
        new RepairActionDefinition("reject", "驳回", "repair:reject", Set.of(RepairStatusEnum.PENDING_ACCEPT), RepairActorRule.ANY),
        new RepairActionDefinition("assign", "转派", "repair:assign", Set.of(RepairStatusEnum.ACCEPTED), RepairActorRule.ANY),
        new RepairActionDefinition("take", "接单", "repair:take", Set.of(RepairStatusEnum.ASSIGNED), RepairActorRule.MAINTAINER),
        new RepairActionDefinition("process", "处理", "repair:process", Set.of(RepairStatusEnum.PROCESSING), RepairActorRule.MAINTAINER),
        new RepairActionDefinition("submit", "提交验收", "repair:submit", Set.of(RepairStatusEnum.PROCESSING), RepairActorRule.MAINTAINER),
        new RepairActionDefinition("confirm", "确认完成", "repair:confirm", Set.of(RepairStatusEnum.WAIT_CONFIRM), RepairActorRule.RESIDENT),
        new RepairActionDefinition(
            "reopen",
            "重开工单",
            "repair:reopen",
            Set.of(RepairStatusEnum.WAIT_CONFIRM, RepairStatusEnum.DONE, RepairStatusEnum.CLOSED),
            RepairActorRule.RESIDENT
        ),
        new RepairActionDefinition("evaluate", "评价服务", "repair:evaluate", Set.of(RepairStatusEnum.DONE), RepairActorRule.RESIDENT),
        new RepairActionDefinition(
            "urge",
            "催单",
            "repair:urge",
            Set.of(
                RepairStatusEnum.PENDING_ACCEPT,
                RepairStatusEnum.ACCEPTED,
                RepairStatusEnum.ASSIGNED,
                RepairStatusEnum.PROCESSING,
                RepairStatusEnum.WAIT_CONFIRM
            ),
            RepairActorRule.RESIDENT
        ),
        new RepairActionDefinition("close", "关闭工单", "repair:close", Set.of(RepairStatusEnum.DONE), RepairActorRule.ANY)
    );

    private final BizRepairOrderMapper bizRepairOrderMapper;
    private final BizRepairOrderLogMapper bizRepairOrderLogMapper;
    private final BizRepairAttachmentMapper bizRepairAttachmentMapper;
    private final BizComplexPropertyRelMapper bizComplexPropertyRelMapper;
    private final SysOrgMapper sysOrgMapper;
    private final SysRoleMapper sysRoleMapper;
    private final SysUserMapper sysUserMapper;
    private final SysUserRoleMapper sysUserRoleMapper;
    private final FileAttachmentService fileAttachmentService;
    private final FileBindingService fileBindingService;
    private final DataScopeService dataScopeService;
    private final RepairAutoCloseProperties autoCloseProperties;
    private final RepairSlaProperties slaProperties;
    private final NotificationService notificationService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void create(RepairCreateRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        SysOrg complexOrg = requireComplexOrg(request.getComplexOrgId());
        assertCreateOrgAccess(principal, complexOrg.getId());
        Long propertyCompanyOrgId = resolvePropertyCompanyOrgId(request.getPropertyCompanyOrgId(), complexOrg.getId());

        BizRepairOrder order = new BizRepairOrder();
        order.setOrderNo(generateOrderNo(principal.getUserId()));
        order.setTitle(request.getTitle());
        order.setDescription(request.getDescription());
        order.setContactPhone(request.getContactPhone());
        order.setRepairAddress(request.getRepairAddress());
        order.setEmergencyLevel(request.getEmergencyLevel());
        order.setExpectHandleTime(request.getExpectHandleTime());
        order.setStatus(RepairStatusEnum.PENDING_ACCEPT.getCode());
        applyInitialSla(order, LocalDateTime.now());
        order.setCommunityOrgId(resolveCommunityOrgId(complexOrg));
        order.setComplexOrgId(complexOrg.getId());
        order.setPropertyCompanyOrgId(propertyCompanyOrgId);
        order.setResidentUserId(principal.getUserId());
        order.setUrgeCount(0);
        order.setCreateBy(principal.getUserId());
        order.setUpdateBy(principal.getUserId());
        bizRepairOrderMapper.insert(order);

        saveAttachments(order.getId(), request.getAttachmentFileIds(), RepairAttachmentTypeEnum.REPORT, principal.getUserId());
        appendLog(
            order.getId(),
            null,
            RepairStatusEnum.PENDING_ACCEPT.getCode(),
            RepairOperationTypeEnum.CREATE,
            "居民发起报修",
            principal.getUserId()
        );
        sendRepairManagerNotification(
            order,
            "新报修工单：" + order.getOrderNo(),
            "居民提交了报修「" + order.getTitle() + "」，请及时受理。",
            principal.getUserId()
        );
    }

    @Override
    public PageResult<RepairOrderVO> myPage(RepairPageQuery query) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        long total = bizRepairOrderMapper.countMyPage(query, principal.getUserId());
        if (total == 0) {
            return PageResult.empty(query.getCurrent(), query.getSize());
        }
        long offset = (query.getCurrent() - 1) * query.getSize();
        List<BizRepairOrder> orders = bizRepairOrderMapper.selectMyPage(query, principal.getUserId(), offset, query.getSize());
        List<RepairOrderVO> records = toOrderVOList(orders, false, principal);
        return PageResult.<RepairOrderVO>builder()
            .records(records)
            .total(total)
            .current(query.getCurrent())
            .size(query.getSize())
            .build();
    }

    @Override
    public RepairOrderVO myDetail(Long orderId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizRepairOrder order = requireOrder(orderId);
        assertOwner(order, principal.getUserId());
        return toOrderVO(order, true, buildOrderDisplayContext(List.of(order)), principal);
    }

    @Override
    public PageResult<RepairOrderVO> managePage(RepairPageQuery query) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        if (isMaintainerOnly(principal)) {
            query.setMaintainerUserId(principal.getUserId());
        }
        DataScopeResult scope = dataScopeService.resolveByUserId(principal.getUserId());
        long total = bizRepairOrderMapper.countManagePage(query, scope.isAllAccess(), scope.getSafeOrgIds());
        if (total == 0) {
            return PageResult.empty(query.getCurrent(), query.getSize());
        }
        long offset = (query.getCurrent() - 1) * query.getSize();
        List<BizRepairOrder> orders = bizRepairOrderMapper.selectManagePage(
            query,
            scope.isAllAccess(),
            scope.getSafeOrgIds(),
            offset,
            query.getSize()
        );
        List<RepairOrderVO> records = toOrderVOList(orders, false, principal);

        return PageResult.<RepairOrderVO>builder()
            .records(records)
            .total(total)
            .current(query.getCurrent())
            .size(query.getSize())
            .build();
    }

    @Override
    public RepairOrderVO manageDetail(Long orderId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizRepairOrder order = requireOrder(orderId);
        assertManageAccess(order, principal.getUserId());
        return toOrderVO(order, true, buildOrderDisplayContext(List.of(order)), principal);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void accept(Long orderId, RepairAcceptRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        assertPropertyRepairManager(principal);
        BizRepairOrder order = requireOrder(orderId);
        assertManageAccess(order, principal.getUserId());
        RepairStatusEnum current = requireStatus(order);
        RepairStateMachine.assertCanAccept(current);

        order.setStatus(RepairStatusEnum.ACCEPTED.getCode());
        order.setAcceptUserId(principal.getUserId());
        order.setAcceptedTime(LocalDateTime.now());
        order.setAssignDeadline(order.getAcceptedTime().plusMinutes(resolveAssignMinutes(order.getEmergencyLevel())));
        order.setSlaStatus(SLA_NORMAL);
        order.setSlaOverdueFlag(0);
        order.setUpdateBy(principal.getUserId());
        bizRepairOrderMapper.updateSelective(order);

        appendLog(
            orderId,
            current.getCode(),
            RepairStatusEnum.ACCEPTED.getCode(),
            RepairOperationTypeEnum.ACCEPT,
            defaultRemark(request == null ? null : request.getRemark(), "受理工单"),
            principal.getUserId()
        );
        sendRepairResidentNotification(order, "报修已受理：" + order.getOrderNo(), "您的报修已被物业受理。", principal.getUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reject(Long orderId, RepairRejectRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        assertPropertyRepairManager(principal);
        BizRepairOrder order = requireOrder(orderId);
        assertManageAccess(order, principal.getUserId());
        RepairStatusEnum current = requireStatus(order);
        RepairStateMachine.assertCanReject(current);

        order.setStatus(RepairStatusEnum.REJECTED.getCode());
        order.setRejectReason(request.getReason());
        order.setAcceptUserId(principal.getUserId());
        order.setSlaStatus(SLA_DONE);
        order.setSlaOverdueFlag(0);
        order.setUpdateBy(principal.getUserId());
        bizRepairOrderMapper.updateSelective(order);

        appendLog(
            orderId,
            current.getCode(),
            RepairStatusEnum.REJECTED.getCode(),
            RepairOperationTypeEnum.REJECT,
            request.getReason(),
            principal.getUserId()
        );
        sendRepairResidentNotification(order, "报修已驳回：" + order.getOrderNo(), request.getReason(), principal.getUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assign(Long orderId, RepairAssignRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        assertPropertyRepairManager(principal);
        BizRepairOrder order = requireOrder(orderId);
        assertManageAccess(order, principal.getUserId());
        RepairStatusEnum current = requireStatus(order);
        RepairStateMachine.assertCanAssign(current);

        SysUser maintainer = requireEnabledUser(request.getMaintainerUserId());
        assertMaintainerAssignable(maintainer);
        dataScopeService.assertOrgAccessible(principal.getUserId(), maintainer.getOrgId());

        order.setStatus(RepairStatusEnum.ASSIGNED.getCode());
        order.setAssignUserId(principal.getUserId());
        order.setMaintainerUserId(request.getMaintainerUserId());
        order.setAssignedTime(LocalDateTime.now());
        if (order.getFinishDeadline() == null) {
            order.setFinishDeadline(resolveFinishDeadline(order, order.getAssignedTime()));
        }
        order.setSlaStatus(SLA_NORMAL);
        order.setSlaOverdueFlag(0);
        order.setUpdateBy(principal.getUserId());
        bizRepairOrderMapper.updateSelective(order);

        appendLog(
            orderId,
            current.getCode(),
            RepairStatusEnum.ASSIGNED.getCode(),
            RepairOperationTypeEnum.ASSIGN,
            defaultRemark(request.getRemark(), "分派给 " + resolveDisplayName(maintainer)),
            principal.getUserId()
        );
        sendRepairResidentNotification(order, "报修已转派：" + order.getOrderNo(), "工单已转派给维修人员处理。", principal.getUserId());
        notificationService.sendToUser(
            order.getMaintainerUserId(),
            "待处理工单：" + order.getOrderNo(),
            "您收到新的维修工单「" + order.getTitle() + "」。",
            "REPAIR",
            order.getId(),
            "/dashboard/repair",
            principal.getUserId()
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void take(Long orderId, RepairTakeRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizRepairOrder order = requireOrder(orderId);
        RepairStatusEnum current = requireStatus(order);
        RepairStateMachine.assertCanTake(current);
        assertMaintainer(order, principal.getUserId());

        order.setStatus(RepairStatusEnum.PROCESSING.getCode());
        order.setProcessingTime(LocalDateTime.now());
        order.setUpdateBy(principal.getUserId());
        bizRepairOrderMapper.updateSelective(order);

        appendLog(
            orderId,
            current.getCode(),
            RepairStatusEnum.PROCESSING.getCode(),
            RepairOperationTypeEnum.TAKE,
            defaultRemark(request == null ? null : request.getRemark(), "维修员已接单"),
            principal.getUserId()
        );
        sendRepairResidentNotification(order, "维修员已接单：" + order.getOrderNo(), "维修员已接单并开始处理。", principal.getUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void process(Long orderId, RepairProcessRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizRepairOrder order = requireOrder(orderId);
        RepairStatusEnum current = requireStatus(order);
        RepairStateMachine.assertCanProcess(current);
        assertMaintainer(order, principal.getUserId());

        order.setProcessDesc(request.getProcessDesc());
        order.setProcessingTime(LocalDateTime.now());
        order.setUpdateBy(principal.getUserId());
        bizRepairOrderMapper.updateSelective(order);

        saveAttachments(orderId, request.getAttachmentFileIds(), RepairAttachmentTypeEnum.PROCESS, principal.getUserId());
        appendLog(orderId, current.getCode(), current.getCode(), RepairOperationTypeEnum.PROCESS, request.getProcessDesc(), principal.getUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submit(Long orderId, RepairSubmitRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizRepairOrder order = requireOrder(orderId);
        RepairStatusEnum current = requireStatus(order);
        RepairStateMachine.assertCanSubmit(current);
        assertMaintainer(order, principal.getUserId());

        order.setStatus(RepairStatusEnum.WAIT_CONFIRM.getCode());
        order.setFinishDesc(request.getFinishDesc());
        order.setFinishTime(LocalDateTime.now());
        order.setSlaStatus(SLA_DONE);
        order.setSlaOverdueFlag(0);
        order.setUpdateBy(principal.getUserId());
        bizRepairOrderMapper.updateSelective(order);

        saveAttachments(orderId, request.getAttachmentFileIds(), RepairAttachmentTypeEnum.RESULT, principal.getUserId());
        appendLog(
            orderId,
            current.getCode(),
            RepairStatusEnum.WAIT_CONFIRM.getCode(),
            RepairOperationTypeEnum.SUBMIT,
            request.getFinishDesc(),
            principal.getUserId()
        );
        sendRepairResidentNotification(order, "报修待确认：" + order.getOrderNo(), "维修员已提交处理结果，请确认是否解决。", principal.getUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirm(Long orderId, RepairConfirmRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizRepairOrder order = requireOrder(orderId);
        assertOwner(order, principal.getUserId());
        RepairStatusEnum current = requireStatus(order);
        RepairStateMachine.assertCanConfirm(current);

        order.setStatus(RepairStatusEnum.DONE.getCode());
        order.setConfirmTime(LocalDateTime.now());
        order.setSlaStatus(SLA_DONE);
        order.setSlaOverdueFlag(0);
        order.setUpdateBy(principal.getUserId());
        bizRepairOrderMapper.updateSelective(order);

        appendLog(
            orderId,
            current.getCode(),
            RepairStatusEnum.DONE.getCode(),
            RepairOperationTypeEnum.CONFIRM,
            defaultRemark(request == null ? null : request.getRemark(), "居民确认已解决"),
            principal.getUserId()
        );
        sendRepairManagerNotification(order, "居民已确认：" + order.getOrderNo(), "居民确认该报修已解决。", principal.getUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reopen(Long orderId, RepairReopenRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizRepairOrder order = requireOrder(orderId);
        assertOwner(order, principal.getUserId());
        RepairStatusEnum current = requireStatus(order);
        RepairStateMachine.assertCanReopen(current);

        order.setStatus(RepairStatusEnum.PENDING_ACCEPT.getCode());
        order.setResidentFeedback(request.getFeedback());
        order.setAcceptUserId(null);
        order.setAssignUserId(null);
        order.setMaintainerUserId(null);
        order.setAcceptedTime(null);
        order.setAssignedTime(null);
        order.setProcessingTime(null);
        order.setFinishTime(null);
        order.setConfirmTime(null);
        order.setClosedTime(null);
        order.setRejectReason(null);
        order.setEvaluateScore(null);
        order.setEvaluateContent(null);
        applyInitialSla(order, LocalDateTime.now());
        order.setUpdateBy(principal.getUserId());
        bizRepairOrderMapper.updateSelective(order);

        saveAttachments(orderId, request.getAttachmentFileIds(), RepairAttachmentTypeEnum.FEEDBACK, principal.getUserId());
        appendLog(
            orderId,
            current.getCode(),
            RepairStatusEnum.REOPENED.getCode(),
            RepairOperationTypeEnum.REOPEN,
            request.getFeedback(),
            principal.getUserId()
        );
        appendLog(
            orderId,
            RepairStatusEnum.REOPENED.getCode(),
            RepairStatusEnum.PENDING_ACCEPT.getCode(),
            RepairOperationTypeEnum.REOPEN,
            "工单已回到待受理",
            principal.getUserId()
        );
        sendRepairManagerNotification(order, "报修重新打开：" + order.getOrderNo(), request.getFeedback(), principal.getUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void evaluate(Long orderId, RepairEvaluateRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizRepairOrder order = requireOrder(orderId);
        assertOwner(order, principal.getUserId());
        RepairStatusEnum current = requireStatus(order);
        RepairStateMachine.assertCanEvaluate(current);

        LocalDateTime now = LocalDateTime.now();
        order.setEvaluateScore(request.getScore());
        order.setEvaluateContent(request.getContent());
        order.setStatus(RepairStatusEnum.CLOSED.getCode());
        order.setClosedTime(now);
        order.setSlaStatus(SLA_DONE);
        order.setSlaOverdueFlag(0);
        order.setUpdateBy(principal.getUserId());
        bizRepairOrderMapper.updateSelective(order);

        appendLog(
            orderId,
            current.getCode(),
            current.getCode(),
            RepairOperationTypeEnum.EVALUATE,
            "评分: " + request.getScore(),
            principal.getUserId()
        );
        appendLog(
            orderId,
            current.getCode(),
            RepairStatusEnum.CLOSED.getCode(),
            RepairOperationTypeEnum.EVALUATE_CLOSE,
            "评价后自动关闭工单",
            principal.getUserId()
        );
        sendRepairManagerNotification(order, "居民已评价：" + order.getOrderNo(), "评分：" + request.getScore(), principal.getUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void urge(Long orderId, RepairUrgeRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizRepairOrder order = requireOrder(orderId);
        assertOwner(order, principal.getUserId());
        RepairStatusEnum current = requireStatus(order);
        RepairStateMachine.assertCanUrge(current);

        int currentUrgeCount = order.getUrgeCount() == null ? 0 : order.getUrgeCount();
        order.setUrgeCount(currentUrgeCount + 1);
        order.setLastUrgeTime(LocalDateTime.now());
        order.setUpdateBy(principal.getUserId());
        bizRepairOrderMapper.updateSelective(order);

        appendLog(orderId, current.getCode(), current.getCode(), RepairOperationTypeEnum.URGE, request.getContent(), principal.getUserId());
        sendRepairManagerNotification(order, "居民催单：" + order.getOrderNo(), defaultRemark(request.getContent(), "居民催促尽快处理。"), principal.getUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void close(Long orderId, RepairCloseRequest request) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        assertPropertyRepairManager(principal);
        BizRepairOrder order = requireOrder(orderId);
        assertManageAccess(order, principal.getUserId());
        RepairStatusEnum current = requireStatus(order);
        RepairStateMachine.assertCanClose(current);

        order.setStatus(RepairStatusEnum.CLOSED.getCode());
        order.setClosedTime(LocalDateTime.now());
        order.setSlaStatus(SLA_DONE);
        order.setSlaOverdueFlag(0);
        order.setUpdateBy(principal.getUserId());
        bizRepairOrderMapper.updateSelective(order);

        appendLog(
            orderId,
            current.getCode(),
            RepairStatusEnum.CLOSED.getCode(),
            RepairOperationTypeEnum.CLOSE,
            defaultRemark(request == null ? null : request.getRemark(), "工单关闭"),
            principal.getUserId()
        );
        sendRepairResidentNotification(order, "报修已关闭：" + order.getOrderNo(), "您的报修工单已关闭。", principal.getUserId());
    }

    @Override
    public RepairAssignCandidatesVO assignCandidates(Long orderId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        assertPropertyRepairManager(principal);
        BizRepairOrder order = requireOrder(orderId);
        assertManageAccess(order, principal.getUserId());

        List<SysRole> allEnabledRoles = loadAllEnabledRoles();
        if (CollectionUtils.isEmpty(allEnabledRoles)) {
            return RepairAssignCandidatesVO.builder().roles(List.of()).users(List.of()).build();
        }

        Set<Long> myRoleIds = new HashSet<>(sysRoleMapper.selectRoleIdsByUserId(principal.getUserId()));
        if (CollectionUtils.isEmpty(myRoleIds)) {
            return RepairAssignCandidatesVO.builder().roles(List.of()).users(List.of()).build();
        }

        Set<Long> descendantRoleIds = collectDescendantRoleIds(allEnabledRoles, myRoleIds);
        allEnabledRoles.stream()
            .filter(role -> RolePolicy.isMaintainerRole(role.getRoleCode()))
            .map(SysRole::getId)
            .forEach(descendantRoleIds::add);
        if (CollectionUtils.isEmpty(descendantRoleIds)) {
            return RepairAssignCandidatesVO.builder().roles(List.of()).users(List.of()).build();
        }

        Map<Long, SysRole> roleMap = allEnabledRoles.stream().collect(Collectors.toMap(SysRole::getId, item -> item));
        List<RepairAssignRoleVO> roleCandidates = allEnabledRoles.stream()
            .filter(role -> descendantRoleIds.contains(role.getId()))
            .sorted((a, b) -> {
                int sortCompare = Integer.compare(safeSort(a.getSort()), safeSort(b.getSort()));
                if (sortCompare != 0) {
                    return sortCompare;
                }
                return Long.compare(a.getId(), b.getId());
            })
            .map(role -> RepairAssignRoleVO.builder()
                .id(role.getId())
                .roleCode(role.getRoleCode())
                .roleName(role.getRoleName())
                .status(role.getStatus())
                .parentRoleId(role.getParentRoleId())
                .sort(safeSort(role.getSort()))
                .depth(calculateRoleDepth(role, myRoleIds, roleMap))
                .pathText(buildRolePathText(role, roleMap))
                .build())
            .toList();

        DataScopeResult scope = dataScopeService.resolveByUserId(principal.getUserId());
        List<SysUser> enabledUsers = loadEnabledUsersInScope(scope);
        Set<Long> userOrgIds = new LinkedHashSet<>();
        enabledUsers.forEach(user -> addIfPositive(userOrgIds, user.getOrgId()));
        Map<Long, String> orgNameMap = buildOrgNameMap(userOrgIds);
        Map<Long, Set<Long>> userRoleIdMap = buildUserRoleIdMap(enabledUsers.stream().map(SysUser::getId).collect(Collectors.toSet()));
        List<RepairAssignUserVO> userCandidates = new ArrayList<>();
        for (SysUser user : enabledUsers) {
            Set<Long> userRoleIds = new HashSet<>(userRoleIdMap.getOrDefault(user.getId(), Set.of()));
            userRoleIds.retainAll(descendantRoleIds);
            if (userRoleIds.isEmpty()) {
                continue;
            }
            Set<String> roleNames = userRoleIds.stream()
                .map(roleMap::get)
                .filter(java.util.Objects::nonNull)
                .map(SysRole::getRoleName)
                .collect(Collectors.toCollection(LinkedHashSet::new));
            String rolePathText = userRoleIds.stream()
                .map(roleMap::get)
                .filter(java.util.Objects::nonNull)
                .map(candidateRole -> buildRolePathText(candidateRole, roleMap))
                .filter(StringUtils::isNotBlank)
                .distinct()
                .collect(Collectors.joining("；"));
            userCandidates.add(RepairAssignUserVO.builder()
                .id(user.getId())
                .username(user.getUsername())
                .nickname(user.getNickname())
                .status(user.getStatus())
                .orgId(user.getOrgId())
                .roleIds(userRoleIds)
                .displayName(resolveDisplayName(user))
                .orgName(resolveOrgName(user.getOrgId(), orgNameMap))
                .roleNames(roleNames)
                .rolePathText(rolePathText)
                .build());
        }

        return RepairAssignCandidatesVO.builder()
            .roles(roleCandidates)
            .users(userCandidates)
            .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void autoCloseTimeoutOrders() {
        int batchSize = Math.max(1, autoCloseProperties.getBatchSize());
        int timeoutDays = Math.max(1, autoCloseProperties.getTimeoutDays());
        LocalDateTime cutoffTime = LocalDateTime.now().minusDays(timeoutDays);

        List<BizRepairOrder> candidates = bizRepairOrderMapper.selectAutoCloseCandidates(cutoffTime, batchSize);
        if (CollectionUtils.isEmpty(candidates)) {
            return;
        }

        for (BizRepairOrder order : candidates) {
            if (order == null || order.getId() == null) {
                continue;
            }
            if (RepairStatusEnum.fromCode(order.getStatus()) != RepairStatusEnum.DONE) {
                continue;
            }
            closeBySystem(order, "已完成超过" + timeoutDays + "天未评价，系统自动关闭");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void scanAndNotifySlaWarnings() {
        int batchSize = Math.max(1, slaProperties.getBatchSize());
        int warningBeforeMinutes = Math.max(1, slaProperties.getWarningBeforeMinutes());
        List<BizRepairOrder> candidates = bizRepairOrderMapper.selectSlaWatchCandidates(batchSize);
        if (CollectionUtils.isEmpty(candidates)) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        for (BizRepairOrder order : candidates) {
            RepairStatusEnum status = RepairStatusEnum.fromCode(order.getStatus());
            if (status == null) {
                continue;
            }
            LocalDateTime deadline = resolveActiveSlaDeadline(order, status);
            if (deadline == null) {
                continue;
            }

            String nextSlaStatus = resolveSlaStatus(deadline, now, warningBeforeMinutes);
            int overdueFlag = SLA_OVERDUE.equals(nextSlaStatus) ? 1 : 0;
            if (nextSlaStatus.equals(order.getSlaStatus()) && overdueFlag == safeOverdueFlag(order.getSlaOverdueFlag())) {
                continue;
            }

            LocalDateTime warningTime = SLA_NORMAL.equals(nextSlaStatus) ? null : now;
            bizRepairOrderMapper.updateSlaState(order.getId(), nextSlaStatus, overdueFlag, warningTime, 0L);
            if (SLA_WARNING.equals(nextSlaStatus) || SLA_OVERDUE.equals(nextSlaStatus)) {
                sendRepairSlaNotification(order, nextSlaStatus, deadline);
            }
        }
    }

    @Override
    public List<RepairOrderLogVO> flowLogs(Long orderId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        BizRepairOrder order = requireOrder(orderId);
        if (!principal.getUserId().equals(order.getResidentUserId())) {
            assertManageAccess(order, principal.getUserId());
        }
        List<BizRepairOrderLog> flowLogs = bizRepairOrderLogMapper.selectByRepairOrderId(orderId);
        if (CollectionUtils.isEmpty(flowLogs)) {
            return List.of();
        }

        Set<Long> operatorUserIds = flowLogs.stream()
            .map(BizRepairOrderLog::getOperatorUserId)
            .filter(userId -> userId != null && userId > 0)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, SysUser> operatorUserMap = operatorUserIds.isEmpty()
            ? Map.of()
            : sysUserMapper.selectByIdsIncludeDeleted(operatorUserIds).stream()
                .collect(Collectors.toMap(SysUser::getId, item -> item, (a, b) -> a));

        Map<Long, Set<Long>> userRoleIdMap = buildUserRoleIdMap(operatorUserIds);
        Set<Long> roleIds = userRoleIdMap.values().stream()
            .flatMap(Collection::stream)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, SysRole> roleMap = roleIds.isEmpty()
            ? Map.of()
            : sysRoleMapper.selectByIds(roleIds).stream().collect(Collectors.toMap(SysRole::getId, item -> item));

        return flowLogs.stream().map(log -> {
            Long operatorUserId = log.getOperatorUserId();
            SysUser operator = operatorUserMap.get(operatorUserId);
            String operatorName = resolveOperatorName(operatorUserId, operator);
            List<String> roleNames = resolveOperatorRoleNames(operatorUserId, userRoleIdMap, roleMap);
            String operatorDisplayName = resolveOperatorDisplayName(operatorUserId, operatorName, roleNames);

            return RepairOrderLogVO.builder()
                .id(log.getId())
                .repairOrderId(log.getRepairOrderId())
                .fromStatus(log.getFromStatus())
                .toStatus(log.getToStatus())
                .operationType(log.getOperationType())
                .operatorUserId(operatorUserId)
                .operatorName(operatorName)
                .operatorRoleNames(roleNames)
                .operatorDisplayName(operatorDisplayName)
                .operationRemark(log.getOperationRemark())
                .operationTime(log.getOperationTime())
                .build();
        }).toList();
    }

    private List<SysRole> loadAllEnabledRoles() {
        long total = sysRoleMapper.countPage(null);
        if (total <= 0) {
            return List.of();
        }

        List<SysRole> result = new ArrayList<>();
        long current = 1;
        while (result.size() < total) {
            long offset = (current - 1) * ROLE_FETCH_PAGE_SIZE;
            List<SysRole> records = sysRoleMapper.selectPage(null, offset, ROLE_FETCH_PAGE_SIZE);
            if (CollectionUtils.isEmpty(records)) {
                break;
            }
            result.addAll(records);
            current++;
        }
        return result.stream()
            .filter(role -> role.getStatus() != null && role.getStatus() == 1)
            .toList();
    }

    private Set<Long> collectDescendantRoleIds(List<SysRole> allRoles, Set<Long> seedRoleIds) {
        if (CollectionUtils.isEmpty(allRoles) || CollectionUtils.isEmpty(seedRoleIds)) {
            return Set.of();
        }

        Map<Long, List<SysRole>> childrenMap = new HashMap<>();
        for (SysRole role : allRoles) {
            if (role.getParentRoleId() == null) {
                continue;
            }
            childrenMap.computeIfAbsent(role.getParentRoleId(), key -> new ArrayList<>()).add(role);
        }
        for (List<SysRole> children : childrenMap.values()) {
            children.sort((a, b) -> {
                int sortCompare = Integer.compare(safeSort(a.getSort()), safeSort(b.getSort()));
                if (sortCompare != 0) {
                    return sortCompare;
                }
                return Long.compare(a.getId(), b.getId());
            });
        }

        Set<Long> visited = new HashSet<>();
        Set<Long> descendants = new LinkedHashSet<>();
        for (Long seedRoleId : seedRoleIds) {
            descendants.add(seedRoleId);
            collectDescendants(seedRoleId, childrenMap, visited, descendants);
        }
        return descendants;
    }

    private void collectDescendants(
        Long parentRoleId,
        Map<Long, List<SysRole>> childrenMap,
        Set<Long> visited,
        Set<Long> descendants
    ) {
        if (parentRoleId == null || visited.contains(parentRoleId)) {
            return;
        }
        visited.add(parentRoleId);
        List<SysRole> children = childrenMap.get(parentRoleId);
        if (CollectionUtils.isEmpty(children)) {
            return;
        }
        for (SysRole child : children) {
            descendants.add(child.getId());
            collectDescendants(child.getId(), childrenMap, visited, descendants);
        }
    }

    private List<SysUser> loadEnabledUsersInScope(DataScopeResult scope) {
        UserPageQuery query = new UserPageQuery();
        query.setCurrent(1);
        query.setSize(USER_FETCH_PAGE_SIZE);
        query.setStatus(UserStatusEnum.ENABLED.getCode());

        long total = sysUserMapper.countPage(query, scope.isAllAccess(), scope.getSafeOrgIds());
        if (total <= 0) {
            return List.of();
        }

        List<SysUser> users = new ArrayList<>();
        long current = 1;
        while (users.size() < total) {
            long offset = (current - 1) * USER_FETCH_PAGE_SIZE;
            List<SysUser> pageUsers = sysUserMapper.selectPage(
                query,
                scope.isAllAccess(),
                scope.getSafeOrgIds(),
                offset,
                USER_FETCH_PAGE_SIZE
            );
            if (CollectionUtils.isEmpty(pageUsers)) {
                break;
            }
            users.addAll(pageUsers);
            current++;
        }
        return users;
    }

    private int safeSort(Integer sort) {
        return sort == null ? 0 : sort;
    }

    private void applyInitialSla(BizRepairOrder order, LocalDateTime baseTime) {
        LocalDateTime start = baseTime == null ? LocalDateTime.now() : baseTime;
        order.setAcceptDeadline(start.plusMinutes(resolveAcceptMinutes(order.getEmergencyLevel())));
        order.setAssignDeadline(null);
        order.setFinishDeadline(resolveFinishDeadline(order, start));
        order.setSlaStatus(SLA_NORMAL);
        order.setSlaOverdueFlag(0);
        order.setSlaWarningTime(null);
    }

    private long resolveAcceptMinutes(String emergencyLevel) {
        if ("HIGH".equalsIgnoreCase(emergencyLevel)) {
            return Math.max(1, slaProperties.getUrgentAcceptMinutes());
        }
        if ("LOW".equalsIgnoreCase(emergencyLevel)) {
            return Math.max(1, slaProperties.getLowAcceptMinutes());
        }
        return Math.max(1, slaProperties.getNormalAcceptMinutes());
    }

    private long resolveAssignMinutes(String emergencyLevel) {
        if ("HIGH".equalsIgnoreCase(emergencyLevel)) {
            return Math.max(1, slaProperties.getUrgentAssignMinutes());
        }
        if ("LOW".equalsIgnoreCase(emergencyLevel)) {
            return Math.max(1, slaProperties.getLowAssignMinutes());
        }
        return Math.max(1, slaProperties.getNormalAssignMinutes());
    }

    private LocalDateTime resolveFinishDeadline(BizRepairOrder order, LocalDateTime baseTime) {
        LocalDateTime start = baseTime == null ? LocalDateTime.now() : baseTime;
        LocalDateTime configuredDeadline = start.plusHours(resolveFinishHours(order.getEmergencyLevel()));
        LocalDateTime expected = order.getExpectHandleTime();
        if (expected != null && expected.isAfter(start) && expected.isBefore(configuredDeadline)) {
            return expected;
        }
        return configuredDeadline;
    }

    private long resolveFinishHours(String emergencyLevel) {
        if ("HIGH".equalsIgnoreCase(emergencyLevel)) {
            return Math.max(1, slaProperties.getUrgentFinishHours());
        }
        if ("LOW".equalsIgnoreCase(emergencyLevel)) {
            return Math.max(1, slaProperties.getLowFinishHours());
        }
        return Math.max(1, slaProperties.getNormalFinishHours());
    }

    private LocalDateTime resolveActiveSlaDeadline(BizRepairOrder order, RepairStatusEnum status) {
        if (status == RepairStatusEnum.PENDING_ACCEPT || status == RepairStatusEnum.REOPENED) {
            return order.getAcceptDeadline() == null
                ? fallbackDeadline(order.getCreateTime(), resolveAcceptMinutes(order.getEmergencyLevel()), ChronoUnit.MINUTES)
                : order.getAcceptDeadline();
        }
        if (status == RepairStatusEnum.ACCEPTED) {
            return order.getAssignDeadline() == null
                ? fallbackDeadline(order.getAcceptedTime(), resolveAssignMinutes(order.getEmergencyLevel()), ChronoUnit.MINUTES)
                : order.getAssignDeadline();
        }
        if (status == RepairStatusEnum.ASSIGNED || status == RepairStatusEnum.PROCESSING) {
            return order.getFinishDeadline() == null
                ? fallbackDeadline(firstNonNull(order.getAssignedTime(), order.getProcessingTime(), order.getCreateTime()),
                    resolveFinishHours(order.getEmergencyLevel()), ChronoUnit.HOURS)
                : order.getFinishDeadline();
        }
        return null;
    }

    private LocalDateTime fallbackDeadline(LocalDateTime baseTime, long amount, ChronoUnit unit) {
        if (baseTime == null) {
            return null;
        }
        return baseTime.plus(amount, unit);
    }

    private LocalDateTime firstNonNull(LocalDateTime first, LocalDateTime second, LocalDateTime fallback) {
        if (first != null) {
            return first;
        }
        return second == null ? fallback : second;
    }

    private String resolveSlaStatus(LocalDateTime deadline, LocalDateTime now, int warningBeforeMinutes) {
        if (!now.isBefore(deadline)) {
            return SLA_OVERDUE;
        }
        if (!now.plusMinutes(warningBeforeMinutes).isBefore(deadline)) {
            return SLA_WARNING;
        }
        return SLA_NORMAL;
    }

    private int safeOverdueFlag(Integer overdueFlag) {
        return overdueFlag == null ? 0 : overdueFlag;
    }

    private void sendRepairSlaNotification(BizRepairOrder order, String slaStatus, LocalDateTime deadline) {
        String title = (SLA_OVERDUE.equals(slaStatus) ? "工单已超时：" : "工单即将超时：") + order.getOrderNo();
        String content = "工单「" + order.getTitle() + "」SLA 截止时间为 " + deadline + "，请尽快处理。";
        notificationService.sendToUser(
            order.getResidentUserId(),
            title,
            content,
            "REPAIR_SLA",
            order.getId(),
            "/repair/" + order.getId(),
            0L
        );
        notificationService.sendToUsers(
            resolveRepairManagerRecipients(order),
            title,
            content,
            "REPAIR_SLA",
            order.getId(),
            "/dashboard/repair",
            0L
        );
    }

    private Set<Long> resolveRepairManagerRecipients(BizRepairOrder order) {
        Set<Long> recipientIds = new LinkedHashSet<>();
        addIfPositive(recipientIds, order.getAcceptUserId());
        addIfPositive(recipientIds, order.getAssignUserId());
        addIfPositive(recipientIds, order.getMaintainerUserId());
        if (order.getPropertyCompanyOrgId() != null) {
            recipientIds.addAll(sysUserMapper.selectEnabledIdsInOrgSubtree(order.getPropertyCompanyOrgId()));
        }
        recipientIds.remove(order.getResidentUserId());
        return recipientIds;
    }

    private void sendRepairResidentNotification(BizRepairOrder order, String title, String content, Long operatorId) {
        notificationService.sendToUser(
            order.getResidentUserId(),
            title,
            content,
            "REPAIR",
            order.getId(),
            "/repair/" + order.getId(),
            operatorId
        );
    }

    private void sendRepairManagerNotification(BizRepairOrder order, String title, String content, Long operatorId) {
        notificationService.sendToUsers(
            resolveRepairManagerRecipients(order),
            title,
            content,
            "REPAIR",
            order.getId(),
            "/dashboard/repair",
            operatorId
        );
    }

    private BizRepairOrder requireOrder(Long orderId) {
        BizRepairOrder order = bizRepairOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "报修工单不存在");
        }
        return order;
    }

    private void assertOwner(BizRepairOrder order, Long userId) {
        if (!userId.equals(order.getResidentUserId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权操作他人报修工单");
        }
    }

    private void assertMaintainer(BizRepairOrder order, Long userId) {
        if (order.getMaintainerUserId() == null || !userId.equals(order.getMaintainerUserId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅分派维修员可执行当前操作");
        }
    }

    private void assertManageAccess(BizRepairOrder order, Long userId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        if (principal != null && isMaintainerOnly(principal)
            && (order.getMaintainerUserId() == null || !principal.getUserId().equals(order.getMaintainerUserId()))) {
            throw new BizException(ErrorCode.FORBIDDEN, "Maintainer can only access assigned repair orders");
        }
        dataScopeService.assertOrgAccessible(userId, order.getComplexOrgId());
    }

    private void assertMaintainerAssignable(SysUser maintainer) {
        Set<String> roleCodes = new HashSet<>(sysRoleMapper.selectRoleCodesByUserId(maintainer.getId()));
        if (roleCodes.stream().noneMatch(RolePolicy::isMaintainerRole)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Assigned user must have maintainer role");
        }
    }

    private boolean isMaintainerOnly(LoginPrincipal principal) {
        if (principal == null || principal.isSuperAdmin()) {
            return false;
        }
        Set<String> roles = principal.getRoleCodes() == null ? Set.of() : principal.getRoleCodes();
        boolean maintainer = roles.stream().anyMatch(RolePolicy::isMaintainerRole);
        return maintainer
            && !roles.contains(RolePolicy.PROPERTY_ADMIN_ROLE_CODE)
            && !roles.contains(RolePolicy.STREET_ADMIN_ROLE_CODE)
            && !roles.contains(RolePolicy.COMMUNITY_ADMIN_ROLE_CODE);
    }

    private void assertPropertyRepairManager(LoginPrincipal principal) {
        if (principal != null && principal.isSuperAdmin()) {
            return;
        }
        Set<String> roles = principal == null || principal.getRoleCodes() == null ? Set.of() : principal.getRoleCodes();
        if (!roles.contains(RolePolicy.PROPERTY_ADMIN_ROLE_CODE)) {
            throw new BizException(ErrorCode.FORBIDDEN, "Only property admin can operate repair dispatch workflow");
        }
    }

    private RepairStatusEnum requireStatus(BizRepairOrder order) {
        RepairStatusEnum statusEnum = RepairStatusEnum.fromCode(order.getStatus());
        if (statusEnum == null) {
            throw new BizException(ErrorCode.ILLEGAL_STATE_FLOW, "工单状态非法");
        }
        return statusEnum;
    }

    private void closeBySystem(BizRepairOrder order, String remark) {
        String fromStatus = order.getStatus();
        order.setStatus(RepairStatusEnum.CLOSED.getCode());
        order.setClosedTime(LocalDateTime.now());
        order.setSlaStatus(SLA_DONE);
        order.setSlaOverdueFlag(0);
        order.setUpdateBy(0L);
        bizRepairOrderMapper.updateSelective(order);

        appendLog(
            order.getId(),
            fromStatus,
            RepairStatusEnum.CLOSED.getCode(),
            RepairOperationTypeEnum.AUTO_CLOSE,
            remark,
            0L
        );
    }

    private void appendLog(
        Long orderId,
        String fromStatus,
        String toStatus,
        RepairOperationTypeEnum operationType,
        String remark,
        Long operatorUserId
    ) {
        BizRepairOrderLog log = new BizRepairOrderLog();
        log.setRepairOrderId(orderId);
        log.setFromStatus(fromStatus);
        log.setToStatus(toStatus);
        log.setOperationType(operationType.getCode());
        log.setOperatorUserId(operatorUserId);
        log.setOperationRemark(remark);
        bizRepairOrderLogMapper.insert(log);
    }

    private void saveAttachments(Long orderId, Set<Long> fileIds, RepairAttachmentTypeEnum typeEnum, Long userId) {
        if (CollectionUtils.isEmpty(fileIds)) {
            return;
        }
        Set<Long> distinctIds = new LinkedHashSet<>();
        for (Long fileId : fileIds) {
            if (fileId != null && fileId > 0) {
                distinctIds.add(fileId);
            }
        }
        if (distinctIds.isEmpty()) {
            return;
        }
        fileBindingService.assertFileIdsValid(distinctIds);
        List<BizRepairAttachment> list = new ArrayList<>();
        for (Long fileId : distinctIds) {
            BizRepairAttachment attachment = new BizRepairAttachment();
            attachment.setRepairOrderId(orderId);
            attachment.setFileId(fileId);
            attachment.setAttachmentType(typeEnum.getCode());
            attachment.setCreateBy(userId);
            list.add(attachment);
        }
        if (!list.isEmpty()) {
            bizRepairAttachmentMapper.batchInsert(list);
        }
    }

    private String generateOrderNo(Long userId) {
        return "RP" + LocalDateTime.now().format(ORDER_NO_FORMATTER) + String.format("%04d", userId % 10000);
    }

    private Long resolveCommunityOrgId(SysOrg complexOrg) {
        if (complexOrg.getParentId() == null) {
            return complexOrg.getId();
        }
        return complexOrg.getParentId();
    }

    private SysOrg requireComplexOrg(Long complexOrgId) {
        SysOrg complexOrg = sysOrgMapper.selectById(complexOrgId);
        if (complexOrg == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "报修所属小区不存在");
        }
        if (!OrgTypeEnum.COMPLEX.getCode().equalsIgnoreCase(complexOrg.getOrgType())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "报修所属组织必须为小区");
        }
        return complexOrg;
    }

    private Long resolvePropertyCompanyOrgId(Long requestPropertyCompanyOrgId, Long complexOrgId) {
        if (requestPropertyCompanyOrgId != null) {
            long relationCount = bizComplexPropertyRelMapper.countActiveByPropertyAndComplex(requestPropertyCompanyOrgId, complexOrgId);
            if (relationCount == 0) {
                throw new BizException(ErrorCode.BAD_REQUEST, "所选物业公司未服务该小区");
            }
            return requestPropertyCompanyOrgId;
        }
        List<BizComplexPropertyRel> relList = bizComplexPropertyRelMapper.selectByComplexOrgId(complexOrgId);
        return relList.stream()
            .filter(rel -> rel.getStatus() != null && rel.getStatus() == 1)
            .map(BizComplexPropertyRel::getPropertyCompanyOrgId)
            .findFirst()
            .orElseThrow(() -> new BizException(ErrorCode.BAD_REQUEST, "当前小区未配置服务物业公司"));
    }

    private void assertCreateOrgAccess(LoginPrincipal principal, Long complexOrgId) {
        if (principal.isSuperAdmin()) {
            return;
        }
        if (principal.getOrgId() != null && principal.getOrgId().equals(complexOrgId)) {
            return;
        }
        dataScopeService.assertOrgAccessible(principal.getUserId(), complexOrgId);
    }

    private SysUser requireEnabledUser(Long userId) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "维修员不存在");
        }
        if (user.getStatus() == null || user.getStatus() != UserStatusEnum.ENABLED.getCode()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "维修员已禁用");
        }
        return user;
    }

    private List<RepairOrderVO> toOrderVOList(List<BizRepairOrder> orders, boolean withAttachments, LoginPrincipal principal) {
        if (CollectionUtils.isEmpty(orders)) {
            return List.of();
        }
        OrderDisplayContext context = buildOrderDisplayContext(orders);
        return orders.stream()
            .map(order -> toOrderVO(order, withAttachments, context, principal))
            .toList();
    }

    private OrderDisplayContext buildOrderDisplayContext(List<BizRepairOrder> orders) {
        Set<Long> userIds = new LinkedHashSet<>();
        Set<Long> orgIds = new LinkedHashSet<>();
        for (BizRepairOrder order : orders) {
            addIfPositive(userIds, order.getResidentUserId());
            addIfPositive(userIds, order.getAcceptUserId());
            addIfPositive(userIds, order.getAssignUserId());
            addIfPositive(userIds, order.getMaintainerUserId());
            addIfPositive(orgIds, order.getCommunityOrgId());
            addIfPositive(orgIds, order.getComplexOrgId());
            addIfPositive(orgIds, order.getPropertyCompanyOrgId());
        }

        List<SysUser> users = userIds.isEmpty() ? List.of() : sysUserMapper.selectByIds(userIds);
        Map<Long, SysUser> userMap = users.stream().collect(Collectors.toMap(SysUser::getId, item -> item));
        users.forEach(user -> addIfPositive(orgIds, user.getOrgId()));

        Map<Long, String> orgNameMap = buildOrgNameMap(orgIds);
        return new OrderDisplayContext(userMap, orgNameMap);
    }

    private Map<Long, String> buildOrgNameMap(Set<Long> orgIds) {
        if (CollectionUtils.isEmpty(orgIds)) {
            return Map.of();
        }
        return sysOrgMapper.selectByIds(orgIds).stream()
            .collect(Collectors.toMap(SysOrg::getId, SysOrg::getOrgName, (a, b) -> a));
    }

    private Map<Long, Set<Long>> buildUserRoleIdMap(Set<Long> userIds) {
        if (CollectionUtils.isEmpty(userIds)) {
            return Map.of();
        }
        List<SysUserRole> userRoleRelations = sysUserRoleMapper.selectByUserIds(userIds);
        if (CollectionUtils.isEmpty(userRoleRelations)) {
            return Map.of();
        }
        Map<Long, Set<Long>> userRoleIdMap = new HashMap<>();
        for (SysUserRole relation : userRoleRelations) {
            if (relation.getUserId() == null || relation.getRoleId() == null) {
                continue;
            }
            userRoleIdMap.computeIfAbsent(relation.getUserId(), key -> new LinkedHashSet<>()).add(relation.getRoleId());
        }
        return userRoleIdMap;
    }

    private int calculateRoleDepth(SysRole role, Set<Long> seedRoleIds, Map<Long, SysRole> roleMap) {
        int depth = 0;
        SysRole current = role;
        Set<Long> guard = new HashSet<>();
        while (current != null && current.getParentRoleId() != null && guard.add(current.getId())) {
            depth++;
            if (seedRoleIds.contains(current.getParentRoleId())) {
                return depth;
            }
            current = roleMap.get(current.getParentRoleId());
        }
        return Math.max(depth, 1);
    }

    private String buildRolePathText(SysRole role, Map<Long, SysRole> roleMap) {
        List<String> path = new ArrayList<>();
        Set<Long> guard = new HashSet<>();
        SysRole current = role;
        while (current != null && guard.add(current.getId())) {
            path.add(current.getRoleName());
            if (current.getParentRoleId() == null) {
                break;
            }
            current = roleMap.get(current.getParentRoleId());
        }
        java.util.Collections.reverse(path);
        return String.join(" / ", path);
    }

    private void addIfPositive(Set<Long> target, Long value) {
        if (value != null && value > 0) {
            target.add(value);
        }
    }

    private String resolveDisplayName(SysUser user) {
        if (StringUtils.isNotBlank(user.getNickname())) {
            return user.getNickname();
        }
        if (StringUtils.isNotBlank(user.getUsername())) {
            return user.getUsername();
        }
        return "用户#" + user.getId();
    }

    private String resolveOperatorName(Long operatorUserId, SysUser operator) {
        if (operatorUserId == null || operatorUserId <= 0) {
            return "系统";
        }
        if (operator != null) {
            return resolveDisplayName(operator);
        }
        return "用户#" + operatorUserId;
    }

    private List<String> resolveOperatorRoleNames(
        Long operatorUserId,
        Map<Long, Set<Long>> userRoleIdMap,
        Map<Long, SysRole> roleMap
    ) {
        if (operatorUserId == null || operatorUserId <= 0) {
            return List.of("系统任务");
        }
        Set<Long> roleIds = userRoleIdMap.get(operatorUserId);
        if (CollectionUtils.isEmpty(roleIds)) {
            return List.of();
        }
        return roleIds.stream()
            .map(roleMap::get)
            .filter(role -> role != null && StringUtils.isNotBlank(role.getRoleName()))
            .map(SysRole::getRoleName)
            .distinct()
            .sorted()
            .toList();
    }

    private String resolveOperatorDisplayName(Long operatorUserId, String operatorName, List<String> roleNames) {
        if (operatorUserId == null || operatorUserId <= 0) {
            return "系统任务 · 系统";
        }
        if (CollectionUtils.isEmpty(roleNames)) {
            return operatorName;
        }
        return String.join("/", roleNames) + " · " + operatorName;
    }

    private String resolveOrgName(Long orgId, Map<Long, String> orgNameMap) {
        if (orgId == null) {
            return "未绑定组织";
        }
        return orgNameMap.getOrDefault(orgId, "组织#" + orgId);
    }

    private RepairOrderVO toOrderVO(
        BizRepairOrder order,
        boolean withAttachments,
        OrderDisplayContext context,
        LoginPrincipal principal
    ) {
        List<RepairAttachmentVO> attachments = List.of();
        if (withAttachments) {
            List<BizRepairAttachment> repairAttachments = bizRepairAttachmentMapper.selectByRepairOrderId(order.getId());
            Set<Long> fileIds = repairAttachments.stream()
                .map(BizRepairAttachment::getFileId)
                .filter(fileId -> fileId != null && fileId > 0)
                .collect(Collectors.toCollection(LinkedHashSet::new));
            Map<Long, FileAttachmentVO> fileMap = queryAttachmentFileMap(fileIds);
            attachments = repairAttachments.stream().map(item -> {
                FileAttachmentVO file = fileMap.get(item.getFileId());
                return RepairAttachmentVO.builder()
                    .id(item.getId())
                    .fileId(item.getFileId())
                    .attachmentType(item.getAttachmentType())
                    .originFileName(file == null ? null : file.getOriginFileName())
                    .fileName(file == null ? null : file.getFileName())
                    .fileSize(file == null ? null : file.getFileSize())
                    .contentType(file == null ? null : file.getContentType())
                    .storageType(file == null ? null : file.getStorageType())
                    .accessUrl(file == null ? null : file.getAccessUrl())
                    .previewUrl(file == null ? null : file.getPreviewUrl())
                    .downloadUrl(file == null ? null : file.getDownloadUrl())
                    .fileKind(file == null ? null : file.getFileKind())
                    .createTime(item.getCreateTime())
                    .build();
            }).toList();
        }
        return RepairOrderVO.builder()
            .id(order.getId())
            .orderNo(order.getOrderNo())
            .title(order.getTitle())
            .description(order.getDescription())
            .contactPhone(order.getContactPhone())
            .repairAddress(order.getRepairAddress())
            .emergencyLevel(order.getEmergencyLevel())
            .expectHandleTime(order.getExpectHandleTime())
            .status(order.getStatus())
            .acceptDeadline(order.getAcceptDeadline())
            .assignDeadline(order.getAssignDeadline())
            .finishDeadline(order.getFinishDeadline())
            .slaStatus(order.getSlaStatus())
            .slaOverdueFlag(order.getSlaOverdueFlag())
            .slaWarningTime(order.getSlaWarningTime())
            .communityOrgId(order.getCommunityOrgId())
            .communityOrgName(context.resolveOrgName(order.getCommunityOrgId()))
            .complexOrgId(order.getComplexOrgId())
            .propertyCompanyOrgId(order.getPropertyCompanyOrgId())
            .residentUserId(order.getResidentUserId())
            .residentName(context.resolveUserName(order.getResidentUserId()))
            .acceptUserId(order.getAcceptUserId())
            .acceptUserName(context.resolveUserName(order.getAcceptUserId()))
            .assignUserId(order.getAssignUserId())
            .assignUserName(context.resolveUserName(order.getAssignUserId()))
            .maintainerUserId(order.getMaintainerUserId())
            .maintainerName(context.resolveUserName(order.getMaintainerUserId()))
            .maintainerPhone(context.resolveUserPhone(order.getMaintainerUserId()))
            .complexOrgName(context.resolveOrgName(order.getComplexOrgId()))
            .propertyCompanyOrgName(context.resolveOrgName(order.getPropertyCompanyOrgId()))
            .processDesc(order.getProcessDesc())
            .finishDesc(order.getFinishDesc())
            .rejectReason(order.getRejectReason())
            .residentFeedback(order.getResidentFeedback())
            .evaluateScore(order.getEvaluateScore())
            .evaluateContent(order.getEvaluateContent())
            .urgeCount(order.getUrgeCount())
            .acceptedTime(order.getAcceptedTime())
            .assignedTime(order.getAssignedTime())
            .processingTime(order.getProcessingTime())
            .finishTime(order.getFinishTime())
            .confirmTime(order.getConfirmTime())
            .closedTime(order.getClosedTime())
            .lastUrgeTime(order.getLastUrgeTime())
            .createTime(order.getCreateTime())
            .currentStageCode(order.getStatus())
            .currentStageLabel(resolveStatusLabel(order.getStatus()))
            .actionStates(buildActionStates(order, principal))
            .attachments(attachments)
            .build();
    }

    private Map<Long, FileAttachmentVO> queryAttachmentFileMap(Set<Long> fileIds) {
        if (CollectionUtils.isEmpty(fileIds)) {
            return Map.of();
        }
        String attachmentJson = fileIds.stream().map(String::valueOf).collect(Collectors.joining(",", "[", "]"));
        return fileAttachmentService.listByAttachmentJson(attachmentJson).stream()
            .collect(Collectors.toMap(FileAttachmentVO::getFileId, item -> item, (a, b) -> a));
    }

    private List<RepairActionStateVO> buildActionStates(BizRepairOrder order, LoginPrincipal principal) {
        if (order == null || principal == null) {
            return List.of();
        }
        RepairStatusEnum currentStatus = RepairStatusEnum.fromCode(order.getStatus());
        if (currentStatus == null) {
            return List.of();
        }

        Set<String> permissionCodes = principal.getPermissionCodes() == null ? Set.of() : principal.getPermissionCodes();
        return ACTION_DEFINITIONS.stream().map(definition -> {
            if (!permissionCodes.contains(definition.permissionCode())) {
                return buildActionState(definition, false, REASON_PERMISSION, "缺少权限");
            }

            if (!definition.allowStatuses().contains(currentStatus)) {
                return buildActionState(
                    definition,
                    false,
                    REASON_STATUS,
                    "仅限状态: " + formatStatusLabels(definition.allowStatuses())
                );
            }

            if (!isActorMatched(order, principal, definition.actorRule())) {
                String reasonText = definition.actorRule() == RepairActorRule.MAINTAINER
                    ? "仅当前执行人可操作"
                    : "仅工单居民本人可操作";
                return buildActionState(definition, false, REASON_ACTOR, reasonText);
            }

            if ("evaluate".equals(definition.key()) && order.getEvaluateScore() != null) {
                return buildActionState(definition, false, REASON_BUSINESS, "当前工单已评价");
            }

            return buildActionState(definition, true, null, "");
        }).toList();
    }

    private boolean isActorMatched(BizRepairOrder order, LoginPrincipal principal, RepairActorRule actorRule) {
        if (actorRule == RepairActorRule.ANY) {
            return true;
        }
        if (principal.getUserId() == null) {
            return false;
        }
        if (actorRule == RepairActorRule.MAINTAINER) {
            return order.getMaintainerUserId() != null && principal.getUserId().equals(order.getMaintainerUserId());
        }
        return order.getResidentUserId() != null && principal.getUserId().equals(order.getResidentUserId());
    }

    private String formatStatusLabels(Set<RepairStatusEnum> statuses) {
        return statuses.stream().map(RepairStatusEnum::getDesc).collect(Collectors.joining(" / "));
    }

    private String resolveStatusLabel(String statusCode) {
        RepairStatusEnum status = RepairStatusEnum.fromCode(statusCode);
        return status == null ? statusCode : status.getDesc();
    }

    private RepairActionStateVO buildActionState(
        RepairActionDefinition definition,
        boolean enabled,
        String reasonType,
        String reasonText
    ) {
        return RepairActionStateVO.builder()
            .key(definition.key())
            .label(definition.label())
            .permissionCode(definition.permissionCode())
            .enabled(enabled)
            .reasonType(reasonType)
            .reasonText(reasonText)
            .build();
    }

    private record OrderDisplayContext(Map<Long, SysUser> userMap, Map<Long, String> orgNameMap) {

        String resolveUserName(Long userId) {
            if (userId == null) {
                return null;
            }
            SysUser user = userMap.get(userId);
            if (user == null) {
                return "用户#" + userId;
            }
            if (StringUtils.isNotBlank(user.getNickname())) {
                return user.getNickname();
            }
            if (StringUtils.isNotBlank(user.getUsername())) {
                return user.getUsername();
            }
            return "用户#" + userId;
        }

        String resolveUserPhone(Long userId) {
            if (userId == null) {
                return null;
            }
            SysUser user = userMap.get(userId);
            if (user == null) {
                return null;
            }
            return StringUtils.trimToNull(user.getPhone());
        }

        String resolveOrgName(Long orgId) {
            if (orgId == null) {
                return null;
            }
            return orgNameMap.getOrDefault(orgId, "组织#" + orgId);
        }
    }

    private String defaultRemark(String rawRemark, String defaultRemark) {
        if (StringUtils.isBlank(rawRemark)) {
            return defaultRemark;
        }
        return rawRemark;
    }

    private record RepairActionDefinition(
        String key,
        String label,
        String permissionCode,
        Set<RepairStatusEnum> allowStatuses,
        RepairActorRule actorRule
    ) {
    }

    private enum RepairActorRule {
        ANY,
        MAINTAINER,
        RESIDENT
    }
}
