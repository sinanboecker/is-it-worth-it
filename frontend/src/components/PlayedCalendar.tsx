/** Hours played in a year, from play sessions: per day as a calendar of weeks (Monday to Sunday), or per month as bars.
 * Hovering (or tapping) a day or month shows what was played. */
import { BarChart } from "@mantine/charts";
import { Box, Group, Paper, SegmentedControl, Select, Stack, Text, Tooltip } from "@mantine/core";
import { useState } from "react";
import { usePlayedDays } from "@/api/queries";
import type { components } from "@/api/schema";
import { day, hours, monthName } from "@/lib/format";

type PlayedDay = components["schemas"]["PlayedDayOut"];

const SHADES = ["blue.2", "blue.4", "blue.6", "blue.8"]; // up to 1 h, 2 h, 4 h, more
const shade = (h: number) => SHADES[h <= 1 ? 0 : h <= 2 ? 1 : h <= 4 ? 2 : 3];

const iso = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;

/** The weeks of a year, Monday first; days of the year before or after are null. */
export function calendarWeeks(year: number): (string | null)[][] {
  const first = new Date(year, 0, 1);
  const start = new Date(year, 0, 1 - ((first.getDay() + 6) % 7)); // the Monday of the first week
  const weeks: (string | null)[][] = [];
  for (const d = start; d.getFullYear() <= year; ) {
    const week: (string | null)[] = [];
    for (let i = 0; i < 7; i++, d.setDate(d.getDate() + 1)) week.push(d.getFullYear() === year ? iso(d) : null);
    weeks.push(week);
  }
  return weeks;
}

const round = (h: number) => Math.round(h * 100) / 100;

export interface PlayedSummary {
  hours: number;
  daysPlayed: number;
  games: { name: string; devices: string[]; hours: number }[];
}

/** What was played over some days, most played first. The same game on several devices or platforms is one entry. */
export function summarize(days: PlayedDay[]): PlayedSummary {
  const games = new Map<string, PlayedSummary["games"][number]>();
  for (const g of days.flatMap((d) => d.games)) {
    const key = g.name.toLowerCase();
    const entry = games.get(key) ?? { name: g.name, devices: [], hours: 0 };
    entry.hours = round(entry.hours + g.hours);
    if (!entry.devices.includes(g.device)) entry.devices.push(g.device);
    games.set(key, entry);
  }
  return {
    hours: round(days.reduce((sum, d) => sum + d.hours, 0)),
    daysPlayed: days.length,
    games: [...games.values()].sort((a, b) => b.hours - a.hours),
  };
}

const MAX_GAMES = 6;

function Details({ title, summary, month = false }: { title: string; summary: PlayedSummary; month?: boolean }) {
  const more = summary.games.length - MAX_GAMES;
  return (
    <Stack gap={4} miw={180} maw={300}>
      <Group justify="space-between" gap="lg" wrap="nowrap">
        <Text size="sm" fw={600}>
          {title}
        </Text>
        <Text size="sm" fw={600}>
          {summary.hours ? hours(summary.hours) : "Not played"}
        </Text>
      </Group>
      {month && summary.daysPlayed > 0 && (
        <Text size="xs" c="dimmed">
          {summary.daysPlayed} day{summary.daysPlayed === 1 ? "" : "s"} played, Ø {hours(summary.hours / summary.daysPlayed)} per day
          played
        </Text>
      )}
      {summary.games.slice(0, MAX_GAMES).map((g) => (
        <Group key={g.name} justify="space-between" gap="lg" wrap="nowrap" align="flex-start">
          <Box miw={0}>
            <Text size="xs" truncate>
              {g.name}
            </Text>
            <Text size="xs" c="dimmed" truncate>
              {g.devices.join(", ")}
            </Text>
          </Box>
          <Text size="xs" style={{ whiteSpace: "nowrap" }}>
            {hours(g.hours)}
          </Text>
        </Group>
      ))}
      {more > 0 && (
        <Text size="xs" c="dimmed">
          and {more} more
        </Text>
      )}
    </Stack>
  );
}

function DayCalendar({ year, days }: { year: number; days: PlayedDay[] }) {
  const byDay = new Map(days.map((d) => [d.day, d]));
  return (
    <Box style={{ overflowX: "auto" }}>
      <Tooltip.Group openDelay={0} closeDelay={50}>
        <Group gap={3} wrap="nowrap" align="flex-start">
          {calendarWeeks(year).map((week, w) => (
            <Stack key={w} gap={3}>
              {week.map((d, i) => {
                if (!d) return <Box key={i} w={11} h={11} />;
                const played = byDay.get(d);
                return (
                  <Tooltip
                    key={i}
                    label={<Details title={day(d)} summary={summarize(played ? [played] : [])} />}
                    events={{ hover: true, focus: true, touch: true }}
                    color="var(--mantine-color-body)"
                    c="var(--mantine-color-text)"
                    bd="1px solid var(--mantine-color-default-border)"
                    p="xs"
                  >
                    <Box
                      w={11}
                      h={11}
                      bg={played ? shade(played.hours) : "var(--mantine-color-default-border)"}
                      style={{ borderRadius: 2 }}
                      role={played ? "img" : undefined}
                      tabIndex={played ? 0 : undefined}
                      aria-label={played ? `${day(d)}: ${hours(played.hours)}` : undefined}
                    />
                  </Tooltip>
                );
              })}
            </Stack>
          ))}
        </Group>
      </Tooltip.Group>
    </Box>
  );
}

function MonthBars({ year, days }: { year: number; days: PlayedDay[] }) {
  const months = Array.from({ length: 12 }, (_, i) => {
    const name = monthName(i + 1);
    const summary = summarize(days.filter((d) => Number(d.day.slice(5, 7)) === i + 1));
    return { month: name.slice(0, 3), title: `${name} ${year}`, hours: summary.hours, summary };
  });
  return (
    <BarChart
      h={220}
      data={months}
      dataKey="month"
      series={[{ name: "hours", label: "Hours", color: "blue.6" }]}
      valueFormatter={hours}
      tooltipProps={{
        content: ({ payload }) => {
          const month = payload?.[0]?.payload as (typeof months)[number] | undefined;
          return month ? (
            <Paper withBorder shadow="md" p="xs">
              <Details title={month.title} summary={month.summary} month />
            </Paper>
          ) : null;
        },
      }}
    />
  );
}

export function PlayedCalendar({ years }: { years: number[] }) {
  const [year, setYear] = useState(years[0]);
  const [view, setView] = useState("days");
  const query = usePlayedDays(year);
  const days = query.data ?? [];
  const total = summarize(days);
  return (
    <Stack gap="xs">
      <Group justify="space-between">
        <Text size="sm" c="dimmed">
          {hours(total.hours)} on {total.daysPlayed} day{total.daysPlayed === 1 ? "" : "s"}
        </Text>
        <Group gap="xs">
          <SegmentedControl
            aria-label="Hours per"
            size="xs"
            data={[
              { value: "days", label: "Days" },
              { value: "months", label: "Months" },
            ]}
            value={view}
            onChange={setView}
          />
          <Select
            aria-label="Year"
            w={110}
            size="xs"
            data={years.map(String)}
            value={String(year)}
            onChange={(v) => v && setYear(Number(v))}
            allowDeselect={false}
          />
        </Group>
      </Group>
      {view === "days" ? <DayCalendar year={year} days={days} /> : <MonthBars year={year} days={days} />}
    </Stack>
  );
}
