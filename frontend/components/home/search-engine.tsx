"use client";

import { searchIndex, type SearchResultItem } from "@/app/actions";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import type { WordSuggestion } from "@/lib/types";
import { FileText, Search, Sparkles, Timer } from "lucide-react";
import { useEffect, useRef, useState, type FormEvent } from "react";
import { toast } from "sonner";

export function SearchEngine() {
  const [query, setQuery] = useState("");
  const [loading, setLoading] = useState(false);
  const [results, setResults] = useState<SearchResultItem[] | null>(null);
  const [suggestion, setSuggestion] = useState<string | null>(null);
  const [tookMs, setTookMs] = useState<number | null>(null);

  // Live Trie autocomplete state
  const [trieSuggestions, setTrieSuggestions] = useState<WordSuggestion[]>([]);
  const [showDropdown, setShowDropdown] = useState(false);
  const [activeIndex, setActiveIndex] = useState(-1);
  const abortRef = useRef<AbortController | null>(null);

  useEffect(() => {
    const trimmed = query.trim();
    // Autocomplete the last word currently being typed
    const lastWord = trimmed.replace(/^"|"$/g, "").split(/\s+/).pop() || "";
    if (lastWord.length < 2) {
      return;
    }

    const timer = setTimeout(async () => {
      abortRef.current?.abort();
      const controller = new AbortController();
      abortRef.current = controller;
      try {
        const res = await fetch(
          `/api/suggest?prefix=${encodeURIComponent(lastWord)}&limit=6`,
          { signal: controller.signal },
        );
        if (!res.ok) return;
        const data = (await res.json()) as WordSuggestion[];
        setTrieSuggestions(Array.isArray(data) ? data : []);
        setActiveIndex(-1);
        setShowDropdown(Array.isArray(data) && data.length > 0);
      } catch {
        // Ignore aborted requests
      }
    }, 110);

    return () => clearTimeout(timer);
  }, [query]);

  const executeSearch = async (term: string) => {
    const cleaned = term.trim();
    if (!cleaned) return;

    setShowDropdown(false);
    setLoading(true);
    setResults(null);
    setSuggestion(null);
    setTookMs(null);

    const res = await searchIndex(cleaned);

    if (res.success && res.data) {
      setTookMs(res.tookMs ?? null);
      if (res.data.length === 1 && res.data[0].suggestion) {
        setSuggestion(res.data[0].suggestion);
        setResults([]);
      } else if (res.data.length === 0) {
        toast.info(`No matches found for "${cleaned}"`);
        setResults([]);
      } else {
        setResults(res.data);
      }
    } else {
      toast.error(res.message || "Search failed");
    }
    setLoading(false);
  };

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    await executeSearch(query);
  };

  const pickTrieSuggestion = (word: string) => {
    const parts = query.trim().split(/\s+/);
    parts[parts.length - 1] = word;
    const nextQuery = parts.join(" ");
    setQuery(nextQuery);
    setShowDropdown(false);
    void executeSearch(nextQuery);
  };

  const applySuggestion = () => {
    if (suggestion) {
      setQuery(suggestion);
      void executeSearch(suggestion);
    }
  };

  return (
    <section className="space-y-5 max-w-3xl mx-auto">
      <div className="space-y-1">
        <h2 className="text-xl font-semibold tracking-tight">
          Search Indexed Textbooks &amp; Notes
        </h2>
        <p className="text-xs text-muted-foreground">
          Supports live <code>Trie</code> autocomplete, multi-word two-pointer AND queries,
          and <code>&quot;exact phrase&quot;</code> matching.
        </p>
      </div>

      <form onSubmit={onSubmit} className="relative">
        <Search className="pointer-events-none absolute left-5 top-1/2 h-5 w-5 -translate-y-1/2 text-muted-foreground" />
        <Input
          value={query}
          onChange={(e) => {
            const nextVal = e.target.value;
            setQuery(nextVal);
            const lastWord = nextVal.trim().replace(/^"|"$/g, "").split(/\s+/).pop() || "";
            if (lastWord.length < 2) {
              setTrieSuggestions([]);
              setShowDropdown(false);
            }
          }}
          onFocus={() => {
            if (trieSuggestions.length > 0) setShowDropdown(true);
          }}
          onBlur={() => {
            setTimeout(() => setShowDropdown(false), 150);
          }}
          onKeyDown={(e) => {
            if (!showDropdown || trieSuggestions.length === 0) return;
            if (e.key === "ArrowDown") {
              e.preventDefault();
              setActiveIndex((prev) => (prev + 1) % trieSuggestions.length);
            } else if (e.key === "ArrowUp") {
              e.preventDefault();
              setActiveIndex((prev) =>
                prev <= 0 ? trieSuggestions.length - 1 : prev - 1,
              );
            } else if (e.key === "Enter" && activeIndex >= 0) {
              e.preventDefault();
              pickTrieSuggestion(trieSuggestions[activeIndex].word);
            } else if (e.key === "Escape") {
              setShowDropdown(false);
            }
          }}
          placeholder='Search terms or "exact phrase", e.g. banker algorithm'
          className="h-14 rounded-2xl pl-14 pr-28 text-base shadow-sm focus-visible:shadow-md md:text-base"
        />
        <Button
          type="submit"
          className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded-xl"
          disabled={loading}
        >
          Search
        </Button>

        {showDropdown && trieSuggestions.length > 0 && (
          <div className="absolute left-0 right-0 top-full z-30 mt-2 overflow-hidden rounded-xl border border-border bg-popover shadow-lg">
            <div className="border-b border-border/60 px-3 py-1.5 text-[11px] font-mono text-muted-foreground">
              Trie Prefix Suggestions
            </div>
            {trieSuggestions.map((item, idx) => (
              <button
                key={item.word}
                type="button"
                onMouseDown={() => pickTrieSuggestion(item.word)}
                className={`flex w-full items-center justify-between px-4 py-2 text-left text-sm transition-colors cursor-pointer ${
                  idx === activeIndex ? "bg-muted font-medium" : "hover:bg-muted/60"
                }`}
              >
                <span>{item.word}</span>
                <span className="font-mono text-xs text-muted-foreground">
                  {item.frequency} hits
                </span>
              </button>
            ))}
          </div>
        )}
      </form>

      {suggestion && (
        <div className="flex items-center gap-2 p-4 bg-primary/5 border border-primary/20 rounded-xl text-muted-foreground animate-fade-in">
          <Sparkles className="h-5 w-5 text-primary" />
          <span>Did you mean</span>
          <button
            type="button"
            onClick={applySuggestion}
            className="font-bold text-primary hover:underline cursor-pointer"
          >
            &ldquo;{suggestion}&rdquo;
          </button>
          <span>?</span>
        </div>
      )}

      {loading && (
        <div className="space-y-4">
          {[0, 1, 2].map((i) => (
            <Card
              key={i}
              className="animate-fade-in"
              style={{ animationDelay: `${i * 120}ms` }}
            >
              <CardHeader className="flex-row justify-between space-y-0">
                <Skeleton className="h-5 w-56" />
                <Skeleton className="h-5 w-16 rounded-full" />
              </CardHeader>
              <CardContent className="flex gap-2">
                <Skeleton className="h-6 w-16 rounded-full" />
                <Skeleton className="h-6 w-16 rounded-full" />
              </CardContent>
            </Card>
          ))}
        </div>
      )}

      {!loading && results && results.length > 0 && (
        <div className="space-y-4">
          <div className="flex items-center justify-between text-sm text-muted-foreground animate-fade-in">
            <span>
              {results.length} document{results.length === 1 ? "" : "s"} matched · sorted by
              TF-IDF relevance
            </span>
            {tookMs !== null && (
              <span className="inline-flex items-center gap-1 font-mono text-xs">
                <Timer className="h-3.5 w-3.5" /> {tookMs} ms
              </span>
            )}
          </div>
          {results.map((r, i) => (
            <Card
              key={r.documentName + i}
              className="animate-fade-up hover:border-primary/20 transition-all border-border/60 shadow-sm"
              style={{ animationDelay: `${i * 90}ms` }}
            >
              <CardHeader className="flex-row items-center justify-between gap-4 pb-4 border-b bg-muted/10">
                <CardTitle className="flex min-w-0 items-center gap-2 text-base">
                  <FileText className="h-5 w-5 text-primary shrink-0" />
                  <span className="truncate font-semibold tracking-tight">
                    {r.documentName}
                  </span>
                </CardTitle>
                <div className="flex items-center gap-2">
                  <span className="font-mono text-xs text-muted-foreground">
                    {r.score.toFixed(2)}
                  </span>
                  <Badge
                    variant={r.rank === 1 ? "default" : "secondary"}
                    className="shadow-sm"
                  >
                    Rank #{r.rank}
                  </Badge>
                </div>
              </CardHeader>
              <CardContent className="pt-4 space-y-4">
                {r.pageMatches.map((pm, idx) => (
                  <div
                    key={idx}
                    className="flex flex-col gap-3 p-4 rounded-xl border border-border/50 bg-muted/10 hover:bg-muted/30 transition-colors"
                  >
                    <div className="flex items-center gap-2 pb-2 border-b border-border/40">
                      <span className="font-semibold text-sm text-primary">
                        Page {pm.pageNumber}
                      </span>
                      <Badge
                        variant="outline"
                        className="text-[10px] uppercase text-muted-foreground bg-background"
                      >
                        {pm.matchCount} {pm.matchCount === 1 ? "match" : "matches"}
                      </Badge>
                    </div>

                    <div className="space-y-3 pl-2">
                      {pm.snippets.map((snippet, sIdx) => (
                        <div key={sIdx} className="flex gap-4 items-start">
                          <span className="shrink-0 pt-0.5 text-[10px] font-mono text-muted-foreground w-12 text-right">
                            Ln {snippet.lineNumber}
                          </span>
                          <p
                            className="text-sm text-foreground/80 leading-relaxed [&>mark]:bg-primary/20 [&>mark]:text-primary [&>mark]:font-bold [&>mark]:px-1 [&>mark]:rounded-sm"
                            dangerouslySetInnerHTML={{
                              __html: `&ldquo;... ${snippet.text} ...&rdquo;`,
                            }}
                          />
                        </div>
                      ))}
                    </div>
                  </div>
                ))}
              </CardContent>
            </Card>
          ))}
        </div>
      )}
    </section>
  );
}
