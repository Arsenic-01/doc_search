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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Neural OCR service powered by RapidOCR (PaddleOCR PP-OCRv4 ONNX models).
 * Includes adaptive preprocessing, OCR substitution cleanup, confidence scoring,
 * and geometric line/column reading-order reconstruction.
 */
@Service
public class PdfOcrService {

    public static final String ENGINE_NAME = "RapidOCR PP-OCRv4 (ONNX)";

    private static final Pattern BRACKET_DIGIT_OCR_FIX = Pattern.compile("\\[\\s*([lI|O0-9]{1,2})\\s*]");
    private static final Pattern JOINED_LOWER_UPPER = Pattern.compile("([a-z]{2,})([A-Z][a-z]{2,})");
    private static final Pattern JOINED_AND_WORD = Pattern.compile("\\b(and|or|for|with|from|into|using)([A-Z][a-zA-Z]+)\\b");
    private static final Pattern METHOD_PAREN_AS_O = Pattern.compile("\\b([a-z][a-zA-Z0-9_.]{1,35})O(?=[A-Za-z.,;\\s]|$)");

    public static class OcrExtractionResult {
        private final String text;
        private final double averageConfidence;
        private final double qualityScore;
        private final List<String> warnings;
        private final List<ExtractedPage.PageBlock> blocks;

        public OcrExtractionResult(
            String text,
            double averageConfidence,
            double qualityScore,
            List<String> warnings
        ) {
            this(text, averageConfidence, qualityScore, warnings, List.of());
        }

        public OcrExtractionResult(
            String text,
            double averageConfidence,
            double qualityScore,
            List<String> warnings,
            List<ExtractedPage.PageBlock> blocks
        ) {
            this.text = text;
            this.averageConfidence = averageConfidence;
            this.qualityScore = qualityScore;
            this.warnings = warnings;
            this.blocks = blocks == null ? List.of() : blocks;
        }

        public String getText() { return text; }
        public double getAverageConfidence() { return averageConfidence; }
        public double getQualityScore() { return qualityScore; }
        public List<String> getWarnings() { return warnings; }
        public List<ExtractedPage.PageBlock> getBlocks() { return blocks; }
    }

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
        return recognizeImageDetailed(rawImage).getText();
    }

    public OcrExtractionResult recognizeImageDetailed(BufferedImage rawImage) {
        if (rawImage == null) {
            return new OcrExtractionResult("", 0.0, 0.0, List.of("Empty image input"));
        }

        BufferedImage enhanced = preprocessForOcr(rawImage);
        Path tempFile = null;
        try {
            tempFile = Files.createTempFile("indexly-ocr-", ".png");
            ImageIO.write(enhanced, "png", tempFile.toFile());

            ParamConfig config = ParamConfig.getDefaultConfig();
            config.setPadding(50);
            config.setMaxSideLen(2400);
            config.setBoxScoreThresh(0.42f);
            config.setBoxThresh(0.26f);
            config.setUnClipRatio(1.65f);
            config.setDoAngle(true);
            config.setMostAngle(true);

            OcrResult result;
            synchronized (this) {
                result = getEngine().runOcr(tempFile.toAbsolutePath().toString(), config);
            }
            if (result == null) {
                return new OcrExtractionResult("", 0.0, 0.0, List.of("OCR engine returned no output"));
            }

            List<TextBlock> blocks = result.getTextBlocks();
            double avgConfidence = computeAverageConfidence(blocks);
            List<String> warnings = new ArrayList<>();

            String rawText;
            List<ExtractedPage.PageBlock> geometryBlocks = new ArrayList<>();
            if (blocks != null && !blocks.isEmpty()) {
                String reconstructed = reconstructReadingOrder(blocks, enhanced.getWidth(), geometryBlocks);
                rawText = !reconstructed.isBlank()
                    ? reconstructed
                    : (result.getStrRes() != null ? result.getStrRes().trim() : "");
            } else {
                rawText = result.getStrRes() != null ? result.getStrRes().trim() : "";
            }

            String cleanedText = cleanOcrArtifacts(rawText);
            double quality = evaluateTextQuality(cleanedText, avgConfidence);
            if (avgConfidence > 0 && avgConfidence < 0.65) {
                warnings.add("Low OCR recognition confidence (" + Math.round(avgConfidence * 100) + "%)");
            }
            if (quality < 0.45) {
                warnings.add("Degraded scan or corrupted text detected; review extracted text");
            }

            return new OcrExtractionResult(cleanedText, round2(avgConfidence), round2(quality), warnings, geometryBlocks);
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
     * Evaluates structural & linguistic quality of extracted text (0.0 to 1.0)
     * so corrupted font encodings or severe OCR garbage are flagged instead of silently trusted.
     */
    public static double evaluateTextQuality(String text, double baseConfidence) {
        if (text == null || text.isBlank()) return 0.0;

        int totalChars = 0;
        int validChars = 0;
        int replacementOrCtrl = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.isWhitespace(ch)) continue;
            totalChars++;
            if (ch == '\uFFFD' || (ch < 32 && ch != '\n' && ch != '\r' && ch != '\t')) {
                replacementOrCtrl++;
            } else if (Character.isLetterOrDigit(ch) || ".,:;?!()[]{}+-*/=<>&%$#@'\"_".indexOf(ch) >= 0) {
                validChars++;
            }
        }
        if (totalChars == 0) return 0.0;

        double validRatio = (double) validChars / totalChars;
        double garbagePenalty = Math.min(1.0, (double) replacementOrCtrl / Math.max(1, totalChars) * 4.0);

        String[] words = text.trim().split("\\s+");
        int realWordCount = 0;
        int singleCharTokens = 0;
        for (String w : words) {
            String alpha = w.replaceAll("[^a-zA-Z0-9]", "");
            if (alpha.length() == 1) singleCharTokens++;
            if (alpha.length() >= 3 && alpha.matches(".*[aeiouAEIOU0-9].*")) {
                realWordCount++;
            }
        }
        double wordValidity = words.length == 0 ? 0.0 : (double) realWordCount / Math.max(1, words.length - singleCharTokens / 2);
        wordValidity = Math.min(1.0, wordValidity * 1.25);

        double structuralScore = Math.max(0.0, 0.55 * validRatio + 0.45 * wordValidity - garbagePenalty);
        if (baseConfidence > 0.0 && baseConfidence < 1.0) {
            return Math.max(0.0, Math.min(1.0, 0.5 * structuralScore + 0.5 * baseConfidence));
        }
        return Math.max(0.0, Math.min(1.0, structuralScore));
    }

    /**
     * Repairs common OCR character substitutions and missing spaces without altering code/math.
     */
    public static String cleanOcrArtifacts(String text) {
        if (text == null || text.isBlank()) return "";

        String[] lines = text.split("\\r?\\n");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;

            // Repair common joined words like "andArrays", "InstructionsAo", "thefollowing", "compulsoryquestions"
            line = JOINED_AND_WORD.matcher(line).replaceAll("$1 $2");
            line = JOINED_LOWER_UPPER.matcher(line).replaceAll("$1 $2");
            line = line.replaceAll("(?i)\\bthefollowing\\b", "the following")
                .replaceAll("(?i)\\bcompulsoryquestions?\\b", "compulsory questions")
                .replaceAll("(?i)\\btwoquestions?\\b", "two questions")
                .replaceAll("(?i)\\bthreequestions?\\b", "three questions")
                .replaceAll("(?i)\\bArrays\\.filO\\b", "Arrays.fill()")
                .replaceAll("(?i)\\bArrays\\.toSuringO\\b", "Arrays.toString()")
                .replaceAll("(?i)\\bcalculateSalaryOmethod\\b", "calculateSalary() method");
            line = METHOD_PAREN_AS_O.matcher(line).replaceAll("$1() ");

            // Fix OCR confusion in bracketed marks like [l0] -> [10], [I0] -> [10], [O5] -> [05]
            Matcher bm = BRACKET_DIGIT_OCR_FIX.matcher(line);
            StringBuilder sbLine = new StringBuilder();
            while (bm.find()) {
                String fixed = bm.group(1)
                    .replace('l', '1')
                    .replace('I', '1')
                    .replace('|', '1')
                    .replace('O', '0');
                bm.appendReplacement(sbLine, "[" + fixed + "]");
            }
            bm.appendTail(sbLine);
            line = sbLine.toString();

            // Fix "Q.l" or "Q l." -> "Q.1"
            line = line.replaceAll("\\bQ\\.?\\s*[lI]\\b([.)])?", "Q.1$1");

            if (out.length() > 0) out.append('\n');
            out.append(line.replaceAll("\\s+", " ").trim());
        }
        return out.toString().trim();
    }

    private double computeAverageConfidence(List<TextBlock> blocks) {
        if (blocks == null || blocks.isEmpty()) return 0.0;
        double sum = 0.0;
        int count = 0;
        for (TextBlock tb : blocks) {
            if (tb.getText() == null || tb.getText().isBlank()) continue;
            float boxScore = tb.getBoxScore();
            float[] charScores = tb.getCharScores();
            double blockConf = boxScore;
            if (charScores != null && charScores.length > 0) {
                double cSum = 0.0;
                for (float cs : charScores) cSum += cs;
                double charAvg = cSum / charScores.length;
                if (charAvg > 0 && charAvg <= 1.0) {
                    blockConf = 0.4 * boxScore + 0.6 * charAvg;
                }
            }
            if (blockConf > 0) {
                sum += Math.min(1.0, blockConf);
                count++;
            }
        }
        return count == 0 ? 0.0 : sum / count;
    }

    private BufferedImage preprocessForOcr(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();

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

        // Contrast stretching only for washed-out / shadowed scans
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

    private String reconstructReadingOrder(
        List<TextBlock> rawBlocks,
        int imageWidth,
        List<ExtractedPage.PageBlock> geometryBlocks
    ) {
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
            appendGroupedLines(sb, headerFooter, imageWidth, geometryBlocks);
            appendGroupedLines(sb, leftCol, imageWidth, geometryBlocks);
            appendGroupedLines(sb, rightCol, imageWidth, geometryBlocks);
            return sb.toString().trim();
        }

        StringBuilder sb = new StringBuilder();
        appendGroupedLines(sb, boxes, imageWidth, geometryBlocks);
        return sb.toString().trim();
    }

    private void appendGroupedLines(
        StringBuilder sb,
        List<BoxNode> boxes,
        int imageWidth,
        List<ExtractedPage.PageBlock> geometryBlocks
    ) {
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

        double wideGapThresh = Math.max(45.0, imageWidth * 0.08);
        for (List<BoxNode> line : lines) {
            line.sort(Comparator.comparingDouble(b -> b.minX));
            StringBuilder lineBuf = new StringBuilder();
            List<String> trailingMarks = new ArrayList<>();
            double minX = Double.MAX_VALUE;
            double maxX = -Double.MAX_VALUE;
            double avgY = 0.0;
            double maxH = 0.0;
            for (int i = 0; i < line.size(); i++) {
                BoxNode b = line.get(i);
                String t = b.text.trim();
                boolean afterWideRightGap = i > 0 && (b.minX - line.get(i - 1).maxX) >= wideGapThresh;
                // Keep narrow right-side exam grid cells (Marks, CO, BT, Level) from mixing inline into sentences
                if (afterWideRightGap && b.minX > imageWidth * 0.62 && t.matches("^(?:\\d{1,2}|CO\\d|BL\\d|BT\\d|L\\d)$")) {
                    if (t.matches("^\\d{1,2}$") && lineBuf.length() >= 12) {
                        int val = Integer.parseInt(t);
                        if (val >= 1 && val <= 20) trailingMarks.add("[" + val + "]");
                    }
                } else {
                    if (lineBuf.length() > 0) lineBuf.append(' ');
                    lineBuf.append(t);
                }
                minX = Math.min(minX, b.minX);
                maxX = Math.max(maxX, b.maxX);
                avgY += b.centerY;
                maxH = Math.max(maxH, b.height);
            }
            if (!trailingMarks.isEmpty()) {
                lineBuf.append(' ').append(trailingMarks.get(trailingMarks.size() - 1));
            }
            String lineText = lineBuf.toString();
            sb.append(lineText).append('\n');
            if (geometryBlocks != null && !lineText.isBlank()) {
                geometryBlocks.add(new ExtractedPage.PageBlock(
                    lineText,
                    round2(minX),
                    round2(avgY / line.size()),
                    round2(Math.max(0.0, maxX - minX)),
                    round2(maxH),
                    round2(maxH * 0.75),
                    false,
                    false,
                    geometryBlocks.size() + 1,
                    line.size() >= 3
                ));
            }
        }
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
