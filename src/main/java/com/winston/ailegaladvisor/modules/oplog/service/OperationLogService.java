package com.winston.ailegaladvisor.modules.oplog.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.winston.ailegaladvisor.modules.oplog.dto.OperationLogResponse;
import com.winston.ailegaladvisor.modules.oplog.entity.OperationLog;
import com.winston.ailegaladvisor.modules.oplog.mapper.OperationLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 操作日志业务。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OperationLogService {

    private static final int LIST_LIMIT = 100;

    private final OperationLogMapper operationLogMapper;

    /**
     * 异步落库，避免拖慢主流程。
     */
    @Async("opLogExecutor")
    public void saveAsync(OperationLog operationLog) {
        try {
            operationLogMapper.insert(operationLog);
        } catch (Exception ex) {
            log.warn("操作日志落库失败: {}", ex.getMessage());
        }
    }

    public List<OperationLogResponse> listRecent(Long userId, boolean admin) {
        LambdaQueryWrapper<OperationLog> wrapper = new LambdaQueryWrapper<OperationLog>()
                .orderByDesc(OperationLog::getId)
                .last("LIMIT " + LIST_LIMIT);
        if (!admin) {
            wrapper.eq(OperationLog::getUserId, userId);
        }
        return operationLogMapper.selectList(wrapper).stream().map(this::toResponse).toList();
    }

    private OperationLogResponse toResponse(OperationLog logEntity) {
        OperationLogResponse response = new OperationLogResponse();
        response.setId(logEntity.getId());
        response.setUserId(logEntity.getUserId());
        response.setUsername(logEntity.getUsername());
        response.setModule(logEntity.getModule());
        response.setAction(logEntity.getAction());
        response.setMethod(logEntity.getMethod());
        response.setPath(logEntity.getPath());
        response.setIp(logEntity.getIp());
        response.setRequestParams(logEntity.getRequestParams());
        response.setSuccess(logEntity.getSuccess());
        response.setErrorMsg(logEntity.getErrorMsg());
        response.setCostMs(logEntity.getCostMs());
        response.setCreatedAt(logEntity.getCreatedAt());
        return response;
    }
}
