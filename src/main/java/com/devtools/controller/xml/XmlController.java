package com.devtools.controller.xml;

import com.devtools.service.xml.XmlCompressRequest;
import com.devtools.service.xml.XmlFormatRequest;
import com.devtools.service.xml.XmlStructureResult;
import com.devtools.service.xml.XmlToolException;
import com.devtools.service.xml.XmlToolResult;
import com.devtools.service.xml.XmlToolService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// REST 控制器：仅做参数绑定、转换和状态码映射，核心逻辑委托给 XmlToolService。
@RestController
@RequestMapping("/api/xml")
public class XmlController {

    private final XmlToolService xmlToolService;

    @Autowired
    public XmlController(XmlToolService xmlToolService) {
        this.xmlToolService = xmlToolService;
    }

    @PostMapping("/format")
    public ResponseEntity<?> format(@RequestBody XmlApiRequest request) {
        try {
            if (request == null || request.xmlString() == null || request.xmlString().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(XmlErrorResponse.create("NULL_INPUT", "xmlString is required", "", null, null));
            }

            XmlFormatRequest.IndentType indentType = parseIndentType(request.indentType());
            int indentWidth = parseIndentWidth(request.indentWidth());
            XmlFormatRequest.DeclarationPolicy declarationPolicy = parseDeclarationPolicy(request.declarationPolicy());
            XmlFormatRequest.CommentPolicy commentPolicy = parseCommentPolicy(request.commentPolicy());
            boolean includeStructure = parseIncludeStructure(request.includeStructure());

            XmlFormatRequest serviceRequest = new XmlFormatRequest(
                    request.xmlString(),
                    indentType,
                    indentWidth,
                    declarationPolicy,
                    commentPolicy,
                    includeStructure
            );

            XmlToolResult result = xmlToolService.format(serviceRequest);
            XmlStructureApiResult structureApi = mapStructure(result.structure());
            return ResponseEntity.ok(XmlSuccessResponse.create(result.output(), structureApi));
        } catch (XmlToolException e) {
            return ResponseEntity.badRequest()
                    .body(XmlErrorResponse.create(
                            e.getErrorCode(),
                            e.getMessage(),
                            e.getNodePath(),
                            e.getLineNumber(),
                            e.getColumnNumber()
                    ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(XmlErrorResponse.create("INVALID_PARAMETER", e.getMessage(), "", null, null));
        }
    }

    @PostMapping("/compress")
    public ResponseEntity<?> compress(@RequestBody XmlApiRequest request) {
        try {
            if (request == null || request.xmlString() == null || request.xmlString().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(XmlErrorResponse.create("NULL_INPUT", "xmlString is required", "", null, null));
            }

            XmlFormatRequest.DeclarationPolicy declarationPolicy = parseDeclarationPolicy(request.declarationPolicy());
            XmlFormatRequest.CommentPolicy commentPolicy = parseCommentPolicy(request.commentPolicy());
            boolean includeStructure = parseIncludeStructure(request.includeStructure());

            XmlCompressRequest serviceRequest = new XmlCompressRequest(
                    request.xmlString(),
                    declarationPolicy,
                    commentPolicy,
                    includeStructure
            );

            XmlToolResult result = xmlToolService.compress(serviceRequest);
            XmlStructureApiResult structureApi = mapStructure(result.structure());
            return ResponseEntity.ok(XmlSuccessResponse.create(result.output(), structureApi));
        } catch (XmlToolException e) {
            return ResponseEntity.badRequest()
                    .body(XmlErrorResponse.create(
                            e.getErrorCode(),
                            e.getMessage(),
                            e.getNodePath(),
                            e.getLineNumber(),
                            e.getColumnNumber()
                    ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(XmlErrorResponse.create("INVALID_PARAMETER", e.getMessage(), "", null, null));
        }
    }

    private XmlStructureApiResult mapStructure(XmlStructureResult structure) {
        if (structure == null) {
            return null;
        }
        return new XmlStructureApiResult(
                structure.rootElementName(),
                structure.totalElements(),
                structure.maxDepth(),
                structure.elementPaths()
        );
    }

    private XmlFormatRequest.IndentType parseIndentType(String indentType) {
        if (indentType == null || indentType.isBlank()) {
            return XmlFormatRequest.IndentType.SPACE;
        }
        try {
            return XmlFormatRequest.IndentType.valueOf(indentType.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid indentType: " + indentType + ". Must be 'SPACE' or 'TAB'");
        }
    }

    private int parseIndentWidth(Integer indentWidth) {
        if (indentWidth == null) {
            return 2;
        }
        if (indentWidth < 1 || indentWidth > 8) {
            throw new IllegalArgumentException("indentWidth must be between 1 and 8");
        }
        return indentWidth;
    }

    private XmlFormatRequest.DeclarationPolicy parseDeclarationPolicy(String policy) {
        if (policy == null || policy.isBlank()) {
            return XmlFormatRequest.DeclarationPolicy.KEEP;
        }
        try {
            return XmlFormatRequest.DeclarationPolicy.valueOf(policy.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid declarationPolicy: " + policy + ". Must be 'KEEP', 'REMOVE', or 'REWRITE'");
        }
    }

    private XmlFormatRequest.CommentPolicy parseCommentPolicy(String policy) {
        if (policy == null || policy.isBlank()) {
            return XmlFormatRequest.CommentPolicy.KEEP;
        }
        try {
            return XmlFormatRequest.CommentPolicy.valueOf(policy.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid commentPolicy: " + policy + ". Must be 'KEEP' or 'REMOVE'");
        }
    }

    private boolean parseIncludeStructure(Boolean includeStructure) {
        return includeStructure != null && includeStructure;
    }
}
