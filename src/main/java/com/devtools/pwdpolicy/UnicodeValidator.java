package com.devtools.pwdpolicy;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class UnicodeValidator {

    /**
     * 检查字符串是否包含非法 Unicode 字符。
     *
     * <p>非法 Unicode 定义：
     * - Unicode 替代对不完整（高代理项后无低代理项或反之）
     * - 非字符码点（U+FFFE, U+FFFF 及各平面末尾非字符）
     * - 控制字符（除了 TAB/LF/CR/TAB 之外）
     *
     * <p>最坏情况字符类扫描时间上界：O(n)，n 为字符串长度。
     *
     * <p>线程安全：纯函数，无状态。
     *
     * @param s 输入字符串
     * @return 是否包含非法 Unicode
     */
    public static boolean hasIllegalUnicode(String s) {
        if (s == null) return false;

        int len = s.length();
        for (int i = 0; i < len; i++) {
            char c = s.charAt(i);

            if (Character.isHighSurrogate(c)) {
                if (i + 1 >= len || !Character.isLowSurrogate(s.charAt(i + 1))) {
                    return true;
                }
                i++;
            } else if (Character.isLowSurrogate(c)) {
                return true;
            }

            int codePoint = s.codePointAt(i);

            if (isNonCharacter(codePoint)) {
                return true;
            }

            if (Character.isISOControl(c) && !isAllowedControl(c)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNonCharacter(int codePoint) {
        if ((codePoint >= 0xFDD0 && codePoint <= 0xFDEF) {
            return true;
        }
        int plane = codePoint >> 16;
        int offset = codePoint & 0xFFFF;
        return offset == 0xFFFE || offset == 0xFFFF;
    }

    private static boolean isAllowedControl(char c) {
        return c == '\t' || c == '\n' || c == '\r';
    }
}
