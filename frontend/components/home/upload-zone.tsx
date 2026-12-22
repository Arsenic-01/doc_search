"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import {
  UploadCloud,
  FileText,
  Trash2,
  Loader2,
  Database,
  RefreshCw,
} from "lucide-react";
import { toast } from "sonner";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { uploadDocument } from "@/app/actions";
import type { IndexTelemetry } from "@/lib/types";

const formatSize = (bytes: number) =>
  bytes < 1024 * 1024
    ? `${(bytes / 1024).toFixed(1)} KB`
    : `${(bytes / 1024 / 1024).toFixed(1)} MB`;

export function UploadZone() {
  const [files, setFiles] = useState<File[]>([]);
  const [dragging, setDragging] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [forceOcr, setForceOcr] = useState(false);
  const [indexedDocs, setIndexedDocs] = useState<Record<string, number>>({});
  const [telemetry, setTelemetry] = useState<IndexTelemetry | null>(null);
  const [loadingLib, setLoadingLib] = useState(false);
  const inputRef = useRef<HTMLInputElement>(null);

  const refreshLibrary = useCallback(async () => {
    setLoadingLib(true);
    try {
      const [docsRes, telRes] = await Promise.all([
        fetch("/api/documents", { cache: "no-store" }),
        fetch("/api/telemetry", { cache: "no-store" }),
      ]);
      if (docsRes.ok) {
        const docsData = (await docsRes.json()) as Record<string, number>;
        if (docsData && typeof docsData === "object" && !("error" in docsData)) {
          setIndexedDocs(docsData);
        }
      }
      if (telRes.ok) {
        const telData = (await telRes.json()) as IndexTelemetry | null;
        setTelemetry(telData);
      }
    } catch {
      // Backend might not be started yet
    } finally {
      setLoadingLib(false);
    }
  }, []);

  useEffect(() => {
    let active = true;
    const loadInitial = async () => {
      try {
        const [docsRes, telRes] = await Promise.all([
          fetch("/api/documents", { cache: "no-store" }),
          fetch("/api/telemetry", { cache: "no-store" }),
        ]);
        if (!active) return;
        if (docsRes.ok) {
          const docsData = (await docsRes.json()) as Record<string, number>;
          if (docsData && typeof docsData === "object" && !("error" in docsData)) {
            setIndexedDocs(docsData);
          }
        }
        if (telRes.ok) {
          const telData = (await telRes.json()) as IndexTelemetry | null;
          setTelemetry(telData);
        }
      } catch {
        // Backend might not be started yet
      }
    };
    void loadInitial();
    return () => {
      active = false;
    };
  }, []);

  const addFiles = (list: FileList | null) => {
    if (!list) return;
    const pdfs = Array.from(list).filter(
      (f) =>
        f.type === "application/pdf" || f.name.toLowerCase().endsWith(".pdf"),
    );
    if (pdfs.length < list.length) toast.error("Only PDF files are supported");
    setFiles((prev) => [
      ...prev,
      ...pdfs.filter((p) => !prev.some((f) => f.name === p.name)),
    ]);
  };

  const indexDocuments = async () => {
    setUploading(true);
    const currentFiles = [...files];
    for (const file of currentFiles) {
      const formData = new FormData();
      formData.append("file", file);
      formData.append("forceOcr", forceOcr ? "true" : "false");
      const res = await uploadDocument(formData);
      if (res.success) {
        toast.success(`Indexed ${file.name}`, {
          description: res.message,
        });
        setFiles((prev) => prev.filter((f) => f !== file));
      } else {
        toast.error(`Failed to index ${file.name}`, {
          description: res.message,
        });
      }
    }
    setUploading(false);
    await refreshLibrary();
  };

  const deleteIndexedDoc = async (title: string) => {
    try {
      const res = await fetch(
        `/api/documents?title=${encodeURIComponent(title)}`,
        { method: "DELETE" },
      );
      if (!res.ok) throw new Error("Delete failed");
      toast.success(`Removed ${title} from RAM & Database`);
      await refreshLibrary();
    } catch {
      toast.error(`Failed to remove ${title}`);
    }
  };

  const docEntries = Object.entries(indexedDocs);

  return (
    <section className="space-y-6 max-w-3xl mx-auto">
      <div className="space-y-4">
        <div>
          <h2 className="text-xl font-semibold tracking-tight">
            Upload Reference Textbooks &amp; Notes
          </h2>
          <p className="text-sm text-muted-foreground">
            PDFs indexed here power full-text search and automatically link PYQ
            recommendations to exact textbook page numbers.
          </p>
        </div>

        <div
          role="button"
          tabIndex={0}
          onClick={() => inputRef.current?.click()}
          onDragOver={(e) => {
            e.preventDefault();
            setDragging(true);
          }}
          onDragLeave={() => setDragging(false)}
          onDrop={(e) => {
            e.preventDefault();
            setDragging(false);
            addFiles(e.dataTransfer.files);
          }}
          className={`flex cursor-pointer flex-col items-center justify-center rounded-xl border-2 border-dashed px-6 py-10 text-center transition-all ${
            dragging
              ? "scale-[1.01] border-foreground bg-muted"
              : "border-border hover:bg-muted/40"
          }`}
        >
          <UploadCloud
            className={`mb-3 h-8 w-8 text-muted-foreground transition-transform ${
              dragging ? "scale-125" : ""
            }`}
          />
          <p className="font-medium">Drag &amp; drop textbook / notes PDFs here</p>
          <p className="text-xs text-muted-foreground mt-1">Up to 50 MB per PDF</p>
          <input
            ref={inputRef}
            type="file"
            accept=".pdf"
            multiple
            className="hidden"
            onChange={(e) => {
              addFiles(e.target.files);
              e.target.value = "";
            }}
          />
        </div>

        {files.length > 0 && (
          <ul className="divide-y divide-border rounded-xl border border-border">
            {files.map((f) => (
              <li
                key={f.name}
                className="flex animate-fade-in items-center gap-3 px-4 py-3"
              >
                <FileText className="h-4 w-4 shrink-0 text-muted-foreground" />
                <span className="flex-1 truncate text-sm">{f.name}</span>
                <span className="font-mono text-xs text-muted-foreground">
                  {formatSize(f.size)}
                </span>
                <Button
                  variant="ghost"
                  size="icon"
                  className="h-8 w-8 text-destructive"
                  disabled={uploading}
                  onClick={(e) => {
                    e.stopPropagation();
                    setFiles((p) => p.filter((x) => x !== f));
                  }}
                >
                  <Trash2 className="h-4 w-4" />
                </Button>
              </li>
            ))}
          </ul>
        )}

        <div className="flex flex-wrap items-center gap-3">
          <Button
            onClick={indexDocuments}
            disabled={files.length === 0 || uploading}
            className="w-full sm:w-auto"
          >
            {uploading ? (
              <>
                <Loader2 className="mr-2 h-4 w-4 animate-spin" /> Indexing…
              </>
            ) : (
              "Index Documents"
            )}
          </Button>
          <label className="flex items-center gap-2 text-xs text-muted-foreground cursor-pointer select-none">
            <input
              type="checkbox"
              checked={forceOcr}
              onChange={(e) => setForceOcr(e.target.checked)}
              className="accent-primary"
            />
            <span>Force OCR on all pages (auto-enabled on scanned pages)</span>
          </label>
        </div>
      </div>

      {/* Live Indexed Library + RAM DSA Telemetry */}
      <Card>
        <CardHeader className="pb-3">
          <div className="flex items-center justify-between gap-2">
            <CardTitle className="text-base flex items-center gap-2">
              <Database className="h-4 w-4 text-primary" />
              Indexed Library ({docEntries.length})
            </CardTitle>
            <Button
              type="button"
              size="xs"
              variant="ghost"
              disabled={loadingLib}
              onClick={() => void refreshLibrary()}
            >
              <RefreshCw className={`mr-1 h-3 w-3 ${loadingLib ? "animate-spin" : ""}`} />
              Refresh
            </Button>
          </div>
        </CardHeader>
        <CardContent className="space-y-4">
          {telemetry && (
            <div className="grid grid-cols-2 gap-2 sm:grid-cols-4 rounded-lg bg-muted/40 p-3 text-xs font-mono">
              <div>
                <div className="text-[10px] text-muted-foreground">Pages in RAM</div>
                <div className="font-bold">{telemetry.totalPagesIndexed}</div>
              </div>
              <div>
                <div className="text-[10px] text-muted-foreground">HashTable Keys</div>
                <div className="font-bold">{telemetry.vocabularySize}</div>
              </div>
              <div>
                <div className="text-[10px] text-muted-foreground">Load Factor</div>
                <div className="font-bold">
                  {telemetry.hashLoadFactor.toFixed(2)} (max chain{" "}
                  {telemetry.hashMaxChainLength})
                </div>
              </div>
              <div>
                <div className="text-[10px] text-muted-foreground">Trie / Bloom</div>
                <div className="font-bold">
                  {telemetry.trieNodeCount} nodes ·{" "}
                  {(telemetry.bloomFillRatio * 100).toFixed(1)}%
                </div>
              </div>
            </div>
          )}

          {docEntries.length === 0 ? (
            <p className="text-xs text-muted-foreground">
              No reference textbooks indexed yet. Upload a textbook PDF above to enable
              instant page-level answer linking.
            </p>
          ) : (
            <ul className="divide-y divide-border rounded-lg border border-border">
              {docEntries.map(([title, pages]) => (
                <li
                  key={title}
                  className="flex items-center justify-between gap-3 px-3 py-2.5 text-sm"
                >
                  <div className="flex min-w-0 items-center gap-2">
                    <FileText className="h-4 w-4 shrink-0 text-primary" />
                    <span className="truncate font-medium">{title}</span>
                  </div>
                  <div className="flex items-center gap-2 shrink-0">
                    <Badge variant="outline" className="font-mono text-[11px]">
                      {pages} {pages === 1 ? "page" : "pages"}
                    </Badge>
                    <Button
                      type="button"
                      size="icon-xs"
                      variant="ghost"
                      className="text-destructive"
                      onClick={() => void deleteIndexedDoc(title)}
                      title="Delete document"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </Button>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </CardContent>
      </Card>
    </section>
  );
}
