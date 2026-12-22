import type { Metadata } from "next";
import "./globals.css";
import { ThemeProvider } from "@/components/theme-provider";
import { ThemeToggle } from "@/components/theme-toggle";
import { Toaster } from "@/components/ui/sonner";
import { Layers } from "lucide-react";

export const metadata: Metadata = {
  title: "Indexly — PYQ Analyzer & Textbook Search Engine",
  description:
    "DSA-powered PYQ analyzer, syllabus gap detector, and instant textbook search engine",
};

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html lang="en" className="h-full antialiased" suppressHydrationWarning>
      <body className="min-h-full flex flex-col bg-background text-foreground">
        <ThemeProvider
          attribute="class"
          defaultTheme="system"
          enableSystem
          disableTransitionOnChange
        >
          {/* Navbar */}
          <header className="sticky top-0 z-50 border-b border-border/60 bg-background/70 backdrop-blur-xl">
            <div className="container mx-auto flex h-14 max-w-4xl items-center justify-between px-4">
              <div className="flex items-center gap-2 font-semibold tracking-tight">
                <span className="flex h-7 w-7 items-center justify-center rounded-md bg-foreground text-background transition-transform duration-300 hover:rotate-12">
                  <Layers className="h-4 w-4" />
                </span>
                Indexly
              </div>
              <ThemeToggle />
            </div>
          </header>

          <main className="container mx-auto max-w-4xl px-4 py-12 flex-1">
            {children}
          </main>

          {/* Footer */}
          <footer className="border-t border-border/60 py-8 text-center text-sm text-muted-foreground">
            <p>Indexly — a data structures project, built from scratch.</p>
          </footer>

          <Toaster position="bottom-right" />
        </ThemeProvider>
      </body>
    </html>
  );
}
