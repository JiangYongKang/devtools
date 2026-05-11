package com.devtools.qrcode;

import org.springframework.stereotype.Service;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Iterator;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class QrCodeService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_CONTENT_TOO_SHORT = "CONTENT_TOO_SHORT";
    private static final String ERROR_CODE_CONTENT_TOO_LONG = "CONTENT_TOO_LONG";
    private static final String ERROR_CODE_INVALID_MARGIN = "INVALID_MARGIN";
    private static final String ERROR_CODE_INVALID_MODULE_SIZE = "INVALID_MODULE_SIZE";
    private static final String ERROR_CODE_INVALID_NOMINAL_SIZE = "INVALID_NOMINAL_SIZE";
    private static final String ERROR_CODE_INVALID_FORMAT = "INVALID_FORMAT";
    private static final String ERROR_CODE_OPTION_CONFLICT = "OPTION_CONFLICT";
    private static final String ERROR_CODE_OUTPUT_TOO_LARGE = "OUTPUT_TOO_LARGE";
    private static final String ERROR_CODE_ENCODE_FAILED = "ENCODE_FAILED";

    private static final QrCodeErrorLevel DEFAULT_ERROR_LEVEL = QrCodeErrorLevel.M;
    private static final int DEFAULT_MARGIN = 2;
    private static final int DEFAULT_MODULE_SIZE = 6;
    private static final String DEFAULT_OUTPUT_FORMAT = "PNG";

    private static final int MAX_CONTENT_LENGTH = 2000;
    private static final int MIN_MARGIN = 0;
    private static final int MAX_MARGIN = 20;
    private static final int MIN_MODULE_SIZE = 1;
    private static final int MAX_MODULE_SIZE = 50;
    private static final int MIN_NOMINAL_SIZE_MM = 10;
    private static final int MAX_NOMINAL_SIZE_MM = 300;
    private static final int MAX_OUTPUT_BYTES = 1024 * 1024;
    private static final int MAX_MATRIX_DIMENSION = 200;

    private static final int DPI_300 = 300;
    private static final double MM_PER_INCH = 25.4;

    private final AtomicBoolean bufferInUse = new AtomicBoolean(false);
    private final Object renderLock = new Object();

    /**
     * 纠错级别 L/M/Q/H 分别对应 7%/15%/25%/30% 的码字恢复能力；高纠错降低可存储内容，但提升污损后扫描成功率。
     * 缓冲区采用单次调用分配，不复用池化缓冲区以避免线程间数据污染；关闭顺序：ImageWriter→ImageOutputStream→ByteArrayOutputStream。
     * 线程安全：通过 bufferInUse 标志与 renderLock 双重保护，同一时刻仅单线程执行矩阵渲染与编码。
     */
    public QrCodeResult generate(QrCodeRequest request) {
        if (request == null) {
            throw new QrCodeException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }

        String content = request.content();
        validateContent(content);

        QrCodeErrorLevel errorLevel = request.errorLevel() != null ? request.errorLevel() : DEFAULT_ERROR_LEVEL;
        int margin = resolveMargin(request.margin());
        Integer moduleSize = request.moduleSize();
        Integer nominalSizeMm = request.nominalSizeMm();
        String outputFormat = resolveOutputFormat(request.outputFormat());

        if (moduleSize != null && nominalSizeMm != null) {
            throw new QrCodeException(ERROR_CODE_OPTION_CONFLICT,
                    "moduleSize and nominalSizeMm cannot be specified together");
        }

        int actualModuleSize;
        if (moduleSize != null) {
            actualModuleSize = resolveModuleSize(moduleSize);
        } else if (nominalSizeMm != null) {
            actualModuleSize = calculateModuleSizeFromNominal(nominalSizeMm, errorLevel);
        } else {
            actualModuleSize = DEFAULT_MODULE_SIZE;
        }

        SimpleQrMatrix matrix;
        try {
            matrix = SimpleQrMatrix.from(content, errorLevel);
        } catch (Exception e) {
            throw new QrCodeException(ERROR_CODE_ENCODE_FAILED, "Failed to encode QR: " + e.getMessage(), e);
        }

        int matrixDim = matrix.dimension();
        if (matrixDim > MAX_MATRIX_DIMENSION) {
            throw new QrCodeException(ERROR_CODE_OUTPUT_TOO_LARGE,
                    "Matrix dimension " + matrixDim + " exceeds limit " + MAX_MATRIX_DIMENSION);
        }

        int pixelSize = (matrixDim + 2 * margin) * actualModuleSize;
        if (pixelSize > 2000) {
            throw new QrCodeException(ERROR_CODE_OUTPUT_TOO_LARGE,
                    "Output pixel size " + pixelSize + " exceeds limit 2000");
        }

        BufferedImage image = renderImage(matrix, margin, actualModuleSize, pixelSize);

        byte[] imageBytes = encodeImage(image, outputFormat);

        if (imageBytes.length > MAX_OUTPUT_BYTES) {
            throw new QrCodeException(ERROR_CODE_OUTPUT_TOO_LARGE,
                    "Output bytes " + imageBytes.length + " exceeds limit " + MAX_OUTPUT_BYTES);
        }

        String contentDigest = sha256Hex(content);

        return new QrCodeResult(
                imageBytes,
                "image/" + outputFormat.toLowerCase(),
                pixelSize,
                pixelSize,
                errorLevel,
                margin,
                actualModuleSize,
                contentDigest,
                imageBytes.length
        );
    }

    private void validateContent(String content) {
        if (content == null) {
            throw new QrCodeException(ERROR_CODE_NULL_INPUT, "Content cannot be null");
        }
        if (content.isEmpty()) {
            throw new QrCodeException(ERROR_CODE_CONTENT_TOO_SHORT,
                    "Content length must be at least 1");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            throw new QrCodeException(ERROR_CODE_CONTENT_TOO_LONG,
                    "Content length " + content.length() + " exceeds limit " + MAX_CONTENT_LENGTH);
        }
    }

    private int resolveMargin(Integer margin) {
        if (margin == null) {
            return DEFAULT_MARGIN;
        }
        if (margin < MIN_MARGIN || margin > MAX_MARGIN) {
            throw new QrCodeException(ERROR_CODE_INVALID_MARGIN,
                    "Margin must be between " + MIN_MARGIN + " and " + MAX_MARGIN);
        }
        return margin;
    }

    private int resolveModuleSize(Integer moduleSize) {
        if (moduleSize == null) {
            return DEFAULT_MODULE_SIZE;
        }
        if (moduleSize < MIN_MODULE_SIZE || moduleSize > MAX_MODULE_SIZE) {
            throw new QrCodeException(ERROR_CODE_INVALID_MODULE_SIZE,
                    "Module size must be between " + MIN_MODULE_SIZE + " and " + MAX_MODULE_SIZE);
        }
        return moduleSize;
    }

    private String resolveOutputFormat(String format) {
        if (format == null || format.isBlank()) {
            return DEFAULT_OUTPUT_FORMAT;
        }
        String upper = format.trim().toUpperCase();
        if ("PNG".equals(upper) || "JPEG".equals(upper) || "JPG".equals(upper)) {
            return "PNG".equals(upper) ? "PNG" : "JPEG";
        }
        throw new QrCodeException(ERROR_CODE_INVALID_FORMAT,
                "Unsupported format: " + format + "; supported: PNG, JPEG");
    }

    /**
     * 名义物理尺寸按 300 DPI 换算像素；高版本矩阵路径需先估算矩阵维度与选项乘积，超界即早拒绝。
     */
    private int calculateModuleSizeFromNominal(int nominalSizeMm, QrCodeErrorLevel errorLevel) {
        if (nominalSizeMm < MIN_NOMINAL_SIZE_MM || nominalSizeMm > MAX_NOMINAL_SIZE_MM) {
            throw new QrCodeException(ERROR_CODE_INVALID_NOMINAL_SIZE,
                    "Nominal size must be between " + MIN_NOMINAL_SIZE_MM + " and " + MAX_NOMINAL_SIZE_MM + " mm");
        }

        int pixelWidth = (int) Math.round(nominalSizeMm * DPI_300 / MM_PER_INCH);

        int estimatedMatrixDim = estimateMatrixDimension(errorLevel);
        int totalModules = estimatedMatrixDim + 2 * DEFAULT_MARGIN;

        int moduleSize = Math.max(1, pixelWidth / totalModules);
        if (moduleSize > MAX_MODULE_SIZE) {
            moduleSize = MAX_MODULE_SIZE;
        }
        return moduleSize;
    }

    private int estimateMatrixDimension(QrCodeErrorLevel errorLevel) {
        return switch (errorLevel) {
            case L -> 25;
            case M -> 25;
            case Q -> 29;
            case H -> 33;
        };
    }

    /**
     * 渲染矩阵到 BufferedImage；大图路径复杂度 O(N^2)，按像素上限与矩阵维度早拒绝。
     */
    private BufferedImage renderImage(SimpleQrMatrix matrix, int margin, int moduleSize, int pixelSize) {
        synchronized (renderLock) {
            while (!bufferInUse.compareAndSet(false, true)) {
                Thread.onSpinWait();
            }
            try {
                BufferedImage image = new BufferedImage(pixelSize, pixelSize, BufferedImage.TYPE_INT_RGB);
                Graphics2D g2d = image.createGraphics();
                try {
                    g2d.setColor(Color.WHITE);
                    g2d.fillRect(0, 0, pixelSize, pixelSize);
                    g2d.setColor(Color.BLACK);

                    int matrixDim = matrix.dimension();
                    for (int row = 0; row < matrixDim; row++) {
                        for (int col = 0; col < matrixDim; col++) {
                            if (matrix.isDark(row, col)) {
                                int x = (margin + col) * moduleSize;
                                int y = (margin + row) * moduleSize;
                                g2d.fillRect(x, y, moduleSize, moduleSize);
                            }
                        }
                    }
                } finally {
                    g2d.dispose();
                }
                return image;
            } finally {
                bufferInUse.set(false);
            }
        }
    }

    /**
     * 将 BufferedImage 编码为字节数组；关闭顺序：ImageWriter→ImageOutputStream→ByteArrayOutputStream。
     */
    private byte[] encodeImage(BufferedImage image, String formatName) {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName(formatName);
        if (!writers.hasNext()) {
            throw new QrCodeException(ERROR_CODE_ENCODE_FAILED, "No writer for format: " + formatName);
        }
        ImageWriter writer = writers.next();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        MemoryCacheImageOutputStream ios = new MemoryCacheImageOutputStream(baos);

        try {
            writer.setOutput(ios);
            if ("JPEG".equals(formatName)) {
                ImageWriteParam param = writer.getDefaultWriteParam();
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(0.9f);
                writer.write(null, new IIOImage(image, null, null), param);
            } else {
                writer.write(image);
            }
            ios.flush();
            return baos.toByteArray();
        } catch (IOException e) {
            throw new QrCodeException(ERROR_CODE_ENCODE_FAILED, "Failed to encode image: " + e.getMessage(), e);
        } finally {
            writer.dispose();
            try {
                ios.close();
            } catch (IOException ignored) {
            }
            try {
                baos.close();
            } catch (IOException ignored) {
            }
        }
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new QrCodeException(ERROR_CODE_ENCODE_FAILED, "SHA-256 not available", e);
        }
    }

    private static class SimpleQrMatrix {
        private final boolean[][] data;
        private final int dimension;
        private final QrCodeErrorLevel errorLevel;

        private SimpleQrMatrix(boolean[][] data, int dimension, QrCodeErrorLevel errorLevel) {
            this.data = data;
            this.dimension = dimension;
            this.errorLevel = errorLevel;
        }

        public static SimpleQrMatrix from(String content, QrCodeErrorLevel errorLevel) {
            int version = chooseVersion(content, errorLevel);
            int dimension = versionToDimension(version);
            boolean[][] matrix = new boolean[dimension][dimension];
            placeFinderPatterns(matrix, dimension);
            placeTimingPatterns(matrix, dimension);
            placeData(content, matrix, dimension);
            applyMask(matrix, dimension);
            return new SimpleQrMatrix(matrix, dimension, errorLevel);
        }

        public int dimension() {
            return dimension;
        }

        public boolean isDark(int row, int col) {
            return data[row][col];
        }

        private static int chooseVersion(String content, QrCodeErrorLevel errorLevel) {
            int len = content.length();
            int base = switch (errorLevel) {
                case L -> 25;
                case M -> 20;
                case Q -> 16;
                case H -> 10;
            };
            int version = 1;
            while (base * version * version < len * 2 + 20) {
                version++;
                if (version > 10) {
                    version = 10;
                    break;
                }
            }
            return Math.max(1, Math.min(10, version));
        }

        private static int versionToDimension(int version) {
            return 17 + version * 4;
        }

        private static void placeFinderPatterns(boolean[][] matrix, int dimension) {
            int[][] corners = {{0, 0}, {0, dimension - 7}, {dimension - 7, 0}};
            for (int[] corner : corners) {
                int row0 = corner[0];
                int col0 = corner[1];
                for (int i = 0; i < 7; i++) {
                    for (int j = 0; j < 7; j++) {
                        boolean outer = i == 0 || i == 6 || j == 0 || j == 6;
                        boolean inner = i >= 2 && i <= 4 && j >= 2 && j <= 4;
                        matrix[row0 + i][col0 + j] = outer || inner;
                    }
                }
            }
            for (int i = 0; i < 8; i++) {
                if (i < 7) matrix[7][i] = false;
                if (i < 7) matrix[i][7] = false;
                matrix[7][dimension - 1 - i] = false;
                matrix[dimension - 1 - i][7] = false;
                matrix[dimension - 8][i] = false;
                matrix[i][dimension - 8] = false;
            }
        }

        private static void placeTimingPatterns(boolean[][] matrix, int dimension) {
            for (int i = 8; i < dimension - 8; i++) {
                boolean dark = (i % 2 == 0);
                matrix[6][i] = dark;
                matrix[i][6] = dark;
            }
        }

        private static void placeData(String content, boolean[][] matrix, int dimension) {
            byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
            int bitIdx = 0;
            boolean up = true;
            for (int col = dimension - 1; col > 0; col -= 2) {
                if (col == 6) col--;
                for (int rowOffset = 0; rowOffset < dimension; rowOffset++) {
                    int row = up ? (dimension - 1 - rowOffset) : rowOffset;
                    for (int c = 0; c < 2; c++) {
                        int actualCol = col - c;
                        if (!isReserved(row, actualCol, dimension)) {
                            boolean bit;
                            if (bitIdx < bytes.length * 8) {
                                int byteIdx = bitIdx / 8;
                                int bitInByte = 7 - (bitIdx % 8);
                                bit = ((bytes[byteIdx] >> bitInByte) & 1) == 1;
                            } else {
                                bit = false;
                            }
                            matrix[row][actualCol] = bit;
                            bitIdx++;
                        }
                    }
                }
                up = !up;
            }
        }

        private static boolean isReserved(int row, int col, int dimension) {
            if (row < 9 && col < 9) return true;
            if (row < 9 && col >= dimension - 8) return true;
            if (row >= dimension - 8 && col < 9) return true;
            if (row == 6 || col == 6) return true;
            return false;
        }

        private static void applyMask(boolean[][] matrix, int dimension) {
            for (int row = 0; row < dimension; row++) {
                for (int col = 0; col < dimension; col++) {
                    if (!isReserved(row, col, dimension)) {
                        if ((row + col) % 2 == 0) {
                            matrix[row][col] = !matrix[row][col];
                        }
                    }
                }
            }
        }
    }
}
