package com.xuan;

import com.xuan.result.Result;
import com.xuan.utils.IdUtil;
import com.xuan.vo.PublicUserVO;
import org.apache.ibatis.annotations.Mapper;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.classreading.SimpleMetadataReaderFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 检查生产包的顶层类型及接口边界，包含未注册为 Spring Bean 的普通类。
 */
class LayerStructureTest {

    /** 公共工具统一归属 common，避免在 domain 和 server 重建同名包。 */
    @Test
    void keepsUtilitiesInCommon() throws Exception {
        assertThat(productionTypes("utils", Result.class)).contains(IdUtil.class);
    }

    /**
     * Service 包只允许业务接口和对应实现，Mapper 包只允许数据访问接口。
     */
    @Test
    void keepsServiceAndMapperPackagesFocused() throws Exception {
        for (Class<?> type : productionTypes("service", DriftingLeavesApplication.class)) {
            if (type.getPackageName().endsWith(".impl")) {
                assertThat(type.getName()).matches("com\\.xuan\\.service\\.\\w+\\.impl\\.\\w+ServiceImpl");
                assertThat(type.isAnnotationPresent(Service.class)).as(type.getName()).isTrue();
            } else {
                assertThat(type.getName()).matches("com\\.xuan\\.service\\.\\w+\\.I[A-Z]\\w*Service");
                assertThat(type.isInterface()).as(type.getName()).isTrue();
                assertThat(type.getDeclaredClasses()).as(type.getName()).isEmpty();
                assertThat(type.getDeclaredFields()).as(type.getName()).isEmpty();
            }
        }
        for (Class<?> type : productionTypes("mapper", DriftingLeavesApplication.class)) {
            assertThat(type.getName()).matches("com\\.xuan\\.mapper\\.\\w+\\.\\w+Mapper");
            assertThat(type.isInterface() && type.isAnnotationPresent(Mapper.class)).as(type.getName()).isTrue();
            assertThat(type.getDeclaredClasses()).as(type.getName()).isEmpty();
        }
    }

    /**
     * 检查响应泛型与 VO 字段，避免文章、分类等接口再次嵌入表实体。
     */
    @Test
    void keepsEntitiesOutOfResponses() throws Exception {
        for (Class<?> type : productionTypes("controller", DriftingLeavesApplication.class)) {
            for (Method method : type.getDeclaredMethods()) {
                assertThat(method.getGenericReturnType().getTypeName())
                        .as(method.toString()).doesNotContain("com.xuan.entity.");
            }
        }
        for (Class<?> type : productionTypes("vo", PublicUserVO.class)) {
            for (Field field : type.getDeclaredFields()) {
                assertThat(field.getGenericType().getTypeName())
                        .as(field.toString()).doesNotContain("com.xuan.entity.");
            }
        }
    }

    /**
     * 仅扫描生产目录，VO 还要检查嵌套结构，其他包只检查顶层类型。
     *
     * @param layer 待检查的包名
     * @param anchor 对应模块的生产类
     * @return 生产类型列表，路径写错时直接使测试失败
     */
    private List<Class<?>> productionTypes(String layer, Class<?> anchor) throws IOException, ClassNotFoundException {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        SimpleMetadataReaderFactory readers = new SimpleMetadataReaderFactory();
        CodeSource tests = LayerStructureTest.class.getProtectionDomain().getCodeSource();
        List<Class<?>> types = new ArrayList<>();
        for (Resource resource : resolver.getResources("classpath*:com/xuan/" + layer + "/**/*.class")) {
            String name = readers.getMetadataReader(resource).getClassMetadata().getClassName();
            if ("vo".equals(layer) || !name.contains("$")) {
                Class<?> type = Class.forName(name, false, anchor.getClassLoader());
                CodeSource source = type.getProtectionDomain().getCodeSource();
                if (!source.equals(tests)) {
                    assertThat(source).as(name).isEqualTo(anchor.getProtectionDomain().getCodeSource());
                    types.add(type);
                }
            }
        }
        assertThat(types).as(layer).isNotEmpty();
        return types;
    }
}
