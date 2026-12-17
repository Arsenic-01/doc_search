package com.dsa.search.pyq;

import com.dsa.search.core.ds.EditDistance;
import com.dsa.search.core.ds.MyHashTable;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Deterministic subject-matching scorer combining exact/OCR-tolerant subject code matching,
 * academic subject abbreviation expansion, normalized title token similarity, and fuzzy edit distance.
 */
public class SubjectMatcher {

    public static class SubjectProfile {
        private final String subjectName;
        private final String subjectCode;
        private final String semester;
        private final String branch;
        private final String curriculumScheme;

        public SubjectProfile(
            String subjectName,
            String subjectCode,
            String semester,
            String branch,
            String curriculumScheme
        ) {
            this.subjectName = subjectName == null ? "" : subjectName.trim();
            this.subjectCode = subjectCode == null ? "" : subjectCode.trim();
            this.semester = semester == null ? "" : semester.trim();
            this.branch = branch == null ? "" : branch.trim();
            this.curriculumScheme = curriculumScheme == null ? "" : curriculumScheme.trim();
        }

        public String getSubjectName() { return subjectName; }
        public String getSubjectCode() { return subjectCode; }
        public String getSemester() { return semester; }
        public String getBranch() { return branch; }
        public String getCurriculumScheme() { return curriculumScheme; }
    }

    public static class MatchScore {
        private final double score;
        private final double titleScore;
        private final boolean exactCodeMatch;
        private final boolean conflictingCode;
        private final String reason;

        public MatchScore(double score, double titleScore, boolean exactCodeMatch, boolean conflictingCode, String reason) {
            this.score = score;
            this.titleScore = titleScore;
            this.exactCodeMatch = exactCodeMatch;
            this.conflictingCode = conflictingCode;
            this.reason = reason;
        }

        public double getScore() { return score; }
        public double getTitleScore() { return titleScore; }
        public boolean isExactCodeMatch() { return exactCodeMatch; }
        public boolean isConflictingCode() { return conflictingCode; }
        public String getReason() { return reason; }
    }

    private static final MyHashTable<String, String> SUBJECT_ABBREVS = new MyHashTable<>(64);

    static {
        SUBJECT_ABBREVS.put("dsa", "data structures and algorithms");
        SUBJECT_ABBREVS.put("ds", "data structures");
        SUBJECT_ABBREVS.put("ads", "advanced data structures");
        SUBJECT_ABBREVS.put("oop", "object oriented programming");
        SUBJECT_ABBREVS.put("oops", "object oriented programming");
        SUBJECT_ABBREVS.put("os", "operating systems");
        SUBJECT_ABBREVS.put("dbms", "database management systems");
        SUBJECT_ABBREVS.put("cn", "computer networks");
        SUBJECT_ABBREVS.put("toc", "theory of computation");
        SUBJECT_ABBREVS.put("atcd", "automata theory and compiler design");
        SUBJECT_ABBREVS.put("daa", "design and analysis of algorithms");
        SUBJECT_ABBREVS.put("se", "software engineering");
        SUBJECT_ABBREVS.put("cd", "compiler design");
        SUBJECT_ABBREVS.put("cg", "computer graphics");
        SUBJECT_ABBREVS.put("ai", "artificial intelligence");
        SUBJECT_ABBREVS.put("ml", "machine learning");
        SUBJECT_ABBREVS.put("dl", "deep learning");
        SUBJECT_ABBREVS.put("nlp", "natural language processing");
        SUBJECT_ABBREVS.put("coa", "computer organization and architecture");
        SUBJECT_ABBREVS.put("cao", "computer architecture and organization");
        SUBJECT_ABBREVS.put("mp", "microprocessors");
        SUBJECT_ABBREVS.put("dld", "digital logic design");
        SUBJECT_ABBREVS.put("dm", "discrete mathematics");
        SUBJECT_ABBREVS.put("ps", "probability and statistics");
        SUBJECT_ABBREVS.put("wt", "web technologies");
        SUBJECT_ABBREVS.put("cc", "cloud computing");
        SUBJECT_ABBREVS.put("iot", "internet of things");
        SUBJECT_ABBREVS.put("is", "information security");
        SUBJECT_ABBREVS.put("cns", "cryptography and network security");
    }

    private static final Set<String> TITLE_STOP_WORDS = Set.of(
        "and", "of", "for", "the", "in", "to", "with", "using", "laboratory", "lab", "practical", "part"
    );

    public MatchScore scoreMatch(
        SubjectProfile target,
        String candidateTitle,
        String candidateCode,
        String candidateSemester,
        String candidateBranch,
        String candidateScheme
    ) {
        String targetCode = normalizeCode(target.getSubjectCode());
        String candCode = normalizeCode(candidateCode);
        // Support entering a subject code inside the subjectName field (e.g. subject="ML2303")
        if (targetCode.isEmpty() && target.getSubjectName().trim().matches("^[A-Za-z]{2,6}[-]?\\d{3,4}[A-Za-z]?$")) {
            targetCode = normalizeCode(target.getSubjectName());
        }

        boolean exactCode = false;
        boolean fuzzyCode = false;
        boolean conflictingCode = false;
        double codeScore = 0.0;

        if (!targetCode.isEmpty() && !candCode.isEmpty()) {
            if (targetCode.equals(candCode)) {
                exactCode = true;
                codeScore = 0.65;
            } else if (normalizeOcrCode(targetCode).equals(normalizeOcrCode(candCode))
                || isPrefixOnlyOcrMatch(targetCode, candCode)) {
                fuzzyCode = true;
                codeScore = 0.50;
            } else {
                conflictingCode = true;
            }
        }

        String cleanCandTitle = candidateTitle == null ? ""
            : candidateTitle.replaceFirst("(?i)^(?:PCC|MDM|BSC|ESC|PEC|ELC|EEMC|CC|HSSM|OE|MD|IKS|MDOE)\\s*[:\\-]\\s*", "").trim();
        String expandedTarget = expandSubjectAbbrev(target.getSubjectName());
        String expandedCandidate = expandSubjectAbbrev(cleanCandTitle);

        Set<String> tTokens = tokenizeTitle(expandedTarget);
        Set<String> cTokens = tokenizeTitle(expandedCandidate);

        double titleScore = 0.0;
        if (!tTokens.isEmpty() && !cTokens.isEmpty()) {
            int hits = 0;
            for (String t : tTokens) {
                if (cTokens.contains(t)) {
                    hits++;
                } else {
                    for (String c : cTokens) {
                        if (t.length() >= 4 && c.length() >= 4 && EditDistance.calculate(t, c) <= 1) {
                            hits++;
                            break;
                        }
                    }
                }
            }
            double jaccard = (double) hits / Math.max(1, tTokens.size() + cTokens.size() - hits);
            double containment = (double) hits / Math.min(tTokens.size(), cTokens.size());
            titleScore = 0.55 * jaccard + 0.45 * containment;

            String nTarget = normalizeTitle(expandedTarget);
            String nCand = normalizeTitle(expandedCandidate);
            if (!nTarget.isEmpty() && !nCand.isEmpty()) {
                if (nTarget.equals(nCand)) {
                    titleScore = Math.max(titleScore, 0.98);
                } else if (nCand.contains(nTarget) || nTarget.contains(nCand)) {
                    titleScore = Math.max(titleScore, 0.80);
                }
            }
        }

        double contextBonus = 0.0;
        if (!target.getSemester().isEmpty() && candidateSemester != null && !candidateSemester.isBlank()) {
            if (normalizeCode(target.getSemester()).equals(normalizeCode(candidateSemester))) {
                contextBonus += 0.06;
            } else {
                contextBonus -= 0.08;
            }
        }
        if (!target.getBranch().isEmpty() && candidateBranch != null && !candidateBranch.isBlank()) {
            String tb = target.getBranch().toLowerCase(Locale.ROOT);
            String cb = candidateBranch.toLowerCase(Locale.ROOT);
            if (cb.contains(tb) || tb.contains(cb)) contextBonus += 0.05;
        }
        if (!target.getCurriculumScheme().isEmpty() && candidateScheme != null && !candidateScheme.isBlank()) {
            String ts = target.getCurriculumScheme().toLowerCase(Locale.ROOT);
            String cs = candidateScheme.toLowerCase(Locale.ROOT);
            if (cs.contains(ts) || ts.contains(cs)) contextBonus += 0.05;
        }

        double combined;
        if (exactCode) {
            combined = Math.min(1.0, codeScore + 0.35 * titleScore + Math.max(0.0, contextBonus));
        } else if (fuzzyCode) {
            combined = Math.min(1.0, codeScore + 0.45 * titleScore + Math.max(0.0, contextBonus));
        } else if (conflictingCode) {
            // Different explicit subject code strongly penalizes match unless title is identical
            combined = Math.max(0.0, titleScore * 0.45 - 0.30);
        } else {
            combined = Math.max(0.0, Math.min(1.0, titleScore + contextBonus));
        }

        String reason;
        if (exactCode) {
            reason = "Exact subject code match (" + candidateCode + ")";
        } else if (fuzzyCode) {
            reason = "OCR-tolerant code match (" + candidateCode + ")";
        } else if (conflictingCode) {
            reason = "Subject code mismatch (found " + candidateCode + ", expected " + target.getSubjectCode() + ")";
        } else if (titleScore >= 0.65) {
            reason = "Strong normalized title match";
        } else if (titleScore >= 0.35) {
            reason = "Partial/fuzzy title match";
        } else {
            reason = "Weak or unrelated subject match";
        }

        return new MatchScore(round2(combined), round2(titleScore), exactCode, conflictingCode, reason);
    }

    public static String expandSubjectAbbrev(String text) {
        if (text == null || text.isBlank()) return "";
        String lower = text.toLowerCase(Locale.ROOT).trim();
        String direct = SUBJECT_ABBREVS.get(lower.replaceAll("[^a-z0-9]", ""));
        if (direct != null) {
            return direct;
        }
        String[] words = lower.replaceAll("[^a-z0-9\\s]", " ").split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (w.isEmpty()) continue;
            String exp = SUBJECT_ABBREVS.get(w);
            if (sb.length() > 0) sb.append(' ');
            sb.append(exp != null ? exp : w);
        }
        return sb.toString();
    }

    public static String normalizeCode(String code) {
        if (code == null) return "";
        return code.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    private static String normalizeOcrCode(String code) {
        return code.replace('O', '0').replace('I', '1').replace('L', '1');
    }

    /**
     * Allows OCR typos only in alphabetic department prefix when the numeric course ID matches identically
     * (so CS301 and CS302 are NEVER treated as a fuzzy match).
     */
    private static boolean isPrefixOnlyOcrMatch(String a, String b) {
        String digitsA = a.replaceAll("[^0-9]", "");
        String digitsB = b.replaceAll("[^0-9]", "");
        if (digitsA.isEmpty() || !digitsA.equals(digitsB)) {
            return false;
        }
        String prefixA = a.replaceAll("[0-9]", "");
        String prefixB = b.replaceAll("[0-9]", "");
        return EditDistance.calculate(prefixA, prefixB) <= 1;
    }

    private static String normalizeTitle(String title) {
        return title.toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9\\s]", " ")
            .replaceAll("\\s+", " ")
            .trim();
    }

    private static Set<String> tokenizeTitle(String title) {
        Set<String> tokens = new HashSet<>();
        for (String w : normalizeTitle(title).split("\\s+")) {
            if (w.length() < 2 || TITLE_STOP_WORDS.contains(w)) continue;
            // Basic plural normalization
            if (w.endsWith("s") && w.length() > 4) {
                w = w.substring(0, w.length() - 1);
            }
            tokens.add(w);
        }
        return tokens;
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
