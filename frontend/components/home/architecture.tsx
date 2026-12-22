"use client";

import { AppWindow, Cpu, Database, Network, ShieldCheck } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Reveal } from "./reveal";

export function Architecture() {
  const PIPELINE = [
    {
      icon: AppWindow,
      title: "1. Study & PYQ Workspace",
      tech: "Next.js 16 & Tailwind CSS",
      description:
        "Captures syllabus PDFs/text, multi-year PYQ papers, optional professor hints, and live Trie-autocompleted textbook searches.",
    },
    {
      icon: ShieldCheck,
      title: "2. Backend-for-Frontend (BFF)",
      tech: "Route Handlers & Server Actions",
      description:
        "Streams up to 50 MB PDFs, proxies autocomplete/telemetry requests with AbortController support, and isolates the Spring Boot backend URL.",
    },
    {
      icon: Network,
      title: "3. PDF & Question Parsing Core",
      tech: "Spring Boot 4 · Java 21 · PDFBox 3",
      description:
        "Uses layout-sorted PDFBox extraction and finite-state parsers to split syllabus units, PYQ stems/marks/types, and prof directives.",
    },
    {
      icon: Cpu,
      title: "4. Hand-Built DSA Intelligence Layer",
      tech: "DSU · TF-IDF · Trie · TopKHeap",
      description:
        "Clusters repeated PYQs via Disjoint Set Union, aligns them to syllabus topics with bigram TF-IDF Cosine Similarity, and ranks targets via Min-Heap.",
    },
    {
      icon: Database,
      title: "5. Persistent Truth & RAM Index",
      tech: "Supabase PostgreSQL + InvertedIndex",
      description:
        "Persists uploaded textbooks via JDBC/Flyway and hydrates thread-safe RAM hash tables & Bloom filters to link PYQs directly to textbook pages.",
    },
  ];

  return (
    <section className="space-y-12">
      <Reveal className="text-center">
        <Badge
          variant="outline"
          className="mb-4 rounded-full px-3 py-1 text-muted-foreground"
        >
          The Pipeline
        </Badge>
        <h2 className="text-3xl font-bold tracking-tight sm:text-4xl">
          System Architecture
        </h2>
        <p className="mx-auto mt-4 max-w-2xl text-muted-foreground text-lg">
          Separating persistent database storage from deterministic, sub-millisecond
          in-memory Data Structures &amp; Algorithms.
        </p>
      </Reveal>

      <div className="relative mx-auto max-w-3xl px-4 sm:px-0">
        <div className="absolute left-[39px] sm:left-[24px] top-4 bottom-4 w-px bg-linear-to-b from-primary/50 via-primary/20 to-transparent" />

        <div className="space-y-8">
          {PIPELINE.map((step, i) => (
            <Reveal key={step.title} delay={i * 100}>
              <div className="relative flex items-start gap-6 group">
                <div className="relative z-10 flex h-12 w-12 shrink-0 items-center justify-center rounded-full border border-border bg-background shadow-sm transition-transform duration-300 group-hover:scale-110 group-hover:border-primary/50 group-hover:text-primary">
                  <step.icon className="h-5 w-5" />
                </div>

                <div className="flex-1 rounded-xl border border-border/60 bg-card p-5 shadow-sm transition-all hover:border-primary/20 hover:shadow-md">
                  <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2 mb-2">
                    <h3 className="font-bold text-lg">{step.title}</h3>
                    <Badge
                      variant="secondary"
                      className="w-fit font-mono text-xs opacity-80"
                    >
                      {step.tech}
                    </Badge>
                  </div>
                  <p className="text-muted-foreground leading-relaxed">
                    {step.description}
                  </p>
                </div>
              </div>
            </Reveal>
          ))}
        </div>
      </div>
    </section>
  );
}
