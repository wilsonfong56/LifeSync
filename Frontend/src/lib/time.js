// Date helpers in the browser's own time zone.

export function startOfDay(date) {
  const d = new Date(date);
  d.setHours(0, 0, 0, 0);
  return d;
}

export function addDays(date, days) {
  const d = new Date(date);
  d.setDate(d.getDate() + days);
  return d;
}

export function sameDay(a, b) {
  return startOfDay(a).getTime() === startOfDay(b).getTime();
}

/** Hours since midnight as a number, e.g. 9:30 AM -> 9.5. */
export function hourOf(date) {
  return date.getHours() + date.getMinutes() / 60;
}

export function formatTime(date) {
  return date.toLocaleTimeString("en-US", { hour: "numeric", minute: "2-digit" });
}

/** "9 AM" for whole hours, "9:30 AM" otherwise. */
export function formatHour(date) {
  return date.getMinutes() === 0
    ? date.toLocaleTimeString("en-US", { hour: "numeric" })
    : formatTime(date);
}

export function formatDayName(date, style = "short") {
  return date.toLocaleDateString("en-US", { weekday: style });
}

export function formatMonthDay(date) {
  return date.toLocaleDateString("en-US", { month: "short", day: "numeric" });
}

/** "Today", "Tomorrow", or "Saturday, Dec 26". */
export function dayLabel(date, today = new Date()) {
  if (sameDay(date, today)) return "Today";
  if (sameDay(date, addDays(today, 1))) return "Tomorrow";
  return `${formatDayName(date, "long")}, ${formatMonthDay(date)}`;
}
