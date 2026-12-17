package com.dsa.search.service;

import com.dsa.search.service.ExtractedPage.PageBlock;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDFontDescriptor;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

import java.io.IOException;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * PDFBox text stripper that preserves bounding boxes, typography (font size, bold, italic),
 * reading order, printed page numbers, and multi-column/table row hints per page.
 */
public class LayoutAwarePdfStripper extends PDFTextStripper {

    public static class PageGeometry {
        private final String text;
        private final String printedPageNumber;
        private final double pageWidth;
        private final double pageHeight;
        private final List<PageBlock> blocks;

        public PageGeometry(
            String text,
            String printedPageNumber,
            double pageWidth,
            double pageHeight,
            List<PageBlock> blocks
        ) {
            this.text = text;
            this.printedPageNumber = printedPageNumber;
            this.pageWidth = pageWidth;
            this.pageHeight = pageHeight;
            this.blocks = blocks;
        }

        public String getText() { return text; }
        public String getPrintedPageNumber() { return printedPageNumber; }
        public double getPageWidth() { return pageWidth; }
        public double getPageHeight() { return pageHeight; }
        public List<PageBlock> getBlocks() { return blocks; }
    }

    private static class GlyphSpan {
        final String text;
        final double x;
        final double y;
        final double width;
        final double height;
        final double fontSize;
        final boolean bold;
        final boolean italic;

        GlyphSpan(
            String text,
            double x,
            double y,
            double width,
            double height,
            double fontSize,
            boolean bold,
            boolean italic
        ) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.fontSize = fontSize;
            this.bold = bold;
            this.italic = italic;
        }
    }

    private final List<GlyphSpan> spans = new ArrayList<>();

    public LayoutAwarePdfStripper() throws IOException {
        super();
        setSortByPosition(true);
    }

    @Override
    protected void writeString(String text, List<TextPosition> textPositions) throws IOException {
        super.writeString(text, textPositions);
        if (text == null || text.isEmpty() || textPositions == null || textPositions.isEmpty()) {
            return;
        }

        double minX = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxH = 0.0;
        double fontSum = 0.0;
        int fontCount = 0;
        int boldChars = 0;
        int italicChars = 0;

        for (TextPosition tp : textPositions) {
            double x = tp.getXDirAdj();
            double y = tp.getYDirAdj();
            double w = Math.max(0.0, tp.getWidthDirAdj());
            double h = Math.max(0.0, tp.getHeightDir());
            if (x < minX) minX = x;
            if (x + w > maxX) maxX = x + w;
            if (y < minY) minY = y;
            if (h > maxH) maxH = h;

            double pt = tp.getFontSizeInPt();
            if (pt <= 0 || pt > 96) {
                pt = tp.getFontSize();
            }
            if (pt > 0 && pt <= 96) {
                fontSum += pt;
                fontCount++;
            }

            PDFont font = tp.getFont();
            if (font != null) {
                String fname = font.getName() == null ? "" : font.getName().toLowerCase(Locale.ROOT);
                PDFontDescriptor desc = font.getFontDescriptor();
                boolean isBold = fname.contains("bold") || fname.contains("black") || fname.contains("heavy")
                    || fname.contains("semibold") || fname.contains("-bd")
                    || (desc != null && (desc.isForceBold() || desc.getFontWeight() >= 600));
                boolean isItalic = fname.contains("italic") || fname.contains("oblique")
                    || (desc != null && desc.isItalic());
                if (isBold) boldChars++;
                if (isItalic) italicChars++;
            }
        }

        if (minX == Double.MAX_VALUE) return;
        double avgFont = fontCount == 0 ? 10.0 : round2(fontSum / fontCount);
        boolean bold = boldChars > textPositions.size() * 0.45;
        boolean italic = italicChars > textPositions.size() * 0.45;
        spans.add(new GlyphSpan(
            text,
            minX,
            minY,
            Math.max(0.0, maxX - minX),
            maxH,
            avgFont,
            bold,
            italic
        ));
    }

    public PageGeometry extractPageGeometry(PDDocument doc, int physicalPageNumber) throws IOException {
        spans.clear();
        setStartPage(physicalPageNumber);
        setEndPage(physicalPageNumber);

        StringWriter sw = new StringWriter();
        writeText(doc, sw);
        String rawText = sw.toString();

        PDPage pdPage = doc.getPage(physicalPageNumber - 1);
        PDRectangle mediaBox = pdPage.getCropBox() != null ? pdPage.getCropBox() : pdPage.getMediaBox();
        double pageW = mediaBox != null ? mediaBox.getWidth() : 595.0;
        double pageH = mediaBox != null ? mediaBox.getHeight() : 842.0;

        List<PageBlock> blocks = buildVisualLineBlocks(spans);
        String printedPage = detectPrintedPageNumber(blocks, pageH);

        return new PageGeometry(
            rawText != null ? rawText.trim() : "",
            printedPage,
            round2(pageW),
            round2(pageH),
            blocks
        );
    }

    private List<PageBlock> buildVisualLineBlocks(List<GlyphSpan> rawSpans) {
        if (rawSpans.isEmpty()) return List.of();

        List<GlyphSpan> sorted = new ArrayList<>(rawSpans);
        sorted.sort(Comparator.<GlyphSpan>comparingDouble(s -> s.y).thenComparingDouble(s -> s.x));

        List<List<GlyphSpan>> lines = new ArrayList<>();
        for (GlyphSpan span : sorted) {
            if (span.text == null || span.text.isBlank()) continue;
            if (lines.isEmpty()) {
                List<GlyphSpan> line = new ArrayList<>();
                line.add(span);
                lines.add(line);
                continue;
            }
            List<GlyphSpan> lastLine = lines.get(lines.size() - 1);
            double refY = lastLine.get(0).y;
            double yTol = Math.max(3.0, lastLine.get(0).fontSize * 0.45);
            if (Math.abs(span.y - refY) <= yTol) {
                lastLine.add(span);
            } else {
                List<GlyphSpan> line = new ArrayList<>();
                line.add(span);
                lines.add(line);
            }
        }

        List<PageBlock> result = new ArrayList<>(lines.size());
        int order = 1;
        for (List<GlyphSpan> lineSpans : lines) {
            lineSpans.sort(Comparator.comparingDouble(s -> s.x));
            StringBuilder lineText = new StringBuilder();
            double minX = Double.MAX_VALUE;
            double maxX = -Double.MAX_VALUE;
            double avgY = 0.0;
            double maxH = 0.0;
            double weightedFont = 0.0;
            int totalChars = 0;
            int boldChars = 0;
            int italicChars = 0;
            int wideColumnGaps = 0;
            double prevEndX = -1.0;

            for (GlyphSpan s : lineSpans) {
                String t = s.text.trim();
                if (t.isEmpty()) continue;

                if (prevEndX >= 0) {
                    double gap = s.x - prevEndX;
                    if (gap >= Math.max(16.0, s.fontSize * 1.8)) {
                        wideColumnGaps++;
                    }
                    if (lineText.length() > 0 && !Character.isWhitespace(lineText.charAt(lineText.length() - 1))) {
                        lineText.append(' ');
                    }
                }
                lineText.append(t);

                if (s.x < minX) minX = s.x;
                if (s.x + s.width > maxX) maxX = s.x + s.width;
                avgY += s.y;
                if (s.height > maxH) maxH = s.height;
                int len = t.length();
                weightedFont += s.fontSize * len;
                totalChars += len;
                if (s.bold) boldChars += len;
                if (s.italic) italicChars += len;
                prevEndX = s.x + s.width;
            }

            String text = lineText.toString().replaceAll("\\s+", " ").trim();
            if (text.isEmpty() || minX == Double.MAX_VALUE) continue;

            double avgFont = totalChars == 0 ? 10.0 : round2(weightedFont / totalChars);
            boolean bold = totalChars > 0 && boldChars >= totalChars * 0.50;
            boolean italic = totalChars > 0 && italicChars >= totalChars * 0.50;
            boolean tableRow = wideColumnGaps >= 1;

            result.add(new PageBlock(
                text,
                round2(minX),
                round2(avgY / lineSpans.size()),
                round2(Math.max(0.0, maxX - minX)),
                round2(maxH),
                avgFont,
                bold,
                italic,
                order++,
                tableRow
            ));
        }
        return result;
    }

    private String detectPrintedPageNumber(List<PageBlock> blocks, double pageHeight) {
        if (blocks.isEmpty() || pageHeight <= 0) return null;
        // Scan bottom 12% or top 10% for standalone page numbers (Arabic or Roman)
        for (int i = blocks.size() - 1; i >= 0; i--) {
            PageBlock b = blocks.get(i);
            String t = b.getText().trim();
            boolean inFooter = b.getY() >= pageHeight * 0.87;
            boolean inHeader = b.getY() <= pageHeight * 0.10;
            if (!inFooter && !inHeader) continue;
            if (t.matches("^(?:\\d{1,4}|[IVXLCDMivxlcdm]{1,6})$")) {
                return t;
            }
            String prefixed = t.replaceFirst("(?i)^page\\s*(?:no\\.?\\s*)?", "").trim();
            if (!prefixed.equals(t) && prefixed.matches("^(?:\\d{1,4}|[IVXLCDMivxlcdm]{1,6})$")) {
                return prefixed;
            }
        }
        return null;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
