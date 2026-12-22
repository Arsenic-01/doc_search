package com.dsa.search.pyq;

import com.dsa.search.core.ds.MyHashTable;
import com.dsa.search.service.ExtractedPage;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Document-level header, footer, watermark, and repeated boilerplate noise remover.
 * Extracts exam/curriculum metadata BEFORE removing administrative noise, and uses
 * MyHashTable frequency + page-position hashing across multi-page documents.
 */
public class DocumentNoiseFilter {

    public static class ExtractedMetadata {
        private String subjectName;
        private String subjectCode;
        private Integer examYear;
        private String session;
        private String semester;
        private String branch;
        private String curriculumScheme;
        private String duration;
        private Integer maxMarks;

        public String getSubjectName() { return subjectName; }
        public void setSubjectName(String subjectName) { this.subjectName = subjectName; }
        public String getSubjectCode() { return subjectCode; }
        public void setSubjectCode(String subjectCode) { this.subjectCode = subjectCode; }
        public Integer getExamYear() { return examYear; }
        public void setExamYear(Integer examYear) { this.examYear = examYear; }
        public String getSession() { return session; }
        public void setSession(String session) { this.session = session; }
        public String getSemester() { return semester; }
        public void setSemester(String semester) { this.semester = semester; }
        public String getBranch() { return branch; }
        public void setBranch(String branch) { this.branch = branch; }
        public String getCurriculumScheme() { return curriculumScheme; }
        public void setCurriculumScheme(String curriculumScheme) { this.curriculumScheme = curriculumScheme; }
        public String getDuration() { return duration; }
        public void setDuration(String duration) { this.duration = duration; }
        public Integer getMaxMarks() { return maxMarks; }
        public void setMaxMarks(Integer maxMarks) { this.maxMarks = maxMarks; }
    }

    public static class CleanedPage {
        private final int pageNumber;
        private final String printedPageNumber;
        private final double pageWidth;
        private final double pageHeight;
        private final List<String> lines;
        private final List<ExtractedPage.PageBlock> blocks;
        private final ExtractedMetadata pageMetadata;

        public CleanedPage(int pageNumber, List<String> lines, ExtractedMetadata pageMetadata) {
            this(pageNumber, null, 0.0, 0.0, lines, List.of(), pageMetadata);
        }

        public CleanedPage(
            int pageNumber,
            String printedPageNumber,
            double pageWidth,
            double pageHeight,
            List<String> lines,
            List<ExtractedPage.PageBlock> blocks,
            ExtractedMetadata pageMetadata
        ) {
            this.pageNumber = pageNumber;
            this.printedPageNumber = printedPageNumber;
            this.pageWidth = pageWidth;
            this.pageHeight = pageHeight;
            this.lines = lines;
            this.blocks = blocks == null ? List.of() : blocks;
            this.pageMetadata = pageMetadata;
        }

        public int getPageNumber() { return pageNumber; }
        public String getPrintedPageNumber() { return printedPageNumber; }
        public double getPageWidth() { return pageWidth; }
        public double getPageHeight() { return pageHeight; }
        public List<String> getLines() { return lines; }
        public List<ExtractedPage.PageBlock> getBlocks() { return blocks; }
        public ExtractedMetadata getPageMetadata() { return pageMetadata; }
    }

    public static class FilterResult {
        private final List<CleanedPage> cleanedPages;
        private final ExtractedMetadata documentMetadata;
        private final int removedNoiseLines;

        public FilterResult(
            List<CleanedPage> cleanedPages,
            ExtractedMetadata documentMetadata,
            int removedNoiseLines
        ) {
            this.cleanedPages = cleanedPages;
            this.documentMetadata = documentMetadata;
            this.removedNoiseLines = removedNoiseLines;
        }

        public List<CleanedPage> getCleanedPages() { return cleanedPages; }
        public ExtractedMetadata getDocumentMetadata() { return documentMetadata; }
        public int getRemovedNoiseLines() { return removedNoiseLines; }
    }

    private static class LineOccurrenceStats {
        final Set<Integer> pages = new HashSet<>();
        int edgeHits = 0; // Top 4 or bottom 4 lines of page
    }

    private static final Pattern SUBJECT_CODE_PATTERN = Pattern.compile(
        "\\b(?:Subject\\s*Code|Course\\s*Code|Code)\\s*[:\\-]?\\s*([A-Z]{2,6}[-\\s]?\\d{3,4}[A-Z]?)|\\b([A-Z]{2,5}[-]?\\d{3,4}[A-Z]?)\\b"
    );
    private static final Pattern SUBJECT_NAME_LABEL = Pattern.compile(
        "(?:Subject|Course(?:\\s+Title|\\s+Name)?)\\s*[:\\-]\\s*([A-Za-z0-9 &()\\-/]{3,80})",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern EXAM_YEAR_PATTERN = Pattern.compile("\\b(19\\d{2}|20\\d{2})(?:\\s*[-–/]\\s*\\d{2,4})?\\b");
    private static final Pattern SESSION_PATTERN = Pattern.compile(
        "\\b(ESE|End[-\\s]?Sem(?:ester)?|Mid[-\\s]?Sem(?:ester)?|In[-\\s]?Sem(?:ester)?|Winter|Summer|May[-/]?June|Nov[-/]?Dec|Oct[-/]?Nov|Apr[-/]?May|Regular|Supplementary|ATKT)\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern SEMESTER_PATTERN = Pattern.compile(
        "\\b(?:Sem(?:ester)?\\s*[-:.]?\\s*([IVX]{1,4}|\\d{1,2}))\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern BRANCH_PATTERN = Pattern.compile(
        "(?:Branch|Programme|Program|Department\\s+of)\\s*[:\\-]\\s*([A-Za-z &()\\-/]{2,50})",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern SCHEME_PATTERN = Pattern.compile(
        "(?:Scheme|Pattern|Regulation|Curriculum)\\s*[:\\-]\\s*([A-Za-z0-9 .\\-/]{2,40})|\\b(NEP[-\\s]?2020|CBCS|R-?19|R-?20|2019\\s+Pattern|2024\\s+Pattern)\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern DURATION_PATTERN = Pattern.compile(
        "Time(?:\\s+Allowed)?\\s*[:\\-]\\s*([\\d.]+\\s*(?:hrs?|hours?|mins?|minutes?))",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern MAX_MARKS_PATTERN = Pattern.compile(
        "(?:Max\\.?\\s*Marks?|Total\\s*Marks?|Full\\s*Marks?)\\s*[:\\-]\\s*(\\d{2,3})",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern QUESTION_GUARD_PATTERN = Pattern.compile(
        "^(?:Q\\.?\\s*\\d|Question\\s+\\d|\\d{1,2}\\s*[.)]|\\d{1,2}\\s*\\([a-zA-Z]\\)|[A-H][.)]\\s+)",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern UNIVERSAL_NOISE_PATTERN = Pattern.compile(
        "(?:in[is]{1,2}titute\\s*of\\s*(?:technology|engineering|management)|college\\s*of\\s*(?:engineering|technology|science)|"
            + "\\buniversity\\b|savitr?ibai\\s*phule|charitable\\s*trust|affiliated\\s*to|autonomous\\s*in[is]{1,2}titute|"
            + "accredit(?:ed|ation)|\\bnaac\\b|\\bnba\\b|\\baicte\\b|\\bugc\\b|"
            + "instructions?\\s*(?:to|ao|for)\\s*candidate|all\\s*questions\\s*are\\s*compulsory|"
            + "^solve\\s*the\\s*following\\s*(?:two|three|any)?\\s*compulsory\\s*questions?\\.?$|"
            + "^(?:any\\s+\\w+\\s+)?questions?\\s+out\\s+of\\s+(?:two|three|four|five|\\d+)\\s+questions?\\.?$|"
            + "neat\\s*diagrams\\s*must\\s*be\\s*drawn|figures\\s*to\\s*the\\s*right\\s*indicate\\s*full\\s*marks|"
            + "assume\\s+suitable\\s+data|use\\s+of\\s+(?:non-?programmable|scientific)\\s+calculator|"
            + "^(?:p\\.?\\s*t\\.?\\s*o\\.?|please\\s+turn\\s+over|continued\\s*(?:on\\s+next\\s+page|\\.{2,})|"
            + "end\\s+of\\s+(?:question\\s+)?paper|confidential|watermark|draft\\s+copy)$|"
            + "copyright\\s*©|©\\s*20\\d{2}|all\\s+rights\\s+reserved|"
            + "seat\\s*no\\.?|roll\\s*no\\.?|reg\\.?\\s*no\\.?|\\busn\\b\\s*:|"
            + "signature\\s+of\\s+(?:hod|faculty|examiner|invigilator|dean)|"
            + "page\\s*\\d+\\s*(?:of|/)\\s*\\d+|\\bco\\s+bt\\*?\\b|\\bco\\s+po\\b|n\\.?\\s*no\\.?\\s*leve\\w*\\s*max|level\\s+max\\b|"
            + "rev\\.?\\s*no\\.?|ff\\s*no\\.?|issue\\s*(?:no\\.?\\s*)?\\d+)",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern TABLE_HEADER_ONLY_PATTERN = Pattern.compile(
        "^(?:q\\.?\\s*no\\.?|sr\\.?\\s*no\\.?|unit|module|marks|max\\.?\\s*marks|co|po|bt|rbt|level|bloom'?s?)\\s*"
            + "(?:[|/,\\s]+(?:q\\.?\\s*no\\.?|question(?:s)?|marks|max\\.?\\s*marks|co|po|bt|rbt|level|hours?))+$",
        Pattern.CASE_INSENSITIVE
    );

    public FilterResult filterPages(List<ExtractedPage> pages, boolean extractMetadata) {
        if (pages == null || pages.isEmpty()) {
            return new FilterResult(List.of(), new ExtractedMetadata(), 0);
        }

        // 1. Extract page-level & document-level metadata before filtering
        ExtractedMetadata docMeta = new ExtractedMetadata();
        List<ExtractedMetadata> perPageMeta = new ArrayList<>(pages.size());
        MyHashTable<String, LineOccurrenceStats> lineFreq = new MyHashTable<>(128);

        for (ExtractedPage page : pages) {
            List<String> pageLines = extractRawLines(page);
            String[] rawLines = pageLines.toArray(new String[0]);
            ExtractedMetadata pageMeta = extractMetadata ? parsePageMetadata(rawLines) : new ExtractedMetadata();
            perPageMeta.add(pageMeta);
            if (extractMetadata) {
                mergeMetadata(docMeta, pageMeta);
            }

            List<ExtractedPage.PageBlock> blocks = page.getBlocks();
            boolean useBlocks = blocks != null && blocks.size() == rawLines.length && page.getPageHeight() > 0;
            for (int idx = 0; idx < rawLines.length; idx++) {
                String trimmed = rawLines[idx].trim();
                if (trimmed.isEmpty()) continue;
                String norm = normalizeLineForFrequency(trimmed);
                if (norm.length() < 4) continue;

                LineOccurrenceStats stats = lineFreq.get(norm);
                if (stats == null) {
                    stats = new LineOccurrenceStats();
                    lineFreq.put(norm, stats);
                }
                stats.pages.add(page.getPageNumber());
                boolean isEdge = idx < 4 || idx >= rawLines.length - 4;
                if (useBlocks) {
                    double y = blocks.get(idx).getY();
                    if (y <= page.getPageHeight() * 0.12 || y >= page.getPageHeight() * 0.87) {
                        isEdge = true;
                    }
                }
                if (isEdge) stats.edgeHits++;
            }
        }

        // 2. Remove repeated header/footer lines & universal administrative boilerplate
        int totalPages = pages.size();
        int removedCount = 0;
        List<CleanedPage> cleanedPages = new ArrayList<>(pages.size());

        for (int pIdx = 0; pIdx < pages.size(); pIdx++) {
            ExtractedPage page = pages.get(pIdx);
            List<String> pageLines = extractRawLines(page);
            List<ExtractedPage.PageBlock> srcBlocks = page.getBlocks();
            boolean useBlocks = srcBlocks != null && srcBlocks.size() == pageLines.size();

            List<String> kept = new ArrayList<>();
            List<ExtractedPage.PageBlock> keptBlocks = new ArrayList<>();

            for (int idx = 0; idx < pageLines.size(); idx++) {
                String trimmed = pageLines.get(idx).trim();
                if (trimmed.isEmpty()) continue;

                ExtractedPage.PageBlock block = useBlocks ? srcBlocks.get(idx) : null;
                boolean isEdge = idx < 4 || idx >= pageLines.size() - 4;
                if (block != null && page.getPageHeight() > 0) {
                    if (block.getY() <= page.getPageHeight() * 0.12 || block.getY() >= page.getPageHeight() * 0.87) {
                        isEdge = true;
                    }
                }

                String norm = normalizeLineForFrequency(trimmed);
                LineOccurrenceStats stats = norm.isEmpty() ? null : lineFreq.get(norm);

                boolean isRepeatedEdgeNoise = totalPages >= 2
                    && stats != null
                    && stats.pages.size() >= Math.max(2, totalPages / 2)
                    && stats.edgeHits >= 2
                    && isEdge
                    && !QUESTION_GUARD_PATTERN.matcher(trimmed).find();

                boolean isStandalonePageNum = isEdge
                    && (trimmed.matches("^(?:\\d{1,4}|[IVXLCDM]{1,6})$")
                        || (page.getPrintedPageNumber() != null && trimmed.equalsIgnoreCase(page.getPrintedPageNumber())));

                boolean isUniversalNoise = UNIVERSAL_NOISE_PATTERN.matcher(trimmed).find()
                    || TABLE_HEADER_ONLY_PATTERN.matcher(trimmed).matches()
                    || trimmed.matches("^Page\\s+\\d+(?:\\s+of\\s+\\d+)?$")
                    || trimmed.matches("^[-=_*]{3,}$");

                if (isRepeatedEdgeNoise || isStandalonePageNum || isUniversalNoise) {
                    removedCount++;
                    continue;
                }
                kept.add(trimmed);
                if (block != null) {
                    keptBlocks.add(block);
                }
            }

            cleanedPages.add(new CleanedPage(
                page.getPageNumber(),
                page.getPrintedPageNumber(),
                page.getPageWidth(),
                page.getPageHeight(),
                kept,
                keptBlocks,
                perPageMeta.get(pIdx)
            ));
        }

        return new FilterResult(cleanedPages, docMeta, removedCount);
    }

    public static ExtractedMetadata parsePageMetadata(String[] lines) {
        ExtractedMetadata meta = new ExtractedMetadata();
        int scanLimit = Math.min(lines.length, 22);
        StringBuilder headBlock = new StringBuilder();
        for (int i = 0; i < scanLimit; i++) {
            if (lines[i] != null && !lines[i].isBlank()) {
                headBlock.append(lines[i].trim()).append('\n');
            }
        }
        String head = headBlock.toString();

        Matcher codeM = SUBJECT_CODE_PATTERN.matcher(head);
        while (codeM.find()) {
            String candidate = codeM.group(1) != null ? codeM.group(1) : codeM.group(2);
            if (candidate != null) {
                String cleaned = candidate.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
                // Ignore false positives like FF868, CO1, BL2, PO3, BT4
                if (!cleaned.matches("(?:FF|CO|PO|BL|BT|Q|NO)\\d*") && cleaned.length() >= 4) {
                    meta.setSubjectCode(cleaned);
                    break;
                }
            }
        }

        Matcher subjM = SUBJECT_NAME_LABEL.matcher(head);
        if (subjM.find()) {
            String subj = subjM.group(1)
                .replaceAll("\\b(?:Subject\\s*Code|Course\\s*Code|Day|Time|Date|Branch|Sem).*$", "")
                .replaceAll("\\s+", " ")
                .trim();
            if (subj.length() >= 3) {
                meta.setSubjectName(subj);
            }
        } else {
            // Also match "ML2303: Object Oriented Programming" or "ML2301 Data Structures" header lines
            for (int i = 0; i < scanLimit; i++) {
                if (lines[i] == null) continue;
                Matcher cm = Pattern.compile(
                    "^(?:[A-Z]{2,6}[-]?\\d{3,4}[A-Z]?)\\s*[:\\-–]?\\s+([A-Za-z][A-Za-z0-9 &()\\-/]{3,80})$"
                ).matcher(lines[i].trim());
                if (cm.matches()) {
                    String subj = cm.group(1)
                        .replaceAll("\\b(?:Examination|Branch|Sem|Time|Year|FF\\s*No).*$", "")
                        .trim();
                    if (subj.length() >= 3) {
                        meta.setSubjectName(subj);
                        break;
                    }
                }
            }
        }

        Matcher yearM = EXAM_YEAR_PATTERN.matcher(head);
        while (yearM.find()) {
            int yr = Integer.parseInt(yearM.group(1));
            if (yr >= 2000 && yr <= 2035) {
                meta.setExamYear(yr);
                break;
            }
        }

        Matcher sessM = SESSION_PATTERN.matcher(head);
        if (sessM.find()) {
            meta.setSession(sessM.group(1).trim());
        }

        Matcher semM = SEMESTER_PATTERN.matcher(head);
        if (semM.find()) {
            meta.setSemester(semM.group(1).toUpperCase(Locale.ROOT));
        }

        Matcher branchM = BRANCH_PATTERN.matcher(head);
        if (branchM.find()) {
            String b = branchM.group(1).replaceAll("\\b(?:Subject|Course|Year|Sem).*$", "").trim();
            if (!b.isEmpty()) meta.setBranch(b);
        }

        Matcher schemeM = SCHEME_PATTERN.matcher(head);
        if (schemeM.find()) {
            String s = schemeM.group(1) != null ? schemeM.group(1) : schemeM.group(2);
            if (s != null && !s.isBlank()) meta.setCurriculumScheme(s.trim());
        }

        Matcher durM = DURATION_PATTERN.matcher(head);
        if (durM.find()) meta.setDuration(durM.group(1).trim());

        Matcher maxM = MAX_MARKS_PATTERN.matcher(head);
        if (maxM.find()) {
            try {
                meta.setMaxMarks(Integer.parseInt(maxM.group(1)));
            } catch (NumberFormatException ignored) {}
        }

        return meta;
    }

    public static void mergeMetadata(ExtractedMetadata target, ExtractedMetadata src) {
        if (src == null) return;
        if (target.getSubjectName() == null && src.getSubjectName() != null) target.setSubjectName(src.getSubjectName());
        if (target.getSubjectCode() == null && src.getSubjectCode() != null) target.setSubjectCode(src.getSubjectCode());
        if (target.getExamYear() == null && src.getExamYear() != null) target.setExamYear(src.getExamYear());
        if (target.getSession() == null && src.getSession() != null) target.setSession(src.getSession());
        if (target.getSemester() == null && src.getSemester() != null) target.setSemester(src.getSemester());
        if (target.getBranch() == null && src.getBranch() != null) target.setBranch(src.getBranch());
        if (target.getCurriculumScheme() == null && src.getCurriculumScheme() != null) {
            target.setCurriculumScheme(src.getCurriculumScheme());
        }
        if (target.getDuration() == null && src.getDuration() != null) target.setDuration(src.getDuration());
        if (target.getMaxMarks() == null && src.getMaxMarks() != null) target.setMaxMarks(src.getMaxMarks());
    }

    private List<String> extractRawLines(ExtractedPage page) {
        if (page.getBlocks() != null && !page.getBlocks().isEmpty()) {
            List<String> out = new ArrayList<>(page.getBlocks().size());
            for (ExtractedPage.PageBlock b : page.getBlocks()) {
                if (b.getText() != null && !b.getText().isBlank()) {
                    out.add(b.getText().trim());
                }
            }
            if (!out.isEmpty()) return out;
        }
        String text = page.getText() == null ? "" : page.getText();
        List<String> out = new ArrayList<>();
        for (String line : text.split("\\r?\\n")) {
            if (!line.isBlank()) out.add(line.trim());
        }
        return out;
    }

    private String normalizeLineForFrequency(String line) {
        String s = line.toLowerCase(Locale.ROOT)
            .replaceAll("\\b\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}\\b", "<DATE>")
            .replaceAll("\\bpage\\s*\\d+(?:\\s*(?:of|/)\\s*\\d+)?\\b", "page <N>")
            .replaceAll("\\d+", "<N>")
            .replaceAll("[^a-z<>\\s]", " ")
            .replaceAll("\\s+", " ")
            .trim();
        return s;
    }
}
