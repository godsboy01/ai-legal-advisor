package com.winston.ailegaladvisor.modules.knowledge.controller;

import com.winston.ailegaladvisor.common.result.Result;
import com.winston.ailegaladvisor.common.security.SecurityUtils;
import com.winston.ailegaladvisor.modules.knowledge.dto.LawCategoryResponse;
import com.winston.ailegaladvisor.modules.knowledge.dto.LawDocumentResponse;
import com.winston.ailegaladvisor.modules.knowledge.service.LawKnowledgeService;
import com.winston.ailegaladvisor.modules.oplog.annotation.OpLog;
import com.winston.ailegaladvisor.security.LoginUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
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
 * 法律文献知识库管理。
 */
@Tag(name = "法律知识库")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/knowledge/documents")
@RequiredArgsConstructor
public class LawKnowledgeController {

    private final LawKnowledgeService lawKnowledgeService;

    @OpLog(module = "法律知识库", action = "分类列表", recordParams = false)
    @Operation(summary = "文献分类")
    @GetMapping("/categories")
    public Result<List<LawCategoryResponse>> categories() {
        SecurityUtils.requireLoginUser();
        return Result.ok(lawKnowledgeService.listCategories());
    }

    @OpLog(module = "法律知识库", action = "文献列表", recordParams = false)
    @Operation(summary = "文献列表")
    @GetMapping
    public Result<List<LawDocumentResponse>> list(
            @RequestParam(value = "category", required = false) String category) {
        SecurityUtils.requireLoginUser();
        return Result.ok(lawKnowledgeService.list(category));
    }

    @OpLog(module = "法律知识库", action = "文献详情", recordParams = false)
    @Operation(summary = "文献详情（含切片）")
    @GetMapping("/{id}")
    public Result<LawDocumentResponse> detail(@PathVariable("id") Long id) {
        SecurityUtils.requireLoginUser();
        return Result.ok(lawKnowledgeService.detail(id, true));
    }

    @OpLog(module = "法律知识库", action = "上传文献")
    @Operation(summary = "分类上传法律文献并切片入库")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<LawDocumentResponse> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("category") String category,
            @RequestParam(value = "title", required = false) String title) {
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        return Result.ok(lawKnowledgeService.upload(user.getId(), file, category, title));
    }

    @OpLog(module = "法律知识库", action = "重新切片")
    @Operation(summary = "按法条策略重新切片（ADMIN；保留原文件）")
    @PostMapping("/{id}/rechunk")
    public Result<LawDocumentResponse> rechunk(@PathVariable("id") Long id) {
        SecurityUtils.requireAdmin();
        return Result.ok(lawKnowledgeService.rechunk(id));
    }

    @OpLog(module = "法律知识库", action = "删除文献")
    @Operation(summary = "删除文献及其切片")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id) {
        LoginUserDetails user = SecurityUtils.requireLoginUser();
        lawKnowledgeService.delete(user.getId(), id);
        return Result.ok();
    }
}
