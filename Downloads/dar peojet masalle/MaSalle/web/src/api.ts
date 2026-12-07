const TOKEN_KEY = 'masalle.web.token';

export function getApiBase(): string {
  const configured = import.meta.env.VITE_MASALLE_API_URL?.trim();
  return (configured || '/api').replace(/\/$/, '');
}

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

export function setToken(token: string | null): void {
  if (token) localStorage.setItem(TOKEN_KEY, token);
  else localStorage.removeItem(TOKEN_KEY);
}

export class ApiError extends Error {
  status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

async function readError(response: Response): Promise<string> {
  try {
    const body = await response.json();
    const message = body?.message || body?.error || body?.detail || body?.exception;
    if (message) return String(message);
    return JSON.stringify(body);
  } catch {
    try { return await response.text(); } catch { return response.statusText; }
  }
}

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  headers.set('Accept', 'application/json');
  if (init.body && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json');
  const token = getToken();
  if (token && !headers.has('Authorization')) headers.set('Authorization', `Bearer ${token}`);

  const response = await fetch(`${getApiBase()}${path.startsWith('/') ? path : `/${path}`}`, { ...init, headers });
  if (!response.ok) {
    throw new ApiError(response.status, await readError(response));
  }
  if (response.status === 204) return undefined as T;
  const text = await response.text();
  if (!text) return undefined as T;
  return JSON.parse(text) as T;
}

export const json = (value: unknown): string => JSON.stringify(value);
