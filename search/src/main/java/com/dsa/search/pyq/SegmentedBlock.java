package com.dsa.search.pyq;

/**
 * A single segmented logical line/block produced by {@link DocumentSegmenter}, retaining
 * FSM state classification, active subject/unit context, and source page geometry hints.
 */
public class SegmentedBlock {
    private final int pageNumber;
    private final String printedPageNumber;
    private final String rawText;
    private final DocumentBlockType blockType;
    private final String activeSubjectCode;
    private final String activeSubjectName;
    private final String activeUnit;
    private final String semesterOrModule;
    private final double fontSize;
    private final boolean bold;
    private final double x;
    private final double y;
    private final boolean tableRow;
    private final boolean pageContinuation;

    public SegmentedBlock(
        int pageNumber,
        String printedPageNumber,
        String rawText,
        DocumentBlockType blockType,
        String activeSubjectCode,
        String activeSubjectName,
        String activeUnit,
        String semesterOrModule,
        double fontSize,
        boolean bold,
        double x,
        double y,
        boolean tableRow,
        boolean pageContinuation
    ) {
        this.pageNumber = pageNumber;
        this.printedPageNumber = printedPageNumber;
        this.rawText = rawText;
        this.blockType = blockType;
        this.activeSubjectCode = activeSubjectCode;
        this.activeSubjectName = activeSubjectName;
        this.activeUnit = activeUnit;
        this.semesterOrModule = semesterOrModule;
        this.fontSize = fontSize;
        this.bold = bold;
        this.x = x;
        this.y = y;
        this.tableRow = tableRow;
        this.pageContinuation = pageContinuation;
    }

    public int getPageNumber() { return pageNumber; }
    public String getPrintedPageNumber() { return printedPageNumber; }
    public String getRawText() { return rawText; }
    public DocumentBlockType getBlockType() { return blockType; }
    public String getActiveSubjectCode() { return activeSubjectCode; }
    public String getActiveSubjectName() { return activeSubjectName; }
    public String getActiveUnit() { return activeUnit; }
    public String getSemesterOrModule() { return semesterOrModule; }
    public double getFontSize() { return fontSize; }
    public boolean isBold() { return bold; }
    public double getX() { return x; }
    public double getY() { return y; }
    public boolean isTableRow() { return tableRow; }
    public boolean isPageContinuation() { return pageContinuation; }

    public boolean isTheoryContent() {
        return blockType == DocumentBlockType.THEORY_SECTION
            || blockType == DocumentBlockType.UNIT_HEADER
            || blockType == DocumentBlockType.TOPIC_CONTENT;
    }
}
