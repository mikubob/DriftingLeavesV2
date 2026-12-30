package xyz.xuan.common.utils;

import cn.hutool.core.util.StrUtil;
import lombok.experimental.UtilityClass;
import org.lionsoul.ip2region.xdb.Searcher;
import org.lionsoul.ip2region.xdb.Version;

import java.io.InputStream;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * IP 归属地离线查询
 */
@UtilityClass
public class AddressUtils {

    private final System.Logger LOGGER = System.getLogger(AddressUtils.class.getName());
    private final Region UNKNOWN = new Region(null, null, null);

    /**
     * 访问统计使用的国家、省份和城市
     *
     * @param country  国家或地区
     * @param province 省份
     * @param city     城市
     */
    public record Region(String country, String province, String city) {

        /**
         * 合并省市供登录日志使用
         *
         * @return 省市名称，省市未知时返回国家或地区
         */
        public String displayName() {
            String location = Stream.of(province, city).filter(Objects::nonNull).distinct()
                    .collect(Collectors.joining(" "));
            if (location.isEmpty()) {
                return country;
            }
            return location;
        }
    }

    /**
     * 按地址类型查询离线库
     *
     * @param address 规范化后的 IP 字节
     * @return 归属地，未查到的字段为空
     */
    public Region getRegion(byte[] address) {
        if (address == null) {
            return UNKNOWN;
        }
        Searcher searcher;
        if (address.length == 4) {
            searcher = IPv4.SEARCHER;
        } else if (address.length == 16) {
            searcher = IPv6.SEARCHER;
        } else {
            return UNKNOWN;
        }
        if (searcher == null) {
            return UNKNOWN;
        }
        try {
            // ip2region 3.x 默认字段为国家、省份、城市、运营商和国家代码
            String[] fields = StrUtil.splitToArray(searcher.search(address), "|");
            if (fields.length < 3) {
                return UNKNOWN;
            }
            return new Region(normalize(fields[0]), shortName(fields[1]), shortName(fields[2]));
        } catch (Exception exception) {
            LOGGER.log(System.Logger.Level.WARNING, "IP 归属地查询失败", exception);
            return UNKNOWN;
        }
    }

    /**
     * 加载并校验离线库，缺少数据时不影响访问和登录
     *
     * @param version 地址版本
     * @param path    类路径下的离线库
     * @return 内存查询器，加载失败时为空
     */
    private Searcher load(Version version, String path) {
        try (InputStream input = AddressUtils.class.getResourceAsStream(path)) {
            if (input == null) {
                LOGGER.log(System.Logger.Level.WARNING, "未找到 IP 归属地库 {0}", path);
                return null;
            }
            var buffer = Searcher.loadContentFromInputStream(input);
            var header = Searcher.loadHeaderFromBuffer(buffer);
            Searcher.verify(header, buffer.length());
            if (Version.fromHeader(header).id != version.id) {
                LOGGER.log(System.Logger.Level.WARNING, "IP 归属地库版本不匹配 {0}", path);
                return null;
            }
            return Searcher.newWithBuffer(version, buffer);
        } catch (Exception exception) {
            LOGGER.log(System.Logger.Level.WARNING, "IP 归属地库加载失败 " + path, exception);
            return null;
        }
    }

    /**
     * 清除离线库的未知地区占位值
     *
     * @param field 地区字段
     * @return 有效名称或空值
     */
    private String normalize(String field) {
        String value = field.strip();
        if (StrUtil.equalsAnyIgnoreCase(value, "", "0", "Reserved")) {
            return null;
        }
        return value;
    }

    /**
     * 去掉省市和自治区后缀
     *
     * @param field 省市字段
     * @return 统计展示名称
     */
    private String shortName(String field) {
        String name = normalize(field);
        if (name == null) {
            return null;
        }
        return name.replaceFirst("(壮族自治区|维吾尔自治区|回族自治区|自治区|特别行政区|省|市)$", "");
    }

    // 按需加载，避免只查询 IPv4 时占用 IPv6 库的内存
    private static final class IPv4 {
        private static final Searcher SEARCHER = load(Version.IPv4, "/ip2region/ip2region_v4.xdb");
    }

    private static final class IPv6 {
        private static final Searcher SEARCHER = load(Version.IPv6, "/ip2region/ip2region_v6.xdb");
    }
}
