package xyz.xuan.server.service;

import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.ExperienceDTO;
import xyz.xuan.pojo.dto.admin.ExperienceQueryDTO;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.vo.admin.ExperienceDetailVO;
import xyz.xuan.pojo.vo.admin.ExperienceListVO;
import xyz.xuan.pojo.vo.admin.ExperienceTypeVO;
import xyz.xuan.pojo.vo.cv.PublicExperienceTypeVO;
import xyz.xuan.pojo.vo.cv.PublicExperienceVO;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.when;

/**
 * 在独立内存库验证经历维护和公开展示
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "spring.datasource.type=org.springframework.jdbc.datasource.SimpleDriverDataSource",
        "spring.datasource.url=jdbc:h2:mem:experience;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@Sql(statements = {
        """
        CREATE TABLE experience_type (
            id BIGINT AUTO_INCREMENT PRIMARY KEY, name VARCHAR UNIQUE, order_num INT DEFAULT 0,
            create_time TIMESTAMP, update_time TIMESTAMP
        );
        """,
        "INSERT INTO experience_type (name, order_num) VALUES ('项目', 2), ('教育', 1), ('工作', 1), ('其他', 0)",
        """
        CREATE TABLE experience (
            id BIGINT AUTO_INCREMENT PRIMARY KEY, type_id BIGINT, title VARCHAR, subtitle VARCHAR,
            logo VARCHAR, content_md VARCHAR, content_html VARCHAR, external_url VARCHAR, start_date DATE,
            end_date DATE, order_num INT DEFAULT 0, is_visible INT DEFAULT 1, create_time TIMESTAMP, update_time TIMESTAMP
        );
        """,
        """
        INSERT INTO experience (type_id, title, subtitle, logo, start_date, order_num, is_visible) VALUES
            (1, '甲', NULL, 'cv/deleted.png', '2025-01-01', 2, 1), (1, '乙', '设计', NULL, '2025-01-01', 1, 1),
            (1, '丙', NULL, NULL, '2025-01-01', 1, 1), (2, '学校', NULL, NULL, '2024-01-01', 0, 1),
            (3, '隐藏', NULL, NULL, '2025-01-01', 0, 0);
        """
})
@Sql(statements = "DROP TABLE experience, experience_type", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ExperienceServiceTest {

    @Autowired
    private ExperienceService experienceService;

    @Autowired
    private ExperienceTypeService experienceTypeService;

    @Autowired
    private Validator validator;

    @MockitoBean
    private FileRecordService fileRecordService;

    /**
     * 两级同序时均按 ID 升序，空类型及隐藏经历不公开，失效图片不返回对象键
     */
    @Test
    void shouldOrderVisibleExperiencesAndSkipEmptyTypes() {
        List<PublicExperienceTypeVO> types = experienceService.getPublicExperiences();
        assertThat(types).extracting(PublicExperienceTypeVO::getTypeName).containsExactly("教育", "项目");
        List<PublicExperienceVO> projects = types.getLast().getExperiences();
        assertThat(projects).extracting(PublicExperienceVO::getId).containsExactly(2L, 3L, 1L);
        assertThat(projects.getLast().getLogo()).isNull();

        experienceService.updateExperienceVisibility(List.of(5L, 5L), 1);
        types = experienceService.getPublicExperiences();
        assertThat(types).extracting(PublicExperienceTypeVO::getTypeId).containsExactly(2L, 3L, 1L);
    }

    /**
     * 新增校验 Logo 用途，后台保留原文，公开详情只展示过滤后的 HTML
     */
    @Test
    void shouldValidateLogoAndRenderOnlySafeHtml() {
        ExperienceDTO form = new ExperienceDTO();
        form.setTypeId(4L);
        form.setTitle(" 山野手记 ");
        form.setSubtitle("开发_设计");
        form.setStartDate(LocalDate.of(2025, 9, 1));
        form.setLogo("cv/logo.png");
        form.setContentMd("**路线**<script>unsafe()</script> [链接](javascript:bad)");
        BusinessException invalidImage = catchThrowableOfType(BusinessException.class,
                () -> experienceService.addExperience(form));
        assertThat(invalidImage.getCode()).isEqualTo(400);

        when(fileRecordService.hasImages(Map.of(UploadEnum.EXPERIENCE_LOGO, "cv/logo.png"))).thenReturn(true);
        when(fileRecordService.getImageUrls(List.of("cv/logo.png", "cv/deleted.png")))
                .thenReturn(Map.of("cv/logo.png", "signed"));
        Long experienceId = experienceService.addExperience(form);
        ExperienceDetailVO detail = experienceService.getExperienceDetail(experienceId);
        assertThat(detail.getContentMd()).isEqualTo(form.getContentMd());
        assertThat(detail.getIsVisible()).isEqualTo(1);
        assertThat(detail.getOrderNum()).isZero();
        List<PublicExperienceTypeVO> types = experienceService.getPublicExperiences();
        PublicExperienceVO item = types.getFirst().getExperiences().getFirst();
        assertThat(item.getTitle()).isEqualTo("山野手记");
        assertThat(item.getLogo()).isEqualTo("signed");
        assertThat(item.getEndDate()).isNull();
        assertThat(item.getContentHtml()).contains("<strong>路线</strong>").doesNotContain("script", "unsafe");

        ExperienceQueryDTO query = new ExperienceQueryDTO();
        query.setKeyword("设计");
        query.setTypeId(4L);
        query.setIsVisible(1);
        PageResult<ExperienceListVO> page = experienceService.getExperiencePage(query);
        assertThat(page.getRows()).extracting(ExperienceListVO::getId).containsExactly(experienceId);
    }

    /**
     * 批量删除类型检查隐藏项，经历换组后可删除原类型，编辑可清空日期及详情
     */
    @Test
    void shouldRejectReferencedTypesUntilExperienceMoves() {
        BusinessException conflict = catchThrowableOfType(BusinessException.class,
                () -> experienceTypeService.deleteExperienceTypes(List.of(3L, 4L)));
        assertThat(conflict.getCode()).isEqualTo(409);
        ExperienceDTO form = new ExperienceDTO();
        form.setTypeId(4L);
        form.setTitle("新经历");
        form.setStartDate(LocalDate.of(2025, 1, 1));
        form.setEndDate(form.getStartDate());
        form.setContentMd("**详情**");
        experienceService.updateExperience(5L, form);
        experienceTypeService.deleteExperienceTypes(List.of(3L));
        List<ExperienceTypeVO> types = experienceTypeService.getExperienceTypes();
        assertThat(types).extracting(ExperienceTypeVO::getId).containsExactly(4L, 2L, 1L);

        form.setContentMd(null);
        form.setEndDate(null);
        experienceService.updateExperience(5L, form);
        ExperienceDetailVO detail = experienceService.getExperienceDetail(5L);
        assertThat(detail.getIsVisible()).isZero();
        assertThat(detail.getEndDate()).isNull();
        assertThat(detail.getContentMd()).isNull();
        experienceService.updateExperienceVisibility(List.of(5L), 1);
        List<PublicExperienceTypeVO> groups = experienceService.getPublicExperiences();
        assertThat(groups.getFirst().getExperiences().getFirst().getContentHtml()).isNull();
    }

    /**
     * 缺失排序或显隐目标时整批回滚，已删除的目标可重复删除
     */
    @Test
    void shouldRollBackPartialChangesAndAllowRepeatedDelete() {
        OrderItemDTO first = new OrderItemDTO();
        first.setId(1L);
        first.setOrderNum(8);
        OrderItemDTO missing = new OrderItemDTO();
        missing.setId(99L);
        missing.setOrderNum(3);
        BusinessException orderError = catchThrowableOfType(BusinessException.class,
                () -> experienceService.updateExperienceOrder(List.of(first, missing)));
        BusinessException visibilityError = catchThrowableOfType(BusinessException.class,
                () -> experienceService.updateExperienceVisibility(List.of(1L, 99L), 0));
        assertThat(orderError.getCode()).isEqualTo(404);
        assertThat(visibilityError.getCode()).isEqualTo(404);
        ExperienceDetailVO detail = experienceService.getExperienceDetail(1L);
        assertThat(detail.getOrderNum()).isEqualTo(2);
        assertThat(detail.getIsVisible()).isEqualTo(1);
        experienceService.deleteExperiences(List.of(1L, 2L));
        experienceService.deleteExperiences(List.of(1L, 2L, 3L));
        List<PublicExperienceTypeVO> types = experienceService.getPublicExperiences();
        assertThat(types).extracting(PublicExperienceTypeVO::getTypeId).containsExactly(2L);
    }

    /**
     * 日期可同日，Markdown 按 UTF-8 字节计，外链只接受 HTTP(S)
     */
    @Test
    void shouldValidateDatesContentBytesAndExternalUrl() {
        ExperienceDTO form = new ExperienceDTO();
        form.setTypeId(1L);
        form.setTitle("项目");
        form.setStartDate(LocalDate.of(2026, 1, 1));
        form.setEndDate(form.getStartDate());
        form.setExternalUrl("https://example.com");
        form.setContentMd("中".repeat(21845));
        assertThat(validator.validate(form)).isEmpty();
        form.setEndDate(form.getStartDate().minusDays(1));
        form.setContentMd(form.getContentMd() + "a");
        form.setExternalUrl("javascript:bad");
        assertThat(validator.validate(form)).extracting(error -> error.getPropertyPath().toString())
                .containsExactlyInAnyOrder("contentSizeValid", "dateRangeValid", "externalUrlValid");
    }
}
