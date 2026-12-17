package com.dsa.search.pyq;

import com.dsa.search.core.ds.MyHashTable;
import com.dsa.search.core.ds.TextNormalizer;
import com.dsa.search.pyq.DocumentNoiseFilter.CleanedPage;
import com.dsa.search.pyq.DocumentNoiseFilter.ExtractedMetadata;
import com.dsa.search.pyq.DocumentNoiseFilter.FilterResult;
import com.dsa.search.pyq.PyqModels.PaperProcessingSummary;
import com.dsa.search.pyq.PyqModels.ParsedQuestion;
import com.dsa.search.pyq.PyqModels.PyqPaperInput;
import com.dsa.search.pyq.PyqModels.SyllabusTopic;
import com.dsa.search.pyq.SubjectMatcher.MatchScore;
import com.dsa.search.pyq.SubjectMatcher.SubjectProfile;
import com.dsa.search.service.ExtractedPage;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits multi-exam PDFs, inherits subject metadata across continuation pages,
 * deduplicates exact/normalized/near-duplicate papers, validates papers against the target subject,
 * and invokes PyqQuestionParser on accepted segments.
 */
public class PaperPreprocessor {

    public static class ProcessedPapersResult {
        private final List<ParsedQuestion> acceptedQuestions;
        private final List<PaperProcessingSummary> paperSummaries;
        private final int acceptedCount;
        private final int rejectedCount;
        private final int ambiguousCount;
        private final int duplicatesRemoved;
        private final int noiseLinesRemoved;
        private final List<String> warnings;

        public ProcessedPapersResult(
            List<ParsedQuestion> acceptedQuestions,
            List<PaperProcessingSummary> paperSummaries,
            int acceptedCount,
            int rejectedCount,
            int ambiguousCount,
            int duplicatesRemoved,
            int noiseLinesRemoved,
            List<String> warnings
        ) {
            this.acceptedQuestions = acceptedQuestions;
            this.paperSummaries = paperSummaries;
            this.acceptedCount = acceptedCount;
            this.rejectedCount = rejectedCount;
            this.ambiguousCount = ambiguousCount;
            this.duplicatesRemoved = duplicatesRemoved;
            this.noiseLinesRemoved = noiseLinesRemoved;
            this.warnings = warnings;
        }

        public List<ParsedQuestion> getAcceptedQuestions() { return acceptedQuestions; }
        public List<PaperProcessingSummary> getPaperSummaries() { return paperSummaries; }
        public int getAcceptedCount() { return acceptedCount; }
        public int getRejectedCount() { return rejectedCount; }
        public int getAmbiguousCount() { return ambiguousCount; }
        public int getDuplicatesRemoved() { return duplicatesRemoved; }
        public int getNoiseLinesRemoved() { return noiseLinesRemoved; }
        public List<String> getWarnings() { return warnings; }
    }

    private static class ExamSegment {
        final String paperId;
        final String paperLabel;
        final String sourceDocument;
        final List<ExtractedPage> rawPages;
        final Integer explicitYear;
        final String explicitSession;

        ExamSegment(
            String paperId,
            String paperLabel,
            String sourceDocument,
            List<ExtractedPage> rawPages,
            Integer explicitYear,
            String explicitSession
        ) {
            this.paperId = paperId;
            this.paperLabel = paperLabel;
            this.sourceDocument = sourceDocument;
            this.rawPages = rawPages;
            this.explicitYear = explicitYear;
            this.explicitSession = explicitSession;
        }
    }

    private static final Pattern NEW_EXAM_BOUNDARY = Pattern.compile(
        "(?:Title\\s*:\\s*Question\\s*Paper|Examination\\s*:\\s*(?:ESE|End|Mid|Winter|Summer)|"
            + "Subject\\s*Code\\s*:\\s*[A-Z]{2,6}[-]?\\d{3,4}|Course\\s*Code\\s*:\\s*[A-Z]{2,6}[-]?\\d{3,4})",
        Pattern.CASE_INSENSITIVE
    );

    private final DocumentNoiseFilter noiseFilter = new DocumentNoiseFilter();
    private final PyqQuestionParser questionParser = new PyqQuestionParser();
    private final SubjectMatcher subjectMatcher = new SubjectMatcher();

    public ProcessedPapersResult processPapers(
        List<PyqPaperInput> inputs,
        SubjectProfile targetSubject,
        List<SyllabusTopic> syllabusTopics,
        Map<String, String> paperOverrides,
        TextNormalizer normalizer,
        PyqAnalyzerProperties props
    ) {
        List<ExamSegment> segments = splitIntoExamSegments(inputs);

        // Build syllabus content vocabulary for topic-overlap validation when paper header is sparse
        Set<String> syllabusTokens = new HashSet<>();
        for (SyllabusTopic st : syllabusTopics) {
            syllabusTokens.addAll(normalizer.extractContentTokens(st.getUnitName() + " " + st.getTopicName()));
            for (String sub : st.getSubtopics()) {
                syllabusTokens.addAll(normalizer.extractContentTokens(sub));
            }
        }

        MyHashTable<String, String> exactHashes = new MyHashTable<>(32);
        MyHashTable<String, String> normalizedHashes = new MyHashTable<>(32);
        List<Set<String>> seenShingles = new ArrayList<>();
        List<String> seenShingleLabels = new ArrayList<>();

        List<ParsedQuestion> acceptedQuestions = new ArrayList<>();
        List<PaperProcessingSummary> summaries = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        int acceptedCount = 0;
        int rejectedCount = 0;
        int ambiguousCount = 0;
        int duplicatesRemoved = 0;
        int noiseRemoved = 0;

        for (int idx = 0; idx < segments.size(); idx++) {
            ExamSegment seg = segments.get(idx);

            // 1. Extract metadata & strip repeated headers/footers/noise
            FilterResult filtered = noiseFilter.filterPages(seg.rawPages, true);
            noiseRemoved += filtered.getRemovedNoiseLines();
            ExtractedMetadata meta = filtered.getDocumentMetadata();

            Integer year = seg.explicitYear != null ? seg.explicitYear : meta.getExamYear();
            if (year == null) year = extractYearFallback(seg.paperLabel);
            String session = (seg.explicitSession != null && !seg.explicitSession.isBlank())
                ? seg.explicitSession
                : (meta.getSession() != null ? meta.getSession() : "Regular");

            int pageStart = seg.rawPages.get(0).getPageNumber();
            int pageEnd = seg.rawPages.get(seg.rawPages.size() - 1).getPageNumber();

            // 2. Compute 3-tier fingerprints for duplicate paper detection
            String rawCombined = joinPagesRaw(seg.rawPages);
            String cleanedCombined = joinCleanedPages(filtered.getCleanedPages());
            String normFingerprintSource = normalizeForFingerprint(cleanedCombined);

            String exactHash = sha256(rawCombined.trim());
            String normHash = sha256(normFingerprintSource);
            Set<String> shingles = buildWordShingles(normFingerprintSource, 4);

            String duplicateOf = exactHashes.get(exactHash);
            String dupReason = "Exact duplicate of " + duplicateOf;
            if (duplicateOf == null && !normFingerprintSource.isEmpty()) {
                duplicateOf = normalizedHashes.get(normHash);
                dupReason = "Normalized content duplicate of " + duplicateOf;
            }
            if (duplicateOf == null && shingles.size() >= 6) {
                for (int sIdx = 0; sIdx < seenShingles.size(); sIdx++) {
                    double sim = jaccard(shingles, seenShingles.get(sIdx));
                    if (sim >= props.getNearDuplicatePaperJaccardThreshold()) {
                        duplicateOf = seenShingleLabels.get(sIdx);
                        dupReason = "Near-duplicate (" + Math.round(sim * 100) + "% shingle overlap, e.g. scanned vs digital) of " + duplicateOf;
                        break;
                    }
                }
            }

            if (duplicateOf != null) {
                duplicatesRemoved++;
                summaries.add(new PaperProcessingSummary(
                    seg.paperId, seg.paperLabel, seg.sourceDocument,
                    meta.getSubjectName(), meta.getSubjectCode(),
                    year, session, pageStart, pageEnd,
                    "DUPLICATE_REMOVED", dupReason, 0, duplicateOf
                ));
                warnings.add("Duplicate paper skipped: '" + seg.paperLabel + "' matches '" + duplicateOf + "'.");
                continue;
            }

            // 3. Parse questions first so topic overlap can reinforce sparse/missing headers
            List<ParsedQuestion> parsed = questionParser.parseCleanedPages(
                seg.paperId, seg.paperLabel, seg.sourceDocument,
                year, session, meta.getSubjectName(), meta.getSubjectCode(),
                filtered.getCleanedPages(), normalizer, idx
            );

            // 4. Validate against target SubjectProfile
            String override = paperOverrides != null ? paperOverrides.get(seg.paperId) : null;
            ValidationDecision decision = evaluateSubjectRelevance(
                targetSubject, meta, parsed, syllabusTokens, props, override
            );

            if ("REJECTED_UNRELATED".equals(decision.status)) {
                rejectedCount++;
                summaries.add(new PaperProcessingSummary(
                    seg.paperId, seg.paperLabel, seg.sourceDocument,
                    meta.getSubjectName(), meta.getSubjectCode(),
                    year, session, pageStart, pageEnd,
                    "REJECTED_UNRELATED", decision.reason, parsed.size(), null
                ));
                warnings.add("Rejected unrelated paper '" + seg.paperLabel + "': " + decision.reason);
                continue;
            }

            if ("AMBIGUOUS".equals(decision.status)) {
                ambiguousCount++;
                summaries.add(new PaperProcessingSummary(
                    seg.paperId, seg.paperLabel, seg.sourceDocument,
                    meta.getSubjectName(), meta.getSubjectCode(),
                    year, session, pageStart, pageEnd,
                    "AMBIGUOUS", decision.reason, parsed.size(), null
                ));
                warnings.add("Ambiguous paper '" + seg.paperLabel + "' requires confirmation: " + decision.reason);
                continue;
            }

            // Accepted: record fingerprints so subsequent duplicates are caught
            exactHashes.put(exactHash, seg.paperLabel);
            if (!normFingerprintSource.isEmpty()) normalizedHashes.put(normHash, seg.paperLabel);
            if (shingles.size() >= 6) {
                seenShingles.add(shingles);
                seenShingleLabels.add(seg.paperLabel);
            }

            acceptedCount++;
            acceptedQuestions.addAll(parsed);
            summaries.add(new PaperProcessingSummary(
                seg.paperId, seg.paperLabel, seg.sourceDocument,
                meta.getSubjectName() != null ? meta.getSubjectName() : targetSubject.getSubjectName(),
                meta.getSubjectCode() != null ? meta.getSubjectCode() : targetSubject.getSubjectCode(),
                year, session, pageStart, pageEnd,
                "ACCEPTED", decision.reason, parsed.size(), null
            ));
        }

        return new ProcessedPapersResult(
            acceptedQuestions, summaries,
            acceptedCount, rejectedCount, ambiguousCount,
            duplicatesRemoved, noiseRemoved, warnings
        );
    }

    private List<ExamSegment> splitIntoExamSegments(List<PyqPaperInput> inputs) {
        if (inputs == null) return List.of();
        List<ExamSegment> segments = new ArrayList<>();

        for (int i = 0; i < inputs.size(); i++) {
            PyqPaperInput input = inputs.get(i);
            String baseLabel = (input.getPaperLabel() == null || input.getPaperLabel().isBlank())
                ? "Paper " + (i + 1)
                : input.getPaperLabel().trim();
            String baseId = (input.getPaperId() != null && !input.getPaperId().isBlank())
                ? input.getPaperId().trim()
                : "P" + (i + 1);

            List<ExtractedPage> pages = input.getPages();
            if (pages == null || pages.isEmpty()) {
                if (input.getRawText() == null || input.getRawText().isBlank()) continue;
                pages = splitRawTextByBoundaryIfMultiExam(input.getRawText());
            }

            if (pages.size() <= 1) {
                segments.add(new ExamSegment(
                    baseId, baseLabel, baseLabel, pages, input.getYear(), input.getSession()
                ));
                continue;
            }

            // Detect distinct exam papers inside a multi-page PDF & inherit metadata onto continuation pages
            List<List<ExtractedPage>> grouped = new ArrayList<>();
            List<ExtractedPage> currentGroup = new ArrayList<>();
            ExtractedMetadata activeMeta = null;

            for (ExtractedPage page : pages) {
                String[] lines = (page.getText() == null ? "" : page.getText()).split("\\r?\\n");
                ExtractedMetadata pageMeta = DocumentNoiseFilter.parsePageMetadata(lines);
                boolean hasExplicitNewHeader = hasHeaderBoundary(lines);

                boolean isNewExam = false;
                if (!currentGroup.isEmpty() && hasExplicitNewHeader) {
                    boolean codeChanged = pageMeta.getSubjectCode() != null && activeMeta != null
                        && activeMeta.getSubjectCode() != null
                        && !SubjectMatcher.normalizeCode(pageMeta.getSubjectCode())
                            .equals(SubjectMatcher.normalizeCode(activeMeta.getSubjectCode()));

                    boolean subjectChanged = pageMeta.getSubjectName() != null && activeMeta != null
                        && activeMeta.getSubjectName() != null
                        && !pageMeta.getSubjectName().equalsIgnoreCase(activeMeta.getSubjectName());

                    boolean yearOrSessionChanged = activeMeta != null
                        && ((pageMeta.getExamYear() != null && activeMeta.getExamYear() != null
                                && !pageMeta.getExamYear().equals(activeMeta.getExamYear()))
                            || (pageMeta.getSession() != null && activeMeta.getSession() != null
                                && !pageMeta.getSession().equalsIgnoreCase(activeMeta.getSession())));

                    boolean restartedAtQ1 = startsNearTopWithQ1(lines);
                    if (codeChanged || subjectChanged || yearOrSessionChanged || restartedAtQ1) {
                        isNewExam = true;
                    }
                }

                if (isNewExam) {
                    grouped.add(currentGroup);
                    currentGroup = new ArrayList<>();
                    activeMeta = pageMeta;
                } else {
                    if (activeMeta == null) activeMeta = pageMeta;
                    else DocumentNoiseFilter.mergeMetadata(activeMeta, pageMeta);
                }
                currentGroup.add(page);
            }
            if (!currentGroup.isEmpty()) {
                grouped.add(currentGroup);
            }

            if (grouped.size() == 1) {
                segments.add(new ExamSegment(
                    baseId, baseLabel, baseLabel, grouped.get(0), input.getYear(), input.getSession()
                ));
            } else {
                for (int g = 0; g < grouped.size(); g++) {
                    List<ExtractedPage> gPages = grouped.get(g);
                    int pStart = gPages.get(0).getPageNumber();
                    int pEnd = gPages.get(gPages.size() - 1).getPageNumber();
                    String segLabel = baseLabel + " [pp." + pStart + (pEnd > pStart ? "-" + pEnd : "") + "]";
                    segments.add(new ExamSegment(
                        baseId + "-S" + (g + 1), segLabel, baseLabel, gPages, input.getYear(), input.getSession()
                    ));
                }
            }
        }
        return segments;
    }

    private List<ExtractedPage> splitRawTextByBoundaryIfMultiExam(String rawText) {
        String[] lines = rawText.split("\\r?\\n");
        List<ExtractedPage> pages = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int pageNum = 1;
        int headersSeen = 0;

        for (String line : lines) {
            if (NEW_EXAM_BOUNDARY.matcher(line).find()) {
                if (current.length() > 80 && headersSeen > 0) {
                    pages.add(new ExtractedPage(pageNum++, current.toString(), false, 1.0, 0.9, List.of()));
                    current.setLength(0);
                }
                headersSeen++;
            }
            current.append(line).append('\n');
        }
        if (current.length() > 0) {
            pages.add(new ExtractedPage(pageNum, current.toString(), false, 1.0, 0.9, List.of()));
        }
        return pages;
    }

    private boolean hasHeaderBoundary(String[] lines) {
        int limit = Math.min(lines.length, 15);
        for (int i = 0; i < limit; i++) {
            if (NEW_EXAM_BOUNDARY.matcher(lines[i]).find()) {
                return true;
            }
        }
        return false;
    }

    private boolean startsNearTopWithQ1(String[] lines) {
        int limit = Math.min(lines.length, 24);
        for (int i = 0; i < limit; i++) {
            if (lines[i].trim().matches("^(?:Q\\.?\\s*1|Question\\s+1|1\\.)\\b.*")) {
                return true;
            }
        }
        return false;
    }

    private static class ValidationDecision {
        final String status;
        final String reason;

        ValidationDecision(String status, String reason) {
            this.status = status;
            this.reason = reason;
        }
    }

    private ValidationDecision evaluateSubjectRelevance(
        SubjectProfile target,
        ExtractedMetadata meta,
        List<ParsedQuestion> parsedQuestions,
        Set<String> syllabusTokens,
        PyqAnalyzerProperties props,
        String override
    ) {
        if ("ACCEPT".equalsIgnoreCase(override)) {
            return new ValidationDecision("ACCEPTED", "Manually confirmed by user");
        }
        if ("REJECT".equalsIgnoreCase(override)) {
            return new ValidationDecision("REJECTED_UNRELATED", "Manually excluded by user");
        }

        // Compute syllabus topic overlap across parsed questions
        double topicOverlap = computePaperSyllabusOverlap(parsedQuestions, syllabusTokens);

        boolean hasHeaderMeta = meta.getSubjectCode() != null || meta.getSubjectName() != null;
        if (hasHeaderMeta) {
            MatchScore ms = subjectMatcher.scoreMatch(
                target,
                meta.getSubjectName(),
                meta.getSubjectCode(),
                meta.getSemester(),
                meta.getBranch(),
                meta.getCurriculumScheme()
            );

            if (ms.isExactCodeMatch()) {
                return new ValidationDecision("ACCEPTED", ms.getReason());
            }
            boolean explicitDifferingTitle = meta.getSubjectName() != null && !meta.getSubjectName().isBlank()
                && ms.getTitleScore() < 0.35;
            if (ms.isConflictingCode() && (explicitDifferingTitle || topicOverlap < 0.65)) {
                return new ValidationDecision("REJECTED_UNRELATED", ms.getReason());
            }
            if (ms.isConflictingCode()) {
                return new ValidationDecision("AMBIGUOUS", ms.getReason() + " despite topic overlap (" + Math.round(topicOverlap * 100) + "%)");
            }
            if (ms.getScore() >= props.getSubjectAcceptanceThreshold()) {
                return new ValidationDecision("ACCEPTED", ms.getReason());
            }
            if (topicOverlap >= 0.28) {
                return new ValidationDecision(
                    "AMBIGUOUS",
                    "Header subject '" + (meta.getSubjectName() != null ? meta.getSubjectName() : meta.getSubjectCode())
                        + "' differs from '" + target.getSubjectName() + "', though questions overlap syllabus"
                );
            }
            return new ValidationDecision(
                "REJECTED_UNRELATED",
                "Detected subject '" + (meta.getSubjectName() != null ? meta.getSubjectName() : meta.getSubjectCode())
                    + "' does not match '" + target.getSubjectName() + "'"
            );
        }

        // No explicit subject header metadata (e.g., pasted questions or cropped scan)
        if (syllabusTokens.isEmpty()) {
            return new ValidationDecision("ACCEPTED", "Accepted (no subject header present and no syllabus filter provided)");
        }
        if (topicOverlap >= 0.14) {
            return new ValidationDecision(
                "ACCEPTED",
                "Accepted by syllabus content alignment (" + Math.round(topicOverlap * 100) + "% keyword match)"
            );
        }
        if (topicOverlap >= 0.06) {
            return new ValidationDecision(
                "AMBIGUOUS",
                "No subject header found and low syllabus overlap (" + Math.round(topicOverlap * 100) + "%)"
            );
        }
        return new ValidationDecision(
            "REJECTED_UNRELATED",
            "No subject header and negligible overlap (" + Math.round(topicOverlap * 100) + "%) with '" + target.getSubjectName() + "' syllabus"
        );
    }

    private double computePaperSyllabusOverlap(List<ParsedQuestion> questions, Set<String> syllabusTokens) {
        if (questions.isEmpty() || syllabusTokens.isEmpty()) return 0.0;
        int matchedQuestions = 0;
        for (ParsedQuestion q : questions) {
            String[] tokens = q.getCleanStem().split("\\s+");
            int hits = 0;
            for (String t : tokens) {
                if (syllabusTokens.contains(t)) hits++;
            }
            if (hits >= 2 || (tokens.length > 0 && (double) hits / tokens.length >= 0.20)) {
                matchedQuestions++;
            }
        }
        return (double) matchedQuestions / questions.size();
    }

    private String joinPagesRaw(List<ExtractedPage> pages) {
        StringBuilder sb = new StringBuilder();
        for (ExtractedPage p : pages) {
            if (p.getText() != null) sb.append(p.getText()).append('\n');
        }
        return sb.toString();
    }

    private String joinCleanedPages(List<CleanedPage> pages) {
        StringBuilder sb = new StringBuilder();
        for (CleanedPage p : pages) {
            for (String l : p.getLines()) {
                sb.append(l).append('\n');
            }
        }
        return sb.toString();
    }

    private String normalizeForFingerprint(String text) {
        return text.toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9\\s]", " ")
            .replaceAll("\\s+", " ")
            .trim();
    }

    private Set<String> buildWordShingles(String normalized, int k) {
        if (normalized.isEmpty()) return Set.of();
        String[] words = normalized.split("\\s+");
        if (words.length < k) return Set.of(normalized);
        Set<String> shingles = new HashSet<>(words.length);
        for (int i = 0; i <= words.length - k; i++) {
            StringBuilder sb = new StringBuilder();
            for (int j = 0; j < k; j++) {
                if (j > 0) sb.append(' ');
                sb.append(words[i + j]);
            }
            shingles.add(sb.toString());
        }
        return shingles;
    }

    private double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return 0.0;
        int inter = 0;
        Set<String> small = a.size() <= b.size() ? a : b;
        Set<String> large = small == a ? b : a;
        for (String s : small) {
            if (large.contains(s)) inter++;
        }
        int union = a.size() + b.size() - inter;
        return union == 0 ? 0.0 : (double) inter / union;
    }

    private Integer extractYearFallback(String label) {
        if (label == null) return null;
        Matcher m = Pattern.compile("\\b(19\\d{2}|20\\d{2})\\b").matcher(label);
        return m.find() ? Integer.parseInt(m.group(1)) : null;
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            return Integer.toHexString(input.hashCode());
        }
    }
}
