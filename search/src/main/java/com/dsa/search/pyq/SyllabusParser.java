package com.dsa.search.pyq;

import com.dsa.search.pyq.DocumentNoiseFilter.CleanedPage;
import com.dsa.search.pyq.PyqModels.SyllabusTopic;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Stage 2 Hierarchical Syllabus Parser: Subject -> Unit -> Topic -> Subtopic.
 * Uses {@link SegmentedBlock} classifications from {@link DocumentSegmenter} to isolate
 * theory units or practical lists according to analysis scope, while preserving wrapped lines
 * and cross-page unit continuations seamlessly.
 */
public class SyllabusParser {

    public static final String SCOPE_THEORY = "THEORY";
    public static final String SCOPE_PRACTICAL = "PRACTICAL";
    public static final String SCOPE_BOTH = "BOTH";

    private static final Pattern UNIT_HEADER_PATTERN = Pattern.compile(
        "^(?:unit|module|chapter|part)\\s*[-–:#.]?\\s*([ivxlcdm\\d]+)\\s*[:\\-–.]?\\s*(.*)$",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern SECTION_LABEL_ONLY_PATTERN = Pattern.compile(
        "^(?:section\\s*[-:]?\\s*\\d*|topics\\s*/\\s*contents?|topics\\s*:\\s*contents?|"
            + "course\\s+contents?|syllabus\\s+contents?)\\s*[:\\-]?(?:\\s*(?:linear|non[-\\s]?linear)\\s+data\\s+structures)?(?:\\s*topics/contents)?$",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern PRACTICAL_HEADING_ONLY = Pattern.compile(
        "^(?:list\\s+of\\s+(?:experiments?|practicals?|tutorials?|assignments?)|practical'?s\\s+list|"
            + "practical\\s+(?:syllabus|contents?|list)|laboratory\\s+(?:work|experiments?|syllabus)|"
            + "lab\\s+(?:assignments?|experiments?)|term\\s+work)\\s*(?:\\([^)]*\\))?\\s*[:\\-]?$",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern HOURS_TAG_PATTERN = Pattern.compile(
        "\\[(?:\\d+\\s*(?:hrs?|hours?|l|lectures?)?)\\]|\\(\\s*\\d+\\s*(?:hrs?|hours?|lectures?)\\s*\\)",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern ADMIN_NOISE_PATTERN = Pattern.compile(
        "(?:in[is]{1,2}titute\\s*of\\s*(?:technology|engineering)|college\\s*of\\s*(?:engineering|technology)|"
            + "\\buniversity\\b|charitable\\s*trust|affiliated\\s*to|"
            + "autonomous\\s*in[is]{1,2}titute|issue\\s*\\d+|rev\\s*no|ff\\s*no|course\\s*code|"
            + "subject\\s*code|teaching\\s*scheme|examination\\s*scheme|credits?\\s*:|"
            + "academic\\s*year|semester\\s*:|branch\\s*:|"
            + "pin\\s*\\d{6}|pune\\s*[-–]?\\s*\\d{6}|page\\s+\\d+\\s+of\\s+\\d+|"
            + "end\\s+semester|in[-\\s]?semester|assessment\\s+scheme|co\\s*[-–]?\\s*po)",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern LEADING_BULLET_PATTERN = Pattern.compile(
        "^(?:[•\\-*]|\\d+(?:\\.\\d+)*[.)]?)\\s+"
    );

    private static final Pattern PAREN_SUBLIST_PATTERN = Pattern.compile(
        "^(.+?)\\(([^()]{4,})\\)\\s*$"
    );

    private static class UnitClauseBuffer {
        final String unitName;
        final int startPage;
        final StringBuilder text = new StringBuilder();

        UnitClauseBuffer(String unitName, int startPage) {
            this.unitName = unitName;
            this.startPage = startPage;
        }

        void appendLine(String line) {
            if (line == null || line.isBlank()) return;
            String t = line.trim();
            if (text.length() == 0) {
                text.append(t);
                return;
            }
            if (text.charAt(text.length() - 1) == '-' && t.length() > 1 && Character.isLetter(t.charAt(0))) {
                // Keep legitimate hyphenated compounds like Non-Linear intact unless broken mid-word
                text.append(t);
            } else {
                text.append(' ').append(t);
            }
        }
    }

    public List<SyllabusTopic> parse(String syllabusText) {
        if (syllabusText == null || syllabusText.isBlank()) {
            return List.of();
        }
        List<String> lines = new ArrayList<>();
        for (String s : syllabusText.split("\\r?\\n")) {
            if (!s.isBlank()) lines.add(s.trim());
        }
        return parseCleanedPages(List.of(new CleanedPage(1, lines, null)));
    }

    public List<SyllabusTopic> parseCleanedPages(List<CleanedPage> pages) {
        return parseCleanedPages(pages, SCOPE_THEORY);
    }

    public List<SyllabusTopic> parseCleanedPages(List<CleanedPage> pages, String analysisScope) {
        if (pages == null || pages.isEmpty()) {
            return List.of();
        }
        DocumentSegmenter segmenter = new DocumentSegmenter();
        List<SegmentedBlock> blocks = segmenter.segment(pages);
        return parseSegmentedBlocks(blocks, analysisScope);
    }

    public List<SyllabusTopic> parseSegmentedBlocks(List<SegmentedBlock> blocks, String analysisScope) {
        if (blocks == null || blocks.isEmpty()) {
            return List.of();
        }

        String scope = normalizeScope(analysisScope);
        List<SyllabusTopic> topics = new ArrayList<>();

        if (!SCOPE_PRACTICAL.equals(scope)) {
            parseTheoryBlocks(blocks, topics);
        }
        if (SCOPE_PRACTICAL.equals(scope) || SCOPE_BOTH.equals(scope)) {
            parsePracticalBlocks(blocks, topics);
        }

        return topics;
    }

    private void parseTheoryBlocks(List<SegmentedBlock> blocks, List<SyllabusTopic> topics) {
        String currentUnit = "Core Syllabus";
        List<UnitClauseBuffer> buffers = new ArrayList<>();
        UnitClauseBuffer activeBuffer = null;

        for (SegmentedBlock block : blocks) {
            if (!block.isTheoryContent()) {
                continue;
            }

            int pageNum = block.getPageNumber();
            String cleanedLine = HOURS_TAG_PATTERN.matcher(block.getRawText().trim()).replaceAll("").trim();
            cleanedLine = cleanedLine.replaceAll("\\s*\\bCO\\d+\\b\\s*$", "").trim();
            if (cleanedLine.isEmpty() || ADMIN_NOISE_PATTERN.matcher(cleanedLine).find()) {
                continue;
            }

            if (block.getBlockType() == DocumentBlockType.THEORY_SECTION
                && SECTION_LABEL_ONLY_PATTERN.matcher(cleanedLine).matches()) {
                continue;
            }

            if (block.getBlockType() == DocumentBlockType.UNIT_HEADER) {
                if (activeBuffer != null && activeBuffer.text.length() > 0) {
                    buffers.add(activeBuffer);
                }
                String resolved = block.getActiveUnit();
                if (resolved == null || resolved.isBlank()) {
                    Matcher um = UNIT_HEADER_PATTERN.matcher(cleanedLine);
                    if (um.matches()) {
                        resolved = formatUnitTitle(um.group(1), um.group(2));
                    } else {
                        resolved = cleanedLine;
                    }
                }
                currentUnit = resolved;
                activeBuffer = new UnitClauseBuffer(currentUnit, pageNum);

                // Extract inline topic text if unit header had extra text after a secondary colon
                Matcher um = UNIT_HEADER_PATTERN.matcher(cleanedLine);
                if (um.matches() && um.group(2) != null) {
                    String rest = um.group(2).trim();
                    int colonIdx = rest.indexOf(':');
                    if (colonIdx > 0 && colonIdx < 60 && colonIdx < rest.length() - 1) {
                        String after = rest.substring(colonIdx + 1).trim();
                        if (!after.isEmpty() && !after.equalsIgnoreCase(currentUnit)) {
                            activeBuffer.appendLine(after);
                        }
                    }
                }
                continue;
            }

            // Skip plain section banner text inside THEORY_SECTION
            if (block.getBlockType() == DocumentBlockType.THEORY_SECTION) {
                String lower = cleanedLine.toLowerCase(Locale.ROOT);
                if (lower.startsWith("section") || lower.startsWith("topics/contents") || lower.startsWith("course content")) {
                    continue;
                }
            }

            // Skip subject title/code echoes
            if (cleanedLine.matches("^(?:Course\\s*Title|Course\\s*Name|Subject\\s*Name|Subject)\\s*[:\\-].*$")
                || cleanedLine.matches("^[A-Z]{2,6}[-]?\\d{3,4}[A-Z]?\\s*[:\\-–|]+\\s*.+$")) {
                continue;
            }

            // Keep unit title synchronized across pages
            if (block.getActiveUnit() != null && !block.getActiveUnit().isBlank()) {
                currentUnit = block.getActiveUnit();
            }

            boolean startsWithBulletOrNumber = LEADING_BULLET_PATTERN.matcher(cleanedLine).find();
            boolean startsWithColonHeading = isSubheadingColonLine(cleanedLine);

            if (activeBuffer == null) {
                activeBuffer = new UnitClauseBuffer(currentUnit, pageNum);
            } else if ((startsWithBulletOrNumber || startsWithColonHeading)
                && !block.isPageContinuation()
                && activeBuffer.text.length() > 0) {
                // New logical clause inside same unit -> flush previous accumulated buffer cleanly
                buffers.add(activeBuffer);
                activeBuffer = new UnitClauseBuffer(currentUnit, pageNum);
            }

            activeBuffer.appendLine(cleanedLine);
        }

        if (activeBuffer != null && activeBuffer.text.length() > 0) {
            buffers.add(activeBuffer);
        }

        int topicCounter = topics.size() + 1;
        for (UnitClauseBuffer buf : buffers) {
            String fullClause = buf.text.toString().replaceAll("\\s+", " ").trim();
            topicCounter = extractTopicsFromAccumulatedClause(
                topics, fullClause, buf.unitName, buf.startPage, topicCounter
            );
        }
    }

    private void parsePracticalBlocks(List<SegmentedBlock> blocks, List<SyllabusTopic> topics) {
        int counter = topics.size() + 1;
        StringBuilder currentItem = new StringBuilder();
        int itemPage = 1;

        for (SegmentedBlock b : blocks) {
            if (b.getBlockType() != DocumentBlockType.PRACTICAL_LIST) continue;
            String t = b.getRawText().trim();
            if (t.isEmpty() || PRACTICAL_HEADING_ONLY.matcher(t).matches() || ADMIN_NOISE_PATTERN.matcher(t).find()) {
                continue;
            }

            boolean newItem = LEADING_BULLET_PATTERN.matcher(t).find();
            if (newItem && currentItem.length() > 0) {
                String clean = cleanTopicName(currentItem.toString());
                if (isValidTopic(clean)) {
                    SyllabusTopic st = new SyllabusTopic("T" + (counter++), "Practicals & Lab Work", clean, currentItem.toString());
                    st.setSourcePage(itemPage);
                    topics.add(st);
                }
                currentItem.setLength(0);
            }
            if (currentItem.length() == 0) {
                itemPage = b.getPageNumber();
                currentItem.append(t);
            } else {
                currentItem.append(' ').append(t);
            }
        }
        if (currentItem.length() > 0) {
            String clean = cleanTopicName(currentItem.toString());
            if (isValidTopic(clean)) {
                SyllabusTopic st = new SyllabusTopic("T" + (counter), "Practicals & Lab Work", clean, currentItem.toString());
                st.setSourcePage(itemPage);
                topics.add(st);
            }
        }
    }

    private int extractTopicsFromAccumulatedClause(
        List<SyllabusTopic> topics,
        String fullClause,
        String unitName,
        int pageNum,
        int startCounter
    ) {
        int counter = startCounter;
        String text = LEADING_BULLET_PATTERN.matcher(fullClause).replaceFirst("").trim();
        if (text.toLowerCase(Locale.ROOT).startsWith("topics:")
            || text.toLowerCase(Locale.ROOT).startsWith("contents:")) {
            text = text.substring(text.indexOf(':') + 1).trim();
        }
        if (text.isEmpty()) return counter;

        // Handle sentences separated by ". " that introduce sub-headings ("Operations: ... Applications: ...")
        List<String> subSegments = splitOnSubheadingColons(text);
        for (String seg : subSegments) {
            int colonIdx = seg.indexOf(':');
            if (colonIdx > 2 && colonIdx < 48 && colonIdx < seg.length() - 2) {
                String heading = cleanTopicName(seg.substring(0, colonIdx));
                String rest = seg.substring(colonIdx + 1).trim();
                if (isValidTopic(heading)) {
                    SyllabusTopic parent = new SyllabusTopic("T" + (counter++), unitName, heading, seg);
                    parent.setSourcePage(pageNum);
                    extractSubtopicsInto(parent, rest);
                    topics.add(parent);
                    for (String sub : splitRespectingParentheses(rest)) {
                        String cleanSub = cleanTopicName(sub);
                        if (isValidTopic(cleanSub) && cleanSub.split("\\s+").length >= 2) {
                            SyllabusTopic st = new SyllabusTopic("T" + (counter++), unitName, cleanSub, seg);
                            st.setSourcePage(pageNum);
                            st.setParentTopic(heading);
                            topics.add(st);
                        }
                    }
                    continue;
                }
            }
            counter = addTopicsFromSegment(topics, seg, unitName, seg, pageNum, counter);
        }
        return counter;
    }

    /**
     * Splits prose like "Introduction to OOP: A, B. Java overview: C, D" into heading clauses
     * while preserving internal commas and parenthetical lists.
     */
    private List<String> splitOnSubheadingColons(String text) {
        // Split before capitalized short headings followed by ':' (after '.', ',', ';', or start)
        List<String> segments = new ArrayList<>();
        String[] parts = text.split("(?<=[.,;])\\s+(?=[A-Z][A-Za-z0-9 &/()-]{1,42}:)");
        for (String sp : parts) {
            String trimmed = sp.trim();
            if (!trimmed.isEmpty()) segments.add(trimmed);
        }
        return segments.isEmpty() ? List.of(text) : segments;
    }

    private boolean isSubheadingColonLine(String line) {
        int colon = line.indexOf(':');
        return colon > 2 && colon < 45 && !line.toLowerCase(Locale.ROOT).startsWith("http");
    }

    private String formatUnitTitle(String id, String rest) {
        String uid = id == null ? "" : id.toUpperCase(Locale.ROOT);
        String title = rest == null ? "" : rest.trim();
        if (title.isEmpty()) return "Unit " + uid;
        int colon = title.indexOf(':');
        if (colon > 0 && colon < 55 && colon < title.length() - 1) {
            return "Unit " + uid + ": " + title.substring(0, colon).trim();
        }
        return "Unit " + uid + ": " + title;
    }

    public static String normalizeScope(String scope) {
        if (scope == null || scope.isBlank()) return SCOPE_THEORY;
        String up = scope.trim().toUpperCase(Locale.ROOT);
        if (SCOPE_PRACTICAL.equals(up) || SCOPE_BOTH.equals(up)) return up;
        return SCOPE_THEORY;
    }

    private int addTopicsFromSegment(
        List<SyllabusTopic> topics,
        String text,
        String currentUnit,
        String rawLine,
        int pageNum,
        int startCounter
    ) {
        int counter = startCounter;
        for (String segment : splitRespectingParentheses(text)) {
            String clean = cleanTopicName(segment);
            if (isValidTopic(clean)) {
                SyllabusTopic topic = new SyllabusTopic("T" + (counter++), currentUnit, clean, rawLine);
                topic.setSourcePage(pageNum);
                Matcher pm = PAREN_SUBLIST_PATTERN.matcher(clean);
                if (pm.matches()) {
                    extractSubtopicsInto(topic, pm.group(2));
                }
                topics.add(topic);
            }
        }
        return counter;
    }

    private void extractSubtopicsInto(SyllabusTopic topic, String text) {
        if (text == null || text.isBlank()) return;
        for (String part : splitRespectingParentheses(text)) {
            String clean = cleanTopicName(part);
            if (isValidTopic(clean) && !topic.getSubtopics().contains(clean)) {
                topic.getSubtopics().add(clean);
            }
        }
    }

    private boolean isValidTopic(String clean) {
        if (clean == null || clean.length() < 3) return false;
        if (clean.matches("[\\d\\s.,:/\\-]+")) return false;
        return !ADMIN_NOISE_PATTERN.matcher(clean).find();
    }

    private List<String> splitRespectingParentheses(String text) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int depth = 0;

        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '(' || ch == '[') {
                depth++;
                current.append(ch);
            } else if (ch == ')' || ch == ']') {
                depth = Math.max(0, depth - 1);
                current.append(ch);
            } else if ((ch == ',' || ch == ';') && depth == 0) {
                String item = current.toString().trim();
                if (!item.isEmpty()) result.add(item);
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        String tail = current.toString().trim();
        if (!tail.isEmpty()) {
            result.add(tail);
        }
        return result;
    }

    private String cleanTopicName(String raw) {
        if (raw == null) return "";
        String cleaned = LEADING_BULLET_PATTERN.matcher(raw.trim()).replaceFirst("").trim();
        cleaned = cleaned.replaceAll("\\s+", " ");
        cleaned = cleaned.replaceAll("^[.:\\-–]+|[.:\\-–]+$", "").trim();
        return cleaned;
    }
}
