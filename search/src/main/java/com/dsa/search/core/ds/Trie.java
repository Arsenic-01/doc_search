package com.dsa.search.core.ds;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Trie {

    private static class TrieNode {
        final Map<Character, TrieNode> children = new HashMap<>();
        boolean isEndOfWord = false;
        int frequency = 0;
    }

    public static class WordSuggestion {
        private final String word;
        private final int frequency;

        public WordSuggestion(String word, int frequency) {
            this.word = word;
            this.frequency = frequency;
        }

        public String getWord() { return word; }
        public int getFrequency() { return frequency; }
    }

    private TrieNode root = new TrieNode();
    private int nodeCount = 1;
    private int uniqueWordCount = 0;

    public void insert(String word) {
        if (word == null || word.isEmpty()) return;
        TrieNode current = root;
        for (int i = 0; i < word.length(); i++) {
            char ch = word.charAt(i);
            TrieNode next = current.children.get(ch);
            if (next == null) {
                next = new TrieNode();
                current.children.put(ch, next);
                nodeCount++;
            }
            current = next;
        }
        if (!current.isEndOfWord) {
            current.isEndOfWord = true;
            uniqueWordCount++;
        }
        current.frequency++;
    }

    public boolean contains(String word) {
        TrieNode node = findNode(word);
        return node != null && node.isEndOfWord;
    }

    public List<WordSuggestion> suggest(String prefix, int limit) {
        if (prefix == null || prefix.isBlank() || limit <= 0) {
            return List.of();
        }
        String cleanPrefix = prefix.toLowerCase().replaceAll("[^a-z0-9]", "");
        if (cleanPrefix.isEmpty()) {
            return List.of();
        }
        TrieNode start = findNode(cleanPrefix);
        if (start == null) {
            return List.of();
        }

        TopKHeap<WordSuggestion> heap = new TopKHeap<>(limit, WordSuggestion::getFrequency);
        StringBuilder path = new StringBuilder(cleanPrefix);
        collect(start, path, heap);
        return heap.getSortedResults();
    }

    private TrieNode findNode(String prefix) {
        TrieNode current = root;
        for (int i = 0; i < prefix.length(); i++) {
            current = current.children.get(prefix.charAt(i));
            if (current == null) {
                return null;
            }
        }
        return current;
    }

    private void collect(TrieNode node, StringBuilder path, TopKHeap<WordSuggestion> heap) {
        if (node.isEndOfWord) {
            heap.add(new WordSuggestion(path.toString(), node.frequency));
        }
        for (Map.Entry<Character, TrieNode> entry : node.children.entrySet()) {
            path.append(entry.getKey());
            collect(entry.getValue(), path, heap);
            path.deleteCharAt(path.length() - 1);
        }
    }

    public void clear() {
        root = new TrieNode();
        nodeCount = 1;
        uniqueWordCount = 0;
    }

    public int getNodeCount() {
        return nodeCount;
    }

    public int getUniqueWordCount() {
        return uniqueWordCount;
    }
}
