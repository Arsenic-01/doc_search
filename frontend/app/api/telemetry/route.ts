const BACKEND_URL = process.env.BACKEND_URL || "http://localhost:8080/api";

export async function GET(request: Request) {
  void request.url;
  try {
    const response = await fetch(`${BACKEND_URL}/telemetry`, {
      cache: "no-store",
    });
    if (!response.ok) return Response.json(null, { status: response.status });
    const data = await response.json();
    return Response.json(data);
  } catch {
    return Response.json(null, { status: 502 });
  }
}
