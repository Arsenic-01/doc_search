package com.dsa.search.core;

import java.util.List;

public class SearchResult {
    private int rank;
    private String documentName;
    private List<PageMatch> pageMatches;
    private double score;
    private String suggestion;

    public SearchResult(int rank, String documentName, List<PageMatch> pageMatches, double score, String suggestion) {
        this.rank = rank;
        this.documentName = documentName;
        this.pageMatches = pageMatches;
        this.score = score;
        this.suggestion = suggestion;
    }

    public int getRank() { return rank; }
    public void setRank(int rank) { this.rank = rank; }
    public String getDocumentName() { return documentName; }
    public List<PageMatch> getPageMatches() { return pageMatches; }
    public double getScore() { return score; }
    public String getSuggestion() { return suggestion; }
    public void setSuggestion(String suggestion) { this.suggestion = suggestion; }
}