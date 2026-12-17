package com.dsa.search.service;

import java.util.List;

/**
 * Represents text, layout geometry, and quality diagnostics extracted from a single PDF page, image, or plain-text fallback.
 */
public class ExtractedPage {

    public static class PageBlock {
        private String text;
        private double x;
        private double y;
        private double width;
        private double height;
        private double fontSize;
        private boolean bold;
        private boolean italic;
        private int readingOrder;
        private boolean tableRow;

        public PageBlock() {}

        public PageBlock(
            String text,
            double x,
            double y,
            double width,
            double height,
            double fontSize,
            boolean bold,
            boolean italic,
            int readingOrder,
            boolean tableRow
        ) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.fontSize = fontSize;
            this.bold = bold;
            this.italic = italic;
            this.readingOrder = readingOrder;
            this.tableRow = tableRow;
        }

        public String getText() { return text; }
        public void setText(String text) { this.text = text; }
        public double getX() { return x; }
        public void setX(double x) { this.x = x; }
        public double getY() { return y; }
        public void setY(double y) { this.y = y; }
        public double getWidth() { return width; }
        public void setWidth(double width) { this.width = width; }
        public double getHeight() { return height; }
        public void setHeight(double height) { this.height = height; }
        public double getFontSize() { return fontSize; }
        public void setFontSize(double fontSize) { this.fontSize = fontSize; }
        public boolean isBold() { return bold; }
        public void setBold(boolean bold) { this.bold = bold; }
        public boolean isItalic() { return italic; }
        public void setItalic(boolean italic) { this.italic = italic; }
        public int getReadingOrder() { return readingOrder; }
        public void setReadingOrder(int readingOrder) { this.readingOrder = readingOrder; }
        public boolean isTableRow() { return tableRow; }
        public void setTableRow(boolean tableRow) { this.tableRow = tableRow; }
    }

    private int pageNumber;
    private String printedPageNumber;
    private double pageWidth;
    private double pageHeight;
    private String text;
    private boolean ocrUsed;
    private double ocrConfidence;
    private double textQualityScore;
    private List<String> warnings;
    private List<PageBlock> blocks;

    public ExtractedPage() {}

    public ExtractedPage(
        int pageNumber,
        String text,
        boolean ocrUsed,
        double ocrConfidence,
        double textQualityScore,
        List<String> warnings
    ) {
        this.pageNumber = pageNumber;
        this.text = text;
        this.ocrUsed = ocrUsed;
        this.ocrConfidence = ocrConfidence;
        this.textQualityScore = textQualityScore;
        this.warnings = warnings;
    }

    public int getPageNumber() { return pageNumber; }
    public void setPageNumber(int pageNumber) { this.pageNumber = pageNumber; }
    public String getPrintedPageNumber() { return printedPageNumber; }
    public void setPrintedPageNumber(String printedPageNumber) { this.printedPageNumber = printedPageNumber; }
    public double getPageWidth() { return pageWidth; }
    public void setPageWidth(double pageWidth) { this.pageWidth = pageWidth; }
    public double getPageHeight() { return pageHeight; }
    public void setPageHeight(double pageHeight) { this.pageHeight = pageHeight; }
    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
    public boolean isOcrUsed() { return ocrUsed; }
    public void setOcrUsed(boolean ocrUsed) { this.ocrUsed = ocrUsed; }
    public double getOcrConfidence() { return ocrConfidence; }
    public void setOcrConfidence(double ocrConfidence) { this.ocrConfidence = ocrConfidence; }
    public double getTextQualityScore() { return textQualityScore; }
    public void setTextQualityScore(double textQualityScore) { this.textQualityScore = textQualityScore; }
    public List<String> getWarnings() { return warnings; }
    public void setWarnings(List<String> warnings) { this.warnings = warnings; }
    public List<PageBlock> getBlocks() { return blocks; }
    public void setBlocks(List<PageBlock> blocks) { this.blocks = blocks; }
}
