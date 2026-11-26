import React, { useCallback, useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import FullCalendar from "@fullcalendar/react";
import dayGridPlugin from "@fullcalendar/daygrid";
import timeGridPlugin from "@fullcalendar/timegrid";
import listPlugin from "@fullcalendar/list";
import { googleLogout } from "@react-oauth/google";
import { Bell, BellOff, LogOut } from "lucide-react";
import Header from "./components/Header/Header";
import ChatUI from "./components/ChatUI/ChatUI";
import { api, clearSession, getSession, GOOGLE_CLIENT_ID } from "./lib/api";

const FLEXIBLE_COLOR = "#6366f1"; // indigo-500
const FIXED_COLOR = "#475569"; // slate-600

function CalendarPage() {
  const navigate = useNavigate();
  const calendarRef = useRef(null);
  const [session] = useState(getSession);
  const [notice, setNotice] = useState("");
  const [reminders, setReminders] = useState(null);
  const narrow = typeof window !== "undefined" && window.innerWidth < 768;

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

  const fetchEvents = useCallback(
    (info, success, failure) => {
      const range = `from=${encodeURIComponent(info.start.toISOString())}&to=${encodeURIComponent(info.end.toISOString())}`;
      api(`/api/v1/event?${range}`)
        .then((events) =>
          success(
            events.map((e) => ({
              id: e.eventId,
              title: e.summary,
              start: e.startTime,
              end: e.endTime === e.startTime ? undefined : e.endTime,
              color: e.dynamic ? FLEXIBLE_COLOR : FIXED_COLOR,
              extendedProps: { priority: e.priority, dynamic: e.dynamic },
            }))
          )
        )
        .catch((e) => {
          if (e.status === 401) signOut(e.message);
          else setNotice(e.message);
          failure(e);
        });
    },
    [signOut]
  );

  const refresh = useCallback(() => calendarRef.current?.getApi().refetchEvents(), []);

  const toggleReminders = async () => {
    const next = !(reminders ?? true);
    try {
      await api(`/api/v1/event/reminders?enabled=${next}`, { method: "POST" });
      setReminders(next);
      setNotice(next ? "Reminders turned on for upcoming events." : "Reminders turned off for upcoming events.");
    } catch (e) {
      setNotice(e.message);
    }
  };

  if (!session) return null;
  const demo = session.mode === "demo";

  return (
    <div className="min-h-screen flex flex-col bg-slate-50">
      <Header>
        <span
          className={`hidden sm:inline text-xs font-medium px-2.5 py-1 rounded-full ${
            demo ? "bg-amber-100 text-amber-800" : "bg-emerald-100 text-emerald-800"
          }`}
        >
          {demo ? "Demo calendar" : "Google Calendar"}
        </span>
        {!demo && (
          <button
            onClick={toggleReminders}
            className="flex items-center gap-1.5 text-sm text-gray-600 hover:text-indigo-600"
            title="Email and pop-up reminders 30 minutes before each upcoming event"
          >
            {reminders === false ? <BellOff className="h-4 w-4" /> : <Bell className="h-4 w-4" />}
            <span className="hidden sm:inline">Reminders {reminders === false ? "off" : "on"}</span>
          </button>
        )}
        <button
          onClick={() => signOut()}
          className="flex items-center gap-1.5 text-sm bg-gray-900 text-white px-3.5 py-1.5 rounded-full hover:bg-gray-700"
        >
          <LogOut className="h-4 w-4" />
          {demo ? "Exit demo" : "Sign out"}
        </button>
      </Header>

      {demo && (
        <div className="bg-amber-50 border-b border-amber-100 text-amber-900 text-sm px-4 py-2 text-center">
          This is a private sample calendar, kept for 7 days and not connected to Google. Try the suggestions in the chat.
        </div>
      )}
      {notice && (
        <div className="bg-indigo-50 border-b border-indigo-100 text-indigo-900 text-sm px-4 py-2 text-center">
          {notice}{" "}
          <button className="underline ml-2" onClick={() => setNotice("")}>
            Dismiss
          </button>
        </div>
      )}

      <main className="flex-1 w-full max-w-7xl mx-auto p-3 sm:p-5 grid gap-4 lg:grid-cols-[minmax(0,1fr)_380px]">
        <section className="bg-white rounded-2xl border border-gray-200 shadow-sm p-3 sm:p-4 min-h-[520px] lg:h-[calc(100vh-8.5rem)] flex flex-col">
          <div className="flex-1 min-h-0 lifesync-calendar">
            <FullCalendar
              ref={calendarRef}
              plugins={[dayGridPlugin, timeGridPlugin, listPlugin]}
              initialView={narrow ? "listWeek" : "timeGridWeek"}
              firstDay={new Date().getDay()}
              headerToolbar={
                narrow
                  ? { left: "prev,next", center: "title", right: "listWeek,dayGridMonth" }
                  : { left: "prev,next today", center: "title", right: "timeGridDay,timeGridWeek,dayGridMonth,listWeek" }
              }
              buttonText={{ today: "Today", day: "Day", week: "Week", month: "Month", list: "List" }}
              events={fetchEvents}
              height="100%"
              nowIndicator
              scrollTime="08:00:00"
              allDaySlot={false}
              eventTimeFormat={{ hour: "numeric", minute: "2-digit", meridiem: "short" }}
            />
          </div>
          <div className="flex gap-4 text-xs text-gray-500 pt-3">
            <span className="flex items-center gap-1.5">
              <span className="h-2.5 w-2.5 rounded-full" style={{ background: FLEXIBLE_COLOR }} /> Flexible (can be moved)
            </span>
            <span className="flex items-center gap-1.5">
              <span className="h-2.5 w-2.5 rounded-full" style={{ background: FIXED_COLOR }} /> Fixed
            </span>
          </div>
        </section>

        <section className="bg-white rounded-2xl border border-gray-200 shadow-sm h-[560px] lg:h-[calc(100vh-8.5rem)] flex flex-col overflow-hidden">
          <ChatUI demo={demo} onCalendarChanged={refresh} onSignedOut={signOut} />
        </section>
      </main>
    </div>
  );
}

export default CalendarPage;
