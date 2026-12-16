package com.dsa.search.pyq;

import com.dsa.search.core.SearchResult;
import java.util.List;

public class PyqModels {

    public static class PyqPaperInput {
        private String paperLabel;
        private Integer year;
        private String rawText;

        public PyqPaperInput() {}

        public PyqPaperInput(String paperLabel, Integer year, String rawText) {
            this.paperLabel = paperLabel;
            this.year = year;
            this.rawText = rawText;
        }

        public String getPaperLabel() { return paperLabel; }
        public void setPaperLabel(String paperLabel) { this.paperLabel = paperLabel; }
        public Integer getYear() { return year; }
        public void setYear(Integer year) { this.year = year; }
        public String getRawText() { return rawText; }
        public void setRawText(String rawText) { this.rawText = rawText; }
    }

    public static class AnalyzePyqRequest {
        private String subject;
        private String syllabusText;
        private List<PyqPaperInput> papers;
        private String profNotes;
        private Integer topK;

        public AnalyzePyqRequest() {}

        public String getSubject() { return subject; }
        public void setSubject(String subject) { this.subject = subject; }
        public String getSyllabusText() { return syllabusText; }
        public void setSyllabusText(String syllabusText) { this.syllabusText = syllabusText; }
        public List<PyqPaperInput> getPapers() { return papers; }
        public void setPapers(List<PyqPaperInput> papers) { this.papers = papers; }
        public String getProfNotes() { return profNotes; }
        public void setProfNotes(String profNotes) { this.profNotes = profNotes; }
        public Integer getTopK() { return topK; }
        public void setTopK(Integer topK) { this.topK = topK; }
    }

    public static class SyllabusTopic {
        private String id;
        private String unitName;
        private String topicName;
        private String rawLine;
        private String profStatus; // NORMAL, BOOSTED, MODIFIED, EXCLUDED
        private String profReason;
        private int matchedQuestionCount;
        private int totalMarksSeen;
        private String coverageStatus; // HIGH_YIELD, COVERED, DUE_GAP, EXCLUDED

        public SyllabusTopic(String id, String unitName, String topicName, String rawLine) {
            this.id = id;
            this.unitName = unitName;
            this.topicName = topicName;
            this.rawLine = rawLine;
            this.profStatus = "NORMAL";
            this.coverageStatus = "DUE_GAP";
        }

        public String getId() { return id; }
        public String getUnitName() { return unitName; }
        public String getTopicName() { return topicName; }
        public String getRawLine() { return rawLine; }
        public String getProfStatus() { return profStatus; }
        public void setProfStatus(String profStatus) { this.profStatus = profStatus; }
        public String getProfReason() { return profReason; }
        public void setProfReason(String profReason) { this.profReason = profReason; }
        public int getMatchedQuestionCount() { return matchedQuestionCount; }
        public void setMatchedQuestionCount(int matchedQuestionCount) { this.matchedQuestionCount = matchedQuestionCount; }
        public int getTotalMarksSeen() { return totalMarksSeen; }
        public void setTotalMarksSeen(int totalMarksSeen) { this.totalMarksSeen = totalMarksSeen; }
        public String getCoverageStatus() { return coverageStatus; }
        public void setCoverageStatus(String coverageStatus) { this.coverageStatus = coverageStatus; }
    }

    public static class ParsedQuestion {
        private String id;
        private String paperLabel;
        private int year;
        private String questionNumber;
        private int marks;
        private String rawText;
        private String cleanStem;
        private boolean orOption;
        private String questionType;

        public ParsedQuestion(
            String id,
            String paperLabel,
            int year,
            String questionNumber,
            int marks,
            String rawText,
            String cleanStem,
            boolean orOption,
            String questionType
        ) {
            this.id = id;
            this.paperLabel = paperLabel;
            this.year = year;
            this.questionNumber = questionNumber;
            this.marks = marks;
            this.rawText = rawText;
            this.cleanStem = cleanStem;
            this.orOption = orOption;
            this.questionType = questionType;
        }

        public String getId() { return id; }
        public String getPaperLabel() { return paperLabel; }
        public int getYear() { return year; }
        public String getQuestionNumber() { return questionNumber; }
        public int getMarks() { return marks; }
        public String getRawText() { return rawText; }
        public String getCleanStem() { return cleanStem; }
        public boolean isOrOption() { return orOption; }
        public String getQuestionType() { return questionType; }
    }

    public static class ScoreBreakdown {
        private final double repeatScore;
        private final double marksScore;
        private final double recencyScore;
        private final double syllabusScore;
        private final double profBoostScore;

        public ScoreBreakdown(
            double repeatScore,
            double marksScore,
            double recencyScore,
            double syllabusScore,
            double profBoostScore
        ) {
            this.repeatScore = repeatScore;
            this.marksScore = marksScore;
            this.recencyScore = recencyScore;
            this.syllabusScore = syllabusScore;
            this.profBoostScore = profBoostScore;
        }

        public double getRepeatScore() { return repeatScore; }
        public double getMarksScore() { return marksScore; }
        public double getRecencyScore() { return recencyScore; }
        public double getSyllabusScore() { return syllabusScore; }
        public double getProfBoostScore() { return profBoostScore; }
    }

    public static class QuestionCluster {
        private String clusterId;
        private int rank;
        private String canonicalQuestion;
        private String questionType;
        private String priorityTier; // MUST_PRACTICE, HIGH_YIELD, TRENDING, PROF_FOCUS, SYLLABUS_GAP, EXCLUDED
        private double priorityScore;
        private int repeatCount;
        private List<Integer> distinctYears;
        private double averageMarks;
        private int totalMarks;
        private String matchedUnit;
        private String matchedTopic;
        private double syllabusConfidence;
        private boolean profAdjusted;
        private String profAdjustmentNote;
        private String recommendationReason;
        private List<ParsedQuestion> variations;
        private ScoreBreakdown scoreBreakdown;
        private List<SearchResult> textbookReferences;

        public String getClusterId() { return clusterId; }
        public void setClusterId(String clusterId) { this.clusterId = clusterId; }
        public int getRank() { return rank; }
        public void setRank(int rank) { this.rank = rank; }
        public String getCanonicalQuestion() { return canonicalQuestion; }
        public void setCanonicalQuestion(String canonicalQuestion) { this.canonicalQuestion = canonicalQuestion; }
        public String getQuestionType() { return questionType; }
        public void setQuestionType(String questionType) { this.questionType = questionType; }
        public String getPriorityTier() { return priorityTier; }
        public void setPriorityTier(String priorityTier) { this.priorityTier = priorityTier; }
        public double getPriorityScore() { return priorityScore; }
        public void setPriorityScore(double priorityScore) { this.priorityScore = priorityScore; }
        public int getRepeatCount() { return repeatCount; }
        public void setRepeatCount(int repeatCount) { this.repeatCount = repeatCount; }
        public List<Integer> getDistinctYears() { return distinctYears; }
        public void setDistinctYears(List<Integer> distinctYears) { this.distinctYears = distinctYears; }
        public double getAverageMarks() { return averageMarks; }
        public void setAverageMarks(double averageMarks) { this.averageMarks = averageMarks; }
        public int getTotalMarks() { return totalMarks; }
        public void setTotalMarks(int totalMarks) { this.totalMarks = totalMarks; }
        public String getMatchedUnit() { return matchedUnit; }
        public void setMatchedUnit(String matchedUnit) { this.matchedUnit = matchedUnit; }
        public String getMatchedTopic() { return matchedTopic; }
        public void setMatchedTopic(String matchedTopic) { this.matchedTopic = matchedTopic; }
        public double getSyllabusConfidence() { return syllabusConfidence; }
        public void setSyllabusConfidence(double syllabusConfidence) { this.syllabusConfidence = syllabusConfidence; }
        public boolean isProfAdjusted() { return profAdjusted; }
        public void setProfAdjusted(boolean profAdjusted) { this.profAdjusted = profAdjusted; }
        public String getProfAdjustmentNote() { return profAdjustmentNote; }
        public void setProfAdjustmentNote(String profAdjustmentNote) { this.profAdjustmentNote = profAdjustmentNote; }
        public String getRecommendationReason() { return recommendationReason; }
        public void setRecommendationReason(String recommendationReason) { this.recommendationReason = recommendationReason; }
        public List<ParsedQuestion> getVariations() { return variations; }
        public void setVariations(List<ParsedQuestion> variations) { this.variations = variations; }
        public ScoreBreakdown getScoreBreakdown() { return scoreBreakdown; }
        public void setScoreBreakdown(ScoreBreakdown scoreBreakdown) { this.scoreBreakdown = scoreBreakdown; }
        public List<SearchResult> getTextbookReferences() { return textbookReferences; }
        public void setTextbookReferences(List<SearchResult> textbookReferences) { this.textbookReferences = textbookReferences; }
    }

    public static class UnitAnalysis {
        private String unitName;
        private int topicCount;
        private int coveredTopicCount;
        private int questionCount;
        private int totalMarks;
        private double weightagePercent;
        private List<SyllabusTopic> topics;

        public UnitAnalysis(
            String unitName,
            int topicCount,
            int coveredTopicCount,
            int questionCount,
            int totalMarks,
            double weightagePercent,
            List<SyllabusTopic> topics
        ) {
            this.unitName = unitName;
            this.topicCount = topicCount;
            this.coveredTopicCount = coveredTopicCount;
            this.questionCount = questionCount;
            this.totalMarks = totalMarks;
            this.weightagePercent = weightagePercent;
            this.topics = topics;
        }

        public String getUnitName() { return unitName; }
        public int getTopicCount() { return topicCount; }
        public int getCoveredTopicCount() { return coveredTopicCount; }
        public int getQuestionCount() { return questionCount; }
        public int getTotalMarks() { return totalMarks; }
        public double getWeightagePercent() { return weightagePercent; }
        public List<SyllabusTopic> getTopics() { return topics; }
    }

    public static class ProfDirectiveSummary {
        private String rawLine;
        private String directiveType; // BOOST, EXCLUDE, MODIFIED, STYLE_PREFERENCE
        private String targetConcept;
        private List<String> matchedTopics;
        private int affectedQuestionCount;

        public ProfDirectiveSummary(
            String rawLine,
            String directiveType,
            String targetConcept,
            List<String> matchedTopics,
            int affectedQuestionCount
        ) {
            this.rawLine = rawLine;
            this.directiveType = directiveType;
            this.targetConcept = targetConcept;
            this.matchedTopics = matchedTopics;
            this.affectedQuestionCount = affectedQuestionCount;
        }

        public String getRawLine() { return rawLine; }
        public String getDirectiveType() { return directiveType; }
        public String getTargetConcept() { return targetConcept; }
        public List<String> getMatchedTopics() { return matchedTopics; }
        public int getAffectedQuestionCount() { return affectedQuestionCount; }
    }

    public static class PyqDsaTelemetry {
        private int totalPapers;
        private int totalParsedQuestions;
        private int totalSyllabusTopics;
        private int clusterCount;
        private int dsuUnionOperations;
        private int similarityEdges;
        private int tfidfVocabularySize;
        private int trieNodeCount;
        private long analysisTimeMs;

        public PyqDsaTelemetry(
            int totalPapers,
            int totalParsedQuestions,
            int totalSyllabusTopics,
            int clusterCount,
            int dsuUnionOperations,
            int similarityEdges,
            int tfidfVocabularySize,
            int trieNodeCount,
            long analysisTimeMs
        ) {
            this.totalPapers = totalPapers;
            this.totalParsedQuestions = totalParsedQuestions;
            this.totalSyllabusTopics = totalSyllabusTopics;
            this.clusterCount = clusterCount;
            this.dsuUnionOperations = dsuUnionOperations;
            this.similarityEdges = similarityEdges;
            this.tfidfVocabularySize = tfidfVocabularySize;
            this.trieNodeCount = trieNodeCount;
            this.analysisTimeMs = analysisTimeMs;
        }

        public int getTotalPapers() { return totalPapers; }
        public int getTotalParsedQuestions() { return totalParsedQuestions; }
        public int getTotalSyllabusTopics() { return totalSyllabusTopics; }
        public int getClusterCount() { return clusterCount; }
        public int getDsuUnionOperations() { return dsuUnionOperations; }
        public int getSimilarityEdges() { return similarityEdges; }
        public int getTfidfVocabularySize() { return tfidfVocabularySize; }
        public int getTrieNodeCount() { return trieNodeCount; }
        public long getAnalysisTimeMs() { return analysisTimeMs; }
    }

    public static class AnalyzePyqResponse {
        private String subject;
        private double syllabusCoveragePercent;
        private int mustPracticeCount;
        private List<QuestionCluster> recommendedQuestions;
        private List<QuestionCluster> gapPracticePrompts;
        private List<QuestionCluster> excludedQuestions;
        private List<UnitAnalysis> unitBreakdown;
        private List<ProfDirectiveSummary> profDirectives;
        private PyqDsaTelemetry dsaTelemetry;

        public String getSubject() { return subject; }
        public void setSubject(String subject) { this.subject = subject; }
        public double getSyllabusCoveragePercent() { return syllabusCoveragePercent; }
        public void setSyllabusCoveragePercent(double syllabusCoveragePercent) { this.syllabusCoveragePercent = syllabusCoveragePercent; }
        public int getMustPracticeCount() { return mustPracticeCount; }
        public void setMustPracticeCount(int mustPracticeCount) { this.mustPracticeCount = mustPracticeCount; }
        public List<QuestionCluster> getRecommendedQuestions() { return recommendedQuestions; }
        public void setRecommendedQuestions(List<QuestionCluster> recommendedQuestions) { this.recommendedQuestions = recommendedQuestions; }
        public List<QuestionCluster> getGapPracticePrompts() { return gapPracticePrompts; }
        public void setGapPracticePrompts(List<QuestionCluster> gapPracticePrompts) { this.gapPracticePrompts = gapPracticePrompts; }
        public List<QuestionCluster> getExcludedQuestions() { return excludedQuestions; }
        public void setExcludedQuestions(List<QuestionCluster> excludedQuestions) { this.excludedQuestions = excludedQuestions; }
        public List<UnitAnalysis> getUnitBreakdown() { return unitBreakdown; }
        public void setUnitBreakdown(List<UnitAnalysis> unitBreakdown) { this.unitBreakdown = unitBreakdown; }
        public List<ProfDirectiveSummary> getProfDirectives() { return profDirectives; }
        public void setProfDirectives(List<ProfDirectiveSummary> profDirectives) { this.profDirectives = profDirectives; }
        public PyqDsaTelemetry getDsaTelemetry() { return dsaTelemetry; }
        public void setDsaTelemetry(PyqDsaTelemetry dsaTelemetry) { this.dsaTelemetry = dsaTelemetry; }
    }
}
