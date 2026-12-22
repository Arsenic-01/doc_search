"use client";

import { Badge } from "@/components/ui/badge";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from "@/components/ui/dialog";
import {
  ArrowRight,
  ArrowUpDown,
  Braces,
  Check,
  ChevronRight,
  GitBranch,
  GitMerge,
  Hash,
  ListTree,
  Zap,
} from "lucide-react";
import { Reveal } from "./reveal";

export function Features() {
  const FEATURES = [
    {
      icon: GitMerge,
      title: "Union-Find (DSU) Question Clustering",
      tag: "O(α(N)) merge",
      description:
        "Disjoint Set Union with path compression collapses reworded PYQs across years into unified question clusters using cosine + Jaccard similarity edges.",
      visual: (
        <div className="flex flex-col gap-4 p-6 font-mono text-xs sm:text-sm">
          <div className="grid gap-3 sm:grid-cols-2">
            <div className="rounded-lg border bg-background p-3">
              <div className="text-[11px] text-muted-foreground">2022 · Q3</div>
              <div>&ldquo;Explain Banker&apos;s algorithm for deadlock avoidance&rdquo;</div>
            </div>
            <div className="rounded-lg border bg-background p-3">
              <div className="text-[11px] text-muted-foreground">2024 · Q3</div>
              <div>&ldquo;Solve safety sequence using Banker&apos;s&rdquo;</div>
            </div>
          </div>
          <div className="flex items-center justify-center gap-2 rounded-lg border border-emerald-500/30 bg-emerald-500/10 p-3 text-emerald-600 dark:text-emerald-400">
            <Check className="h-4 w-4" /> Similarity 0.68 &ge; 0.42 &rarr; union(Q3_22,
            Q3_24) &rarr; Cluster Repeat = 2&times;
          </div>
        </div>
      ),
    },
    {
      icon: ArrowUpDown,
      title: "TF-IDF Cosine + Bigram Alignment",
      tag: "Vector space",
      description:
        "Sparse TF-IDF vectors over stemmed unigrams, bigrams, and academic synonyms align every PYQ and professor note to exact syllabus units.",
      visual: (
        <div className="flex flex-col gap-4 p-6 font-mono text-sm">
          <div className="flex items-center justify-between border-b pb-3">
            <div>
              <div className="font-bold text-primary">Syllabus Vector</div>
              <div className="text-xs text-muted-foreground">
                [banker, algorithm, banker_algorithm, deadlock, avoid]
              </div>
            </div>
            <Badge>Normalized</Badge>
          </div>
          <div className="flex items-center justify-between">
            <div className="font-bold">Cosine Similarity Score</div>
            <div className="text-xl font-bold text-primary">0.84</div>
          </div>
        </div>
      ),
    },
    {
      icon: Hash,
      title: "Hand-built hash tables",
      tag: "O(1) lookup",
      description:
        "Polynomial rolling hashing with chaining powers O(1) inverted index lookups and academic acronym expansion — no standard library HashMap.",
      visual: (
        <div className="flex flex-col md:flex-row items-center justify-between gap-6 p-6 font-mono text-sm">
          <div className="flex flex-col gap-2 items-center">
            <Badge variant="outline" className="text-base py-1">
              &ldquo;quicksort&rdquo;
            </Badge>
            <span className="text-muted-foreground text-xs">Search Query</span>
          </div>
          <ArrowRight className="text-muted-foreground hidden md:block" />
          <div className="flex flex-col items-center p-3 rounded-lg border border-dashed bg-background">
            <span className="text-xs text-muted-foreground mb-1">
              Hash Function
            </span>
            <span className="text-primary font-bold">
              h(&ldquo;quicksort&rdquo;) % 4 = 2
            </span>
          </div>
          <ArrowRight className="text-muted-foreground hidden md:block" />
          <div className="flex flex-col border rounded-lg bg-background overflow-hidden w-52">
            <div className="flex px-3 py-2 border-b text-muted-foreground">
              Bucket 0: null
            </div>
            <div className="flex px-3 py-2 border-b text-muted-foreground">
              Bucket 1: [ &ldquo;array&rdquo; ]
            </div>
            <div className="flex px-3 py-2 border-b bg-primary/10 border-primary/30 text-primary font-bold shadow-inner">
              Bucket 2: [ &ldquo;quicksort&rdquo; ]
            </div>
            <div className="flex px-3 py-2 text-muted-foreground">
              Bucket 3: [ &ldquo;tree&rdquo; &rarr; &ldquo;heap&rdquo; ]
            </div>
          </div>
        </div>
      ),
    },
    {
      icon: ListTree,
      title: "Inverted index in RAM",
      tag: "Word → Pages",
      description:
        "Every word maps to sorted postings of page IDs with exact line offsets, linking PYQs directly to textbook answer pages.",
      visual: (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-8 p-4 font-mono text-sm">
          <div className="space-y-4">
            <div className="p-3 border rounded-lg bg-background shadow-sm">
              <div className="text-xs text-muted-foreground mb-1">
                Document 1 (Page 4)
              </div>
              <div>&ldquo;binary search tree&rdquo;</div>
            </div>
            <div className="p-3 border rounded-lg bg-background shadow-sm">
              <div className="text-xs text-muted-foreground mb-1">
                Document 2 (Page 9)
              </div>
              <div>&ldquo;binary heap sort&rdquo;</div>
            </div>
          </div>
          <div className="flex flex-col justify-center space-y-2 border-l pl-8 relative">
            <div className="absolute -left-3 top-1/2 -translate-y-1/2 bg-muted px-1 text-xs text-muted-foreground">
              INDEX
            </div>
            <div className="flex justify-between items-center bg-background p-2 rounded border">
              <span className="font-bold text-primary">&ldquo;binary&rdquo;</span>
              <span>&rarr; [ 4, 9 ]</span>
            </div>
            <div className="flex justify-between items-center bg-background p-2 rounded border">
              <span>&ldquo;heap&rdquo;</span> <span>&rarr; [ 9 ]</span>
            </div>
            <div className="flex justify-between items-center bg-background p-2 rounded border">
              <span>&ldquo;search&rdquo;</span> <span>&rarr; [ 4 ]</span>
            </div>
          </div>
        </div>
      ),
    },
    {
      icon: GitBranch,
      title: "Two-pointer intersection",
      tag: "O(P1 + P2)",
      description:
        "Multi-word textbook queries merge sorted postings lists in linear time with a two-pointer walk and verify exact quoted phrases.",
      visual: (
        <div className="flex flex-col items-center gap-6 p-6 font-mono text-sm">
          <div className="w-full space-y-4">
            <div className="flex items-center gap-4">
              <span className="w-24 text-right text-muted-foreground">
                &ldquo;binary&rdquo;
              </span>
              <div className="flex gap-2">
                <Badge
                  variant="outline"
                  className="w-8 h-8 flex items-center justify-center opacity-50"
                >
                  1
                </Badge>
                <Badge className="w-8 h-8 flex items-center justify-center bg-primary">
                  7
                </Badge>
              </div>
              <span className="text-xs text-primary font-bold flex items-center gap-1">
                &larr; Pointer 1
              </span>
            </div>
            <div className="flex items-center gap-4">
              <span className="w-24 text-right text-muted-foreground">
                &ldquo;search&rdquo;
              </span>
              <div className="flex gap-2">
                <Badge
                  variant="outline"
                  className="w-8 h-8 flex items-center justify-center opacity-50"
                >
                  5
                </Badge>
                <Badge className="w-8 h-8 flex items-center justify-center bg-primary">
                  7
                </Badge>
              </div>
              <span className="text-xs text-primary font-bold flex items-center gap-1">
                &larr; Pointer 2
              </span>
            </div>
          </div>
          <div className="p-3 bg-emerald-500/10 text-emerald-600 border border-emerald-500/20 rounded-lg flex items-center gap-2">
            <Check className="h-4 w-4" /> Match found at Page 7 in O(N + M)
          </div>
        </div>
      ),
    },
    {
      icon: Zap,
      title: "Generic Min-Heap Top-K",
      tag: "O(N log K)",
      description:
        "A single generic min-heap streams top-K ranked textbook results, top-K Trie completions, and top-K practice questions.",
      visual: (
        <div className="flex flex-col items-center gap-4 p-6 font-mono text-sm">
          <div className="text-muted-foreground">
            Streaming Highest-Scoring Targets...
          </div>
          <div className="flex flex-col items-center gap-2 p-4 border rounded-xl bg-background shadow-sm">
            <Badge className="bg-primary px-4 py-2 text-base">
              Min-Heap Root: 58.4 pts
            </Badge>
            <span className="text-xs text-muted-foreground">
              Any question scoring &le; root is discarded in O(1)
            </span>
          </div>
        </div>
      ),
    },
    {
      icon: Braces,
      title: "Trie for live autocomplete",
      tag: "Prefix tree",
      description:
        "A live prefix tree indexes every technical vocabulary word for instant search-as-you-type completions ranked by frequency.",
      visual: (
        <div className="flex flex-col items-center gap-4 p-6 font-mono text-sm">
          <div className="flex border rounded-lg px-4 py-3 w-56 shadow-sm bg-background items-center">
            <span className="text-primary font-bold text-lg">bank</span>
            <span className="text-muted-foreground animate-pulse text-lg">|</span>
          </div>
          <div className="text-xs text-muted-foreground">
            &rarr; banker, bankers, bank
          </div>
        </div>
      ),
    },
  ];

  return (
    <section className="space-y-8">
      <Reveal className="text-center">
        <Badge
          variant="outline"
          className="mb-4 rounded-full px-3 py-1 text-muted-foreground"
        >
          Under the hood
        </Badge>
        <h2 className="text-3xl font-bold tracking-tight sm:text-4xl">
          Data structures, not black-box APIs
        </h2>
      </Reveal>
      <div className="grid gap-4 sm:grid-cols-2">
        {FEATURES.map((f, i) => (
          <Reveal key={f.title} delay={i * 70}>
            <Dialog>
              <DialogTrigger className="w-full text-left">
                <Card className="h-full cursor-pointer hover:border-primary/50 hover:shadow-md transition-all group">
                  <CardHeader>
                    <div className="flex items-center justify-between mb-2">
                      <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-muted group-hover:bg-primary group-hover:text-primary-foreground transition-colors">
                        <f.icon className="h-4 w-4" />
                      </span>
                      <Badge variant="secondary" className="font-mono">
                        {f.tag}
                      </Badge>
                    </div>
                    <CardTitle className="text-base flex items-center gap-2">
                      {f.title}
                      <ChevronRight className="h-4 w-4 text-muted-foreground opacity-0 group-hover:opacity-100 transition-opacity -translate-x-2 group-hover:translate-x-0" />
                    </CardTitle>
                  </CardHeader>
                  <CardContent>
                    <p className="text-sm text-muted-foreground">
                      {f.description}
                    </p>
                  </CardContent>
                </Card>
              </DialogTrigger>
              <DialogContent className="sm:max-w-2xl">
                <DialogHeader>
                  <DialogTitle className="flex items-center gap-2 text-xl">
                    <f.icon className="h-5 w-5 text-primary" /> {f.title}
                  </DialogTitle>
                  <DialogDescription>{f.description}</DialogDescription>
                </DialogHeader>
                <div className="mt-4 rounded-xl border bg-muted/30 overflow-hidden">
                  {f.visual}
                </div>
              </DialogContent>
            </Dialog>
          </Reveal>
        ))}
      </div>
    </section>
  );
}
