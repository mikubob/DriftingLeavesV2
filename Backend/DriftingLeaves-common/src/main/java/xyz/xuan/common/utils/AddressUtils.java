package xyz.xuan.common.utils;

import cn.hutool.core.util.StrUtil;
import lombok.Data;
import lombok.experimental.UtilityClass;
import org.lionsoul.ip2region.xdb.Header;
import org.lionsoul.ip2region.xdb.LongByteArray;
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
    private final Region UNKNOWN_REGION = new Region(null, null, null);

    /**
     * IP 归属地信息
     */
    @Data
    public static class Region {

        // 国家或地区
        private final String country;

        // 省份
        private final String province;

        // 城市
        private final String city;

        /**
         * 生成登录日志中的地区名称，省市同名时只显示一次
         *
         * @return 省市名称，省市未知时返回国家或地区
         */
        public String displayName() {
            String provinceAndCity = Stream.of(province, city).filter(Objects::nonNull).distinct()
                    .collect(Collectors.joining(" "));
            if (provinceAndCity.isEmpty()) {
                return country;
            }
            return provinceAndCity;
        }
    }

    /**
     * 按地址类型查询离线库
     *
     * @param ipAddressBytes 规范化后的 IP 字节
     * @return 归属地，未查到的字段为空
     */
    public Region getRegion(byte[] ipAddressBytes) {
        if (ipAddressBytes == null) {
            return UNKNOWN_REGION;
        }
        Searcher searcher;
        if (ipAddressBytes.length == 4) {
            searcher = IPv4.SEARCHER;
        } else if (ipAddressBytes.length == 16) {
            searcher = IPv6.SEARCHER;
        } else {
            return UNKNOWN_REGION;
        }
        if (searcher == null) {
            return UNKNOWN_REGION;
        }
        try {
            // 离线库前三列依次为国家或地区、省份、城市
            String[] regionFields = StrUtil.splitToArray(searcher.search(ipAddressBytes), "|");
            if (regionFields.length < 3) {
                return UNKNOWN_REGION;
            }
            return new Region(
                    normalizeRegionField(regionFields[0]),
                    removeRegionSuffix(regionFields[1]),
                    removeRegionSuffix(regionFields[2]));
        } catch (Exception exception) {
            LOGGER.log(System.Logger.Level.WARNING, "IP 归属地查询失败", exception);
            return UNKNOWN_REGION;
        }
    }

    /**
     * 加载离线归属地库并校验地址版本
     *
     * @param version      地址版本
     * @param databasePath 类路径下的离线库
     * @return 内存查询器，加载失败时为空
     */
    private Searcher loadRegionSearcher(Version version, String databasePath) {
        try (InputStream input = AddressUtils.class.getResourceAsStream(databasePath)) {
            if (input == null) {
                LOGGER.log(System.Logger.Level.WARNING, "未找到 IP 归属地库 {0}", databasePath);
                return null;
            }
            LongByteArray buffer = Searcher.loadContentFromInputStream(input);
            Header header = Searcher.loadHeaderFromBuffer(buffer);
            Searcher.verify(header, buffer.length());
            if (Version.fromHeader(header).id != version.id) {
                LOGGER.log(System.Logger.Level.WARNING, "IP 归属地库版本不匹配 {0}", databasePath);
                return null;
            }
            return Searcher.newWithBuffer(version, buffer);
        } catch (Exception exception) {
            LOGGER.log(System.Logger.Level.WARNING, "IP 归属地库加载失败 " + databasePath, exception);
            return null;
        }
    }

    /**
     * 清除离线库的未知地区占位值
     *
     * @param regionField 地区字段
     * @return 有效名称或空值
     */
    private String normalizeRegionField(String regionField) {
        String trimmedField = regionField.strip();
        if (StrUtil.equalsAnyIgnoreCase(trimmedField, "", "0", "Reserved")) {
            return null;
        }
        return trimmedField;
    }

    /**
     * 去除省、市、自治区和特别行政区后缀
     *
     * @param regionField 省市字段
     * @return 地区简称，未知时为空
     */
    private String removeRegionSuffix(String regionField) {
        String regionName = normalizeRegionField(regionField);
        if (regionName == null) {
            return null;
        }
        return regionName.replaceFirst("(壮族自治区|维吾尔自治区|回族自治区|自治区|特别行政区|省|市)$", "");
    }

    /**
     * 首次查询 IPv4 地址时加载对应的归属地库
     */
    private static final class IPv4 {
        private static final Searcher SEARCHER = loadRegionSearcher(Version.IPv4, "/ip2region/ip2region_v4.xdb");
    }

    /**
     * 首次查询 IPv6 地址时加载对应的归属地库
     */
    private static final class IPv6 {
        private static final Searcher SEARCHER = loadRegionSearcher(Version.IPv6, "/ip2region/ip2region_v6.xdb");
    }
}
