import React, { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { ArrowUp, Loader2 } from "lucide-react";
import { withProposal } from "../../hooks/useCalendar";
import { addDays, dayLabel, formatTime, hourOf, sameDay, startOfDay } from "../../lib/time";
import { SUGGESTIONS } from "../Board/CommandBar";

export const AGENDA_DAYS = 14;

function noteOf(item) {
  if (item.state === "proposed") return "Proposed";
  if (item.state === "leaving") return item.leaving === "move" ? "Moving to the new time" : "Will be deleted";
  return item.dynamic ? "Can move" : "Fixed time";
}

/** What's left of a day after its last event, in words. */
function freeTime(dayItems) {
  const kept = dayItems.filter((e) => e.state !== "leaving");
  if (kept.length === 0) return "Nothing planned";
  const lastEnd = kept.reduce((max, e) => (e.end > max ? e.end : max), kept[0].end);
  if (!sameDay(lastEnd, kept[0].start)) return null;
  if (hourOf(lastEnd) < 17) return `Free after ${formatTime(lastEnd)}`;
  if (hourOf(kept[0].start) >= 12) return `Free until ${formatTime(kept[0].start)}`;
  return null;
}

function Agenda({ cal, demo, headerActions }) {
  const [input, setInput] = useState("");
  const highlight = useRef(null);
  const today = startOfDay(new Date());
  const days = Array.from({ length: AGENDA_DAYS }, (_, i) => addDays(today, i));
  const items = withProposal(cal.events, cal.proposal);
  const { answer, proposal, undo, busy } = cal;

  useEffect(() => {
    if (proposal) highlight.current?.scrollIntoView({ behavior: "smooth", block: "center" });
  }, [proposal]);

  const submit = async (text) => {
    if (await cal.send(text)) setInput("");
  };

  let marked = false;
  const markFirst = (item) => {
    if (marked || item.state === "normal") return undefined;
    marked = true;
    return highlight;
  };

  return (
    <div className="h-[100dvh] flex flex-col bg-white text-ink">
      <header className="px-5 pt-4 pb-3 flex flex-col gap-2">
        <div className="flex items-center justify-between gap-3">
          <Link to="/" className="text-[15px] font-extrabold tracking-tight">
            LifeSync
          </Link>
          <div className="flex items-center gap-2">{headerActions}</div>
        </div>
        <h1 className="text-[28px] leading-tight font-bold tracking-tight">
          {today.toLocaleDateString("en-US", { weekday: "long" })},
          <br />
          {today.toLocaleDateString("en-US", { month: "long", day: "numeric" })}
        </h1>
        {demo && <p className="text-sm text-muted">Sample calendar, kept for 7 days.</p>}
      </header>

      {undo && !proposal && !answer && (
        <div role="status" className="mx-4 mb-2 rounded-2xl bg-proposed pl-4 pr-2 py-2 flex items-center justify-between gap-3">
          <span className="text-[15px] leading-snug text-proposed-text">{undo.text}</span>
          <button
            onClick={cal.undoLast}
            disabled={!!busy}
            className="shrink-0 min-h-[44px] px-3 rounded-xl bg-white text-proposed-text font-semibold text-sm disabled:opacity-60"
          >
            Undo
          </button>
        </div>
      )}

      <main className="flex-1 overflow-y-auto px-5 pb-4 flex flex-col gap-4">
        {cal.loading && <p className="text-sm text-muted">Loading your calendar...</p>}
        {days.map((d) => {
          const dayItems = items.filter((e) => sameDay(e.start, d));
          const free = freeTime(dayItems);
          if (dayItems.length === 0 && !sameDay(d, today)) return null;
          return (
            <section key={d.toISOString()} className="flex flex-col gap-1.5">
              <h2 className="text-sm font-semibold text-muted">{dayLabel(d, today)}</h2>
              {dayItems.map((item) => (
                <div
                  key={item.id}
                  ref={markFirst(item)}
                  className={`flex gap-3 items-start rounded-xl px-3 py-2.5 ${
                    item.state === "proposed"
                      ? "bg-proposed border-2 border-proposed-edge"
                      : item.state === "leaving"
                      ? "bg-white border-2 border-dashed border-[#9AA79F] opacity-75"
                      : "bg-paper"
                  }`}
                >
                  <span className="w-[68px] shrink-0 text-[15px] font-semibold leading-snug tabular-nums">
                    {formatTime(item.start)}
                  </span>
                  <span className="flex flex-col min-w-0">
                    <span className={`text-base leading-snug ${item.state === "leaving" ? "line-through" : ""}`}>
                      {item.title}
                    </span>
                    <span className={`text-[13px] ${item.state === "proposed" ? "text-proposed-text" : "text-muted"}`}>
                      {noteOf(item)}
                    </span>
                  </span>
                </div>
              ))}
              {free && <span className="text-[13px] text-muted px-3">{free}</span>}
            </section>
          );
        })}
      </main>

      <form
        className="border-t border-hairline px-4 pt-3 pb-[max(1rem,env(safe-area-inset-bottom))] flex flex-col gap-2.5 bg-white"
        onSubmit={(e) => {
          e.preventDefault();
          submit(input);
        }}
      >
        <div aria-live="polite" className="empty:hidden">
          {busy === "thinking" && (
            <p className="flex items-center gap-2 text-[15px] text-muted">
              <Loader2 className="h-4 w-4 animate-spin" /> Working out the change...
            </p>
          )}
          {answer && (
            <div className={`rounded-2xl p-3 flex flex-col gap-2.5 ${answer.error ? "bg-[#FBE9E6]" : "bg-paper"}`}>
              <p className={`text-[15px] leading-relaxed whitespace-pre-wrap ${answer.error ? "text-[#8A1F11]" : ""}`}>{answer.text}</p>
              {proposal ? (
                <div className="flex gap-2">
                  <button
                    type="button"
                    onClick={cal.dismiss}
                    disabled={!!busy}
                    className="flex-1 min-h-[44px] rounded-xl border border-line bg-white font-semibold text-sm disabled:opacity-60"
                  >
                    Not now
                  </button>
                  <button
                    type="button"
                    onClick={cal.apply}
                    disabled={!!busy}
                    className="flex-1 min-h-[44px] rounded-xl bg-ink text-white font-bold text-sm disabled:opacity-60 inline-flex items-center justify-center gap-2"
                  >
                    {busy === "applying" && <Loader2 className="h-4 w-4 animate-spin" />}
                    Apply
                  </button>
                </div>
              ) : (
                <button type="button" onClick={cal.dismiss} className="self-start text-sm font-semibold underline underline-offset-4">
                  Close
                </button>
              )}
            </div>
          )}
        </div>

        {!answer && !busy && (
          <div className="flex gap-2 overflow-x-auto -mx-4 px-4 pb-0.5">
            {SUGGESTIONS.map((s) => (
              <button
                key={s}
                type="button"
                onClick={() => submit(s)}
                className="shrink-0 min-h-[40px] px-3 rounded-full border border-line text-sm whitespace-nowrap"
              >
                {s}
              </button>
            ))}
          </div>
        )}

        <div className="flex gap-2 items-center">
          <label htmlFor="agenda-command" className="sr-only">
            Tell LifeSync what to change
          </label>
          <input
            id="agenda-command"
            value={input}
            onChange={(e) => setInput(e.target.value)}
            maxLength={500}
            autoComplete="off"
            placeholder="Add, move or ask"
            className="flex-1 min-w-0 h-12 rounded-2xl border-[1.5px] border-[#C4CBD2] bg-[#F7F8F9] px-4 text-base outline-none focus:border-ink"
          />
          <button
            type="submit"
            aria-label="Send"
            disabled={!!busy || !input.trim()}
            className="h-12 w-12 shrink-0 grid place-items-center rounded-2xl bg-ink text-white disabled:opacity-50"
          >
            <ArrowUp className="h-5 w-5" />
          </button>
        </div>
      </form>
    </div>
  );
}

export default Agenda;
