package com.winston.ailegaladvisor.modules.llmconfig.controller;

import com.winston.ailegaladvisor.common.result.Result;
import com.winston.ailegaladvisor.common.security.SecurityUtils;
import com.winston.ailegaladvisor.modules.llmconfig.dto.LlmProviderOptionResponse;
import com.winston.ailegaladvisor.modules.llmconfig.dto.LlmProviderResponse;
import com.winston.ailegaladvisor.modules.llmconfig.dto.LlmProviderTestRequest;
import com.winston.ailegaladvisor.modules.llmconfig.dto.LlmProviderUpsertRequest;
import com.winston.ailegaladvisor.modules.llmconfig.dto.LlmVendorPresetResponse;
import com.winston.ailegaladvisor.modules.llmconfig.service.LlmProviderService;
import com.winston.ailegaladvisor.modules.oplog.annotation.OpLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * LLM 工作台接口：预设、聊天可选模型，以及管理员对厂商配置的增删改、设默认和连通性测试。
 * 写操作和完整配置列表需要 ADMIN；本类不直接调模型。
 */
@Tag(name = "LLM 工作台")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/llm/providers")
@RequiredArgsConstructor
public class LlmProviderController {

    private final LlmProviderService llmProviderService;

    @OpLog(module = "LLM工作台", action = "厂商预设", recordParams = false)
    @Operation(summary = "厂商预设（baseUrl/model 模板）")
    @GetMapping("/presets")
    public Result<List<LlmVendorPresetResponse>> presets() {
        SecurityUtils.requireLoginUser();
        return Result.ok(llmProviderService.listPresets());
    }

    @OpLog(module = "LLM工作台", action = "可选模型", recordParams = false)
    @Operation(summary = "聊天可选模型（登录用户）")
    @GetMapping("/options")
    public Result<List<LlmProviderOptionResponse>> options() {
        SecurityUtils.requireLoginUser();
        return Result.ok(llmProviderService.listOptions());
    }

    @OpLog(module = "LLM工作台", action = "配置列表", recordParams = false)
    @Operation(summary = "全部配置（ADMIN）")
    @GetMapping
    public Result<List<LlmProviderResponse>> list() {
        // 【学习】配置列表含 Base URL 和掩码 Key，只给管理员；聊天页走 /options
        SecurityUtils.requireAdmin();
        return Result.ok(llmProviderService.listAll());
    }

    @OpLog(module = "LLM工作台", action = "新增配置", recordParams = false)
    @Operation(summary = "新增厂商配置（ADMIN）")
    @PostMapping
    public Result<LlmProviderResponse> create(@Valid @RequestBody LlmProviderUpsertRequest request) {
        SecurityUtils.requireAdmin();
        return Result.ok(llmProviderService.create(request));
    }

    @OpLog(module = "LLM工作台", action = "更新配置", recordParams = false)
    @Operation(summary = "更新厂商配置（ADMIN；apiKey 留空不改）")
    @PutMapping("/{id}")
    public Result<LlmProviderResponse> update(
            @PathVariable("id") Long id,
            @Valid @RequestBody LlmProviderUpsertRequest request) {
        SecurityUtils.requireAdmin();
        return Result.ok(llmProviderService.update(id, request));
    }

    @OpLog(module = "LLM工作台", action = "删除配置", recordParams = false)
    @Operation(summary = "删除厂商配置（ADMIN）")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id) {
        SecurityUtils.requireAdmin();
        llmProviderService.delete(id);
        return Result.ok();
    }

    @OpLog(module = "LLM工作台", action = "设为默认", recordParams = false)
    @Operation(summary = "设为默认模型（ADMIN）")
    @PostMapping("/{id}/default")
    public Result<LlmProviderResponse> setDefault(@PathVariable("id") Long id) {
        SecurityUtils.requireAdmin();
        return Result.ok(llmProviderService.setDefault(id));
    }

    @OpLog(module = "LLM工作台", action = "连通性测试", recordParams = false)
    @Operation(summary = "连通性测试（ADMIN）")
    @PostMapping("/test")
    public Result<Map<String, String>> test(@RequestBody LlmProviderTestRequest request) {
        SecurityUtils.requireAdmin();
        String reply = llmProviderService.testConnectivity(request);
        return Result.ok(Map.of("reply", reply));
    }
}
