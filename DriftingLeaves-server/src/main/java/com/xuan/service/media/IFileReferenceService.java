package com.xuan.service.media;

import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.entity.BlogFileReference;

import java.util.List;

/**
 * 站内文件引用服务接口。
 */
public interface IFileReferenceService extends IService<BlogFileReference> {

    /**
     * 在账号事务中核验并替换头像引用。
     *
     * @param userId 目标账号 ID
     * @param avatar 公开头像地址，清空时为 null
     */
    void replaceAvatar(Long userId, String avatar);

    /**
     * 在账号事务中批量释放头像引用。
     *
     * @param ids 目标账号 ID 列表
     */
    void removeAvatarReferences(List<Long> ids);
}
