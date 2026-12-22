"use client";

import { useState } from "react";
import { ArrowDown, BookSearch, Sparkles, Target } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Architecture } from "@/components/home/architecture";
import { Features } from "@/components/home/features";
import { PyqAnalyzer } from "@/components/home/pyq-analyzer";
import { SearchEngine } from "@/components/home/search-engine";
import { UploadZone } from "@/components/home/upload-zone";

export default function Home() {
  const [workspaceMode, setWorkspaceMode] = useState<"pyq" | "search">("pyq");

  return (
    <div className="space-y-24">
      <section className="relative flex flex-col items-center py-10 text-center sm:py-16">
        <div
          aria-hidden
          className="bg-grid absolute inset-x-0 -top-14 -z-10 h-105"
        />
        <div
          aria-hidden
          className="absolute left-1/2 top-8 -z-10 h-72 w-72 -translate-x-1/2 rounded-full bg-foreground/4 blur-3xl animate-float"
        />

        <div className="animate-fade-up">
          <Badge
            variant="outline"
            className="mb-6 rounded-full px-3 py-1 font-normal text-muted-foreground"
          >
            <Sparkles className="mr-1.5 h-3 w-3" /> Powered by custom DSA —
            Inverted Index, DSU, Trie &amp; TF-IDF
          </Badge>
        </div>
        <h1
          className="text-gradient animate-fade-up text-4xl font-bold tracking-tighter sm:text-6xl"
          style={{ animationDelay: "100ms" }}
        >
          Analyze PYQs &amp; search textbooks in milliseconds
        </h1>
        <p
          className="mt-6 max-w-2xl animate-fade-up text-base sm:text-lg text-muted-foreground"
          style={{ animationDelay: "200ms" }}
        >
          Feed your syllabus, past year question papers, and optional professor
          modifications — get ranked high-probability questions linked straight to
          exact textbook pages.
        </p>
        <div
          className="mt-8 flex flex-wrap justify-center gap-3 animate-fade-up"
          style={{ animationDelay: "300ms" }}
        >
          <Button
            size="lg"
            className="group rounded-full px-7 transition-transform hover:scale-105 active:scale-95"
            onClick={() => {
              setWorkspaceMode("pyq");
              document
                .getElementById("workspace")
                ?.scrollIntoView({ behavior: "smooth" });
            }}
          >
            <Target className="mr-2 h-4 w-4" />
            Open PYQ Analyzer
            <ArrowDown className="ml-1.5 h-4 w-4 transition-transform group-hover:translate-y-0.5" />
          </Button>
          <Button
            size="lg"
            variant="outline"
            className="rounded-full px-7"
            onClick={() => {
              setWorkspaceMode("search");
              document
                .getElementById("workspace")
                ?.scrollIntoView({ behavior: "smooth" });
            }}
          >
            <BookSearch className="mr-2 h-4 w-4" />
            Search Textbooks
          </Button>
        </div>
      </section>

      <div id="workspace" className="scroll-mt-24 space-y-12">
        {/* Workspace Mode Switcher */}
        <div className="flex justify-center">
          <div className="inline-flex rounded-full border border-border bg-muted/40 p-1">
            <button
              type="button"
              onClick={() => setWorkspaceMode("pyq")}
              className={`flex items-center gap-2 rounded-full px-5 py-2 text-sm font-medium transition-all cursor-pointer ${
                workspaceMode === "pyq"
                  ? "bg-background text-foreground shadow-sm"
                  : "text-muted-foreground hover:text-foreground"
              }`}
            >
              <Target className="h-4 w-4" />
              PYQ &amp; Syllabus Analyzer
            </button>
            <button
              type="button"
              onClick={() => setWorkspaceMode("search")}
              className={`flex items-center gap-2 rounded-full px-5 py-2 text-sm font-medium transition-all cursor-pointer ${
                workspaceMode === "search"
                  ? "bg-background text-foreground shadow-sm"
                  : "text-muted-foreground hover:text-foreground"
              }`}
            >
              <BookSearch className="h-4 w-4" />
              Textbook Search &amp; Library
            </button>
          </div>
        </div>

        {workspaceMode === "pyq" ? (
          <PyqAnalyzer />
        ) : (
          <div className="space-y-16">
            <SearchEngine />
            <UploadZone />
          </div>
        )}
      </div>

      <div className="space-y-24 pt-6">
        <Features />
        <Architecture />
      </div>
    </div>
  );
}
