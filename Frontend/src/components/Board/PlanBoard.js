import React from "react";
import { Link } from "react-router-dom";
import { ChevronLeft, ChevronRight } from "lucide-react";
import { withProposal } from "../../hooks/useCalendar";
import { addDays, formatDayName, formatHour, formatMonthDay, formatTime, hourOf, sameDay, startOfDay } from "../../lib/time";
import CommandBar from "./CommandBar";

const HOUR_PX = 44;

/** Side-by-side lanes for events that overlap within one day. */
function layoutDay(items) {
  const placed = [];
  let group = [];
  let groupEnd = -Infinity;
  const flush = () => {
    const lanes = [];
    group.forEach((item) => {
      let lane = lanes.findIndex((end) => end <= item.start.getTime());
      if (lane === -1) lane = lanes.length;
      lanes[lane] = item.end.getTime();
      placed.push({ item, lane });
    });
    const count = lanes.length;
    placed.slice(placed.length - group.length).forEach((p) => (p.count = count));
    group = [];
  };
  items.forEach((item) => {
    if (item.start.getTime() >= groupEnd) {
      flush();
      groupEnd = -Infinity;
    }
    group.push(item);
    groupEnd = Math.max(groupEnd, Math.max(item.end.getTime(), item.start.getTime() + 30 * 60000));
  });
  flush();
  return placed;
}

const LOOK = {
  fixed: "bg-fixed text-white border-0",
  flexible: "bg-white text-ink border-2 border-dashed border-flex",
  proposed: "bg-proposed text-proposed-text border-2 border-proposed-edge",
  leaving: "bg-white text-muted border-2 border-dashed border-[#9AA79F] opacity-70",
};

function lookOf(item) {
  if (item.state === "proposed") return LOOK.proposed;
  if (item.state === "leaving") return LOOK.leaving;
  return item.dynamic ? LOOK.flexible : LOOK.fixed;
}

function PlanBoard({ cal, weekStart, onWeek, demo, headerActions }) {
  const today = startOfDay(new Date());
  const days = Array.from({ length: 7 }, (_, i) => addDays(weekStart, i));
  const items = withProposal(cal.events, cal.proposal).filter(
    (e) => e.start >= weekStart && e.start < addDays(weekStart, 7)
  );

  const first = Math.min(8, ...items.map((e) => Math.floor(hourOf(e.start))));
  const last = Math.max(21, ...items.map((e) => (sameDay(e.start, e.end) ? Math.ceil(hourOf(e.end)) : 24)));
  const hours = Array.from({ length: last - first }, (_, i) => first + i);
  const isThisWeek = sameDay(weekStart, today);

  return (
    <div className="h-screen flex flex-col gap-4 px-6 lg:px-8 pt-5 pb-5 bg-paper text-ink">
      <header className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex flex-wrap items-center gap-5">
          <Link to="/" className="text-2xl font-extrabold tracking-tight">
            LifeSync
          </Link>
          <div className="flex items-center gap-1">
            <button
              aria-label="Previous week"
              onClick={() => onWeek(addDays(weekStart, -7))}
              className="h-9 w-9 grid place-items-center rounded-lg border border-line bg-white hover:bg-hairline"
            >
              <ChevronLeft className="h-4 w-4" />
            </button>
            <span className="px-3 font-semibold tabular-nums">
              {formatMonthDay(days[0])} to {days[6].getMonth() === days[0].getMonth() ? days[6].getDate() : formatMonthDay(days[6])}
            </span>
            <button
              aria-label="Next week"
              onClick={() => onWeek(addDays(weekStart, 7))}
              className="h-9 w-9 grid place-items-center rounded-lg border border-line bg-white hover:bg-hairline"
            >
              <ChevronRight className="h-4 w-4" />
            </button>
            {!isThisWeek && (
              <button onClick={() => onWeek(today)} className="ml-2 text-sm font-semibold underline underline-offset-4">
                Back to today
              </button>
            )}
          </div>
        </div>
        <div className="flex flex-wrap items-center gap-5 text-sm text-muted">
          <span className="flex items-center gap-2">
            <span aria-hidden="true" className="h-3 w-5 rounded-[3px] bg-fixed" />
            Fixed time
          </span>
          <span className="flex items-center gap-2">
            <span aria-hidden="true" className="h-3 w-5 rounded-[3px] bg-white border-2 border-dashed border-flex" />
            Can move
          </span>
          <span className="flex items-center gap-2">
            <span aria-hidden="true" className="h-3 w-5 rounded-[3px] bg-proposed border-2 border-proposed-edge" />
            Proposed
          </span>
          {demo && <span className="text-ink">Sample calendar, kept for 7 days</span>}
          {headerActions}
        </div>
      </header>

      <section className="flex-1 min-h-0 overflow-auto rounded-2xl border border-line bg-white" aria-label="Week">
        <div className="min-w-[860px] grid grid-cols-[56px_repeat(7,minmax(0,1fr))]">
          <div className="sticky top-0 z-20 bg-white border-b border-line" />
          {days.map((d) => (
            <div key={d.toISOString()} className="sticky top-0 z-20 bg-white border-b border-l border-line px-3 py-2.5 flex items-baseline gap-1.5">
              <span className="text-sm font-bold">{formatDayName(d)}</span>
              <span
                className={`text-sm tabular-nums ${
                  sameDay(d, today) ? "bg-ink text-white rounded-md px-1.5 font-semibold" : "text-muted"
                }`}
              >
                {d.getDate()}
              </span>
            </div>
          ))}

          <div className="relative" style={{ height: hours.length * HOUR_PX }}>
            {hours.map((h, i) => (
              <span key={h} className="absolute right-2 text-xs text-muted leading-none" style={{ top: i * HOUR_PX + 4 }}>
                {formatHour(new Date(2000, 0, 1, h))}
              </span>
            ))}
          </div>
          {days.map((d) => {
            const placed = layoutDay(items.filter((e) => sameDay(e.start, d)));
            return (
              <div
                key={d.toISOString()}
                className={`relative border-l border-line ${sameDay(d, today) ? "bg-[#F7FAF6]" : ""}`}
                style={{
                  height: hours.length * HOUR_PX,
                  backgroundImage: `repeating-linear-gradient(to bottom, transparent 0, transparent ${HOUR_PX - 1}px, #EEF2EC ${HOUR_PX - 1}px, #EEF2EC ${HOUR_PX}px)`,
                }}
              >
                {placed.map(({ item, lane, count }) => {
                  const startH = hourOf(item.start);
                  const endH = sameDay(item.start, item.end) ? hourOf(item.end) : last;
                  const height = Math.max((endH - startH) * HOUR_PX - 3, 22);
                  return (
                    <div
                      key={item.id}
                      className={`absolute rounded-lg px-2 py-1 overflow-hidden flex flex-col ${lookOf(item)} ${
                        item.state === "proposed" ? "z-10 shadow-[0_0_0_3px_rgba(161,92,0,0.15)]" : ""
                      }`}
                      style={{
                        top: (startH - first) * HOUR_PX + 1,
                        height,
                        left: `calc(${(lane / count) * 100}% + 3px)`,
                        width: `calc(${100 / count}% - 6px)`,
                      }}
                      title={`${item.title}, ${formatTime(item.start)} to ${formatTime(item.end)}`}
                    >
                      <span className={`text-[13px] font-bold leading-tight ${item.state === "leaving" ? "line-through" : ""}`}>
                        {item.title}
                      </span>
                      {height > 34 && (
                        <span className="text-xs leading-tight">
                          {formatTime(item.start)} to {formatTime(item.end)}
                        </span>
                      )}
                    </div>
                  );
                })}
              </div>
            );
          })}
        </div>
        {cal.loading && <p className="p-4 text-sm text-muted">Loading your week...</p>}
      </section>

      <CommandBar cal={cal} />
    </div>
  );
}

export default PlanBoard;
