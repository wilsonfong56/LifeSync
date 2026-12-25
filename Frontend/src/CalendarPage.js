import React, { useCallback, useEffect, useMemo, useState } from "react";
import { useNavigate } from "react-router-dom";
import { googleLogout } from "@react-oauth/google";
import { Bell, BellOff } from "lucide-react";
import PlanBoard from "./components/Board/PlanBoard";
import Agenda, { AGENDA_DAYS } from "./components/Agenda/Agenda";
import { useCalendar } from "./hooks/useCalendar";
import { api, clearSession, getSession, GOOGLE_CLIENT_ID } from "./lib/api";
import { addDays, startOfDay } from "./lib/time";

const WIDE_QUERY = "(min-width: 900px)";

function useWide() {
  const [wide, setWide] = useState(() => window.matchMedia(WIDE_QUERY).matches);
  useEffect(() => {
    const query = window.matchMedia(WIDE_QUERY);
    const onChange = () => setWide(query.matches);
    query.addEventListener("change", onChange);
    return () => query.removeEventListener("change", onChange);
  }, []);
  return wide;
}

/** The signed-in screen: the week board on wide screens, the day-by-day agenda on phones. */
function CalendarPage() {
  const navigate = useNavigate();
  const [session] = useState(getSession);
  const wide = useWide();
  const [weekStart, setWeekStart] = useState(() => startOfDay(new Date()));
  const [reminders, setReminders] = useState(null);

  const signOut = useCallback(
    (message) => {
      if (session?.mode === "google" && GOOGLE_CLIENT_ID) googleLogout();
      clearSession();
      navigate("/", { state: message ? { message } : undefined });
    },
    [navigate, session]
  );

  useEffect(() => {
    if (!session) navigate("/");
  }, [session, navigate]);

  const from = useMemo(() => (wide ? weekStart : startOfDay(new Date())), [wide, weekStart]);
  const to = useMemo(() => addDays(from, wide ? 7 : AGENDA_DAYS), [from, wide]);
  const cal = useCalendar({ from, to, onSignedOut: signOut });

  // Show the week that holds a new proposal, so the preview is always on screen.
  useEffect(() => {
    const first = cal.proposal?.events?.[0];
    if (!wide || !first) return;
    const start = new Date(first.startTime);
    const offset = Math.floor((startOfDay(start) - weekStart) / (7 * 86400000));
    if (offset !== 0) setWeekStart(addDays(weekStart, offset * 7));
  }, [cal.proposal, wide, weekStart]);

  if (!session) return null;
  const demo = session.mode === "demo";

  const toggleReminders = async () => {
    const next = !(reminders ?? true);
    try {
      await api(`/api/v1/event/reminders?enabled=${next}`, { method: "POST" });
      setReminders(next);
    } catch (e) {
      if (e.status === 401) signOut(e.message);
    }
  };

  const headerActions = (
    <>
      {!demo && (
        <button
          onClick={toggleReminders}
          className="min-h-[40px] px-3 rounded-lg border border-line bg-white text-sm text-ink inline-flex items-center gap-1.5"
          title="Email and pop-up reminders 30 minutes before each upcoming event"
        >
          {reminders === false ? <BellOff className="h-4 w-4" /> : <Bell className="h-4 w-4" />}
          Reminders {reminders === false ? "off" : "on"}
        </button>
      )}
      <button
        onClick={() => signOut()}
        className="min-h-[40px] px-3.5 rounded-lg border border-line bg-white text-sm font-semibold text-ink hover:bg-hairline"
      >
        {demo ? "Exit demo" : "Sign out"}
      </button>
    </>
  );

  return wide ? (
    <PlanBoard cal={cal} weekStart={weekStart} onWeek={setWeekStart} demo={demo} headerActions={headerActions} />
  ) : (
    <Agenda cal={cal} demo={demo} headerActions={headerActions} />
  );
}

export default CalendarPage;
