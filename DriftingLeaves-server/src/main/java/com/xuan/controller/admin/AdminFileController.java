package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.media.FileQueryDTO;
import com.xuan.dto.media.FileUploadDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.media.IFileService;
import com.xuan.vo.media.FileDetailVO;
import com.xuan.vo.media.FileVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 管理端文件库查询和上传接口。
 */
@Slf4j
@RestController
@RequestMapping("/admin/files")
@RequiredArgsConstructor
public class AdminFileController {

    private final IFileService fileService;

    /**
     * 分页查询文件库。
     *
     * @param queryDTO 文件筛选和分页参数
     * @return 文件分页结果
     */
    @GetMapping
    @SaCheckPermission("blog:file:query")
    public Result<Page<FileVO>> list(@Valid @ModelAttribute FileQueryDTO queryDTO) {
        log.debug("分页查询文件，页码={}，每页条数={}", queryDTO.getPage(), queryDTO.getPageSize());
        return Result.ok(fileService.list(queryDTO));
    }

    /**
     * 查看文件及已解析的音频信息。
     *
     * @param fileId 文件 ID
     * @return 文件详情
     */
    @GetMapping("/{fileId}")
    @SaCheckPermission("blog:file:query")
    public Result<FileDetailVO> detail(
            @PathVariable @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String fileId) {
        log.debug("查询文件详情，文件 ID={}", fileId);
        return Result.ok(fileService.detail(Long.valueOf(fileId)));
    }

    /**
     * 上传单个文件，只把保存成功的文件 ID 交给审计切面。
     *
     * @param files 表单中的全部文件
     * @param uploadDTO 文件用途和公开标记
     * @return 已保存的文件信息
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckPermission("blog:file:upload")
    @OperationLog(value = OperationType.CREATE, target = "blog:file", targetId = "#result.data.fileId")
    public Result<FileVO> upload(@RequestParam MultiValueMap<String, MultipartFile> files,
                                 @Valid @ModelAttribute FileUploadDTO uploadDTO) {
        // 同名和不同名的多个文件都要拒绝，不能只保存第一个。
        if (files.size() != 1 || !files.containsKey("file") || files.get("file").size() != 1) {
            throw new IllegalArgumentException("请上传单个文件");
        }
        FileVO file = fileService.upload(files.getFirst("file"), uploadDTO);
        log.info("上传文件成功，文件 ID={}", file.getFileId());
        return Result.ok(file);
    }
}
