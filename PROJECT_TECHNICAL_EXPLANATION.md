# Indexly (`doc_search`) — Complete Technical & DSA Explanation

> **Scope & Accuracy Note**: This document reflects the **actual source code** currently in the repository (`search/` and `frontend/`). Every class, method, formula, threshold, and complexity claim is traced directly to its implementation. Where a class or feature exists in the codebase as an optional/unwired component (such as `OptionalLlmRefinerService`), it is explicitly marked as **optional / not wired into the active request path**.

---

## 1. Project Overview

### Simple Explanation
**Indexly** is an exam-preparation engine for university students. Instead of manually reading a 60-page curriculum PDF and dozens of Past Year Question (PYQ) papers to guess what to study, you:
1. Enter your target **Subject Name** (or abbreviation/code like `OOP`, `DS`, `ML2303`) and upload your syllabus PDF (or paste text).
2. Upload one or more PYQ PDFs/images (digital or scanned).
3. Optionally add professor notes (e.g., `"Prof stressed Polymorphism"`, `"Skip Thrashing"`, `"Added: CFS"`).
4. Click **Preview & Verify** or **Analyze & Rank Priority**.

Indexly isolates only your target subject's theory syllabus, filters out college headers, instructions, duplicate papers, and unrelated subjects, groups reworded versions of the same exam question together, scores each question cluster out of 100 based on historical evidence, highlights untested syllabus gaps, and links relevant pages from indexed textbooks/notes.

### Technical Explanation
Indexly is a **zero-LLM, deterministic Information Retrieval (IR) and Data Structures & Algorithms (DSA)** system built on **Java 21 + Spring Boot 4.1.1** (backend) and **Next.js 16 + React 19 + TypeScript** (frontend).

- **Why it is a DSA project**: Every core operation in the PYQ workflow is powered by custom-built data structures in [`com.dsa.search.core.ds`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/MyHashTable.java) rather than external ML/LLM APIs:
  - **Custom Hash Table (`MyHashTable`)** with polynomial rolling hashing and separate chaining (`DocumentNoiseFilter`, `SubjectMatcher`, `TfIdfVectorizer`, `InvertedIndex`).
  - **Trie** for domain vocabulary tracking and prefix suggestions (`PyqAnalyzerService`, `InvertedIndex`).
  - **Bloom Filter** for $O(k)$ absence checks before inverted-index posting lookups (`InvertedIndex`).
  - **Disjoint Set Union (Union-Find)** with path compression, union by rank, and a complete-linkage cohesion guard for clustering equivalent PYQs (`PyqAnalyzerService`).
  - **Sparse TF-IDF Vectors & Cosine Similarity** combined with **Jaccard**, **Containment**, and **4-word Shingles** (`TfIdfVectorizer`, `PaperPreprocessor`, `PyqAnalyzerService`).
  - **Top-K Binary Min-Heap (`TopKHeap`)** for selecting the top-$K$ ranked question clusters and gap prompts (`PyqAnalyzerService`).
  - **Dynamic Programming Levenshtein Edit Distance (`EditDistance`)** for fuzzy subject-name and OCR-prefix matching (`SubjectMatcher`).
- **Inputs**:
  - Target subject profile (`subject`, optional `subjectCode`, `semester`, `branch`, `curriculumScheme`, `analysisScope`: `THEORY` | `PRACTICAL` | `BOTH`).
  - Syllabus (`syllabusText` or `syllabusPages` with layout geometry from PDFBox/RapidOCR).
  - PYQ papers (`papers`: list of raw text / extracted pages, optional `paperOverrides`).
  - Optional professor directives (`profNotes`).
- **Outputs**:
  - `AnalysisPreview`: detected subject/code, full vs. theory page ranges, discovered subject catalog, accepted/rejected/ambiguous/duplicate paper audit, extracted question count, noise lines removed, and warnings.
  - `AnalyzePyqResponse`: top-$K$ ranked `QuestionCluster` items (with 6-part `ScoreBreakdown`, alignment status, variations, and textbook references), `gapPracticePrompts` (clearly flagged `syntheticPrompt = true`), `excludedQuestions`, `unitBreakdown`, `profDirectives`, `discoveredAcronyms`, and `PyqDsaTelemetry`.
- **Strongest technical contribution**: Combining **two-stage layout-aware syllabus isolation** (FSM block segmentation separating catalog tables, theory units, practicals, and CO-PO matrices) with **cohesion-guarded DSU clustering** (preventing transitive chaining and intent collisions such as merging *"Explain stack"* with *"Compare stack and queue"*).
- **Difference from manual PYQ analysis**: Manual analysis fails on multi-subject PDFs, double-counts duplicate/re-uploaded papers, misses paraphrased repeats across years, and lacks systematic syllabus-gap tracking. Indexly automates all of these deterministically in tens of milliseconds (after PDF text extraction).

---

## 2. System Architecture

### Full-Stack Layers & Roles
1. **Browser Frontend (`Next.js 16` + `React 19`)**:
   - [`frontend/app/page.tsx`](file:///c:/Users/vedbh/Desktop/doc_search/frontend/app/page.tsx) hosts the workspace switcher (`PYQ Analyzer` / `Textbook Search`).
   - [`frontend/components/home/pyq-analyzer.tsx`](file:///c:/Users/vedbh/Desktop/doc_search/frontend/components/home/pyq-analyzer.tsx) manages PDF uploads, searchable discovered-subject dropdown, `analysisScope` selector, preview confirmation, paper overrides, and results visualization.
2. **Next.js BFF (Backend-for-Frontend) API Routes**:
   - [`frontend/app/api/extract-pdf/route.ts`](file:///c:/Users/vedbh/Desktop/doc_search/frontend/app/api/extract-pdf/route.ts) → proxies multipart PDF/image uploads to `POST /api/extract-pdf`.
   - [`frontend/app/api/pyq/discover-subjects/route.ts`](file:///c:/Users/vedbh/Desktop/doc_search/frontend/app/api/pyq/discover-subjects/route.ts) → proxies to `POST /api/pyq/discover-subjects`.
   - [`frontend/app/api/pyq/preview/route.ts`](file:///c:/Users/vedbh/Desktop/doc_search/frontend/app/api/pyq/preview/route.ts) → proxies to `POST /api/pyq/preview`.
   - [`frontend/app/api/pyq/analyze/route.ts`](file:///c:/Users/vedbh/Desktop/doc_search/frontend/app/api/pyq/analyze/route.ts) → proxies to `POST /api/pyq/analyze`.
   - **Why a BFF?** Keeps `BACKEND_URL` server-side (`http://localhost:8080/api`), avoids browser CORS issues, and isolates frontend fetches cleanly.
3. **Spring Boot REST Controller**:
   - [`SearchController.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/web/SearchController.java) exposes `/api/health`, `/api/upload`, `/api/extract-pdf`, `/api/pyq/discover-subjects`, `/api/pyq/discover-subjects-pdf`, `/api/pyq/preview`, and `/api/pyq/analyze`.
4. **PDF & OCR Processing Services**:
   - [`DocumentService.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/service/DocumentService.java), [`LayoutAwarePdfStripper.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/service/LayoutAwarePdfStripper.java), [`PdfOcrService.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/service/PdfOcrService.java), [`ExtractedPage.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/service/ExtractedPage.java).
5. **PYQ Analysis Services & Configuration**:
   - [`PyqAnalyzerService.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java) orchestrates [`DocumentNoiseFilter`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/DocumentNoiseFilter.java), [`SubjectLocator`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SubjectLocator.java), [`SubjectCatalogDiscovery`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SubjectCatalogDiscovery.java), [`DocumentSegmenter`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/DocumentSegmenter.java), [`SyllabusParser`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SyllabusParser.java), [`PaperPreprocessor`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PaperPreprocessor.java), [`PyqQuestionParser`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqQuestionParser.java), and [`ProfNotesParser`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/ProfNotesParser.java).
   - [`PyqAnalyzerProperties.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerProperties.java) binds `indexly.pyq.*` thresholds and ranking weights from [`application.properties`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/resources/application.properties).
6. **Custom DSA Layer & Textbook Index**:
   - `MyHashTable`, `Trie`, `BloomFilter`, `TopKHeap`, `DisjointSetUnion`, `TfIdfVectorizer`, `EditDistance`, `TextNormalizer`, and `InvertedIndex`.

```mermaid
flowchart LR
    UI["Browser UI (PyqAnalyzer)"] -->|Multipart PDF / JSON| BFF["Next.js API Routes (/api/*)"]
    BFF -->|HTTP Proxy| CTRL["SearchController (Spring Boot :8080)"]
    CTRL -->|/api/extract-pdf| DOC["DocumentService + LayoutAwarePdfStripper + PdfOcrService"]
    CTRL -->|/api/pyq/discover-subjects| CAT["SubjectCatalogDiscovery + DocumentSegmenter"]
    CTRL -->|/api/pyq/preview & /analyze| PYQ["PyqAnalyzerService"]
    PYQ --> NF["DocumentNoiseFilter (MyHashTable)"]
    PYQ --> SL["SubjectLocator + SubjectMatcher (EditDistance)"]
    PYQ --> SP["SyllabusParser (Stage 2 Theory Isolation)"]
    PYQ --> PP["PaperPreprocessor (SHA-256 + Shingles) + PyqQuestionParser"]
    PYQ --> CL["TfIdfVectorizer + DisjointSetUnion + TopKHeap"]
    PYQ --> IDX["InvertedIndex (BloomFilter + Trie + MyHashTable)"]
    PYQ --> CFG["PyqAnalyzerProperties"]
```

---

## 3. Complete End-to-End Execution Flow (Verified Against Source Code)

Notice the **actual** execution order in [`PyqAnalyzerService.analyze`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L66-L654) and [`prepareInputs`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L698-L805):

### Phase 1: Document Extraction & Hybrid OCR (Pre-Analyze Upload)
1. **Input**: PDF or image `MultipartFile` + `forceOcr` flag.
2. **Processing**: [`DocumentService.extractStructuredPages`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/service/DocumentService.java#L143-L197) iterates pages $1 \dots P$. For each page, [`LayoutAwarePdfStripper.extractPageGeometry`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/service/LayoutAwarePdfStripper.java#L155-L180) extracts text + `PageBlock` coordinates, font size, bold/italic flags, table-row hints, and printed page numbers. Only if `forceOcr` is true or `needsOcr(...)` triggers (`alnumCount < 35` or quality `< 0.45`) does [`PdfOcrService.recognizeImageDetailed`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/service/PdfOcrService.java#L89-L150) render at `300 DPI` and run RapidOCR PP-OCRv4.
3. **Output**: `List<ExtractedPage>` with quality scores and warnings.
4. **Complexity**: $O(G \log G)$ per digital page to sort $G$ glyph spans by $(y, x)$; OCR pages add neural inference time (~1.4–1.9s/page observed).

### Phase 2: Syllabus Noise Filtering
1. **Input**: `rawSyllabusPages` (`List<ExtractedPage>`).
2. **Processing**: [`DocumentNoiseFilter.filterPages`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/DocumentNoiseFilter.java#L163-L250) extracts metadata (`subjectCode`, `subjectName`, `semester`, `branch`, `scheme`, `year`, `session`, `duration`, `maxMarks`), hashes normalized lines into `MyHashTable<String, LineOccurrenceStats>`, and strips repeated edge headers/footers (appearing on $\ge \max(2, P/2)$ pages in top 12%/bottom 13% or edge 4 lines), standalone page numbers, and `UNIVERSAL_NOISE_PATTERN` lines.
3. **Output**: `FilterResult` (`List<CleanedPage>`, `ExtractedMetadata`, `removedNoiseLines`).
4. **Complexity**: $O(L \cdot \bar{w})$ time, $O(U)$ space for $L$ total lines of average length $\bar{w}$ and $U$ unique normalized lines.

### Phase 3: Stage 1 — Subject Catalog Discovery & Subject Isolation
1. **Input**: Cleaned syllabus pages + `SubjectProfile` (`subject`, `subjectCode`, `semester`, `branch`, `curriculumScheme`).
2. **Processing**:
   - [`DocumentSegmenter.segment`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/DocumentSegmenter.java#L118-L418) runs a deterministic Finite-State Machine (FSM) classifying every line/block into 17 `DocumentBlockType` states (`COURSE_CATALOG`, `SUBJECT_HEADER`, `TEACHING_SCHEME`, `COURSE_OBJECTIVES`, `COURSE_OUTCOMES`, `THEORY_SECTION`, `UNIT_HEADER`, `TOPIC_CONTENT`, `PRACTICAL_LIST`, `PROJECT_LIST`, `TEXTBOOK_REFERENCES`, `OUTCOME_MAPPING_MATRIX`, etc.).
   - [`SubjectCatalogDiscovery.discoverFromSegmented`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SubjectCatalogDiscovery.java#L113-L246) reconciles `COURSE_CATALOG` rows (including vertically offset cells) with detailed `SUBJECT_HEADER` slices, computing `fullStartPage..fullEndPage`, `theoryStartPage..theoryEndPage`, and `detailedSyllabusAvailable`.
   - [`SubjectLocator.locateSubject`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SubjectLocator.java#L106-L276) scores each candidate using [`SubjectMatcher.scoreMatch`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SubjectMatcher.java#L102-L216), sorts candidates descending by score, detects `subjectUnavailable` (if catalog-only, stops without fallback), or flags `requiresConfirmation` on close ties.
3. **Output**: `LocateResult` containing the isolated subject's `CleanedPage`s and `SegmentedBlock`s.
4. **Complexity**: $O(B + C \log C)$ where $B$ is total blocks and $C$ is number of discovered subjects (plus small $O(|t| \cdot |c|)$ EditDistance calls on title tokens).

### Phase 4: Stage 2 — Scoped Syllabus Parsing
1. **Input**: Isolated `SegmentedBlock`s of the target subject + `analysisScope` (`THEORY` default, `PRACTICAL`, or `BOTH`).
2. **Processing**: [`SyllabusParser.parseSegmentedBlocks`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SyllabusParser.java#L118-L133) retains only `THEORY_SECTION`, `UNIT_HEADER`, and `TOPIC_CONTENT` blocks (for `THEORY` mode), buffers wrapped lines and cross-page unit continuations into `UnitClauseBuffer`, and splits clauses respecting parentheses into `SyllabusTopic` objects (`Unit -> Topic -> Subtopic`, with `sourcePage`).
3. **Output**: `List<SyllabusTopic>`.
4. **Complexity**: $O(B_s \cdot \bar{w})$ where $B_s$ is blocks in the selected subject.

### Phase 5: Subject-Specific Acronym Learning & Professor Directives
1. **Input**: Isolated `syllabusTopics` and `profNotes`.
2. **Processing**:
   - [`TextNormalizer.learnAcronymsFromText`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/TextNormalizer.java#L140-L150) learns `Full Term (ACR)` pairs **only from the isolated subject** into `MyHashTable<String, String> synonymMap`.
   - [`ProfNotesParser.parse`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/ProfNotesParser.java#L53-L94) classifies each directive (`EXCLUDE`, `MODIFIED`, `BOOST`, `STYLE_PREFERENCE`).
   - [`PyqAnalyzerService.injectModifiedProfTopics`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L944-L975) injects newly added/modified topics (`MODIFIED`) not already present in the syllabus (`jaccard < 0.45`).
3. **Complexity**: $O(T + D \cdot T)$ where $T$ is syllabus topics and $D$ is directives.

### Phase 6: PYQ Preprocessing (Splitting, Noise Removal, Deduplication, Parsing & Subject Validation)
1. **Input**: Uploaded `papers` + Stage-1 enriched `paperTargetProfile` + `syllabusTopics` + `paperOverrides`.
2. **Processing** inside [`PaperPreprocessor.processPapers`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PaperPreprocessor.java#L105-L255):
   - Splits multi-exam PDFs via `splitIntoExamSegments` (inheriting metadata across continuation pages).
   - Strips repeated headers/footers via `DocumentNoiseFilter`.
   - Computes 3-tier fingerprints (`exactHash` SHA-256, `normHash` SHA-256, 4-word shingles Jaccard $\ge 0.88$) stored in `MyHashTable`s to reject duplicate papers **before** counting question frequency.
   - Extracts questions via [`PyqQuestionParser.parseCleanedPages`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqQuestionParser.java#L128-L293) (marks, year, session, OR groups, parent stems, question type/intent, extraction confidence, and same-session deduplication).
   - Validates relevance against `paperTargetProfile` (`ACCEPTED`, `REJECTED_UNRELATED`, `AMBIGUOUS`).
   - Afterward, `TextNormalizer.learnAcronymsFromText` runs on **accepted** questions only (`PyqAnalyzerService.java#L787-L789`).
3. **Complexity**: $O(P \cdot L_p + S^2)$ for $P$ paper segments, $L_p$ lines per paper, and $S$ shingle sets compared pairwise.

### Phase 7: Feature Extraction & TF-IDF Vectorization
1. **Input**: Accepted `ParsedQuestion`s ($N$), `syllabusTopics` ($T$), and `directives` ($D$).
2. **Processing** ([`PyqAnalyzerService.java#L89-L138`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L89-L138)):
   - [`TextNormalizer.extractContentTokens`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/TextNormalizer.java#L152-L183) lowercases, strips stopwords, expands aliases/acronyms, and stems tokens. Words are inserted into `Trie domainTrie`.
   - [`TextNormalizer.extractNgramFeatures`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/TextNormalizer.java#L188-L208) builds unigrams, bigrams (`a_b`), and trigrams (`a_b_c`).
   - [`TfIdfVectorizer`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/TfIdfVectorizer.java#L58-L91) computes corpus document frequencies in `MyHashTable<String, Integer>` and builds L2-normalized `SparseVector`s.
3. **Complexity**: $O((N + T + D) \cdot \bar{f})$ where $\bar{f}$ is average n-gram features per item.

### Phase 8: Pairwise Similarity Graph & Cohesion-Guarded DSU Clustering
1. **Input**: $N$ question `SparseVector`s, content token sets, phrase sets, and question intents.
2. **Processing** ([`PyqAnalyzerService.java#L140-L215`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L140-L215)):
   - Builds dense matrices `simMatrix[N][N]`, `containmentMatrix[N][N]`, and `phraseMatrix[N][N]`.
   - Adds candidate edges `[i, j]` meeting `intentOk && combined >= threshold` (`0.42` cross-paper, `0.82` same-paper).
   - Sorts `candidateEdges` descending by similarity (`List.sort` / TimSort).
   - Iterates edges and unions `u, v` in `DisjointSetUnion` **only if** `passesClusterCohesion` confirms every pair $(a, b)$ across the two components is intent-compatible and has $\text{simMatrix}[a][b] \ge 0.32$.
3. **Complexity**: $O(N^2 \cdot \bar{f} + E \log E + E \cdot N)$ worst case (detailed in Section 11).

### Phase 9: Directive Mapping, Syllabus Alignment, Scoring & Top-K Selection
1. **Processing** ([`PyqAnalyzerService.java#L217-L484`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L217-L484)):
   - Matches directives to syllabus topics (`sim >= 0.26`), updates `profStatus`, then scores each cluster against every syllabus topic via `computeConceptMatch` (`cos`, `jaccard`, `containment`, substring bonus), classifying alignment (`CONFIRMED_IN_SYLLABUS`, `PROBABLY_IN_SYLLABUS`, `AMBIGUOUS`, `OUTSIDE_SYLLABUS`, `EXCLUDED_BY_PROF`, `NEWLY_MODIFIED`).
   - Computes 6 normalized score components summing to `priorityScore` $\in [0, 100]$, assigns `priorityTier`, and inserts active clusters into `TopKHeap<QuestionCluster>`.
   - Links top-$K$ results to textbook pages via [`InvertedIndex.findSupportingPages`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/InvertedIndex.java#L343-L468).

### Phase 10: Unit Weightage, Gap Detection & Final Response
1. **Processing** ([`PyqAnalyzerService.java#L486-L653`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L486-L653)):
   - Aggregates `matchedQuestionCount` and `totalMarksSeen` per unit (`UnitAnalysis`), marks untested/infrequent/prof-modified topics as gaps, generates clearly flagged `SYNTH-*` practice prompts (`syntheticPrompt = true`, `repeatCount = 0`) ranked by a second `TopKHeap<>(10)`, and returns `AnalyzePyqResponse`.

---

## 4. Main Data Structures and Algorithms

### Consolidated Reference Table

| Data structure / Algorithm | Custom or Built-in | Java Implementation | System Phase | Purpose | Why Selected | Complexity (Time / Space) |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Custom Hash Table** (Polynomial Rolling Hash + Separate Chaining) | **Custom** | [`MyHashTable.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/MyHashTable.java) | Noise Filter, Acronym Map, Paper Dedup, TF-IDF, Inverted Index | $O(1)$ expected key-value lookups (`String` & generic keys) | Demonstrates custom hashing, collision chaining, and load-factor resizing (`0.75`) | Lookup/Insert: $O(L_k)$ avg, $O(n \cdot L_k)$ worst; Space: $O(n + B)$ |
| **Disjoint Set Union (Union-Find)** | **Custom** | [`DisjointSetUnion.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/DisjointSetUnion.java) | Question Clustering | Merge equivalent question variations into clusters | Near-constant `find`/`union` with path compression + union by rank | $O(\alpha(N))$ amortized per op; Space: $O(N)$ |
| **Top-K Binary Min-Heap** | **Custom** | [`TopKHeap.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/TopKHeap.java) | Ranking, Gap Prompts, Trie Autocomplete, Textbook Search | Maintain top-$K$ highest-scoring items from $C$ clusters | Keeps memory $O(K)$ and avoids sorting all $C$ items when $K \ll C$ | $O(C \log K + K \log K)$; Space: $O(K)$ |
| **TF-IDF Vectorizer & Sparse Cosine** | **Custom** | [`TfIdfVectorizer.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/TfIdfVectorizer.java) | Feature Vectorization, Similarity, Alignment | Represent questions/topics as weighted sparse vectors | Emphasizes rare technical terms and bigrams/trigrams (`1.35x` boost) | Vectorize: $O(\bar{f})$; Cosine: $O(\min(|A|,|B|))$ |
| **Trie (Prefix Tree)** | **Custom** | [`Trie.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/Trie.java) | Vocabulary Telemetry & Textbook Autocomplete | Store unique domain tokens; prefix-based word suggestions | Fast $O(m)$ prefix lookup without scanning vocabulary | Insert/Find: $O(m)$; Collect: $O(\text{subtree} \cdot \log K)$ |
| **Bloom Filter** | **Custom** | [`BloomFilter.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/BloomFilter.java) | Textbook Supporting-Page Lookup | Fast negative membership filter (`mightContain`) | Avoids hash-table lookup for absent words in $O(k)$ ($k=5$ seeds) | $O(k \cdot m)$; Space: $O(\text{bits})$ |
| **Levenshtein Edit Distance (DP)** | **Custom** | [`EditDistance.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/EditDistance.java) | Subject Matching & Typo Tolerance | Fuzzy matching of subject titles and OCR prefix typos | Quantifies single-character OCR/spelling errors deterministically | $O(|s_1|\cdot|s_2|)$ time & space |
| **Jaccard & Containment Similarity** | **Custom** | [`PyqAnalyzerService.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L1053-L1074), [`PaperPreprocessor.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PaperPreprocessor.java#L536-L546) | Near-Dup Papers, Clustering, Alignment | Measure set overlap and subset containment | Containment catches short vs. long question pairs where Jaccard drops | $O(\min(|A|,|B|))$ |
| **Pairwise Similarity Matrix & Edge List** | **Built-in arrays + `ArrayList`** | `double[][] simMatrix`, `List<int[]> candidateEdges` in `PyqAnalyzerService` | Clustering | Store pairwise similarities and sort edges before DSU | Needed for complete-linkage `passesClusterCohesion` lookup in $O(1)$ | $O(N^2)$ space & build time |
| **SHA-256 + 4-Word Shingles** | **Built-in `MessageDigest` + `HashSet`** | [`PaperPreprocessor.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PaperPreprocessor.java#L520-L566) | Duplicate Paper Detection | Exact, normalized, and near-duplicate paper detection | Handles renamed files and digital vs. scanned copies of the same exam | $O(W)$ per paper |
| **TimSort (`List.sort`)** | **Built-in Java (`Collections.sort`)** | Used in `SubjectLocator`, `PyqAnalyzerService`, `TopKHeap.getSortedResults` | Candidate/Edge/Result Sorting | Order subjects, similarity edges, variations, and final top-$K$ | Optimal stable comparison sort ($O(n \log n)$) | $O(n \log n)$ |
| **FSM Segmentation + Regex Parsing** | **Custom FSM + Built-in `Pattern`/`Matcher`** | `DocumentSegmenter`, `SyllabusParser`, `PyqQuestionParser` | Layout Segmentation & Parsing | Classify curriculum blocks & extract question boundaries | Deterministic structure parsing without LLM dependency | $O(L \cdot \bar{w})$ |
| **Collections (`HashMap`, `HashSet`, `ArrayList`, `TreeMap`)** | **Built-in (`java.util`)** | Used across `PyqAnalyzerService`, `InvertedIndex`, `SyllabusParser` | Aggregation, grouping, caching | Dynamic lists, unit maps, sorted page caches | Standard thread-safe/clean containers where custom DS isn't needed | Standard Java bounds |

### Deep Implementation Notes for Core Custom DSA Classes

1. **`MyHashTable<K, V>`** ([`MyHashTable.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/MyHashTable.java)):
   - **How it works**: Array of `Node<K, V>` linked-list buckets (default capacity `16`, `LOAD_FACTOR = 0.75`). For `String` keys (`#L35-L45`), computes a polynomial rolling hash with base $p = 131$ and modulus $m = 1{,}000{,}000{,}009$:
     $$H(s) = \left(\sum_{i=0}^{|s|-1} (\text{char}(i) + 1) \cdot p^i\right) \bmod m$$
     mapped via `Math.floorMod((int) hash, buckets.length)`. When `size / buckets.length > 0.75`, `resize()` doubles `buckets.length` and re-hashes all nodes.
   - **Limitations**: Separate chaining degrades to $O(n)$ on adversarial hash collisions; `buckets` isn't prime-enforced.

2. **`DisjointSetUnion`** ([`DisjointSetUnion.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/DisjointSetUnion.java)):
   - **How it works**: `int[] parent` and `int[] rank` initialized to `parent[i] = i, rank[i] = 0`. Recursive `find(x)` applies **path compression** (`parent[x] = find(parent[x])`). `union(a, b)` attaches the shorter-rank tree under the taller-rank tree (**union by rank**), incrementing `rank` only on tie.
   - **Why selected & limitation**: Standard DSU is transitive ($A \sim B, B \sim C \implies A \sim C$), which causes false chaining. `PyqAnalyzerService` fixes this with `passesClusterCohesion(...)` before calling `dsu.union(u, v)`.

3. **`TopKHeap<T>`** ([`TopKHeap.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/TopKHeap.java)):
   - **How it works**: Fixed-capacity array `Object[k]` representing a **min-heap** ordered by `ToDoubleFunction<T> scoreExtractor`. When `size < k`, inserts at `heap[size]` and runs `heapifyUp`. When full, compares `score > scoreOf(0)` (the *weakest* item in the current top-$K$): if stronger, overwrites root `heap[0]` and runs `heapifyDown(0)`. `getSortedResults()` sorts the $K$ retained items descending.

4. **`Trie` & `BloomFilter` — Exact Role in PYQ vs. Textbook Search**:
   - **Important distinction for the examiner**:
     - During `PyqAnalyzerService.analyze(...)`, `Trie domainTrie` is populated with all syllabus & question content tokens (`#L95, #L117`) and **only** reports `uniqueWordCount` and `nodeCount` in `PyqDsaTelemetry` (`#L640-L641`); it is **not** queried during PYQ clustering.
     - `BloomFilter` is **not** used directly inside `PyqAnalyzerService`; it lives inside `InvertedIndex` (`InvertedIndex.java#L125, #L365`) and **does** participate in the PYQ workflow when `PyqAnalyzerService` calls `invertedIndex.findSupportingPages(...)` (`#L483, #L592`) to link textbook pages to top questions and gaps!
   - **DFS (`Trie.collect`)**: Recursive depth-first traversal (`Trie.java#L88-L97`) is used inside `Trie.suggest(prefix, limit)` for search autocomplete (`/api/suggest`), **not** for syllabus selection.

5. **`TfIdfVectorizer`** ([`TfIdfVectorizer.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/TfIdfVectorizer.java)):
   - Stores document frequencies in `MyHashTable<String, Integer>`.
   - Weight formula (`#L81-L88`):
     $$w(t, d) = \big(1 + \log_{10}(\text{tf}_{t,d})\big) \cdot \left(\log_{10}\left(1 + \frac{N_{\text{docs}}}{\text{df}_t + 1}\right) + 0.5\right) \cdot \text{boost}(t)$$
     where $\text{boost}(t) = 1.35$ if `t.contains("_")` (bigram or trigram), else $1.0$.
   - `SparseVector.cosineSimilarity(other)` iterates over the **smaller** map (`#L41`) for $O(\min(|A|,|B|))$ dot product.

---

## 5. Subject-Aware Syllabus Selection — Deep Analysis

### How Multi-Subject Recognition, Discovery & Isolation Work
1. **FSM Block Segmentation ([`DocumentSegmenter.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/DocumentSegmenter.java))**:
   - Distinguishes **course catalog tables** (`COURSE_CATALOG` via `isCourseCatalogPage` `#L420-L433`: checks catalog headers like `Course Structure` + $\ge 2$ subject rows, or $\ge 4$ tabular subject rows) from **actual syllabus sections** (`SUBJECT_HEADER`, `#L444-L515`: requires `CODE: Title` / `Course Code:` / prominent bold large-font heading **AND** `hasSyllabusContextAhead` `#L522-L539` checking the next 45 lines for `Teaching Scheme`, `Objectives`, `Outcomes`, `Unit`, or `Section`).
   - Also ignores dotted TOC lines (`.*(?:\.{3,}|_{3,})\s*\d{1,3}$`).
2. **Catalog Discovery ([`SubjectCatalogDiscovery.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SubjectCatalogDiscovery.java))**:
   - Stores discovered subjects in a `Map<String, DiscoveredSubject> catalogByKey` (normalized code key) and `List<DiscoveredSubject> detailedSections`, then merges them into `List<DiscoveredSubject>` (`#L113-L246`).
   - Independently tracks `fullStartPage..fullEndPage` vs. `theoryStartPage..theoryEndPage`, `unitCount`, `practicalCount`, `aliases` (auto-generated initials + expanded abbreviations), and `detailedSyllabusAvailable`.
   - Handles vertically offset tall-cell table titles by checking unclaimed `i - 1` lines in `COURSE_CATALOG` (`#L139-L152`).
3. **Scoring, Sorting & Selection ([`SubjectMatcher.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SubjectMatcher.java) & [`SubjectLocator.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SubjectLocator.java))**:
   - **Sorting**: `SubjectLocator.locateSubject` (`#L194-L197`) sorts `List<SubjectCandidate>` using Java's `List.sort` (TimSort) by `matchScore` descending, tie-broken by `detailedSyllabusAvailable` descending.
   - **Exact Subject-Matching Formula (`SubjectMatcher.scoreMatch`, `#L102-L216`)**:
     - Expand abbreviations via `MyHashTable SUBJECT_ABBREVS` (`ds`, `oop`, `dbms`, `os`, `ads`, etc.).
     - **Code score**:
       - Exact normalized code match (`targetCode.equals(candCode)`): `codeScore = 0.65`, `exactCode = true`.
       - OCR-tolerant (`O↔0`, `I/L↔1`) or `isPrefixOnlyOcrMatch` (identical numeric digits, `EditDistance(prefixA, prefixB) <= 1` — so `CS301` and `CS302` never fuzzy-match): `codeScore = 0.50`, `fuzzyCode = true`.
       - Otherwise if both codes exist and differ: `conflictingCode = true`.
     - **Title score**: Tokenize both expanded titles (removing stop words, stripping trailing `'s'` for words $> 4$ chars). Count `hits` (exact token match or `EditDistance <= 1` for tokens $\ge 4$ chars):
       $$\text{titleScore} = 0.55 \cdot \text{Jaccard} + 0.45 \cdot \text{Containment}$$
       Boosted to $\ge 0.98$ on exact normalized title equality, or $\ge 0.80$ on substring containment.
     - **Context bonus** (`contextBonus`): `+0.06` matching semester (`-0.08` mismatch), `+0.05` matching branch, `+0.05` matching scheme.
     - **Combined score**:
       - If `exactCode`: $\min(1.0,\; 0.65 + 0.35 \cdot \text{titleScore} + \max(0, \text{contextBonus}))$
       - Else if `fuzzyCode`: $\min(1.0,\; 0.50 + 0.45 \cdot \text{titleScore} + \max(0, \text{contextBonus}))$
       - Else if `conflictingCode`: $\max(0.0,\; 0.45 \cdot \text{titleScore} - 0.30)$
       - Else: $\text{clamp}(\text{titleScore} + \text{contextBonus},\; 0,\; 1)$
   - **Thresholds & Ambiguity**:
     - `subjectAcceptanceThreshold = 0.35`, `subjectAmbiguityMargin = 0.10`.
     - If top match is catalog-only (`!detailedSyllabusAvailable`) with score $\ge 0.35$: sets `subjectUnavailable = true` and refuses fallback to any other subject.
     - If top match $< 0.35$, or if two detailed subjects are within `0.10` margin (or both $\ge 0.68$ with no code): sets `requiresConfirmation = true`.
4. **Stage 2 Isolation & PYQ Validation**:
   - [`SyllabusParser.parseSegmentedBlocks`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SyllabusParser.java#L118-L133) filters out `COURSE_OBJECTIVES`, `COURSE_OUTCOMES`, `TEACHING_SCHEME`, `TEXTBOOK_REFERENCES`, `PRACTICAL_LIST`, `PROJECT_LIST`, and `OUTCOME_MAPPING_MATRIX` when `analysisScope == "THEORY"`.
   - [`PaperPreprocessor.evaluateSubjectRelevance`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PaperPreprocessor.java#L402-L477) validates every PYQ segment against the Stage-1 enriched `SubjectProfile` using `SubjectMatcher` + syllabus token overlap (`topicOverlap`).

### Worked Example (`OOP Java`, `DBMS`, `Computer Networks` → User selects `OOP Java`)
- Target: `subject = "OOP Java"`, `subjectCode = ""`. Expanded: `"object oriented programming java"`.
- Candidate 1 (`ML2303: Object Oriented Programming`): `tTokens = {object, oriented, programming, java}`, `cTokens = {object, oriented, programming}` → `hits = 3`, `Jaccard = 3/4 = 0.75`, `Containment = 3/3 = 1.0`, `titleScore = 0.55(0.75) + 0.45(1.0) = 0.8625` (also `"object oriented programming"` is a substring of `"object oriented programming java"` → boosted to `0.86`).
- Candidate 2 (`ML2302: Database Management Systems`): `hits = 0` → `score = 0.0`.
- Candidate 3 (`CS401: Computer Networks`): `hits = 0` → `score = 0.0`.
- Sorted list: `[ML2303 (0.86), ML2302 (0.0), CS401 (0.0)]` → `ML2303` selected cleanly without ambiguity.

### Important PPT Diagram Audit: `PDF → Subjects → Units → Topics`
- **Is it an actual tree data structure in code?** **No.** That diagram is a **conceptual hierarchy**, not an implemented tree (`Node` with `children` pointers) or DFS traversal.
- **What the code actually uses**:
  - `DocumentSegmenter` emits a flat `List<SegmentedBlock>` tagged with `activeSubjectCode`, `activeSubjectName`, and `activeUnit`.
  - `SubjectCatalogDiscovery` stores subjects in a `Map<String, DiscoveredSubject>` + `List<DiscoveredSubject>`.
  - `SubjectLocator` scores and sorts `List<SubjectCandidate>` using `List.sort` + `Comparator`.
  - `SyllabusParser` returns a flat `List<SyllabusTopic>` where each `SyllabusTopic` carries `unitName`, `parentTopic`, and `List<String> subtopics`.
- **Is $O(T)$ single-pass complexity accurate?** **Only partially.** Scanning blocks is $O(B)$, but the complete subject-selection pipeline is $O(B + C \cdot \bar{w}^2_{\text{edit}} + C \log C)$, because `SubjectMatcher` compares title token sets using nested loops with `EditDistance` and `SubjectLocator` sorts candidates in $O(C \log C)$.

```mermaid
flowchart TD
    A["CleanedPage List"] --> B["DocumentSegmenter FSM: O(B)"]
    B --> C["SubjectCatalogDiscovery: Map & List of DiscoveredSubject"]
    C --> D["SubjectMatcher.scoreMatch (HashTable abbrevs + EditDistance)"]
    D --> E["List.sort by matchScore desc: O(C log C)"]
    E -->|detailedSyllabusAvailable == false| F["Flag subjectUnavailable = true (Stop, no fallback)"]
    E -->|Ambiguous tie| G["Flag requiresConfirmation = true"]
    E -->|Selected subject| H["SyllabusParser.parseSegmentedBlocks -> List of SyllabusTopic"]
```

---

## 6. Document Noise Removal

### How Noise Is Detected and Removed
Implemented in [`DocumentNoiseFilter.filterPages`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/DocumentNoiseFilter.java#L163-L250) and [`PyqQuestionParser`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqQuestionParser.java#L21-L45):

1. **Metadata Extraction First**: Before stripping anything, `parsePageMetadata` scans the top 22 lines of each page to extract `subjectCode`, `subjectName`, `examYear`, `session`, `semester`, `branch`, `curriculumScheme`, `duration`, and `maxMarks`.
2. **Frequency + Edge-Position Hashing**:
   - Each line is normalized via `normalizeLineForFrequency` (replacing dates with `<DATE>`, page numbers with `page <N>`, digits with `<N>`).
   - `MyHashTable<String, LineOccurrenceStats>` counts distinct pages and `edgeHits` (line index in top 4 / bottom 4, OR `y <= 0.12 * pageHeight` / `y >= 0.87 * pageHeight` from `PageBlock` geometry).
   - Lines appearing on $\ge \max(2, P/2)$ pages with `edgeHits >= 2` at an edge position are removed **unless** protected by `QUESTION_GUARD_PATTERN` (`Q1`, `Question 1`, `1.`, `1(a)`, `A)`).
3. **Regex & Boilerplate Guards**:
   - `UNIVERSAL_NOISE_PATTERN` removes institute/university names, trust names, accreditation (`NAAC`, `NBA`, `AICTE`), `Instructions to Candidate`, `All questions are compulsory`, `P.T.O.`, watermarks, copyright, `Seat/Roll No`, `Rev No.`, `FF No.`, `Issue No.`, and `CO BT* / Level Max`.
   - `TABLE_HEADER_ONLY_PATTERN` removes column-header-only lines (`Q.No | Marks | CO | BT | Level`).
   - Standalone printed page numbers at page edges (`\d{1,4}` or Roman numerals) are stripped.
4. **Distinguishing Genuine Questions from Instructions**:
   - [`PyqQuestionParser`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqQuestionParser.java#L160-L280) applies `SECTION_INSTRUCTION_PREFIX`, `HEADER_BOILERPLATE_CONTAINS`, and `looksLikeGenuineUnnumberedQuestion(cleanedLead)` (requires length $\ge 18$, $\ge 4$ words, not starting with `questions|solve|attempt|answer|max|marks|level|note|instructions`, and containing `?` or an academic exam verb like `explain|compare|implement|calculate|derive`).

### Tracing `"Solve the following two compulsory questions."`
- In `DocumentNoiseFilter`: `UNIVERSAL_NOISE_PATTERN` (`DocumentNoiseFilter.java#L139`) matches `solve\s*the\s*following\s*(?:two|three|any)?\s*compulsory\s*questions?` and increments `removedCount`.
- Even if passed straight to `PyqQuestionParser`: `SECTION_INSTRUCTION_PREFIX` (`#L37-L40`) strips it to empty string `""` before question accumulation, and `HEADER_BOILERPLATE_CONTAINS` (`#L29`) + `looksLikeGenuineUnnumberedQuestion` (`#L418-L426`) also reject it.
- **Why false positives still occur on messy scans**: If OCR merges words outside the handled tokens (e.g., `"Attemptanytwo"` without spaces) or splits an instruction across two lines so line 2 becomes `"questions out of three."` without a covered regex, or if an unnumbered line has $\ge 4$ words and contains a verb like `"write"`, it can slip into `currentBody`.

### Before-and-After Example
- **Before**:
  ```text
  Vishwakarma Institute of Technology Issue 01 : Rev No. 01 : Dt. 05/02/26
  Instructions to Candidate: 1. All questions are compulsory.
  Q. No | Question | CO | BT | Max Marks
  Q1. Explain Stack operations. [8]
  Dept. CSE(AI&ML) Syllabus   1
  ```
- **After (`DocumentNoiseFilter` + `PyqQuestionParser`)**:
  - Metadata captured: `subject/date/institute` parsed if present.
  - Noise lines stripped: `4` lines (`Vishwakarma...`, `Instructions...`, `Q. No | ...`, `Dept... 1`).
  - Clean question retained: `Q1` → `"Explain Stack operations."`, `marks = 8`.

---

## 7. Duplicate Paper Detection

Implemented in [`PaperPreprocessor.processPapers`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PaperPreprocessor.java#L124-L238):

- **Why required before frequency counting**: If a student uploads the same 2024 paper twice (or as both a digital PDF and a scanned PDF), counting raw occurrences would inflate `uniqueFrequency` to 2 or 3, distorting ranking.
- **3-Tier Fingerprinting Pipeline**:
  1. **Tier 1 — Exact Hash**: `SHA-256` (`MessageDigest`) of raw concatenated page text, looked up in `MyHashTable<String, String> exactHashes`. Catches identical re-uploads or renamed files.
  2. **Tier 2 — Normalized Hash**: `SHA-256` of `cleanedCombined` lowercased with punctuation removed and whitespace collapsed (`normalizeForFingerprint`), looked up in `MyHashTable<String, String> normalizedHashes`. Catches digital re-exports with changed headers/footers or spacing.
  3. **Tier 3 — Near-Duplicate Shingles**: Builds 4-word shingles (`buildWordShingles(norm, 4)`, `#L520-L534`) and compares Jaccard similarity against previously accepted papers (`seenShingles`). If `jaccard >= 0.88` (`nearDuplicatePaperJaccardThreshold`, [`PyqAnalyzerProperties.java#L21`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerProperties.java#L21)), the paper is marked `DUPLICATE_REMOVED`. This catches **scanned vs. digital** versions of the same exam where minor OCR errors break exact hashing.
- Accepted papers register their hashes/shingles into the hash tables/list; rejected duplicates never contribute questions to `acceptedQuestions`.

---

## 8. Question Similarity and Clustering — Deep Analysis

### Feature Extraction & Numerical Representation
1. **Normalization (`TextNormalizer.extractContentTokens`, `#L152-L183`)**:
   - Lowercases text, removes `'s` and non-alphanumeric chars (keeping `+`, `-`), drops stop words (`STOP_WORDS`), expands acronyms/synonyms via `MyHashTable synonymMap`, and applies suffix stemming (`stem(token)`).
2. **N-gram Features (`TextNormalizer.extractNgramFeatures`, `#L188-L208`)**:
   - Emits unigrams, bigrams (`a_b`), and trigrams (`a_b_c`) when adjacent tokens differ.
3. **Sparse TF-IDF Vectors (`TfIdfVectorizer`, `#L58-L91`)**:
   - Computes corpus-wide $\text{df}_t$ in `MyHashTable`, vectorizes each question into `Map<String, Double>` with `1.35x` weight boost for multi-word n-grams (`_`), and precomputes the L2 norm $\lVert \mathbf{v} \rVert_2$.

### Pairwise Similarity Formulas ([`PyqAnalyzerService.java#L140-L194`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L140-L194))
For every question pair $(i, j)$ with $i < j$:
- **Cosine Similarity**: $\text{cos}(i,j) = \frac{\mathbf{v}_i \cdot \mathbf{v}_j}{\lVert \mathbf{v}_i \rVert_2 \lVert \mathbf{v}_j \rVert_2}$
- **Jaccard Similarity**: $\text{jac}(i,j) = \frac{|S_i \cap S_j|}{|S_i \cup S_j|}$
- **Containment Similarity**: $\text{cont}(i,j) = \frac{|S_i \cap S_j|}{\min(|S_i|, |S_j|)}$
- **Intent Compatibility (`areIntentsCompatible`, `#L875-L893`)**: Classifies each question into `COMPARISON`, `IMPLEMENTATION`, `DERIVATION`, `NUMERICAL`, `OPERATIONS`, `DEFINITION`, or `CONCEPTUAL`. `COMPARISON`, `IMPLEMENTATION`, and `DERIVATION` cannot merge with other intents; `NUMERICAL` can merge with non-numerical only if `sharesPhrase && containment >= 0.45`.
- **Combined Similarity**:
  $$\text{sim}(i, j) = \text{clamp}\Big(0.48 \cdot \text{cos} + 0.22 \cdot \text{jac} + 0.30 \cdot \text{cont} + \mathbb{1}_{\text{sharesPhrase}}\cdot 0.10 + \mathbb{1}_{\text{sameIntent}}\cdot 0.04 - \mathbb{1}_{\neg\text{intentOk}}\cdot 0.28 - \mathbb{1}_{\text{negMismatch}}\cdot 0.20,\; 0,\; 1\Big)$$
- **Edge Threshold**: Added to `candidateEdges` if `intentOk && sim >= threshold`, where `threshold = 0.82` (same paper) or `0.42` (cross paper).

### Graph Representation & Clustering with DSU
- **Graph representation**: There is **no** adjacency list. Pairwise scores are stored in three $N \times N$ matrices (`double[][] simMatrix`, `double[][] containmentMatrix`, `boolean[][] phraseMatrix`), and qualifying pairs `[i, j]` are stored in `List<int[]> candidateEdges`.
- **Sorting**: `candidateEdges.sort(...)` (Java's TimSort) orders edges **descending** by `simMatrix[b[0]][b[1]]` so strongest matches merge first.
- **Cohesion Guard (`passesClusterCohesion`, `#L895-L929`)**: Before calling `dsu.union(u, v)`, checks **every pair** $(a \in \text{cluster}(u),\; b \in \text{cluster}(v))$: if any pair fails `areIntentsCompatible` or has `simMatrix[a][b] < 0.32` (`minClusterCohesion`), the merge is rejected (`cohesionRejections++`). This prevents transitive false merges ($A \sim B$ and $B \sim C$ merging $A$ with unrelated $C$).

### Worked Example (6 Questions)
Suppose we have 6 extracted questions:
- $Q_0$ (2022): *"Explain PUSH and POP operations using a stack."* (`OPERATIONS`, `{push, pop, stack, operat}`)
- $Q_1$ (2023): *"Describe stack operations with an example."* (`OPERATIONS`, `{stack, operat}`)
- $Q_2$ (2024): *"Differentiate stack and queue."* (`COMPARISON`, `{stack, queue}`)
- $Q_3$ (2024): *"Implement a stack using a linked list."* (`IMPLEMENTATION`, `{stack, link, list}`)
- $Q_4$ (2022): *"Explain AVL Tree rotations with examples."* (`OPERATIONS`, `{avl, tree, rotat}`)
- $Q_5$ (2024): *"Describe AVL Tree rotations and balancing."* (`OPERATIONS`, `{avl, tree, rotat, balanc}`)

1. **Pairwise checks**:
   - $(Q_0, Q_1)$: both `OPERATIONS`, share `stack_operat` bigram, high containment (`2/2 = 1.0`) → `sim >= 0.42` → edge added.
   - $(Q_4, Q_5)$: both `OPERATIONS`, share `avl_tree`, `tree_rotat` → `sim >= 0.42` → edge added.
   - $(Q_0, Q_2)$ / $(Q_1, Q_2)$: `OPERATIONS` vs `COMPARISON` → `intentOk = false` → rejected!
   - $(Q_0, Q_3)$ / $(Q_1, Q_3)$: `OPERATIONS` vs `IMPLEMENTATION` → `intentOk = false` → rejected!
2. **Edge sorting & DSU**:
   - Edge $(Q_4, Q_5)$ and $(Q_0, Q_1)$ pass `passesClusterCohesion` ($\ge 0.32$) → `dsu.union(4, 5)` and `dsu.union(0, 1)`.
3. **Final clusters (`dsu.getClusters()`)**: 4 clusters: `{Q0, Q1}`, `{Q2}`, `{Q3}`, `{Q4, Q5}`.

- **Complexity distinction**: DSU operations themselves are $O(N \cdot \alpha(N))$ across all merges, whereas the **clustering pipeline** is $O(N^2 \cdot \bar{f} + E \log E + E \cdot N)$ because of all-pairs similarity, edge sorting, and cohesion scanning.

---

## 9. Ranking and Practice Priority

Implemented in [`PyqAnalyzerService.java#L382-L484`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L382-L484) using weights from [`PyqAnalyzerProperties.java#L40-L45`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerProperties.java#L40-L45):

### Exact Default Weights (Sum = 100.0)
| Signal | Weight | Normalization Formula |
| :--- | :--- | :--- |
| Unique exam frequency | `34.0` | `repeatNorm = min(1.0, 0.45 * (freq / totalAcceptedPapers) + 0.55 * min(1.0, (freq - 1) / 3.0))` |
| Marks weightage | `18.0` | `marksNorm = min(1.0, avgMarks / 12.0)` |
| Recency & consistency | `14.0` | `0.60 * max(0.20, 1.0 - (latestYear - mostRecent) * 0.16) + 0.40 * min(1.0, freq / span + 0.25)` |
| Syllabus alignment | `14.0` | `0.0` if `OUTSIDE_SYLLABUS`; `0.55` if no syllabus; else `min(1.0, bestTopicScore / 0.65)` |
| Cohesion & extraction | `8.0` | `0.55 * cohesion + 0.45 * avgExtractionConf` |
| Professor emphasis | `12.0` | `min(1.0, (profBoosted ? 0.75 : 0) + (styleMatched ? 0.25 : 0))` |

$$\text{priorityScore} = \min\big(100.0,\; \text{round}_1(\text{repeatScore} + \text{marksScore} + \text{recencyScore} + \text{syllabusScore} + \text{cohesionScore} + \text{profBoostScore})\big)$$

### Numerical Example
Suppose a question on *Banker's Algorithm* appeared in **2022, 2023, 2024** (`freq = 3` out of `totalAcceptedPapers = 3`), `avgMarks = 10`, `bestTopicScore = 0.65`, `cohesion = 0.85`, `avgExtractionConf = 0.90`, `profBoosted = true`, `styleMatched = true`:
- `repeatNorm = 0.45*(3/3) + 0.55*(2/3) = 0.8167` → `repeatScore = 27.8`
- `marksNorm = 10/12 = 0.8333` → `marksScore = 15.0`
- `recencyNorm = 0.60*(1.0) + 0.40*min(1.0, 3/3 + 0.25) = 1.0` → `recencyScore = 14.0`
- `syllabusNorm = 0.65/0.65 = 1.0` → `syllabusScore = 14.0`
- `qualityNorm = 0.55(0.85) + 0.45(0.90) = 0.8725` → `cohesionScore = 7.0`
- `profNorm = 0.75 + 0.25 = 1.0` → `profBoostScore = 12.0`
- **Total**: `27.8 + 15.0 + 14.0 + 14.0 + 7.0 + 12.0 = 89.8 / 100` (`PROF_FOCUS` / `MUST_PRACTICE`).

### Why `TopKHeap` (Min-Heap) Instead of Alternatives
- **Array layout**: Root at `0`, parent of $i$ at $(i-1)/2$, children at $2i+1$ and $2i+2$.
- **Why not Max-Heap?** A max-heap over all $C$ clusters takes $O(C)$ space and $O(C + K \log C)$ time; a size-$K$ min-heap keeps only $K$ items in memory ($O(K)$) because the root `heap[0]` is always the *threshold* an incoming cluster must beat.
- **Why not full sort?** Full sort takes $O(C \log C)$ time and $O(C)$ space vs. $O(C \log K)$ time when $K \ll C$.
- **Why not Quickselect?** Quickselect mutates the array and requires $O(C)$ buffering, whereas `TopKHeap` streams items incrementally.
- **Important limitation**: `priorityScore` is a **historical practice priority**, **not** a probability of appearing in a future exam. Also, in the current code, when `totalAcceptedPapers == 1`, `freq / totalAcceptedPapers = 1 / 1 = 1.0`, giving single-paper questions `0.45 * 34 = 15.3` repeat points even when only 1 exam was uploaded.

---

## 10. Syllabus Gap Detection

Implemented in [`PyqAnalyzerService.java#L492-L599`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L492-L599):
- **Mapping & tracking**: Every non-excluded cluster with `bestTopicScore >= 0.26` (`probableSyllabusThreshold`) increments `primaryTopic.matchedQuestionCount` by `uniqueFrequency` and adds `sumMarks` to `totalMarksSeen` (`#L321-L324`).
- **Storage**: `unitTopicsMap` (`LinkedHashMap<String, List<SyllabusTopic>>`) groups topics by unit; `unitQuestionCounts` and `unitMarksTotals` (`HashMap`) aggregate unit stats.
- **Professor-modified topics**: `injectModifiedProfTopics` (`#L944-L975`) adds new `MODIFIED` topics under `"Prof Modified / Added"`. If unmatched in PYQs, `gapReason = "PROF_MODIFIED"` (`gapScore = 74.0`).
- **Gap selection & prompts**: Topics with `coverageStatus == "DUE_GAP"` (`matchedQuestionCount == 0`) or `gapReason` in `{"PROF_MODIFIED", "PROF_EMPHASIZED", "INFREQUENT"}` are inserted into `TopKHeap<QuestionCluster> gapHeap` (`K = 10`). `buildDeterministicGapPrompt` (`#L1124-L1136`) generates clearly marked prompts (`syntheticPrompt = true`, `repeatCount = 0`, `distinctYears = []`) so generated prompts are never confused with historical PYQs.
- **Example**: If `Unit 6: Hashing` topic `"Extendible hashing"` has `matchedQuestionCount == 0`, it gets `coverageStatus = "DUE_GAP"`, `gapReason = "NEVER_APPEARED"`, `gapScore = 42.0`, and prompt `"[Practice Prompt — Uncovered Syllabus Topic] Define and explain Extendible hashing (Unit 6: Hashing)."`.

---

## 11. Time and Space Complexity

Let:
- $L$ = total lines, $\bar{w}$ = average characters/words per line
- $n, B$ = entries and buckets in `MyHashTable`
- $C$ = discovered subject candidates
- $N$ = accepted parsed questions, $T$ = syllabus topics, $\bar{f}$ = average n-gram features per item
- $E$ = candidate similarity edges, $K$ = Top-$K$ limit

| Operation | Time Complexity | Space Complexity | Notes |
| :--- | :--- | :--- | :--- |
| `MyHashTable.hash` + `put`/`get` | $O(|k|)$ avg, $O(n \cdot |k|)$ worst | $O(n + B)$ | Polynomial loop over key length; amortized $O(1)$ resize at `0.75` load |
| `TfIdfVectorizer` build + vectorize | $O((N+T)\cdot\bar{f})$ | $O(V + (N+T)\cdot\bar{f})$ | $V$ = unique vocabulary size in `MyHashTable` |
| Sparse Cosine Similarity | $O(\min(|A|, |B|))$ | $O(1)$ extra | Iterates smaller `Map` |
| All-pairs question similarity | $O(N^2 \cdot \bar{f})$ | $O(N^2)$ | Stores `simMatrix`, `containmentMatrix`, `phraseMatrix` |
| Candidate edge sorting | $O(E \log E)$, $E \le \frac{N(N-1)}{2}$ | $O(E)$ | Java TimSort on `candidateEdges` |
| DSU (`find` + `union`) | $O(\alpha(N))$ amortized per op | $O(N)$ | Path compression + union by rank |
| Cohesion guard (`passesClusterCohesion`) | $O(N)$ per candidate edge check | $O(N)$ | Scans `dsu` + pairwise checks across `groupU × groupV`; $O(E \cdot N)$ worst case |
| Syllabus alignment | $O(C_{\text{clusters}} \cdot T \cdot \bar{f})$ | $O(T)$ | Compares each cluster to all $T$ topics |
| `TopKHeap` selection + sort | $O(C_{\text{clusters}} \log K + K \log K)$ | $O(K)$ | Min-heap of size $K$ |

**Actual bottlenecks**:
1. **PDF rendering + RapidOCR** (seconds per scanned page) dominates I/O/CPU when OCR is triggered.
2. **In-memory clustering** is quadratic $O(N^2 \cdot \bar{f})$ time and $O(N^2)$ memory (`simMatrix`), followed by $O(E \cdot N)$ cohesion checks. For typical course PYQ batches ($N \le 200$ questions), this runs in $< 50\text{ ms}$, but at $N > 2{,}000$ questions the dense matrix and cohesion scans would become the main compute bottleneck.

---

## 12. PPT Validation & Correctness Audit

*(Note: No `.ppt` or `.pptx` file is present in the repository; this audit evaluates the presentation diagrams and claims described in Sections 5 & 12 against the actual source code.)*

| Slide / Claim | Actual Code Reality | Verdict & Examiner Defense |
| :--- | :--- | :--- |
| **Subject Selection Tree (`PDF → Subjects → Units → Topics`)** | Conceptual hierarchy only. Code uses `DocumentSegmenter` FSM (`List<SegmentedBlock>`), `Map`/`List` in `SubjectCatalogDiscovery`, and flat `List<SyllabusTopic>` with `unitName` & `subtopics`. | **Conceptual diagram** — do not claim an implemented tree or DFS in subject selection. |
| **$O(T)$ single-pass subject selection** | `DocumentSegmenter` is single-pass $O(B)$, but `SubjectMatcher` runs `EditDistance` on title tokens and `SubjectLocator` sorts candidates in $O(C \log C)$. | **Correct to**: $O(B + C \cdot \bar{w}^2 + C \log C)$. |
| **Similarity Graph** | Represented as $N \times N$ matrices (`simMatrix`, `containmentMatrix`, `phraseMatrix`) + sorted `List<int[]> candidateEdges`, **not** an adjacency list. | Explain matrix + edge-list representation accurately. |
| **Union-Find (DSU) Clustering** | Implemented in `DisjointSetUnion` with path compression + union by rank + `passesClusterCohesion` complete-linkage guard. | **Accurate** — highlight the cohesion guard as the anti-chaining fix! |
| **Ranking Formula & Overall $O(N \log K)$** | `TopKHeap` is $O(C \log K)$, **not** the entire system. Full clustering is $O(N^2 \cdot \bar{f} + E \cdot N)$. Weights are `34 / 18 / 14 / 14 / 8 / 12`. | **Never** claim the whole analyzer is $O(N \log K)$ or $O(\alpha(N))$; report per-phase complexity. |
| **System Architecture** | Next.js UI → Next.js BFF (`/api/*`) → Spring Boot `SearchController` → `DocumentService` (PDFBox + RapidOCR) + `PyqAnalyzerService` + custom DSA. | **Accurate**. |

---

## 13. Viva Preparation (42 Implementation-Specific Q&As)

1. **Why did you select a Hash Table instead of an array?**
   - *Short*: Keys are variable-length strings (words, normalized lines, hashes), so array indexing requires hashing them into bucket indices for $O(1)$ average lookup.
   - *Deep*: Arrays only index by integer positions; `MyHashTable` maps arbitrary strings across noise counting, synonym expansion, deduplication, and inverted postings.
   - *Source*: [`MyHashTable.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/MyHashTable.java).

2. **How did you implement `MyHashTable`?**
   - *Short*: Separate chaining (`Node<K, V>[] buckets`) with polynomial rolling hashing for `String` keys and dynamic resizing at `0.75` load factor.
   - *Deep*: `put` walks the bucket linked list to update existing keys or prepends a new node, then doubles `buckets` in `resize()`.
   - *Source*: [`MyHashTable.java#L34-L68, #L166-L176`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/MyHashTable.java#L34-L68).

3. **Why did you choose polynomial rolling hashing?**
   - *Short*: It considers character order (`"ab"` $\neq$ `"ba"`) using prime base $131$ and modulus $1{,}000{,}000{,}009$ to spread strings uniformly across buckets.
   - *Deep*: Simple ASCII sums collide on anagrams; `hash = (hash + (char+1) * p^i) % m` avoids anagram collisions and uses `Math.floorMod` to prevent negative indices.
   - *Source*: [`MyHashTable.java#L34-L48`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/MyHashTable.java#L34-L48).

4. **How do you handle hash collisions and resizing?**
   - *Short*: Collisions chain via `Node.next` linked lists; when `size / buckets.length > 0.75`, `resize()` doubles the array and re-inserts all entries.
   - *Deep*: Keeping load factor $\le 0.75$ keeps expected chain length constant, and `maxChainLength()` exposes worst-case chain depth in telemetry.
   - *Source*: [`MyHashTable.java#L50-L68, #L137-L176`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/MyHashTable.java#L137-L176).

5. **Why is Union-Find (DSU) suitable for PYQ clustering?**
   - *Short*: Grouping reworded questions across exam papers is a dynamic connected-components problem where DSU merges pairs in nearly $O(1)$ amortized time.
   - *Deep*: Path compression flattens trees on `find`, union by rank keeps trees shallow, and `getClusters()` extracts final groups in one pass.
   - *Source*: [`DisjointSetUnion.java#L28-L61`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/DisjointSetUnion.java#L28-L61).

6. **How does your cohesion guard prevent false DSU merges?**
   - *Short*: Before `dsu.union(u, v)`, `passesClusterCohesion` checks every pair across both groups to verify intent compatibility and $\text{sim} \ge 0.32$.
   - *Deep*: Standard DSU suffers from transitive chaining ($A \sim B, B \sim C \implies A \sim C$). Complete-linkage checking rejects merges if any cross-group pair is dissimilar or incompatible.
   - *Source*: [`PyqAnalyzerService.java#L895-L929`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L895-L929).

7. **Why do you sort `candidateEdges` before running DSU?**
   - *Short*: Processing strongest similarity edges first ensures tight semantic pairs form core clusters before weaker edges are tested by the cohesion guard.
   - *Deep*: Greedy strongest-first ordering prevents an accidental weak edge from locking incompatible items together early.
   - *Source*: [`PyqAnalyzerService.java#L197-L213`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L197-L213).

8. **How is the similarity graph represented in code?**
   - *Short*: As $N \times N$ dense arrays (`simMatrix`, `containmentMatrix`, `phraseMatrix`) plus a sorted `List<int[]> candidateEdges` — not an adjacency list.
   - *Deep*: Matrices give $O(1)$ lookup during `passesClusterCohesion`, which checks arbitrary pairs $(a, b)$ across clusters.
   - *Source*: [`PyqAnalyzerService.java#L140-L197`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L140-L197).

9. **Why does the system use a Min-Heap instead of a Max-Heap for Top-K?**
   - *Short*: A size-$K$ min-heap keeps the *smallest* of the top-$K$ at `heap[0]`, letting us discard any item $\le$ `heap[0]` in $O(\log K)$ using only $O(K)$ memory.
   - *Deep*: A max-heap would require storing all $C$ clusters ($O(C)$ space) just to pop $K$ times; a min-heap acts as a rolling admission threshold.
   - *Source*: [`TopKHeap.java#L20-L30`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/TopKHeap.java#L20-L30).

10. **How does `TopKHeap` produce descending output if it is a Min-Heap?**
    - *Short*: `getSortedResults()` copies the $K$ retained elements into a `List` and sorts them descending in $O(K \log K)$.
    - *Deep*: Sorting only $K$ elements at the end is negligible compared to maintaining the min-heap over $C$ items.
    - *Source*: [`TopKHeap.java#L70-L77`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/TopKHeap.java#L70-L77).

11. **What is the difference between TF-IDF and Cosine Similarity?**
    - *Short*: TF-IDF turns text into a weighted numerical vector; Cosine Similarity measures the angle between two such vectors regardless of document length.
    - *Deep*: `TfIdfVectorizer.vectorize` computes $w_{t,d}$ using term frequency and inverse document frequency, while `cosineSimilarity` computes normalized dot product.
    - *Source*: [`TfIdfVectorizer.java#L36-L91`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/TfIdfVectorizer.java#L36-L91).

12. **Why combine Cosine, Jaccard, and Containment similarity instead of Cosine alone?**
    - *Short*: Cosine handles term rarity, Jaccard handles set symmetry, and Containment catches short questions that are subsets of longer worded ones.
    - *Deep*: If $Q_1$ is 3 keywords and $Q_2$ is 12 words containing those 3 keywords, Jaccard is low ($3/12$), whereas Containment is $3/3 = 1.0$.
    - *Source*: [`PyqAnalyzerService.java#L152-L165, #L1053-L1074`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L152-L165).

13. **Why does `TfIdfVectorizer` add `+ 0.5` in IDF and `1.35x` for underscores?**
    - *Short*: `+ 0.5` smooths IDF so terms present across many questions still retain non-zero weight; `1.35x` boosts bigrams/trigrams (`a_b`) over single words.
    - *Deep*: Without smoothing, a term in every document would get $\text{IDF}=0$; phrase boosts improve precision for multi-word concepts like `binary_search_tree`.
    - *Source*: [`TfIdfVectorizer.java#L85-L88`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/TfIdfVectorizer.java#L85-L88).

14. **How does `SparseVector.cosineSimilarity` optimize dot products?**
    - *Short*: It iterates only over the smaller vector's `Map` entries and probes the larger `Map` in $O(1)$, giving $O(\min(|A|, |B|))$ time.
    - *Deep*: Precomputing `norm` in the constructor also avoids recomputing vector magnitudes on every pairwise comparison.
    - *Source*: [`TfIdfVectorizer.java#L19-L52`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/TfIdfVectorizer.java#L19-L52).

15. **How exactly are subjects discovered, sorted, and selected?**
    - *Short*: `DocumentSegmenter` segments catalog vs. detailed sections, `SubjectCatalogDiscovery` builds candidates, `SubjectMatcher` scores them, and `SubjectLocator` sorts descending via `List.sort`.
    - *Deep*: Exact code matches get `0.65` base, OCR prefix matches `0.50`, conflicting codes are penalized, and title tokens use Jaccard/Containment + `EditDistance`.
    - *Source*: [`SubjectLocator.java#L194-L276`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SubjectLocator.java#L194-L276), [`SubjectMatcher.java#L102-L216`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SubjectMatcher.java#L102-L216).

16. **Is the syllabus hierarchy implemented as an actual tree in code?**
    - *Short*: No — the PPT diagram (`PDF → Subjects → Units → Topics`) is conceptual; the code uses a flat `List<SegmentedBlock>` and `List<SyllabusTopic>` with `unitName`/`subtopics` fields.
    - *Deep*: `SyllabusParser` groups lines into `UnitClauseBuffer`s and outputs a flat `List<SyllabusTopic>`.
    - *Source*: [`SyllabusParser.java#L135-L218`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SyllabusParser.java#L135-L218).

17. **How does the system avoid confusing a Course Structure table with actual syllabus pages?**
    - *Short*: `DocumentSegmenter.isCourseCatalogPage` classifies catalog tables as `COURSE_CATALOG`, and `SUBJECT_HEADER` requires `hasSyllabusContextAhead` within 45 lines.
    - *Deep*: Catalog-only subjects get `detailedSyllabusAvailable = false`; if selected, `SubjectLocator` sets `subjectUnavailable = true` and refuses fallback to another subject.
    - *Source*: [`DocumentSegmenter.java#L420-L539`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/DocumentSegmenter.java#L420-L539), [`SubjectLocator.java#L209-L212`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SubjectLocator.java#L209-L212).

18. **How is `EditDistance` implemented and why limit it to tokens $\ge 4$ chars?**
    - *Short*: Classic bottom-up $O(|s_1|\cdot|s_2|)$ DP table (`dp[i][j]`), restricted to tokens $\ge 4$ chars with `dist <= 1` so short words like `map` and `max` don't collide.
    - *Deep*: Also used in `SubjectMatcher.isPrefixOnlyOcrMatch` only on alphabetic department prefixes when numeric course IDs match identically (preventing `CS301` $\leftrightarrow$ `CS302`).
    - *Source*: [`EditDistance.java#L5-L20`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/EditDistance.java#L5-L20), [`SubjectMatcher.java#L251-L260`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SubjectMatcher.java#L251-L260).

19. **How does cross-page unit continuation work (e.g., OOP Unit 1 across pages 31–32)?**
    - *Short*: `DocumentSegmenter` preserves `activeUnit` and `TOPIC_CONTENT` state across page boundaries, and `SyllabusParser` buffers all lines of a unit before splitting topics.
    - *Deep*: Buffering per unit joins `"Static methods vs"` (page 31) with `"Instance methods in Java"` (page 32) even when the continuation starts with an uppercase letter.
    - *Source*: [`DocumentSegmenter.java#L383-L413`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/DocumentSegmenter.java#L383-L413), [`SyllabusParser.java#L135-L218`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SyllabusParser.java#L135-L218).

20. **How does the system use `Trie` and `BloomFilter`?**
    - *Short*: `Trie` counts domain tokens for PYQ telemetry and powers `/api/suggest` autocomplete via DFS; `BloomFilter` (5 polynomial seeds on a `BitSet`) pre-filters absent words in `InvertedIndex`.
    - *Deep*: `BloomFilter` has zero false negatives (`mightContain == false` guarantees absence) and participates in PYQ textbook linking (`findSupportingPages`).
    - *Source*: [`Trie.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/Trie.java), [`BloomFilter.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/BloomFilter.java), [`InvertedIndex.java#L364-L366`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/InvertedIndex.java#L364-L366).

21. **Is DFS used anywhere in the project?**
    - *Short*: Yes, inside `Trie.collect(...)` to recursively gather words under a prefix for search suggestions — not in syllabus selection or PYQ clustering.
    - *Deep*: `Trie.collect` appends/deletes characters on a shared `StringBuilder` during DFS and feeds `TopKHeap`.
    - *Source*: [`Trie.java#L88-L97`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/Trie.java#L88-L97).

22. **Does the project use Machine Learning or external LLMs?**
    - *Short*: No ML models are trained, and no external LLM is called by the active PYQ pipeline. Only RapidOCR (ONNX PP-OCRv4) runs locally for scanned PDFs/images.
    - *Deep*: `OptionalLlmRefinerService.java` exists in the codebase as an opt-in helper class, but `PyqAnalyzerService` does not invoke it in the current request path.
    - *Source*: [`PyqAnalyzerService.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java), [`PdfOcrService.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/service/PdfOcrService.java).

23. **Which parts are custom DSA vs. Java built-in collections vs. libraries?**
    - *Short*: Custom: `MyHashTable`, `DisjointSetUnion`, `TopKHeap`, `TfIdfVectorizer`, `Trie`, `BloomFilter`, `EditDistance`, `InvertedIndex`, `TextNormalizer`, FSM/parsers. Built-in: `ArrayList`, `HashMap`, `HashSet`, `TreeMap`, `BitSet`, `MessageDigest`, `Pattern`, `List.sort`. Libraries: Spring Boot, PDFBox, RapidOCR, Next.js.
    - *Source*: `com.dsa.search.core.ds.*` and [`pom.xml`](file:///c:/Users/vedbh/Desktop/doc_search/search/pom.xml).

24. **What happens when unrelated PYQ papers are uploaded?**
    - *Short*: `PaperPreprocessor` detects subject code/title mismatch and low syllabus overlap, marking the paper `REJECTED_UNRELATED` (or `AMBIGUOUS`) so its questions never enter clustering.
    - *Deep*: Users can inspect the reason in `AnalysisPreview` and manually override with `paperOverrides` (`ACCEPT`/`REJECT`).
    - *Source*: [`PaperPreprocessor.java#L402-L477`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PaperPreprocessor.java#L402-L477).

25. **Why does duplicate paper detection use 3 tiers instead of just filename or exact hash?**
    - *Short*: Filenames change, PDF re-exports change whitespace, and scanned vs. digital PDFs differ by OCR typos — 4-word shingle Jaccard ($\ge 0.88$) catches scanned/digital pairs.
    - *Source*: [`PaperPreprocessor.java#L156-L192`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PaperPreprocessor.java#L156-L192).

26. **How do you distinguish unique exam frequency from raw occurrence count?**
    - *Short*: `uniqueExamSessions` keys by `year|session|paperId` in a `LinkedHashSet`, while `rawOccurrenceCount` stores `variations.size()`.
    - *Deep*: Same-session duplicates are also deduplicated inside `PyqQuestionParser.deduplicateSameSession`.
    - *Source*: [`PyqAnalyzerService.java#L307-L318`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L307-L318).

27. **How does `PyqAnalyzerService` prevent non-target subjects from polluting vocabulary?**
    - *Short*: `learnAcronymsFromText` is called **only after** Stage-1/Stage-2 isolation on the selected subject's topics, `profNotes`, and **accepted** PYQ questions.
    - *Source*: [`PyqAnalyzerService.java#L753-L790`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L753-L790).

28. **How does question intent prevent bad merges (e.g., *Stack ops* vs. *Stack vs Queue*)?**
    - *Short*: `TextNormalizer.classifyIntent` tags `COMPARISON`, `IMPLEMENTATION`, `DERIVATION`, `NUMERICAL`, `OPERATIONS`, `DEFINITION`; `areIntentsCompatible` blocks cross-merging strict intents.
    - *Source*: [`TextNormalizer.java#L215-L237`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/TextNormalizer.java#L215-L237), [`PyqAnalyzerService.java#L875-L893`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L875-L893).

29. **What happens if a question has negation (e.g., *"NOT deadlock-free"*)?**
    - *Short*: `hasNegationOrException` detects negation cues (`not`, `never`, `except`, `without`, `cannot`) and applies a `-0.20` similarity penalty when `negI != negJ`.
    - *Source*: [`TextNormalizer.java#L239-L242`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/ds/TextNormalizer.java#L239-L242), [`PyqAnalyzerService.java#L164`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L164).

30. **How are `priorityScore` weights normalized and bounded?**
    - *Short*: Each of the 6 components is normalized to $[0, 1]$, multiplied by its configured weight (`34 + 18 + 14 + 14 + 8 + 12 = 100`), summed, and clamped at `100.0`.
    - *Source*: [`PyqAnalyzerService.java#L382-L410`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L382-L410).

31. **What is the most computationally expensive phase in Java memory?**
    - *Short*: All-pairs question similarity ($O(N^2 \cdot \bar{f})$ time, $O(N^2)$ matrix space) plus `passesClusterCohesion` ($O(E \cdot N)$ worst case) — excluding PDF rendering/OCR I/O.
    - *Source*: [`PyqAnalyzerService.java#L140-L213`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L140-L213).

32. **How do you separate Theory from Practicals?**
    - *Short*: `DocumentSegmenter` labels labs as `PRACTICAL_LIST` and units as `THEORY_SECTION`/`UNIT_HEADER`/`TOPIC_CONTENT`; `SyllabusParser` filters by `analysisScope` (`THEORY` default).
    - *Source*: [`SyllabusParser.java#L118-L133`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/SyllabusParser.java#L118-L133).

33. **How do professor notes influence ranking and exclusions?**
    - *Short*: `ProfNotesParser` extracts `EXCLUDE`, `MODIFIED`, `BOOST`, `STYLE_PREFERENCE`; `EXCLUDE` moves matching clusters to `excludedQuestions` (`EXCLUDED`), while `BOOST`/`MODIFIED` add up to `+12.0` points.
    - *Source*: [`ProfNotesParser.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/ProfNotesParser.java), [`PyqAnalyzerService.java#L327-L372`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L327-L372).

34. **How do you avoid unnecessary OCR on digital PDFs?**
    - *Short*: `DocumentService` extracts native text via `LayoutAwarePdfStripper` first and triggers RapidOCR only if `forceOcr=true`, `alnumCount < 35`, or `evaluateTextQuality < 0.45`.
    - *Source*: [`DocumentService.java#L153-L185, #L295-L304`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/service/DocumentService.java#L153-L185).

35. **How does `LayoutAwarePdfStripper` preserve PDF geometry?**
    - *Short*: It overrides `writeString(String, List<TextPosition>)` in PDFBox to capture `(x, y, width, height)`, font size, bold/italic attributes, wide column gaps (`tableRow`), and margin page numbers.
    - *Source*: [`LayoutAwarePdfStripper.java#L75-L270`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/service/LayoutAwarePdfStripper.java#L75-L270).

36. **How does `InvertedIndex.findSupportingPages` avoid TOC/Index pages and single-word noise?**
    - *Short*: It skips pages flagged by `isBoilerplateTextbookPage` (dot leaders, index lists, copyright/ISBN), removes `TEXTBOOK_FILLER_TERMS`, and requires $\ge 2$ distinct keywords on the **same page**.
    - *Source*: [`InvertedIndex.java#L343-L468, #L601-L624`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/InvertedIndex.java#L343-L468).

37. **Why does the frontend use Next.js API routes instead of calling `:8080` directly from React?**
    - *Short*: To keep backend host configuration server-side (`BACKEND_URL`), simplify error handling, and present a single origin to the browser.
    - *Source*: [`frontend/app/api/pyq/analyze/route.ts`](file:///c:/Users/vedbh/Desktop/doc_search/frontend/app/api/pyq/analyze/route.ts).

38. **How is thread safety handled in `InvertedIndex`?**
    - *Short*: Via `ReentrantReadWriteLock` (`lock.readLock()` for concurrent searches/suggestions, `lock.writeLock()` for indexing/deletion).
    - *Source*: [`InvertedIndex.java#L104-L194`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/InvertedIndex.java#L104-L194).

39. **How do you represent OR-option questions in PYQ parsing?**
    - *Short*: `PyqQuestionParser` splits on `OR` boundaries (`OR_LINE_PATTERN` and `\bOR\b`) and assigns a shared `orGroupId` (e.g., `P1-OR1`) to paired alternative questions.
    - *Source*: [`PyqQuestionParser.java#L170-L227`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqQuestionParser.java#L170-L227).

40. **How does `InvertedIndex.search` intersect multi-word queries?**
    - *Short*: It retrieves sorted `List<Posting>` per term and runs an $O(P_1 + P_2)$ two-pointer intersection (`intersectTwoPointer`) by `pageOrderId`.
    - *Source*: [`InvertedIndex.java#L245-L250, #L543-L561`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/core/InvertedIndex.java#L543-L561).

41. **What happens if PostgreSQL/Supabase is offline?**
    - *Short*: `DocumentRepository` catches connection errors and `IndexLoader` starts cleanly in RAM-only mode with `0` persisted pages.
    - *Source*: [`application.properties#L8-L16`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/resources/application.properties#L8-L16), [`IndexLoader.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/service/IndexLoader.java).

42. **Why not claim `priorityScore` is a prediction probability?**
    - *Short*: Deterministic frequency/recency/marks scoring measures **historical evidence & syllabus coverage**, not an instructor's future paper selection.

---

## 14. Worked End-to-End Example

Suppose we upload `SY_Syllabus-CSEAIML.pdf` (64 pages) with target `subject = "OOP"`, `analysisScope = "THEORY"`, and 2 ESE papers (`2024`, `2026`) for `ML2303`:
1. **Extract**: `DocumentService` extracts 64 `ExtractedPage`s natively (zero OCR needed on digital syllabus).
2. **Noise Filter**: `DocumentNoiseFilter` strips repeated college headers (`Vishwakarma Institute...`), footers (`Dept. CSE...`), and printed page numbers.
3. **Catalog & Stage 1**: `DocumentSegmenter` + `SubjectCatalogDiscovery` discover 18 subjects (9 detailed, 9 catalog-only in Module IV). `SubjectLocator` resolves `"OOP"` $\to$ `ML2303: Object Oriented Programming` (`Pages 31–36`, `Theory: Pages 31–32`).
4. **Stage 2**: `SyllabusParser` isolates 6 theory units (`Unit 1`–`Unit 6`), preserving Unit 1's cross-page continuation (`Instance methods in Java`, `Constructors in Java`) onto page 32 while dropping `Text Books`, `Reference Books`, `List of Experiment's`, `List Course Projects`, and `CO-PO/WK/WP/EA/SDG` matrices.
5. **PYQ Processing**: `PaperPreprocessor` hashes both papers (no duplicates), `PyqQuestionParser` extracts questions, `PyqAnalyzerService` clusters repeated concepts with DSU + cohesion guard, aligns clusters to Units 1–6, ranks top-$K$ via `TopKHeap`, flags uncovered topics as `SYNTH-*` prompts, and returns `AnalyzePyqResponse`.

---

## 15. Technical Limitations and Future Improvements

### Current Limitations (Verified in Source Code)
1. **Single-paper score inflation**: In [`PyqAnalyzerService.java#L383-L384`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L383-L384), `freqRatio = uniqueFrequency / totalAcceptedPapers` equals `1.0` when `totalAcceptedPapers == 1`, awarding `15.3` repeat points to single-paper sightings.
2. **Textbook search scoping**: [`PyqAnalyzerService.java#L483`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/PyqAnalyzerService.java#L483) calls `findSupportingPages(keywords, 2)` without passing `allowedDocuments`, so unrelated PDFs previously indexed in `InvertedIndex` can still match shared keywords.
3. **Dense $O(N^2)$ clustering**: `simMatrix` and `passesClusterCohesion` scale quadratically with $N$ questions.
4. **Tabular OCR edge cases**: Heavily bordered multi-column scanned exam tables can still inject marks/CO cells or fuse words if OCR confidence is low.
5. **Unwired optional components**: [`OptionalLlmRefinerService.java`](file:///c:/Users/vedbh/Desktop/doc_search/search/src/main/java/com/dsa/search/pyq/OptionalLlmRefinerService.java) exists in the repository as an optional opt-in helper, but is **not** wired into `PyqAnalyzerService` yet.

### Planned / Recommended Improvements
- Set `repeatNorm = 0.0` when `uniqueFrequency == 1` and label single-paper runs as `SINGLE_EXAM` rather than `MUST_PRACTICE`/`HIGH_YIELD`.
- Wire `allowedTextbookDocuments` and `excludedQuestionIds` from `AnalyzePyqRequest` into `PyqAnalyzerService`.
- Wire `OptionalLlmRefinerService` behind an explicit opt-in toggle for noisy OCR table repair while keeping the deterministic DSA engine as the default.
