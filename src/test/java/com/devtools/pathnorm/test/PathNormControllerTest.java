package com.devtools.pathnorm.test;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class PathNormControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testNormalizePosixSuccess() throws Exception {
        String requestBody = "{\"path\": \"/home/user/../docs/./file.txt\", \"platform\": \"POSIX\", \"resolveParentReferences\": true}";

        mockMvc.perform(post("/api/pathnorm/normalize")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.originalPath").value("/home/user/../docs/./file.txt"))
                .andExpect(jsonPath("$.data.normalizedPath").value("/home/docs/file.txt"))
                .andExpect(jsonPath("$.data.platform").value("POSIX"))
                .andExpect(jsonPath("$.data.hasReservedName").value(false))
                .andExpect(jsonPath("$.data.hasEmptySegment").value(false))
                .andExpect(jsonPath("$.data.isRootEscape").value(false))
                .andExpect(jsonPath("$.errorCode").doesNotExist());
    }

    @Test
    void testNormalizeWindowsDriveCaseNormalization() throws Exception {
        String requestBody = "{\"path\": \"c:\\\\users\\\\test\", \"platform\": \"WINDOWS\", \"resolveParentReferences\": true}";

        mockMvc.perform(post("/api/pathnorm/normalize")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.normalizedPath").value("C:\\users\\test"));
    }

    @Test
    void testNormalizeWindowsReservedNameWarning() throws Exception {
        String requestBody = "{\"path\": \"C:\\\\temp\\\\nul.txt\", \"platform\": \"WINDOWS\", \"resolveParentReferences\": true, \"checkReservedNames\": true}";

        mockMvc.perform(post("/api/pathnorm/normalize")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.hasReservedName").value(true))
                .andExpect(jsonPath("$.data.warnings", hasSize(greaterThan(0))));
    }

    @Test
    void testNormalizeRootEscapeWarning() throws Exception {
        String requestBody = "{\"path\": \"/../../outside\", \"platform\": \"POSIX\", \"resolveParentReferences\": true}";

        mockMvc.perform(post("/api/pathnorm/normalize")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.isRootEscape").value(true))
                .andExpect(jsonPath("$.data.warnings", hasSize(greaterThan(0))));
    }

    @Test
    void testNormalizeEmptyPathError() throws Exception {
        String requestBody = "{\"path\": \"\"}";

        mockMvc.perform(post("/api/pathnorm/normalize")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EMPTY_PATH"))
                .andExpect(jsonPath("$.errorComponent").value("path"));
    }

    @Test
    void testNormalizeNullPathError() throws Exception {
        String requestBody = "{\"path\": null}";

        mockMvc.perform(post("/api/pathnorm/normalize")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_PATH"))
                .andExpect(jsonPath("$.errorComponent").value("path"));
    }

    @Test
    void testNormalizeEmptySegmentDetection() throws Exception {
        String requestBody = "{\"path\": \"/home//user//docs\", \"platform\": \"POSIX\", \"resolveParentReferences\": true}";

        mockMvc.perform(post("/api/pathnorm/normalize")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.hasEmptySegment").value(true))
                .andExpect(jsonPath("$.data.normalizedPath").value("/home/user/docs"));
    }

    @Test
    void testNormalizeNeutralPlatformDefault() throws Exception {
        String requestBody = "{\"path\": \"docs\\\\test/file.txt\", \"resolveParentReferences\": true}";

        mockMvc.perform(post("/api/pathnorm/normalize")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.platform").value("NEUTRAL"))
                .andExpect(jsonPath("$.data.normalizedPath").value("docs/test/file.txt"));
    }

    @Test
    void testNormalizeWindowsUncPath() throws Exception {
        String requestBody = "{\"path\": \"\\\\\\\\server\\\\share\\\\file.txt\", \"platform\": \"WINDOWS\", \"resolveParentReferences\": true}";

        mockMvc.perform(post("/api/pathnorm/normalize")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.normalizedPath").value("\\\\server\\share\\file.txt"));
    }

    @Test
    void testNormalizeParentReferencesNotResolved() throws Exception {
        String requestBody = "{\"path\": \"/home/user/../docs\", \"platform\": \"POSIX\", \"resolveParentReferences\": false}";

        mockMvc.perform(post("/api/pathnorm/normalize")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.normalizedPath").value("/home/user/../docs"));
    }
}
