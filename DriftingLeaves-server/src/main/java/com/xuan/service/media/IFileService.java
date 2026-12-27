package com.xuan.service.media;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.dto.media.FileQueryDTO;
import com.xuan.dto.media.FileUploadDTO;
import com.xuan.entity.BlogFile;
import com.xuan.vo.media.FileDetailVO;
import com.xuan.vo.media.FileVO;
import org.springframework.web.multipart.MultipartFile;

/**
 * 后台文件库服务。
 */
public interface IFileService extends IService<BlogFile> {

    /**
     * 按当前账号可查询的上传者范围分页。
     *
     * @param queryDTO 文件筛选和分页参数
     * @return 不含文件内容的分页结果
     */
    Page<FileVO> list(FileQueryDTO queryDTO);

    /**
     * 查询范围内的文件和已有音频解析结果。
     *
     * @param fileId 文件 ID
     * @return 文件详情，不在范围内时按不存在处理
     */
    FileDetailVO detail(Long fileId);

    /**
     * 校验并保存当前账号上传的单个文件。
     *
     * @param file 上传的文件
     * @param uploadDTO 文件用途和公开标记
     * @return 保存后的文件信息
     */
    FileVO upload(MultipartFile file, FileUploadDTO uploadDTO);
}
