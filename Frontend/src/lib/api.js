// Talks to the LifeSync API. The session (demo token or Google access token) lives in
// sessionStorage, so it survives a page refresh but not closing the tab.
export const API_URL = (process.env.REACT_APP_API_URL || "http://localhost:8080").replace(/\/$/, "");
export const GOOGLE_CLIENT_ID = process.env.REACT_APP_GOOGLE_CLIENT_ID || "";
export const GITHUB_URL = "https://github.com/wilsonfong56/LifeSync";

const SESSION_KEY = "lifesync.session";

export function getSession() {
  try {
    const session = JSON.parse(sessionStorage.getItem(SESSION_KEY));
    if (!session) return null;
    if (session.expiresAt && Date.now() > session.expiresAt) {
      clearSession();
      return null;
    }
    return session;
  } catch {
    return null;
  }
}

export function saveSession(session) {
  try {
    sessionStorage.setItem(SESSION_KEY, JSON.stringify(session));
  } catch {
    // Private mode or storage blocked: the session then lasts only while this page is open.
  }
  memorySession = session;
}

export function clearSession() {
  try {
    sessionStorage.removeItem(SESSION_KEY);
  } catch {}
  memorySession = null;
}

let memorySession = null;

function currentToken() {
  return (getSession() || memorySession)?.token;
}

export class ApiError extends Error {
  constructor(message, status) {
    super(message);
    this.status = status;
  }
}

export async function api(path, { method = "GET", body } = {}) {
  const headers = { "X-Timezone": Intl.DateTimeFormat().resolvedOptions().timeZone };
  const token = currentToken();
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers["Content-Type"] = "application/json";

  let response;
  try {
    response = await fetch(`${API_URL}${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new ApiError("Can't reach the LifeSync server. It may still be waking up; try again in a moment.", 0);
  }
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    throw new ApiError(data.error || `Request failed (${response.status})`, response.status);
  }
  return data;
}

/** Free hosting sleeps when idle; poll /health until the server answers (up to ~2 minutes). */
export async function waitForServer(onTick) {
  const started = Date.now();
  while (Date.now() - started < 120000) {
    try {
      const response = await fetch(`${API_URL}/api/health`);
      if (response.ok) return await response.json();
    } catch {}
    onTick?.(Math.round((Date.now() - started) / 1000));
    await new Promise((resolve) => setTimeout(resolve, 3000));
  }
  throw new ApiError("The server didn't wake up. Please refresh to try again.", 0);
}
