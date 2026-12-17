package com.dsa.search.pyq;

import com.dsa.search.pyq.DocumentNoiseFilter.CleanedPage;
import com.dsa.search.pyq.PyqModels.CatalogSubjectDto;
import com.dsa.search.pyq.SubjectCatalogDiscovery.DiscoveredSubject;
import com.dsa.search.pyq.SubjectCatalogDiscovery.DiscoveryResult;
import com.dsa.search.pyq.SubjectMatcher.MatchScore;
import com.dsa.search.pyq.SubjectMatcher.SubjectProfile;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Stage 1 Syllabus Isolation: uses {@link SubjectCatalogDiscovery} and {@link DocumentSegmenter}
 * to build a catalog of every subject in single-subject or consolidated multi-subject curricula,
 * isolates the requested subject's boundaries, and refuses silent fallback when a cataloged
 * subject has no detailed syllabus pages.
 */
public class SubjectLocator {

    public static class SubjectCandidate {
        private final String candidateId;
        private final String subjectCode;
        private final String subjectName;
        private final int startPage;
        private final int endPage;
        private final int theoryStartPage;
        private final int theoryEndPage;
        private final boolean detailedSyllabusAvailable;
        private final String semesterOrModule;
        private final double matchScore;
        private final String matchReason;
        private final List<CleanedPage> slicedPages;
        private final List<SegmentedBlock> segmentedBlocks;

        public SubjectCandidate(
            String candidateId,
            String subjectCode,
            String subjectName,
            int startPage,
            int endPage,
            int theoryStartPage,
            int theoryEndPage,
            boolean detailedSyllabusAvailable,
            String semesterOrModule,
            double matchScore,
            String matchReason,
            List<CleanedPage> slicedPages,
            List<SegmentedBlock> segmentedBlocks
        ) {
            this.candidateId = candidateId;
            this.subjectCode = subjectCode;
            this.subjectName = subjectName;
            this.startPage = startPage;
            this.endPage = endPage;
            this.theoryStartPage = theoryStartPage;
            this.theoryEndPage = theoryEndPage;
            this.detailedSyllabusAvailable = detailedSyllabusAvailable;
            this.semesterOrModule = semesterOrModule;
            this.matchScore = matchScore;
            this.matchReason = matchReason;
            this.slicedPages = slicedPages == null ? List.of() : slicedPages;
            this.segmentedBlocks = segmentedBlocks == null ? List.of() : segmentedBlocks;
        }

        public String getCandidateId() { return candidateId; }
        public String getSubjectCode() { return subjectCode; }
        public String getSubjectName() { return subjectName; }
        public int getStartPage() { return startPage; }
        public int getEndPage() { return endPage; }
        public int getTheoryStartPage() { return theoryStartPage; }
        public int getTheoryEndPage() { return theoryEndPage; }
        public boolean isDetailedSyllabusAvailable() { return detailedSyllabusAvailable; }
        public String getSemesterOrModule() { return semesterOrModule; }
        public double getMatchScore() { return matchScore; }
        public String getMatchReason() { return matchReason; }
        public List<CleanedPage> getSlicedPages() { return slicedPages; }
        public List<SegmentedBlock> getSegmentedBlocks() { return segmentedBlocks; }
    }

    public static class LocateResult {
        private final boolean multiSubjectDocument;
        private final boolean requiresConfirmation;
        private final boolean subjectUnavailable;
        private final SubjectCandidate selectedCandidate;
        private final List<SubjectCandidate> candidates;
        private final List<CatalogSubjectDto> discoveredSubjects;
        private final List<String> warnings;

        public LocateResult(
            boolean multiSubjectDocument,
            boolean requiresConfirmation,
            boolean subjectUnavailable,
            SubjectCandidate selectedCandidate,
            List<SubjectCandidate> candidates,
            List<CatalogSubjectDto> discoveredSubjects,
            List<String> warnings
        ) {
            this.multiSubjectDocument = multiSubjectDocument;
            this.requiresConfirmation = requiresConfirmation;
            this.subjectUnavailable = subjectUnavailable;
            this.selectedCandidate = selectedCandidate;
            this.candidates = candidates;
            this.discoveredSubjects = discoveredSubjects == null ? List.of() : discoveredSubjects;
            this.warnings = warnings;
        }

        public boolean isMultiSubjectDocument() { return multiSubjectDocument; }
        public boolean isRequiresConfirmation() { return requiresConfirmation; }
        public boolean isSubjectUnavailable() { return subjectUnavailable; }
        public SubjectCandidate getSelectedCandidate() { return selectedCandidate; }
        public List<SubjectCandidate> getCandidates() { return candidates; }
        public List<CatalogSubjectDto> getDiscoveredSubjects() { return discoveredSubjects; }
        public List<String> getWarnings() { return warnings; }
    }

    private final SubjectMatcher matcher = new SubjectMatcher();
    private final SubjectCatalogDiscovery catalogDiscovery = new SubjectCatalogDiscovery();

    public LocateResult locateSubject(
        List<CleanedPage> pages,
        SubjectProfile target,
        String selectedCandidateId,
        PyqAnalyzerProperties props
    ) {
        if (pages == null || pages.isEmpty()) {
            return new LocateResult(false, false, false, null, List.of(), List.of(), List.of("Syllabus is empty."));
        }

        DiscoveryResult discovery = catalogDiscovery.discover(pages);
        List<DiscoveredSubject> discovered = discovery.getSubjects();
        List<CatalogSubjectDto> catalogDtos = discovered.stream().map(DiscoveredSubject::toDto).toList();
        List<String> warnings = new ArrayList<>();

        // Single-subject fallback when no explicit multi-subject structure / headers exist
        if (discovered.isEmpty()) {
            int startPage = pages.get(0).getPageNumber();
            int endPage = pages.get(pages.size() - 1).getPageNumber();
            List<SegmentedBlock> blocks = discovery.getSegmentedBlocks();
            int[] theoryRange = computeTheoryRange(blocks, startPage, endPage);

            SubjectCandidate single = new SubjectCandidate(
                "SUBJ-1",
                target.getSubjectCode().isEmpty() ? null : target.getSubjectCode(),
                target.getSubjectName(),
                startPage,
                endPage,
                theoryRange[0],
                theoryRange[1],
                true,
                target.getSemester().isEmpty() ? null : target.getSemester(),
                1.0,
                "Single-subject syllabus assumed",
                pages,
                blocks
            );
            return new LocateResult(false, false, false, single, List.of(single), catalogDtos, warnings);
        }

        if (discovered.size() == 1) {
            DiscoveredSubject ds = discovered.get(0);
            MatchScore ms = matcher.scoreMatch(
                target,
                ds.getSubjectName(),
                ds.getSubjectCode(),
                ds.getSemesterOrModule(),
                null,
                null
            );
            boolean unavailable = !ds.isDetailedSyllabusAvailable();
            if (unavailable) {
                warnings.add("Subject '" + ds.getSubjectName() + "' (" + ds.getSubjectCode()
                    + ") appears only in the course catalog without detailed syllabus content.");
            } else if (ms.isConflictingCode() || ms.getScore() < 0.25) {
                warnings.add("Uploaded syllabus appears to be for '" + ds.getSubjectName()
                    + (ds.getSubjectCode() != null ? " (" + ds.getSubjectCode() + ")" : "")
                    + "', which differs from target subject '" + target.getSubjectName() + "'.");
            }
            List<CleanedPage> slice = slicePagesByRange(pages, ds.getFullStartPage(), ds.getFullEndPage());
            SubjectCandidate only = new SubjectCandidate(
                "SUBJ-1",
                ds.getSubjectCode(),
                ds.getSubjectName(),
                ds.getFullStartPage(),
                ds.getFullEndPage(),
                ds.getTheoryStartPage(),
                ds.getTheoryEndPage(),
                ds.isDetailedSyllabusAvailable(),
                ds.getSemesterOrModule(),
                ms.getScore(),
                ms.getReason(),
                unavailable ? List.of() : slice,
                unavailable ? List.of() : ds.getSectionBlocks()
            );
            return new LocateResult(false, false, unavailable, only, List.of(only), catalogDtos, warnings);
        }

        // Multi-subject curriculum: score every discovered entry (detailed & catalog-only)
        List<SubjectCandidate> candidates = new ArrayList<>(discovered.size());
        for (int i = 0; i < discovered.size(); i++) {
            DiscoveredSubject ds = discovered.get(i);
            MatchScore score = matcher.scoreMatch(
                target,
                ds.getSubjectName(),
                ds.getSubjectCode(),
                ds.getSemesterOrModule(),
                null,
                null
            );
            List<CleanedPage> slice = ds.isDetailedSyllabusAvailable()
                ? slicePagesByRange(pages, ds.getFullStartPage(), ds.getFullEndPage())
                : List.of();
            candidates.add(new SubjectCandidate(
                ds.getCatalogId() != null ? ds.getCatalogId() : ("SUBJ-" + (i + 1)),
                ds.getSubjectCode(),
                ds.getSubjectName(),
                ds.getFullStartPage(),
                ds.getFullEndPage(),
                ds.getTheoryStartPage(),
                ds.getTheoryEndPage(),
                ds.isDetailedSyllabusAvailable(),
                ds.getSemesterOrModule(),
                score.getScore(),
                score.getReason(),
                slice,
                ds.isDetailedSyllabusAvailable() ? ds.getSectionBlocks() : List.of()
            ));
        }

        candidates.sort(
            Comparator.comparingDouble(SubjectCandidate::getMatchScore).reversed()
                .thenComparing(SubjectCandidate::isDetailedSyllabusAvailable, Comparator.reverseOrder())
        );

        if (selectedCandidateId != null && !selectedCandidateId.isBlank()) {
            for (SubjectCandidate c : candidates) {
                if (c.getCandidateId().equalsIgnoreCase(selectedCandidateId.trim())
                    || (c.getSubjectCode() != null && c.getSubjectCode().equalsIgnoreCase(selectedCandidateId.trim()))) {
                    boolean unavail = !c.isDetailedSyllabusAvailable();
                    if (unavail) {
                        warnings.add(buildUnavailableMessage(c));
                    }
                    return new LocateResult(true, false, unavail, c, candidates, catalogDtos, warnings);
                }
            }
        }

        SubjectCandidate best = candidates.get(0);
        if (!best.isDetailedSyllabusAvailable() && best.getMatchScore() >= props.getSubjectAcceptanceThreshold()) {
            warnings.add(buildUnavailableMessage(best));
            return new LocateResult(true, false, true, best, candidates, catalogDtos, warnings);
        }

        boolean requiresConfirmation = false;
        if (best.getMatchScore() < props.getSubjectAcceptanceThreshold()) {
            requiresConfirmation = true;
            warnings.add("Could not confidently match '" + target.getSubjectName()
                + "' inside the multi-subject syllabus. Please confirm which subject section to analyze.");
        } else if (candidates.size() >= 2) {
            SubjectCandidate second = candidates.get(1);
            boolean hasExactCode = best.getMatchReason().startsWith("Exact subject code");

            boolean closeTie = !hasExactCode
                && second.isDetailedSyllabusAvailable()
                && ((best.getMatchScore() - second.getMatchScore()) <= props.getSubjectAmbiguityMargin()
                    || (target.getSubjectCode().isEmpty() && second.getMatchScore() >= 0.68))
                && second.getMatchScore() >= props.getSubjectAcceptanceThreshold();
            if (closeTie) {
                requiresConfirmation = true;
                warnings.add("Multiple plausible subject sections matched '" + target.getSubjectName()
                    + "' (" + best.getSubjectName() + " vs " + second.getSubjectName() + "). Please confirm.");
            }
        }

        return new LocateResult(true, requiresConfirmation, false, best, candidates, catalogDtos, warnings);
    }

    private String buildUnavailableMessage(SubjectCandidate c) {
        StringBuilder sb = new StringBuilder();
        sb.append("Subject '").append(c.getSubjectName()).append("'");
        if (c.getSubjectCode() != null && !c.getSubjectCode().isBlank()) {
            sb.append(" (").append(c.getSubjectCode()).append(")");
        }
        if (c.getSemesterOrModule() != null && !c.getSemesterOrModule().isBlank()) {
            sb.append(" in Module/Semester ").append(c.getSemesterOrModule());
        }
        sb.append(" was discovered in the course catalog (page ").append(c.getStartPage()).append("), ")
            .append("but its detailed syllabus content is unavailable in this document. ")
            .append("Analysis did not fall back to any other subject.");
        return sb.toString();
    }

    private boolean isNormalizedExactMatch(String requested, String candidate) {
        if (requested == null || candidate == null) return false;
        String expReq = SubjectMatcher.expandSubjectAbbrev(requested)
            .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s]", " ").replaceAll("\\s+", " ").trim();
        String expCand = SubjectMatcher.expandSubjectAbbrev(candidate)
            .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s]", " ").replaceAll("\\s+", " ").trim();
        return !expReq.isEmpty() && expReq.equals(expCand);
    }

    private int[] computeTheoryRange(List<SegmentedBlock> blocks, int defaultStart, int defaultEnd) {
        int min = Integer.MAX_VALUE;
        int max = 0;
        for (SegmentedBlock b : blocks) {
            if (b.isTheoryContent()) {
                min = Math.min(min, b.getPageNumber());
                max = Math.max(max, b.getPageNumber());
            }
        }
        if (min == Integer.MAX_VALUE) {
            return new int[]{defaultStart, defaultEnd};
        }
        return new int[]{min, max};
    }

    private List<CleanedPage> slicePagesByRange(List<CleanedPage> pages, int startPage, int endPage) {
        List<CleanedPage> slice = new ArrayList<>();
        for (CleanedPage p : pages) {
            if (p.getPageNumber() >= startPage && p.getPageNumber() <= endPage) {
                slice.add(p);
            }
        }
        return slice;
    }
}
