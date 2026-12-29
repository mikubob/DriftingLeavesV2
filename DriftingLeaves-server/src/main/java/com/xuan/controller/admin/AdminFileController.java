package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BatchIdsDTO;
import com.xuan.dto.FileQueryDTO;
import com.xuan.dto.FileUploadDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.media.IAudioMetadataService;
import com.xuan.service.media.IFileService;
import com.xuan.vo.media.AudioMetadataVO;
import com.xuan.vo.media.BatchFileResultsVO;
import com.xuan.vo.media.FileDetailVO;
import com.xuan.vo.media.FileVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 管理端文件库查询、上传、重解析和删除接口
 */
@Slf4j
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminFileController {

    private final IFileService fileService;
    private final IAudioMetadataService audioMetadataService;

    /**
     * 分页查询文件库
     *
     * @param fileQueryDTO 文件筛选和分页参数
     * @return 文件分页结果
     */
    @GetMapping("/files")
    @SaCheckPermission("blog:file:query")
    public Result<IPage<FileVO>> pageFiles(@Valid @ModelAttribute FileQueryDTO fileQueryDTO) {
        log.debug("分页查询文件，页码={}，每页条数={}", fileQueryDTO.getPage(), fileQueryDTO.getPageSize());
        return Result.ok(fileService.pageFiles(fileQueryDTO));
    }

    /**
     * 查看文件及已解析的音频信息
     *
     * @param fileId 文件 ID
     * @return 文件详情
     */
    @GetMapping("/files/{fileId}")
    @SaCheckPermission("blog:file:query")
    public Result<FileDetailVO> getFileById(
            @PathVariable Long fileId) {
        log.debug("查询文件详情，文件 ID={}", fileId);
        return Result.ok(fileService.getFileById(fileId));
    }

    /**
     * 上传单个文件，只把保存成功的文件 ID 交给审计切面
     *
     * @param files 表单中的全部文件
     * @param uploadDTO 文件用途和公开标记
     * @return 已保存的文件信息
     */
    @PostMapping(value = "/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckPermission("blog:file:upload")
    @OperationLog(value = OperationType.CREATE, target = "blog:file", targetId = "#result.data.fileId")
    public Result<FileVO> uploadFile(
            @RequestParam MultiValueMap<String, MultipartFile> files,
            @Valid @ModelAttribute FileUploadDTO uploadDTO) {
        // 同名和不同名的多个文件都要拒绝，不能只保存第一个。
        if (files.size() != 1 || !files.containsKey("file") || files.get("file").size() != 1) {
            throw new IllegalArgumentException("请上传单个文件");
        }
        FileVO file = fileService.uploadFile(files.getFirst("file"), uploadDTO);
        log.info("上传文件成功，文件 ID={}", file.getFileId());
        return Result.ok(file);
    }

    /**
     * 重新提取音频默认值，保留已保存的曲目
     *
     * @param fileId 原音频 ID
     * @return 最新解析结果
     */
    @PostMapping("/files/{fileId}/reparse")
    @SaCheckPermission({"blog:file:upload", "blog:file:query"})
    @OperationLog(value = OperationType.UPDATE, target = "blog:file", targetId = "#fileId")
    public Result<AudioMetadataVO> reparseAudio(
            @PathVariable Long fileId) {
        AudioMetadataVO metadata = audioMetadataService.reparseAudio(fileId);
        log.info("重新解析音频结束，文件 ID={}，解析状态={}", fileId, metadata.getParseStatus());
        return Result.ok(metadata);
    }

    /**
     * 批量删除文件，调用方按每一项的状态决定是否重试
     *
     * @param fileIds 以逗号分隔的文件 ID
     * @return 按输入顺序排列的删除结果
     */
    @DeleteMapping("/files")
    @SaCheckPermission("blog:file:delete")
    @OperationLog(value = OperationType.DELETE, target = "blog:file", targetId = "#fileIds")
    public Result<BatchFileResultsVO> batchDeleteFiles(
            @RequestParam("ids") @Size(min = 1, max = BatchIdsDTO.MAX_IDS) List<Long> fileIds) {
        BatchFileResultsVO results = fileService.batchDeleteFiles(fileIds);
        log.info("批量删除文件处理结束，数量={}", fileIds.size());
        return new Result<>("OK", "批次已处理", results, List.of());
    }

    /**
     * 按上传者范围预览原文件
     *
     * @param fileId 文件 ID
     * @param request 含可选 Range 头的读取请求
     * @param response 文件流或无响应体的区间错误
     */
    @GetMapping("/files/{fileId}/content")
    @SaCheckPermission("blog:file:query")
    public void readOriginalFile(
            @PathVariable Long fileId,
            HttpServletRequest request, HttpServletResponse response) {
        log.debug("预览原文件，文件 ID={}", fileId);
        fileService.readOriginalFile(fileId, request, response);
    }

    /**
     * 预览文章实际引用的附件
     *
     * @param articleId 文章 ID
     * @param fileId 文件 ID
     * @param request 含可选 Range 头的请求
     * @param response 文件流或区间错误
     */
    @GetMapping("/articles/{articleId}/files/{fileId}/content")
    @SaCheckPermission({"blog:article:query", "blog:file:query"})
    public void readArticleFile(
            @PathVariable Long articleId,
            @PathVariable Long fileId,
            HttpServletRequest request, HttpServletResponse response) {
        log.debug("预览文章附件，文章 ID={}，文件 ID={}", articleId, fileId);
        fileService.readArticleFile(articleId, fileId, request, response);
    }
}
