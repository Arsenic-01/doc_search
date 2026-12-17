package com.dsa.search.core.ds;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic academic text normalizer, stemmer, stopword filter, and synonym expander
 * built using MyHashTable for O(1) lookup without external NLP libraries.
 */
public class TextNormalizer {

    private static final Set<String> STOP_WORDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        "a", "an", "the", "and", "or", "but", "if", "then", "else", "when", "where", "while",
        "of", "in", "on", "at", "to", "for", "from", "by", "with", "about", "into", "over",
        "under", "between", "among", "through", "during", "before", "after", "above", "below",
        "is", "are", "was", "were", "be", "been", "being", "have", "has", "had", "do", "does",
        "did", "can", "could", "will", "would", "shall", "should", "may", "might", "must",
        "this", "that", "these", "those", "it", "its", "they", "their", "them", "we", "our",
        "you", "your", "any", "all", "each", "every", "some", "no", "not", "only", "also",
        "such", "as", "than", "so", "very", "more", "most", "other", "another",
        // Exam question command / boilerplate filler words
        "explain", "discuss", "describe", "define", "illustrate", "state", "list", "enumerate",
        "mention", "name", "identify", "give", "write", "short", "note", "notes", "brief",
        "briefly", "detail", "details", "detailed", "what", "why", "how", "which", "whom",
        "compare", "contrast", "differentiate", "distinguish", "difference", "differences",
        "advantages", "disadvantages", "merits", "demerits", "pros", "cons",
        "applications", "example", "examples", "suitable", "neat", "diagram", "diagrams",
        "sketch", "labeled", "labelled", "figure", "derive", "derivation", "expression",
        "prove", "show", "verify", "solve", "find", "calculate", "compute", "evaluate",
        "determine", "obtain", "draw", "construct", "design", "implement", "analyze",
        "analyse", "justify", "comment", "following", "given", "below", "marks", "mark",
        "question", "unit", "module", "chapter", "part", "section", "attempt", "answer", "working"
    )));

    private static final Pattern ACRONYM_DEF_PATTERN =
        Pattern.compile("\\b([A-Z][a-zA-Z]+(?:\\s+[A-Z]?[a-zA-Z]+){1,4})\\s*\\(([A-Z]{2,8})\\)");

    private final MyHashTable<String, String> synonymMap = new MyHashTable<>(128);
    private final Set<String> learnedAcronyms = new LinkedHashSet<>();

    public TextNormalizer() {
        registerDefaultAcademicSynonyms();
    }

    private void registerDefaultAcademicSynonyms() {
        addAlias("os", "operating system");
        addAlias("dbms", "database management system");
        addAlias("rdbms", "relational database management system");
        addAlias("sql", "structured query language");
        addAlias("bst", "binary search tree");
        addAlias("bfs", "breadth first search");
        addAlias("dfs", "depth first search");
        addAlias("mst", "minimum spanning tree");
        addAlias("dag", "directed acyclic graph");
        addAlias("dp", "dynamic programming");
        addAlias("lru", "least recently used");
        addAlias("fifo", "first in first out");
        addAlias("lifo", "last in first out");
        addAlias("fcfs", "first come first served");
        addAlias("sjf", "shortest job first");
        addAlias("rr", "round robin");
        addAlias("ipc", "interprocess communication");
        addAlias("cpu", "central processing unit");
        addAlias("tlb", "translation lookaside buffer");
        addAlias("mmu", "memory management unit");
        addAlias("raid", "redundant array independent disks");
        addAlias("acid", "atomicity consistency isolation durability");
        addAlias("bcnf", "boyce codd normal form");
        addAlias("1nf", "first normal form");
        addAlias("2nf", "second normal form");
        addAlias("3nf", "third normal form");
        addAlias("tcp", "transmission control protocol");
        addAlias("udp", "user datagram protocol");
        addAlias("ip", "internet protocol");
        addAlias("http", "hypertext transfer protocol");
        addAlias("dns", "domain name system");
        addAlias("arp", "address resolution protocol");
        addAlias("nat", "network address translation");
        addAlias("crc", "cyclic redundancy check");
        addAlias("csma", "carrier sense multiple access");
        addAlias("osi", "open systems interconnection");
        addAlias("oop", "object oriented programming");
        addAlias("api", "application programming interface");
        addAlias("dfa", "deterministic finite automaton");
        addAlias("nfa", "nondeterministic finite automaton");
        addAlias("cfg", "context free grammar");
        addAlias("pda", "pushdown automaton");
        addAlias("tm", "turing machine");
        addAlias("cnf", "chomsky normal form");
        addAlias("gnf", "greibach normal form");
        addAlias("cnn", "convolutional neural network");
        addAlias("rnn", "recurrent neural network");
        addAlias("ann", "artificial neural network");
        addAlias("svm", "support vector machine");
        addAlias("knn", "k nearest neighbor");
        addAlias("pca", "principal component analysis");
        addAlias("nlp", "natural language processing");
        addAlias("rag", "retrieval augmented generation");
        addAlias("rsa", "rivest shamir adleman");
        addAlias("aes", "advanced encryption standard");
        addAlias("des", "data encryption standard");
        addAlias("mac", "medium access control");
        addAlias("alu", "arithmetic logic unit");
        addAlias("isa", "instruction set architecture");
        addAlias("risc", "reduced instruction set computer");
        addAlias("cisc", "complex instruction set computer");
        addAlias("dma", "direct memory access");
        addAlias("io", "input output");
        addAlias("ll", "linked list");
        addAlias("dll", "doubly linked list");
        addAlias("cll", "circular linked list");
        addAlias("avl", "avl tree self balancing");
        addAlias("bpt", "b plus tree");
        addAlias("hash", "hashing hash table");
        addAlias("push", "stack push operation");
        addAlias("pop", "stack pop operation");
        addAlias("enqueue", "queue enqueue operation");
        addAlias("dequeue", "queue dequeue operation");
    }

    public void addAlias(String acronym, String expansion) {
        if (acronym == null || expansion == null) return;
        String key = acronym.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        String val = expansion.toLowerCase(Locale.ROOT).trim();
        if (!key.isEmpty() && !val.isEmpty()) {
            synonymMap.put(key, val);
        }
    }

    /**
     * Dynamically learns "Full Term (ACR)" pairs from isolated subject content, professor notes, or validated PYQs.
     */
    public void learnAcronymsFromText(String rawText) {
        if (rawText == null || rawText.isBlank()) return;
        Matcher m = ACRONYM_DEF_PATTERN.matcher(rawText);
        while (m.find()) {
            String fullTerm = m.group(1).trim();
            String acronym = m.group(2).trim();
            addAlias(acronym, fullTerm);
            learnedAcronyms.add(acronym.toUpperCase(Locale.ROOT) + " = " + fullTerm);
        }
    }

    public List<String> getLearnedAcronyms() {
        return new ArrayList<>(learnedAcronyms);
    }

    public List<String> extractContentTokens(String text) {
        if (text == null || text.isBlank()) return List.of();
        String cleaned = text.toLowerCase(Locale.ROOT)
            .replaceAll("['’]s\\b", "")
            .replaceAll("[^a-z0-9+\\-\\s]", " ");
        String[] rawTokens = cleaned.split("\\s+");
        List<String> tokens = new ArrayList<>();

        for (String raw : rawTokens) {
            String token = raw.replaceAll("^[^a-z0-9]+|[^a-z0-9]+$", "");
            if (token.isEmpty()) continue;

            // Keep short technical acronyms if registered (e.g. os, dp, io, ip)
            boolean isKnownAlias = synonymMap.containsKey(token);
            if (token.length() < 2 && !isKnownAlias) continue;
            if (STOP_WORDS.contains(token)) continue;
            if (token.matches("\\d+")) continue; // Ignore standalone numbers (question numbers/marks)

            String expansion = synonymMap.get(token);
            if (expansion != null) {
                tokens.add(token);
                for (String expPart : expansion.split("\\s+")) {
                    if (!STOP_WORDS.contains(expPart) && expPart.length() >= 2) {
                        tokens.add(stem(expPart));
                    }
                }
            } else {
                tokens.add(stem(token));
            }
        }
        return tokens;
    }

    /**
     * Produces unigrams, bigrams, and trigrams for high-precision academic phrase matching.
     */
    public List<String> extractNgramFeatures(String text) {
        List<String> unigrams = extractContentTokens(text);
        if (unigrams.isEmpty()) return List.of();

        List<String> features = new ArrayList<>(unigrams.size() * 3);
        features.addAll(unigrams);
        for (int i = 0; i < unigrams.size() - 1; i++) {
            String a = unigrams.get(i);
            String b = unigrams.get(i + 1);
            if (!a.equals(b)) {
                features.add(a + "_" + b);
            }
            if (i < unigrams.size() - 2) {
                String c = unigrams.get(i + 2);
                if (!a.equals(b) && !b.equals(c)) {
                    features.add(a + "_" + b + "_" + c);
                }
            }
        }
        return features;
    }

    /**
     * Classifies fine-grained question intent so distinct question types
     * (e.g., stack operations vs stack-vs-queue comparison vs linked-list implementation)
     * do not accidentally merge in DSU clustering.
     */
    public String classifyIntent(String text) {
        if (text == null || text.isBlank()) return "CONCEPTUAL";
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.matches(".*\\b(compare|contrast|differentiate|distinguish|difference\\s+between|versus|vs\\.?)\\b.*")) {
            return "COMPARISON";
        }
        if (lower.matches(".*\\b(implement|program|code|write\\s+a\\s+function|write\\s+a\\s+program|using\\s+linked\\s+list|using\\s+array|using\\s+stack|class\\s+demonstrating)\\b.*")) {
            return "IMPLEMENTATION";
        }
        if (lower.matches(".*\\b(calculate|compute|solve|gantt|waiting\\s+time|page\\s+fault|hit\\s+ratio|trace|simulate|insert\\s+the\\s+keys|safe\\s+sequence|given\\s+the\\s+following)\\b.*")) {
            return "NUMERICAL";
        }
        if (lower.matches(".*\\b(derive|derivation|prove|recurrence|complexity\\s+proof|theorem|formula)\\b.*")) {
            return "DERIVATION";
        }
        if (lower.matches(".*\\b(operations?|working|mechanism|algorithm|steps?|push|pop|enqueue|dequeue|traversal)\\b.*")) {
            return "OPERATIONS";
        }
        if (lower.matches(".*\\b(define|what\\s+is|what\\s+are|state|advantages|disadvantages|applications)\\b.*")) {
            return "DEFINITION";
        }
        return "CONCEPTUAL";
    }

    public boolean hasNegationOrException(String text) {
        if (text == null) return false;
        return text.toLowerCase(Locale.ROOT).matches(".*\\b(not|never|except|without|cannot|fails?|violation|invalid)\\b.*");
    }

    /**
     * Extracts clean keyword roots suitable for querying InvertedIndex.
     */
    public List<String> extractSearchKeywords(String text, int maxKeywords) {
        if (text == null || text.isBlank()) return List.of();
        String cleaned = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s]", " ");
        String[] rawTokens = cleaned.split("\\s+");
        Set<String> unique = new LinkedHashSet<>();
        for (String t : rawTokens) {
            if (t.length() < 2 || STOP_WORDS.contains(t) || t.matches("\\d+")) continue;
            unique.add(t);
            if (unique.size() >= maxKeywords) break;
        }
        return new ArrayList<>(unique);
    }

    public String stem(String word) {
        if (word == null || word.length() <= 3) return word == null ? "" : word;
        String w = word.toLowerCase(Locale.ROOT);
        if ("safety".equals(w)) return "safe";

        if (w.endsWith("ies") && w.length() > 4) {
            w = w.substring(0, w.length() - 3) + "y";
        } else if (w.endsWith("ied") && w.length() > 4) {
            w = w.substring(0, w.length() - 3) + "y";
        } else if (w.endsWith("sses") && w.length() > 5) {
            w = w.substring(0, w.length() - 2);
        } else if (w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("us") && !w.endsWith("is") && w.length() > 3) {
            w = w.substring(0, w.length() - 1);
        }

        if (w.endsWith("ization") && w.length() > 9) {
            w = w.substring(0, w.length() - 7) + "ize";
        } else if (w.endsWith("ation") && w.length() > 7) {
            w = w.substring(0, w.length() - 5) + "e";
        } else if (w.endsWith("tion") && w.length() > 6) {
            w = w.substring(0, w.length() - 3) + "t";
        } else if (w.endsWith("ing") && w.length() > 5) {
            w = w.substring(0, w.length() - 3);
        } else if (w.endsWith("ed") && w.length() > 4) {
            w = w.substring(0, w.length() - 2);
        } else if (w.endsWith("ment") && w.length() > 6) {
            w = w.substring(0, w.length() - 4);
        } else if (w.endsWith("ness") && w.length() > 6) {
            w = w.substring(0, w.length() - 4);
        } else if (w.endsWith("ity") && w.length() > 5) {
            w = w.substring(0, w.length() - 3);
        } else if (w.endsWith("ly") && w.length() > 4) {
            w = w.substring(0, w.length() - 2);
        }

        return w;
    }

    public boolean isStopWord(String word) {
        return word == null || STOP_WORDS.contains(word.toLowerCase(Locale.ROOT));
    }
}
