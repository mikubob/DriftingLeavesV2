package xyz.xuan.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 博客图形验证码
 */
@Data
@AllArgsConstructor
public class CaptchaVO {

    // 图形验证码标识
    private String captchaId;

    // PNG 图片 Data URL
    private String image;
}
