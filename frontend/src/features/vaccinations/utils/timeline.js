// Works out where each dose goes on the timeline.
// Feature: Vaccinations and reminders.
import { parseLocalDate } from '@/features/vaccinations/utils/vaccineFormat';

const DAY = 24 * 60 * 60 * 1000;
const EDGE_DAYS = 45; // empty space before the first and after the last date
export const CARD_WIDTH = 190; // pixels
const CARD_GAP = 10;

const daysBetween = (from, to) => Math.round((to - from) / DAY);

/** Every record gives one dose that was given and, when there is a next date, one that is still to come. */
function eventsOf(records) {
  return records
    .flatMap((r) => [
      { key: `${r.id}-given`, record: r, date: parseLocalDate(r.vaccinatedOn), state: 'given' },
      { key: `${r.id}-next`, record: r, date: r.nextDueOn && parseLocalDate(r.nextDueOn), state: r.dueStatus === 'OVERDUE' ? 'late' : 'next' },
    ])
    .filter((e) => e.date)
    .sort((a, b) => a.date - b.date);
}

/** The first day of every month between two dates. */
function monthsBetween(start, end) {
  const months = [];
  for (let d = new Date(start.getFullYear(), start.getMonth() + 1, 1); d < end; d = new Date(d.getFullYear(), d.getMonth() + 1, 1)) {
    months.push(d);
  }
  return months;
}

/**
 * Turns records into positions in pixels: { width, lanes, today, months, events }.
 *
 * Cards are wider than a day, so doses close together would cover each other. Each card therefore goes into the first
 * lane (row) that is free at that point, and a new lane is only opened when all of them are taken. With the events in
 * date order this always gives the smallest possible number of rows.
 */
export function layoutTimeline(records, pixelsPerDay) {
  const events = eventsOf(records);
  const now = new Date();
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  const first = events.length && events[0].date < today ? events[0].date : today;
  const lastEvent = events[events.length - 1]?.date;
  const last = lastEvent > today ? lastEvent : today;
  const start = new Date(first.getTime() - EDGE_DAYS * DAY);
  const end = new Date(last.getTime() + EDGE_DAYS * DAY);
  const x = (date) => daysBetween(start, date) * pixelsPerDay;

  const laneEnds = []; // for each lane, the pixel where its last card stops
  const placed = events.map((event) => {
    const left = x(event.date);
    let lane = laneEnds.findIndex((stop) => stop + CARD_GAP <= left);
    if (lane === -1) lane = laneEnds.length;
    laneEnds[lane] = left + CARD_WIDTH;
    return { ...event, left, lane };
  });

  return {
    width: Math.max(x(end), ...laneEnds) + CARD_GAP,
    lanes: laneEnds.length,
    today: x(today),
    months: monthsBetween(start, end).map((date) => ({ date, left: x(date) })),
    events: placed,
  };
}
