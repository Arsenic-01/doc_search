package com.dsa.search.core;

public class LineSnippet {
    private int lineNumber;
    private String text;

    public LineSnippet(int lineNumber, String text) {
        this.lineNumber = lineNumber;
        this.text = text;
    }

    public int getLineNumber() { return lineNumber; }
    public String getText() { return text; }
}