package com.devtools.csvimport;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * 编码探测器。
 *
 * <p>反压与背压回调契约：本对象为无状态工具类，多线程安全。
 * <p>引用字符转义假设：BOM 字节序列按标准识别，不含转义语义。
 * <p>最坏情况单行长上界：探测仅读取前 probeBytes 字节，不加载全量数据。
 */
public class EncodingDetector {

    private static final byte[] BOM_UTF8 = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final byte[] BOM_UTF16_LE = {(byte) 0xFF, (byte) 0xFE};
    private static final byte[] BOM_UTF16_BE = {(byte) 0xFE, (byte) 0xFF};
    private static final byte[] BOM_UTF32_LE = {(byte) 0xFF, (byte) 0xFE, (byte) 0x00, (byte) 0x00};
    private static final byte[] BOM_UTF32_BE = {(byte) 0x00, (byte) 0x00, (byte) 0xFE, (byte) 0xFF};

    /**
     * 探测字节数组的编码。
     *
     * <p>探测策略：
     * <ul>
     *   <li>首先检查 BOM（字节顺序标记）</li>
     *   <li>无 BOM 时使用启发式检测</li>
     *   <li>无法确定时默认 UTF-8</li>
     * </ul>
     *
     * @param data 字节数组
     * @param probeBytes 探测字节数
     * @return 探测到的编码
     */
    public static Charset detect(byte[] data, int probeBytes) {
        if (data == null || data.length == 0) {
            return StandardCharsets.UTF_8;
        }

        int effectiveProbe = Math.min(probeBytes, data.length);
        byte[] probe = Arrays.copyOf(data, effectiveProbe);

        if (startsWith(probe, BOM_UTF32_LE)) {
            return Charset.forName("UTF-32LE");
        }
        if (startsWith(probe, BOM_UTF32_BE)) {
            return Charset.forName("UTF-32BE");
        }
        if (startsWith(probe, BOM_UTF8)) {
            return StandardCharsets.UTF_8;
        }
        if (startsWith(probe, BOM_UTF16_LE)) {
            return StandardCharsets.UTF_16LE;
        }
        if (startsWith(probe, BOM_UTF16_BE)) {
            return StandardCharsets.UTF_16BE;
        }

        if (isValidUtf8(probe)) {
            return StandardCharsets.UTF_8;
        }

        return Charset.forName("GBK");
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean isValidUtf8(byte[] data) {
        int i = 0;
        while (i < data.length) {
            byte b = data[i];
            if ((b & 0x80) == 0) {
                i++;
            } else if ((b & 0xE0) == 0xC0) {
                if (i + 1 >= data.length) return false;
                if ((data[i + 1] & 0xC0) != 0x80) return false;
                i += 2;
            } else if ((b & 0xF0) == 0xE0) {
                if (i + 2 >= data.length) return false;
                if ((data[i + 1] & 0xC0) != 0x80) return false;
                if ((data[i + 2] & 0xC0) != 0x80) return false;
                i += 3;
            } else if ((b & 0xF8) == 0xF0) {
                if (i + 3 >= data.length) return false;
                if ((data[i + 1] & 0xC0) != 0x80) return false;
                if ((data[i + 2] & 0xC0) != 0x80) return false;
                if ((data[i + 3] & 0xC0) != 0x80) return false;
                i += 4;
            } else {
                return false;
            }
        }
        return true;
    }
}
