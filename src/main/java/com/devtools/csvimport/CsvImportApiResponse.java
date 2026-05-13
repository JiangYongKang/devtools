package com.devtools.csvimport;

/**
 * CSV 导入 API 响应包装器。
 *
 * <p>反压与背压回调契约：本对象为不可变值对象，用于 HTTP 响应序列化。
 * <p>引用字符转义假设：所有字段按标准 JSON 序列化处理。
 * <p>最坏情况单行长上界：内存占用随 data 字段大小线性增长。
 *
 * @param success 是否成功
 * @param data 响应数据（成功时）
 * @param errorCode 错误码（失败时）
 * @param errorMessage 错误消息（失败时）
 * @param <T> 数据类型
 */
public record CsvImportApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {
    public static <T> CsvImportApiResponse<T> success(T data) {
        return new CsvImportApiResponse<>(true, data, null, null);
    }

    public static <T> CsvImportApiResponse<T> error(String errorCode, String errorMessage) {
        return new CsvImportApiResponse<>(false, null, errorCode, errorMessage);
    }
}
