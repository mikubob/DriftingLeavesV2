package xyz.xuan.controller.admin;

import xyz.xuan.service.FileRecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 文件管理接口
 */
@RestController
@RequestMapping("/admin/files")
@RequiredArgsConstructor
public class FileController {

    private final FileRecordService fileRecordService;
}
