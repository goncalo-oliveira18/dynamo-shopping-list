const BACKEND_URL = process.env.NEXT_PUBLIC_CRDT_SERVER?.trim() || "http://localhost:5001"

async function proxyRequest(method: string, id: string, body?: string) {
  const targetUrl = `${BACKEND_URL}/${method === "GET" ? "get" : "put"}?key=${encodeURIComponent(id)}`
  console.log(`Proxying ${method} request for id=${id} to ${targetUrl}`)
  console.log("The id is:", id)
  const backendResponse = await fetch(targetUrl, {
    method,
    headers: { "Content-Type": "application/json" },
    body: body ?? undefined,
    cache: "no-store",
  })

  const responseBody = await backendResponse.text()
  return new Response(responseBody, {
    status: backendResponse.status,
    headers: { "Content-Type": "application/json" },
  })
}

export async function GET(_: Request, { params }: { params: { id: string } }) {
  return proxyRequest("GET", params.id)
}

export async function PUT(request: Request, { params }: { params: { id: string } }) {
  const payload = await request.text()
  return proxyRequest("PUT", params.id, payload)
}
