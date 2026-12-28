package com.xuan.vo;

import lombok.Data;

/**
 * 互动署名，只展示公开的账号信息。
 */
@Data
public class PublicUserVO {

    /**
     * 公开账号 ID
     */
    private Long userId;

    /**
     * 公开昵称
     */
    private String nickname;

    /**
     * 头像地址，未设置时为空
     */
    private String avatar;
}
