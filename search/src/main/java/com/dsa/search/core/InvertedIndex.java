package com.dsa.search.core;

import com.dsa.search.core.ds.BloomFilter;
import com.dsa.search.core.ds.EditDistance;
import com.dsa.search.core.ds.MyHashTable;
import com.dsa.search.core.ds.TopKHeap;
import com.dsa.search.core.ds.Trie;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class InvertedIndex {

    public static class Posting {
        final long pageOrderId;
        final String documentName;
        final int pageNumber;
        int termFrequency;
        final List<Integer> lineIndices;
        final List<Integer> wordIndices;

        Posting(long pageOrderId, String documentName, int pageNumber) {
            this.pageOrderId = pageOrderId;
            this.documentName = documentName;
            this.pageNumber = pageNumber;
            this.termFrequency = 0;
            this.lineIndices = new ArrayList<>();
            this.wordIndices = new ArrayList<>();
        }
    }

    public static class IndexTelemetry {
        private final int documentCount;
        private final int totalPagesIndexed;
        private final int vocabularySize;
        private final int hashBucketCount;
        private final double hashLoadFactor;
        private final int hashMaxChainLength;
        private final int trieNodeCount;
        private final double bloomFillRatio;

        public IndexTelemetry(
            int documentCount,
            int totalPagesIndexed,
            int vocabularySize,
            int hashBucketCount,
            double hashLoadFactor,
            int hashMaxChainLength,
            int trieNodeCount,
            double bloomFillRatio
        ) {
            this.documentCount = documentCount;
            this.totalPagesIndexed = totalPagesIndexed;
            this.vocabularySize = vocabularySize;
            this.hashBucketCount = hashBucketCount;
            this.hashLoadFactor = hashLoadFactor;
            this.hashMaxChainLength = hashMaxChainLength;
            this.trieNodeCount = trieNodeCount;
            this.bloomFillRatio = bloomFillRatio;
        }

        public int getDocumentCount() { return documentCount; }
        public int getTotalPagesIndexed() { return totalPagesIndexed; }
        public int getVocabularySize() { return vocabularySize; }
        public int getHashBucketCount() { return hashBucketCount; }
        public double getHashLoadFactor() { return hashLoadFactor; }
        public int getHashMaxChainLength() { return hashMaxChainLength; }
        public int getTrieNodeCount() { return trieNodeCount; }
        public double getBloomFillRatio() { return bloomFillRatio; }
    }

    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private final MyHashTable<String, List<Posting>> index = new MyHashTable<>(256);
    private final BloomFilter bloomFilter = new BloomFilter(100_000);
    private final Trie vocabularyTrie = new Trie();

    // Cached raw lines per document -> pageNumber -> lines[]
    private final Map<String, Map<Integer, String[]>> pageTextCache = new LinkedHashMap<>();
    // Monotonic page order IDs so postings stay naturally sorted for O(P1 + P2) two-pointer merge
    private final Map<String, Long> pageOrderIds = new HashMap<>();
    private long nextPageOrderId = 1L;
    private int totalPagesIndexed = 0;

    public void clear() {
        lock.writeLock().lock();
        try {
            index.clear();
            bloomFilter.clear();
            vocabularyTrie.clear();
            pageTextCache.clear();
            pageOrderIds.clear();
            nextPageOrderId = 1L;
            totalPagesIndexed = 0;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public void cachePageLines(String documentName, int pageNumber, String[] lines) {
        lock.writeLock().lock();
        try {
            pageTextCache.computeIfAbsent(documentName, k -> new TreeMap<>()).put(pageNumber, lines);
            String pageKey = documentName + "#" + pageNumber;
            pageOrderIds.computeIfAbsent(pageKey, k -> nextPageOrderId++);
        } finally {
            lock.writeLock().unlock();
        }
    }

    public void addWord(String word, int pageNumber, String documentName, int lineNumber, int wordIndex) {
        String normalized = normalizeToken(word);
        if (normalized.isEmpty() || normalized.length() < 2) {
            return;
        }

        lock.writeLock().lock();
        try {
            String pageKey = documentName + "#" + pageNumber;
            long pageOrderId = pageOrderIds.computeIfAbsent(pageKey, k -> nextPageOrderId++);

            bloomFilter.add(normalized);
            vocabularyTrie.insert(normalized);

            List<Posting> postings = index.get(normalized);
            if (postings == null) {
                postings = new ArrayList<>();
                index.put(normalized, postings);
            }

            Posting targetPosting = null;
            if (!postings.isEmpty()) {
                Posting last = postings.get(postings.size() - 1);
                if (last.pageOrderId == pageOrderId) {
                    targetPosting = last;
                }
            }

            if (targetPosting == null) {
                targetPosting = new Posting(pageOrderId, documentName, pageNumber);
                if (postings.isEmpty() || postings.get(postings.size() - 1).pageOrderId < pageOrderId) {
                    postings.add(targetPosting);
                } else {
                    // Maintain sorted order by pageOrderId if out-of-order insertion occurs
                    int insertPos = findPostingInsertPos(postings, pageOrderId);
                    if (insertPos < postings.size() && postings.get(insertPos).pageOrderId == pageOrderId) {
                        targetPosting = postings.get(insertPos);
                    } else {
                        postings.add(insertPos, targetPosting);
                    }
                }
            }

            targetPosting.termFrequency++;
            targetPosting.lineIndices.add(Math.max(0, lineNumber - 1));
            targetPosting.wordIndices.add(wordIndex);
        } finally {
            lock.writeLock().unlock();
        }
    }

    private int findPostingInsertPos(List<Posting> postings, long pageOrderId) {
        int lo = 0;
        int hi = postings.size() - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            long midId = postings.get(mid).pageOrderId;
            if (midId == pageOrderId) return mid;
            if (midId < pageOrderId) lo = mid + 1;
            else hi = mid - 1;
        }
        return lo;
    }

    public void incrementTotalPages() {
        lock.writeLock().lock();
        try {
            this.totalPagesIndexed++;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public List<Trie.WordSuggestion> suggestWords(String prefix, int limit) {
        lock.readLock().lock();
        try {
            return vocabularyTrie.suggest(prefix, limit);
        } finally {
            lock.readLock().unlock();
        }
    }

    public List<SearchResult> search(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }

        String trimmed = query.trim();
        boolean phraseMode = trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"");
        String cleanQuery = trimmed.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").trim();
        if (cleanQuery.isEmpty()) {
            return List.of();
        }
        String[] rawWords = cleanQuery.split("\\s+");
        List<String> queryWords = new ArrayList<>();
        for (String w : rawWords) {
            if (w.length() >= 2 && !queryWords.contains(w)) {
                queryWords.add(w);
            }
        }
        if (queryWords.isEmpty()) {
            return List.of();
        }

        lock.readLock().lock();
        try {
            if (queryWords.size() == 1) {
                String word = queryWords.get(0);
                if (!bloomFilter.mightContain(word) || index.get(word) == null) {
                    String suggestion = findClosestWord(word);
                    if (suggestion != null) {
                        return List.of(new SearchResult(0, "Did you mean?", new ArrayList<>(), 0.0, suggestion));
                    }
                    return List.of();
                }
            }

            // Retrieve postings for each query term and run sorted O(P1 + P2) two-pointer intersection
            List<List<Posting>> termPostings = new ArrayList<>(queryWords.size());
            for (String qw : queryWords) {
                if (!bloomFilter.mightContain(qw)) {
                    return List.of();
                }
                List<Posting> list = index.get(qw);
                if (list == null || list.isEmpty()) {
                    return List.of();
                }
                termPostings.add(list);
            }

            // Keep postings intersected by pageOrderId while retaining every term's Posting per page
            List<Posting> intersectedAnchors = termPostings.get(0);
            for (int i = 1; i < termPostings.size(); i++) {
                intersectedAnchors = intersectTwoPointer(intersectedAnchors, termPostings.get(i));
                if (intersectedAnchors.isEmpty()) {
                    return List.of();
                }
            }

            // Build lookup of pageOrderId -> list of term Postings (so all query terms contribute to score & snippets)
            Set<Long> matchedPageIds = new HashSet<>(intersectedAnchors.size());
            for (Posting anchor : intersectedAnchors) {
                matchedPageIds.add(anchor.pageOrderId);
            }

            if (phraseMode && queryWords.size() > 1) {
                String[] phraseTokens = cleanQuery.split("\\s+");
                matchedPageIds = filterExactPhrasePages(matchedPageIds, phraseTokens);
                if (matchedPageIds.isEmpty()) {
                    return List.of();
                }
            }

            int pageCount = Math.max(1, totalPagesIndexed);
            Map<String, Double> docScores = new HashMap<>();
            Map<String, Map<Integer, Set<Integer>>> docPageLines = new HashMap<>();
            Map<String, Map<Integer, Integer>> docPageMatchCounts = new HashMap<>();

            for (int termIdx = 0; termIdx < termPostings.size(); termIdx++) {
                List<Posting> list = termPostings.get(termIdx);
                double idf = Math.log10(1.0 + (double) pageCount / list.size());

                for (Posting p : list) {
                    if (!matchedPageIds.contains(p.pageOrderId)) continue;

                    double tf = 1.0 + Math.log10(p.termFrequency);
                    double score = tf * idf;
                    docScores.merge(p.documentName, score, Double::sum);

                    Map<Integer, Set<Integer>> pageLines = docPageLines.computeIfAbsent(p.documentName, k -> new TreeMap<>());
                    Set<Integer> lineSet = pageLines.computeIfAbsent(p.pageNumber, k -> new TreeSet<>());
                    lineSet.addAll(p.lineIndices);

                    docPageMatchCounts
                        .computeIfAbsent(p.documentName, k -> new HashMap<>())
                        .merge(p.pageNumber, p.termFrequency, Integer::sum);
                }
            }

            TopKHeap<SearchResult> topHeap = new TopKHeap<>(10, SearchResult::getScore);
            Pattern highlightPattern = buildHighlightPattern(queryWords);

            for (Map.Entry<String, Double> docEntry : docScores.entrySet()) {
                String docName = docEntry.getKey();
                List<PageMatch> pageMatches = new ArrayList<>();
                Map<Integer, Set<Integer>> pageMap = docPageLines.get(docName);
                Map<Integer, String[]> docCache = pageTextCache.getOrDefault(docName, Map.of());

                for (Map.Entry<Integer, Set<Integer>> entry : pageMap.entrySet()) {
                    int pageNum = entry.getKey();
                    Set<Integer> lineIndices = entry.getValue();
                    String[] cachedLines = docCache.get(pageNum);
                    List<LineSnippet> snippets = new ArrayList<>();

                    for (int lineIdx : lineIndices) {
                        if (cachedLines != null && lineIdx >= 0 && lineIdx < cachedLines.length) {
                            String highlighted = highlightSafely(cachedLines[lineIdx].trim(), highlightPattern);
                            snippets.add(new LineSnippet(lineIdx + 1, highlighted));
                        }
                    }

                    int matchCount = docPageMatchCounts.getOrDefault(docName, Map.of()).getOrDefault(pageNum, lineIndices.size());
                    pageMatches.add(new PageMatch(pageNum, matchCount, snippets));
                }

                topHeap.add(new SearchResult(0, docName, pageMatches, docEntry.getValue(), null));
            }

            List<SearchResult> results = topHeap.getSortedResults();
            for (int i = 0; i < results.size(); i++) {
                results.get(i).setRank(i + 1);
            }
            return results;
        } finally {
            lock.readLock().unlock();
        }
    }

    /**
     * Finds the top textbook/notes pages matching a list of keywords (used by PYQ Analyzer
     * to link suggested practice questions directly to exact textbook pages).
     */
    public List<SearchResult> findSupportingPages(List<String> keywords, int maxDocs) {
        if (keywords == null || keywords.isEmpty()) {
            return List.of();
        }

        lock.readLock().lock();
        try {
            if (pageTextCache.isEmpty()) {
                return List.of();
            }

            List<String> cleanTerms = new ArrayList<>();
            for (String k : keywords) {
                String norm = normalizeToken(k);
                if (norm.length() >= 2 && !cleanTerms.contains(norm)) {
                    cleanTerms.add(norm);
                }
            }
            if (cleanTerms.isEmpty()) {
                return List.of();
            }

            int pageCount = Math.max(1, totalPagesIndexed);
            Map<String, Double> docScores = new HashMap<>();
            Map<String, Map<Integer, Double>> docPageScores = new HashMap<>();
            Map<String, Map<Integer, Set<Integer>>> docPageLines = new HashMap<>();
            Map<String, Set<String>> docMatchedTerms = new HashMap<>();

            for (String term : cleanTerms) {
                if (!bloomFilter.mightContain(term)) continue;
                List<Posting> postings = index.get(term);
                if (postings == null || postings.isEmpty()) continue;

                double idf = Math.log10(1.0 + (double) pageCount / postings.size());
                for (Posting p : postings) {
                    double score = (1.0 + Math.log10(p.termFrequency)) * idf;
                    docScores.merge(p.documentName, score, Double::sum);
                    docMatchedTerms.computeIfAbsent(p.documentName, k -> new HashSet<>()).add(term);
                    docPageScores
                        .computeIfAbsent(p.documentName, k -> new HashMap<>())
                        .merge(p.pageNumber, score, Double::sum);
                    docPageLines
                        .computeIfAbsent(p.documentName, k -> new TreeMap<>())
                        .computeIfAbsent(p.pageNumber, k -> new TreeSet<>())
                        .addAll(p.lineIndices);
                }
            }

            if (docScores.isEmpty()) {
                return List.of();
            }

            // Filter out weak single-word incidental matches when multiple keywords are queried
            int minTermsRequired = cleanTerms.size() >= 3 ? 2 : 1;
            TopKHeap<SearchResult> heap = new TopKHeap<>(maxDocs, SearchResult::getScore);
            Pattern highlightPattern = buildHighlightPattern(cleanTerms);

            for (Map.Entry<String, Double> entry : docScores.entrySet()) {
                String doc = entry.getKey();
                int matchedCount = docMatchedTerms.getOrDefault(doc, Set.of()).size();
                if (matchedCount < minTermsRequired) {
                    continue;
                }
                Map<Integer, Double> pScores = docPageScores.getOrDefault(doc, Map.of());
                List<Integer> topPages = new ArrayList<>(pScores.keySet());
                topPages.sort((a, b) -> Double.compare(pScores.getOrDefault(b, 0.0), pScores.getOrDefault(a, 0.0)));
                if (topPages.size() > 2) {
                    topPages = topPages.subList(0, 2);
                }

                List<PageMatch> pageMatches = new ArrayList<>();
                Map<Integer, String[]> docCache = pageTextCache.getOrDefault(doc, Map.of());
                for (int pageNum : topPages) {
                    Set<Integer> lineIndices = docPageLines.getOrDefault(doc, Map.of()).getOrDefault(pageNum, Set.of());
                    String[] cachedLines = docCache.get(pageNum);
                    List<LineSnippet> snippets = new ArrayList<>();
                    int added = 0;
                    for (int lineIdx : lineIndices) {
                        if (added >= 2) break;
                        if (cachedLines != null && lineIdx >= 0 && lineIdx < cachedLines.length) {
                            snippets.add(new LineSnippet(lineIdx + 1, highlightSafely(cachedLines[lineIdx].trim(), highlightPattern)));
                            added++;
                        }
                    }
                    pageMatches.add(new PageMatch(pageNum, lineIndices.size(), snippets));
                }

                heap.add(new SearchResult(0, doc, pageMatches, entry.getValue(), null));
            }

            List<SearchResult> results = heap.getSortedResults();
            for (int i = 0; i < results.size(); i++) {
                results.get(i).setRank(i + 1);
            }
            return results;
        } finally {
            lock.readLock().unlock();
        }
    }

    public boolean removeDocument(String documentName) {
        if (documentName == null || documentName.isBlank()) return false;
        lock.writeLock().lock();
        try {
            Map<Integer, String[]> removedPages = pageTextCache.remove(documentName);
            if (removedPages == null) {
                return false;
            }
            rebuildFromCache();
            return true;
        } finally {
            lock.writeLock().unlock();
        }
    }

    private void rebuildFromCache() {
        Map<String, Map<Integer, String[]>> snapshot = new LinkedHashMap<>(pageTextCache);
        index.clear();
        bloomFilter.clear();
        vocabularyTrie.clear();
        pageOrderIds.clear();
        nextPageOrderId = 1L;
        totalPagesIndexed = 0;

        for (Map.Entry<String, Map<Integer, String[]>> docEntry : snapshot.entrySet()) {
            String docName = docEntry.getKey();
            for (Map.Entry<Integer, String[]> pageEntry : docEntry.getValue().entrySet()) {
                int pageNum = pageEntry.getKey();
                String[] lines = pageEntry.getValue();
                for (int lineIdx = 0; lineIdx < lines.length; lineIdx++) {
                    String[] words = lines[lineIdx].split("\\s+");
                    for (int wordIdx = 0; wordIdx < words.length; wordIdx++) {
                        addWord(words[wordIdx], pageNum, docName, lineIdx + 1, wordIdx + 1);
                    }
                }
                totalPagesIndexed++;
            }
        }
    }

    public Map<String, Integer> listDocuments() {
        lock.readLock().lock();
        try {
            Map<String, Integer> docs = new LinkedHashMap<>();
            for (Map.Entry<String, Map<Integer, String[]>> entry : pageTextCache.entrySet()) {
                docs.put(entry.getKey(), entry.getValue().size());
            }
            return docs;
        } finally {
            lock.readLock().unlock();
        }
    }

    public IndexTelemetry getTelemetry() {
        lock.readLock().lock();
        try {
            return new IndexTelemetry(
                pageTextCache.size(),
                totalPagesIndexed,
                index.size(),
                index.bucketCount(),
                index.loadFactor(),
                index.maxChainLength(),
                vocabularyTrie.getNodeCount(),
                bloomFilter.getFillRatio()
            );
        } finally {
            lock.readLock().unlock();
        }
    }

    /**
     * Classic O(P1 + P2) two-pointer intersection on postings sorted by pageOrderId.
     */
    private List<Posting> intersectTwoPointer(List<Posting> p1, List<Posting> p2) {
        List<Posting> result = new ArrayList<>();
        int i = 0;
        int j = 0;
        while (i < p1.size() && j < p2.size()) {
            long id1 = p1.get(i).pageOrderId;
            long id2 = p2.get(j).pageOrderId;
            if (id1 == id2) {
                result.add(p1.get(i));
                i++;
                j++;
            } else if (id1 < id2) {
                i++;
            } else {
                j++;
            }
        }
        return result;
    }

    private Set<Long> filterExactPhrasePages(Set<Long> candidatePages, String[] phraseTokens) {
        Set<Long> confirmed = new HashSet<>();
        String phrase = String.join(" ", phraseTokens);

        for (Map.Entry<String, Map<Integer, String[]>> docEntry : pageTextCache.entrySet()) {
            String docName = docEntry.getKey();
            for (Map.Entry<Integer, String[]> pageEntry : docEntry.getValue().entrySet()) {
                int pageNum = pageEntry.getKey();
                Long pageId = pageOrderIds.get(docName + "#" + pageNum);
                if (pageId == null || !candidatePages.contains(pageId)) continue;

                String joined = String.join(" ", pageEntry.getValue())
                    .toLowerCase(Locale.ROOT)
                    .replaceAll("[^a-z0-9]+", " ")
                    .trim();
                if (joined.contains(phrase)) {
                    confirmed.add(pageId);
                }
            }
        }
        return confirmed;
    }

    private String findClosestWord(String query) {
        List<String> allWords = index.getKeys();
        String bestMatch = null;
        int minDistance = 3;
        for (String w : allWords) {
            if (Math.abs(w.length() - query.length()) > 2) continue;
            int dist = EditDistance.calculate(query, w);
            if (dist < minDistance) {
                minDistance = dist;
                bestMatch = w;
            }
        }
        return bestMatch;
    }

    private static String normalizeToken(String raw) {
        if (raw == null) return "";
        return raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static Pattern buildHighlightPattern(List<String> terms) {
        if (terms.isEmpty()) return null;
        StringBuilder sb = new StringBuilder("(?i)\\b(");
        for (int i = 0; i < terms.size(); i++) {
            if (i > 0) sb.append('|');
            sb.append(Pattern.quote(terms.get(i)));
        }
        sb.append(")\\b");
        return Pattern.compile(sb.toString());
    }

    private static String highlightSafely(String rawText, Pattern pattern) {
        String escaped = escapeHtml(rawText);
        if (pattern == null) return escaped;
        Matcher m = pattern.matcher(escaped);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(out, "<mark>" + Matcher.quoteReplacement(m.group(1)) + "</mark>");
        }
        m.appendTail(out);
        return out.toString();
    }

    private static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;");
    }
}
