package com.devtools.ftquery;

/**
 * HTTP API 响应包装。
 * 线程安全：record 不可变，线程安全。
 */
public record FtQueryApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {

    /**
     * 创建成功响应。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param data 响应数据
     * @param <T> 数据类型
     * @return 成功响应
     */
    public static <T> FtQueryApiResponse<T> success(T data) {
        return new FtQueryApiResponse<>(true, data, null, null);
    }

    /**
     * 创建错误响应。
     * 转义完备性假设：错误消息不进行转义。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param errorCode 错误码
     * @param errorMessage 错误消息
     * @param <T> 数据类型
     * @return 错误响应
     */
    public static <T> FtQueryApiResponse<T> error(String errorCode, String errorMessage) {
        return new FtQueryApiResponse<>(false, null, errorCode, errorMessage);
    }

    /**
     * 构建结果视图。
     * 线程安全：record 不可变，线程安全。
     */
    public record BuildResultView(
            String dialect,
            String query,
            int nodeCount,
            int outputBytes
    ) {

        /**
         * 从服务层结果创建视图。
         * 转义完备性假设：无。
         * 拒绝策略：无。
         * 最坏情况树遍历节点数上界：O(1)。
         *
         * @param result 服务层结果
         * @return 视图
         */
        public static BuildResultView from(FtQueryBuildResult result) {
            return new BuildResultView(
                    result.dialect(),
                    result.query(),
                    result.nodeCount(),
                    result.outputBytes()
            );
        }
    }
}
