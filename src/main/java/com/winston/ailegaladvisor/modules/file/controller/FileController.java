package com.winston.ailegaladvisor.modules.file.controller;

import com.winston.ailegaladvisor.common.ratelimit.RateLimitService;
import com.winston.ailegaladvisor.common.result.Result;
import com.winston.ailegaladvisor.common.security.SecurityUtils;
import com.winston.ailegaladvisor.modules.file.dto.FileResponse;
import com.winston.ailegaladvisor.modules.file.service.FileService;
import com.winston.ailegaladvisor.modules.oplog.annotation.OpLog;
import com.winston.ailegaladvisor.security.LoginUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 材料上传接口。
 * <p>
 * 【学习·Iter-4】multipart 与 SSE JSON 分离；存储经 FileStorage，本地/OSS 可切换。
 */
@Tag(name = "材料文件")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/files")
@RequiredArgsConstructor
public class FileController {

    private final FileService fileService;
    private final RateLimitService rateLimitService;

    @OpLog(module = "材料文件", action = "上传")
    @Operation(summary = "上传材料（可挂会话）")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<FileResponse> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "sessionId", required = false) Long sessionId) {
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        // 与对话共用用户分钟配额，防刷上传
        rateLimitService.checkStreamAllowed(user.getId());
        return Result.ok(fileService.upload(user.getId(), file, sessionId));
    }

    @OpLog(module = "材料文件", action = "列表", recordParams = false)
    @Operation(summary = "我的材料列表")
    @GetMapping
    public Result<List<FileResponse>> list(
            @RequestParam(value = "sessionId", required = false) Long sessionId) {
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        return Result.ok(fileService.list(user.getId(), sessionId));
    }

    @OpLog(module = "材料文件", action = "元数据", recordParams = false)
    @Operation(summary = "材料元数据")
    @GetMapping("/{id}")
    public Result<FileResponse> meta(@PathVariable("id") Long id) {
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        return Result.ok(fileService.getMeta(user.getId(), id));
    }

    @OpLog(module = "材料文件", action = "下载", recordParams = false)
    @Operation(summary = "下载材料内容")
    @GetMapping("/{id}/content")
    // 【学习】下载走 ResponseEntity 流，不能包 Result；否则 Content-Disposition 和二进制体会被 JSON 包装破坏
    public ResponseEntity<Resource> download(@PathVariable("id") Long id) {
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        return fileService.download(user.getId(), id);
    }

    @OpLog(module = "材料文件", action = "删除")
    @Operation(summary = "删除材料")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id) {
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        fileService.delete(user.getId(), id);
        return Result.ok();
    }
}
