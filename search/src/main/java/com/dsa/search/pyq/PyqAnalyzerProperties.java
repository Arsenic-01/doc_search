package com.dsa.search.pyq;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Externalized configuration for PYQ parsing, clustering, syllabus alignment,
 * evidence-based ranking weights, and OCR quality thresholds.
 */
@Component
@ConfigurationProperties(prefix = "indexly.pyq")
public class PyqAnalyzerProperties {

    // OCR & extraction thresholds
    private int minNativeAlnumPerPage = 35;
    private float ocrRenderDpi = 300f;
    private double minOcrQualityScore = 0.45;
    private double lowExtractionConfidenceThreshold = 0.50;

    // Duplicate paper & question thresholds
    private double nearDuplicatePaperJaccardThreshold = 0.88;
    private double sameSessionDuplicateQuestionThreshold = 0.82;

    // Question clustering & DSU cohesion safeguards
    private double crossPaperClusterThreshold = 0.42;
    private double samePaperClusterThreshold = 0.82;
    private double minClusterCohesion = 0.32;

    // Syllabus alignment thresholds
    private double confirmedSyllabusThreshold = 0.42;
    private double probableSyllabusThreshold = 0.26;
    private double ambiguousSyllabusThreshold = 0.16;
    private double secondaryTopicThreshold = 0.30;

    // Subject matching & PYQ validation thresholds
    private double subjectAcceptanceThreshold = 0.35;
    private double subjectAmbiguityMargin = 0.10;

    // Calibrated practice priority weights (normalized into 0..100)
    private double weightUniqueFrequency = 34.0;
    private double weightMarks = 18.0;
    private double weightRecencyConsistency = 14.0;
    private double weightSyllabusAlignment = 14.0;
    private double weightCohesionAndExtraction = 8.0;
    private double weightProfEmphasis = 12.0;

    // Optional opt-in LLM refiner (disabled by default to preserve zero-LLM DSA mode)
    private boolean llmEnabled = false;
    private String llmProvider = "gemini"; // gemini | openai | ollama
    private String llmApiKey = "";
    private String llmModel = "gemini-2.5-flash";
    private String llmEndpoint = "";

    public int getMinNativeAlnumPerPage() { return minNativeAlnumPerPage; }
    public void setMinNativeAlnumPerPage(int minNativeAlnumPerPage) { this.minNativeAlnumPerPage = minNativeAlnumPerPage; }

    public float getOcrRenderDpi() { return ocrRenderDpi; }
    public void setOcrRenderDpi(float ocrRenderDpi) { this.ocrRenderDpi = ocrRenderDpi; }

    public double getMinOcrQualityScore() { return minOcrQualityScore; }
    public void setMinOcrQualityScore(double minOcrQualityScore) { this.minOcrQualityScore = minOcrQualityScore; }

    public double getLowExtractionConfidenceThreshold() { return lowExtractionConfidenceThreshold; }
    public void setLowExtractionConfidenceThreshold(double lowExtractionConfidenceThreshold) {
        this.lowExtractionConfidenceThreshold = lowExtractionConfidenceThreshold;
    }

    public double getNearDuplicatePaperJaccardThreshold() { return nearDuplicatePaperJaccardThreshold; }
    public void setNearDuplicatePaperJaccardThreshold(double nearDuplicatePaperJaccardThreshold) {
        this.nearDuplicatePaperJaccardThreshold = nearDuplicatePaperJaccardThreshold;
    }

    public double getSameSessionDuplicateQuestionThreshold() { return sameSessionDuplicateQuestionThreshold; }
    public void setSameSessionDuplicateQuestionThreshold(double sameSessionDuplicateQuestionThreshold) {
        this.sameSessionDuplicateQuestionThreshold = sameSessionDuplicateQuestionThreshold;
    }

    public double getCrossPaperClusterThreshold() { return crossPaperClusterThreshold; }
    public void setCrossPaperClusterThreshold(double crossPaperClusterThreshold) {
        this.crossPaperClusterThreshold = crossPaperClusterThreshold;
    }

    public double getSamePaperClusterThreshold() { return samePaperClusterThreshold; }
    public void setSamePaperClusterThreshold(double samePaperClusterThreshold) {
        this.samePaperClusterThreshold = samePaperClusterThreshold;
    }

    public double getMinClusterCohesion() { return minClusterCohesion; }
    public void setMinClusterCohesion(double minClusterCohesion) { this.minClusterCohesion = minClusterCohesion; }

    public double getConfirmedSyllabusThreshold() { return confirmedSyllabusThreshold; }
    public void setConfirmedSyllabusThreshold(double confirmedSyllabusThreshold) {
        this.confirmedSyllabusThreshold = confirmedSyllabusThreshold;
    }

    public double getProbableSyllabusThreshold() { return probableSyllabusThreshold; }
    public void setProbableSyllabusThreshold(double probableSyllabusThreshold) {
        this.probableSyllabusThreshold = probableSyllabusThreshold;
    }

    public double getAmbiguousSyllabusThreshold() { return ambiguousSyllabusThreshold; }
    public void setAmbiguousSyllabusThreshold(double ambiguousSyllabusThreshold) {
        this.ambiguousSyllabusThreshold = ambiguousSyllabusThreshold;
    }

    public double getSecondaryTopicThreshold() { return secondaryTopicThreshold; }
    public void setSecondaryTopicThreshold(double secondaryTopicThreshold) {
        this.secondaryTopicThreshold = secondaryTopicThreshold;
    }

    public double getSubjectAcceptanceThreshold() { return subjectAcceptanceThreshold; }
    public void setSubjectAcceptanceThreshold(double subjectAcceptanceThreshold) {
        this.subjectAcceptanceThreshold = subjectAcceptanceThreshold;
    }

    public double getSubjectAmbiguityMargin() { return subjectAmbiguityMargin; }
    public void setSubjectAmbiguityMargin(double subjectAmbiguityMargin) {
        this.subjectAmbiguityMargin = subjectAmbiguityMargin;
    }

    public double getWeightUniqueFrequency() { return weightUniqueFrequency; }
    public void setWeightUniqueFrequency(double weightUniqueFrequency) { this.weightUniqueFrequency = weightUniqueFrequency; }

    public double getWeightMarks() { return weightMarks; }
    public void setWeightMarks(double weightMarks) { this.weightMarks = weightMarks; }

    public double getWeightRecencyConsistency() { return weightRecencyConsistency; }
    public void setWeightRecencyConsistency(double weightRecencyConsistency) {
        this.weightRecencyConsistency = weightRecencyConsistency;
    }

    public double getWeightSyllabusAlignment() { return weightSyllabusAlignment; }
    public void setWeightSyllabusAlignment(double weightSyllabusAlignment) {
        this.weightSyllabusAlignment = weightSyllabusAlignment;
    }

    public double getWeightCohesionAndExtraction() { return weightCohesionAndExtraction; }
    public void setWeightCohesionAndExtraction(double weightCohesionAndExtraction) {
        this.weightCohesionAndExtraction = weightCohesionAndExtraction;
    }

    public double getWeightProfEmphasis() { return weightProfEmphasis; }
    public void setWeightProfEmphasis(double weightProfEmphasis) { this.weightProfEmphasis = weightProfEmphasis; }

    public boolean isLlmEnabled() { return llmEnabled; }
    public void setLlmEnabled(boolean llmEnabled) { this.llmEnabled = llmEnabled; }

    public String getLlmProvider() { return llmProvider; }
    public void setLlmProvider(String llmProvider) { this.llmProvider = llmProvider; }

    public String getLlmApiKey() { return llmApiKey; }
    public void setLlmApiKey(String llmApiKey) { this.llmApiKey = llmApiKey; }

    public String getLlmModel() { return llmModel; }
    public void setLlmModel(String llmModel) { this.llmModel = llmModel; }

    public String getLlmEndpoint() { return llmEndpoint; }
    public void setLlmEndpoint(String llmEndpoint) { this.llmEndpoint = llmEndpoint; }
}
