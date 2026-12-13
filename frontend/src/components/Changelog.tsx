/** The changelog (CHANGELOG.md): all releases from Settings, and what's new after an update. */
import { Button, Group, List, Modal, ScrollArea, Stack, Text, Title } from "@mantine/core";
import { useEffect, useState } from "react";
import { day } from "@/lib/format";
import { RELEASES, releasesSince, type Release } from "@/lib/changelog";

const LAST_SEEN_KEY = "last-seen-version";

export function ReleaseList({ releases }: { releases: Release[] }) {
  return (
    <Stack gap="md">
      {releases.map((r) => (
        <div key={r.version}>
          <Group gap="xs" align="baseline">
            <Title order={5}>{r.version}</Title>
            {r.date && (
              <Text size="xs" c="dimmed">
                {day(r.date)}
              </Text>
            )}
          </Group>
          <List size="sm" spacing={4} mt={4}>
            {r.changes.map((change) => (
              <List.Item key={change}>{change}</List.Item>
            ))}
          </List>
        </div>
      ))}
    </Stack>
  );
}

export function ChangelogModal({ onClose }: { onClose: () => void }) {
  return (
    <Modal opened onClose={onClose} title="Changelog" size="lg" scrollAreaComponent={ScrollArea.Autosize}>
      <ReleaseList releases={RELEASES} />
    </Modal>
  );
}

function readLastSeen(): string | null {
  try {
    return localStorage.getItem(LAST_SEEN_KEY);
  } catch {
    return null;
  }
}

function writeLastSeen(version: string) {
  try {
    localStorage.setItem(LAST_SEEN_KEY, version);
  } catch {
    // e.g. storage blocked: the window shows again next time, nothing else
  }
}

/** After an update, what's new since the version this browser saw last. The first visit only remembers the version. */
export function WhatsNew() {
  const [releases, setReleases] = useState<Release[]>([]);
  useEffect(() => {
    const seen = readLastSeen();
    if (seen === null) writeLastSeen(__APP_VERSION__);
    else setReleases(releasesSince(RELEASES, seen, __APP_VERSION__));
  }, []);
  if (!releases.length) return null;
  const close = () => {
    writeLastSeen(__APP_VERSION__);
    setReleases([]);
  };
  return (
    <Modal opened onClose={close} title={`Updated to ${__APP_VERSION__} – what's new`} size="lg" scrollAreaComponent={ScrollArea.Autosize}>
      <Stack>
        <ReleaseList releases={releases} />
        <Group justify="flex-end">
          <Button onClick={close}>Got it</Button>
        </Group>
      </Stack>
    </Modal>
  );
}
