package com.devtools.ugcreport;

import java.util.List;

/**
 * UGC 举报工单批量导入请求体。
 * 与单条请求共用字段；批量部分失败时返回 partialFailures。
 */
public record UgcReportBatchApiRequest(
        List<UgcReportApiRequest> items) {
}
