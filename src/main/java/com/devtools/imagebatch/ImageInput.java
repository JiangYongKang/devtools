package com.devtools.imagebatch;

/**
 * 图像输入引用。
 * 
 * 契约：
 * - 不在领域层持久化用户原图全量字节
 * - 仅存储引用和摘要用于对账
 * 
 * 线程安全：记录不可变，多线程安全
 */
public record ImageInput(
        /**
         * 输入唯一标识。
         */
        String id,

        /**
         * 对象存储位置。
         */
        String storageRef,

        /**
         * 输入摘要（如 SHA-256）。
         * 用于 CDN 回源一致性和对账
         */
        String digest,

        /**
         * 声明的宽度（像素）。
         * null 表示需要探测
         */
        Integer declaredWidth,

        /**
         * 声明的高度（像素）。
         */
        Integer declaredHeight,

        /**
         * 声明的 MIME 类型。
         */
        String declaredMimeType,

        /**
         * 文件头字节（用于探测）。
         * 仅最小必要字节，不全量存储
         */
        byte[] headerBytes
) {
}
