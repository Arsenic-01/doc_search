package com.dsa.search.core;

import java.util.List;

public class PageMatch {
    private int pageNumber;
    private int matchCount;
    private List<LineSnippet> snippets; // UPDATED

    public PageMatch(int pageNumber, int matchCount, List<LineSnippet> snippets) {
        this.pageNumber = pageNumber;
        this.matchCount = matchCount;
        this.snippets = snippets;
    }

    public int getPageNumber() { return pageNumber; }
    public int getMatchCount() { return matchCount; }
    public List<LineSnippet> getSnippets() { return snippets; } // UPDATED
}