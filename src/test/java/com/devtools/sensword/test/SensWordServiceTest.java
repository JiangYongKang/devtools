package com.devtools.sensword.test;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.sensword.SensWordDetectRequest;
import com.devtools.sensword.SensWordDetectResult;
import com.devtools.sensword.SensWordException;
import com.devtools.sensword.SensWordHit;
import com.devtools.sensword.SensWordInMemoryDictLoader;
import com.devtools.sensword.SensWordMatchMode;
import com.devtools.sensword.SensWordOverlapStrategy;
import com.devtools.sensword.SensWordReplaceMode;
import com.devtools.sensword.SensWordReplaceRequest;
import com.devtools.sensword.SensWordReplaceResult;
import com.devtools.sensword.SensWordService;

class SensWordServiceTest {

    private static final String VERSION_V1 = "v1";

    private SensWordService createService(List<String> words) {
        SensWordInMemoryDictLoader loader = SensWordInMemoryDictLoader.builder()
                .words(VERSION_V1, words)
                .maxWordCount(1000)
                .maxTextByteLength(1024)
                .build();
        return new SensWordService(loader);
    }

    private SensWordService createServiceWithWholeWordMode(List<String> words) {
        SensWordInMemoryDictLoader loader = SensWordInMemoryDictLoader.builder()
                .words(VERSION_V1, words)
                .matchMode(SensWordMatchMode.WHOLE_WORD)
                .overlapStrategy(SensWordOverlapStrategy.MERGE_LONGEST)
                .maxWordCount(1000)
                .maxTextByteLength(1024)
                .build();
        return new SensWordService(loader);
    }

    @Test
    void testDetectMultipleHits() {
        SensWordService service = createService(Arrays.asList("广告", "推销", "促销"));
        SensWordDetectRequest request = new SensWordDetectRequest(
                "这是一条广告，请注意推销和促销内容",
                VERSION_V1
        );
        SensWordDetectResult result = service.detect(request);
        assertTrue(result.hasHit());
        assertEquals(VERSION_V1, result.dictVersion());
        assertNotNull(result.hits());
        assertEquals(3, result.hits().size());
        List<SensWordHit> hits = result.hits();
        assertEquals("广告", hits.get(0).matchedText());
        assertEquals("推销", hits.get(1).matchedText());
        assertEquals("促销", hits.get(2).matchedText());
    }

    @Test
    void testReplaceWithCharacterMode() {
        SensWordService service = createService(Arrays.asList("广告", "推销"));
        SensWordReplaceRequest request = new SensWordReplaceRequest(
                "这是广告，那是推销",
                VERSION_V1,
                SensWordReplaceMode.CHARACTER,
                '*',
                null
        );
        SensWordReplaceResult result = service.replace(request);
        assertTrue(result.hasHit());
        assertEquals("这是**，那是**", result.replacedText());
        assertEquals(2, result.hits().size());
    }

    @Test
    void testReplaceWithTemplateMode() {
        SensWordService service = createService(Arrays.asList("广告", "推销"));
        SensWordReplaceRequest request = new SensWordReplaceRequest(
                "这是广告，那是推销",
                VERSION_V1,
                SensWordReplaceMode.TEMPLATE,
                null,
                "[敏感]"
        );
        SensWordReplaceResult result = service.replace(request);
        assertTrue(result.hasHit());
        assertEquals("这是[敏感]，那是[敏感]", result.replacedText());
    }

    @Test
    void testEmptyTextThrowsException() {
        SensWordService service = createService(Arrays.asList("测试"));
        SensWordDetectRequest request = new SensWordDetectRequest(
                "",
                VERSION_V1
        );
        SensWordException ex = assertThrows(SensWordException.class, () -> service.detect(request));
        assertEquals("EMPTY_TEXT", ex.getErrorCode());
    }

    @Test
    void testNullTextThrowsException() {
        SensWordService service = createService(Arrays.asList("测试"));
        SensWordDetectRequest request = new SensWordDetectRequest(
                null,
                VERSION_V1
        );
        SensWordException ex = assertThrows(SensWordException.class, () -> service.detect(request));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testNoHitReturnsEmpty() {
        SensWordService service = createService(Arrays.asList("广告"));
        SensWordDetectRequest request = new SensWordDetectRequest(
                "这是正常内容",
                VERSION_V1
        );
        SensWordDetectResult result = service.detect(request);
        assertFalse(result.hasHit());
        assertTrue(result.hits().isEmpty());
    }

    @Test
    void testWholeWordMode() {
        SensWordService service = createServiceWithWholeWordMode(
                Arrays.asList("test")
        );
        SensWordDetectRequest request1 = new SensWordDetectRequest(
                "this is a test case",
                VERSION_V1
        );
        SensWordDetectResult result1 = service.detect(request1);
        assertTrue(result1.hasHit());

        SensWordDetectRequest request2 = new SensWordDetectRequest(
                "this is testing case",
                VERSION_V1
        );
        SensWordDetectResult result2 = service.detect(request2);
        assertFalse(result2.hasHit());
    }

    @Test
    void testTextTooLongThrowsException() {
        SensWordInMemoryDictLoader loader = SensWordInMemoryDictLoader.builder()
                .words(VERSION_V1, Arrays.asList("测试"))
                .maxTextByteLength(10)
                .build();
        SensWordService service = new SensWordService(loader);

        StringBuilder sb = new StringBuilder();
        while (sb.toString().getBytes(StandardCharsets.UTF_8).length <= 10) {
            sb.append("a");
        }
        String longText = sb.toString();

        SensWordDetectRequest request = new SensWordDetectRequest(
                longText,
                VERSION_V1
        );
        SensWordException ex = assertThrows(SensWordException.class, () -> service.detect(request));
        assertEquals("TEXT_TOO_LONG", ex.getErrorCode());
    }

    @Test
    void testInvalidDictVersionThrowsException() {
        SensWordService service = createService(Arrays.asList("测试"));
        SensWordDetectRequest request = new SensWordDetectRequest(
                "这是测试",
                "invalid_version"
        );
        SensWordException ex = assertThrows(SensWordException.class, () -> service.detect(request));
        assertEquals("DICT_NOT_FOUND", ex.getErrorCode());
    }
}
