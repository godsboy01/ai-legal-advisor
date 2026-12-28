package com.winston.ailegaladvisor.modules.llmconfig.controller;

import com.winston.ailegaladvisor.common.result.Result;
import com.winston.ailegaladvisor.common.security.SecurityUtils;
import com.winston.ailegaladvisor.modules.llmconfig.dto.LlmPreferenceResponse;
import com.winston.ailegaladvisor.modules.llmconfig.dto.LlmPreferenceUpsertRequest;
import com.winston.ailegaladvisor.modules.llmconfig.service.LlmPreferenceService;
import com.winston.ailegaladvisor.modules.oplog.annotation.OpLog;
import com.winston.ailegaladvisor.security.LoginUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 当前用户的默认模型偏好：查询和保存上次选用的 providerId。
 * 只读写本人记录，不负责厂商配置本身。
 */
@Tag(name = "LLM 偏好")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/llm/preference")
@RequiredArgsConstructor
public class LlmPreferenceController {

    private final LlmPreferenceService llmPreferenceService;

    @OpLog(module = "LLM偏好", action = "查询默认模型", recordParams = false)
    @Operation(summary = "查询当前用户默认模型")
    @GetMapping
    public Result<LlmPreferenceResponse> getPreference() {
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        return Result.ok(llmPreferenceService.getPreference(user.getId()));
    }

    @OpLog(module = "LLM偏好", action = "保存默认模型")
    @Operation(summary = "保存当前用户默认模型")
    @PutMapping
    public Result<LlmPreferenceResponse> savePreference(@Valid @RequestBody LlmPreferenceUpsertRequest request) {
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        return Result.ok(llmPreferenceService.savePreference(user.getId(), request.getProviderId()));
    }
}
