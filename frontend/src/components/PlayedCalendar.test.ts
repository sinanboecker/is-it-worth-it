import { calendarWeeks, summarize } from "./PlayedCalendar";

test("weeks run Monday to Sunday and only hold the year's days", () => {
  const weeks = calendarWeeks(2026); // 1 January 2026 is a Thursday
  expect(weeks[0]).toEqual([null, null, null, "2026-01-01", "2026-01-02", "2026-01-03", "2026-01-04"]);
  expect(weeks.flat().filter(Boolean)).toHaveLength(365);
  expect(weeks.at(-1)).toEqual(["2026-12-28", "2026-12-29", "2026-12-30", "2026-12-31", null, null, null]);
});

test("a summary adds up the days and merges a game played on several devices", () => {
  const played = (item_id: number, name: string, device: string, hours: number) => ({ item_id, name, device, hours });
  expect(
    summarize([
      { day: "2026-03-01", hours: 3, games: [played(1, "Hades", "PC", 2), played(2, "Celeste", "Switch", 1)] },
      { day: "2026-03-02", hours: 3.5, games: [played(2, "Celeste", "Switch", 3), played(3, "Hades", "Switch", 0.5)] },
    ]),
  ).toEqual({
    hours: 6.5,
    daysPlayed: 2,
    games: [
      { name: "Celeste", devices: ["Switch"], hours: 4 },
      { name: "Hades", devices: ["PC", "Switch"], hours: 2.5 },
    ],
  });
  expect(summarize([])).toEqual({ hours: 0, daysPlayed: 0, games: [] });
});
