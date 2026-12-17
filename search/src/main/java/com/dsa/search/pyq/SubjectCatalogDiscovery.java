package com.dsa.search.pyq;

import com.dsa.search.pyq.DocumentNoiseFilter.CleanedPage;
import com.dsa.search.pyq.PyqModels.CatalogSubjectDto;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Automatically scans segmented curriculum documents to build a structured subject catalog,
 * separating catalog table entries from verified detailed syllabus sections.
 */
public class SubjectCatalogDiscovery {

    public static class DiscoveredSubject {
        private String catalogId;
        private String subjectCode;
        private String subjectName;
        private String semesterOrModule;
        private List<String> aliases = new ArrayList<>();
        private int fullStartPage;
        private int fullEndPage;
        private int theoryStartPage;
        private int theoryEndPage;
        private int catalogPage;
        private boolean detailedSyllabusAvailable;
        private int unitCount;
        private int practicalCount;
        private double confidence;
        private List<SegmentedBlock> sectionBlocks = new ArrayList<>();

        public String getCatalogId() { return catalogId; }
        public void setCatalogId(String catalogId) { this.catalogId = catalogId; }
        public String getSubjectCode() { return subjectCode; }
        public void setSubjectCode(String subjectCode) { this.subjectCode = subjectCode; }
        public String getSubjectName() { return subjectName; }
        public void setSubjectName(String subjectName) { this.subjectName = subjectName; }
        public String getSemesterOrModule() { return semesterOrModule; }
        public void setSemesterOrModule(String semesterOrModule) { this.semesterOrModule = semesterOrModule; }
        public List<String> getAliases() { return aliases; }
        public void setAliases(List<String> aliases) { this.aliases = aliases; }
        public int getFullStartPage() { return fullStartPage; }
        public void setFullStartPage(int fullStartPage) { this.fullStartPage = fullStartPage; }
        public int getFullEndPage() { return fullEndPage; }
        public void setFullEndPage(int fullEndPage) { this.fullEndPage = fullEndPage; }
        public int getTheoryStartPage() { return theoryStartPage; }
        public void setTheoryStartPage(int theoryStartPage) { this.theoryStartPage = theoryStartPage; }
        public int getTheoryEndPage() { return theoryEndPage; }
        public void setTheoryEndPage(int theoryEndPage) { this.theoryEndPage = theoryEndPage; }
        public int getCatalogPage() { return catalogPage; }
        public void setCatalogPage(int catalogPage) { this.catalogPage = catalogPage; }
        public boolean isDetailedSyllabusAvailable() { return detailedSyllabusAvailable; }
        public void setDetailedSyllabusAvailable(boolean detailedSyllabusAvailable) {
            this.detailedSyllabusAvailable = detailedSyllabusAvailable;
        }
        public int getUnitCount() { return unitCount; }
        public void setUnitCount(int unitCount) { this.unitCount = unitCount; }
        public int getPracticalCount() { return practicalCount; }
        public void setPracticalCount(int practicalCount) { this.practicalCount = practicalCount; }
        public double getConfidence() { return confidence; }
        public void setConfidence(double confidence) { this.confidence = confidence; }
        public List<SegmentedBlock> getSectionBlocks() { return sectionBlocks; }
        public void setSectionBlocks(List<SegmentedBlock> sectionBlocks) { this.sectionBlocks = sectionBlocks; }

        public CatalogSubjectDto toDto() {
            return new CatalogSubjectDto(
                catalogId,
                subjectCode,
                subjectName,
                semesterOrModule,
                aliases,
                fullStartPage,
                fullEndPage,
                theoryStartPage,
                theoryEndPage,
                catalogPage,
                detailedSyllabusAvailable,
                unitCount,
                practicalCount,
                confidence
            );
        }
    }

    public static class DiscoveryResult {
        private final List<SegmentedBlock> segmentedBlocks;
        private final List<DiscoveredSubject> subjects;
        private final List<String> warnings;

        public DiscoveryResult(
            List<SegmentedBlock> segmentedBlocks,
            List<DiscoveredSubject> subjects,
            List<String> warnings
        ) {
            this.segmentedBlocks = segmentedBlocks;
            this.subjects = subjects;
            this.warnings = warnings;
        }

        public List<SegmentedBlock> getSegmentedBlocks() { return segmentedBlocks; }
        public List<DiscoveredSubject> getSubjects() { return subjects; }
        public List<String> getWarnings() { return warnings; }
    }

    private static final Pattern CATALOG_ROW_CODE = Pattern.compile(
        "^(?:(?:S\\d+|\\d{1,2})\\s+)?([A-Z]{2,6}[-]?\\d{3,4}[A-Z]?)(?:\\s+(.*))?$"
    );
    private static final Pattern CATEGORY_PREFIX = Pattern.compile(
        "^(?:PCC|MDM|BSC|ESC|PEC|ELC|EEMC|CC|HSSM|OE|MD|IKS|MDOE|FP|INT)\\s*[:\\-]\\s*",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern SCHEME_TAIL = Pattern.compile(
        "(?:^|\\s+)(?:\\d+(?:\\([WOwo/]+\\))?|-)\\s+(?:\\d+(?:\\([WOwo/]+\\))?|-)(?:\\s|$).*$"
    );
    private static final Pattern SUBJ_NUMBERS_ONLY = Pattern.compile(
        "^(?:[\\d\\s()./\\-]|\\d+\\([WOwo/]+\\)|Total|Credits|Lab|Th|Tut|CVV|CP|ESE|MSE)+$"
    );
    private static final Pattern CATALOG_TABLE_COLUMN_HEADER = Pattern.compile(
        "^(?:title\\s*:|branch\\s*:|teaching\\s+scheme|examination\\s+scheme|\\(hrs/week\\)|sub\\s+subject|no\\.?\\s+code|subject\\s+name|ha\\b|total\\b|totalcredits).*",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern PRACTICAL_ITEM = Pattern.compile(
        "^(?:\\d{1,2}[.)]|[•\\-*])\\s+.+"
    );

    private final DocumentSegmenter segmenter = new DocumentSegmenter();

    public DiscoveryResult discover(List<CleanedPage> cleanedPages) {
        List<SegmentedBlock> blocks = segmenter.segment(cleanedPages);
        return discoverFromSegmented(blocks);
    }

    public DiscoveryResult discoverFromSegmented(List<SegmentedBlock> blocks) {
        if (blocks == null || blocks.isEmpty()) {
            return new DiscoveryResult(List.of(), List.of(), List.of());
        }

        Map<String, DiscoveredSubject> catalogByKey = new LinkedHashMap<>();
        List<DiscoveredSubject> detailedSections = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        // 1. Parse COURSE_CATALOG table entries per page (handling top-aligned and wrapped title cells)
        List<SegmentedBlock> catalogBlocks = new ArrayList<>();
        for (SegmentedBlock b : blocks) {
            if (b.getBlockType() == DocumentBlockType.COURSE_CATALOG) {
                catalogBlocks.add(b);
            }
        }
        boolean[] usedCat = new boolean[catalogBlocks.size()];
        for (int i = 0; i < catalogBlocks.size(); i++) {
            SegmentedBlock b = catalogBlocks.get(i);
            String line = b.getRawText().trim();
            if (CATALOG_TABLE_COLUMN_HEADER.matcher(line).matches()) continue;

            Matcher rowM = CATALOG_ROW_CODE.matcher(line);
            if (!rowM.matches()) continue;

            String code = rowM.group(1).toUpperCase(Locale.ROOT);
            if (code.matches("(?:FF|CO|PO|WK|WP|EA|AY|SY|NO)\\d*")) continue;
            usedCat[i] = true;

            String rest = rowM.group(2) == null ? "" : stripSchemeTail(rowM.group(2).trim());

            // Check unclaimed line immediately above on the same page (PDF tables often place tall-cell titles 1 line higher)
            if (rest.isEmpty() && i - 1 >= 0 && !usedCat[i - 1]
                && catalogBlocks.get(i - 1).getPageNumber() == b.getPageNumber()) {
                String prevTxt = catalogBlocks.get(i - 1).getRawText().trim();
                if (!CATALOG_TABLE_COLUMN_HEADER.matcher(prevTxt).matches()
                    && !CATALOG_ROW_CODE.matcher(prevTxt).matches()
                    && !SUBJ_NUMBERS_ONLY.matcher(prevTxt).matches()) {
                    String cleanedPrev = stripSchemeTail(prevTxt);
                    if (!cleanedPrev.isEmpty()) {
                        rest = cleanedPrev;
                        usedCat[i - 1] = true;
                    }
                }
            }

            // Append 1-2 continuation lines below before next subject row or category-prefixed next row
            int consumed = 0;
            while (i + 1 + consumed < catalogBlocks.size() && consumed < 2) {
                SegmentedBlock next = catalogBlocks.get(i + 1 + consumed);
                if (next.getPageNumber() != b.getPageNumber()) break;
                String nextTxt = next.getRawText().trim();
                if (CATALOG_ROW_CODE.matcher(nextTxt).matches()
                    || CATALOG_TABLE_COLUMN_HEADER.matcher(nextTxt).matches()
                    || SUBJ_NUMBERS_ONLY.matcher(nextTxt).matches()) {
                    break;
                }
                // Stop if next line has a category prefix (e.g. PCC: / MDM:) and belongs to a subsequent code row
                if (!rest.isEmpty() && CATEGORY_PREFIX.matcher(nextTxt).find()) {
                    break;
                }
                if (!usedCat[i + 1 + consumed]
                    && i + 2 + consumed < catalogBlocks.size()
                    && CATALOG_ROW_CODE.matcher(catalogBlocks.get(i + 2 + consumed).getRawText().trim()).matches()
                    && CATEGORY_PREFIX.matcher(nextTxt).find()) {
                    break;
                }
                String cleanedNext = stripSchemeTail(nextTxt);
                if (!cleanedNext.isEmpty()) {
                    rest = rest.isEmpty() ? cleanedNext : (rest + " " + cleanedNext);
                    usedCat[i + 1 + consumed] = true;
                }
                consumed++;
            }

            String name = CATEGORY_PREFIX.matcher(rest).replaceFirst("").trim();
            name = name.replaceAll("\\s+", " ").replaceAll("[-–:,]+$", "").trim();
            if (name.length() < 3) continue;

            String key = SubjectMatcher.normalizeCode(code);
            DiscoveredSubject entry = catalogByKey.computeIfAbsent(key, k -> new DiscoveredSubject());
            entry.setSubjectCode(code);
            entry.setSubjectName(name);
            if (entry.getSemesterOrModule() == null && b.getSemesterOrModule() != null) {
                entry.setSemesterOrModule(b.getSemesterOrModule());
            }
            entry.setCatalogPage(b.getPageNumber());
            entry.setFullStartPage(b.getPageNumber());
            entry.setFullEndPage(b.getPageNumber());
            entry.setAliases(buildAliases(name, code));
            entry.setConfidence(0.88);
        }

        // 2. Group actual SUBJECT_HEADER slices along with their full content & theory range
        DiscoveredSubject current = null;
        for (SegmentedBlock b : blocks) {
            if (b.getBlockType() == DocumentBlockType.SUBJECT_HEADER) {
                if (current != null) {
                    finalizeDetailedSubject(current);
                    detailedSections.add(current);
                }
                current = new DiscoveredSubject();
                current.setSubjectCode(b.getActiveSubjectCode());
                current.setSubjectName(cleanSubjectTitle(b.getActiveSubjectName()));
                current.setSemesterOrModule(b.getSemesterOrModule());
                current.setFullStartPage(b.getPageNumber());
                current.setFullEndPage(b.getPageNumber());
                current.setDetailedSyllabusAvailable(true);
                current.setConfidence(0.96);
                current.getSectionBlocks().add(b);
                continue;
            }

            if (current != null) {
                if (b.getBlockType() == DocumentBlockType.COURSE_CATALOG
                    || (b.getBlockType() == DocumentBlockType.INSTITUTIONAL_METADATA
                        && b.getRawText().toLowerCase(Locale.ROOT).contains("module"))) {
                    finalizeDetailedSubject(current);
                    detailedSections.add(current);
                    current = null;
                    continue;
                }
                current.getSectionBlocks().add(b);
                current.setFullEndPage(Math.max(current.getFullEndPage(), b.getPageNumber()));
                if (current.getSemesterOrModule() == null && b.getSemesterOrModule() != null) {
                    current.setSemesterOrModule(b.getSemesterOrModule());
                }
            }
        }
        if (current != null) {
            finalizeDetailedSubject(current);
            detailedSections.add(current);
        }

        // 3. Reconcile catalog entries and detailed subject sections
        List<DiscoveredSubject> merged = new ArrayList<>();
        Set<String> matchedCatalogKeys = new LinkedHashSet<>();

        for (DiscoveredSubject det : detailedSections) {
            String codeKey = det.getSubjectCode() != null ? SubjectMatcher.normalizeCode(det.getSubjectCode()) : "";
            DiscoveredSubject cat = !codeKey.isEmpty() ? catalogByKey.get(codeKey) : null;
            if (cat == null) {
                for (Map.Entry<String, DiscoveredSubject> e : catalogByKey.entrySet()) {
                    if (e.getValue().getSubjectName().equalsIgnoreCase(det.getSubjectName())) {
                        cat = e.getValue();
                        codeKey = e.getKey();
                        break;
                    }
                }
            }
            if (cat != null) {
                matchedCatalogKeys.add(codeKey);
                det.setCatalogPage(cat.getCatalogPage());
                if (cat.getSemesterOrModule() != null) {
                    det.setSemesterOrModule(cat.getSemesterOrModule());
                }
                Set<String> mergedAliases = new LinkedHashSet<>(cat.getAliases());
                mergedAliases.addAll(det.getAliases());
                det.setAliases(new ArrayList<>(mergedAliases));
                det.setConfidence(0.99);
            }
            merged.add(det);
        }

        for (Map.Entry<String, DiscoveredSubject> e : catalogByKey.entrySet()) {
            if (!matchedCatalogKeys.contains(e.getKey())) {
                DiscoveredSubject unavailable = e.getValue();
                unavailable.setDetailedSyllabusAvailable(false);
                unavailable.setTheoryStartPage(0);
                unavailable.setTheoryEndPage(0);
                merged.add(unavailable);
            }
        }

        for (int i = 0; i < merged.size(); i++) {
            merged.get(i).setCatalogId("CAT-" + (i + 1));
        }

        if (!catalogByKey.isEmpty() && matchedCatalogKeys.size() < catalogByKey.size()) {
            int missing = catalogByKey.size() - matchedCatalogKeys.size();
            warnings.add(missing + " subject(s) appear in the course catalog without detailed syllabus pages in this PDF.");
        }

        return new DiscoveryResult(blocks, merged, warnings);
    }

    private void finalizeDetailedSubject(DiscoveredSubject s) {
        int theoryMin = Integer.MAX_VALUE;
        int theoryMax = 0;
        Set<String> units = new LinkedHashSet<>();
        int practicals = 0;

        for (SegmentedBlock b : s.getSectionBlocks()) {
            if (b.isTheoryContent()) {
                theoryMin = Math.min(theoryMin, b.getPageNumber());
                theoryMax = Math.max(theoryMax, b.getPageNumber());
            }
            if (b.getBlockType() == DocumentBlockType.UNIT_HEADER && b.getActiveUnit() != null) {
                units.add(b.getActiveUnit());
            }
            if (b.getBlockType() == DocumentBlockType.PRACTICAL_LIST
                && PRACTICAL_ITEM.matcher(b.getRawText().trim()).matches()) {
                practicals++;
            }
        }

        if (theoryMin != Integer.MAX_VALUE) {
            s.setTheoryStartPage(theoryMin);
            s.setTheoryEndPage(theoryMax);
        }
        s.setUnitCount(units.size());
        s.setPracticalCount(practicals);
        s.setDetailedSyllabusAvailable(theoryMin != Integer.MAX_VALUE);
        s.setAliases(buildAliases(s.getSubjectName(), s.getSubjectCode()));
    }

    private List<String> buildAliases(String name, String code) {
        Set<String> out = new LinkedHashSet<>();
        if (code != null && !code.isBlank()) {
            out.add(code.trim().toUpperCase(Locale.ROOT));
        }
        if (name == null || name.isBlank()) return new ArrayList<>(out);
        String cleaned = cleanSubjectTitle(name);
        out.add(cleaned);

        String expanded = SubjectMatcher.expandSubjectAbbrev(cleaned);
        if (!expanded.isBlank() && !expanded.equalsIgnoreCase(cleaned)) {
            out.add(expanded);
        }

        // Acronym from multi-word subject name (e.g. "Data Structures" -> "DS", "Object Oriented Programming" -> "OOP")
        StringBuilder initials = new StringBuilder();
        for (String w : cleaned.split("\\s+")) {
            String lw = w.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
            if (lw.isEmpty() || lw.equals("and") || lw.equals("of") || lw.equals("for")
                || lw.equals("the") || lw.equals("in") || lw.equals("to")) {
                continue;
            }
            initials.append(Character.toUpperCase(lw.charAt(0)));
        }
        if (initials.length() >= 2 && initials.length() <= 6) {
            out.add(initials.toString());
        }
        return new ArrayList<>(out);
    }

    private String cleanSubjectTitle(String title) {
        if (title == null) return "";
        return CATEGORY_PREFIX.matcher(title.trim()).replaceFirst("").replaceAll("\\s+", " ").trim();
    }

    private String stripSchemeTail(String raw) {
        if (raw == null) return "";
        String trimmed = SCHEME_TAIL.matcher(raw).replaceAll("").trim();
        trimmed = trimmed.replaceAll("(?:^|\\s+)(?:\\d{1,3}|-)+$", "").trim();
        return SUBJ_NUMBERS_ONLY.matcher(trimmed).matches() ? "" : trimmed;
    }
}
