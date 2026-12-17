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

    private static final Set<String> TEXTBOOK_FILLER_TERMS = Set.of(
        "one", "two", "three", "four", "five", "six", "using", "use", "used", "own", "each",
        "provide", "providing", "syntax", "suitable", "program", "write", "develop", "implement",
        "elaborate", "explain", "discuss", "demonstrate", "key", "distinction", "method", "methods",
        "questions", "question", "important", "features", "java"
    );

    /**
     * Finds the top textbook/notes pages matching a list of keywords (used by PYQ Analyzer
     * to link suggested practice questions directly to exact textbook pages).
     */
    public List<SearchResult> findSupportingPages(List<String> keywords, int maxDocs) {
        return findSupportingPages(keywords, maxDocs, null);
    }

    public List<SearchResult> findSupportingPages(
        List<String> keywords,
        int maxDocs,
        Set<String> allowedDocuments
    ) {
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
                if (norm.length() >= 3 && !TEXTBOOK_FILLER_TERMS.contains(norm) && !cleanTerms.contains(norm)) {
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
            Map<String, Map<Integer, Set<String>>> docPageMatchedTerms = new HashMap<>();

            for (String term : cleanTerms) {
                if (!bloomFilter.mightContain(term)) continue;
                List<Posting> postings = index.get(term);
                if (postings == null || postings.isEmpty()) continue;

                double idf = Math.log10(1.0 + (double) pageCount / postings.size());
                for (Posting p : postings) {
                    if (allowedDocuments != null && !allowedDocuments.isEmpty()
                        && !allowedDocuments.contains(p.documentName)) {
                        continue;
                    }
                    double score = (1.0 + Math.log10(p.termFrequency)) * idf;
                    docScores.merge(p.documentName, score, Double::sum);
                    docPageMatchedTerms
                        .computeIfAbsent(p.documentName, k -> new HashMap<>())
                        .computeIfAbsent(p.pageNumber, k -> new HashSet<>())
                        .add(term);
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

            // Require >= 2 distinct non-filler domain keywords on the SAME page when query has >= 2 terms
            int minPageTermsRequired = cleanTerms.size() >= 2 ? 2 : 1;
            TopKHeap<SearchResult> heap = new TopKHeap<>(maxDocs, SearchResult::getScore);
            Pattern highlightPattern = buildHighlightPattern(cleanTerms);

            for (Map.Entry<String, Double> entry : docScores.entrySet()) {
                String doc = entry.getKey();
                Map<Integer, Double> pScores = docPageScores.getOrDefault(doc, Map.of());
                Map<Integer, Set<String>> pageTermsMap = docPageMatchedTerms.getOrDefault(doc, Map.of());
                Map<Integer, String[]> docCache = pageTextCache.getOrDefault(doc, Map.of());

                // Filter and boost individual pages based on same-page term density, explanatory quality, and headings
                Map<Integer, Double> refinedPageScores = new HashMap<>();
                for (Map.Entry<Integer, Double> pe : pScores.entrySet()) {
                    int pageNum = pe.getKey();
                    int samePageTerms = pageTermsMap.getOrDefault(pageNum, Set.of()).size();
                    if (samePageTerms < minPageTermsRequired) {
                        continue;
                    }
                    String[] cachedLines = docCache.get(pageNum);
                    if (isBoilerplateTextbookPage(cachedLines)) {
                        continue;
                    }
                    double bonus = computePageExplanationBonus(cachedLines, cleanTerms);
                    double totalPageScore = pe.getValue() + bonus;
                    if (totalPageScore >= 1.5) {
                        refinedPageScores.put(pageNum, totalPageScore);
                    }
                }

                if (refinedPageScores.isEmpty()) {
                    continue;
                }

                List<Integer> topPages = new ArrayList<>(refinedPageScores.keySet());
                topPages.sort((a, b) -> Double.compare(
                    refinedPageScores.getOrDefault(b, 0.0),
                    refinedPageScores.getOrDefault(a, 0.0)
                ));
                if (topPages.size() > 2) {
                    topPages = topPages.subList(0, 2);
                }

                double bestDocScore = 0.0;
                List<PageMatch> pageMatches = new ArrayList<>();
                for (int pageNum : topPages) {
                    bestDocScore += refinedPageScores.getOrDefault(pageNum, 0.0);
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

                double roundedScore = Math.round(bestDocScore * 100.0) / 100.0;
                heap.add(new SearchResult(0, doc, pageMatches, roundedScore, null));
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

    private boolean isBoilerplateTextbookPage(String[] lines) {
        if (lines == null || lines.length == 0) return true;
        int dotLeaderLines = 0;
        int indexLikeLines = 0;
        int nonEmpty = 0;
        StringBuilder head = new StringBuilder();

        for (int i = 0; i < lines.length; i++) {
            String t = lines[i] == null ? "" : lines[i].trim();
            if (t.isEmpty()) continue;
            nonEmpty++;
            if (i < 6) head.append(t.toLowerCase(Locale.ROOT)).append(' ');
            if (t.matches(".*\\.{4,}\\s*\\d+\\s*$")) dotLeaderLines++;
            if (t.matches("^[A-Za-z][A-Za-z\\s\\-,]{2,35}\\s+\\d{1,3}(?:,\\s*\\d{1,3})*$")) indexLikeLines++;
        }

        if (nonEmpty == 0) return true;
        String headStr = head.toString();
        if (headStr.contains("table of contents") || headStr.contains("isbn ") || headStr.contains("all rights reserved")
            || headStr.contains("bibliography") || headStr.startsWith("index ")) {
            return true;
        }
        return dotLeaderLines >= 4 || indexLikeLines >= 6;
    }

    private double computePageExplanationBonus(String[] lines, List<String> cleanTerms) {
        if (lines == null || lines.length == 0) return 0.0;
        double bonus = 0.0;
        String joined = String.join(" ", lines).toLowerCase(Locale.ROOT);

        // Phrase proximity bonus for adjacent query terms
        for (int i = 0; i < cleanTerms.size() - 1; i++) {
            if (joined.contains(cleanTerms.get(i) + " " + cleanTerms.get(i + 1))) {
                bonus += 0.65;
            }
        }

        // Heading / chapter / section line match bonus
        int headingLimit = Math.min(lines.length, 15);
        for (int i = 0; i < headingLimit; i++) {
            String line = lines[i] == null ? "" : lines[i].trim().toLowerCase(Locale.ROOT);
            if (line.length() >= 4 && line.length() <= 80) {
                int hits = 0;
                for (String term : cleanTerms) {
                    if (line.contains(term)) hits++;
                }
                if (hits >= 2 || (hits == 1 && (line.contains("chapter") || line.contains("section") || line.matches("^\\d+(?:\\.\\d+)*\\s+.*")))) {
                    bonus += 0.75;
                    break;
                }
            }
        }
        return bonus;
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
