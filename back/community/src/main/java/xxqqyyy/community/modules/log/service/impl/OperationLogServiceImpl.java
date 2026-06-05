package xxqqyyy.community.modules.log.service.impl;

import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import xxqqyyy.community.common.api.PageResult;
import xxqqyyy.community.modules.log.dto.OperationLogPageQuery;
import xxqqyyy.community.modules.log.entity.LogOperation;
import xxqqyyy.community.modules.log.mapper.LogOperationMapper;
import xxqqyyy.community.modules.log.service.OperationLogService;
import xxqqyyy.community.modules.log.vo.OperationLogVO;

/**
 * 操作日志服务实现。
 *
 * @author xqy
 * @since 1.0.0
 */
@Service
@RequiredArgsConstructor
public class OperationLogServiceImpl implements OperationLogService {

    private static final int MAX_USERNAME_LENGTH = 64;
    private static final int MAX_MODULE_LENGTH = 64;
    private static final int MAX_TYPE_LENGTH = 64;
    private static final int MAX_URI_LENGTH = 255;
    private static final int MAX_METHOD_LENGTH = 16;
    private static final int MAX_ERROR_LENGTH = 512;
    private static final int MAX_TRACE_ID_LENGTH = 64;
    private static final int MAX_TEXT_BYTES = 65535;

    private final LogOperationMapper logOperationMapper;

    @Override
    public void record(LogOperation operation) {
        if (operation == null) {
            return;
        }
        normalizeLogOperation(operation);
        logOperationMapper.insert(operation);
    }

    @Override
    public PageResult<OperationLogVO> page(OperationLogPageQuery query) {
        long total = logOperationMapper.countPage(query);
        if (total == 0) {
            return PageResult.empty(query.getCurrent(), query.getSize());
        }
        long offset = (query.getCurrent() - 1) * query.getSize();
        var records = logOperationMapper.selectPage(query, offset, query.getSize()).stream().map(log -> OperationLogVO.builder()
            .id(log.getId())
            .userId(log.getUserId())
            .username(log.getUsername())
            .operationModule(log.getOperationModule())
            .operationType(log.getOperationType())
            .requestUri(log.getRequestUri())
            .requestMethod(log.getRequestMethod())
            .successFlag(log.getSuccessFlag())
            .errorMessage(log.getErrorMessage())
            .traceId(log.getTraceId())
            .operationTime(log.getOperationTime())
            .build()).toList();
        return PageResult.<OperationLogVO>builder()
            .records(records)
            .total(total)
            .current(query.getCurrent())
            .size(query.getSize())
            .build();
    }

    private void normalizeLogOperation(LogOperation operation) {
        if (operation == null) {
            return;
        }
        operation.setUsername(truncateChars(operation.getUsername(), MAX_USERNAME_LENGTH));
        operation.setOperationModule(truncateChars(operation.getOperationModule(), MAX_MODULE_LENGTH));
        operation.setOperationType(truncateChars(operation.getOperationType(), MAX_TYPE_LENGTH));
        operation.setRequestUri(truncateChars(operation.getRequestUri(), MAX_URI_LENGTH));
        operation.setRequestMethod(truncateChars(operation.getRequestMethod(), MAX_METHOD_LENGTH));
        operation.setErrorMessage(truncateChars(operation.getErrorMessage(), MAX_ERROR_LENGTH));
        operation.setTraceId(truncateChars(operation.getTraceId(), MAX_TRACE_ID_LENGTH));
        operation.setRequestBody(truncateUtf8Bytes(operation.getRequestBody(), MAX_TEXT_BYTES));
        operation.setResponseBody(truncateUtf8Bytes(operation.getResponseBody(), MAX_TEXT_BYTES));
    }

    private String truncateChars(String raw, int maxLength) {
        String value = StringUtils.trimToNull(raw);
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private String truncateUtf8Bytes(String raw, int maxBytes) {
        String value = StringUtils.trimToNull(raw);
        if (value == null) {
            return null;
        }
        if (value.getBytes(StandardCharsets.UTF_8).length <= maxBytes) {
            return value;
        }

        int low = 0;
        int high = value.length();
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            int bytesLength = value.substring(0, mid).getBytes(StandardCharsets.UTF_8).length;
            if (bytesLength <= maxBytes) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return low <= 0 ? null : value.substring(0, low);
    }
}
