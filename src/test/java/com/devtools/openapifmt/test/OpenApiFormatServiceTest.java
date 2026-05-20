package com.devtools.openapifmt.test;

import com.devtools.openapifmt.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OpenApiFormatServiceTest {

    private final OpenApiFormatService service = new OpenApiFormatService();

    @Test
    void testValidDocumentFormatting() {
        String doc = """
                {
                  "openapi": "3.0.0",
                  "info": {
                    "title": "Test API",
                    "version": "1.0.0"
                  },
                  "paths": {
                    "/users": {
                      "get": {
                        "operationId": "getUsers",
                        "responses": {
                          "200": {
                            "description": "OK"
                          }
                        }
                      }
                    }
                  }
                }
                """;

        ValidationRequest request = new ValidationRequest(
                List.of(doc),
                new ValidationRequest.FormatOptions(true, 2, true, false, false, "json"),
                null
        );

        ValidationResponse response = service.validateAndFormat(request);

        assertTrue(response.success());
        assertTrue(response.syntaxErrors().isEmpty());
        assertNotNull(response.formattedDocument());
        assertTrue(response.formattedDocument().contains("openapi"));
    }

    @Test
    void testMissingOperationId() {
        String doc = """
                {
                  "openapi": "3.0.0",
                  "info": {
                    "title": "Test API",
                    "version": "1.0.0"
                  },
                  "paths": {
                    "/users": {
                      "get": {
                        "responses": {
                          "200": {
                            "description": "OK"
                          }
                        }
                      }
                    }
                  }
                }
                """;

        ValidationRequest request = new ValidationRequest(
                List.of(doc),
                null,
                null
        );

        ValidationResponse response = service.validateAndFormat(request);

        assertTrue(response.success());
        assertFalse(response.semanticWarnings().isEmpty());
        assertTrue(response.semanticWarnings().stream()
                .anyMatch(w -> "missing-operation-id".equals(w.code())));
    }

    @Test
    void testCyclicRefDetection() {
        String doc = """
                {
                  "openapi": "3.0.0",
                  "info": {
                    "title": "Test API",
                    "version": "1.0.0"
                  },
                  "components": {
                    "schemas": {
                      "A": {
                        "type": "object",
                        "properties": {
                          "b": {
                            "$ref": "#/components/schemas/B"
                          }
                        }
                      },
                      "B": {
                        "type": "object",
                        "properties": {
                          "a": {
                            "$ref": "#/components/schemas/A"
                          }
                        }
                      }
                    }
                  },
                  "paths": {
                    "/test": {
                      "get": {
                        "operationId": "test",
                        "requestBody": {
                          "content": {
                            "application/json": {
                              "schema": {
                                "$ref": "#/components/schemas/A"
                              }
                            }
                          }
                        }
                      }
                    }
                  }
                }
                """;

        ValidationRequest request = new ValidationRequest(
                List.of(doc),
                null,
                null
        );

        ValidationResponse response = service.validateAndFormat(request);

        assertFalse(response.success());
        assertFalse(response.syntaxErrors().isEmpty());
        assertTrue(response.syntaxErrors().stream()
                .anyMatch(e -> "cyclic_ref".equals(e.code())));
    }

    @Test
    void testUnsupportedVersion() {
        String doc = """
                {
                  "openapi": "2.0",
                  "info": {
                    "title": "Test API",
                    "version": "1.0.0"
                  }
                }
                """;

        ValidationRequest request = new ValidationRequest(
                List.of(doc),
                null,
                null
        );

        ValidationResponse response = service.validateAndFormat(request);

        assertFalse(response.success());
        assertFalse(response.syntaxErrors().isEmpty());
        assertTrue(response.syntaxErrors().stream()
                .anyMatch(e -> "unsupported-version".equals(e.code())));
    }

    @Test
    void testBatchPartialFailure() {
        String validDoc = """
                {
                  "openapi": "3.0.0",
                  "info": {
                    "title": "Test API",
                    "version": "1.0.0"
                  },
                  "paths": {}
                }
                """;

        String invalidDoc = "{ invalid json }";

        ValidationRequest request = new ValidationRequest(
                List.of(validDoc, invalidDoc),
                null,
                null
        );

        ValidationResponse response = service.validateAndFormat(request);

        assertFalse(response.success());
        assertFalse(response.failedFileIndexes().isEmpty());
        assertTrue(response.failedFileIndexes().contains(1));
        assertEquals(1, response.formattedDocuments().size());
    }

    @Test
    void testYamlInput() {
        String doc = """
                openapi: 3.0.0
                info:
                  title: Test API
                  version: 1.0.0
                paths: {}
                """;

        ValidationRequest request = new ValidationRequest(
                List.of(doc),
                null,
                null
        );

        ValidationResponse response = service.validateAndFormat(request);

        assertTrue(response.success());
        assertTrue(response.syntaxErrors().isEmpty());
    }

    @Test
    void testYamlOutput() {
        String doc = """
                {
                  "openapi": "3.0.0",
                  "info": {
                    "title": "Test API",
                    "version": "1.0.0"
                  }
                }
                """;

        ValidationRequest request = new ValidationRequest(
                List.of(doc),
                new ValidationRequest.FormatOptions(true, 2, false, false, false, "yaml"),
                null
        );

        ValidationResponse response = service.validateAndFormat(request);

        assertTrue(response.success());
        assertNotNull(response.formattedDocument());
    }

    @Test
    void testGatewayMappingsGenerated() {
        String doc = """
                {
                  "openapi": "3.0.0",
                  "info": {
                    "title": "Test API",
                    "version": "1.0.0"
                  },
                  "paths": {
                    "/users": {
                      "get": {
                        "operationId": "getUsers"
                      }
                    }
                  }
                }
                """;

        ValidationRequest request = new ValidationRequest(
                List.of(doc),
                null,
                null
        );

        ValidationResponse response = service.validateAndFormat(request);

        assertTrue(response.success());
        assertFalse(response.gatewayMappings().isEmpty());
    }
}
