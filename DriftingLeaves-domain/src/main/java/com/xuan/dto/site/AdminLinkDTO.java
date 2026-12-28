package com.xuan.dto.site;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.Getter;

/**
 * 友链保存参数。
 */
@Getter
public class AdminLinkDTO extends SiteFormDTO {

    /**
     * 友链名称
     */
    @NotBlank
    @Size(max = 100)
    private final String linkName;

    /**
     * 友站地址
     */
    @NotBlank
    @Size(max = 2048)
    private final String url;

    /**
     * 公开头像
     */
    @Size(max = 2048)
    private final String avatar;

    /**
     * 友站简介
     */
    @Size(max = 255)
    private final String description;

    /**
     * 排序值
     */
    @NotNull
    private final Integer sortOrder;

    /**
     * 展示状态
     */
    @NotNull
    @Min(0)
    @Max(2)
    private final Integer status;

    /**
     * 申请人 ID，显式提交 null 时解绑
     */
    private Long applicantId;

    /**
     * 区分省略和主动解绑，不接受客户端直接设置标记。
     */
    @Getter(AccessLevel.NONE)
    private boolean applicantSpecified;

    /**
     * 判断编辑时是否需要处理绑定。
     *
     * @return 显式传入 null 也返回 true
     */
    public boolean hasApplicantId() {
        return applicantSpecified;
    }

    /**
     * 记录是否提交了申请人，编辑省略时保留已有绑定。
     *
     * @param applicantId 新的账号 ID 字符串或 null
     */
    public void setApplicantId(Object applicantId) {
        applicantSpecified = true;
        if (applicantId == null) {
            this.applicantId = null;
        } else if (applicantId instanceof String value && value.matches("[1-9][0-9]{0,18}")) {
            this.applicantId = Long.valueOf(value);
        } else {
            throw new IllegalArgumentException("申请人 ID 不合法");
        }
    }

    /**
     * 接收友链表单，校验字段类型。
     *
     * @param linkName 友链名称
     * @param url 友站地址
     * @param avatar 公开头像
     * @param description 友站简介
     * @param sortOrder 排序值
     * @param status 展示状态
     */
    @JsonCreator
    public AdminLinkDTO(
            @JsonProperty(value = "linkName", required = true) Object linkName,
            @JsonProperty(value = "url", required = true) Object url,
            @JsonProperty("avatar") Object avatar,
            @JsonProperty("description") Object description,
            @JsonProperty(value = "sortOrder", required = true) Object sortOrder,
            @JsonProperty(value = "status", required = true) Object status) {
        this.linkName = text(linkName);
        this.url = text(url);
        this.avatar = text(avatar);
        this.description = text(description);
        this.sortOrder = integer(sortOrder);
        this.status = integer(status);
    }
}
