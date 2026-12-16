package com.dsa.search.pyq;

import com.dsa.search.core.ds.TextNormalizer;
import com.dsa.search.pyq.PyqModels.ParsedQuestion;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic finite-state parser for university PYQ papers (PDF, OCR, or pasted text).
 * Filters college/exam header blocks, handles tabular CO/BT/Marks columns, and splits inline sub-questions.
 */
public class PyqQuestionParser {

    private static final Pattern HEADER_BOILERPLATE_CONTAINS = Pattern.compile(
        "(?:in[is]{1,2}titute\\s*of\\s*(?:technology|engineering)|college\\s*of\\s*(?:engineering|technology)|"
            + "affiliated\\s*to|charitable\\s*trust|autonomous\\s*in[is]{1,2}titute|"
            + "savitr?ibai\\s*phule|title\\s*:\\s*question\\s*paper|"
            + "subject\\s*code\\s*:|course\\s*code\\s*:|examination\\s*:|branch\\s*:|"
            + "instructions?\\s*(?:to|ao|for)\\s*candidate|all\\s*questions\\s*are\\s*compulsory|"
            + "neat\\s*diagrams\\s*must\\s*be\\s*drawn|figures\\s*to\\s*the\\s*right\\s*indicate\\s*full\\s+marks|"
            + "\\bco\\s+bt\\*?\\b|level\\s+max\\b|max\\.?\\s*marks?\\s*:|time\\s*(?:allowed)?\\s*:|"
            + "solve\\s+the\\s+following\\s+(?:two|three|any|compulsory)?\\s*questions?|"
            + "attempt\\s+(?:any|the\\s+following)|answer\\s+any\\s+\\w+\\s+questions?|"
            + "reg\\.?\\s*no\\.?|seat\\s*no\\.?|roll\\s*no\\.?|\\busn\\s*:)",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern SECTION_INSTRUCTION_PREFIX = Pattern.compile(
        "^(?:(?:solve|attempt|answer)\\s+(?:any\\s+\\w+|the\\s+following(?:\\s+\\w+)?\\s+(?:compulsory\\s+)?questions?)[.:]?\\s*(?:\\d{1,2}\\s*)?)",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern NOISE_LINE_PATTERN = Pattern.compile(
        "^(?:page\\s+\\d+(?:\\s+of\\s+\\d+)?|section\\s*[-–]?\\s*[a-d]$|"
            + "part\\s*[-–]?\\s*[a-d]$|---+|_{3,}|={3,}|\\d{1,2})$",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern QUESTION_START_PATTERN = Pattern.compile(
        "^("
            + "(?:Q\\.?\\s*\\d{1,2}(?:\\s*[(\\[.]?\\s*[a-zA-Z]{1,3}\\s*[)\\]]?)?[.)]?)"
            + "|(?:\\d{1,2}\\s*(?:\\([a-zA-Z]{1,3}\\)|\\[[a-zA-Z]{1,3}\\])[.)]?)"
            + "|(?:\\d{1,2}[.)])"
            + "|(?:\\([a-zA-Z]{1,3}\\)[.)]?)"
            + "|(?:[A-Za-z][.)])"
        + ")\\s+(?:\\d{1,2}\\s+)?(.+)$"
    );

    private static final Pattern INLINE_SUBQUESTION_SPLIT = Pattern.compile(
        "(?<=\\s|\\d)\\s+(?=(?:"
            + "Q\\.?\\s*\\d{1,2}(?:\\s*[(\\[.]?[a-zA-Z]{1,3}[)\\]]?)?[.)]?\\s+[A-Z]"
            + "|\\d{1,2}\\s*[.)]\\s+[A-Z]"
            + "|[A-H][.)]?\\s+(?:\\d{1,2}\\s+)?[A-Z][a-z]"
            + "|\\([a-h]\\)\\s+[A-Z]"
        + "))"
    );

    private static final Pattern OR_LINE_PATTERN = Pattern.compile(
        "^\\(?\\s*OR\\s*\\)?$",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern EXPLICIT_MARKS_PATTERN = Pattern.compile(
        "(?:\\[\\s*(\\d{1,2})\\s*(?:M|Marks?)?\\s*]|\\(\\s*(\\d{1,2})\\s*(?:M|Marks?)?\\s*\\)|(\\d{1,2})\\s*(?:Marks?|M)\\b)\\s*$",
        Pattern.CASE_INSENSITIVE
    );

    // Captures trailing university table columns: e.g. "... stream. 5" or "... string. 5 3 2"
    private static final Pattern TRAILING_TABLE_NUMBERS = Pattern.compile(
        "(?<=[.?!)])\\s+(\\d{1,2})(?:\\s+(\\d{1,2})){0,2}\\s*$"
    );

    private static final Pattern YEAR_IN_LABEL_PATTERN = Pattern.compile("\\b(19\\d{2}|20\\d{2})\\b");

    public List<ParsedQuestion> parsePaper(
        String paperLabel,
        Integer explicitYear,
        String rawText,
        TextNormalizer normalizer,
        int paperIdx
    ) {
        if (rawText == null || rawText.isBlank()) {
            return List.of();
        }

        int resolvedYear = resolveYear(paperLabel, explicitYear, rawText);
        String resolvedLabel = (paperLabel == null || paperLabel.isBlank())
            ? "Paper " + (paperIdx + 1) + (resolvedYear > 0 ? " (" + resolvedYear + ")" : "")
            : paperLabel.trim();

        // Pre-normalize lines: split inline sub-questions & inline OR tokens
        List<String> preprocessedLines = new ArrayList<>();
        for (String rawLine : rawText.split("\\r?\\n")) {
            String trimmed = rawLine.trim();
            if (trimmed.isEmpty()) continue;

            // Strip section instruction prefixes like "Solve the following two compulsory questions. 10 "
            trimmed = SECTION_INSTRUCTION_PREFIX.matcher(trimmed).replaceFirst("").trim();
            if (trimmed.isEmpty()) continue;

            // If this whole line is an institution/exam instruction header, skip it
            if (isBoilerplateHeader(trimmed)) {
                continue;
            }

            // Split inline " OR " into its own token
            String[] orParts = trimmed.split("\\s+\\(?\\bOR\\b\\)?\\s+");
            for (int k = 0; k < orParts.length; k++) {
                if (k > 0) preprocessedLines.add("OR");
                String part = orParts[k].trim();
                if (part.isEmpty()) continue;
                for (String sub : INLINE_SUBQUESTION_SPLIT.split(part)) {
                    String s = sub.trim();
                    if (!s.isEmpty()) {
                        preprocessedLines.add(s);
                    }
                }
            }
        }

        List<ParsedQuestion> questions = new ArrayList<>();
        String currentQNum = null;
        StringBuilder currentBody = new StringBuilder();
        boolean nextIsOr = false;
        boolean currentIsOr = false;
        int qCounter = 1;

        for (String line : preprocessedLines) {
            String trimmed = line.replaceAll("\\s*\\[\\s*(?:CO|BL|PO|L)\\d[^\\]]*]$", "").trim();
            if (trimmed.isEmpty() || NOISE_LINE_PATTERN.matcher(trimmed).matches() || isBoilerplateHeader(trimmed)) {
                continue;
            }

            if (OR_LINE_PATTERN.matcher(trimmed).matches()) {
                flushQuestion(questions, resolvedLabel, resolvedYear, currentQNum, currentBody.toString(), currentIsOr, normalizer, paperIdx, qCounter++);
                currentQNum = null;
                currentBody.setLength(0);
                nextIsOr = true;
                currentIsOr = false;
                continue;
            }

            Matcher startMatcher = QUESTION_START_PATTERN.matcher(trimmed);
            if (startMatcher.matches()) {
                if (currentBody.length() > 0) {
                    flushQuestion(questions, resolvedLabel, resolvedYear, currentQNum, currentBody.toString(), currentIsOr, normalizer, paperIdx, qCounter++);
                    currentBody.setLength(0);
                }
                currentQNum = extractQuestionNumber(startMatcher, qCounter);
                currentBody.append(startMatcher.group(2).trim());
                currentIsOr = nextIsOr;
                nextIsOr = false;
            } else {
                if (currentBody.length() == 0) {
                    // Strip stray leading standalone numbers like "10 A ..." remnants
                    String cleanedLead = trimmed.replaceFirst("^\\d{1,2}\\s+(?=[A-Z])", "");
                    currentQNum = "Q" + qCounter;
                    currentIsOr = nextIsOr;
                    nextIsOr = false;
                    currentBody.append(cleanedLead);
                } else {
                    currentBody.append(' ').append(trimmed);
                }
            }
        }

        if (currentBody.length() > 0) {
            flushQuestion(questions, resolvedLabel, resolvedYear, currentQNum, currentBody.toString(), currentIsOr, normalizer, paperIdx, qCounter);
        }

        return questions;
    }

    private boolean isBoilerplateHeader(String text) {
        if (text == null || text.isBlank()) return true;
        return HEADER_BOILERPLATE_CONTAINS.matcher(text).find();
    }

    private void flushQuestion(
        List<ParsedQuestion> out,
        String paperLabel,
        int year,
        String qNum,
        String rawBody,
        boolean isOr,
        TextNormalizer normalizer,
        int paperIdx,
        int seq
    ) {
        String text = rawBody == null ? "" : rawBody.replaceAll("\\s+", " ").trim();
        text = SECTION_INSTRUCTION_PREFIX.matcher(text).replaceFirst("").trim();
        if (text.length() < 12 || isBoilerplateHeader(text)) return;

        int marks = 5;
        Matcher m = EXPLICIT_MARKS_PATTERN.matcher(text);
        if (m.find()) {
            String numStr = m.group(1) != null ? m.group(1) : (m.group(2) != null ? m.group(2) : m.group(3));
            if (numStr != null) {
                try {
                    int parsed = Integer.parseInt(numStr);
                    if (parsed >= 1 && parsed <= 30) {
                        marks = parsed;
                    }
                } catch (NumberFormatException ignored) {}
            }
            text = text.substring(0, m.start()).trim();
        } else {
            Matcher tableNums = TRAILING_TABLE_NUMBERS.matcher(text);
            if (tableNums.find()) {
                try {
                    int parsed = Integer.parseInt(tableNums.group(1));
                    if (parsed >= 1 && parsed <= 25) {
                        marks = parsed;
                    }
                } catch (NumberFormatException ignored) {}
                text = text.substring(0, tableNums.start()).trim();
            }
        }

        text = text.replaceAll("\\s+", " ").trim();
        if (text.length() < 12 || isBoilerplateHeader(text)) return;

        String cleanStem = String.join(" ", normalizer.extractContentTokens(text));
        if (cleanStem.isBlank()) return;

        String qType = classifyQuestionType(text);
        String id = "P" + paperIdx + "-Q" + seq;
        String finalQNum = (qNum == null || qNum.isBlank()) ? "Q" + seq : qNum;

        out.add(new ParsedQuestion(id, paperLabel, year, finalQNum, marks, text, cleanStem, isOr, qType));
    }

    private String extractQuestionNumber(Matcher m, int fallback) {
        String val = m.group(1);
        if (val != null && !val.isBlank()) {
            return val.replaceAll("\\s+", "").replaceAll("[.)]+$", "");
        }
        return "Q" + fallback;
    }

    private int resolveYear(String label, Integer explicitYear, String rawText) {
        if (explicitYear != null && explicitYear >= 1990 && explicitYear <= 2035) {
            return explicitYear;
        }
        if (label != null) {
            Matcher m = YEAR_IN_LABEL_PATTERN.matcher(label);
            if (m.find()) {
                return Integer.parseInt(m.group(1));
            }
        }
        String head = rawText.length() > 350 ? rawText.substring(0, 350) : rawText;
        Matcher m = YEAR_IN_LABEL_PATTERN.matcher(head);
        if (m.find()) {
            return Integer.parseInt(m.group(1));
        }
        return 2024;
    }

    private String classifyQuestionType(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.matches(".*\\b(calculate|compute|solve|find\\s+the|schedule|gantt|turnaround|waiting\\s+time|page\\s+fault|hit\\s+ratio|given\\s+the\\s+following|consider\\s+the\\s+following|trace|simulate|draw\\s+the\\s+tree|insert\\s+the\\s+keys|construct\\s+the|write\\s+a\\s+program|implement)\\b.*")) {
            return "NUMERICAL";
        }
        if (lower.matches(".*\\b(derive|derivation|prove|expression|formula|mathematical|theorem|recurrence|complexity\\s+proof)\\b.*")) {
            return "DERIVATION";
        }
        if (lower.matches(".*\\b(compare|contrast|differentiate|distinguish|difference\\s+between|vs\\.?|versus)\\b.*")) {
            return "COMPARISON";
        }
        return "CONCEPTUAL";
    }
}
