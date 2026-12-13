import { compareVersions, parseChangelog, RELEASES, releasesSince } from "./changelog";

const TEXT = `# Changelog

Intro text.

## 0.2.10 – 2026-10-28

- Rate games
  right in the lists.
- Another change.

## 0.2.9 – 2026-10-27

- Not redeemed.
`;

test("releases with their changes; an item can go on over indented lines", () => {
  expect(parseChangelog(TEXT)).toEqual([
    { version: "0.2.10", date: "2026-10-28", changes: ["Rate games right in the lists.", "Another change."] },
    { version: "0.2.9", date: "2026-10-27", changes: ["Not redeemed."] },
  ]);
});

test("versions compare as numbers; what's new since a version", () => {
  expect(compareVersions("0.2.10", "0.2.9")).toBeGreaterThan(0);
  expect(compareVersions("0.2.9", "0.2.9")).toBe(0);
  const releases = parseChangelog(TEXT);
  expect(releasesSince(releases, "0.2.8", "0.2.10").map((r) => r.version)).toEqual(["0.2.10", "0.2.9"]);
  expect(releasesSince(releases, "0.2.9", "0.2.9")).toEqual([]);
});

test("the app's own changelog has an entry for this version, newest first", () => {
  // the next version's entry is written before the release sets the version
  expect(RELEASES.map((r) => r.version)).toContain(__APP_VERSION__);
  expect(compareVersions(RELEASES[0].version, __APP_VERSION__)).toBeGreaterThanOrEqual(0);
  for (let i = 1; i < RELEASES.length; i++) expect(compareVersions(RELEASES[i - 1].version, RELEASES[i].version)).toBeGreaterThan(0);
  expect(RELEASES.every((r) => r.changes.length > 0)).toBe(true);
});
