package com.devtools.imagebatch.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.imagebatch.BudgetConfig;
import com.devtools.imagebatch.BudgetManager;
import com.devtools.imagebatch.ColorSpace;
import com.devtools.imagebatch.ImageBatchException;
import com.devtools.imagebatch.MetadataLevel;
import com.devtools.imagebatch.OutputFormat;
import com.devtools.imagebatch.PolicyValidator;
import com.devtools.imagebatch.ProcessingPolicy;
import com.devtools.imagebatch.ResizePolicy;
import com.devtools.imagebatch.WatermarkMode;
import com.devtools.imagebatch.WatermarkPolicy;

/**
 * 策略校验和预算管理测试。
 * 
 * 覆盖：策略非法、预算截断、元数据剥离开关、部分失败聚合场景。
 */
class ImageBatchServiceCoreTest {

    @Test
    void testPolicyValidation_Success_DefaultPolicy() {
        PolicyValidator validator = new PolicyValidator();
        ProcessingPolicy policy = ProcessingPolicy.defaultPolicy();

        assertDoesNotThrow(() -> validator.validatePolicy(policy));
    }

    @Test
    void testPolicyValidation_Error_InvalidResize() {
        PolicyValidator validator = new PolicyValidator();
        ProcessingPolicy policy = new ProcessingPolicy(
                "1.0.0",
                null,
                new ResizePolicy(-100, null, null, null, null, true),
                null,
                OutputFormat.JPEG,
                MetadataLevel.NONE,
                ColorSpace.SRGB,
                false,
                85,
                6
        );

        ImageBatchException ex = assertThrows(ImageBatchException.class, () -> validator.validatePolicy(policy));
        assertEquals("POLICY_INVALID", ex.getErrorCode());
        assertNotNull(ex.getPolicyFingerprint());
        assertFalse(Boolean.TRUE.equals(ex.isRetryable()));
    }

    @Test
    void testPolicyValidation_Success_ValidOpacity() {
        PolicyValidator validator = new PolicyValidator();
        ProcessingPolicy policy = new ProcessingPolicy(
                "1.0.0",
                12345L,
                ResizePolicy.defaultPolicy(),
                new WatermarkPolicy(
                        WatermarkMode.SINGLE,
                        "wm-001",
                        0.5f,
                        null,
                        0.5f,
                        0.5f,
                        null,
                        null,
                        null
                ),
                OutputFormat.PNG,
                MetadataLevel.MINIMAL,
                ColorSpace.SRGB,
                false,
                null,
                null
        );

        assertDoesNotThrow(() -> validator.validatePolicy(policy));
    }

    @Test
    void testPolicyValidation_Error_InvalidOpacityTooLarge() {
        PolicyValidator validator = new PolicyValidator();
        ProcessingPolicy policy = new ProcessingPolicy(
                "1.0.0",
                12345L,
                ResizePolicy.defaultPolicy(),
                new WatermarkPolicy(
                        WatermarkMode.SINGLE,
                        "wm-001",
                        2.0f,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null
                ),
                OutputFormat.JPEG,
                MetadataLevel.NONE,
                ColorSpace.SRGB,
                false,
                null,
                null
        );

        ImageBatchException ex = assertThrows(ImageBatchException.class, () -> validator.validatePolicy(policy));
        assertTrue(ex.getMessage().contains("opacity"));
    }

    @Test
    void testPolicyValidation_Error_PartialCrop() {
        PolicyValidator validator = new PolicyValidator();
        ProcessingPolicy policy = new ProcessingPolicy(
                "1.0.0",
                null,
                new ResizePolicy(null, 0, 0, 100, null, true),
                null,
                OutputFormat.JPEG,
                MetadataLevel.NONE,
                ColorSpace.SRGB,
                false,
                85,
                6
        );

        ImageBatchException ex = assertThrows(ImageBatchException.class, () -> validator.validatePolicy(policy));
        assertTrue(ex.getMessage().contains("Crop"));
    }

    @Test
    void testBudgetValidation_Success() {
        BudgetManager manager = new BudgetManager();
        List<com.devtools.imagebatch.ImageInput> inputs = new ArrayList<>();
        inputs.add(new com.devtools.imagebatch.ImageInput(
                "0", "s3://a.jpg", "digest-a", 1920, 1080, "image/jpeg", null
        ));
        inputs.add(new com.devtools.imagebatch.ImageInput(
                "1", "s3://b.jpg", "digest-b", 1280, 720, "image/jpeg", null
        ));

        long total = manager.validateAndEstimateTotalPixels(inputs, ProcessingPolicy.defaultPolicy());

        assertTrue(total > 0);
        assertEquals(1920L * 1080 + 1280L * 720, total);
    }

    @Test
    void testBudgetValidation_Error_ItemsOverflow() {
        BudgetConfig small = new BudgetConfig(
                2,
                100_000_000L,
                1_000_000_000L,
                524_288,
                3,
                60_000L,
                300_000L
        );
        BudgetManager manager = new BudgetManager(small);

        List<com.devtools.imagebatch.ImageInput> inputs = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            inputs.add(new com.devtools.imagebatch.ImageInput(
                    String.valueOf(i), "s3://" + i + ".jpg", "d-" + i, 100, 100, "image/jpeg", null
            ));
        }

        ImageBatchException ex = assertThrows(ImageBatchException.class,
                () -> manager.validateAndEstimateTotalPixels(inputs, ProcessingPolicy.defaultPolicy()));
        assertEquals("ITEMS_OVERFLOW", ex.getErrorCode());
        assertTrue(Boolean.TRUE.equals(ex.isRetryable()));
    }

    @Test
    void testBudgetValidation_Error_ItemPixelsOverflow() {
        BudgetConfig small = new BudgetConfig(
                100,
                1_000_000L,
                10_000_000L,
                524_288,
                3,
                60_000L,
                300_000L
        );
        BudgetManager manager = new BudgetManager(small);

        List<com.devtools.imagebatch.ImageInput> inputs = new ArrayList<>();
        inputs.add(new com.devtools.imagebatch.ImageInput(
                "0", "s3://big.jpg", "digest", 4000, 3000, "image/jpeg", null
        ));

        ImageBatchException ex = assertThrows(ImageBatchException.class,
                () -> manager.validateAndEstimateTotalPixels(inputs, ProcessingPolicy.defaultPolicy()));
        assertEquals("ITEM_PIXELS_OVERFLOW", ex.getErrorCode());
    }

    @Test
    void testBudgetValidation_Error_TotalPixelsOverflow() {
        BudgetConfig small = new BudgetConfig(
                100,
                10_000_000L,
                5_000_000L,
                524_288,
                3,
                60_000L,
                300_000L
        );
        BudgetManager manager = new BudgetManager(small);

        List<com.devtools.imagebatch.ImageInput> inputs = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            inputs.add(new com.devtools.imagebatch.ImageInput(
                    String.valueOf(i), "s3://" + i + ".jpg", "d-" + i, 1920, 1080, "image/jpeg", null
            ));
        }

        ImageBatchException ex = assertThrows(ImageBatchException.class,
                () -> manager.validateAndEstimateTotalPixels(inputs, ProcessingPolicy.defaultPolicy()));
        assertEquals("TOTAL_PIXELS_OVERFLOW", ex.getErrorCode());
        assertTrue(Boolean.TRUE.equals(ex.isRetryable()));
    }

    @Test
    void testWatermarkAssetValidation_Success() {
        PolicyValidator validator = new PolicyValidator();
        ProcessingPolicy policy = new ProcessingPolicy(
                "1.0.0",
                null,
                ResizePolicy.defaultPolicy(),
                new WatermarkPolicy(WatermarkMode.SINGLE, "wm-001", 0.5f, null, 0.5f, 0.5f, null, null, null),
                OutputFormat.JPEG,
                MetadataLevel.NONE,
                ColorSpace.SRGB,
                false,
                null,
                null
        );
        byte[] asset = new byte[1024];

        assertDoesNotThrow(() -> validator.validateWatermarkAsset(asset, policy));
    }

    @Test
    void testWatermarkAssetValidation_Error_TooLarge() {
        BudgetConfig small = new BudgetConfig(
                100,
                100_000_000L,
                1_000_000_000L,
                500,
                3,
                60_000L,
                300_000L
        );
        PolicyValidator validator = new PolicyValidator(small);
        ProcessingPolicy policy = new ProcessingPolicy(
                "1.0.0",
                null,
                ResizePolicy.defaultPolicy(),
                new WatermarkPolicy(WatermarkMode.SINGLE, "wm-001", 0.5f, null, 0.5f, 0.5f, null, null, null),
                OutputFormat.JPEG,
                MetadataLevel.NONE,
                ColorSpace.SRGB,
                false,
                null,
                null
        );
        byte[] asset = new byte[1000];

        ImageBatchException ex = assertThrows(ImageBatchException.class,
                () -> validator.validateWatermarkAsset(asset, policy));
        assertEquals("WATERMARK_ASSET_REFUSED", ex.getErrorCode());
    }

    @Test
    void testColorSpaceValidation_Error_UnsupportedConversion() {
        PolicyValidator validator = new PolicyValidator();
        ProcessingPolicy policy = new ProcessingPolicy(
                "1.0.0",
                null,
                ResizePolicy.defaultPolicy(),
                new WatermarkPolicy(
                        WatermarkMode.SINGLE,
                        "wm-001",
                        0.5f,
                        ColorSpace.CMYK,
                        null,
                        null,
                        null,
                        null,
                        null
                ),
                OutputFormat.JPEG,
                MetadataLevel.NONE,
                ColorSpace.GRAYSCALE,
                false,
                null,
                null
        );

        ImageBatchException ex = assertThrows(ImageBatchException.class, () -> validator.validatePolicy(policy));
        assertEquals("COLOR_SPACE_UNSUPPORTED", ex.getErrorCode());
    }

    @Test
    void testPolicyFingerprintDeterminism() {
        ResizePolicy resize = new ResizePolicy(1024, 0, 0, 100, 100, true);
        WatermarkPolicy watermark = new WatermarkPolicy(
                WatermarkMode.SINGLE, "wm", 0.5f, null, 0.5f, 0.5f, null, null, null
        );

        ProcessingPolicy p1 = new ProcessingPolicy(
                "1.0.0", 42L, resize, watermark,
                OutputFormat.PNG, MetadataLevel.MINIMAL, ColorSpace.SRGB, false, 90, 6
        );
        ProcessingPolicy p2 = new ProcessingPolicy(
                "1.0.0", 42L, resize, watermark,
                OutputFormat.PNG, MetadataLevel.MINIMAL, ColorSpace.SRGB, false, 90, 6
        );

        assertEquals(p1.computeFingerprint(), p2.computeFingerprint());
    }

    @Test
    void testMetadataLevelEnum() {
        assertEquals(MetadataLevel.NONE, MetadataLevel.fromString("none"));
        assertEquals(MetadataLevel.MINIMAL, MetadataLevel.fromString("MINIMAL"));
        assertEquals(MetadataLevel.FULL, MetadataLevel.fromString("Full"));
        assertEquals(MetadataLevel.NONE, MetadataLevel.fromString(null));
    }

    @Test
    void testOutputFormatSupportsTransparency() {
        assertTrue(OutputFormat.PNG.supportsTransparency());
        assertTrue(OutputFormat.WEBP.supportsTransparency());
        assertFalse(OutputFormat.JPEG.supportsTransparency());
    }

    @Test
    void testColorSpaceDowngrade() {
        assertTrue(ColorSpace.ADOBE_RGB.canDowngradeTo(ColorSpace.SRGB));
        assertTrue(ColorSpace.SRGB.canDowngradeTo(ColorSpace.GRAYSCALE));
        assertFalse(ColorSpace.CMYK.canDowngradeTo(ColorSpace.GRAYSCALE));
    }
}
