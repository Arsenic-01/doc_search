package com.dsa.search.core.ds;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Computes sparse TF-IDF vectors and Cosine Similarity across a set of texts
 * using MyHashTable for document-frequency lookups.
 */
public class TfIdfVectorizer {

    public static class SparseVector {
        private final Map<String, Double> weights;
        private final double norm;

        public SparseVector(Map<String, Double> weights) {
            this.weights = weights;
            double sumSq = 0.0;
            for (double v : weights.values()) {
                sumSq += v * v;
            }
            this.norm = Math.sqrt(sumSq);
        }

        public Map<String, Double> getWeights() {
            return weights;
        }

        public double getNorm() {
            return norm;
        }

        public double cosineSimilarity(SparseVector other) {
            if (this.norm == 0.0 || other.norm == 0.0) {
                return 0.0;
            }
            // Iterate over the smaller vector for O(min(|A|, |B|)) dot product
            Map<String, Double> small = this.weights.size() <= other.weights.size() ? this.weights : other.weights;
            Map<String, Double> large = small == this.weights ? other.weights : this.weights;

            double dot = 0.0;
            for (Map.Entry<String, Double> entry : small.entrySet()) {
                Double otherWeight = large.get(entry.getKey());
                if (otherWeight != null) {
                    dot += entry.getValue() * otherWeight;
                }
            }
            return dot / (this.norm * other.norm);
        }
    }

    private final MyHashTable<String, Integer> documentFrequencies = new MyHashTable<>(128);
    private final int totalDocuments;

    public TfIdfVectorizer(List<List<String>> tokenizedDocuments) {
        this.totalDocuments = Math.max(1, tokenizedDocuments.size());
        for (List<String> docTokens : tokenizedDocuments) {
            Set<String> seen = new HashSet<>(docTokens);
            for (String token : seen) {
                Integer current = documentFrequencies.get(token);
                documentFrequencies.put(token, current == null ? 1 : current + 1);
            }
        }
    }

    public SparseVector vectorize(List<String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return new SparseVector(Map.of());
        }
        Map<String, Integer> tfCounts = new HashMap<>();
        for (String token : tokens) {
            tfCounts.merge(token, 1, Integer::sum);
        }

        Map<String, Double> weights = new HashMap<>(tfCounts.size());
        for (Map.Entry<String, Integer> entry : tfCounts.entrySet()) {
            String term = entry.getKey();
            double tf = 1.0 + Math.log10(entry.getValue());
            Integer dfObj = documentFrequencies.get(term);
            int df = dfObj == null ? 0 : dfObj;
            // Smoothed IDF so even single-doc or ubiquitous terms stay meaningful
            double idf = Math.log10(1.0 + (double) totalDocuments / (df + 1.0)) + 0.5;
            // Give bigrams (term_a_term_b) a modest precision boost
            double ngramBoost = term.contains("_") ? 1.35 : 1.0;
            weights.put(term, tf * idf * ngramBoost);
        }
        return new SparseVector(weights);
    }
}
