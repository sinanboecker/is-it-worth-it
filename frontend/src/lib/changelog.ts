import changelog from "../../CHANGELOG.md?raw";

export type Release = { version: string; date: string | null; changes: string[] };

/** The releases in CHANGELOG.md, newest first: "## 1.2.3 – 2026-12-11" headings with "- " items (an item may go on
 * over indented lines). */
export function parseChangelog(text: string): Release[] {
  const releases: Release[] = [];
  for (const line of text.split("\n")) {
    const heading = line.match(/^## (\d+\.\d+\.\d+)(?:\s+[–-]\s+(\S+))?/);
    const release = releases.at(-1);
    if (heading) releases.push({ version: heading[1], date: heading[2] ?? null, changes: [] });
    else if (release && line.startsWith("- ")) release.changes.push(line.slice(2).trim());
    else if (release?.changes.length && /^\s+\S/.test(line)) release.changes[release.changes.length - 1] += ` ${line.trim()}`;
  }
  return releases;
}

/** Compares "1.2.10" and "1.2.9" as versions (not as text). */
export function compareVersions(a: string, b: string): number {
  const [x, y] = [a, b].map((v) => v.split(".").map(Number));
  for (let i = 0; i < 3; i++) if (x[i] !== y[i]) return (x[i] ?? 0) - (y[i] ?? 0);
  return 0;
}

/** The releases after `seen`, up to and including `current`. */
export const releasesSince = (releases: Release[], seen: string, current: string) =>
  releases.filter((r) => compareVersions(r.version, seen) > 0 && compareVersions(r.version, current) <= 0);

export const RELEASES = parseChangelog(changelog);
