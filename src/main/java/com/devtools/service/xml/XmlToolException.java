package com.devtools.service.xml;

// XML 工具异常：含稳定错误码、节点路径（如 /root/child）及行列定位信息。
public class XmlToolException extends RuntimeException {

    private final String errorCode;
    private final String nodePath;
    private final Integer lineNumber;
    private final Integer columnNumber;

    public XmlToolException(String errorCode, String message, String nodePath) {
        super(message);
        this.errorCode = errorCode;
        this.nodePath = nodePath;
        this.lineNumber = null;
        this.columnNumber = null;
    }

    public XmlToolException(String errorCode, String message, String nodePath, Integer lineNumber, Integer columnNumber) {
        super(message);
        this.errorCode = errorCode;
        this.nodePath = nodePath;
        this.lineNumber = lineNumber;
        this.columnNumber = columnNumber;
    }

    public XmlToolException(String errorCode, String message, String nodePath, Integer lineNumber, Integer columnNumber, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.nodePath = nodePath;
        this.lineNumber = lineNumber;
        this.columnNumber = columnNumber;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getNodePath() {
        return nodePath;
    }

    public Integer getLineNumber() {
        return lineNumber;
    }

    public Integer getColumnNumber() {
        return columnNumber;
    }
}
