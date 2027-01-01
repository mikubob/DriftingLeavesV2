package xyz.xuan.server.service;

import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.dto.admin.SkillDTO;
import xyz.xuan.pojo.dto.admin.SkillQueryDTO;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.vo.admin.CvGroupVO;
import xyz.xuan.pojo.vo.admin.SkillVO;
import xyz.xuan.pojo.vo.cv.PublicSkillGroupVO;
import xyz.xuan.pojo.vo.cv.PublicSkillVO;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.when;

/**
 * 在独立内存库验证技能维护和公开展示
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "spring.datasource.type=org.springframework.jdbc.datasource.SimpleDriverDataSource",
        "spring.datasource.url=jdbc:h2:mem:skill;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@Sql(statements = {
        """
        CREATE TABLE skill_group (
            id BIGINT AUTO_INCREMENT PRIMARY KEY, name VARCHAR UNIQUE, order_num INT DEFAULT 0,
            create_time TIMESTAMP, update_time TIMESTAMP
        );
        """,
        "INSERT INTO skill_group (name, order_num) VALUES ('开发', 2), ('设计', 1), ('其他', 1), ('工具', 0)",
        """
        CREATE TABLE skill (
            id BIGINT AUTO_INCREMENT PRIMARY KEY, group_id BIGINT, name VARCHAR, description VARCHAR,
            proficiency INT, icon_type INT, icon VARCHAR, order_num INT DEFAULT 0, is_visible INT DEFAULT 1,
            create_time TIMESTAMP, update_time TIMESTAMP
        );
        """,
        """
        INSERT INTO skill (group_id, name, description, proficiency, icon_type, icon, order_num, is_visible) VALUES
            (1, 'Java', NULL, 100, 1, 'java', 2, 1), (1, 'SQL', NULL, 2, 2, 'cv/sql.png', 1, 1),
            (1, 'Go', NULL, 0, 2, 'cv/deleted.png', 1, 1), (2, '绘图', NULL, 50, 1, 'pen', 0, 1),
            (3, '隐藏', '说明', 80, 1, 'tool', 5, 0);
        """
})
@Sql(statements = "DROP TABLE skill, skill_group", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class SkillServiceTest {

    @Autowired
    private SkillService skillService;

    @Autowired
    private SkillGroupService skillGroupService;

    @Autowired
    private Validator validator;

    @MockitoBean
    private FileRecordService fileRecordService;

    /**
     * 简历只展示有可见技能的分组，两级同序按 ID 排列，失效图标不返回原键
     */
    @Test
    void shouldOrderVisibleSkillsAndSignOnlyCustomIcons() {
        when(fileRecordService.getImageUrls(List.of("cv/sql.png", "cv/deleted.png")))
                .thenReturn(Map.of("cv/sql.png", "signed"));
        List<PublicSkillGroupVO> groups = skillService.getPublicSkills();
        assertThat(groups).extracting(PublicSkillGroupVO::getGroupName).containsExactly("设计", "开发");
        List<PublicSkillVO> skills = groups.getLast().getSkills();
        assertThat(skills).extracting(PublicSkillVO::getId).containsExactly(2L, 3L, 1L);
        assertThat(skills).extracting(PublicSkillVO::getIcon).containsExactly("signed", null, "java");

        skillService.updateSkillVisibility(List.of(5L, 5L), 1);
        groups = skillService.getPublicSkills();
        assertThat(groups).extracting(PublicSkillGroupVO::getGroupId).containsExactly(2L, 3L, 1L);
    }

    /**
     * 隐藏技能仍阻止整批删组，换组可清空说明并保留排序和显隐
     */
    @Test
    void shouldMoveHiddenSkillBeforeDeletingGroup() {
        BusinessException conflict = catchThrowableOfType(BusinessException.class,
                () -> skillGroupService.deleteSkillGroups(List.of(3L, 4L)));
        assertThat(conflict.getCode()).isEqualTo(409);
        SkillDTO form = new SkillDTO();
        form.setGroupId(4L);
        form.setName("工具");
        form.setProficiency(0);
        form.setIconType(1);
        form.setIcon("tool");
        skillService.updateSkill(5L, form);
        skillGroupService.deleteSkillGroups(List.of(3L, 99L));
        List<CvGroupVO> groups = skillGroupService.getSkillGroups();
        assertThat(groups).extracting(CvGroupVO::getId).containsExactly(4L, 2L, 1L);
        SkillVO skill = skillService.getSkillDetail(5L);
        assertThat(skill.getGroupId()).isEqualTo(4L);
        assertThat(skill.getDescription()).isNull();
        assertThat(skill.getOrderNum()).isEqualTo(5);
        assertThat(skill.getIsVisible()).isZero();
    }

    /**
     * 新图片须登记为技能图标，后台按名称原文搜索并保留对象键
     */
    @Test
    void shouldCheckImagePurposeAndReturnPreviewSeparately() {
        SkillDTO form = new SkillDTO();
        form.setGroupId(1L);
        form.setName(" Java_SQL ");
        form.setProficiency(100);
        form.setIconType(2);
        form.setIcon("cv/new.png");
        BusinessException invalid = catchThrowableOfType(BusinessException.class, () -> skillService.addSkill(form));
        assertThat(invalid.getCode()).isEqualTo(400);
        when(fileRecordService.hasImages(Map.of(UploadEnum.SKILL_ICON, "cv/new.png"))).thenReturn(true);
        when(fileRecordService.getImageUrls(List.of("cv/new.png"))).thenReturn(Map.of("cv/new.png", "signed"));
        Long skillId = skillService.addSkill(form);
        SkillQueryDTO query = new SkillQueryDTO();
        query.setGroupId(1L);
        query.setIsVisible(1);
        query.setKeyword(" _ ");
        PageResult<SkillVO> page = skillService.getSkillPage(query);
        assertThat(page.getTotal()).isEqualTo(1);
        SkillVO skill = page.getRows().getFirst();
        assertThat(skill.getId()).isEqualTo(skillId);
        assertThat(skill.getName()).isEqualTo("Java_SQL");
        assertThat(skill.getIcon()).isEqualTo("cv/new.png");
        assertThat(skill.getIconUrl()).isEqualTo("signed");
        assertThat(skill.getOrderNum()).isZero();

        form.setIcon("cv/deleted.png");
        skillService.updateSkill(3L, form);
        SkillVO deletedIcon = skillService.getSkillDetail(3L);
        assertThat(deletedIcon.getIconUrl()).isNull();
    }

    /**
     * 排序和显隐缺少目标时整批回滚
     */
    @Test
    void shouldRollBackChangesWhenTargetMissing() {
        OrderItemDTO first = new OrderItemDTO();
        first.setId(1L);
        first.setOrderNum(8);
        OrderItemDTO missing = new OrderItemDTO();
        missing.setId(99L);
        missing.setOrderNum(3);
        BusinessException groupError = catchThrowableOfType(BusinessException.class,
                () -> skillGroupService.updateSkillGroupOrder(List.of(first, missing)));
        BusinessException orderError = catchThrowableOfType(BusinessException.class,
                () -> skillService.updateSkillOrder(List.of(first, missing)));
        BusinessException visibilityError = catchThrowableOfType(BusinessException.class,
                () -> skillService.updateSkillVisibility(List.of(1L, 99L), 0));
        assertThat(groupError.getCode()).isEqualTo(404);
        assertThat(orderError.getCode()).isEqualTo(404);
        assertThat(visibilityError.getCode()).isEqualTo(404);
        List<CvGroupVO> groups = skillGroupService.getSkillGroups();
        assertThat(groups.getLast().getOrderNum()).isEqualTo(2);
        SkillVO skill = skillService.getSkillDetail(1L);
        assertThat(skill.getOrderNum()).isEqualTo(2);
        assertThat(skill.getIsVisible()).isEqualTo(1);
    }

    /**
     * 熟练度允许两个边界，内置名称拒绝图片路径
     */
    @Test
    void shouldValidateProficiencyAndBuiltInIcon() {
        SkillDTO form = new SkillDTO();
        form.setGroupId(1L);
        form.setName("Java");
        form.setIconType(1);
        form.setIcon("java-21");
        form.setProficiency(0);
        assertThat(validator.validate(form)).isEmpty();
        form.setProficiency(100);
        assertThat(validator.validate(form)).isEmpty();
        form.setIcon("cv/java.png");
        form.setProficiency(101);
        assertThat(validator.validate(form)).extracting(error -> error.getPropertyPath().toString())
                .containsExactlyInAnyOrder("iconValid", "proficiency");
    }
}
