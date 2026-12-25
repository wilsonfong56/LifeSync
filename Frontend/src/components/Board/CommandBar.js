import React, { useState } from "react";
import { ArrowUp, Loader2 } from "lucide-react";

export const SUGGESTIONS = [
  "Move my gym session to Saturday morning",
  "Add a team meeting tomorrow at 2pm for an hour",
  "What's on my schedule this week?",
  "Delete lunch with Sam",
];

/** The dark bar under the week: type a change, see the proposal on the board, then apply it. */
function CommandBar({ cal }) {
  const [input, setInput] = useState("");
  const { answer, proposal, undo, busy } = cal;

  const submit = async (text) => {
    if (await cal.send(text)) setInput("");
  };

  return (
    <form
      className="w-full max-w-3xl self-center rounded-2xl bg-ink text-white p-3 flex flex-col gap-3"
      onSubmit={(e) => {
        e.preventDefault();
        submit(input);
      }}
    >
      <div aria-live="polite" className="flex flex-col gap-3 empty:hidden">
        {busy === "thinking" && (
          <p className="px-1 flex items-center gap-2 text-[15px] text-[#E4ECE1]">
            <Loader2 className="h-4 w-4 animate-spin" /> Working out the change...
          </p>
        )}
        {answer && (
          <div className="px-1 flex flex-wrap items-center justify-between gap-3">
            <p className={`text-[15px] leading-relaxed whitespace-pre-wrap ${answer.error ? "text-[#FFB4A8]" : "text-[#E4ECE1]"}`}>
              {answer.text}
            </p>
            {proposal && (
              <div className="flex gap-2 shrink-0">
                <button
                  type="button"
                  onClick={cal.dismiss}
                  disabled={!!busy}
                  className="text-sm font-semibold px-3.5 py-2.5 rounded-xl border border-muted hover:bg-field disabled:opacity-60"
                >
                  Not now
                </button>
                <button
                  type="button"
                  onClick={cal.apply}
                  disabled={!!busy}
                  className="text-sm font-bold px-5 py-2.5 rounded-xl bg-apply text-ink hover:brightness-95 disabled:opacity-60 inline-flex items-center gap-2"
                >
                  {busy === "applying" && <Loader2 className="h-4 w-4 animate-spin" />}
                  Apply
                </button>
              </div>
            )}
          </div>
        )}
        {undo && !proposal && !answer && busy !== "thinking" && (
          <div className="px-1 flex flex-wrap items-center justify-between gap-3">
            <p className="text-[15px] text-[#E4ECE1]">{undo.text}</p>
            <button
              type="button"
              onClick={cal.undoLast}
              disabled={!!busy}
              className="text-sm font-semibold px-3.5 py-2 rounded-xl border border-muted hover:bg-field disabled:opacity-60"
            >
              Undo
            </button>
          </div>
        )}
      </div>

      {!answer && !undo && !busy && (
        <div className="flex flex-wrap gap-2 px-1">
          {SUGGESTIONS.map((s) => (
            <button
              key={s}
              type="button"
              onClick={() => submit(s)}
              className="text-[13px] px-3 py-1.5 rounded-full border border-[#4A5A50] text-[#E4ECE1] hover:bg-field"
            >
              {s}
            </button>
          ))}
        </div>
      )}

      <div className="flex gap-2">
        <label htmlFor="command" className="sr-only">
          Tell LifeSync what to change
        </label>
        <input
          id="command"
          value={input}
          onChange={(e) => setInput(e.target.value)}
          maxLength={500}
          autoComplete="off"
          placeholder="Add, move or delete an event, or ask about your week"
          className="flex-1 min-w-0 rounded-xl bg-field px-4 py-3 text-base text-white placeholder:text-[#A9B7AE] outline-none focus:ring-2 focus:ring-apply"
        />
        <button
          type="submit"
          aria-label="Send"
          disabled={!!busy || !input.trim()}
          className="shrink-0 h-12 w-12 grid place-items-center rounded-xl bg-apply text-ink disabled:opacity-50"
        >
          <ArrowUp className="h-5 w-5" />
        </button>
      </div>
    </form>
  );
}

export default CommandBar;
