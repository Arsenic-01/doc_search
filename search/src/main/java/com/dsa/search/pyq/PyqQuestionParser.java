package com.dsa.search.pyq;

import com.dsa.search.core.ds.TextNormalizer;
import com.dsa.search.pyq.DocumentNoiseFilter.CleanedPage;
import com.dsa.search.pyq.DocumentNoiseFilter.ExtractedMetadata;
import com.dsa.search.pyq.PyqModels.ParsedQuestion;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic finite-state parser for university PYQ papers (PDF, OCR, or pasted text).
 * Supports multi-page questions, shared parent stems, inline sub-questions, OR groups,
 * pre/post marks, math/code preservation, and per-question extraction confidence.
 */
public class PyqQuestionParser {

    private static final Pattern HEADER_BOILERPLATE_CONTAINS = Pattern.compile(
        "(?:in[is]{1,2}titute\\s*of\\s*(?:technology|engineering)|college\\s*of\\s*(?:engineering|technology)|"
            + "affiliated\\s*to|charitable\\s*trust|autonomous\\s*in[is]{1,2}titute|"
            + "savitr?ibai\\s*phule|title\\s*:\\s*question\\s*paper|"
            + "subject\\s*code\\s*:|course\\s*code\\s*:|(?:subject|course)(?:\\s+(?:name|title))?\\s*[:\\-]|examination\\s*:|branch\\s*:|"
            + "^[A-Z]{2,6}[-]?\\d{3,4}[A-Z]?\\s*[:\\-–]?\\s+[A-Za-z][A-Za-z0-9 &()\\-/]{2,75}$|"
            + "instructions?\\s*(?:to|ao|for)\\s*candidate|all\\s*questions\\s*are\\s*compulsory|"
            + "neat\\s*diagrams\\s*must\\s*be\\s*drawn|figures\\s*to\\s*the\\s*right\\s*indicate\\s*full\\s*marks|"
            + "\\bco\\s+bt\\*?\\b|n\\.?\\s*no\\.?\\s*leve\\w*\\s*max|level\\s+max\\b|max\\.?\\s*marks?\\s*:|time\\s*(?:allowed)?\\s*:|"
            + "solve\\s+the\\s*following\\s+(?:two|three|any|compulsory)?\\s*compulsory\\s*questions?|"
            + "^(?:any\\s+\\w+\\s+)?questions?\\s+out\\s+of\\s+(?:two|three|four|five|\\d+)\\s+questions?\\.?$|"
            + "attempt\\s+(?:any|the\\s+following)|answer\\s+any\\s+\\w+\\s+questions?|"
            + "reg\\.?\\s*no\\.?|seat\\s*no\\.?|roll\\s*no\\.?|\\busn\\s*:)",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern SECTION_INSTRUCTION_PREFIX = Pattern.compile(
        "^(?:(?:solve|attempt|answer)\\s+(?:any\\s+\\w+|the\\s*following(?:\\s+\\w+){0,4})\\s*(?:compulsory\\s*)?questions?(?:\\s+out\\s+of\\s+\\w+\\s+questions?)?[.:]?\\s*(?:\\d{1,2}\\s*)?|"
            + "questions?\\s+out\\s+of\\s+(?:two|three|four|five|\\d+)\\s+questions?[.:]?\\s*)",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern NOISE_LINE_PATTERN = Pattern.compile(
        "^(?:page\\s+\\d+(?:\\s+of\\s+\\d+)?|section\\s*[-–]?\\s*[a-d]$|"
            + "part\\s*[-–]?\\s*[a-d]$|---+|_{3,}|={3,}|\\d{1,2}|p\\.?t\\.?o\\.?)$",
        Pattern.CASE_INSENSITIVE
    );

    // Supports: Q1, Q.1, Question 1, 1(a), 1.1, A), (a), i), ii)
    private static final Pattern QUESTION_START_PATTERN = Pattern.compile(
        "^("
            + "(?:Question\\s+\\d{1,2}(?:\\s*[(\\[.]?\\s*[a-zA-Z]{1,3}\\s*[)\\]]?)?[.)]?)"
            + "|(?:Q\\.?\\s*\\d{1,2}(?:\\s*[(\\[.]?\\s*[a-zA-Z]{1,3}\\s*[)\\]]?)?[.)]?)"
            + "|(?:\\d{1,2}\\.\\d{1,2}[.)]?)"
            + "|(?:\\d{1,2}\\s*(?:\\([a-zA-Z]{1,3}\\)|\\[[a-zA-Z]{1,3}\\])[.)]?)"
            + "|(?:\\d{1,2}[.)])"
            + "|(?:\\([a-zA-Z]{1,3}\\)[.)]?)"
            + "|(?:(?:i{1,3}|iv|v|vi{0,3}|[A-Ha-h])[.)])"
        + ")\\s+(?:\\d{1,2}\\s+)?(.+)$"
    );

    // Leading marks before question marker: "[10] Q1. ..." or "(5 Marks) 1. ..."
    private static final Pattern LEADING_MARKS_PATTERN = Pattern.compile(
        "^(?:\\[\\s*(\\d{1,2})\\s*(?:M|Marks?)?\\s*]|\\(\\s*(\\d{1,2})\\s*(?:M|Marks?)?\\s*\\)|(\\d{1,2})\\s*(?:Marks?|M)\\s*[:\\-])\\s+(.+)$",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern INLINE_SUBQUESTION_SPLIT = Pattern.compile(
        "(?<=\\s|\\d)\\s+(?=(?:"
            + "(?:Question|Q\\.?)\\s*\\d{1,2}(?:\\s*[(\\[.]?[a-zA-Z]{1,3}[)\\]]?)?[.)]?\\s+[A-Z]"
            + "|\\d{1,2}\\s*[.)]\\s+[A-Z]"
            + "|[A-H][.)]?\\s+(?:\\d{1,2}\\s+)?[A-Z][a-z]"
            + "|\\([a-h]\\)\\s+[A-Z]"
        + "))|(?<=[.?!])\\s+(?=[A-H]\\s+\\d{1,2}\\s+[A-Z][a-z])"
    );

    private static final Pattern OR_LINE_PATTERN = Pattern.compile(
        "^\\(?\\s*OR\\s*\\)?$",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern EXPLICIT_MARKS_PATTERN = Pattern.compile(
        "(?:\\[\\s*(\\d{1,2})\\s*(?:M|Marks?)?\\s*]|\\(\\s*(\\d{1,2})\\s*(?:M|Marks?)?\\s*\\)|(\\d{1,2})\\s*(?:Marks?|M)\\b)\\s*$",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern TRAILING_TABLE_NUMBERS = Pattern.compile(
        "(?<=[.?!)])\\s+(\\d{1,2})(?:\\s+(\\d{1,2})){0,2}\\s*$"
    );

    private static final Pattern YEAR_IN_LABEL_PATTERN = Pattern.compile("\\b(19\\d{2}|20\\d{2})\\b");

    private static class LineWithPage {
        final String text;
        final int pageNumber;

        LineWithPage(String text, int pageNumber) {
            this.text = text;
            this.pageNumber = pageNumber;
        }
    }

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
        List<String> lines = new ArrayList<>();
        for (String s : rawText.split("\\r?\\n")) {
            if (!s.isBlank()) lines.add(s.trim());
        }
        return parseCleanedPages(
            "P" + paperIdx,
            paperLabel,
            paperLabel,
            explicitYear,
            null,
            null,
            null,
            List.of(new CleanedPage(1, lines, null)),
            normalizer,
            paperIdx
        );
    }

    public List<ParsedQuestion> parseCleanedPages(
        String paperId,
        String paperLabel,
        String sourceDocument,
        Integer explicitYear,
        String session,
        String subjectName,
        String subjectCode,
        List<CleanedPage> pages,
        TextNormalizer normalizer,
        int paperIdx
    ) {
        if (pages == null || pages.isEmpty()) {
            return List.of();
        }

        StringBuilder joinedHead = new StringBuilder();
        for (CleanedPage p : pages) {
            for (String l : p.getLines()) {
                if (joinedHead.length() < 400) joinedHead.append(l).append('\n');
            }
        }
        int resolvedYear = resolveYear(paperLabel, explicitYear, joinedHead.toString());
        String resolvedLabel = (paperLabel == null || paperLabel.isBlank())
            ? "Paper " + (paperIdx + 1) + (resolvedYear > 0 ? " (" + resolvedYear + ")" : "")
            : paperLabel.trim();
        String resolvedSession = (session == null || session.isBlank()) ? "Regular" : session.trim();

        // Pre-normalize lines while preserving page numbers
        List<LineWithPage> preprocessed = new ArrayList<>();
        for (CleanedPage page : pages) {
            for (String rawLine : page.getLines()) {
                String trimmed = rawLine.trim();
                if (trimmed.isEmpty()) continue;

                // Clean OCR method-paren artifacts like "calculateSalaryOmethod" or "Arrays.filO" even on pasted OCR text
                trimmed = trimmed.replaceAll("(?i)\\bthefollowing\\b", "the following")
                    .replaceAll("(?i)\\bcompulsoryquestions?\\b", "compulsory questions")
                    .replaceAll("(?i)\\bArrays\\.filO\\b", "Arrays.fill()")
                    .replaceAll("(?i)\\bArrays\\.toSuringO\\b", "Arrays.toString()")
                    .replaceAll("(?i)\\bcalculateSalaryOmethod\\b", "calculateSalary() method")
                    .replaceAll("\\b([a-z][a-zA-Z0-9_.]{1,35})O(?=[A-Za-z.,;\\s]|$)", "$1()");
                trimmed = SECTION_INSTRUCTION_PREFIX.matcher(trimmed).replaceFirst("").trim();
                if (trimmed.isEmpty() || isBoilerplateHeader(trimmed)) continue;

                String[] orParts = trimmed.split("\\s+\\(?\\bOR\\b\\)?\\s+");
                for (int k = 0; k < orParts.length; k++) {
                    if (k > 0) preprocessed.add(new LineWithPage("OR", page.getPageNumber()));
                    String part = orParts[k].trim();
                    if (part.isEmpty()) continue;
                    for (String sub : INLINE_SUBQUESTION_SPLIT.split(part)) {
                        String s = sub.trim();
                        if (!s.isEmpty()) {
                            preprocessed.add(new LineWithPage(s, page.getPageNumber()));
                        }
                    }
                }
            }
        }

        List<ParsedQuestion> questions = new ArrayList<>();
        String currentQNum = null;
        int currentStartPage = pages.get(0).getPageNumber();
        Integer pendingPreMarks = null;
        StringBuilder currentBody = new StringBuilder();
        boolean nextIsOr = false;
        boolean currentIsOr = false;
        String activeOrGroupId = null;
        int orGroupSeq = 1;
        int qCounter = 1;
        String parentStemContext = null;

        for (LineWithPage lwp : preprocessed) {
            String trimmed = lwp.text.replaceAll("\\s*\\[\\s*(?:CO|BL|PO|L)\\d[^\\]]*]$", "").trim();
            if (trimmed.isEmpty() || NOISE_LINE_PATTERN.matcher(trimmed).matches() || isBoilerplateHeader(trimmed)) {
                continue;
            }

            if (OR_LINE_PATTERN.matcher(trimmed).matches()) {
                if (!questions.isEmpty() && currentBody.length() == 0) {
                    ParsedQuestion prev = questions.get(questions.size() - 1);
                    if (prev.getOrGroupId() == null) {
                        prev.setOrGroupId(paperId + "-OR" + orGroupSeq);
                    }
                    activeOrGroupId = prev.getOrGroupId();
                } else {
                    activeOrGroupId = paperId + "-OR" + orGroupSeq;
                    flushQuestion(
                        questions, paperId, resolvedLabel, sourceDocument, currentStartPage,
                        resolvedYear, resolvedSession, subjectName, subjectCode,
                        currentQNum, pendingPreMarks, currentBody.toString(),
                        currentIsOr, activeOrGroupId, normalizer, paperIdx, qCounter++
                    );
                }
                orGroupSeq++;
                currentQNum = null;
                pendingPreMarks = null;
                currentBody.setLength(0);
                nextIsOr = true;
                currentIsOr = false;
                continue;
            }

            // Handle leading marks before question number: "[10] Q1. ..."
            Integer linePreMarks = null;
            Matcher preMarksM = LEADING_MARKS_PATTERN.matcher(trimmed);
            if (preMarksM.matches()) {
                linePreMarks = extractCapturedMarks(preMarksM);
                trimmed = preMarksM.group(4).trim();
            }

            // Normalize OCR tabular grid tokens: "10 A 3 Java. Discuss..." -> "A) Discuss..." with pre-marks
            Matcher gridLead = Pattern.compile("^(\\d{1,2})\\s+([A-H])\\s+\\d{1,2}\\s+(?:Java\\.?\\s+)?(.+)$").matcher(trimmed);
            if (gridLead.matches()) {
                int parsedM = Integer.parseInt(gridLead.group(1));
                if (parsedM >= 1 && parsedM <= 30) {
                    linePreMarks = parsedM;
                    trimmed = gridLead.group(2) + ") " + gridLead.group(3).trim();
                }
            } else {
                Matcher gridSub = Pattern.compile("^([A-H])\\s+\\d{1,2}\\s+([A-Z].+)$").matcher(trimmed);
                if (gridSub.matches()) {
                    trimmed = gridSub.group(1) + ") " + gridSub.group(2).trim();
                }
            }

            Matcher startMatcher = QUESTION_START_PATTERN.matcher(trimmed);
            if (startMatcher.matches()) {
                String qNumToken = extractQuestionNumber(startMatcher, qCounter);
                String body = startMatcher.group(2).trim();

                // Check if previous buffered question was actually a parent stem introducing sub-questions like "(a)"
                boolean isSubPart = qNumToken.matches("^(?:\\([a-zA-Z]{1,3}\\)|[a-h][.)]?|i{1,3}|iv|v|\\d+\\.\\d+)$");
                if (currentBody.length() > 0) {
                    String prevText = currentBody.toString().trim();
                    if (isSubPart && prevText.endsWith(":") && prevText.length() < 180) {
                        parentStemContext = prevText;
                    } else {
                        flushQuestion(
                            questions, paperId, resolvedLabel, sourceDocument, currentStartPage,
                            resolvedYear, resolvedSession, subjectName, subjectCode,
                            currentQNum, pendingPreMarks, prevText,
                            currentIsOr, currentIsOr ? activeOrGroupId : null, normalizer, paperIdx, qCounter++
                        );
                        if (!isSubPart) parentStemContext = null;
                    }
                    currentBody.setLength(0);
                } else if (!isSubPart) {
                    parentStemContext = null;
                }

                currentQNum = qNumToken;
                currentStartPage = lwp.pageNumber;
                pendingPreMarks = linePreMarks;
                if (parentStemContext != null && isSubPart) {
                    currentBody.append(parentStemContext).append(' ');
                }
                currentBody.append(body);
                currentIsOr = nextIsOr;
                if (!nextIsOr) activeOrGroupId = null;
                nextIsOr = false;
            } else {
                if (currentBody.length() == 0) {
                    if ((subjectCode != null && trimmed.equalsIgnoreCase(subjectCode))
                        || (subjectName != null && trimmed.equalsIgnoreCase(subjectName))) {
                        continue;
                    }
                    String cleanedLead = trimmed
                        .replaceFirst("^(?:\\d{1,2}|[a-z])\\s+(?=[A-Z][a-z])", "")
                        .trim();
                    if (!looksLikeGenuineUnnumberedQuestion(cleanedLead)) {
                        continue;
                    }
                    currentQNum = "Q" + qCounter;
                    currentStartPage = lwp.pageNumber;
                    pendingPreMarks = linePreMarks;
                    currentIsOr = nextIsOr;
                    nextIsOr = false;
                    currentBody.append(cleanedLead);
                } else {
                    currentBody.append(' ').append(trimmed);
                }
            }
        }

        if (currentBody.length() > 0) {
            flushQuestion(
                questions, paperId, resolvedLabel, sourceDocument, currentStartPage,
                resolvedYear, resolvedSession, subjectName, subjectCode,
                currentQNum, pendingPreMarks, currentBody.toString(),
                currentIsOr, currentIsOr ? activeOrGroupId : null, normalizer, paperIdx, qCounter
            );
        }

        // Deduplicate identical questions within the same examination session
        return deduplicateSameSession(questions, normalizer);
    }

    private List<ParsedQuestion> deduplicateSameSession(List<ParsedQuestion> raw, TextNormalizer normalizer) {
        if (raw.size() <= 1) return raw;
        List<ParsedQuestion> unique = new ArrayList<>();
        List<java.util.Set<String>> seenTokenSets = new ArrayList<>();

        for (ParsedQuestion q : raw) {
            java.util.Set<String> tokens = new java.util.HashSet<>(normalizer.extractContentTokens(q.getRawText()));
            boolean isDup = false;
            for (int i = 0; i < unique.size(); i++) {
                ParsedQuestion existing = unique.get(i);
                if (q.getRawText().equalsIgnoreCase(existing.getRawText())) {
                    isDup = true;
                    break;
                }
                java.util.Set<String> prevTokens = seenTokenSets.get(i);
                if (!tokens.isEmpty() && !prevTokens.isEmpty() && tokens.equals(prevTokens)
                    && q.getQuestionIntent().equals(existing.getQuestionIntent())) {
                    isDup = true;
                    break;
                }
            }
            if (!isDup) {
                unique.add(q);
                seenTokenSets.add(tokens);
            }
        }
        return unique;
    }

    private boolean looksLikeGenuineUnnumberedQuestion(String text) {
        if (text == null || text.length() < 18 || isBoilerplateHeader(text)) return false;
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.matches("^(?:questions?|solve|attempt|answer|max|marks|level|note|instructions?)\\b.*")) {
            return false;
        }
        boolean hasQuestionSignal = text.contains("?")
            || lower.matches(".*\\b(explain|discuss|describe|compare|contrast|differentiate|distinguish|elaborate|write|develop|implement|design|define|state|what|how|why|calculate|derive|prove|illustrate|demonstrate|analyze|analyse|evaluate|list|draw|construct)\\b.*");
        return hasQuestionSignal && text.split("\\s+").length >= 4;
    }

    private boolean isBoilerplateHeader(String text) {
        if (text == null || text.isBlank()) return true;
        return HEADER_BOILERPLATE_CONTAINS.matcher(text).find();
    }

    private void flushQuestion(
        List<ParsedQuestion> out,
        String paperId,
        String paperLabel,
        String sourceDocument,
        int pageNumber,
        int year,
        String session,
        String subjectName,
        String subjectCode,
        String qNum,
        Integer preMarks,
        String rawBody,
        boolean isOr,
        String orGroupId,
        TextNormalizer normalizer,
        int paperIdx,
        int seq
    ) {
        String text = rawBody == null ? "" : rawBody.replaceAll("\\s+", " ").trim();
        text = SECTION_INSTRUCTION_PREFIX.matcher(text).replaceFirst("").trim();
        if (text.length() < 12 || isBoilerplateHeader(text)) return;

        int marks = preMarks != null ? preMarks : 5;
        boolean explicitMarksFound = preMarks != null;

        Matcher m = EXPLICIT_MARKS_PATTERN.matcher(text);
        if (m.find()) {
            Integer extracted = extractCapturedMarks(m);
            if (extracted != null) {
                marks = extracted;
                explicitMarksFound = true;
            }
            text = text.substring(0, m.start()).trim();
        } else {
            Matcher tableNums = TRAILING_TABLE_NUMBERS.matcher(text);
            if (tableNums.find()) {
                try {
                    int parsed = Integer.parseInt(tableNums.group(1));
                    if (parsed >= 1 && parsed <= 25) {
                        marks = parsed;
                        explicitMarksFound = true;
                    }
                } catch (NumberFormatException ignored) {}
                text = text.substring(0, tableNums.start()).trim();
            }
        }

        // Strip trailing standalone marks/grid digits at end of question ("suitable example 5" -> marks=5)
        text = text.replaceFirst("\\s+(?:\\d{1,2}|I)\\s*marks\\s*$", "").trim();
        Matcher bareTailMarks = Pattern.compile("^(.*?[A-Za-z.)?])\\s+(\\d{1,2})$").matcher(text);
        if (!explicitMarksFound && bareTailMarks.matches()) {
            try {
                int parsed = Integer.parseInt(bareTailMarks.group(2));
                if (parsed >= 1 && parsed <= 25 && bareTailMarks.group(1).length() >= 18) {
                    marks = parsed;
                    explicitMarksFound = true;
                    text = bareTailMarks.group(1).trim();
                }
            } catch (NumberFormatException ignored) {}
        }
        // Clean mid-sentence single-digit grid leak like "Method 5 Overriding" or "superclass 5 implementation"
        text = text.replaceAll("(?<=\\b[A-Za-z]{4,20})\\s+[3456]\\s+(?=(?:Overriding|implementation|of|in|with|using)\\b)", " ");
        text = text.replaceAll("\\s+", " ").trim();
        if (text.length() < 12 || isBoilerplateHeader(text)) return;

        List<String> contentTokens = normalizer.extractContentTokens(text);
        String cleanStem = String.join(" ", contentTokens);
        if (cleanStem.isBlank()) return;

        String qType = classifyQuestionType(text);
        String qIntent = normalizer.classifyIntent(text);
        String id = "P" + paperIdx + "-Q" + seq;
        String finalQNum = (qNum == null || qNum.isBlank()) ? "Q" + seq : qNum;

        double confidence = computeExtractionConfidence(text, contentTokens.size(), explicitMarksFound);

        ParsedQuestion pq = new ParsedQuestion(id, paperLabel, year, finalQNum, marks, text, cleanStem, isOr, qType);
        pq.setPaperId(paperId);
        pq.setSourceDocument(sourceDocument);
        pq.setPageNumber(pageNumber);
        pq.setSession(session);
        pq.setSubjectName(subjectName);
        pq.setSubjectCode(subjectCode);
        pq.setOrGroupId(orGroupId);
        pq.setQuestionIntent(qIntent);
        pq.setExtractionConfidence(confidence);
        out.add(pq);
    }

    private double computeExtractionConfidence(String text, int contentTokenCount, boolean explicitMarksFound) {
        double score = 0.55;
        if (contentTokenCount >= 3) score += 0.15;
        if (text.length() >= 25 && text.length() <= 450) score += 0.12;
        if (explicitMarksFound) score += 0.10;
        if (text.endsWith("?") || text.endsWith(".")) score += 0.05;
        // Penalize leftover OCR garbage
        if (text.contains("\uFFFD") || text.matches(".*\\b[bcdfghjklmnpqrstvwxyz]{5,}\\b.*")) {
            score -= 0.25;
        }
        return Math.round(Math.max(0.1, Math.min(0.99, score)) * 100.0) / 100.0;
    }

    private Integer extractCapturedMarks(Matcher m) {
        for (int g = 1; g <= 3; g++) {
            String numStr = m.group(g);
            if (numStr != null) {
                try {
                    int parsed = Integer.parseInt(numStr);
                    if (parsed >= 1 && parsed <= 30) return parsed;
                } catch (NumberFormatException ignored) {}
            }
        }
        return null;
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
