package com.dsa.search.pyq;

import com.dsa.search.core.InvertedIndex;
import com.dsa.search.core.ds.DisjointSetUnion;
import com.dsa.search.core.ds.TextNormalizer;
import com.dsa.search.core.ds.TfIdfVectorizer;
import com.dsa.search.core.ds.TfIdfVectorizer.SparseVector;
import com.dsa.search.core.ds.TopKHeap;
import com.dsa.search.core.ds.Trie;
import com.dsa.search.pyq.DocumentNoiseFilter.CleanedPage;
import com.dsa.search.pyq.DocumentNoiseFilter.FilterResult;
import com.dsa.search.pyq.PaperPreprocessor.ProcessedPapersResult;
import com.dsa.search.pyq.ProfNotesParser.Directive;
import com.dsa.search.pyq.PyqModels.*;
import com.dsa.search.pyq.SubjectLocator.LocateResult;
import com.dsa.search.pyq.SubjectLocator.SubjectCandidate;
import com.dsa.search.pyq.SubjectMatcher.SubjectProfile;
import com.dsa.search.service.ExtractedPage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class PyqAnalyzerService {

    private final InvertedIndex invertedIndex;
    private final PyqAnalyzerProperties properties;
    private final OptionalLlmRefinerService llmRefinerService;
    private final DocumentNoiseFilter noiseFilter = new DocumentNoiseFilter();
    private final SubjectCatalogDiscovery catalogDiscovery = new SubjectCatalogDiscovery();
    private final SubjectLocator subjectLocator = new SubjectLocator();
    private final SyllabusParser syllabusParser = new SyllabusParser();
    private final PaperPreprocessor paperPreprocessor = new PaperPreprocessor();
    private final ProfNotesParser profNotesParser = new ProfNotesParser();

    public PyqAnalyzerService(InvertedIndex invertedIndex) {
        this(invertedIndex, new PyqAnalyzerProperties(), new OptionalLlmRefinerService());
    }

    public PyqAnalyzerService(InvertedIndex invertedIndex, PyqAnalyzerProperties properties) {
        this(invertedIndex, properties, new OptionalLlmRefinerService());
    }

    @Autowired
    public PyqAnalyzerService(
        InvertedIndex invertedIndex,
        PyqAnalyzerProperties properties,
        OptionalLlmRefinerService llmRefinerService
    ) {
        this.invertedIndex = invertedIndex;
        this.properties = properties;
        this.llmRefinerService = llmRefinerService == null ? new OptionalLlmRefinerService() : llmRefinerService;
    }

    public DiscoverSubjectsResponse discoverSubjects(DiscoverSubjectsRequest request) {
        List<ExtractedPage> pages = request == null ? List.of() : request.getSyllabusPages();
        String text = request == null ? "" : (request.getSyllabusText() == null ? "" : request.getSyllabusText());
        if ((pages == null || pages.isEmpty()) && !text.isBlank()) {
            pages = List.of(new ExtractedPage(1, text, false, 1.0, 0.95, List.of()));
        }
        return discoverSubjectsFromPages(pages);
    }

    public DiscoverSubjectsResponse discoverSubjectsFromPages(List<ExtractedPage> pages) {
        if (pages == null || pages.isEmpty()) {
            return new DiscoverSubjectsResponse(0, 0, 0, List.of(), List.of("Syllabus is empty."));
        }
        FilterResult filtered = noiseFilter.filterPages(pages, true);
        SubjectCatalogDiscovery.DiscoveryResult res = catalogDiscovery.discover(filtered.getCleanedPages());
        List<CatalogSubjectDto> dtos = res.getSubjects().stream()
            .map(SubjectCatalogDiscovery.DiscoveredSubject::toDto)
            .toList();
        int detailed = (int) dtos.stream().filter(CatalogSubjectDto::isDetailedSyllabusAvailable).count();
        return new DiscoverSubjectsResponse(pages.size(), dtos.size(), detailed, dtos, res.getWarnings());
    }

    public AnalysisPreview preview(AnalyzePyqRequest request) {
        TextNormalizer normalizer = new TextNormalizer();
        PreparedContext ctx = prepareInputs(request, normalizer);
        return buildPreview(ctx);
    }

    public AnalyzePyqResponse analyze(AnalyzePyqRequest request) {
        long startNs = System.nanoTime();
        TextNormalizer normalizer = new TextNormalizer();

        int topK = request.getTopK() == null ? 15 : Math.max(5, Math.min(40, request.getTopK()));
        PreparedContext ctx = prepareInputs(request, normalizer);
        OptionalLlmRefinerService.LlmConfig llmCfg = llmRefinerService.resolveConfig(request, properties);

        List<SyllabusTopic> syllabusTopics = ctx.syllabusTopics;
        List<Directive> directives = ctx.directives;
        List<ParsedQuestion> allQuestions = new ArrayList<>(ctx.processedPapers.getAcceptedQuestions());
        if (request.getExcludedQuestionIds() != null && !request.getExcludedQuestionIds().isEmpty()) {
            Set<String> excludedIds = new HashSet<>(request.getExcludedQuestionIds());
            allQuestions.removeIf(q -> q.getId() != null && excludedIds.contains(q.getId()));
        }
        AnalysisPreview preview = buildPreview(ctx);
        if (llmCfg.active) {
            allQuestions = llmRefinerService.refineQuestionsIfEnabled(
                preview.getDetectedSubjectName(),
                syllabusTopics,
                allQuestions,
                normalizer,
                llmCfg,
                ctx.warnings
            );
        }

        // Determine latest year across accepted questions
        int latestYear = 2020;
        int earliestYear = 2035;
        Set<String> acceptedExamKeys = new LinkedHashSet<>();
        for (ParsedQuestion q : allQuestions) {
            if (q.getYear() > latestYear) latestYear = q.getYear();
            if (q.getYear() < earliestYear) earliestYear = q.getYear();
            acceptedExamKeys.add(q.getYear() + "|" + q.getSession() + "|" + q.getPaperId());
        }

        // Build Trie & TF-IDF vectors over questions, hierarchical syllabus topics, and prof directives
        Trie domainTrie = new Trie();
        List<List<String>> qNgrams = new ArrayList<>(allQuestions.size());
        List<Set<String>> qContentSets = new ArrayList<>(allQuestions.size());
        List<Set<String>> qPhraseSets = new ArrayList<>(allQuestions.size());

        for (ParsedQuestion q : allQuestions) {
            List<String> tokens = normalizer.extractContentTokens(q.getRawText());
            tokens.forEach(domainTrie::insert);
            qContentSets.add(new HashSet<>(tokens));
            List<String> ngrams = normalizer.extractNgramFeatures(q.getRawText());
            qNgrams.add(ngrams);
            Set<String> phrases = new HashSet<>();
            for (String ng : ngrams) {
                if (ng.contains("_")) phrases.add(ng);
            }
            qPhraseSets.add(phrases);
        }

        List<List<String>> topicNgrams = new ArrayList<>(syllabusTopics.size());
        List<Set<String>> topicContentSets = new ArrayList<>(syllabusTopics.size());
        for (SyllabusTopic t : syllabusTopics) {
            StringBuilder context = new StringBuilder(t.getUnitName()).append(' ').append(t.getTopicName());
            if (t.getParentTopic() != null) context.append(' ').append(t.getParentTopic());
            for (String sub : t.getSubtopics()) context.append(' ').append(sub);

            List<String> tokens = normalizer.extractContentTokens(
                t.getTopicName() + " " + String.join(" ", t.getSubtopics())
            );
            tokens.forEach(domainTrie::insert);
            topicContentSets.add(new HashSet<>(tokens));
            topicNgrams.add(normalizer.extractNgramFeatures(context.toString()));
        }

        List<List<String>> directiveNgrams = new ArrayList<>(directives.size());
        List<Set<String>> directiveContentSets = new ArrayList<>(directives.size());
        for (Directive d : directives) {
            List<String> tokens = normalizer.extractContentTokens(d.getTargetConcept());
            directiveContentSets.add(new HashSet<>(tokens));
            directiveNgrams.add(normalizer.extractNgramFeatures(d.getTargetConcept()));
        }

        List<List<String>> corpus = new ArrayList<>(qNgrams.size() + topicNgrams.size() + directiveNgrams.size());
        corpus.addAll(qNgrams);
        corpus.addAll(topicNgrams);
        corpus.addAll(directiveNgrams);

        TfIdfVectorizer vectorizer = new TfIdfVectorizer(corpus);
        List<SparseVector> qVectors = qNgrams.stream().map(vectorizer::vectorize).toList();
        List<SparseVector> topicVectors = topicNgrams.stream().map(vectorizer::vectorize).toList();
        List<SparseVector> directiveVectors = directiveNgrams.stream().map(vectorizer::vectorize).toList();

        // Cohesion-guarded DSU clustering (prevents transitive chaining & intent mismatches)
        int nQ = allQuestions.size();
        double[][] simMatrix = new double[nQ][nQ];
        double[][] containmentMatrix = new double[nQ][nQ];
        boolean[][] phraseMatrix = new boolean[nQ][nQ];
        List<int[]> candidateEdges = new ArrayList<>();

        for (int i = 0; i < nQ; i++) {
            ParsedQuestion qi = allQuestions.get(i);
            boolean negI = normalizer.hasNegationOrException(qi.getRawText());
            for (int j = i + 1; j < nQ; j++) {
                ParsedQuestion qj = allQuestions.get(j);
                boolean negJ = normalizer.hasNegationOrException(qj.getRawText());

                double cosine = qVectors.get(i).cosineSimilarity(qVectors.get(j));
                double jaccard = jaccardSimilarity(qContentSets.get(i), qContentSets.get(j));
                double containment = containmentOverlap(qContentSets.get(i), qContentSets.get(j));
                boolean sharesPhrase = !Collections.disjoint(qPhraseSets.get(i), qPhraseSets.get(j));
                boolean intentOk = areIntentsCompatible(
                    qi.getQuestionIntent(), qj.getQuestionIntent(), sharesPhrase, containment
                );

                double combined = 0.48 * cosine + 0.22 * jaccard + 0.30 * containment
                    + (sharesPhrase ? 0.10 : 0.0)
                    + (qi.getQuestionIntent().equals(qj.getQuestionIntent()) ? 0.04 : 0.0);

                if (!intentOk) combined -= 0.28;
                if (negI != negJ) combined -= 0.20;
                combined = Math.max(0.0, Math.min(1.0, combined));

                simMatrix[i][j] = combined;
                simMatrix[j][i] = combined;
                containmentMatrix[i][j] = containment;
                containmentMatrix[j][i] = containment;
                phraseMatrix[i][j] = sharesPhrase;
                phraseMatrix[j][i] = sharesPhrase;

                boolean samePaper = qi.getPaperLabel().equals(qj.getPaperLabel());
                double threshold = samePaper
                    ? properties.getSamePaperClusterThreshold()
                    : properties.getCrossPaperClusterThreshold();

                if (intentOk && combined >= threshold) {
                    candidateEdges.add(new int[]{i, j});
                }
            }
        }

        // Process strongest edges first with complete-linkage cohesion guard
        candidateEdges.sort((a, b) -> Double.compare(simMatrix[b[0]][b[1]], simMatrix[a[0]][a[1]]));
        DisjointSetUnion dsu = new DisjointSetUnion(nQ);
        int cohesionRejections = 0;

        for (int[] edge : candidateEdges) {
            int u = edge[0];
            int v = edge[1];
            int rootU = dsu.find(u);
            int rootV = dsu.find(v);
            if (rootU == rootV) continue;

            if (passesClusterCohesion(dsu, rootU, rootV, allQuestions, simMatrix, containmentMatrix, phraseMatrix)) {
                dsu.union(u, v);
            } else {
                cohesionRejections++;
            }
        }

        Map<Integer, List<Integer>> rawClusters = dsu.getClusters();

        // Match professor directives to syllabus topics
        Map<Integer, List<String>> directiveMatchedTopicNames = new HashMap<>();
        for (int dIdx = 0; dIdx < directives.size(); dIdx++) {
            Directive dir = directives.get(dIdx);
            if ("STYLE_PREFERENCE".equals(dir.getType())) continue;

            for (int tIdx = 0; tIdx < syllabusTopics.size(); tIdx++) {
                SyllabusTopic topic = syllabusTopics.get(tIdx);
                double sim = computeConceptMatch(
                    directiveVectors.get(dIdx),
                    directiveContentSets.get(dIdx),
                    topicVectors.get(tIdx),
                    topicContentSets.get(tIdx),
                    dir.getTargetConcept(),
                    topic.getTopicName(),
                    topic.getSubtopics()
                );

                if (sim >= 0.26) {
                    applyDirectiveToTopic(topic, dir);
                    directiveMatchedTopicNames
                        .computeIfAbsent(dIdx, k -> new ArrayList<>())
                        .add(topic.getTopicName());
                }
            }
        }

        // Build QuestionClusters, align to syllabus hierarchy, apply prof directives, and rank
        List<QuestionCluster> activeClusters = new ArrayList<>();
        List<QuestionCluster> excludedClusters = new ArrayList<>();
        Map<Integer, Integer> directiveMatchedQuestionCount = new HashMap<>();
        int totalAcceptedPapers = Math.max(1, ctx.processedPapers.getAcceptedCount());
        boolean hasSyllabus = !syllabusTopics.isEmpty();

        int clusterSeq = 1;
        for (List<Integer> memberIndices : rawClusters.values()) {
            List<ParsedQuestion> variations = new ArrayList<>(memberIndices.size());
            Set<String> clusterTokensCounted = new HashSet<>();
            List<String> combinedClusterTokens = new ArrayList<>();
            double sumConfidence = 0.0;

            for (int idx : memberIndices) {
                ParsedQuestion pq = allQuestions.get(idx);
                variations.add(pq);
                combinedClusterTokens.addAll(qNgrams.get(idx));
                clusterTokensCounted.addAll(qContentSets.get(idx));
                sumConfidence += pq.getExtractionConfidence();
            }

            double avgExtractionConf = round2(sumConfidence / memberIndices.size());
            double cohesion = computeClusterCohesion(memberIndices, simMatrix);

            variations.sort((a, b) -> {
                int yCmp = Integer.compare(b.getYear(), a.getYear());
                return yCmp != 0 ? yCmp : a.getQuestionNumber().compareTo(b.getQuestionNumber());
            });

            ParsedQuestion canonical = selectCanonicalQuestion(variations);
            SparseVector clusterVector = vectorizer.vectorize(combinedClusterTokens);

            // Rank all syllabus topics against this cluster to support multi-topic association & explanations
            List<TopicMatch> topicMatches = new ArrayList<>();
            for (int tIdx = 0; tIdx < syllabusTopics.size(); tIdx++) {
                SyllabusTopic topic = syllabusTopics.get(tIdx);
                double sim = computeConceptMatch(
                    clusterVector,
                    clusterTokensCounted,
                    topicVectors.get(tIdx),
                    topicContentSets.get(tIdx),
                    canonical.getRawText(),
                    topic.getTopicName(),
                    topic.getSubtopics()
                );
                if (sim >= properties.getAmbiguousSyllabusThreshold()) {
                    topicMatches.add(new TopicMatch(topic, sim));
                }
            }
            topicMatches.sort(Comparator.comparingDouble((TopicMatch tm) -> tm.score).reversed());

            SyllabusTopic primaryTopic = topicMatches.isEmpty() ? null : topicMatches.get(0).topic;
            double bestTopicScore = topicMatches.isEmpty() ? 0.0 : topicMatches.get(0).score;

            List<String> secondaryTopics = new ArrayList<>();
            for (int k = 1; k < topicMatches.size() && secondaryTopics.size() < 2; k++) {
                if (topicMatches.get(k).score >= properties.getSecondaryTopicThreshold()) {
                    secondaryTopics.add(topicMatches.get(k).topic.getTopicName());
                }
            }

            // Track unique examination frequency separately from raw occurrence count
            Set<String> uniqueExamSessions = new LinkedHashSet<>();
            Set<Integer> yearsSet = new TreeSet<>(Comparator.reverseOrder());
            Set<String> sessionTags = new LinkedHashSet<>();
            int sumMarks = 0;
            for (ParsedQuestion v : variations) {
                uniqueExamSessions.add(v.getYear() + "|" + v.getSession() + "|" + v.getPaperId());
                yearsSet.add(v.getYear());
                sessionTags.add(v.getYear() + " " + v.getSession());
                sumMarks += v.getMarks();
            }

            int uniqueFrequency = Math.max(1, uniqueExamSessions.size());
            double avgMarks = (double) sumMarks / variations.size();

            if (primaryTopic != null && bestTopicScore >= properties.getProbableSyllabusThreshold()) {
                primaryTopic.setMatchedQuestionCount(primaryTopic.getMatchedQuestionCount() + uniqueFrequency);
                primaryTopic.setTotalMarksSeen(primaryTopic.getTotalMarksSeen() + sumMarks);
            }

            // Professor directives
            boolean excluded = primaryTopic != null && "EXCLUDED".equals(primaryTopic.getProfStatus());
            boolean profBoosted = primaryTopic != null
                && ("BOOSTED".equals(primaryTopic.getProfStatus()) || "MODIFIED".equals(primaryTopic.getProfStatus()));
            boolean isNewlyModified = primaryTopic != null && "MODIFIED".equals(primaryTopic.getProfStatus());
            String profNote = primaryTopic != null ? primaryTopic.getProfReason() : null;
            boolean styleMatched = false;

            for (int dIdx = 0; dIdx < directives.size(); dIdx++) {
                Directive dir = directives.get(dIdx);
                if ("STYLE_PREFERENCE".equals(dir.getType())) {
                    if (dir.getPreferredStyle() != null && dir.getPreferredStyle().equals(canonical.getQuestionType())) {
                        styleMatched = true;
                        if (profNote == null) profNote = "Matches prof style focus: " + dir.getRawLine();
                    }
                    continue;
                }

                double dSim = computeConceptMatch(
                    directiveVectors.get(dIdx),
                    directiveContentSets.get(dIdx),
                    clusterVector,
                    clusterTokensCounted,
                    dir.getTargetConcept(),
                    canonical.getRawText(),
                    List.of()
                );

                boolean topicHitByDir = primaryTopic != null
                    && directiveMatchedTopicNames.getOrDefault(dIdx, List.of()).contains(primaryTopic.getTopicName());

                if (dSim >= 0.25 || topicHitByDir) {
                    directiveMatchedQuestionCount.merge(dIdx, variations.size(), Integer::sum);
                    if ("EXCLUDE".equals(dir.getType())) {
                        excluded = true;
                        profNote = "Excluded by prof note: \"" + dir.getRawLine() + "\"";
                    } else {
                        profBoosted = true;
                        if ("MODIFIED".equals(dir.getType())) isNewlyModified = true;
                        profNote = ("MODIFIED".equals(dir.getType()) ? "Modified/Added: " : "Important (Prof): ")
                            + "\"" + dir.getRawLine() + "\"";
                        if (dir.getPreferredStyle() != null && dir.getPreferredStyle().equals(canonical.getQuestionType())) {
                            styleMatched = true;
                        }
                    }
                }
            }

            // Determine transparent syllabus alignment classification
            String alignmentStatus = classifyAlignmentStatus(
                hasSyllabus, excluded, isNewlyModified, bestTopicScore
            );
            String alignmentExplanation = buildAlignmentExplanation(
                hasSyllabus, primaryTopic, bestTopicScore, secondaryTopics, alignmentStatus
            );

            // Normalized calibrated practice priority score (bounded 0..100)
            // Single-paper appearances cannot claim cross-exam repetition frequency
            double freqRatio = Math.min(1.0, (double) uniqueFrequency / totalAcceptedPapers);
            double repeatNorm = uniqueFrequency <= 1
                ? 0.0
                : Math.min(1.0, 0.45 * freqRatio + 0.55 * Math.min(1.0, (uniqueFrequency - 1) / 3.0));
            double repeatScore = repeatNorm * properties.getWeightUniqueFrequency();

            double marksNorm = Math.min(1.0, avgMarks / 12.0);
            double marksScore = marksNorm * properties.getWeightMarks();

            double recencyNorm = computeRecencyConsistencyNorm(yearsSet, latestYear, earliestYear, uniqueFrequency);
            double recencyScore = recencyNorm * properties.getWeightRecencyConsistency();

            double syllabusNorm = !hasSyllabus
                ? 0.55
                : ("OUTSIDE_SYLLABUS".equals(alignmentStatus) ? 0.0 : Math.min(1.0, bestTopicScore / 0.65));
            double syllabusScore = syllabusNorm * properties.getWeightSyllabusAlignment();

            double qualityNorm = 0.55 * cohesion + 0.45 * avgExtractionConf;
            double cohesionScore = qualityNorm * properties.getWeightCohesionAndExtraction();

            double profNorm = 0.0;
            if (profBoosted) profNorm += 0.75;
            if (styleMatched) profNorm += 0.25;
            profNorm = Math.min(1.0, profNorm);
            double profBoostScore = profNorm * properties.getWeightProfEmphasis();

            double totalScore = Math.min(
                100.0,
                round1(repeatScore + marksScore + recencyScore + syllabusScore + cohesionScore + profBoostScore)
            );

            QuestionCluster cluster = new QuestionCluster();
            cluster.setClusterId("C" + (clusterSeq++));
            cluster.setCanonicalQuestion(canonical.getRawText());
            cluster.setQuestionType(canonical.getQuestionType());
            cluster.setQuestionIntent(canonical.getQuestionIntent());
            cluster.setPriorityScore(totalScore);
            cluster.setRepeatCount(uniqueFrequency);
            cluster.setRawOccurrenceCount(variations.size());
            cluster.setDistinctYears(new ArrayList<>(yearsSet));
            cluster.setDistinctSessions(new ArrayList<>(sessionTags));
            cluster.setAverageMarks(round1(avgMarks));
            cluster.setTotalMarks(sumMarks);
            cluster.setMatchedUnit(primaryTopic != null
                ? primaryTopic.getUnitName()
                : (hasSyllabus ? "Outside Current Syllabus" : "Uncategorized"));
            cluster.setMatchedTopic(primaryTopic != null
                ? primaryTopic.getTopicName()
                : (hasSyllabus ? "Outside Current Syllabus" : "General Concept"));
            cluster.setSecondaryTopics(secondaryTopics);
            cluster.setSyllabusConfidence(round2(bestTopicScore));
            cluster.setAlignmentStatus(alignmentStatus);
            cluster.setAlignmentExplanation(alignmentExplanation);
            cluster.setClusterCohesion(round2(cohesion));
            cluster.setAverageExtractionConfidence(avgExtractionConf);
            cluster.setSyntheticPrompt(false);
            cluster.setProfAdjusted(excluded || profBoosted || styleMatched);
            cluster.setProfAdjustmentNote(profNote);
            cluster.setVariations(variations);
            cluster.setScoreBreakdown(new ScoreBreakdown(
                round1(repeatScore),
                round1(marksScore),
                round1(recencyScore),
                round1(syllabusScore),
                round1(cohesionScore),
                round1(profBoostScore)
            ));

            if (excluded) {
                cluster.setPriorityTier("EXCLUDED");
                cluster.setRecommendationReason(profNote);
                excludedClusters.add(cluster);
            } else {
                String tier;
                if ("OUTSIDE_SYLLABUS".equals(alignmentStatus)) {
                    tier = "OUTSIDE_SYLLABUS";
                } else if (profBoosted && totalScore >= 40.0) {
                    tier = "PROF_FOCUS";
                } else if (totalAcceptedPapers == 1 && uniqueFrequency == 1) {
                    tier = "SINGLE_EXAM";
                } else if (totalScore >= 52.0 || (uniqueFrequency >= 2 && avgMarks >= 7.0)) {
                    tier = "MUST_PRACTICE";
                } else if (totalScore >= 34.0) {
                    tier = "HIGH_YIELD";
                } else {
                    tier = "TRENDING";
                }
                cluster.setPriorityTier(tier);
                cluster.setRecommendationReason(buildReason(
                    uniqueFrequency, yearsSet, avgMarks, primaryTopic, alignmentStatus, profBoosted, styleMatched
                ));
                activeClusters.add(cluster);
            }
        }

        // Rank active clusters with generic TopKHeap
        TopKHeap<QuestionCluster> topHeap = new TopKHeap<>(topK, QuestionCluster::getPriorityScore);
        for (QuestionCluster c : activeClusters) {
            topHeap.add(c);
        }
        List<QuestionCluster> recommended = topHeap.getSortedResults();

        Set<String> allowedTextbookDocs = (request.getAllowedTextbookDocuments() == null || request.getAllowedTextbookDocuments().isEmpty())
            ? null
            : new HashSet<>(request.getAllowedTextbookDocuments());

        for (int i = 0; i < recommended.size(); i++) {
            QuestionCluster qc = recommended.get(i);
            qc.setRank(i + 1);
            List<String> keywords = normalizer.extractSearchKeywords(qc.getCanonicalQuestion(), 5);
            qc.setTextbookReferences(invertedIndex.findSupportingPages(keywords, 2, allowedTextbookDocs));
        }

        // Unit breakdown & intelligent syllabus gap detection
        Map<String, List<SyllabusTopic>> unitTopicsMap = new LinkedHashMap<>();
        Map<String, Integer> unitQuestionCounts = new HashMap<>();
        Map<String, Integer> unitMarksTotals = new HashMap<>();
        int grandTotalMarks = 0;

        for (SyllabusTopic topic : syllabusTopics) {
            if (!"EXCLUDED".equals(topic.getProfStatus())) {
                if (topic.getMatchedQuestionCount() >= 2 || topic.getTotalMarksSeen() >= 12) {
                    topic.setCoverageStatus("HIGH_YIELD");
                } else if (topic.getMatchedQuestionCount() >= 1) {
                    topic.setCoverageStatus("COVERED");
                } else {
                    topic.setCoverageStatus("DUE_GAP");
                }

                if ("MODIFIED".equals(topic.getProfStatus()) && topic.getMatchedQuestionCount() == 0) {
                    topic.setGapReason("PROF_MODIFIED");
                } else if ("BOOSTED".equals(topic.getProfStatus()) && topic.getMatchedQuestionCount() <= 1) {
                    topic.setGapReason("PROF_EMPHASIZED");
                } else if (topic.getMatchedQuestionCount() == 0) {
                    topic.setGapReason("NEVER_APPEARED");
                } else if (topic.getMatchedQuestionCount() == 1 && topic.getTotalMarksSeen() <= 5) {
                    topic.setGapReason("INFREQUENT");
                }
            } else {
                topic.setCoverageStatus("EXCLUDED");
            }
            unitTopicsMap.computeIfAbsent(topic.getUnitName(), k -> new ArrayList<>()).add(topic);
            unitQuestionCounts.merge(topic.getUnitName(), topic.getMatchedQuestionCount(), Integer::sum);
            unitMarksTotals.merge(topic.getUnitName(), topic.getTotalMarksSeen(), Integer::sum);
            grandTotalMarks += topic.getTotalMarksSeen();
        }

        List<UnitAnalysis> unitBreakdown = new ArrayList<>();
        int activeTopicCount = 0;
        int coveredTopicCount = 0;
        for (Map.Entry<String, List<SyllabusTopic>> entry : unitTopicsMap.entrySet()) {
            String unit = entry.getKey();
            List<SyllabusTopic> topics = entry.getValue();
            int unitActive = 0;
            int unitCovered = 0;
            for (SyllabusTopic t : topics) {
                if (!"EXCLUDED".equals(t.getCoverageStatus())) {
                    unitActive++;
                    activeTopicCount++;
                    if (t.getMatchedQuestionCount() > 0) {
                        unitCovered++;
                        coveredTopicCount++;
                    }
                }
            }
            int uMarks = unitMarksTotals.getOrDefault(unit, 0);
            int uQuestions = unitQuestionCounts.getOrDefault(unit, 0);
            double weightPct = grandTotalMarks > 0 ? round1(100.0 * uMarks / grandTotalMarks) : 0.0;
            String likelihoodBand;
            if (totalAcceptedPapers <= 1) {
                likelihoodBand = uQuestions > 0 ? "SINGLE_PAPER_BASELINE" : "LOW_EVIDENCE";
            } else if (weightPct >= 22.0 || uQuestions >= 3) {
                likelihoodBand = "HIGH_LIKELIHOOD";
            } else if (uQuestions >= 1) {
                likelihoodBand = "MODERATE_LIKELIHOOD";
            } else {
                likelihoodBand = "LOW_EVIDENCE";
            }
            unitBreakdown.add(new UnitAnalysis(unit, unitActive, unitCovered, uQuestions, uMarks, weightPct, likelihoodBand, topics));
        }

        // Generate clearly labeled synthetic practice prompts (never fabricating historical appearances/marks)
        TopKHeap<QuestionCluster> gapHeap = new TopKHeap<>(10, QuestionCluster::getPriorityScore);
        int gapSeq = 1;
        for (SyllabusTopic topic : syllabusTopics) {
            if ("EXCLUDED".equals(topic.getCoverageStatus())) continue;
            boolean needsGapPrompt = "DUE_GAP".equals(topic.getCoverageStatus())
                || "PROF_MODIFIED".equals(topic.getGapReason())
                || "PROF_EMPHASIZED".equals(topic.getGapReason())
                || "INFREQUENT".equals(topic.getGapReason());

            if (!needsGapPrompt) continue;

            boolean profModified = "MODIFIED".equals(topic.getProfStatus());
            boolean profBoosted = "BOOSTED".equals(topic.getProfStatus());
            double gapScore = profModified ? 74.0 : (profBoosted ? 68.0 : ("DUE_GAP".equals(topic.getCoverageStatus()) ? 42.0 : 32.0));

            QuestionCluster gap = new QuestionCluster();
            gap.setClusterId("SYNTH-" + (gapSeq++));
            gap.setCanonicalQuestion(buildDeterministicGapPrompt(topic));
            gap.setQuestionType("SYNTHETIC_PRACTICE");
            gap.setQuestionIntent("PRACTICE_PROMPT");
            gap.setPriorityTier(profBoosted || profModified ? "PROF_FOCUS" : "SYLLABUS_GAP");
            gap.setPriorityScore(gapScore);
            gap.setRepeatCount(0); // Never fabricate past exam counts
            gap.setRawOccurrenceCount(0);
            gap.setDistinctYears(List.of());
            gap.setDistinctSessions(List.of());
            gap.setAverageMarks(0.0);
            gap.setTotalMarks(0);
            gap.setMatchedUnit(topic.getUnitName());
            gap.setMatchedTopic(topic.getTopicName());
            gap.setSyllabusConfidence(1.0);
            gap.setAlignmentStatus(profModified ? "NEWLY_MODIFIED" : "CONFIRMED_IN_SYLLABUS");
            gap.setAlignmentExplanation("Generated directly from active syllabus topic (" + topic.getGapReason() + ")");
            gap.setClusterCohesion(1.0);
            gap.setAverageExtractionConfidence(1.0);
            gap.setSyntheticPrompt(true);
            gap.setProfAdjusted(profBoosted || profModified);
            gap.setProfAdjustmentNote(topic.getProfReason());
            gap.setRecommendationReason(describeGapReason(topic));
            gap.setVariations(List.of());
            gap.setScoreBreakdown(new ScoreBreakdown(
                0.0, 0.0, 0.0,
                properties.getWeightSyllabusAlignment(),
                properties.getWeightCohesionAndExtraction(),
                (profBoosted || profModified) ? properties.getWeightProfEmphasis() : 0.0
            ));
            List<String> keywords = normalizer.extractSearchKeywords(topic.getTopicName(), 4);
            gap.setTextbookReferences(invertedIndex.findSupportingPages(keywords, 2, allowedTextbookDocs));
            gapHeap.add(gap);
        }

        List<QuestionCluster> gapPrompts = gapHeap.getSortedResults();
        for (int i = 0; i < gapPrompts.size(); i++) {
            gapPrompts.get(i).setRank(i + 1);
        }

        List<ProfDirectiveSummary> directiveSummaries = new ArrayList<>();
        for (int dIdx = 0; dIdx < directives.size(); dIdx++) {
            Directive dir = directives.get(dIdx);
            directiveSummaries.add(new ProfDirectiveSummary(
                dir.getRawLine(),
                dir.getType(),
                dir.getTargetConcept(),
                directiveMatchedTopicNames.getOrDefault(dIdx, List.of()),
                directiveMatchedQuestionCount.getOrDefault(dIdx, 0)
            ));
        }

        double coveragePct = activeTopicCount > 0 ? round1(100.0 * coveredTopicCount / activeTopicCount) : 0.0;
        int mustPracticeCount = (int) recommended.stream()
            .filter(q -> "MUST_PRACTICE".equals(q.getPriorityTier()) || "PROF_FOCUS".equals(q.getPriorityTier()))
            .count();

        long elapsedMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);

        AnalyzePyqResponse response = new AnalyzePyqResponse();
        response.setSubject(preview.getDetectedSubjectName());
        response.setSubjectCode(preview.getDetectedSubjectCode());
        response.setSyllabusCoveragePercent(coveragePct);
        response.setMustPracticeCount(mustPracticeCount);
        response.setPreview(preview);
        response.setRecommendedQuestions(recommended);
        response.setGapPracticePrompts(gapPrompts);
        response.setExcludedQuestions(excludedClusters);
        response.setUnitBreakdown(unitBreakdown);
        response.setProfDirectives(directiveSummaries);
        response.setDiscoveredAcronyms(normalizer.getLearnedAcronyms());
        response.setDsaTelemetry(new PyqDsaTelemetry(
            acceptedExamKeys.size(),
            allQuestions.size(),
            syllabusTopics.size(),
            rawClusters.size(),
            dsu.getUnionOperations(),
            cohesionRejections,
            candidateEdges.size(),
            domainTrie.getUniqueWordCount(),
            domainTrie.getNodeCount(),
            elapsedMs
        ));
        response.setLlmAssistUsed(llmCfg.active);
        if (llmCfg.active) {
            response.setLlmSummary(llmRefinerService.summarizeGroundedPrediction(
                preview.getDetectedSubjectName(),
                totalAcceptedPapers,
                recommended,
                unitBreakdown,
                llmCfg
            ));
        }

        return response;
    }

    private static class PreparedContext {
        final SubjectProfile targetSubject;
        final String analysisScope;
        final LocateResult locateResult;
        final List<SyllabusTopic> syllabusTopics;
        final List<Directive> directives;
        final ProcessedPapersResult processedPapers;
        final int totalNoiseRemoved;
        final List<String> warnings;

        PreparedContext(
            SubjectProfile targetSubject,
            String analysisScope,
            LocateResult locateResult,
            List<SyllabusTopic> syllabusTopics,
            List<Directive> directives,
            ProcessedPapersResult processedPapers,
            int totalNoiseRemoved,
            List<String> warnings
        ) {
            this.targetSubject = targetSubject;
            this.analysisScope = analysisScope;
            this.locateResult = locateResult;
            this.syllabusTopics = syllabusTopics;
            this.directives = directives;
            this.processedPapers = processedPapers;
            this.totalNoiseRemoved = totalNoiseRemoved;
            this.warnings = warnings;
        }
    }

    private static class TopicMatch {
        final SyllabusTopic topic;
        final double score;

        TopicMatch(SyllabusTopic topic, double score) {
            this.topic = topic;
            this.score = score;
        }
    }

    private PreparedContext prepareInputs(AnalyzePyqRequest request, TextNormalizer normalizer) {
        String subjectName = (request.getSubject() == null || request.getSubject().isBlank())
            ? "Exam Preparation"
            : request.getSubject().trim();
        SubjectProfile targetProfile = new SubjectProfile(
            subjectName,
            request.getSubjectCode(),
            request.getSemester(),
            request.getBranch(),
            request.getCurriculumScheme()
        );
        String analysisScope = SyllabusParser.normalizeScope(request.getAnalysisScope());

        String syllabusText = request.getSyllabusText() == null ? "" : request.getSyllabusText();
        String profNotes = request.getProfNotes() == null ? "" : request.getProfNotes();
        List<PyqPaperInput> papers = request.getPapers() == null ? List.of() : request.getPapers();

        // Convert syllabus input to ExtractedPages, filter institutional noise, and run Stage 1 subject isolation
        List<ExtractedPage> rawSyllabusPages = request.getSyllabusPages();
        if ((rawSyllabusPages == null || rawSyllabusPages.isEmpty()) && !syllabusText.isBlank()) {
            rawSyllabusPages = List.of(new ExtractedPage(1, syllabusText, false, 1.0, 0.95, List.of()));
        }

        FilterResult syllabusFiltered = noiseFilter.filterPages(rawSyllabusPages, true);
        LocateResult locateResult = subjectLocator.locateSubject(
            syllabusFiltered.getCleanedPages(),
            targetProfile,
            request.getSelectedSyllabusCandidateId(),
            properties
        );

        // If subject exists only in course catalog without detailed syllabus pages, stop cleanly without fallback
        if (locateResult.isSubjectUnavailable()) {
            List<String> allWarnings = new ArrayList<>(locateResult.getWarnings());
            return new PreparedContext(
                targetProfile,
                analysisScope,
                locateResult,
                List.of(),
                profNotesParser.parse(profNotes),
                new ProcessedPapersResult(List.of(), List.of(), 0, 0, 0, 0, 0, List.of()),
                syllabusFiltered.getRemovedNoiseLines(),
                allWarnings
            );
        }

        SubjectCandidate selected = locateResult.getSelectedCandidate();
        List<CleanedPage> selectedSyllabusPages = selected != null
            ? selected.getSlicedPages()
            : syllabusFiltered.getCleanedPages();

        // Stage 2: Extract scoped examinable content (Theory default, Practical, or Both)
        List<SyllabusTopic> syllabusTopics;
        if (selected != null && !selected.getSegmentedBlocks().isEmpty()) {
            syllabusTopics = new ArrayList<>(
                syllabusParser.parseSegmentedBlocks(selected.getSegmentedBlocks(), analysisScope)
            );
        } else {
            syllabusTopics = new ArrayList<>(
                syllabusParser.parseCleanedPages(selectedSyllabusPages, analysisScope)
            );
        }

        // Build subject-specific acronym/vocabulary ONLY from isolated subject syllabus & professor notes
        for (SyllabusTopic st : syllabusTopics) {
            normalizer.learnAcronymsFromText(st.getRawLine());
            normalizer.learnAcronymsFromText(st.getTopicName());
        }
        normalizer.learnAcronymsFromText(profNotes);

        List<Directive> directives = profNotesParser.parse(profNotes);
        injectModifiedProfTopics(syllabusTopics, directives, normalizer);

        // Enrich PaperPreprocessor's target profile with Stage 1's resolved subject code & canonical name
        // so queries like "OOP" match uploaded papers labeled "ML2303: Object Oriented Programming".
        SubjectProfile paperTargetProfile = new SubjectProfile(
            (selected != null && selected.getSubjectName() != null && !selected.getSubjectName().isBlank())
                ? selected.getSubjectName()
                : targetProfile.getSubjectName(),
            targetProfile.getSubjectCode().isEmpty()
                && selected != null && selected.getSubjectCode() != null
                ? selected.getSubjectCode()
                : targetProfile.getSubjectCode(),
            targetProfile.getSemester(),
            targetProfile.getBranch(),
            targetProfile.getCurriculumScheme()
        );

        ProcessedPapersResult processedPapers = paperPreprocessor.processPapers(
            papers,
            paperTargetProfile,
            syllabusTopics,
            request.getPaperOverrides(),
            normalizer,
            properties
        );

        // Also learn acronyms only from validated/accepted PYQs (never from rejected unrelated papers)
        for (ParsedQuestion q : processedPapers.getAcceptedQuestions()) {
            normalizer.learnAcronymsFromText(q.getRawText());
        }

        List<String> allWarnings = new ArrayList<>(locateResult.getWarnings());
        allWarnings.addAll(processedPapers.getWarnings());
        int noiseRemoved = syllabusFiltered.getRemovedNoiseLines() + processedPapers.getNoiseLinesRemoved();

        return new PreparedContext(
            targetProfile,
            analysisScope,
            locateResult,
            syllabusTopics,
            directives,
            processedPapers,
            noiseRemoved,
            allWarnings
        );
    }

    private AnalysisPreview buildPreview(PreparedContext ctx) {
        SubjectCandidate selected = ctx.locateResult.getSelectedCandidate();
        String detectedSubject = selected != null && selected.getSubjectName() != null
            ? selected.getSubjectName()
            : ctx.targetSubject.getSubjectName();
        String detectedCode = selected != null && selected.getSubjectCode() != null
            ? selected.getSubjectCode()
            : (ctx.targetSubject.getSubjectCode().isEmpty() ? null : ctx.targetSubject.getSubjectCode());
        String range = selected != null
            ? ("Pages " + selected.getStartPage() + "–" + selected.getEndPage())
            : "N/A";
        String theoryRange = (selected != null && selected.getTheoryStartPage() > 0)
            ? ("Pages " + selected.getTheoryStartPage() + "–" + selected.getTheoryEndPage())
            : "Unavailable";

        List<SubjectCandidateDto> candidateDtos = new ArrayList<>();
        for (SubjectCandidate c : ctx.locateResult.getCandidates()) {
            candidateDtos.add(new SubjectCandidateDto(
                c.getCandidateId(),
                c.getSubjectCode(),
                c.getSubjectName(),
                c.getStartPage(),
                c.getEndPage(),
                c.getTheoryStartPage(),
                c.getTheoryEndPage(),
                c.isDetailedSyllabusAvailable(),
                c.getMatchScore(),
                c.getMatchReason()
            ));
        }

        Set<String> unitNames = new LinkedHashSet<>();
        for (SyllabusTopic st : ctx.syllabusTopics) {
            unitNames.add(st.getUnitName());
        }

        int lowConfCount = 0;
        for (ParsedQuestion q : ctx.processedPapers.getAcceptedQuestions()) {
            if (q.getExtractionConfidence() < properties.getLowExtractionConfidenceThreshold()) {
                lowConfCount++;
            }
        }

        return new AnalysisPreview(
            detectedSubject,
            detectedCode,
            range,
            theoryRange,
            ctx.analysisScope,
            ctx.locateResult.isSubjectUnavailable(),
            ctx.locateResult.isMultiSubjectDocument(),
            ctx.locateResult.isRequiresConfirmation(),
            candidateDtos,
            ctx.locateResult.getDiscoveredSubjects(),
            new ArrayList<>(unitNames),
            ctx.syllabusTopics.size(),
            ctx.processedPapers.getPaperSummaries(),
            ctx.processedPapers.getAcceptedCount(),
            ctx.processedPapers.getRejectedCount(),
            ctx.processedPapers.getAmbiguousCount(),
            ctx.processedPapers.getDuplicatesRemoved(),
            ctx.totalNoiseRemoved,
            ctx.processedPapers.getAcceptedQuestions().size(),
            lowConfCount,
            ctx.processedPapers.getAcceptedQuestions(),
            new ArrayList<>(invertedIndex.listDocuments().keySet()),
            ctx.warnings
        );
    }

    private boolean areIntentsCompatible(
        String intentA,
        String intentB,
        boolean sharesPhrase,
        double containment
    ) {
        if (intentA == null || intentB == null) return true;
        if (intentA.equals(intentB)) return true;
        // Strictly keep comparisons, implementations, and derivations isolated from general definitions/operations
        Set<String> strictIsolated = Set.of("COMPARISON", "IMPLEMENTATION", "DERIVATION");
        if (strictIsolated.contains(intentA) || strictIsolated.contains(intentB)) {
            return false;
        }
        // Numerical/algorithmic variants of the exact same concept can merge only when sharing a multi-word phrase and high overlap
        if ("NUMERICAL".equals(intentA) || "NUMERICAL".equals(intentB)) {
            return sharesPhrase && containment >= 0.45;
        }
        return true;
    }

    private boolean passesClusterCohesion(
        DisjointSetUnion dsu,
        int rootU,
        int rootV,
        List<ParsedQuestion> allQuestions,
        double[][] simMatrix,
        double[][] containmentMatrix,
        boolean[][] phraseMatrix
    ) {
        List<Integer> groupU = new ArrayList<>();
        List<Integer> groupV = new ArrayList<>();
        for (int i = 0; i < allQuestions.size(); i++) {
            int r = dsu.find(i);
            if (r == rootU) groupU.add(i);
            else if (r == rootV) groupV.add(i);
        }

        double minSim = 1.0;
        for (int a : groupU) {
            for (int b : groupV) {
                if (!areIntentsCompatible(
                    allQuestions.get(a).getQuestionIntent(),
                    allQuestions.get(b).getQuestionIntent(),
                    phraseMatrix[a][b],
                    containmentMatrix[a][b]
                )) {
                    return false;
                }
                if (simMatrix[a][b] < minSim) {
                    minSim = simMatrix[a][b];
                }
            }
        }
        return minSim >= properties.getMinClusterCohesion();
    }

    private double computeClusterCohesion(List<Integer> members, double[][] simMatrix) {
        if (members.size() <= 1) return 1.0;
        double sum = 0.0;
        int pairs = 0;
        for (int i = 0; i < members.size(); i++) {
            for (int j = i + 1; j < members.size(); j++) {
                sum += simMatrix[members.get(i)][members.get(j)];
                pairs++;
            }
        }
        return pairs == 0 ? 1.0 : sum / pairs;
    }

    private void injectModifiedProfTopics(
        List<SyllabusTopic> syllabusTopics,
        List<Directive> directives,
        TextNormalizer normalizer
    ) {
        int addedSeq = 1;
        for (Directive dir : directives) {
            if (!"MODIFIED".equals(dir.getType())) continue;
            Set<String> dTokens = new HashSet<>(normalizer.extractContentTokens(dir.getTargetConcept()));
            if (dTokens.isEmpty()) continue;

            boolean alreadyExists = false;
            for (SyllabusTopic existing : syllabusTopics) {
                Set<String> tTokens = new HashSet<>(normalizer.extractContentTokens(existing.getTopicName()));
                if (jaccardSimilarity(dTokens, tTokens) >= 0.45) {
                    alreadyExists = true;
                    break;
                }
            }
            if (!alreadyExists && !dir.getTargetConcept().isBlank()) {
                SyllabusTopic added = new SyllabusTopic(
                    "PROF-MOD-" + (addedSeq++),
                    "Prof Modified / Added",
                    capitalizePhrase(dir.getTargetConcept()),
                    dir.getRawLine()
                );
                added.setProfStatus("MODIFIED");
                added.setProfReason("Added/Modified by prof: \"" + dir.getRawLine() + "\"");
                syllabusTopics.add(added);
            }
        }
    }

    private void applyDirectiveToTopic(SyllabusTopic topic, Directive dir) {
        if ("EXCLUDE".equals(dir.getType())) {
            topic.setProfStatus("EXCLUDED");
            topic.setProfReason("Excluded by prof note: \"" + dir.getRawLine() + "\"");
        } else if (!"EXCLUDED".equals(topic.getProfStatus())) {
            topic.setProfStatus("MODIFIED".equals(dir.getType()) ? "MODIFIED" : "BOOSTED");
            topic.setProfReason(("MODIFIED".equals(dir.getType()) ? "Modified: " : "Important: ") + "\"" + dir.getRawLine() + "\"");
        }
    }

    private double computeConceptMatch(
        SparseVector v1,
        Set<String> set1,
        SparseVector v2,
        Set<String> set2,
        String raw1,
        String raw2,
        List<String> subtopics2
    ) {
        double cos = v1.cosineSimilarity(v2);
        double jac = jaccardSimilarity(set1, set2);
        double containment = containmentOverlap(set1, set2);
        double base = 0.50 * cos + 0.25 * jac + 0.25 * containment;

        String n1 = raw1 == null ? "" : raw1.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        String n2 = raw2 == null ? "" : raw2.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        if (n2.length() >= 5 && n1.contains(n2)) {
            base = Math.min(1.0, base + 0.25);
        } else if (n1.length() >= 5 && n2.contains(n1)) {
            base = Math.min(1.0, base + 0.25);
        } else if (subtopics2 != null) {
            for (String sub : subtopics2) {
                String nSub = sub.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
                if (nSub.length() >= 5 && n1.contains(nSub)) {
                    base = Math.min(1.0, base + 0.20);
                    break;
                }
            }
        }
        return base;
    }

    private String classifyAlignmentStatus(
        boolean hasSyllabus,
        boolean excluded,
        boolean newlyModified,
        double bestTopicScore
    ) {
        if (excluded) return "EXCLUDED_BY_PROF";
        if (newlyModified) return "NEWLY_MODIFIED";
        if (!hasSyllabus) return "AMBIGUOUS";
        if (bestTopicScore >= properties.getConfirmedSyllabusThreshold()) return "CONFIRMED_IN_SYLLABUS";
        if (bestTopicScore >= properties.getProbableSyllabusThreshold()) return "PROBABLY_IN_SYLLABUS";
        if (bestTopicScore >= properties.getAmbiguousSyllabusThreshold()) return "AMBIGUOUS";
        return "OUTSIDE_SYLLABUS";
    }

    private String buildAlignmentExplanation(
        boolean hasSyllabus,
        SyllabusTopic topic,
        double bestScore,
        List<String> secondaryTopics,
        String status
    ) {
        if (!hasSyllabus) return "No syllabus provided; alignment inferred from question stems.";
        if ("OUTSIDE_SYLLABUS".equals(status) || topic == null) {
            return "Similarity below threshold (" + round2(bestScore) + ") — classified outside current syllabus.";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("Aligned with '").append(topic.getTopicName()).append("' (score ").append(round2(bestScore)).append(")");
        if (!secondaryTopics.isEmpty()) {
            sb.append("; also relates to ").append(String.join(", ", secondaryTopics));
        }
        return sb.toString();
    }

    private double jaccardSimilarity(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return 0.0;
        int intersection = 0;
        Set<String> small = a.size() <= b.size() ? a : b;
        Set<String> large = small == a ? b : a;
        for (String item : small) {
            if (large.contains(item)) intersection++;
        }
        int union = a.size() + b.size() - intersection;
        return union == 0 ? 0.0 : (double) intersection / union;
    }

    private double containmentOverlap(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return 0.0;
        int intersection = 0;
        Set<String> small = a.size() <= b.size() ? a : b;
        Set<String> large = small == a ? b : a;
        for (String item : small) {
            if (large.contains(item)) intersection++;
        }
        return (double) intersection / small.size();
    }

    private double computeRecencyConsistencyNorm(
        Set<Integer> years,
        int latestYear,
        int earliestYear,
        int uniqueFrequency
    ) {
        if (years.isEmpty()) return 0.30;
        int mostRecent = years.stream().max(Integer::compareTo).orElse(latestYear);
        int gap = Math.max(0, latestYear - mostRecent);
        double recency = Math.max(0.20, 1.0 - gap * 0.16);
        int span = Math.max(1, latestYear - earliestYear + 1);
        double consistency = Math.min(1.0, (double) uniqueFrequency / span + 0.25);
        return Math.min(1.0, 0.60 * recency + 0.40 * consistency);
    }

    private ParsedQuestion selectCanonicalQuestion(List<ParsedQuestion> variations) {
        return variations.stream()
            .max(Comparator
                .comparingDouble(ParsedQuestion::getExtractionConfidence)
                .thenComparingInt(ParsedQuestion::getYear)
                .thenComparingInt(q -> Math.min(180, q.getRawText().length())))
            .orElse(variations.get(0));
    }

    private String buildReason(
        int uniqueFreq,
        Set<Integer> years,
        double avgMarks,
        SyllabusTopic topic,
        String alignmentStatus,
        boolean profBoosted,
        boolean styleMatched
    ) {
        List<String> parts = new ArrayList<>();
        parts.add(uniqueFreq > 1
            ? "Appeared in " + uniqueFreq + " distinct exams (" + years + ")"
            : "Appeared in 1 exam (" + years + ")");
        parts.add("Avg " + (avgMarks == Math.floor(avgMarks) ? String.valueOf((int) avgMarks) : String.valueOf(avgMarks)) + "M");
        if (topic != null && !"OUTSIDE_SYLLABUS".equals(alignmentStatus)) {
            parts.add("Syllabus: " + topic.getTopicName());
        } else if ("OUTSIDE_SYLLABUS".equals(alignmentStatus)) {
            parts.add("Outside current syllabus");
        }
        if (profBoosted) parts.add("Emphasized by Prof");
        if (styleMatched) parts.add("Matches requested intent");
        return String.join(" · ", parts);
    }

    private String buildDeterministicGapPrompt(SyllabusTopic topic) {
        String name = topic.getTopicName();
        String subHint = topic.getSubtopics().isEmpty()
            ? ""
            : " focusing on " + String.join(", ", topic.getSubtopics().subList(0, Math.min(3, topic.getSubtopics().size())));
        if ("PROF_MODIFIED".equals(topic.getGapReason())) {
            return "[Practice Prompt — Newly Modified Topic] Explain " + name + subHint + " with working steps and a concrete example.";
        }
        if ("PROF_EMPHASIZED".equals(topic.getGapReason())) {
            return "[Practice Prompt — Prof Focus] Solve/explain a detailed problem on " + name + subHint + ".";
        }
        return "[Practice Prompt — Uncovered Syllabus Topic] Define and explain " + name + subHint + " (" + topic.getUnitName() + ").";
    }

    private String describeGapReason(SyllabusTopic topic) {
        return switch (topic.getGapReason() == null ? "NEVER_APPEARED" : topic.getGapReason()) {
            case "PROF_MODIFIED" -> "Newly added/modified topic with 0 historical PYQs — synthetic practice prompt generated.";
            case "PROF_EMPHASIZED" -> "Emphasized by professor with limited historical PYQ coverage.";
            case "INFREQUENT" -> "Appeared infrequently (low marks coverage) in uploaded papers.";
            default -> "Present in active syllabus with 0 historical appearances in uploaded papers.";
        };
    }

    private String capitalizePhrase(String s) {
        if (s == null || s.isBlank()) return "";
        String[] words = s.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            if (i > 0) sb.append(' ');
            String w = words[i];
            if (w.length() > 1) {
                sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
            } else {
                sb.append(w.toUpperCase());
            }
        }
        return sb.toString();
    }

    private double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
