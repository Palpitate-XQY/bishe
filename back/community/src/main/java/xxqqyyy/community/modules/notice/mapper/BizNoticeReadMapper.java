package xxqqyyy.community.modules.notice.mapper;

import java.util.Collection;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import xxqqyyy.community.modules.notice.entity.BizNoticeRead;

/**
 * Notice read receipt mapper.
 */
@Mapper
public interface BizNoticeReadMapper {

    int upsertRead(@Param("noticeId") Long noticeId, @Param("userId") Long userId);

    BizNoticeRead selectByNoticeAndUser(@Param("noticeId") Long noticeId, @Param("userId") Long userId);

    List<BizNoticeRead> selectByNoticeIdsAndUser(@Param("noticeIds") Collection<Long> noticeIds, @Param("userId") Long userId);

    long countReadByNotice(@Param("noticeId") Long noticeId);

    long countVisibleUsersByNotice(@Param("noticeId") Long noticeId);

    List<Long> selectVisibleResidentUserIds(@Param("noticeId") Long noticeId);
}
