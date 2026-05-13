package com.devtools.cryptorotate;

import java.util.List;

/**
 * 批量密钥生成请求（服务层）。
 * 线程安全：record 不可变，线程安全。
 */
public record BatchKeyRequest(
        String templateVersion,
        List<KeyRequest> requests
) {}
