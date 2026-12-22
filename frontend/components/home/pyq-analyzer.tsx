"use client";

import { useRef, useState } from "react";
import {
  AlertTriangle,
  BarChart3,
  BookOpen,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Cpu,
  Download,
  Eye,
  FileUp,
  Filter,
  GitMerge,
  Layers,
  Loader2,
  Plus,
  ShieldAlert,
  ShieldBan,
  ShieldCheck,
  Sparkles,
  Target,
  Trash2,
  Wand2,
} from "lucide-react";
import { toast } from "sonner";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import type {
  AnalysisPreview,
  AnalyzePyqResponse,
  CatalogSubjectDto,
  DiscoverSubjectsResponse,
  ExtractedPage,
  PyqPaperInput,
  QuestionCluster,
} from "@/lib/types";

interface PaperDraft extends PyqPaperInput {
  id: string;
  ocrWarnings?: string[];
}

const DEMO_SUBJECT = "Operating Systems";
const DEMO_SUBJECT_CODE = "CS-302";
const DEMO_SEMESTER = "IV";
const DEMO_BRANCH = "CSE";
const DEMO_SCHEME = "NEP-2020";

const DEMO_SYLLABUS = `Course Code: CS-302
Subject: Operating Systems
Unit 1: Process Management & CPU Scheduling
Process States, Process Control Block (PCB), Context Switching, Interprocess Communication (IPC)
CPU Scheduling Algorithms (FCFS, SJF, Priority, Round Robin, Multilevel Queue)

Unit 2: Process Synchronization & Deadlocks
Critical Section Problem, Semaphores, Producer-Consumer & Dining Philosophers Problem
Deadlock Characterization, Prevention, Avoidance using Banker's Algorithm, Deadlock Detection & Recovery

Unit 3: Memory Management & Virtual Memory
Contiguous Memory Allocation, Paging, Translation Lookaside Buffer (TLB), Segmentation
Demand Paging, Page Replacement Algorithms (FIFO, Optimal, LRU), Belady's Anomaly, Thrashing

Unit 4: File Systems & Disk Scheduling
File Allocation Methods (Contiguous, Linked, Indexed), Free Space Management
Disk Scheduling Algorithms (FCFS, SSTF, SCAN, C-SCAN, LOOK)`;

const DEMO_PAPERS: PaperDraft[] = [
  {
    id: "demo-2022",
    paperId: "demo-2022",
    paperLabel: "End-Sem 2022",
    year: 2022,
    session: "ESE",
    rawText: `Subject Code: CS-302
Subject: Operating Systems
Q1. Explain process states and Process Control Block (PCB) with a neat diagram. [5]
Q2. Differentiate between Paging and Segmentation in memory management. [5]
Q3. Discuss Deadlock Avoidance using Banker's Algorithm. Consider 5 processes and 3 resource types, calculate the safe sequence. [10]
Q4. Explain the Producer-Consumer problem using semaphores. [10]
Q5. Solve for total head movement using SCAN and C-SCAN disk scheduling for queue 98, 183, 37, 122, 14, 124, 65, 67 starting at head 53. [10]
Q6. What is Thrashing? Explain working set model to control thrashing. [5]`,
  },
  {
    id: "demo-2023",
    paperId: "demo-2023",
    paperLabel: "End-Sem 2023",
    year: 2023,
    session: "ESE",
    rawText: `Subject Code: CS-302
Subject: Operating Systems
Q1. Compare FCFS, SJF, and Round Robin CPU scheduling algorithms. Calculate average waiting time and turnaround time for the given processes. [10]
Q2. Explain safety algorithm in Banker's algorithm for deadlock avoidance with an example resource allocation state. [10]
Q3. What is Belady's anomaly? Calculate the number of page faults using FIFO and LRU page replacement for reference string 7, 0, 1, 2, 0, 3, 0, 4, 2, 3 with 3 frames. [10]
Q4. Explain Indexed and Linked file allocation methods with merits and demerits. [5]
Q5. Discuss Thrashing and causes of thrashing in virtual memory. [5]`,
  },
  {
    id: "demo-2024",
    paperId: "demo-2024",
    paperLabel: "End-Sem 2024",
    year: 2024,
    session: "ESE",
    rawText: `Subject Code: CS-302
Subject: Operating Systems
Q1. Explain Interprocess Communication (IPC) mechanisms: shared memory vs message passing. [5]
Q2. Calculate page faults for LRU and Optimal page replacement algorithms on string 1, 2, 3, 4, 1, 2, 5, 1, 2, 3, 4, 5 with 3 and 4 frames. [10]
Q3. Solve the safety sequence using Banker's algorithm and verify whether the new request (1, 0, 2) can be granted immediately. [10]
Q4. Compare Contiguous, Linked, and Indexed file allocation techniques. [5]
Q5. Solve CPU scheduling Gantt chart, waiting time, and turnaround time for Preemptive SJF and Round Robin (quantum = 2). [10]`,
  },
];

const DEMO_PROF_NOTES = `Prof stressed Banker's algorithm numerical very important
Skip Thrashing (removed from syllabus this semester)
Added: Completely Fair Scheduler (CFS) in Unit 1
Focus on numericals`;

let nextPaperSeq = 1;

function createEmptyPaper(index: number): PaperDraft {
  const id = `paper-${nextPaperSeq++}`;
  return {
    id,
    paperId: id,
    paperLabel: `Paper ${index + 1}`,
    year: 2024,
    session: "ESE",
    rawText: "",
  };
}

function tierStyle(tier: string) {
  switch (tier) {
    case "PROF_FOCUS":
      return "bg-amber-500/15 text-amber-600 dark:text-amber-400 border-amber-500/30";
    case "MUST_PRACTICE":
      return "bg-emerald-500/15 text-emerald-600 dark:text-emerald-400 border-emerald-500/30";
    case "HIGH_YIELD":
      return "bg-sky-500/15 text-sky-600 dark:text-sky-400 border-sky-500/30";
    case "SYLLABUS_GAP":
      return "bg-violet-500/15 text-violet-600 dark:text-violet-400 border-violet-500/30";
    case "SINGLE_EXAM":
      return "bg-indigo-500/15 text-indigo-600 dark:text-indigo-400 border-indigo-500/30";
    case "OUTSIDE_SYLLABUS":
      return "bg-rose-500/15 text-rose-600 dark:text-rose-400 border-rose-500/30";
    case "EXCLUDED":
      return "bg-destructive/10 text-destructive border-destructive/30";
    default:
      return "bg-muted text-muted-foreground border-border";
  }
}

function tierLabel(tier: string) {
  switch (tier) {
    case "PROF_FOCUS":
      return "Prof Focus";
    case "MUST_PRACTICE":
      return "Must Practice";
    case "HIGH_YIELD":
      return "High Yield";
    case "SINGLE_EXAM":
      return "Single-Exam Baseline";
    case "OUTSIDE_SYLLABUS":
      return "Outside Syllabus";
    case "SYLLABUS_GAP":
      return "Syllabus Gap";
    case "EXCLUDED":
      return "Excluded";
    default:
      return "Practice";
  }
}

function alignmentBadge(status?: string) {
  switch (status) {
    case "CONFIRMED_IN_SYLLABUS":
      return {
        label: "Confirmed in Syllabus",
        cls: "border-emerald-500/30 bg-emerald-500/10 text-emerald-700 dark:text-emerald-300",
      };
    case "PROBABLY_IN_SYLLABUS":
      return {
        label: "Probably in Syllabus",
        cls: "border-sky-500/30 bg-sky-500/10 text-sky-700 dark:text-sky-300",
      };
    case "NEWLY_MODIFIED":
      return {
        label: "Newly Modified Topic",
        cls: "border-amber-500/30 bg-amber-500/10 text-amber-700 dark:text-amber-300",
      };
    case "OUTSIDE_SYLLABUS":
      return {
        label: "Outside Current Syllabus",
        cls: "border-destructive/30 bg-destructive/10 text-destructive",
      };
    default:
      return {
        label: "Ambiguous Alignment",
        cls: "border-border bg-muted/50 text-muted-foreground",
      };
  }
}

function paperStatusStyle(status: string) {
  switch (status) {
    case "ACCEPTED":
      return "bg-emerald-500/15 text-emerald-600 dark:text-emerald-400 border-emerald-500/30";
    case "REJECTED_UNRELATED":
      return "bg-destructive/10 text-destructive border-destructive/30";
    case "DUPLICATE_REMOVED":
      return "bg-muted text-muted-foreground border-border";
    default:
      return "bg-amber-500/15 text-amber-600 dark:text-amber-400 border-amber-500/30";
  }
}

function coverageChipClass(status: string) {
  switch (status) {
    case "HIGH_YIELD":
      return "border-emerald-500/30 bg-emerald-500/10 text-emerald-700 dark:text-emerald-300";
    case "COVERED":
      return "border-sky-500/30 bg-sky-500/10 text-sky-700 dark:text-sky-300";
    case "EXCLUDED":
      return "border-destructive/30 bg-destructive/10 text-destructive line-through opacity-75";
    default:
      return "border-amber-500/30 bg-amber-500/10 text-amber-700 dark:text-amber-300";
  }
}

export function PyqAnalyzer() {
  const [subject, setSubject] = useState("");
  const [subjectCode, setSubjectCode] = useState("");
  const [semester, setSemester] = useState("");
  const [branch, setBranch] = useState("");
  const [curriculumScheme, setCurriculumScheme] = useState("");

  const [syllabusText, setSyllabusText] = useState("");
  const [syllabusPages, setSyllabusPages] = useState<ExtractedPage[] | undefined>(
    undefined,
  );
  const [syllabusWarnings, setSyllabusWarnings] = useState<string[]>([]);
  const [selectedCandidateId, setSelectedCandidateId] = useState<string | undefined>(
    undefined,
  );
  const [discoveredSubjects, setDiscoveredSubjects] = useState<CatalogSubjectDto[]>([]);
  const [catalogSearch, setCatalogSearch] = useState("");
  const [discoveringCatalog, setDiscoveringCatalog] = useState(false);
  const [analysisScope, setAnalysisScope] = useState<"THEORY" | "PRACTICAL" | "BOTH">("THEORY");

  const [papers, setPapers] = useState<PaperDraft[]>([createEmptyPaper(0)]);
  const [paperOverrides, setPaperOverrides] = useState<Record<string, "ACCEPT" | "REJECT">>({});
  const [excludedQuestionIds, setExcludedQuestionIds] = useState<string[]>([]);
  const [allowedTextbookDocuments, setAllowedTextbookDocuments] = useState<string[]>([]);
  const [useLlmAssist, setUseLlmAssist] = useState(false);
  const [llmProvider, setLlmProvider] = useState<"gemini" | "openai" | "ollama">("gemini");
  const [llmApiKey, setLlmApiKey] = useState("");
  const [llmModel, setLlmModel] = useState("");
  const [profNotes, setProfNotes] = useState("");
  const [topK, setTopK] = useState(15);

  const [previewing, setPreviewing] = useState(false);
  const [analyzing, setAnalyzing] = useState(false);
  const [extractingTarget, setExtractingTarget] = useState<string | null>(null);
  const [forceOcr, setForceOcr] = useState(false);

  const [previewData, setPreviewData] = useState<AnalysisPreview | null>(null);
  const [result, setResult] = useState<AnalyzePyqResponse | null>(null);

  const [activeTab, setActiveTab] = useState<
    "questions" | "units" | "excluded" | "dsa"
  >("questions");
  const [tierFilter, setTierFilter] = useState<string>("ALL");
  const [practicedIds, setPracticedIds] = useState<Record<string, boolean>>({});
  const [expandedIds, setExpandedIds] = useState<Record<string, boolean>>({});

  const syllabusFileRef = useRef<HTMLInputElement>(null);
  const pyqFilesRef = useRef<HTMLInputElement>(null);

  const loadDemoData = () => {
    setSubject(DEMO_SUBJECT);
    setSubjectCode(DEMO_SUBJECT_CODE);
    setSemester(DEMO_SEMESTER);
    setBranch(DEMO_BRANCH);
    setCurriculumScheme(DEMO_SCHEME);
    setSyllabusText(DEMO_SYLLABUS);
    setSyllabusPages(undefined);
    setSyllabusWarnings([]);
    setSelectedCandidateId(undefined);
    setDiscoveredSubjects([]);
    setCatalogSearch("");
    setAnalysisScope("THEORY");
    setPapers(DEMO_PAPERS.map((p) => ({ ...p })));
    setPaperOverrides({});
    setProfNotes(DEMO_PROF_NOTES);
    setPreviewData(null);
    setResult(null);
    toast.success("Loaded Operating Systems (CS-302) demo syllabus, 3 PYQs, and prof notes.");
  };

  const extractPdfToText = async (file: File) => {
    const fd = new FormData();
    fd.append("file", file);
    const res = await fetch(
      `/api/extract-pdf?forceOcr=${forceOcr ? "true" : "false"}`,
      { method: "POST", body: fd },
    );
    const data = (await res.json()) as {
      text?: string;
      pageCount?: number;
      ocrPagesUsed?: number[];
      lowConfidencePages?: number[];
      warnings?: string[];
      ocrEngine?: string;
      pages?: ExtractedPage[];
      error?: string;
    };
    if (!res.ok || data.text === undefined) {
      throw new Error(data.error || `Could not extract text from ${file.name}`);
    }
    return {
      text: data.text,
      pageCount: data.pageCount ?? 1,
      ocrPagesUsed: data.ocrPagesUsed ?? [],
      lowConfidencePages: data.lowConfidencePages ?? [],
      warnings: data.warnings ?? [],
      ocrEngine: data.ocrEngine ?? "Native PDFBox",
      pages: data.pages,
    };
  };

  const discoverSubjectCatalog = async (text: string, pages?: ExtractedPage[]) => {
    if (!text.trim() && (!pages || pages.length === 0)) return;
    setDiscoveringCatalog(true);
    try {
      const res = await fetch("/api/pyq/discover-subjects", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ syllabusText: text, syllabusPages: pages }),
      });
      if (!res.ok) return;
      const data = (await res.json()) as DiscoverSubjectsResponse;
      setDiscoveredSubjects(data.subjects ?? []);
      if ((data.subjects ?? []).length > 1) {
        toast.info(
          `Cataloged ${data.subjectCount} subjects (${data.detailedSubjectCount} with detailed syllabus). Select one below or type any name/alias.`,
        );
      }
    } catch {
      // Non-blocking enrichment
    } finally {
      setDiscoveringCatalog(false);
    }
  };

  const handleSyllabusPdfUpload = async (file: File | null) => {
    if (!file) return;
    setExtractingTarget("syllabus");
    try {
      const extracted = await extractPdfToText(file);
      setSyllabusText(extracted.text);
      setSyllabusPages(extracted.pages);
      setSyllabusWarnings(extracted.warnings);
      setSelectedCandidateId(undefined);
      setPreviewData(null);
      void discoverSubjectCatalog(extracted.text, extracted.pages);
      const ocrTag =
        extracted.ocrPagesUsed.length > 0
          ? ` · OCR (${extracted.ocrEngine}) on ${extracted.ocrPagesUsed.length} page(s)`
          : "";
      toast.success(
        `Extracted syllabus from ${file.name} (${extracted.pageCount} page(s)${ocrTag}).`,
      );
      if (extracted.lowConfidencePages.length > 0) {
        toast.warning(
          `Low OCR/text quality on page(s) ${extracted.lowConfidencePages.join(", ")}. Please review before ranking.`,
        );
      }
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "Syllabus extraction failed");
    } finally {
      setExtractingTarget(null);
    }
  };

  const handlePyqPdfsUpload = async (files: FileList | null) => {
    if (!files || files.length === 0) return;
    setExtractingTarget("pyqs");
    try {
      const newPapers: PaperDraft[] = [];
      let totalOcrPages = 0;
      let lowConfCount = 0;
      for (const file of Array.from(files)) {
        const extracted = await extractPdfToText(file);
        totalOcrPages += extracted.ocrPagesUsed.length;
        lowConfCount += extracted.lowConfidencePages.length;
        const yearMatch = file.name.match(/\b(19\d{2}|20\d{2})\b/);
        const detectedYear = yearMatch ? parseInt(yearMatch[1], 10) : 2024;
        const id = `pdf-${nextPaperSeq++}`;
        newPapers.push({
          id,
          paperId: id,
          paperLabel: file.name.replace(/\.(pdf|png|jpe?g|webp)$/i, ""),
          year: detectedYear,
          session: "ESE",
          rawText: extracted.text,
          pages: extracted.pages,
          ocrWarnings: extracted.warnings,
        });
      }
      setPapers((prev) => {
        const nonEmpty = prev.filter((p) => p.rawText.trim().length > 0);
        return [...nonEmpty, ...newPapers];
      });
      setPreviewData(null);
      toast.success(
        totalOcrPages > 0
          ? `Extracted ${newPapers.length} PYQ file(s) with PP-OCRv4 OCR on ${totalOcrPages} scanned page(s).`
          : `Extracted ${newPapers.length} PYQ paper(s) cleanly.`,
      );
      if (lowConfCount > 0) {
        toast.warning("Some scanned PYQ pages had low OCR confidence — review them in the preview.");
      }
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "PYQ extraction failed");
    } finally {
      setExtractingTarget(null);
    }
  };

  const buildRequestPayload = (
    overrideCandidateId?: string,
    overridePaperMap?: Record<string, "ACCEPT" | "REJECT">,
  ) => {
    const validPapers = papers.filter((p) => p.rawText.trim().length > 0);
    return {
      subject: subject.trim(),
      subjectCode: subjectCode.trim() || undefined,
      semester: semester.trim() || undefined,
      branch: branch.trim() || undefined,
      curriculumScheme: curriculumScheme.trim() || undefined,
      syllabusText,
      syllabusPages,
      selectedSyllabusCandidateId: overrideCandidateId ?? selectedCandidateId,
      analysisScope,
      papers: validPapers.map(({ id, paperId, paperLabel, year, session, rawText, pages }) => ({
        paperId: paperId || id,
        paperLabel,
        year,
        session,
        rawText,
        pages,
      })),
      paperOverrides: overridePaperMap ?? paperOverrides,
      excludedQuestionIds: excludedQuestionIds.length > 0 ? excludedQuestionIds : undefined,
      allowedTextbookDocuments: allowedTextbookDocuments.length > 0 ? allowedTextbookDocuments : undefined,
      useLlmAssist,
      llmProvider: useLlmAssist ? llmProvider : undefined,
      llmApiKey: useLlmAssist && llmApiKey.trim() ? llmApiKey.trim() : undefined,
      llmModel: useLlmAssist && llmModel.trim() ? llmModel.trim() : undefined,
      profNotes,
      topK,
    };
  };

  const validateBeforeRun = () => {
    if (!subject.trim()) {
      toast.error("Subject Name is required so unrelated subjects and papers are filtered out.");
      return false;
    }
    const validPapers = papers.filter((p) => p.rawText.trim().length > 0);
    if (validPapers.length === 0) {
      toast.error("Add at least one PYQ paper (upload PDF/image or paste questions).");
      return false;
    }
    return true;
  };

  const runPreview = async (
    overrideCandidateId?: string,
    overridePaperMap?: Record<string, "ACCEPT" | "REJECT">,
  ) => {
    if (!validateBeforeRun()) return;
    setPreviewing(true);
    try {
      const res = await fetch("/api/pyq/preview", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(buildRequestPayload(overrideCandidateId, overridePaperMap)),
      });
      const data = (await res.json()) as AnalysisPreview & { error?: string };
      if (!res.ok) throw new Error(data.error || "Preview failed");
      setPreviewData(data);
      toast.success(
        `Preview ready: ${data.acceptedPapersCount} paper(s) accepted, ${data.rejectedPapersCount} rejected, ${data.duplicatePapersRemoved} duplicate(s) removed.`,
      );
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "Could not preview inputs");
    } finally {
      setPreviewing(false);
    }
  };

  const runAnalysis = async () => {
    if (!validateBeforeRun()) return;
    setAnalyzing(true);
    try {
      const res = await fetch("/api/pyq/analyze", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(buildRequestPayload()),
      });

      const data = (await res.json()) as AnalyzePyqResponse & { error?: string };
      if (!res.ok) {
        throw new Error(data.error || "Analysis failed");
      }

      setResult(data);
      if (data.preview) setPreviewData(data.preview);
      setActiveTab("questions");
      setTierFilter("ALL");
      setPracticedIds({});
      setExpandedIds({});

      if (data.preview?.requiresSubjectConfirmation) {
        toast.warning("Multiple plausible subjects matched in the syllabus — confirm your subject in the Preview card.");
      } else {
        toast.success(
          `Analyzed ${data.dsaTelemetry.totalParsedQuestions} questions into ${data.recommendedQuestions.length} prioritized practice targets in ${data.dsaTelemetry.analysisTimeMs} ms.`,
        );
      }
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "Could not analyze PYQs");
    } finally {
      setAnalyzing(false);
    }
  };

  const exportPracticeMarkdown = () => {
    if (!result) return;
    const lines: string[] = [
      `# ${result.subject}${result.subjectCode ? ` (${result.subjectCode})` : ""} — Evidence-Based Practice Sheet`,
      `Syllabus Coverage: ${result.syllabusCoveragePercent}% | High-Priority Historical PYQs: ${result.mustPracticeCount}`,
      "",
      "## Prioritized Historical PYQs",
      "",
    ];
    for (const q of result.recommendedQuestions) {
      lines.push(
        `### #${q.rank} [${q.priorityTier}] (${q.priorityScore}/100 · ${q.questionType} · ${q.alignmentStatus})`,
        `- **Question**: ${q.canonicalQuestion}`,
        `- **Unit / Topic**: ${q.matchedUnit} -> ${q.matchedTopic}`,
        `- **Evidence**: ${q.repeatCount} unique exam(s) (${q.distinctYears.join(", ")}) · Avg ${q.averageMarks}M`,
        `- **Why**: ${q.recommendationReason}`,
        "",
      );
    }
    if (result.gapPracticePrompts.length > 0) {
      lines.push("## Generated Practice Prompts (Uncovered / Modified Syllabus Topics)", "");
      for (const g of result.gapPracticePrompts) {
        lines.push(`- **[Synthetic Prompt] ${g.matchedTopic}** (${g.matchedUnit}): ${g.canonicalQuestion}`);
      }
    }

    const blob = new Blob([lines.join("\n")], { type: "text/markdown;charset=utf-8" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `${(result.subject || "pyq-practice").toLowerCase().replace(/[^a-z0-9]+/g, "-")}.md`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const togglePracticed = (id: string) =>
    setPracticedIds((prev) => ({ ...prev, [id]: !prev[id] }));

  const toggleExpanded = (id: string) =>
    setExpandedIds((prev) => ({ ...prev, [id]: !prev[id] }));

  const filteredQuestions = (result?.recommendedQuestions ?? []).filter((q) => {
    if (tierFilter === "ALL") return true;
    if (tierFilter === "NUMERICAL" || tierFilter === "DERIVATION") {
      return q.questionType === tierFilter;
    }
    if (tierFilter === "CONFIRMED") {
      return q.alignmentStatus === "CONFIRMED_IN_SYLLABUS";
    }
    return q.priorityTier === tierFilter;
  });

  const practicedCount = Object.values(practicedIds).filter(Boolean).length;

  return (
    <section className="space-y-8">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
        <div className="space-y-1.5">
          <Badge variant="outline" className="rounded-full px-3 py-0.5 text-xs">
            <Target className="mr-1.5 h-3 w-3" /> Subject-Aware DSA Exam Engine
          </Badge>
          <h2 className="text-2xl font-bold tracking-tight sm:text-3xl">
            PYQ &amp; Syllabus Analyzer
          </h2>
          <p className="text-sm text-muted-foreground max-w-2xl">
            Specify your target subject, upload single or multi-subject syllabi and PYQs,
            preview noise removal &amp; duplicate filtering, and get evidence-based practice
            priorities backed by custom Java DSA pipelines.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2 shrink-0">
          <label className="flex items-center gap-2 rounded-lg border border-border bg-card px-3 py-1.5 text-xs cursor-pointer select-none">
            <input
              type="checkbox"
              checked={forceOcr}
              onChange={(e) => setForceOcr(e.target.checked)}
              className="accent-primary"
            />
            <span>Force OCR (PP-OCRv4)</span>
          </label>
          <Button
            type="button"
            variant="outline"
            onClick={loadDemoData}
            className="shrink-0"
          >
            <Wand2 className="mr-1.5 h-4 w-4" /> Load Demo Exam Dataset
          </Button>
        </div>
      </div>

      {/* Input Studio */}
      <div className="grid gap-6 lg:grid-cols-12">
        {/* Left column: Subject Identity + Syllabus + Prof Notes */}
        <div className="space-y-6 lg:col-span-5">
          <Card>
            <CardHeader className="pb-3">
              <div className="flex items-center justify-between gap-2">
                <CardTitle className="text-base">
                  1. Target Subject &amp; Syllabus
                </CardTitle>
                <input
                  ref={syllabusFileRef}
                  type="file"
                  accept=".pdf,.png,.jpg,.jpeg,.webp"
                  className="hidden"
                  onChange={(e) => {
                    void handleSyllabusPdfUpload(e.target.files?.[0] ?? null);
                    e.target.value = "";
                  }}
                />
                <div className="flex flex-wrap items-center gap-1.5">
                  <Button
                    type="button"
                    size="sm"
                    variant="ghost"
                    disabled={discoveringCatalog || (!syllabusText.trim() && !syllabusPages?.length)}
                    onClick={() => void discoverSubjectCatalog(syllabusText, syllabusPages)}
                  >
                    {discoveringCatalog ? (
                      <Loader2 className="mr-1 h-3.5 w-3.5 animate-spin" />
                    ) : (
                      <Layers className="mr-1 h-3.5 w-3.5" />
                    )}
                    Detect Subjects
                  </Button>
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    disabled={extractingTarget === "syllabus"}
                    onClick={() => syllabusFileRef.current?.click()}
                  >
                    {extractingTarget === "syllabus" ? (
                      <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" />
                    ) : (
                      <FileUp className="mr-1.5 h-3.5 w-3.5" />
                    )}
                    Upload PDF / Image
                  </Button>
                </div>
              </div>
            </CardHeader>
            <CardContent className="space-y-3">
              <div className="space-y-1">
                <label className="text-xs font-medium">
                  Subject Name <span className="text-destructive">*</span>
                </label>
                <Input
                  value={subject}
                  onChange={(e) => {
                    setSubject(e.target.value);
                    setPreviewData(null);
                  }}
                  placeholder="Required: e.g. OOP, Data Structures, ML2303"
                  required
                />
              </div>

              {discoveredSubjects.length > 0 && (
                <div className="rounded-xl border border-primary/20 bg-primary/5 p-2.5 space-y-2">
                  <div className="flex items-center justify-between gap-2 text-xs">
                    <span className="font-semibold text-foreground">
                      Discovered Subjects ({discoveredSubjects.length})
                    </span>
                    <Input
                      value={catalogSearch}
                      onChange={(e) => setCatalogSearch(e.target.value)}
                      placeholder="Filter code / name / alias..."
                      className="h-7 max-w-44 bg-background text-xs"
                    />
                  </div>
                  <div className="max-h-40 overflow-y-auto space-y-1 pr-1">
                    {discoveredSubjects
                      .filter((ds) => {
                        const q = catalogSearch.trim().toLowerCase();
                        if (!q) return true;
                        return (
                          ds.subjectName.toLowerCase().includes(q) ||
                          (ds.subjectCode || "").toLowerCase().includes(q) ||
                          ds.aliases.some((a) => a.toLowerCase().includes(q))
                        );
                      })
                      .map((ds) => {
                        const isPicked =
                          (selectedCandidateId && selectedCandidateId === ds.catalogId) ||
                          (!!subjectCode &&
                            !!ds.subjectCode &&
                            subjectCode.toUpperCase() === ds.subjectCode.toUpperCase());
                        return (
                          <button
                            key={ds.catalogId}
                            type="button"
                            onClick={() => {
                              setSubject(ds.subjectName);
                              if (ds.subjectCode) setSubjectCode(ds.subjectCode);
                              if (ds.semesterOrModule) setSemester(ds.semesterOrModule);
                              setSelectedCandidateId(ds.catalogId);
                              setPreviewData(null);
                            }}
                            className={`w-full flex items-center justify-between gap-2 rounded-lg border px-2.5 py-1.5 text-left text-xs transition-colors cursor-pointer ${
                              isPicked
                                ? "border-primary bg-primary text-primary-foreground"
                                : "border-border/70 bg-background hover:bg-muted"
                            }`}
                          >
                            <div className="truncate">
                              <span className="font-mono font-semibold mr-1.5">
                                {ds.subjectCode || ds.catalogId}
                              </span>
                              <span>{ds.subjectName}</span>
                              {ds.semesterOrModule && (
                                <span className="ml-1.5 opacity-75 text-[10px]">
                                  (Mod {ds.semesterOrModule})
                                </span>
                              )}
                            </div>
                            <span
                              className={`shrink-0 rounded px-1.5 py-0.5 text-[10px] font-mono ${
                                ds.detailedSyllabusAvailable
                                  ? "bg-emerald-500/15 text-emerald-700 dark:text-emerald-300"
                                  : "bg-amber-500/15 text-amber-700 dark:text-amber-300"
                              }`}
                            >
                              {ds.detailedSyllabusAvailable
                                ? `${ds.unitCount}U · pp.${ds.theoryStartPage}-${ds.theoryEndPage}`
                                : `Catalog only (p.${ds.catalogPage})`}
                            </span>
                          </button>
                        );
                      })}
                  </div>
                </div>
              )}

              <div className="grid grid-cols-2 gap-2">
                <Input
                  value={subjectCode}
                  onChange={(e) => {
                    setSubjectCode(e.target.value);
                    setPreviewData(null);
                  }}
                  placeholder="Code (e.g. ML2303)"
                />
                <Input
                  value={semester}
                  onChange={(e) => setSemester(e.target.value)}
                  placeholder="Semester (e.g. IV)"
                />
                <Input
                  value={branch}
                  onChange={(e) => setBranch(e.target.value)}
                  placeholder="Branch (e.g. CSE)"
                />
                <Input
                  value={curriculumScheme}
                  onChange={(e) => setCurriculumScheme(e.target.value)}
                  placeholder="Scheme (e.g. NEP-2020)"
                />
              </div>

              <textarea
                value={syllabusText}
                onChange={(e) => {
                  setSyllabusText(e.target.value);
                  setSyllabusPages(undefined);
                  setPreviewData(null);
                }}
                rows={8}
                placeholder={`Paste single-subject or full multi-subject curriculum...\n\nUnit 1: Process Scheduling\nFCFS, SJF, Round Robin...\n\nUnit 2: Deadlocks\nBanker's Algorithm, Prevention...`}
                className="w-full rounded-lg border border-input bg-transparent px-3 py-2 text-sm leading-relaxed outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50 dark:bg-input/30"
              />

              {syllabusWarnings.length > 0 && (
                <div className="rounded-lg border border-amber-500/30 bg-amber-500/10 p-2.5 text-xs text-amber-700 dark:text-amber-300 space-y-1">
                  {syllabusWarnings.map((w, i) => (
                    <div key={i} className="flex items-start gap-1.5">
                      <AlertTriangle className="h-3.5 w-3.5 shrink-0 mt-0.5" />
                      <span>{w}</span>
                    </div>
                  ))}
                </div>
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="pb-3">
              <CardTitle className="text-base flex items-center gap-2">
                3. Prof Modifications &amp; Imp Notes
                <Badge variant="secondary" className="font-normal text-[11px]">
                  Optional
                </Badge>
              </CardTitle>
            </CardHeader>
            <CardContent className="space-y-3">
              <textarea
                value={profNotes}
                onChange={(e) => setProfNotes(e.target.value)}
                rows={4}
                placeholder={`One instruction per line, e.g.:\n• Prof stressed Banker's algorithm numerical\n• Skip Thrashing (removed from syllabus)\n• Added: Completely Fair Scheduler (CFS)`}
                className="w-full rounded-lg border border-input bg-transparent px-3 py-2 text-sm leading-relaxed outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50 dark:bg-input/30"
              />
              <div className="flex flex-wrap gap-1.5">
                {[
                  "Focus on numericals",
                  "Skip [topic] (removed from syllabus)",
                  "Prof stressed [topic] very important",
                  "Added: [new topic]",
                ].map((snippet) => (
                  <button
                    key={snippet}
                    type="button"
                    onClick={() =>
                      setProfNotes((prev) =>
                        prev.trim() ? `${prev.trim()}\n${snippet}` : snippet,
                      )
                    }
                    className="rounded-md border border-border bg-muted/40 px-2 py-1 text-[11px] text-muted-foreground hover:bg-muted hover:text-foreground transition-colors cursor-pointer"
                  >
                    + {snippet}
                  </button>
                ))}
              </div>
            </CardContent>
          </Card>
        </div>

        {/* Right column: PYQ Papers */}
        <div className="space-y-4 lg:col-span-7">
          <Card className="h-full flex flex-col">
            <CardHeader className="pb-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <CardTitle className="text-base">
                    2. Past Year Question Papers ({papers.length})
                  </CardTitle>
                  <p className="text-xs text-muted-foreground mt-0.5">
                    Auto-splits multi-exam PDFs, filters unrelated subjects, and deduplicates copies
                  </p>
                </div>
                <div className="flex items-center gap-2">
                  <input
                    ref={pyqFilesRef}
                    type="file"
                    accept=".pdf,.png,.jpg,.jpeg,.webp"
                    multiple
                    className="hidden"
                    onChange={(e) => {
                      void handlePyqPdfsUpload(e.target.files);
                      e.target.value = "";
                    }}
                  />
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    disabled={extractingTarget === "pyqs"}
                    onClick={() => pyqFilesRef.current?.click()}
                  >
                    {extractingTarget === "pyqs" ? (
                      <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" />
                    ) : (
                      <FileUp className="mr-1.5 h-3.5 w-3.5" />
                    )}
                    Upload PDFs / Images
                  </Button>
                  <Button
                    type="button"
                    size="sm"
                    variant="secondary"
                    onClick={() =>
                      setPapers((prev) => [...prev, createEmptyPaper(prev.length)])
                    }
                  >
                    <Plus className="mr-1 h-3.5 w-3.5" /> Add Paper
                  </Button>
                </div>
              </div>
            </CardHeader>

            <CardContent className="space-y-4 flex-1 flex flex-col justify-between">
              <div className="space-y-4 max-h-[500px] overflow-y-auto pr-1">
                {papers.map((paper, idx) => (
                  <div
                    key={paper.id}
                    className="rounded-xl border border-border/80 bg-muted/20 p-3 space-y-2.5"
                  >
                    <div className="flex flex-wrap items-center gap-2">
                      <Input
                        value={paper.paperLabel}
                        onChange={(e) =>
                          setPapers((prev) =>
                            prev.map((p) =>
                              p.id === paper.id
                                ? { ...p, paperLabel: e.target.value }
                                : p,
                            ),
                          )
                        }
                        placeholder="Paper label (e.g. End-Sem 2024)"
                        className="flex-1 min-w-36 bg-background"
                      />
                      <Input
                        value={paper.session || ""}
                        onChange={(e) =>
                          setPapers((prev) =>
                            prev.map((p) =>
                              p.id === paper.id
                                ? { ...p, session: e.target.value }
                                : p,
                            ),
                          )
                        }
                        placeholder="Session (ESE)"
                        className="w-24 bg-background"
                      />
                      <Input
                        type="number"
                        value={paper.year}
                        onChange={(e) =>
                          setPapers((prev) =>
                            prev.map((p) =>
                              p.id === paper.id
                                ? {
                                    ...p,
                                    year: parseInt(e.target.value, 10) || 2024,
                                  }
                                : p,
                            ),
                          )
                        }
                        className="w-22 bg-background font-mono"
                        min={1995}
                        max={2035}
                      />
                      {papers.length > 1 && (
                        <Button
                          type="button"
                          variant="ghost"
                          size="icon-sm"
                          className="text-destructive"
                          onClick={() =>
                            setPapers((prev) => prev.filter((p) => p.id !== paper.id))
                          }
                        >
                          <Trash2 className="h-4 w-4" />
                        </Button>
                      )}
                    </div>
                    <textarea
                      value={paper.rawText}
                      onChange={(e) =>
                        setPapers((prev) =>
                          prev.map((p) =>
                            p.id === paper.id
                              ? { ...p, rawText: e.target.value, pages: undefined }
                              : p,
                          ),
                        )
                      }
                      rows={4}
                      placeholder={`Paste or review extracted text for Paper ${idx + 1}...`}
                      className="w-full rounded-lg border border-input bg-background px-3 py-2 text-xs leading-relaxed font-mono outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50"
                    />
                    {paper.ocrWarnings && paper.ocrWarnings.length > 0 && (
                      <div className="text-[11px] text-amber-600 dark:text-amber-400 flex items-center gap-1.5">
                        <AlertTriangle className="h-3 w-3 shrink-0" />
                        <span>{paper.ocrWarnings[0]}</span>
                      </div>
                    )}
                  </div>
                ))}
              </div>

              <div className="flex flex-wrap items-center justify-between gap-3 pt-2 border-t border-border/60">
                <div className="flex flex-wrap items-center gap-3 text-xs text-muted-foreground">
                  <div className="flex items-center gap-1.5">
                    <span>Scope:</span>
                    <select
                      value={analysisScope}
                      onChange={(e) => {
                        setAnalysisScope(e.target.value as "THEORY" | "PRACTICAL" | "BOTH");
                        setPreviewData(null);
                      }}
                      className="rounded-md border border-input bg-background px-2 py-1 text-xs font-mono"
                    >
                      <option value="THEORY">Theory (Default)</option>
                      <option value="PRACTICAL">Practical</option>
                      <option value="BOTH">Both</option>
                    </select>
                  </div>
                  <div className="flex items-center gap-1.5">
                    <span>Top-K Targets:</span>
                    <select
                      value={topK}
                      onChange={(e) => setTopK(Number(e.target.value))}
                      className="rounded-md border border-input bg-background px-2 py-1 text-xs font-mono"
                    >
                      {[10, 15, 20, 30].map((k) => (
                        <option key={k} value={k}>
                          Top {k}
                        </option>
                      ))}
                    </select>
                  </div>
                  <label className="flex items-center gap-1.5 cursor-pointer select-none">
                    <input
                      type="checkbox"
                      checked={useLlmAssist}
                      onChange={(e) => setUseLlmAssist(e.target.checked)}
                      className="rounded border-input"
                    />
                    <span>Optional LLM Assist</span>
                  </label>
                </div>

                {useLlmAssist && (
                  <div className="flex flex-wrap items-center gap-2 rounded-lg border border-border/70 bg-muted/30 p-2.5 text-xs">
                    <select
                      value={llmProvider}
                      onChange={(e) =>
                        setLlmProvider(e.target.value as "gemini" | "openai" | "ollama")
                      }
                      className="rounded-md border border-input bg-background px-2 py-1 text-xs font-mono"
                    >
                      <option value="gemini">Gemini</option>
                      <option value="openai">OpenAI</option>
                      <option value="ollama">Ollama (Local)</option>
                    </select>
                    {llmProvider !== "ollama" && (
                      <input
                        type="password"
                        value={llmApiKey}
                        onChange={(e) => setLlmApiKey(e.target.value)}
                        placeholder="API key (or leave blank to use server env)"
                        className="flex-1 min-w-[200px] rounded-md border border-input bg-background px-2.5 py-1 text-xs"
                      />
                    )}
                    <input
                      type="text"
                      value={llmModel}
                      onChange={(e) => setLlmModel(e.target.value)}
                      placeholder="Model override (optional)"
                      className="w-44 rounded-md border border-input bg-background px-2.5 py-1 text-xs font-mono"
                    />
                  </div>
                )}

                <div className="flex flex-wrap items-center gap-2">
                  <Button
                    type="button"
                    variant="outline"
                    onClick={() => void runPreview()}
                    disabled={previewing || analyzing}
                    className="rounded-xl"
                  >
                    {previewing ? (
                      <Loader2 className="mr-1.5 h-4 w-4 animate-spin" />
                    ) : (
                      <Eye className="mr-1.5 h-4 w-4" />
                    )}
                    Preview &amp; Verify
                  </Button>
                  <Button
                    type="button"
                    onClick={runAnalysis}
                    disabled={analyzing || previewing}
                    className="rounded-xl px-5"
                  >
                    {analyzing ? (
                      <>
                        <Loader2 className="mr-2 h-4 w-4 animate-spin" />
                        Analyzing…
                      </>
                    ) : (
                      <>
                        <Sparkles className="mr-2 h-4 w-4" />
                        Analyze &amp; Rank Priority
                      </>
                    )}
                  </Button>
                </div>
              </div>
            </CardContent>
          </Card>
        </div>
      </div>

      {/* Preprocessing Preview & Confirmation Panel */}
      {previewData && (
        <Card className="border-primary/25 bg-card animate-fade-up">
          <CardHeader className="pb-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <CardTitle className="text-base flex items-center gap-2">
                <ShieldCheck className="h-4 w-4 text-primary" />
                Preprocessing Preview &amp; Subject Verification
              </CardTitle>
              <div className="flex flex-wrap gap-2 text-xs font-mono">
                <Badge variant="secondary">
                  {previewData.detectedSubjectName}
                  {previewData.detectedSubjectCode ? ` (${previewData.detectedSubjectCode})` : ""}
                </Badge>
                <Badge variant="outline">Full: {previewData.selectedSyllabusRange}</Badge>
                {previewData.theorySyllabusRange && (
                  <Badge variant="outline" className="border-emerald-500/30 text-emerald-700 dark:text-emerald-300">
                    {previewData.analysisScope === "PRACTICAL" ? "Practical" : "Theory"}: {previewData.theorySyllabusRange}
                  </Badge>
                )}
                <Badge variant="outline">
                  {previewData.noiseLinesRemoved} noise lines stripped
                </Badge>
              </div>
            </div>
          </CardHeader>
          <CardContent className="space-y-4">
            {previewData.subjectUnavailable && (
              <div className="rounded-xl border border-destructive/40 bg-destructive/10 p-3 text-xs text-destructive flex items-start gap-2">
                <ShieldBan className="h-4 w-4 shrink-0 mt-0.5" />
                <div>
                  <div className="font-semibold">
                    Detailed syllabus unavailable in this curriculum document
                  </div>
                  <p className="mt-0.5 opacity-90">
                    This subject was found in the course catalog, but its unit-by-unit syllabus pages are not included in this PDF. Indexly will not substitute another subject.
                  </p>
                </div>
              </div>
            )}
            {/* Multi-Subject Confirmation Picker */}
            {previewData.multiSubjectSyllabus && previewData.subjectCandidates.length > 1 && (
              <div className="rounded-xl border border-amber-500/30 bg-amber-500/5 p-3 space-y-2">
                <div className="text-xs font-semibold flex items-center gap-1.5 text-amber-700 dark:text-amber-300">
                  <ShieldAlert className="h-4 w-4" />
                  {previewData.requiresSubjectConfirmation
                    ? "Multiple plausible subjects found in curriculum — click to confirm target section:"
                    : "Multi-subject curriculum sliced (click to switch subject section):"}
                </div>
                <div className="flex flex-wrap gap-2">
                  {previewData.subjectCandidates.map((cand) => {
                    const isSelected = selectedCandidateId
                      ? selectedCandidateId === cand.candidateId
                      : cand.subjectName === previewData.detectedSubjectName;
                    return (
                      <button
                        key={cand.candidateId}
                        type="button"
                        onClick={() => {
                          setSelectedCandidateId(cand.candidateId);
                          void runPreview(cand.candidateId);
                        }}
                        className={`rounded-lg border px-3 py-1.5 text-xs text-left transition-colors cursor-pointer ${
                          isSelected
                            ? "border-primary bg-primary text-primary-foreground"
                            : "border-border bg-background hover:bg-muted"
                        }`}
                      >
                        <div className="font-semibold">
                          {cand.subjectCode ? `${cand.subjectCode}: ` : ""}
                          {cand.subjectName}
                        </div>
                        <div className="text-[10px] opacity-80 font-mono">
                          pp.{cand.startPage}–{cand.endPage} · score {cand.matchScore}
                        </div>
                      </button>
                    );
                  })}
                </div>
              </div>
            )}

            {/* Paper Audit Summary */}
            <div className="grid grid-cols-2 gap-2 sm:grid-cols-5 text-xs font-mono">
              <div className="rounded-lg bg-muted/40 p-2.5">
                <div className="text-muted-foreground text-[10px]">Accepted</div>
                <div className="font-bold text-emerald-600 dark:text-emerald-400">
                  {previewData.acceptedPapersCount} paper(s)
                </div>
              </div>
              <div className="rounded-lg bg-muted/40 p-2.5">
                <div className="text-muted-foreground text-[10px]">Rejected</div>
                <div className="font-bold text-destructive">
                  {previewData.rejectedPapersCount} unrelated
                </div>
              </div>
              <div className="rounded-lg bg-muted/40 p-2.5">
                <div className="text-muted-foreground text-[10px]">Duplicates</div>
                <div className="font-bold">{previewData.duplicatePapersRemoved} removed</div>
              </div>
              <div className="rounded-lg bg-muted/40 p-2.5">
                <div className="text-muted-foreground text-[10px]">Extracted Qs</div>
                <div className="font-bold">{previewData.totalQuestionsExtracted}</div>
              </div>
              <div className="rounded-lg bg-muted/40 p-2.5">
                <div className="text-muted-foreground text-[10px]">Low Confidence</div>
                <div className="font-bold">{previewData.lowConfidenceQuestionCount} Qs</div>
              </div>
            </div>

            {previewData.paperSummaries.length > 0 && (
              <div className="space-y-2">
                {previewData.paperSummaries.map((ps) => (
                  <div
                    key={ps.paperId}
                    className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-border/70 bg-background px-3 py-2 text-xs"
                  >
                    <div className="space-y-0.5">
                      <div className="flex flex-wrap items-center gap-2">
                        <Badge variant="outline" className={paperStatusStyle(ps.status)}>
                          {ps.status}
                        </Badge>
                        <span className="font-semibold">{ps.paperLabel}</span>
                        {ps.detectedSubjectCode && (
                          <span className="font-mono text-muted-foreground">
                            [{ps.detectedSubjectCode}]
                          </span>
                        )}
                        <span className="font-mono text-muted-foreground">
                          {ps.year ?? ""} {ps.session ?? ""} · pp.{ps.pageStart}–{ps.pageEnd} ·{" "}
                          {ps.extractedQuestionCount} Qs
                        </span>
                      </div>
                      <div className="text-muted-foreground">{ps.reason}</div>
                    </div>
                    {(ps.status === "AMBIGUOUS" || ps.status === "REJECTED_UNRELATED") && (
                      <div className="flex items-center gap-1.5">
                        <Button
                          type="button"
                          size="xs"
                          variant="outline"
                          onClick={() => {
                            const next = { ...paperOverrides, [ps.paperId]: "ACCEPT" as const };
                            setPaperOverrides(next);
                            void runPreview(undefined, next);
                          }}
                        >
                          Include Anyway
                        </Button>
                      </div>
                    )}
                    {ps.status === "ACCEPTED" && paperOverrides[ps.paperId] === "ACCEPT" && (
                      <Button
                        type="button"
                        size="xs"
                        variant="ghost"
                        onClick={() => {
                          const next = { ...paperOverrides };
                          delete next[ps.paperId];
                          setPaperOverrides(next);
                          void runPreview(undefined, next);
                        }}
                      >
                        Reset Override
                      </Button>
                    )}
                  </div>
                ))}
              </div>
            )}

            {previewData.indexedDocuments && previewData.indexedDocuments.length > 0 && (
              <div className="space-y-1.5 rounded-lg border border-border/70 bg-muted/20 p-3 text-xs">
                <div className="font-semibold">
                  Textbook / Notes Filter ({allowedTextbookDocuments.length === 0 ? "All indexed PDFs" : `${allowedTextbookDocuments.length} selected`})
                </div>
                <div className="flex flex-wrap gap-1.5">
                  {previewData.indexedDocuments.map((docName) => {
                    const active = allowedTextbookDocuments.includes(docName);
                    return (
                      <button
                        key={docName}
                        type="button"
                        onClick={() =>
                          setAllowedTextbookDocuments((prev) =>
                            prev.includes(docName)
                              ? prev.filter((d) => d !== docName)
                              : [...prev, docName],
                          )
                        }
                        className={`rounded-md border px-2 py-1 font-mono text-[11px] transition-colors cursor-pointer ${
                          active
                            ? "border-primary bg-primary text-primary-foreground"
                            : "border-border bg-background hover:bg-muted"
                        }`}
                      >
                        {docName}
                      </button>
                    );
                  })}
                </div>
              </div>
            )}

            {previewData.extractedQuestions && previewData.extractedQuestions.length > 0 && (
              <details className="rounded-lg border border-border/70 bg-muted/20 p-3 text-xs">
                <summary className="cursor-pointer font-semibold select-none">
                  Review Extracted Questions ({previewData.extractedQuestions.length - excludedQuestionIds.length} active / {previewData.extractedQuestions.length} total)
                </summary>
                <div className="mt-2 max-h-60 overflow-y-auto space-y-1.5 pr-1">
                  {previewData.extractedQuestions.map((eq) => {
                    const isExcluded = excludedQuestionIds.includes(eq.id);
                    return (
                      <label
                        key={eq.id}
                        className={`flex items-start gap-2 rounded border px-2.5 py-1.5 cursor-pointer ${
                          isExcluded
                            ? "border-destructive/30 bg-destructive/5 opacity-60 line-through"
                            : "border-border/60 bg-background"
                        }`}
                      >
                        <input
                          type="checkbox"
                          checked={!isExcluded}
                          onChange={() =>
                            setExcludedQuestionIds((prev) =>
                              prev.includes(eq.id)
                                ? prev.filter((id) => id !== eq.id)
                                : [...prev, eq.id],
                            )
                          }
                          className="mt-0.5"
                        />
                        <span className="flex-1">
                          <span className="font-mono text-[10px] text-muted-foreground mr-1.5">
                            [{eq.paperLabel} · {eq.marks}M]
                          </span>
                          {eq.rawText}
                        </span>
                      </label>
                    );
                  })}
                </div>
              </details>
            )}

            {previewData.warnings.length > 0 && (
              <div className="rounded-lg border border-amber-500/30 bg-amber-500/5 p-2.5 space-y-1 text-xs text-amber-700 dark:text-amber-300">
                {previewData.warnings.map((w, i) => (
                  <div key={i} className="flex items-start gap-1.5">
                    <AlertTriangle className="h-3.5 w-3.5 shrink-0 mt-0.5" />
                    <span>{w}</span>
                  </div>
                ))}
              </div>
            )}
          </CardContent>
        </Card>
      )}

      {/* Results Dashboard */}
      {result && (
        <div className="space-y-6 animate-fade-up">
          {/* KPI Summary Row */}
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <Card size="sm">
              <CardContent className="pt-1">
                <div className="text-xs text-muted-foreground">Syllabus Coverage</div>
                <div className="mt-1 text-2xl font-bold font-mono">
                  {result.syllabusCoveragePercent}%
                </div>
                <div className="text-[11px] text-muted-foreground">
                  {result.dsaTelemetry.totalSyllabusTopics} examinable topics
                </div>
              </CardContent>
            </Card>

            <Card size="sm">
              <CardContent className="pt-1">
                <div className="text-xs text-muted-foreground">High-Priority PYQs</div>
                <div className="mt-1 text-2xl font-bold font-mono text-emerald-600 dark:text-emerald-400">
                  {result.mustPracticeCount}
                </div>
                <div className="text-[11px] text-muted-foreground">
                  {practicedCount}/{result.recommendedQuestions.length} marked practiced
                </div>
              </CardContent>
            </Card>

            <Card size="sm">
              <CardContent className="pt-1">
                <div className="text-xs text-muted-foreground">Cohesion-Guarded DSU Clusters</div>
                <div className="mt-1 text-2xl font-bold font-mono">
                  {result.dsaTelemetry.clusterCount}
                </div>
                <div className="text-[11px] text-muted-foreground">
                  {result.dsaTelemetry.dsuUnionOperations} merges ·{" "}
                  {result.dsaTelemetry.dsuCohesionRejections ?? 0} transitive merges blocked
                </div>
              </CardContent>
            </Card>

            <Card size="sm">
              <CardContent className="pt-1">
                <div className="text-xs text-muted-foreground">Engine Latency</div>
                <div className="mt-1 text-2xl font-bold font-mono">
                  {result.dsaTelemetry.analysisTimeMs} ms
                </div>
                <div className="text-[11px] text-muted-foreground">
                  {result.dsaTelemetry.totalPapers} unique exam(s) ·{" "}
                  {result.dsaTelemetry.tfidfVocabularySize} stems
                </div>
              </CardContent>
            </Card>
          </div>

          {result.profDirectives.length > 0 && (
            <Card size="sm" className="border-amber-500/30 bg-amber-500/5">
              <CardContent className="space-y-2">
                <div className="text-xs font-semibold uppercase tracking-wider text-amber-700 dark:text-amber-300">
                  Professor Directives Applied ({result.profDirectives.length})
                </div>
                <div className="flex flex-wrap gap-2">
                  {result.profDirectives.map((dir, i) => (
                    <div
                      key={i}
                      className="flex items-center gap-2 rounded-lg border border-border bg-background px-2.5 py-1.5 text-xs"
                    >
                      <Badge
                        variant={
                          dir.directiveType === "EXCLUDE" ? "destructive" : "secondary"
                        }
                        className="text-[10px]"
                      >
                        {dir.directiveType}
                      </Badge>
                      <span className="font-medium">{dir.rawLine}</span>
                      <span className="text-muted-foreground font-mono text-[11px]">
                        ({dir.affectedQuestionCount} Qs)
                      </span>
                    </div>
                  ))}
                </div>
              </CardContent>
            </Card>
          )}

          {result.llmAssistUsed && result.llmSummary && (
            <Card className="border-primary/30 bg-primary/5">
              <CardContent className="pt-4 text-xs space-y-1">
                <div className="font-semibold text-primary uppercase tracking-wider">
                  LLM Grounded Study Summary
                </div>
                <p className="text-muted-foreground whitespace-pre-line">{result.llmSummary}</p>
              </CardContent>
            </Card>
          )}

          {/* Tab Switcher + Export */}
          <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
            <div className="flex flex-wrap gap-2">
              <Button
                type="button"
                size="sm"
                variant={activeTab === "questions" ? "default" : "outline"}
                onClick={() => setActiveTab("questions")}
              >
                <Target className="mr-1.5 h-3.5 w-3.5" />
                Practice Priority ({result.recommendedQuestions.length})
              </Button>
              <Button
                type="button"
                size="sm"
                variant={activeTab === "units" ? "default" : "outline"}
                onClick={() => setActiveTab("units")}
              >
                <BarChart3 className="mr-1.5 h-3.5 w-3.5" />
                Unit Weightage &amp; Gaps ({result.unitBreakdown.length})
              </Button>
              <Button
                type="button"
                size="sm"
                variant={activeTab === "excluded" ? "default" : "outline"}
                onClick={() => setActiveTab("excluded")}
              >
                <ShieldBan className="mr-1.5 h-3.5 w-3.5" />
                Excluded by Prof ({result.excludedQuestions.length})
              </Button>
              <Button
                type="button"
                size="sm"
                variant={activeTab === "dsa" ? "default" : "outline"}
                onClick={() => setActiveTab("dsa")}
              >
                <Cpu className="mr-1.5 h-3.5 w-3.5" />
                DSA Proof
              </Button>
            </div>

            <Button
              type="button"
              size="sm"
              variant="outline"
              onClick={exportPracticeMarkdown}
            >
              <Download className="mr-1.5 h-3.5 w-3.5" /> Export Practice Sheet (.md)
            </Button>
          </div>

          {activeTab === "questions" && (
            <div className="space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex flex-wrap items-center gap-2">
                  <Filter className="h-3.5 w-3.5 text-muted-foreground" />
                  {[
                    { id: "ALL", label: "All Historical PYQs" },
                    { id: "PROF_FOCUS", label: "Prof Focus" },
                    { id: "MUST_PRACTICE", label: "Must Practice" },
                    { id: "CONFIRMED", label: "Confirmed in Syllabus" },
                    { id: "NUMERICAL", label: "Numericals" },
                    { id: "DERIVATION", label: "Derivations" },
                  ].map((f) => (
                    <button
                      key={f.id}
                      type="button"
                      onClick={() => setTierFilter(f.id)}
                      className={`rounded-full border px-3 py-1 text-xs transition-colors cursor-pointer ${
                        tierFilter === f.id
                          ? "border-primary bg-primary text-primary-foreground"
                          : "border-border bg-background text-muted-foreground hover:text-foreground"
                      }`}
                    >
                      {f.label}
                    </button>
                  ))}
                </div>
                <span className="text-[11px] text-muted-foreground">
                  Evidence-based practice priority (0–100 scale)
                </span>
              </div>

              {filteredQuestions.map((q) => (
                <QuestionCard
                  key={q.clusterId}
                  q={q}
                  practiced={!!practicedIds[q.clusterId]}
                  expanded={!!expandedIds[q.clusterId]}
                  onTogglePracticed={() => togglePracticed(q.clusterId)}
                  onToggleExpanded={() => toggleExpanded(q.clusterId)}
                />
              ))}

              {filteredQuestions.length === 0 && (
                <Card>
                  <CardContent className="py-8 text-center text-sm text-muted-foreground">
                    No historical PYQs match the selected filter.
                  </CardContent>
                </Card>
              )}

              {result.gapPracticePrompts.length > 0 && (
                <div className="space-y-3 pt-4">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex items-center gap-2">
                      <AlertTriangle className="h-4 w-4 text-amber-500" />
                      <h3 className="font-semibold text-base">
                        Generated Practice Prompts for Syllabus Gaps &amp; Modified Topics (
                        {result.gapPracticePrompts.length})
                      </h3>
                    </div>
                    <Badge variant="outline" className="text-[11px]">
                      Synthetic Prompts · 0 Past Exam Claims
                    </Badge>
                  </div>
                  <div className="grid gap-3 md:grid-cols-2">
                    {result.gapPracticePrompts.map((gap) => (
                      <Card key={gap.clusterId} size="sm" className="border-dashed">
                        <CardContent className="space-y-2">
                          <div className="flex flex-wrap items-center justify-between gap-2">
                            <div className="flex items-center gap-1.5">
                              <Badge
                                variant="outline"
                                className={tierStyle(gap.priorityTier)}
                              >
                                {tierLabel(gap.priorityTier)}
                              </Badge>
                              <Badge variant="secondary" className="text-[10px]">
                                Synthetic Prompt
                              </Badge>
                            </div>
                            <span className="text-[11px] font-mono text-muted-foreground">
                              {gap.matchedUnit}
                            </span>
                          </div>
                          <p className="font-medium text-sm">{gap.canonicalQuestion}</p>
                          <p className="text-xs text-muted-foreground">
                            {gap.recommendationReason}
                          </p>
                          {gap.textbookReferences && gap.textbookReferences.length > 0 && (
                            <div className="pt-1 text-xs text-primary flex items-center gap-1.5">
                              <BookOpen className="h-3.5 w-3.5 shrink-0" />
                              <span className="truncate">
                                Textbook: {gap.textbookReferences[0].documentName} (p.{" "}
                                {gap.textbookReferences[0].pageMatches
                                  .map((p) => p.pageNumber)
                                  .join(", ")}
                                · score {gap.textbookReferences[0].score})
                              </span>
                            </div>
                          )}
                        </CardContent>
                      </Card>
                    ))}
                  </div>
                </div>
              )}
            </div>
          )}

          {activeTab === "units" && (
            <div className="space-y-4">
              {result.unitBreakdown.map((unit) => (
                <Card key={unit.unitName}>
                  <CardHeader className="pb-2">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <CardTitle className="text-base">{unit.unitName}</CardTitle>
                      <div className="flex items-center gap-2 font-mono text-xs">
                        {unit.likelihoodBand && (
                          <Badge variant="outline">{unit.likelihoodBand.replace(/_/g, " ")}</Badge>
                        )}
                        <Badge variant="secondary">{unit.weightagePercent}% marks</Badge>
                        <Badge variant="outline">
                          {unit.coveredTopicCount}/{unit.topicCount} topics asked
                        </Badge>
                        <Badge variant="outline">{unit.totalMarks}M total</Badge>
                      </div>
                    </div>
                  </CardHeader>
                  <CardContent className="space-y-3">
                    <div className="h-2 w-full rounded-full bg-muted overflow-hidden">
                      <div
                        className="h-full bg-primary transition-all"
                        style={{ width: `${Math.min(100, unit.weightagePercent)}%` }}
                      />
                    </div>
                    <div className="flex flex-wrap gap-2">
                      {unit.topics.map((t) => (
                        <div
                          key={t.id}
                          className={`rounded-lg border px-2.5 py-1.5 text-xs ${coverageChipClass(t.coverageStatus)}`}
                          title={
                            t.profReason ||
                            (t.sourcePage ? `Syllabus p.${t.sourcePage}` : undefined)
                          }
                        >
                          <span className="font-medium">{t.topicName}</span>
                          <span className="ml-1.5 font-mono text-[10px] opacity-80">
                            {t.coverageStatus === "EXCLUDED"
                              ? "EXCLUDED"
                              : t.matchedQuestionCount > 0
                                ? `${t.matchedQuestionCount} exam(s) · ${t.totalMarksSeen}M`
                                : "GAP"}
                          </span>
                        </div>
                      ))}
                    </div>
                  </CardContent>
                </Card>
              ))}
            </div>
          )}

          {activeTab === "excluded" && (
            <div className="space-y-3">
              {result.excludedQuestions.length === 0 ? (
                <Card>
                  <CardContent className="py-8 text-center text-sm text-muted-foreground">
                    No PYQs were excluded. Add lines like &quot;Skip Thrashing&quot; in Prof Notes to filter outdated topics.
                  </CardContent>
                </Card>
              ) : (
                result.excludedQuestions.map((q) => (
                  <Card key={q.clusterId} className="border-destructive/30 bg-destructive/5">
                    <CardContent className="space-y-1.5">
                      <div className="flex items-center justify-between gap-2">
                        <Badge variant="destructive">Excluded</Badge>
                        <span className="text-xs font-mono text-muted-foreground">
                          {q.distinctYears.join(", ")} · {q.matchedTopic}
                        </span>
                      </div>
                      <p className="text-sm font-medium line-through opacity-80">
                        {q.canonicalQuestion}
                      </p>
                      <p className="text-xs text-destructive">{q.profAdjustmentNote}</p>
                    </CardContent>
                  </Card>
                ))
              )}
            </div>
          )}

          {activeTab === "dsa" && (
            <div className="grid gap-4 sm:grid-cols-2">
              <Card>
                <CardHeader>
                  <CardTitle className="text-base flex items-center gap-2">
                    <GitMerge className="h-4 w-4 text-primary" />
                    Cohesion-Guarded Disjoint Set Union
                  </CardTitle>
                </CardHeader>
                <CardContent className="space-y-2 text-sm text-muted-foreground">
                  <p>
                    Parsed <strong>{result.dsaTelemetry.totalParsedQuestions}</strong>{" "}
                    questions across <strong>{result.dsaTelemetry.totalPapers}</strong>{" "}
                    unique exams, evaluated{" "}
                    <strong>{result.dsaTelemetry.similarityEdges}</strong> intent-compatible
                    edges, executed <strong>{result.dsaTelemetry.dsuUnionOperations}</strong>{" "}
                    merges, and blocked{" "}
                    <strong>{result.dsaTelemetry.dsuCohesionRejections ?? 0}</strong>{" "}
                    transitive over-merges.
                  </p>
                </CardContent>
              </Card>

              <Card>
                <CardHeader>
                  <CardTitle className="text-base flex items-center gap-2">
                    <Layers className="h-4 w-4 text-primary" />
                    Trie + MyHashTable + Min-Heap Top-K
                  </CardTitle>
                </CardHeader>
                <CardContent className="space-y-2 text-sm text-muted-foreground">
                  <p>
                    Indexed <strong>{result.dsaTelemetry.tfidfVocabularySize}</strong>{" "}
                    stemmed terms across <strong>{result.dsaTelemetry.trieNodeCount}</strong>{" "}
                    Trie nodes, filtered noise via <code>MyHashTable</code>, and streamed top{" "}
                    <strong>{result.recommendedQuestions.length}</strong> targets through{" "}
                    <code>TopKHeap</code> in{" "}
                    <strong>{result.dsaTelemetry.analysisTimeMs} ms</strong>.
                  </p>
                </CardContent>
              </Card>
            </div>
          )}
        </div>
      )}
    </section>
  );
}

function QuestionCard({
  q,
  practiced,
  expanded,
  onTogglePracticed,
  onToggleExpanded,
}: {
  q: QuestionCluster;
  practiced: boolean;
  expanded: boolean;
  onTogglePracticed: () => void;
  onToggleExpanded: () => void;
}) {
  const align = alignmentBadge(q.alignmentStatus);

  return (
    <Card
      className={`transition-all ${practiced ? "opacity-65 bg-muted/20" : "hover:border-primary/30"}`}
    >
      <CardContent className="space-y-3">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={onTogglePracticed}
              className="flex items-center gap-1.5 text-xs font-mono text-muted-foreground hover:text-foreground cursor-pointer"
              title="Mark as practiced"
            >
              <CheckCircle2
                className={`h-4 w-4 ${practiced ? "text-emerald-500" : "text-muted-foreground/50"}`}
              />
              #{q.rank}
            </button>
            <Badge variant="outline" className={tierStyle(q.priorityTier)}>
              {tierLabel(q.priorityTier)}
            </Badge>
            <Badge variant="outline" className={align.cls}>
              {align.label}
            </Badge>
            <Badge variant="secondary" className="font-mono text-[11px]">
              {q.questionIntent || q.questionType}
            </Badge>
            <Badge variant="outline" className="font-mono text-[11px]">
              {q.repeatCount} exam{q.repeatCount === 1 ? "" : "s"} ({q.distinctYears.join(", ")})
            </Badge>
            <Badge variant="outline" className="font-mono text-[11px]">
              Avg {q.averageMarks}M
            </Badge>
          </div>

          <div className="flex items-center gap-2">
            <span className="font-mono text-sm font-bold text-primary">
              {q.priorityScore}/100
            </span>
            <Button
              type="button"
              size="xs"
              variant="ghost"
              onClick={onToggleExpanded}
            >
              {expanded ? (
                <>
                  Hide <ChevronUp className="ml-1 h-3.5 w-3.5" />
                </>
              ) : (
                <>
                  Details <ChevronDown className="ml-1 h-3.5 w-3.5" />
                </>
              )}
            </Button>
          </div>
        </div>

        <p className={`text-sm sm:text-base font-medium leading-relaxed ${practiced ? "line-through" : ""}`}>
          {q.canonicalQuestion}
        </p>

        <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-muted-foreground">
          <span>
            <strong className="text-foreground/80">{q.matchedUnit}</strong> ·{" "}
            {q.matchedTopic}
            {q.secondaryTopics && q.secondaryTopics.length > 0
              ? ` (+ ${q.secondaryTopics.join(", ")})`
              : ""}
          </span>
          <span>{q.recommendationReason}</span>
        </div>

        {q.textbookReferences && q.textbookReferences.length > 0 && (
          <div className="rounded-lg border border-border/60 bg-muted/30 p-2.5 space-y-1.5">
            <div className="flex items-center justify-between text-xs font-medium text-primary">
              <span className="flex items-center gap-1.5">
                <BookOpen className="h-3.5 w-3.5" />
                Textbook / Notes Supporting Pages
              </span>
              <span className="font-mono text-[11px] text-muted-foreground">
                Relevance {q.textbookReferences[0].score}
              </span>
            </div>
            {q.textbookReferences.map((ref) => (
              <div key={ref.documentName} className="text-xs text-muted-foreground space-y-1">
                <div>
                  <span className="font-medium text-foreground">{ref.documentName}</span>{" "}
                  — Pages{" "}
                  <span className="font-mono text-primary">
                    {ref.pageMatches.map((p) => p.pageNumber).join(", ")}
                  </span>
                </div>
                {ref.pageMatches[0]?.snippets?.[0] && (
                  <p
                    className="text-[11px] text-foreground/75 [&>mark]:bg-primary/20 [&>mark]:text-primary [&>mark]:font-semibold [&>mark]:px-0.5"
                    dangerouslySetInnerHTML={{
                      __html: `p.${ref.pageMatches[0].pageNumber}: &ldquo;${ref.pageMatches[0].snippets[0].text}&rdquo;`,
                    }}
                  />
                )}
              </div>
            ))}
          </div>
        )}

        {expanded && (
          <div className="space-y-3 border-t border-border/60 pt-3">
            {q.alignmentExplanation && (
              <div className="text-xs text-muted-foreground">
                <strong>Alignment:</strong> {q.alignmentExplanation} ·{" "}
                <strong>Cohesion:</strong> {q.clusterCohesion ?? 1.0} ·{" "}
                <strong>Extraction confidence:</strong> {q.averageExtractionConfidence ?? 0.9}
              </div>
            )}

            <div className="grid grid-cols-2 gap-2 sm:grid-cols-6 text-xs font-mono">
              <div className="rounded-md bg-muted/40 p-2">
                <div className="text-muted-foreground text-[10px]">Unique Freq</div>
                <div className="font-bold">+{q.scoreBreakdown.repeatScore}</div>
              </div>
              <div className="rounded-md bg-muted/40 p-2">
                <div className="text-muted-foreground text-[10px]">Marks</div>
                <div className="font-bold">+{q.scoreBreakdown.marksScore}</div>
              </div>
              <div className="rounded-md bg-muted/40 p-2">
                <div className="text-muted-foreground text-[10px]">Consistency</div>
                <div className="font-bold">+{q.scoreBreakdown.recencyScore}</div>
              </div>
              <div className="rounded-md bg-muted/40 p-2">
                <div className="text-muted-foreground text-[10px]">Syllabus</div>
                <div className="font-bold">+{q.scoreBreakdown.syllabusScore}</div>
              </div>
              <div className="rounded-md bg-muted/40 p-2">
                <div className="text-muted-foreground text-[10px]">Quality</div>
                <div className="font-bold">+{q.scoreBreakdown.cohesionScore}</div>
              </div>
              <div className="rounded-md bg-muted/40 p-2">
                <div className="text-muted-foreground text-[10px]">Prof Boost</div>
                <div className="font-bold text-amber-600 dark:text-amber-400">
                  +{q.scoreBreakdown.profBoostScore}
                </div>
              </div>
            </div>

            {q.variations.length > 0 && (
              <div className="space-y-1.5">
                <div className="text-xs font-semibold text-muted-foreground">
                  Supporting Exam Appearances ({q.variations.length})
                </div>
                {q.variations.map((v) => (
                  <div
                    key={v.id}
                    className="rounded-lg border border-border/50 bg-background px-3 py-2 text-xs space-y-1"
                  >
                    <div className="flex flex-wrap items-center gap-2 font-mono text-[11px] text-muted-foreground">
                      <span className="font-semibold text-foreground">
                        {v.paperLabel}
                      </span>
                      <span>· {v.questionNumber}</span>
                      <span>· {v.marks}M</span>
                      {v.pageNumber && <span>· p.{v.pageNumber}</span>}
                      {v.extractionConfidence !== undefined && (
                        <span>· conf {Math.round(v.extractionConfidence * 100)}%</span>
                      )}
                      {v.orOption && <Badge variant="outline">OR choice</Badge>}
                    </div>
                    <p className="text-foreground/90">{v.rawText}</p>
                  </div>
                ))}
              </div>
            )}
          </div>
        )}
      </CardContent>
    </Card>
  );
}
