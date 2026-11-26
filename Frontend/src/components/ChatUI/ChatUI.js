import React, { useEffect, useRef, useState } from "react";
import { Loader2, Send } from "lucide-react";
import { api } from "../../lib/api";

const SUGGESTIONS = [
  "What's on my schedule this week?",
  "Add a team meeting tomorrow at 2pm for an hour",
  "Move my gym session to Saturday morning",
  "Delete lunch with Sam",
];

const URL_PATTERN = /(https?:\/\/[^\s)]+)/g;

/** Shows a message with any URLs turned into links (and nothing else rendered as HTML). */
function MessageText({ text }) {
  return text.split(URL_PATTERN).map((part, i) =>
    i % 2 === 1 ? (
      <a key={i} href={part} target="_blank" rel="noreferrer" className="underline break-all">
        {part}
      </a>
    ) : (
      <React.Fragment key={i}>{part}</React.Fragment>
    )
  );
}

function ChatUI({ demo, onCalendarChanged, onSignedOut }) {
  const [input, setInput] = useState("");
  const [sending, setSending] = useState(false);
  const [messages, setMessages] = useState([
    {
      from: "bot",
      text: demo
        ? "Hi! I'm your calendar assistant. This demo week already has a few events. Ask me to add, move or delete one, or ask what's coming up."
        : "Hi! I'm your calendar assistant. Ask me to add, move or delete events, or ask what's coming up.",
    },
  ]);
  const bottomRef = useRef(null);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: "smooth", block: "end" });
  }, [messages, sending]);

  const send = async (text) => {
    const message = text.trim();
    if (!message || sending) return;
    setMessages((m) => [...m, { from: "user", text: message }]);
    setInput("");
    setSending(true);
    try {
      const { reply } = await api("/api/v1/event/chat", { method: "POST", body: { message } });
      setMessages((m) => [...m, { from: "bot", text: reply }]);
      onCalendarChanged();
    } catch (e) {
      if (e.status === 401) {
        onSignedOut(e.message);
        return;
      }
      setMessages((m) => [...m, { from: "bot", text: e.message, error: true }]);
    } finally {
      setSending(false);
    }
  };

  return (
    <>
      <div className="px-4 py-3 border-b border-gray-100">
        <h2 className="font-semibold">Assistant</h2>
        <p className="text-xs text-gray-500">Each message can take a few seconds.</p>
      </div>

      <div className="flex-1 overflow-y-auto px-4 py-4 space-y-3" aria-live="polite">
        {messages.map((m, i) => (
          <div key={i} className={`flex ${m.from === "user" ? "justify-end" : "justify-start"}`}>
            <div
              className={`max-w-[85%] whitespace-pre-wrap rounded-2xl px-3.5 py-2 text-sm leading-relaxed ${
                m.from === "user"
                  ? "bg-indigo-600 text-white rounded-br-md"
                  : m.error
                  ? "bg-red-50 text-red-800 border border-red-100 rounded-bl-md"
                  : "bg-gray-100 text-gray-900 rounded-bl-md"
              }`}
            >
              <MessageText text={m.text} />
            </div>
          </div>
        ))}
        {sending && (
          <div className="flex items-center gap-2 text-sm text-gray-500">
            <Loader2 className="h-4 w-4 animate-spin" /> Thinking...
          </div>
        )}
        <div ref={bottomRef} />
      </div>

      {messages.length <= 2 && (
        <div className="px-4 pb-2 flex flex-wrap gap-2">
          {SUGGESTIONS.map((s) => (
            <button
              key={s}
              onClick={() => send(s)}
              disabled={sending}
              className="text-xs border border-indigo-200 text-indigo-700 bg-indigo-50 hover:bg-indigo-100 rounded-full px-3 py-1.5 disabled:opacity-60"
            >
              {s}
            </button>
          ))}
        </div>
      )}

      <form
        className="border-t border-gray-100 p-3 flex gap-2"
        onSubmit={(e) => {
          e.preventDefault();
          send(input);
        }}
      >
        <input
          value={input}
          onChange={(e) => setInput(e.target.value)}
          maxLength={500}
          placeholder="e.g. Study session Thursday 7-9pm"
          aria-label="Message"
          className="flex-1 min-w-0 rounded-full border border-gray-300 px-4 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
        />
        <button
          type="submit"
          disabled={sending || !input.trim()}
          className="shrink-0 inline-flex items-center justify-center h-10 w-10 rounded-full bg-indigo-600 text-white hover:bg-indigo-700 disabled:opacity-50"
          aria-label="Send"
        >
          <Send className="h-4 w-4" />
        </button>
      </form>
    </>
  );
}

export default ChatUI;
