package xxqqyyy.community.modules.notice.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import lombok.Builder;
import lombok.Data;
import xxqqyyy.community.modules.file.vo.FileAttachmentVO;
import xxqqyyy.community.modules.notice.dto.NoticeScopeItem;

/**
 * 公告视图对象。
 *
 * @author xqy
 * @since 1.0.0
 */
@Data
@Builder
@Schema(description = "公告信息")
public class NoticeVO {

    private Long id;

    private String noticeType;

    private String title;

    private String content;

    /**
     * Markdown 渲染后的 HTML 内容。
     */
    private String contentHtml;

    private Long coverFileId;

    private String attachmentJson;

    /**
     * 结构化附件列表（由 attachmentJson 解析得到）。
     */
    private List<FileAttachmentVO> attachments;

    private String status;

    private Integer topFlag;

    private Long publisherOrgId;

    private String publisherOrgName;

    private Long publisherUserId;

    private String publisherUserName;

    private Long updateBy;

    private String updateByName;

    private LocalDateTime publishTime;

    private LocalDateTime createTime;

    private Set<NoticeScopeItem> scopeItems;

    private Boolean readFlag;

    private LocalDateTime readTime;

    private Long readCount;

    private Long visibleUserCount;

    private Long unreadCount;
}
