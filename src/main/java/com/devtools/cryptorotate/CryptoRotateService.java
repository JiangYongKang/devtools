package com.devtools.cryptorotate;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.ECGenParameterSpec;
import java.time.LocalDate;
import java.util.*;

/**
 * 核心服务：密钥生成与轮换提示。
 * 线程安全：服务无状态，通过传入的 RandomSourceProvider 控制随机源；
 *   弃用日历为只读快照，读取路径