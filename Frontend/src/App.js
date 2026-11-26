import React, { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import { Bot, Calendar, Loader2, MessageSquare, Route as RouteIcon, ShieldCheck } from "lucide-react";
import Header from "./components/Header/Header";
import GoogleSignInButton from "./components/GoogleSignInButton";
import { api, GITHUB_URL, GOOGLE_CLIENT_ID, saveSession, waitForServer } from "./lib/api";

const FEATURES = [
  {
    icon: MessageSquare,
    title: "Plain-English scheduling",
    text: "\"Gym tomorrow at 6 for an hour\" or \"move my study session to Friday\" becomes a real calendar change.",
  },
  {
    icon: Bot,
    title: "Knows what can move",
    text: "Each event is labelled fixed (meetings, appointments) or flexible (gym, study) and given a priority.",
  },
  {
    icon: Calendar,
    title: "Google Calendar sync",
    text: "Sign in with Google to work on your real calendar, or try the demo with a sample week.",
  },
];

const STEPS = [
  ["Intent", "A routing assistant reads your message and decides: create, delete, reschedule, a question about your schedule, or chat."],
  ["Specialist", "A specialist assistant for that intent extracts the events as structured JSON (title, start, end, flexible or fixed)."],
  ["Checks", "The server validates every time and every event id against your own calendar before it writes anything."],
  ["Calendar", "The change lands in your demo calendar or your Google Calendar, and the view refreshes."],
];

function App() {
  const navigate = useNavigate();
  const [server, setServer] = useState({ state: "waking", seconds: 0, googleSignIn: false });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;
    waitForServer((seconds) => !cancelled && setServer((s) => ({ ...s, seconds })))
      .then((health) => !cancelled && setServer({ state: "ready", seconds: 0, googleSignIn: !!health.googleSignIn }))
      .catch((e) => !cancelled && setServer({ state: "down", seconds: 0, googleSignIn: false, message: e.message }));
    return () => {
      cancelled = true;
    };
  }, []);

  const startDemo = async () => {
    setBusy(true);
    setError("");
    try {
      const { token } = await api("/api/v1/session/demo", { method: "POST" });
      saveSession({ mode: "demo", token });
      navigate("/calendar");
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };

  const onGoogleToken = (token, expiresIn) => {
    saveSession({ mode: "google", token, expiresAt: Date.now() + (expiresIn - 60) * 1000 });
    navigate("/calendar");
  };

  const ready = server.state === "ready";
  const showGoogle = GOOGLE_CLIENT_ID && server.googleSignIn;

  return (
    <div className="min-h-screen bg-gradient-to-b from-indigo-50/60 to-white">
      <Header />
      <main className="max-w-6xl mx-auto px-4 sm:px-6">
        <section className="pt-16 pb-12 md:pt-24 text-center">
          <h1 className="text-4xl md:text-6xl font-bold mb-5 tracking-tight">
            <span className="bg-gradient-to-r from-indigo-600 to-purple-600 bg-clip-text text-transparent">
              Your calendar, by conversation
            </span>
          </h1>
          <p className="text-lg md:text-xl text-gray-600 mb-10 max-w-2xl mx-auto">
            LifeSync is an AI scheduling assistant. Tell it what you need in plain English and it adds,
            moves and deletes events, and answers questions about your week.
          </p>

          <div className="flex flex-col sm:flex-row gap-3 justify-center items-center max-w-md sm:max-w-none mx-auto">
            <button
              onClick={startDemo}
              disabled={!ready || busy}
              className="w-full sm:w-auto inline-flex items-center justify-center gap-2 bg-indigo-600 text-white px-7 py-3 rounded-full hover:bg-indigo-700 transition-colors disabled:opacity-60 font-medium"
            >
              {busy && <Loader2 className="h-4 w-4 animate-spin" />}
              Try the demo
            </button>
            {showGoogle && (
              <GoogleSignInButton onToken={onGoogleToken} onError={setError} disabled={!ready || busy} />
            )}
          </div>

          <div className="mt-5 min-h-[3rem] text-sm text-gray-500 max-w-xl mx-auto">
            {server.state === "waking" && (
              <p className="inline-flex items-center gap-2">
                <Loader2 className="h-4 w-4 animate-spin" />
                Waking up the server{server.seconds > 0 ? ` (${server.seconds}s)` : ""}. It runs on free
                hosting that sleeps when idle, so the first visit can take up to a minute.
              </p>
            )}
            {server.state === "down" && <p className="text-red-600">{server.message}</p>}
            {ready && (
              <p>
                The demo needs no sign-in: you get a private sample calendar, kept for 7 days.
                {showGoogle && " Google sign-in is open to approved testers while the app is in Google's review."}
              </p>
            )}
            {error && <p className="text-red-600 mt-2">{error}</p>}
          </div>
        </section>

        <section className="grid md:grid-cols-3 gap-6 pb-16">
          {FEATURES.map(({ icon: Icon, title, text }) => (
            <div key={title} className="bg-white p-6 rounded-2xl shadow-sm border border-gray-100">
              <Icon className="h-10 w-10 text-indigo-600 mb-4" />
              <h3 className="text-lg font-semibold mb-2">{title}</h3>
              <p className="text-gray-600 text-sm leading-relaxed">{text}</p>
            </div>
          ))}
        </section>

        <section className="pb-20">
          <div className="flex items-center gap-2 mb-6">
            <RouteIcon className="h-5 w-5 text-indigo-600" />
            <h2 className="text-2xl font-bold">How it works</h2>
          </div>
          <ol className="grid md:grid-cols-4 gap-4">
            {STEPS.map(([title, text], i) => (
              <li key={title} className="bg-white rounded-2xl border border-gray-100 p-5">
                <div className="text-xs font-semibold text-indigo-600 mb-1">Step {i + 1}</div>
                <div className="font-semibold mb-1">{title}</div>
                <p className="text-sm text-gray-600 leading-relaxed">{text}</p>
              </li>
            ))}
          </ol>
          <p className="mt-6 text-sm text-gray-500 flex items-start gap-2">
            <ShieldCheck className="h-4 w-4 mt-0.5 shrink-0 text-indigo-600" />
            Built with Spring Boot, LangChain4j, React and PostgreSQL. Every visitor's calendar and chat history are
            kept separate on the server.{" "}
            <a href={GITHUB_URL} className="underline hover:text-indigo-600" target="_blank" rel="noreferrer">
              Read the source
            </a>
          </p>
        </section>
      </main>
    </div>
  );
}

export default App;
