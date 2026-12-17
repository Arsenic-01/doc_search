package com.dsa.search.pyq;

import com.dsa.search.pyq.DocumentNoiseFilter.CleanedPage;
import com.dsa.search.service.ExtractedPage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic finite-state machine (FSM) segmenter for academic curriculum and syllabus documents.
 * Uses structural headings, subject codes, typography (font size & weight), bounding coordinates,
 * table row structure, and cross-page context to classify every block into {@link DocumentBlockType}.
 */
public class DocumentSegmenter {

    private static final Pattern CODE_AND_TITLE_PATTERN = Pattern.compile(
        "^(?:Course|Subject)?\\s*(?:Code)?\\s*[:\\-]?\\s*([A-Z]{2,6}[-]?\\d{3,4}[A-Z]?)\\s*[:\\-–|]+\\s*([A-Za-z][A-Za-z0-9 &().,\\-/]{2,90})$"
    );
    private static final Pattern CODE_ONLY_HEADER_PATTERN = Pattern.compile(
        "^(?:Course\\s*Code|Subject\\s*Code)\\s*[:\\-]\\s*([A-Z]{2,6}[-]?\\d{3,4}[A-Z]?)\\s*$",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern SUBJECT_LABEL_PATTERN = Pattern.compile(
        "^(?:Course\\s+Title|Course\\s+Name|Subject\\s+Name|Subject)\\s*[:\\-]\\s*([A-Za-z][A-Za-z0-9 &().,\\-/]{2,90})$",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern COURSE_CATALOG_HEADER_PATTERN = Pattern.compile(
        "(?:title\\s*:\\s*course\\s+structure|\\bcourse\\s+structure\\b|\\bcurriculum\\s+structure\\b|\\bscheme\\s+of\\s+teaching\\b|\\bsub\\s*no\\.?\\s+subject\\s*code|\\bsr\\.?\\s*no\\.?\\s+course\\s*code)",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern SEMESTER_MODULE_PATTERN = Pattern.compile(
        "(?:semester\\s*module|semester|sem)\\s*[:\\-]?\\s*([IVX]{1,4}|\\d{1,2})|\\bmodule\\s*[-–:]?\\s*([IVX]{1,4}|\\d{1,2})\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern INSTITUTIONAL_SECTION_PATTERN = Pattern.compile(
        "^(?:vision\\s+of\\s+the|mission\\s+of\\s+the|board\\s+of\\s+studies|program\\s+educational\\s+objectives|"
            + "list\\s+of\\s+program(?:me)?\\s+outcomes|programme\\s+specific\\s+outcomes|"
            + "complex\\s+engineering\\s+(?:problems|activities)|knowledge\\s+and\\s+attitude\\s+profiles|"
            + "sustainable\\s+development\\s+goals|abbreviations\\s+used|course\\s+name\\s+nomenclature|"
            + "nomenclature\\s+for\\s+teaching|table\\s+of\\s+contents|contents|index|sy\\s+structures|"
            + "second\\s+year\\s+module.*course\\s+content|module\\s+[ivx\\d]+\\s+course\\s+content)\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern ADMIN_TEMPLATE_LINE_PATTERN = Pattern.compile(
        "^(?:syllabus\\s+template|structure\\s*&\\s*syllabus|prepared\\s+by\\s*:|approved\\s+by\\s*:|with\\s+effect\\s+from|"
            + "chairman\\s*[-–]|syllabus\\s+cse|ff\\s*no\\.?\\s*[:\\-]?.*)\\s*$",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern TEACHING_SCHEME_PATTERN = Pattern.compile(
        "^(?:teaching\\s+scheme(?:\\s+examination\\s+scheme)?|credits?\\s*[:\\-]|lectures?\\s*[:\\-]|"
            + "practical\\s*[:\\-]|tutorial\\s*[:\\-])\\b",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern EXAMINATION_SCHEME_PATTERN = Pattern.compile(
        "^(?:examination\\s+scheme|evaluation\\s+scheme|assessment\\s+(?:scheme|plan|guidelines)|"
            + "(?:cp|cvv|lab|ese|mse|ca|pr/cvv)\\s*[:\\-]\\s*\\d+)",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern PREREQUISITES_PATTERN = Pattern.compile(
        "^(?:pre[-\\s]?requisites?)\\s*[:\\-]?.*$",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern OBJECTIVES_PATTERN = Pattern.compile(
        "^(?:course\\s+objectives?|objectives?)\\s*[:\\-]?.*$",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern OUTCOMES_PATTERN = Pattern.compile(
        "^(?:course\\s+outcomes?|outcomes?|after\\s+completion\\s+of\\s+the\\s+(?:course|subject).*)\\s*[:\\-]?.*$",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern SECTION_THEORY_PATTERN = Pattern.compile(
        "^(?:section\\s*[-:]?\\s*\\d*|vertical\\s*\\d+|topics\\s*/\\s*contents|course\\s+contents?|syllabus\\s+contents?)\\s*[:\\-]?\\s*(.*)$",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern INLINE_SECTION_UNIT_PATTERN = Pattern.compile(
        "^(?:section\\s*[-:]?\\s*\\d+)\\s*[:\\-]?\\s*((?:unit|module|chapter|topic)\\s*[-–:#.]?\\s*[ivxlcdm\\d]+.*)$",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern UNIT_HEADER_PATTERN = Pattern.compile(
        "^(?:unit|module|chapter)\\s*[-–:#.]?\\s*([ivxlcdm\\d]+)\\s*[:\\-–.]?\\s*(.*)$",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern TOPIC_HEADER_PATTERN = Pattern.compile(
        "^(?:topic)\\s*[-–:#.]?\\s*(\\d+)\\s*[:\\-–.]\\s*(.+)$",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern TEXTBOOK_PATTERN = Pattern.compile(
        "^(?:text\\s*books?|reference\\s*books?|recommended\\s+books?|bibliography|online\\s+resources?)\\s*(?:\\([^)]*\\))?\\s*[:\\-]?.*$",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern PRACTICAL_PATTERN = Pattern.compile(
        "^(?:list\\s+of\\s+(?:experiments?|practicals?|tutorials?|assignments?)|practical'?s\\s+list|"
            + "practical\\s+(?:syllabus|contents?|list)|laboratory\\s+(?:work|experiments?|syllabus)|"
            + "lab\\s+(?:assignments?|experiments?)|term\\s+work)\\b.*$",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern PROJECT_PATTERN = Pattern.compile(
        "^(?:list\\s+(?:of\\s+)?(?:course\\s+)?project\\s*(?:areas?)?|course\\s+projects?|mini\\s+projects?|"
            + "sample\\s+case\\s+studies|edd\\s+sample\\s+case\\s+studies)\\s*[:\\-]?.*$",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern MAPPING_MATRIX_PATTERN = Pattern.compile(
        "^(?:co\\s*[–\\-]\\s*(?:po|pso|wk|wp|ea|sdg)|co/po|articulation\\s+matrix|"
            + "correlation\\s*:\\s*1\\s*=|program\\s+outcome\\s*\\(po\\)|sdg\\(s\\)\\s+addressed|"
            + "co\\s+wk1\\s+wk2|co\\s+wp1\\s+wp2|co\\s+ea1\\s+ea2).*$",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern HOURS_SUFFIX = Pattern.compile(
        "\\(\\s*\\d+\\s*(?:hrs?|hours?|lectures?)\\s*\\)|\\[\\s*\\d+\\s*(?:hrs?|hours?)\\s*]",
        Pattern.CASE_INSENSITIVE
    );

    public List<SegmentedBlock> segment(List<CleanedPage> pages) {
        if (pages == null || pages.isEmpty()) {
            return List.of();
        }

        double medianFont = computeMedianFontSize(pages);
        List<SegmentedBlock> output = new ArrayList<>();

        DocumentBlockType state = DocumentBlockType.UNKNOWN;
        String activeSubjectCode = null;
        String activeSubjectName = null;
        String activeUnit = null;
        String activeSemester = null;
        boolean seenCatalog = false;
        boolean seenSubjectHeader = false;

        for (int pIdx = 0; pIdx < pages.size(); pIdx++) {
            CleanedPage page = pages.get(pIdx);
            List<String> lines = page.getLines();
            List<ExtractedPage.PageBlock> geomBlocks = page.getBlocks();
            boolean hasGeom = geomBlocks != null && geomBlocks.size() == lines.size();
            boolean pageIsCatalog = isCourseCatalogPage(lines);
            if (pageIsCatalog) {
                seenCatalog = true;
            }

            if (page.getPageMetadata() != null && page.getPageMetadata().getSemester() != null) {
                activeSemester = page.getPageMetadata().getSemester();
            }

            for (int lIdx = 0; lIdx < lines.size(); lIdx++) {
                String line = lines.get(lIdx).trim();
                if (line.isEmpty()) continue;

                ExtractedPage.PageBlock gb = hasGeom ? geomBlocks.get(lIdx) : null;
                double fontSize = gb != null ? gb.getFontSize() : medianFont;
                boolean bold = gb != null && gb.isBold();
                double x = gb != null ? gb.getX() : 0.0;
                double y = gb != null ? gb.getY() : 0.0;
                boolean tableRow = gb != null && gb.isTableRow();

                // Update active semester/module if explicitly printed
                Matcher semM = SEMESTER_MODULE_PATTERN.matcher(line);
                if (semM.find() && line.length() < 90 && !line.toLowerCase(Locale.ROOT).contains("examination")) {
                    String g = semM.group(1) != null ? semM.group(1) : semM.group(2);
                    if (g != null) activeSemester = g.toUpperCase(Locale.ROOT);
                }

                // Rule 1: Course Structure / Curriculum Catalog pages stay isolated in COURSE_CATALOG
                if (pageIsCatalog) {
                    state = DocumentBlockType.COURSE_CATALOG;
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), line,
                        DocumentBlockType.COURSE_CATALOG, activeSubjectCode, activeSubjectName,
                        null, activeSemester, fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }

                // Rule 2: Institutional / administrative boilerplate templates
                if (ADMIN_TEMPLATE_LINE_PATTERN.matcher(line).matches()) {
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), line,
                        DocumentBlockType.ADMINISTRATIVE_CONTENT, activeSubjectCode, activeSubjectName,
                        activeUnit, activeSemester, fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }

                // Rule 3: Subject header detection (requires syllabus body evidence or non-catalog context)
                SubjectHeaderCandidate subjCand = detectSubjectHeader(pages, pIdx, lIdx, line, fontSize, medianFont, bold, tableRow);
                if (subjCand != null && hasSyllabusContextAhead(pages, pIdx, lIdx)) {
                    activeSubjectCode = subjCand.code;
                    activeSubjectName = subjCand.name;
                    activeUnit = null;
                    seenSubjectHeader = true;
                    state = DocumentBlockType.SUBJECT_HEADER;
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), line,
                        DocumentBlockType.SUBJECT_HEADER, activeSubjectCode, activeSubjectName,
                        null, activeSemester, fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }

                // Rule 4: Front-matter institutional sections (before any real subject header, OR explicit institutional tables)
                if (INSTITUTIONAL_SECTION_PATTERN.matcher(line).find()
                    || (!seenSubjectHeader && seenCatalog && !startsTheoryCue(line))) {
                    state = DocumentBlockType.INSTITUTIONAL_METADATA;
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), line,
                        DocumentBlockType.INSTITUTIONAL_METADATA, activeSubjectCode, activeSubjectName,
                        null, activeSemester, fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }
                if (!seenSubjectHeader && state == DocumentBlockType.UNKNOWN && !startsTheoryCue(line)) {
                    // Check if entire document is front-matter before first unit/subject (e.g. cover/mission/POs)
                    if (!hasDirectUnitAheadOnPage(lines, lIdx)) {
                        output.add(new SegmentedBlock(
                            page.getPageNumber(), page.getPrintedPageNumber(), line,
                            DocumentBlockType.INSTITUTIONAL_METADATA, null, null,
                            null, activeSemester, fontSize, bold, x, y, tableRow, false
                        ));
                        continue;
                    }
                }

                // Rule 5: Non-theory subject sections & mapping matrices
                if (MAPPING_MATRIX_PATTERN.matcher(line).find()) {
                    state = DocumentBlockType.OUTCOME_MAPPING_MATRIX;
                    activeUnit = null;
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), line,
                        state, activeSubjectCode, activeSubjectName, null, activeSemester,
                        fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }
                if (PROJECT_PATTERN.matcher(line).matches()) {
                    state = DocumentBlockType.PROJECT_LIST;
                    activeUnit = null;
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), line,
                        state, activeSubjectCode, activeSubjectName, null, activeSemester,
                        fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }
                if (PRACTICAL_PATTERN.matcher(line).matches()) {
                    state = DocumentBlockType.PRACTICAL_LIST;
                    activeUnit = null;
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), line,
                        state, activeSubjectCode, activeSubjectName, null, activeSemester,
                        fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }
                if (TEXTBOOK_PATTERN.matcher(line).matches()
                    && state != DocumentBlockType.OUTCOME_MAPPING_MATRIX) {
                    state = DocumentBlockType.TEXTBOOK_REFERENCES;
                    activeUnit = null;
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), line,
                        state, activeSubjectCode, activeSubjectName, null, activeSemester,
                        fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }
                if (TEACHING_SCHEME_PATTERN.matcher(line).find()
                    && (state == DocumentBlockType.SUBJECT_HEADER || state == DocumentBlockType.TEACHING_SCHEME
                        || state == DocumentBlockType.EXAMINATION_SCHEME)) {
                    state = line.toLowerCase(Locale.ROOT).contains("examination")
                        ? DocumentBlockType.EXAMINATION_SCHEME
                        : DocumentBlockType.TEACHING_SCHEME;
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), line,
                        state, activeSubjectCode, activeSubjectName, null, activeSemester,
                        fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }
                if (EXAMINATION_SCHEME_PATTERN.matcher(line).find()
                    && (state == DocumentBlockType.SUBJECT_HEADER || state == DocumentBlockType.TEACHING_SCHEME
                        || state == DocumentBlockType.EXAMINATION_SCHEME)) {
                    state = DocumentBlockType.EXAMINATION_SCHEME;
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), line,
                        state, activeSubjectCode, activeSubjectName, null, activeSemester,
                        fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }
                if (PREREQUISITES_PATTERN.matcher(line).matches()) {
                    state = DocumentBlockType.PREREQUISITES;
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), line,
                        state, activeSubjectCode, activeSubjectName, null, activeSemester,
                        fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }
                if (OBJECTIVES_PATTERN.matcher(line).matches()) {
                    state = DocumentBlockType.COURSE_OBJECTIVES;
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), line,
                        state, activeSubjectCode, activeSubjectName, null, activeSemester,
                        fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }
                if (OUTCOMES_PATTERN.matcher(line).matches()) {
                    state = DocumentBlockType.COURSE_OUTCOMES;
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), line,
                        state, activeSubjectCode, activeSubjectName, null, activeSemester,
                        fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }

                // Rule 6: Inline "Section1: Unit 1: Set Theory..." -> split theory section + unit header cleanly
                Matcher inlineSecUnit = INLINE_SECTION_UNIT_PATTERN.matcher(line);
                if (inlineSecUnit.matches()) {
                    String unitPart = inlineSecUnit.group(1).trim();
                    Matcher um = UNIT_HEADER_PATTERN.matcher(HOURS_SUFFIX.matcher(unitPart).replaceAll("").trim());
                    activeUnit = um.matches()
                        ? formatUnitName(um.group(1), um.group(2))
                        : HOURS_SUFFIX.matcher(unitPart).replaceAll("").trim();
                    state = DocumentBlockType.UNIT_HEADER;
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), unitPart,
                        DocumentBlockType.UNIT_HEADER, activeSubjectCode, activeSubjectName,
                        activeUnit, activeSemester, fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }

                // Rule 7: Theory Section & Unit/Module/Topic Headers
                if (SECTION_THEORY_PATTERN.matcher(line).matches()
                    && !line.toLowerCase(Locale.ROOT).startsWith("topic:")
                    && (line.toLowerCase(Locale.ROOT).startsWith("section")
                        || line.toLowerCase(Locale.ROOT).startsWith("vertical")
                        || line.toLowerCase(Locale.ROOT).contains("topics/contents")
                        || line.toLowerCase(Locale.ROOT).contains("course content"))) {
                    state = DocumentBlockType.THEORY_SECTION;
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), line,
                        DocumentBlockType.THEORY_SECTION, activeSubjectCode, activeSubjectName,
                        activeUnit, activeSemester, fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }

                String strippedHours = HOURS_SUFFIX.matcher(line).replaceAll("").trim();
                Matcher unitM = UNIT_HEADER_PATTERN.matcher(strippedHours);
                // Guard: "Module III Course Content" / "Module IV" before any subject header was institutional
                if (unitM.matches()
                    && !(strippedHours.toLowerCase(Locale.ROOT).contains("course content") && !seenSubjectHeader)
                    && state != DocumentBlockType.COURSE_OBJECTIVES
                    && state != DocumentBlockType.COURSE_OUTCOMES
                    && state != DocumentBlockType.OUTCOME_MAPPING_MATRIX
                    && state != DocumentBlockType.PRACTICAL_LIST
                    && state != DocumentBlockType.PROJECT_LIST
                    && state != DocumentBlockType.TEXTBOOK_REFERENCES) {
                    activeUnit = formatUnitName(unitM.group(1), unitM.group(2));
                    state = DocumentBlockType.UNIT_HEADER;
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), line,
                        DocumentBlockType.UNIT_HEADER, activeSubjectCode, activeSubjectName,
                        activeUnit, activeSemester, fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }

                Matcher topicM = TOPIC_HEADER_PATTERN.matcher(strippedHours);
                if (topicM.matches()
                    && (state == DocumentBlockType.THEORY_SECTION
                        || state == DocumentBlockType.UNIT_HEADER
                        || state == DocumentBlockType.TOPIC_CONTENT)) {
                    activeUnit = "Topic " + topicM.group(1) + ": " + topicM.group(2).trim();
                    state = DocumentBlockType.UNIT_HEADER;
                    output.add(new SegmentedBlock(
                        page.getPageNumber(), page.getPrintedPageNumber(), line,
                        DocumentBlockType.UNIT_HEADER, activeSubjectCode, activeSubjectName,
                        activeUnit, activeSemester, fontSize, bold, x, y, tableRow, false
                    ));
                    continue;
                }

                // Rule 8: Carry-over continuation inside active FSM state (including across page boundaries!)
                boolean isPageContinuation = (lIdx == 0 && pIdx > 0);
                DocumentBlockType emittedType = switch (state) {
                    case SUBJECT_HEADER -> DocumentBlockType.ADMINISTRATIVE_CONTENT;
                    case THEORY_SECTION, UNIT_HEADER -> {
                        state = DocumentBlockType.TOPIC_CONTENT;
                        yield DocumentBlockType.TOPIC_CONTENT;
                    }
                    case UNKNOWN -> {
                        // Single-subject plain-text syllabus pasted directly without headers
                        state = DocumentBlockType.TOPIC_CONTENT;
                        yield DocumentBlockType.TOPIC_CONTENT;
                    }
                    default -> state;
                };

                output.add(new SegmentedBlock(
                    page.getPageNumber(), page.getPrintedPageNumber(), line,
                    emittedType, activeSubjectCode, activeSubjectName,
                    emittedType.isTheoryContent() ? activeUnit : null,
                    activeSemester, fontSize, bold, x, y, tableRow, isPageContinuation
                ));
            }
        }

        return output;
    }

    public boolean isCourseCatalogPage(List<String> lines) {
        if (lines == null || lines.isEmpty()) return false;
        boolean hasCatalogHeader = false;
        int subjectRows = 0;
        for (String raw : lines) {
            String t = raw.trim();
            if (COURSE_CATALOG_HEADER_PATTERN.matcher(t).find()) {
                hasCatalogHeader = true;
            }
            if (t.matches("^(?:S\\d+|\\d{1,2})\\s+[A-Z]{2,5}[-]?\\d{3,4}[A-Z]?\\b.*")
                || t.matches("^[A-Z]{2,5}[-]?\\d{3,4}[A-Z]?\\s+(?:PCC|MDM|BSC|ESC|PEC|ELC|EEMC|CC|HSSM|MD)\\s*[:\\-].*")) {
                subjectRows++;
            }
        }
        return (hasCatalogHeader && subjectRows >= 2) || subjectRows >= 4;
    }

    private static class SubjectHeaderCandidate {
        final String code;
        final String name;

        SubjectHeaderCandidate(String code, String name) {
            this.code = code;
            this.name = name;
        }
    }

    private SubjectHeaderCandidate detectSubjectHeader(
        List<CleanedPage> pages,
        int pageIdx,
        int lineIdx,
        String line,
        double fontSize,
        double medianFont,
        boolean bold,
        boolean tableRow
    ) {
        if (tableRow && (line.matches("^(?:S\\d+|\\d{1,2})\\s+.*") || line.contains("Credits"))) {
            return null;
        }
        // Reject TOC dotted-leader lines
        if (line.matches(".*(?:\\.{3,}|_{3,})\\s*\\d{1,3}\\s*$")) {
            return null;
        }

        Matcher mCodeTitle = CODE_AND_TITLE_PATTERN.matcher(line);
        if (mCodeTitle.matches()) {
            String code = mCodeTitle.group(1).toUpperCase(Locale.ROOT);
            String title = mCodeTitle.group(2).trim();
            if (isValidSubjectCode(code) && !title.matches("^(?:Topics|Contents|Scheme).*$")) {
                return new SubjectHeaderCandidate(code, title);
            }
        }

        Matcher mCodeOnly = CODE_ONLY_HEADER_PATTERN.matcher(line);
        if (mCodeOnly.matches()) {
            String code = mCodeOnly.group(1).toUpperCase(Locale.ROOT);
            if (!isValidSubjectCode(code)) return null;
            List<String> pageLines = pages.get(pageIdx).getLines();
            for (int k = 1; k <= 2 && lineIdx + k < pageLines.size(); k++) {
                String next = pageLines.get(lineIdx + k).trim();
                Matcher mSub = SUBJECT_LABEL_PATTERN.matcher(next);
                if (mSub.matches()) {
                    return new SubjectHeaderCandidate(code, mSub.group(1).trim());
                }
                if (!startsTheoryCue(next) && !TEACHING_SCHEME_PATTERN.matcher(next).find()
                    && next.length() >= 4 && next.length() <= 80 && !next.contains(":")) {
                    return new SubjectHeaderCandidate(code, next);
                }
            }
        }

        Matcher mSubjOnly = SUBJECT_LABEL_PATTERN.matcher(line);
        if (mSubjOnly.matches()) {
            String code = pages.get(pageIdx).getPageMetadata() != null
                ? pages.get(pageIdx).getPageMetadata().getSubjectCode()
                : null;
            return new SubjectHeaderCandidate(code, mSubjOnly.group(1).trim());
        }

        // Handle prominent typography standalone subject heading without code/prefix
        boolean isProminentHeading = (bold && fontSize >= medianFont * 1.15) || fontSize >= medianFont * 1.32;
        if (isProminentHeading
            && line.length() >= 5 && line.length() <= 85
            && !INSTITUTIONAL_SECTION_PATTERN.matcher(line).find()
            && !startsTheoryCue(line)
            && !TEACHING_SCHEME_PATTERN.matcher(line).find()
            && !OBJECTIVES_PATTERN.matcher(line).matches()
            && !OUTCOMES_PATTERN.matcher(line).matches()
            && !PRACTICAL_PATTERN.matcher(line).matches()
            && !PROJECT_PATTERN.matcher(line).matches()
            && !TEXTBOOK_PATTERN.matcher(line).matches()
            && !MAPPING_MATRIX_PATTERN.matcher(line).find()
            && lineIdx < 8) {
            // Confirm next few lines contain Teaching Scheme / Objectives / Unit
            List<String> pageLines = pages.get(pageIdx).getLines();
            for (int k = 1; k <= 5 && lineIdx + k < pageLines.size(); k++) {
                String ahead = pageLines.get(lineIdx + k).trim();
                if (TEACHING_SCHEME_PATTERN.matcher(ahead).find()
                    || EXAMINATION_SCHEME_PATTERN.matcher(ahead).find()
                    || OBJECTIVES_PATTERN.matcher(ahead).matches()) {
                    return new SubjectHeaderCandidate(null, line);
                }
            }
        }

        return null;
    }

    private boolean isValidSubjectCode(String code) {
        if (code == null || code.length() < 4) return false;
        return !code.matches("(?:FF|CO|PO|WK|WP|EA|NO|SDG)\\d*");
    }

    private boolean hasSyllabusContextAhead(List<CleanedPage> pages, int startPageIdx, int startLineIdx) {
        int scanned = 0;
        for (int p = startPageIdx; p < pages.size() && scanned < 45; p++) {
            List<String> lines = pages.get(p).getLines();
            int from = (p == startPageIdx) ? startLineIdx + 1 : 0;
            for (int l = from; l < lines.size() && scanned < 45; l++) {
                scanned++;
                String s = lines.get(l).trim();
                if (TEACHING_SCHEME_PATTERN.matcher(s).find()
                    || EXAMINATION_SCHEME_PATTERN.matcher(s).find()
                    || OBJECTIVES_PATTERN.matcher(s).matches()
                    || OUTCOMES_PATTERN.matcher(s).matches()
                    || UNIT_HEADER_PATTERN.matcher(s).matches()
                    || SECTION_THEORY_PATTERN.matcher(s).matches()) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hasDirectUnitAheadOnPage(List<String> lines, int idx) {
        for (int k = idx; k < Math.min(lines.size(), idx + 15); k++) {
            if (startsTheoryCue(lines.get(k).trim())) return true;
        }
        return false;
    }

    private boolean startsTheoryCue(String line) {
        return UNIT_HEADER_PATTERN.matcher(line).matches()
            || SECTION_THEORY_PATTERN.matcher(line).matches()
            || INLINE_SECTION_UNIT_PATTERN.matcher(line).matches()
            || TOPIC_HEADER_PATTERN.matcher(line).matches();
    }

    private String formatUnitName(String rawId, String rawTitle) {
        String id = rawId == null ? "" : rawId.toUpperCase(Locale.ROOT);
        String title = rawTitle == null ? "" : rawTitle.trim();
        if (title.isEmpty()) return "Unit " + id;
        int colon = title.indexOf(':');
        if (colon > 0 && colon < 60 && colon < title.length() - 1) {
            // Retain unit title before inline subtopic colon
            String head = title.substring(0, colon).trim();
            if (head.split("\\s+").length <= 8) {
                return "Unit " + id + ": " + head;
            }
        }
        return "Unit " + id + ": " + title;
    }

    private double computeMedianFontSize(List<CleanedPage> pages) {
        List<Double> sizes = new ArrayList<>();
        for (CleanedPage p : pages) {
            if (p.getBlocks() == null) continue;
            for (ExtractedPage.PageBlock b : p.getBlocks()) {
                if (b.getFontSize() > 4.0 && b.getFontSize() < 40.0) {
                    sizes.add(b.getFontSize());
                }
            }
        }
        if (sizes.isEmpty()) return 10.0;
        Collections.sort(sizes);
        return sizes.get(sizes.size() / 2);
    }
}
