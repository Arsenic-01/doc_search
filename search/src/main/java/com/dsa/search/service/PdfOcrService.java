package com.dsa.search.service;

import com.benjaminwan.ocrlibrary.OcrResult;
import com.benjaminwan.ocrlibrary.Point;
import com.benjaminwan.ocrlibrary.TextBlock;
import io.github.mymonstercat.Model;
import io.github.mymonstercat.ocr.InferenceEngine;
import io.github.mymonstercat.ocr.config.ParamConfig;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Neural OCR service powered by RapidOCR (PaddleOCR PP-OCRv4 ONNX models).
 * Includes image contrast/sharpening preprocessing and geometric line/column reconstruction.
 */
@Service
public class PdfOcrService {

    public static final String ENGINE_NAME = "RapidOCR PP-OCRv4 (ONNX)";

    private volatile InferenceEngine engine;

    private InferenceEngine getEngine() {
        InferenceEngine current = engine;
        if (current == null) {
            synchronized (this) {
                if (engine == null) {
                    engine = InferenceEngine.getInstance(Model.ONNX_PPOCR_V4);
                }
                current = engine;
            }
        }
        return current;
    }

    public String recognizeImage(BufferedImage rawImage) {
        if (rawImage == null) return "";

        BufferedImage enhanced = preprocessForOcr(rawImage);
        Path tempFile = null;
        try {
            tempFile = Files.createTempFile("indexly-ocr-", ".png");
            ImageIO.write(enhanced, "png", tempFile.toFile());

            ParamConfig config = ParamConfig.getDefaultConfig();
            config.setPadding(50);
            config.setMaxSideLen(2200);
            config.setBoxScoreThresh(0.45f);
            config.setBoxThresh(0.28f);
            config.setUnClipRatio(1.65f);
            config.setDoAngle(true);
            config.setMostAngle(true);

            OcrResult result;
            synchronized (this) {
                result = getEngine().runOcr(tempFile.toAbsolutePath().toString(), config);
            }
            if (result == null) return "";

            List<TextBlock> blocks = result.getTextBlocks();
            if (blocks != null && !blocks.isEmpty()) {
                String reconstructed = reconstructReadingOrder(blocks, enhanced.getWidth());
                if (!reconstructed.isBlank()) {
                    return reconstructed;
                }
            }
            return result.getStrRes() != null ? result.getStrRes().trim() : "";
        } catch (IOException e) {
            throw new RuntimeException("OCR image preprocessing failed: " + e.getMessage(), e);
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {}
            }
        }
    }

    /**
     * Converts image to clean RGB, boosts contrast on washed-out scans, and applies light sharpening.
     */
    private BufferedImage preprocessForOcr(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();

        // Normalize into clean RGB on white canvas; upscale small photos cleanly
        double scale = 1.0;
        int minDim = Math.min(w, h);
        if (minDim < 1100) {
            scale = Math.min(2.0, 1400.0 / Math.max(1, minDim));
        }
        int targetW = (int) Math.round(w * scale);
        int targetH = (int) Math.round(h * scale);

        BufferedImage normalized = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = normalized.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, targetW, targetH);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, targetW, targetH, null);
        g.dispose();

        // Only stretch contrast if the scan is genuinely washed out / low-contrast
        int[] hist = new int[256];
        int step = Math.max(1, (targetW * targetH) / 40_000);
        int totalSamples = 0;
        for (int y = 0; y < targetH; y += step) {
            for (int x = 0; x < targetW; x += step) {
                int rgb = normalized.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF;
                int gr = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                int lum = (77 * r + 150 * gr + 29 * b) >> 8;
                hist[lum]++;
                totalSamples++;
            }
        }

        int lowCut = findPercentile(hist, totalSamples, 0.01);
        int highCut = findPercentile(hist, totalSamples, 0.97);

        if (highCut - lowCut > 25 && highCut - lowCut < 190 && (lowCut > 25 || highCut < 225)) {
            double gain = 255.0 / (highCut - lowCut);
            for (int y = 0; y < targetH; y++) {
                for (int x = 0; x < targetW; x++) {
                    int rgb = normalized.getRGB(x, y);
                    int r = clampByte((int) ((((rgb >> 16) & 0xFF) - lowCut) * gain));
                    int gr = clampByte((int) ((((rgb >> 8) & 0xFF) - lowCut) * gain));
                    int b = clampByte((int) (((rgb & 0xFF) - lowCut) * gain));
                    normalized.setRGB(x, y, (r << 16) | (gr << 8) | b);
                }
            }
        }

        return normalized;
    }

    private int findPercentile(int[] hist, int total, double pct) {
        int target = (int) Math.round(total * pct);
        int cumulative = 0;
        for (int i = 0; i < 256; i++) {
            cumulative += hist[i];
            if (cumulative >= target) return i;
        }
        return 255;
    }

    private int clampByte(int v) {
        return v < 0 ? 0 : Math.min(255, v);
    }

    private static class BoxNode {
        final String text;
        final double minX;
        final double maxX;
        final double centerY;
        final double height;

        BoxNode(String text, double minX, double maxX, double centerY, double height) {
            this.text = text;
            this.minX = minX;
            this.maxX = maxX;
            this.centerY = centerY;
            this.height = height;
        }
    }

    /**
     * Reconstructs clean horizontal lines and handles 2-column academic PDFs
     * so right-aligned marks and multi-column text stay in reading order.
     */
    private String reconstructReadingOrder(List<TextBlock> rawBlocks, int imageWidth) {
        List<BoxNode> boxes = new ArrayList<>();
        for (TextBlock tb : rawBlocks) {
            if (tb.getText() == null || tb.getText().isBlank()) continue;
            if (tb.getBoxScore() < 0.25f) continue;

            List<Point> pts = tb.getBoxPoint();
            if (pts == null || pts.isEmpty()) continue;

            double minX = Double.MAX_VALUE;
            double maxX = -Double.MAX_VALUE;
            double minY = Double.MAX_VALUE;
            double maxY = -Double.MAX_VALUE;
            for (Point p : pts) {
                minX = Math.min(minX, p.getX());
                maxX = Math.max(maxX, p.getX());
                minY = Math.min(minY, p.getY());
                maxY = Math.max(maxY, p.getY());
            }
            double height = Math.max(10.0, maxY - minY);
            double centerY = (minY + maxY) / 2.0;
            boxes.add(new BoxNode(tb.getText().trim(), minX, maxX, centerY, height));
        }

        if (boxes.isEmpty()) return "";

        // Detect 2-column layout (common in IEEE/ACM/university papers)
        double midX = imageWidth / 2.0;
        int leftOnly = 0;
        int rightOnly = 0;
        int spanning = 0;
        for (BoxNode b : boxes) {
            if (b.maxX < midX * 0.98) leftOnly++;
            else if (b.minX > midX * 1.02) rightOnly++;
            else spanning++;
        }

        boolean isTwoColumn = boxes.size() >= 8
            && leftOnly >= boxes.size() * 0.30
            && rightOnly >= boxes.size() * 0.30
            && spanning < boxes.size() * 0.20;

        if (isTwoColumn) {
            List<BoxNode> headerFooter = new ArrayList<>();
            List<BoxNode> leftCol = new ArrayList<>();
            List<BoxNode> rightCol = new ArrayList<>();
            for (BoxNode b : boxes) {
                if (b.maxX < midX * 0.98) leftCol.add(b);
                else if (b.minX > midX * 1.02) rightCol.add(b);
                else headerFooter.add(b);
            }
            StringBuilder sb = new StringBuilder();
            appendGroupedLines(sb, headerFooter);
            appendGroupedLines(sb, leftCol);
            appendGroupedLines(sb, rightCol);
            return sb.toString().trim();
        }

        StringBuilder sb = new StringBuilder();
        appendGroupedLines(sb, boxes);
        return sb.toString().trim();
    }

    private void appendGroupedLines(StringBuilder sb, List<BoxNode> boxes) {
        if (boxes.isEmpty()) return;
        boxes.sort(Comparator.comparingDouble((BoxNode b) -> b.centerY).thenComparingDouble(b -> b.minX));

        List<List<BoxNode>> lines = new ArrayList<>();
        for (BoxNode box : boxes) {
            if (lines.isEmpty()) {
                List<BoxNode> line = new ArrayList<>();
                line.add(box);
                lines.add(line);
                continue;
            }
            List<BoxNode> lastLine = lines.get(lines.size() - 1);
            double avgY = lastLine.stream().mapToDouble(b -> b.centerY).average().orElse(box.centerY);
            double avgH = lastLine.stream().mapToDouble(b -> b.height).average().orElse(box.height);
            if (Math.abs(box.centerY - avgY) <= Math.max(12.0, avgH * 0.58)) {
                lastLine.add(box);
            } else {
                List<BoxNode> line = new ArrayList<>();
                line.add(box);
                lines.add(line);
            }
        }

        for (List<BoxNode> line : lines) {
            line.sort(Comparator.comparingDouble(b -> b.minX));
            for (int i = 0; i < line.size(); i++) {
                if (i > 0) sb.append(' ');
                sb.append(line.get(i).text);
            }
            sb.append('\n');
        }
    }
}
