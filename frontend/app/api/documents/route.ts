const BACKEND_URL = process.env.BACKEND_URL || "http://localhost:8080/api";

export async function GET(request: Request) {
  void request.url;
  try {
    const response = await fetch(`${BACKEND_URL}/documents`, {
      cache: "no-store",
    });
    if (!response.ok) return Response.json({}, { status: response.status });
    const data = await response.json();
    return Response.json(data);
  } catch {
    return Response.json(
      { error: "Backend unreachable" },
      { status: 502 },
    );
  }
}

export async function DELETE(request: Request) {
  const { searchParams } = new URL(request.url);
  const title = searchParams.get("title") || "";
  if (!title) {
    return Response.json({ error: "Missing title" }, { status: 400 });
  }

  try {
    const response = await fetch(
      `${BACKEND_URL}/documents?title=${encodeURIComponent(title)}`,
      { method: "DELETE", cache: "no-store" },
    );
    const data = await response.json();
    return Response.json(data, { status: response.status });
  } catch {
    return Response.json({ error: "Backend unreachable" }, { status: 502 });
  }
}
