package com.dsa.search.pyq;

import com.dsa.search.core.InvertedIndex;
import com.dsa.search.core.SearchResult;
import com.dsa.search.core.ds.DisjointSetUnion;
import com.dsa.search.core.ds.TextNormalizer;
import com.dsa.search.core.ds.TfIdfVectorizer;
import com.dsa.search.core.ds.TfIdfVectorizer.SparseVector;
import com.dsa.search.core.ds.TopKHeap;
import com.dsa.search.core.ds.Trie;
import com.dsa.search.pyq.ProfNotesParser.Directive;
import com.dsa.search.pyq.PyqModels.*;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class PyqAnalyzerService {

    private final InvertedIndex invertedIndex;
    private final SyllabusParser syllabusParser = new SyllabusParser();
    private final PyqQuestionParser questionParser = new PyqQuestionParser();
    private final ProfNotesParser profNotesParser = new ProfNotesParser();

    public PyqAnalyzerService(InvertedIndex invertedIndex) {
        this.invertedIndex = invertedIndex;
    }

    public AnalyzePyqResponse analyze(AnalyzePyqRequest request) {
        long startNs = System.nanoTime();
        TextNormalizer normalizer = new TextNormalizer();

        String subject = (request.getSubject() == null || request.getSubject().isBlank())
            ? "Exam Preparation"
            : request.getSubject().trim();
        int topK = request.getTopK() == null ? 15 : Math.max(5, Math.min(40, request.getTopK()));

        String syllabusText = request.getSyllabusText() == null ? "" : request.getSyllabusText();
        String profNotes = request.getProfNotes() == null ? "" : request.getProfNotes();
        List<PyqPaperInput> papers = request.getPapers() == null ? List.of() : request.getPapers();

        // 1. Learn acronym definitions across syllabus, prof notes, and papers
        normalizer.learnAcronymsFromText(syllabusText);
        normalizer.learnAcronymsFromText(profNotes);
        for (PyqPaperInput paper : papers) {
            normalizer.learnAcronymsFromText(paper.getRawText());
        }

        // 2. Parse syllabus, prof directives, and all PYQ questions
        List<SyllabusTopic> syllabusTopics = new ArrayList<>(syllabusParser.parse(syllabusText));
        List<Directive> directives = profNotesParser.parse(profNotes);

        List<ParsedQuestion> allQuestions = new ArrayList<>();
        Set<String> distinctPaperLabels = new LinkedHashSet<>();
        int latestYear = 2020;

        for (int pIdx = 0; pIdx < papers.size(); pIdx++) {
            PyqPaperInput paper = papers.get(pIdx);
            if (paper.getRawText() == null || paper.getRawText().isBlank()) continue;
            List<ParsedQuestion> parsed = questionParser.parsePaper(
                paper.getPaperLabel(),
                paper.getYear(),
                paper.getRawText(),
                normalizer,
                pIdx
            );
            for (ParsedQuestion q : parsed) {
                allQuestions.add(q);
                distinctPaperLabels.add(q.getPaperLabel());
                if (q.getYear() > latestYear) {
                    latestYear = q.getYear();
                }
            }
        }

        // Inject any newly added MODIFIED prof topics that don't exist in printed syllabus yet
        injectModifiedProfTopics(syllabusTopics, directives, normalizer);

        // 3. Build Trie & TF-IDF vectors over questions, syllabus topics, and prof directives
        Trie domainTrie = new Trie();
        List<List<String>> qNgrams = new ArrayList<>(allQuestions.size());
        List<Set<String>> qContentSets = new ArrayList<>(allQuestions.size());
        List<Set<String>> qBigramSets = new ArrayList<>(allQuestions.size());
        for (ParsedQuestion q : allQuestions) {
            List<String> tokens = normalizer.extractContentTokens(q.getRawText());
            tokens.forEach(domainTrie::insert);
            qContentSets.add(new HashSet<>(tokens));
            List<String> ngrams = normalizer.extractNgramFeatures(q.getRawText());
            qNgrams.add(ngrams);
            Set<String> bigrams = new HashSet<>();
            for (String ng : ngrams) {
                if (ng.contains("_")) bigrams.add(ng);
            }
            qBigramSets.add(bigrams);
        }

        List<List<String>> topicNgrams = new ArrayList<>(syllabusTopics.size());
        List<Set<String>> topicContentSets = new ArrayList<>(syllabusTopics.size());
        for (SyllabusTopic t : syllabusTopics) {
            String fullTopicContext = t.getUnitName() + " " + t.getTopicName();
            List<String> tokens = normalizer.extractContentTokens(t.getTopicName());
            tokens.forEach(domainTrie::insert);
            topicContentSets.add(new HashSet<>(tokens));
            topicNgrams.add(normalizer.extractNgramFeatures(fullTopicContext));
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

        // 4. Cluster repeated / equivalent questions using Similarity Graph + Disjoint Set Union
        int nQ = allQuestions.size();
        DisjointSetUnion dsu = new DisjointSetUnion(nQ);
        int similarityEdges = 0;

        for (int i = 0; i < nQ; i++) {
            ParsedQuestion qi = allQuestions.get(i);
            for (int j = i + 1; j < nQ; j++) {
                ParsedQuestion qj = allQuestions.get(j);
                double cosine = qVectors.get(i).cosineSimilarity(qVectors.get(j));
                double jaccard = jaccardSimilarity(qContentSets.get(i), qContentSets.get(j));
                double containment = containmentOverlap(qContentSets.get(i), qContentSets.get(j));
                boolean sharesBigram = !Collections.disjoint(qBigramSets.get(i), qBigramSets.get(j));
                double combined = 0.50 * cosine + 0.22 * jaccard + 0.28 * containment + (sharesBigram ? 0.12 : 0.0);

                boolean samePaper = qi.getPaperLabel().equals(qj.getPaperLabel());
                double threshold = samePaper ? 0.80 : 0.40;
                if (combined >= threshold) {
                    similarityEdges++;
                    dsu.union(i, j);
                }
            }
        }

        Map<Integer, List<Integer>> rawClusters = dsu.getClusters();

        // 5. Match Professor Directives to Syllabus Topics first
        Map<Integer, Integer> directiveMatchedTopicCount = new HashMap<>();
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
                    topic.getTopicName()
                );

                if (sim >= 0.26) {
                    applyDirectiveToTopic(topic, dir);
                    directiveMatchedTopicCount.merge(dIdx, 1, Integer::sum);
                    directiveMatchedTopicNames
                        .computeIfAbsent(dIdx, k -> new ArrayList<>())
                        .add(topic.getTopicName());
                }
            }
        }

        // 6. Build QuestionClusters, align to Syllabus Topics, apply Prof adjustments, and score
        List<QuestionCluster> activeClusters = new ArrayList<>();
        List<QuestionCluster> excludedClusters = new ArrayList<>();
        Map<Integer, Integer> directiveMatchedQuestionCount = new HashMap<>();
        int totalPapersCount = Math.max(1, distinctPaperLabels.size());
        boolean hasSyllabus = !syllabusTopics.isEmpty();

        int clusterSeq = 1;
        for (List<Integer> memberIndices : rawClusters.values()) {
            List<ParsedQuestion> variations = new ArrayList<>(memberIndices.size());
            Set<String> clusterTokensCounted = new HashSet<>();
            List<String> combinedClusterTokens = new ArrayList<>();

            for (int idx : memberIndices) {
                ParsedQuestion pq = allQuestions.get(idx);
                variations.add(pq);
                combinedClusterTokens.addAll(qNgrams.get(idx));
                clusterTokensCounted.addAll(qContentSets.get(idx));
            }

            // Sort variations newest year first
            variations.sort((a, b) -> {
                int yCmp = Integer.compare(b.getYear(), a.getYear());
                return yCmp != 0 ? yCmp : a.getQuestionNumber().compareTo(b.getQuestionNumber());
            });

            ParsedQuestion canonical = selectCanonicalQuestion(variations);
            SparseVector clusterVector = vectorizer.vectorize(combinedClusterTokens);

            // Find best syllabus topic match
            int bestTopicIdx = -1;
            double bestTopicScore = 0.0;
            for (int tIdx = 0; tIdx < syllabusTopics.size(); tIdx++) {
                SyllabusTopic topic = syllabusTopics.get(tIdx);
                double sim = computeConceptMatch(
                    clusterVector,
                    new HashSet<>(clusterTokensCounted),
                    topicVectors.get(tIdx),
                    topicContentSets.get(tIdx),
                    canonical.getRawText(),
                    topic.getTopicName()
                );
                if (sim > bestTopicScore) {
                    bestTopicScore = sim;
                    bestTopicIdx = tIdx;
                }
            }

            SyllabusTopic matchedTopic = (bestTopicIdx != -1 && bestTopicScore >= 0.22)
                ? syllabusTopics.get(bestTopicIdx)
                : null;

            Set<Integer> yearsSet = new TreeSet<>(Comparator.reverseOrder());
            Set<String> paperNames = new HashSet<>();
            int sumMarks = 0;
            for (ParsedQuestion v : variations) {
                yearsSet.add(v.getYear());
                paperNames.add(v.getPaperLabel());
                sumMarks += v.getMarks();
            }

            double avgMarks = (double) sumMarks / variations.size();
            if (matchedTopic != null) {
                matchedTopic.setMatchedQuestionCount(matchedTopic.getMatchedQuestionCount() + variations.size());
                matchedTopic.setTotalMarksSeen(matchedTopic.getTotalMarksSeen() + sumMarks);
            }

            // Check professor directives against both matched topic and direct question similarity
            boolean excluded = matchedTopic != null && "EXCLUDED".equals(matchedTopic.getProfStatus());
            boolean profBoosted = matchedTopic != null
                && ("BOOSTED".equals(matchedTopic.getProfStatus()) || "MODIFIED".equals(matchedTopic.getProfStatus()));
            String profNote = matchedTopic != null ? matchedTopic.getProfReason() : null;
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
                    new HashSet<>(clusterTokensCounted),
                    dir.getTargetConcept(),
                    canonical.getRawText()
                );

                boolean topicHitByDir = matchedTopic != null
                    && directiveMatchedTopicNames.getOrDefault(dIdx, List.of()).contains(matchedTopic.getTopicName());

                if (dSim >= 0.25 || topicHitByDir) {
                    directiveMatchedQuestionCount.merge(dIdx, variations.size(), Integer::sum);
                    if ("EXCLUDE".equals(dir.getType())) {
                        excluded = true;
                        profNote = "Excluded by prof note: \"" + dir.getRawLine() + "\"";
                    } else {
                        profBoosted = true;
                        profNote = ("MODIFIED".equals(dir.getType()) ? "Modified/Added: " : "Important (Prof): ")
                            + "\"" + dir.getRawLine() + "\"";
                        if (dir.getPreferredStyle() != null && dir.getPreferredStyle().equals(canonical.getQuestionType())) {
                            styleMatched = true;
                        }
                    }
                }
            }

            // Compute calibrated multi-signal priority score
            double paperCoverageRatio = (double) paperNames.size() / totalPapersCount;
            double repeatScore = Math.min(38.0, 18.0 * paperCoverageRatio + (paperNames.size() - 1) * 7.5 + (variations.size() - paperNames.size()) * 2.5);
            double marksScore = Math.min(20.0, avgMarks * 2.0);
            double recencyScore = computeRecencyAndCycleScore(yearsSet, latestYear, paperNames.size());
            double syllabusScore = hasSyllabus
                ? (matchedTopic != null ? Math.min(14.0, 5.0 + bestTopicScore * 18.0) : 1.0)
                : 8.0;
            double profBoostScore = 0.0;
            if (profBoosted) profBoostScore += 26.0;
            if (styleMatched) profBoostScore += 10.0;

            double totalScore = round1(repeatScore + marksScore + recencyScore + syllabusScore + profBoostScore);

            QuestionCluster cluster = new QuestionCluster();
            cluster.setClusterId("C" + (clusterSeq++));
            cluster.setCanonicalQuestion(canonical.getRawText());
            cluster.setQuestionType(canonical.getQuestionType());
            cluster.setPriorityScore(totalScore);
            cluster.setRepeatCount(paperNames.size());
            cluster.setDistinctYears(new ArrayList<>(yearsSet));
            cluster.setAverageMarks(round1(avgMarks));
            cluster.setTotalMarks(sumMarks);
            cluster.setMatchedUnit(matchedTopic != null ? matchedTopic.getUnitName() : (hasSyllabus ? "General / Cross-Unit" : "Uncategorized"));
            cluster.setMatchedTopic(matchedTopic != null ? matchedTopic.getTopicName() : "General Concept");
            cluster.setSyllabusConfidence(round2(bestTopicScore));
            cluster.setProfAdjusted(excluded || profBoosted || styleMatched);
            cluster.setProfAdjustmentNote(profNote);
            cluster.setVariations(variations);
            cluster.setScoreBreakdown(new ScoreBreakdown(
                round1(repeatScore),
                round1(marksScore),
                round1(recencyScore),
                round1(syllabusScore),
                round1(profBoostScore)
            ));

            if (excluded) {
                cluster.setPriorityTier("EXCLUDED");
                cluster.setRecommendationReason(profNote);
                excludedClusters.add(cluster);
            } else {
                String tier;
                if (profBoosted && totalScore >= 42.0) {
                    tier = "PROF_FOCUS";
                } else if (totalScore >= 56.0 || (paperNames.size() >= 2 && avgMarks >= 7.0)) {
                    tier = "MUST_PRACTICE";
                } else if (totalScore >= 36.0) {
                    tier = "HIGH_YIELD";
                } else {
                    tier = "TRENDING";
                }
                cluster.setPriorityTier(tier);
                cluster.setRecommendationReason(buildReason(paperNames.size(), yearsSet, avgMarks, matchedTopic, profBoosted, styleMatched));
                activeClusters.add(cluster);
            }
        }

        // 7. Rank active clusters with TopKHeap
        TopKHeap<QuestionCluster> topHeap = new TopKHeap<>(topK, QuestionCluster::getPriorityScore);
        for (QuestionCluster c : activeClusters) {
            topHeap.add(c);
        }
        List<QuestionCluster> recommended = topHeap.getSortedResults();

        // Populate textbook references from InvertedIndex only for top recommended items
        for (int i = 0; i < recommended.size(); i++) {
            QuestionCluster qc = recommended.get(i);
            qc.setRank(i + 1);
            List<String> keywords = normalizer.extractSearchKeywords(qc.getCanonicalQuestion(), 5);
            qc.setTextbookReferences(invertedIndex.findSupportingPages(keywords, 2));
        }

        // 8. Finalize Syllabus Coverage, Unit Breakdown & Gap Practice Prompts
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
            unitBreakdown.add(new UnitAnalysis(unit, unitActive, unitCovered, uQuestions, uMarks, weightPct, topics));
        }

        // Generate targeted practice prompts for DUE_GAP / MODIFIED syllabus topics
        TopKHeap<QuestionCluster> gapHeap = new TopKHeap<>(8, QuestionCluster::getPriorityScore);
        int gapSeq = 1;
        for (SyllabusTopic topic : syllabusTopics) {
            if ("DUE_GAP".equals(topic.getCoverageStatus())) {
                boolean profBoosted = "BOOSTED".equals(topic.getProfStatus()) || "MODIFIED".equals(topic.getProfStatus());
                double gapScore = profBoosted ? 72.0 : 34.0;
                QuestionCluster gap = new QuestionCluster();
                gap.setClusterId("GAP-" + (gapSeq++));
                gap.setCanonicalQuestion(buildGapPrompt(topic));
                gap.setQuestionType("CONCEPTUAL");
                gap.setPriorityTier(profBoosted ? "PROF_FOCUS" : "SYLLABUS_GAP");
                gap.setPriorityScore(gapScore);
                gap.setRepeatCount(0);
                gap.setDistinctYears(List.of());
                gap.setAverageMarks(profBoosted ? 10.0 : 5.0);
                gap.setTotalMarks(0);
                gap.setMatchedUnit(topic.getUnitName());
                gap.setMatchedTopic(topic.getTopicName());
                gap.setSyllabusConfidence(1.0);
                gap.setProfAdjusted(profBoosted);
                gap.setProfAdjustmentNote(topic.getProfReason());
                gap.setRecommendationReason(profBoosted
                    ? "Flagged/modified by prof with 0 past PYQs — high surprise-question probability"
                    : "In active syllabus but unasked in uploaded PYQs — practice for full coverage");
                gap.setVariations(List.of());
                gap.setScoreBreakdown(new ScoreBreakdown(0.0, profBoosted ? 14.0 : 8.0, 10.0, 14.0, profBoosted ? 28.0 : 0.0));
                List<String> keywords = normalizer.extractSearchKeywords(topic.getTopicName(), 4);
                gap.setTextbookReferences(invertedIndex.findSupportingPages(keywords, 2));
                gapHeap.add(gap);
            }
        }
        List<QuestionCluster> gapPrompts = gapHeap.getSortedResults();
        for (int i = 0; i < gapPrompts.size(); i++) {
            gapPrompts.get(i).setRank(i + 1);
        }

        // Summarize prof directives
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
        response.setSubject(subject);
        response.setSyllabusCoveragePercent(coveragePct);
        response.setMustPracticeCount(mustPracticeCount);
        response.setRecommendedQuestions(recommended);
        response.setGapPracticePrompts(gapPrompts);
        response.setExcludedQuestions(excludedClusters);
        response.setUnitBreakdown(unitBreakdown);
        response.setProfDirectives(directiveSummaries);
        response.setDsaTelemetry(new PyqDsaTelemetry(
            distinctPaperLabels.size(),
            allQuestions.size(),
            syllabusTopics.size(),
            rawClusters.size(),
            dsu.getUnionOperations(),
            similarityEdges,
            domainTrie.getUniqueWordCount(),
            domainTrie.getNodeCount(),
            elapsedMs
        ));

        return response;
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
        String raw2
    ) {
        double cos = v1.cosineSimilarity(v2);
        double jac = jaccardSimilarity(set1, set2);
        double containment = containmentOverlap(set1, set2);
        double base = 0.55 * cos + 0.25 * jac + 0.20 * containment;

        // Exact normalized substring bonus for multi-word concept phrases (e.g. "banker's algorithm")
        String n1 = raw1 == null ? "" : raw1.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        String n2 = raw2 == null ? "" : raw2.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        if (n2.length() >= 6 && n1.contains(n2)) {
            base = Math.min(1.0, base + 0.25);
        } else if (n1.length() >= 6 && n2.contains(n1)) {
            base = Math.min(1.0, base + 0.25);
        }
        return base;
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

    private double computeRecencyAndCycleScore(Set<Integer> years, int latestYear, int distinctPapers) {
        if (years.isEmpty()) return 5.0;
        int mostRecent = years.stream().max(Integer::compareTo).orElse(latestYear);
        int gap = Math.max(0, latestYear - mostRecent);

        // Asked in latest or previous year -> strong trend
        if (gap <= 1) {
            return gap == 0 ? 15.0 : 16.5;
        }
        // Recurring topic skipped for 1-2 cycles -> "due" for next paper!
        if (distinctPapers >= 2 && gap <= 3) {
            return 17.5;
        }
        return Math.max(4.0, 12.0 - gap * 2.0);
    }

    private ParsedQuestion selectCanonicalQuestion(List<ParsedQuestion> variations) {
        return variations.stream()
            .max(Comparator
                .comparingInt(ParsedQuestion::getYear)
                .thenComparingInt(q -> Math.min(180, q.getRawText().length())))
            .orElse(variations.get(0));
    }

    private String buildReason(
        int paperCount,
        Set<Integer> years,
        double avgMarks,
        SyllabusTopic topic,
        boolean profBoosted,
        boolean styleMatched
    ) {
        List<String> parts = new ArrayList<>();
        parts.add(paperCount > 1
            ? "Repeated across " + paperCount + " papers (" + years + ")"
            : "Appeared in " + years);
        parts.add("Avg " + (avgMarks == Math.floor(avgMarks) ? String.valueOf((int) avgMarks) : String.valueOf(avgMarks)) + "M");
        if (topic != null) {
            parts.add("Syllabus: " + topic.getTopicName());
        }
        if (profBoosted) {
            parts.add("Boosted by Prof note");
        }
        if (styleMatched) {
            parts.add("Matches requested question style");
        }
        return String.join(" · ", parts);
    }

    private String buildGapPrompt(SyllabusTopic topic) {
        String name = topic.getTopicName();
        return "Prepare core concepts, working steps, and a concrete example/numerical on: "
            + name + " (" + topic.getUnitName() + ").";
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
