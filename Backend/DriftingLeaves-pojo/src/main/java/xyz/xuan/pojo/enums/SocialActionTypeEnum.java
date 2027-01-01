package xyz.xuan.pojo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 社交链接动作类型
 */
@Getter
@AllArgsConstructor
public enum SocialActionTypeEnum {

    OPEN_URL(1, "打开网址"),
    SEND_EMAIL(2, "发送邮件"),
    SHOW_QR_CODE(3, "展示二维码"),
    COPY_ACCOUNT(4, "复制账号");

    // 数据库和接口使用的数值
    private final int code;

    // 社交链接动作类型说明
    private final String description;
}
