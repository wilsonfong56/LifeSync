import { useCallback, useEffect, useState } from "react";
import { api } from "../lib/api";

/** Events as the screens use them: real Dates, and a kind (fixed or can move). */
function toEvent(e) {
  return {
    id: e.eventId,
    title: e.summary,
    start: new Date(e.startTime),
    end: new Date(e.endTime),
    dynamic: e.dynamic,
    priority: e.priority,
  };
}

/**
 * Everything both layouts share: the events in a date range, the assistant's latest answer,
 * the change it proposed (shown on the calendar until applied or dismissed) and the undo for the last change.
 */
export function useCalendar({ from, to, onSignedOut }) {
  const [events, setEvents] = useState([]);
  const [loading, setLoading] = useState(true);
  const [answer, setAnswer] = useState(null); // { text, error }
  const [proposal, setProposal] = useState(null); // Change from the server
  const [undo, setUndo] = useState(null); // { text, change }
  const [busy, setBusy] = useState(""); // "", "thinking", "applying"

  const fail = useCallback(
    (e) => {
      if (e.status === 401) onSignedOut(e.message);
      else setAnswer({ text: e.message, error: true });
    },
    [onSignedOut]
  );

  const refresh = useCallback(async () => {
    const range = `from=${encodeURIComponent(from.toISOString())}&to=${encodeURIComponent(to.toISOString())}`;
    try {
      const list = await api(`/api/v1/event?${range}`);
      setEvents(list.map(toEvent));
    } catch (e) {
      fail(e);
    } finally {
      setLoading(false);
    }
  }, [from, to, fail]);

  useEffect(() => {
    refresh();
  }, [refresh]);

  const send = async (message) => {
    const text = message.trim();
    if (!text || busy) return false;
    setBusy("thinking");
    setAnswer(null);
    setProposal(null);
    try {
      const result = await api("/api/v1/event/chat", { method: "POST", body: { message: text } });
      setAnswer({ text: result.reply });
      setProposal(result.proposal || null);
      return true;
    } catch (e) {
      fail(e);
      return false;
    } finally {
      setBusy("");
    }
  };

  const run = async (change, { isUndo }) => {
    setBusy("applying");
    try {
      const result = await api("/api/v1/event/apply", { method: "POST", body: change });
      setProposal(null);
      setAnswer(null);
      setUndo(isUndo ? null : { text: result.reply, change: result.undo });
      if (isUndo) setAnswer({ text: "Undone." });
      await refresh();
    } catch (e) {
      fail(e);
    } finally {
      setBusy("");
    }
  };

  return {
    events,
    loading,
    answer,
    proposal,
    undo,
    busy,
    send,
    apply: () => proposal && run(proposal, { isUndo: false }),
    dismiss: () => {
      setProposal(null);
      setAnswer(null);
    },
    undoLast: () => undo && run(undo.change, { isUndo: true }),
  };
}

/**
 * Merges the calendar's events with a pending proposal, so the screens can draw it:
 * each item gets a state of "normal", "proposed" (new or new time) or "leaving" (deleted or old time).
 */
export function withProposal(events, proposal) {
  const items = events.map((e) => ({ ...e, state: "normal" }));
  if (!proposal) return items;
  const ids = new Set(proposal.events.map((e) => e.eventId).filter(Boolean));
  if (proposal.kind === "delete" || proposal.kind === "move") {
    items.forEach((item) => {
      if (ids.has(item.id)) {
        item.state = "leaving";
        item.leaving = proposal.kind; // "move" or "delete"
      }
    });
  }
  if (proposal.kind === "create" || proposal.kind === "move") {
    proposal.events.forEach((e, i) => {
      items.push({ ...toEvent(e), id: `proposed-${i}`, state: "proposed" });
    });
  }
  return items.sort((a, b) => a.start - b.start);
}
