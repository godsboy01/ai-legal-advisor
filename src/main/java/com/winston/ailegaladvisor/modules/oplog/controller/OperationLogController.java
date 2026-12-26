package com.winston.ailegaladvisor.modules.oplog.controller;

import com.winston.ailegaladvisor.common.result.Result;
import com.winston.ailegaladvisor.common.security.SecurityUtils;
import com.winston.ailegaladvisor.modules.oplog.dto.OperationLogResponse;
import com.winston.ailegaladvisor.modules.oplog.annotation.OpLog;
import com.winston.ailegaladvisor.modules.oplog.service.OperationLogService;
import com.winston.ailegaladvisor.security.LoginUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 操作日志查询。
 */
@Tag(name = "操作日志")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/operation-logs")
@RequiredArgsConstructor
public class OperationLogController {

    private final OperationLogService operationLogService;

    @OpLog(module = "操作日志", action = "最近列表", recordParams = false)
    @Operation(summary = "最近操作日志（普通用户仅本人，ADMIN 可看全部）")
    @GetMapping
    public Result<List<OperationLogResponse>> listRecent() {
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        boolean admin = "ADMIN".equalsIgnoreCase(user.getRole());
        return Result.ok(operationLogService.listRecent(user.getId(), admin));
    }
}
