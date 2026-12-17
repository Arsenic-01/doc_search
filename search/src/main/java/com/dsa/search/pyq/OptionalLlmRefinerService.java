package com.dsa.search.pyq;

import com.dsa.search.core.ds.TextNormalizer;
import com.dsa.search.pyq.PyqModels.AnalyzePyqRequest;
import com.dsa.search.pyq.PyqModels.ParsedQuestion;
import com.dsa.search.pyq.PyqModels.QuestionCluster;
import com.dsa.search.pyq.PyqModels.SyllabusTopic;
import com.dsa.search.pyq.PyqModels.UnitAnalysis;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Optional, opt-in LLM refiner layered on top of Indexly's deterministic DSA pipeline.
 * Disabled by default unless explicitly requested or configured. Never invents historical years/marks.
 */
@Service
public class OptionalLlmRefinerService {

    public static class LlmConfig {
        final boolean active;
        final String provider; // gemini | openai | ollama
        final String apiKey;
        final String model;
        final String endpoint;

        LlmConfig(boolean active, String provider, String apiKey, String model, String endpoint) {
            this.active = active;
            this.provider = provider;
            this.apiKey = apiKey;
            this.model = model;
            this.endpoint = endpoint;
        }
    }

    private static final JsonMapper JSON = JsonMapper.shared();
    private final HttpClient http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(6))
        .build();

    public LlmConfig resolveConfig(AnalyzePyqRequest req, PyqAnalyzerProperties props) {
        boolean requested = (req != null && Boolean.TRUE.equals(req.getUseLlmAssist()))
            || (props != null && props.isLlmEnabled());
        if (!requested) {
            return new LlmConfig(false, "none", "", "", "");
        }

        String provider = nonEmpty(req != null ? req.getLlmProvider() : null,
            props != null ? props.getLlmProvider() : "gemini").toLowerCase(Locale.ROOT);

        String key = nonEmpty(req != null ? req.getLlmApiKey() : null,
            props != null ? props.getLlmApiKey() : null);
        if (key.isEmpty()) {
            key = nonEmpty(System.getenv("INDEXLY_LLM_API_KEY"),
                "openai".equals(provider) ? System.getenv("OPENAI_API_KEY") : System.getenv("GEMINI_API_KEY"));
        }

        String model = nonEmpty(req != null ? req.getLlmModel() : null,
            props != null ? props.getLlmModel() : null);
        if (model.isEmpty()) {
            model = switch (provider) {
                case "openai" -> "gpt-4o-mini";
                case "ollama" -> "qwen2.5:7b";
                default -> "gemini-2.5-flash";
            };
        }

        String endpoint = nonEmpty(req != null ? req.getLlmEndpoint() : null,
            props != null ? props.getLlmEndpoint() : null);
        if (endpoint.isEmpty() && "ollama".equals(provider)) {
            endpoint = "http://localhost:11434/api/chat";
        } else if (endpoint.isEmpty() && "openai".equals(provider)) {
            endpoint = "https://api.openai.com/v1/chat/completions";
        }

        boolean hasCredentials = "ollama".equals(provider) ? !endpoint.isBlank() : !key.isBlank();
        return new LlmConfig(hasCredentials, provider, key, model, endpoint);
    }

    /**
     * Repairs noisy OCR question text and filters residual instructions/headers using an opt-in LLM,
     * while preserving exact authentic paper metadata (paperId, label, year, session).
     */
    public List<ParsedQuestion> refineQuestionsIfEnabled(
        String subjectName,
        List<SyllabusTopic> syllabusTopics,
        List<ParsedQuestion> rawQuestions,
        TextNormalizer normalizer,
        LlmConfig cfg,
        List<String> warnings
    ) {
        if (!cfg.active || rawQuestions == null || rawQuestions.isEmpty()) {
            return rawQuestions;
        }

        try {
            Map<String, ParsedQuestion> byId = new HashMap<>();
            List<Map<String, Object>> items = new ArrayList<>();
            for (ParsedQuestion q : rawQuestions) {
                byId.put(q.getId(), q);
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", q.getId());
                row.put("qNum", q.getQuestionNumber());
                row.put("marks", q.getMarks());
                row.put("text", q.getRawText());
                items.add(row);
            }

            List<String> unitTitles = syllabusTopics.stream()
                .map(SyllabusTopic::getUnitName)
                .distinct()
                .limit(10)
                .toList();

            String prompt = "You are cleaning OCR-extracted exam questions for the university subject '" + subjectName + "'.\n"
                + "Valid syllabus units: " + unitTitles + "\n\n"
                + "Input extracted rows JSON:\n" + JSON.writeValueAsString(items) + "\n\n"
                + "Return ONLY a JSON array of objects, one or more per valid question:\n"
                + "[{\"sourceId\":\"<id>\",\"keep\":true|false,\"questionNumber\":\"<Q1/1a>\",\"marks\":<int>,\"cleanText\":\"<repaired question>\"}]\n"
                + "Rules:\n"
                + "1. Set keep=false for exam instructions (e.g. 'Solve any two', 'out of three questions'), table headers ('Q.No CO BT Level Max marks'), or non-question headers.\n"
                + "2. Fix OCR artifacts (e.g. Arrays.sortO -> Arrays.sort(), remove stray column numbers injected mid-sentence like 'Method 5 Overriding' -> 'Method Overriding' with marks=5).\n"
                + "3. Split merged questions into separate array items sharing the same sourceId.\n"
                + "4. Never invent topics or rewrite valid meaning; keep exact exam wording cleaned.";

            String rawReply = callProvider(cfg, prompt);
            String jsonArray = extractJsonArray(rawReply);
            if (jsonArray == null) return rawQuestions;

            JsonNode arr = JSON.readTree(jsonArray);
            if (!arr.isArray() || arr.isEmpty()) return rawQuestions;

            List<ParsedQuestion> refined = new ArrayList<>();
            int splitSeq = 1;
            for (JsonNode node : arr) {
                boolean keep = !node.has("keep") || node.get("keep").asBoolean(true);
                if (!keep) continue;

                String sourceId = node.path("sourceId").asString("");
                ParsedQuestion orig = byId.get(sourceId);
                if (orig == null) continue;

                String cleanText = node.path("cleanText").asString("").trim();
                if (cleanText.length() < 12) continue;

                int marks = node.path("marks").asInt(orig.getMarks());
                if (marks < 1 || marks > 30) marks = orig.getMarks();

                String qNum = node.path("questionNumber").asString(orig.getQuestionNumber());
                List<String> tokens = normalizer.extractContentTokens(cleanText);
                String stem = String.join(" ", tokens);
                if (stem.isBlank()) continue;

                ParsedQuestion updated = new ParsedQuestion(
                    orig.getId() + "-R" + (splitSeq++),
                    orig.getPaperLabel(),
                    orig.getYear(),
                    qNum,
                    marks,
                    cleanText,
                    stem,
                    orig.isOrOption(),
                    orig.getQuestionType()
                );
                updated.setPaperId(orig.getPaperId());
                updated.setSourceDocument(orig.getSourceDocument());
                updated.setPageNumber(orig.getPageNumber());
                updated.setSession(orig.getSession());
                updated.setSubjectName(orig.getSubjectName());
                updated.setSubjectCode(orig.getSubjectCode());
                updated.setOrGroupId(orig.getOrGroupId());
                updated.setQuestionIntent(normalizer.classifyIntent(cleanText));
                updated.setExtractionConfidence(Math.max(orig.getExtractionConfidence(), 0.90));
                refined.add(updated);
            }

            return refined.isEmpty() ? rawQuestions : refined;
        } catch (Exception e) {
            if (warnings != null) {
                warnings.add("Optional LLM question cleaner skipped (" + e.getClass().getSimpleName() + "); deterministic DSA extraction used.");
            }
            return rawQuestions;
        }
    }

    /**
     * Produces a concise grounded exam-strategy summary strictly from the DSA-ranked clusters & unit gaps.
     */
    public String summarizeGroundedPrediction(
        String subjectName,
        int acceptedPaperCount,
        List<QuestionCluster> topClusters,
        List<UnitAnalysis> units,
        LlmConfig cfg
    ) {
        if (!cfg.active || (topClusters.isEmpty() && units.isEmpty())) {
            return null;
        }
        try {
            List<String> topLines = topClusters.stream()
                .limit(6)
                .map(c -> "- [" + c.getMatchedUnit() + " | " + c.getPriorityScore() + "/100 | "
                    + c.getRepeatCount() + " exam(s), avg " + c.getAverageMarks() + "M] " + c.getCanonicalQuestion())
                .toList();
            List<String> unitLines = units.stream()
                .map(u -> "- " + u.getUnitName() + ": weight=" + u.getWeightagePercent()
                    + "%, band=" + u.getLikelihoodBand() + ", covered=" + u.getCoveredTopicCount() + "/" + u.getTopicCount())
                .toList();

            String prompt = "Based ONLY on the verified DSA analysis for '" + subjectName + "' (" + acceptedPaperCount
                + " accepted exam paper(s)):\nTop Question Clusters:\n" + String.join("\n", topLines)
                + "\nUnit Breakdown:\n" + String.join("\n", unitLines)
                + "\nWrite 3 concise, honest bullet points on: (1) highest-likelihood exam focus areas, "
                + "(2) untested syllabus gaps worth preparing, and (3) confidence caveat if only 1-2 papers were supplied. "
                + "Do NOT invent past exam years or claim certainty.";

            return callProvider(cfg, prompt);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String callProvider(LlmConfig cfg, String prompt) throws Exception {
        String body;
        String url;
        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder().timeout(Duration.ofSeconds(25));

        if ("ollama".equals(cfg.provider)) {
            url = cfg.endpoint;
            Map<String, Object> payload = Map.of(
                "model", cfg.model,
                "stream", false,
                "messages", List.of(Map.of("role", "user", "content", prompt))
            );
            body = JSON.writeValueAsString(payload);
            reqBuilder.header("Content-Type", "application/json");
        } else if ("openai".equals(cfg.provider)) {
            url = cfg.endpoint;
            Map<String, Object> payload = Map.of(
                "model", cfg.model,
                "temperature", 0.1,
                "messages", List.of(Map.of("role", "user", "content", prompt))
            );
            body = JSON.writeValueAsString(payload);
            reqBuilder.header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + cfg.apiKey);
        } else {
            // Gemini REST generateContent
            url = "https://generativelanguage.googleapis.com/v1beta/models/" + cfg.model + ":generateContent?key=" + cfg.apiKey;
            Map<String, Object> payload = Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
                "generationConfig", Map.of("temperature", 0.1)
            );
            body = JSON.writeValueAsString(payload);
            reqBuilder.header("Content-Type", "application/json");
        }

        HttpRequest httpReq = reqBuilder.uri(URI.create(url))
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
        HttpResponse<String> resp = http.send(httpReq, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException("LLM HTTP " + resp.statusCode());
        }

        JsonNode root = JSON.readTree(resp.body());
        if ("ollama".equals(cfg.provider)) {
            return root.path("message").path("content").asString("");
        } else if ("openai".equals(cfg.provider)) {
            return root.path("choices").path(0).path("message").path("content").asString("");
        }
        return root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asString("");
    }

    private String extractJsonArray(String text) {
        if (text == null || text.isBlank()) return null;
        int start = text.indexOf('[');
        int end = text.lastIndexOf(']');
        if (start >= 0 && end > start) {
            return text.substring(start, end + 1);
        }
        return null;
    }

    private static String nonEmpty(String primary, String fallback) {
        if (primary != null && !primary.isBlank()) return primary.trim();
        return fallback != null ? fallback.trim() : "";
    }
}
