package xxqqyyy.community.modules.repair.mapper;

import java.util.Collection;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import xxqqyyy.community.modules.repair.dto.RepairPageQuery;
import xxqqyyy.community.modules.repair.entity.BizRepairOrder;

/**
 * 报修工单 Mapper。
 *
 * @author xqy
 * @since 1.0.0
 */
@Mapper
public interface BizRepairOrderMapper {

    BizRepairOrder selectById(@Param("id") Long id);

    int insert(BizRepairOrder order);

    int updateSelective(BizRepairOrder order);

    long countMyPage(@Param("query") RepairPageQuery query, @Param("residentUserId") Long residentUserId);

    List<BizRepairOrder> selectMyPage(
        @Param("query") RepairPageQuery query,
        @Param("residentUserId") Long residentUserId,
        @Param("offset") long offset,
        @Param("size") long size
    );

    long countManagePage(
        @Param("query") RepairPageQuery query,
        @Param("allAccess") boolean allAccess,
        @Param("orgIds") Collection<Long> orgIds
    );

    List<BizRepairOrder> selectManagePage(
        @Param("query") RepairPageQuery query,
        @Param("allAccess") boolean allAccess,
        @Param("orgIds") Collection<Long> orgIds,
        @Param("offset") long offset,
        @Param("size") long size
    );

    List<BizRepairOrder> selectAutoCloseCandidates(
        @Param("cutoffTime") java.time.LocalDateTime cutoffTime,
        @Param("limit") int limit
    );

    List<BizRepairOrder> selectSlaWatchCandidates(@Param("limit") int limit);

    int updateSlaState(
        @Param("id") Long id,
        @Param("slaStatus") String slaStatus,
        @Param("slaOverdueFlag") Integer slaOverdueFlag,
        @Param("slaWarningTime") java.time.LocalDateTime slaWarningTime,
        @Param("updateBy") Long updateBy
    );

    long countByStatusInScope(
        @Param("statusList") Collection<String> statusList,
        @Param("allAccess") boolean allAccess,
        @Param("orgIds") Collection<Long> orgIds
    );

    long countByMaintainerAndStatus(
        @Param("maintainerUserId") Long maintainerUserId,
        @Param("statusList") Collection<String> statusList
    );

    long countByResidentAndStatus(
        @Param("residentUserId") Long residentUserId,
        @Param("statusList") Collection<String> statusList
    );

    long countCreatedInPeriod(
        @Param("startTime") java.time.LocalDateTime startTime,
        @Param("endTime") java.time.LocalDateTime endTime,
        @Param("allAccess") boolean allAccess,
        @Param("orgIds") Collection<Long> orgIds
    );

    long countFinishedInPeriod(
        @Param("startTime") java.time.LocalDateTime startTime,
        @Param("endTime") java.time.LocalDateTime endTime,
        @Param("allAccess") boolean allAccess,
        @Param("orgIds") Collection<Long> orgIds
    );

    Double avgHandleMinutesInPeriod(
        @Param("startTime") java.time.LocalDateTime startTime,
        @Param("endTime") java.time.LocalDateTime endTime,
        @Param("allAccess") boolean allAccess,
        @Param("orgIds") Collection<Long> orgIds
    );

    List<String> selectTextCorpusInPeriod(
        @Param("startTime") java.time.LocalDateTime startTime,
        @Param("endTime") java.time.LocalDateTime endTime,
        @Param("allAccess") boolean allAccess,
        @Param("orgIds") Collection<Long> orgIds,
        @Param("limit") int limit
    );
}
