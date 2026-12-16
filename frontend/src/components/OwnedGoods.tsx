/** What the Camera and Mobile pages share: things bought and sold (outside games), in groups, with their totals. */
import { ActionIcon, Button, Card, Group, ScrollArea, SimpleGrid, Table, Text, Textarea, Title } from "@mantine/core";
import { useLocalStorage } from "@mantine/hooks";
import { IconEdit, IconPlus, IconTrash } from "@tabler/icons-react";
import { createElement, useState, type ReactNode } from "react";
import { day, euros, todayIso } from "@/lib/format";
import { confirmDelete, Figure } from "./common";
import { DateField, MoneyInput, type IconComponent } from "./inputs";
import { compareSortKeys, SortHeader, type Sort } from "./ItemList";

export interface Owned {
  id: number;
  buy_date: string | null;
  buy_price_cents: number;
  sell_date: string | null;
  sell_price_cents: number | null;
  notes: string | null;
  sold: boolean;
  net_cost_cents: number;
}

const sum = (values: number[]) => values.reduce((a, b) => a + b, 0);
const count = (n: number) => `${n} item${n === 1 ? "" : "s"}`;

/** Money spent and earned and what's left of it, over everything. Tinted, so it reads as a summary. */
export function OwnedTotals<T extends Owned>({
  title,
  goods,
  groups,
}: {
  title: string;
  goods: T[];
  /** Groups to show how many are owned now. */
  groups: { label: string; goods: T[] }[];
}) {
  const spent = sum(goods.map((g) => g.buy_price_cents));
  const earned = sum(goods.map((g) => g.sell_price_cents ?? 0));
  return (
    <Card withBorder padding="md" bg="var(--mantine-color-default-hover)">
      <Title order={4}>{title}</Title>
      <Text size="sm" c="dimmed" mb="sm">
        {count(goods.length)} · {goods.filter((g) => g.sold).length} sold
      </Text>
      <SimpleGrid cols={{ base: 2, sm: 5 }}>
        {groups.map((group) => (
          <Figure key={group.label} label={group.label} value={String(group.goods.filter((g) => !g.sold).length)} hint="owned" />
        ))}
        <Figure label="Money spent" value={euros(spent)} hint={earned ? `earned ${euros(earned)}` : undefined} />
        <Figure label="Total" value={euros(spent - earned)} hint="spent minus earned" />
      </SimpleGrid>
    </Card>
  );
}

export interface OwnedColumn<T> {
  key: string;
  label: string;
  /** Columns without a width share the space that's left. */
  w?: number;
  align?: "right";
  /** Unknown dates and prices sort before all others. */
  sort: (g: T) => number | string;
  cell: (g: T) => ReactNode;
}

/** A text column; long texts take two lines, then are cut. */
export const textColumn = <T,>(key: string, label: string, text: (g: T) => string | null, w?: number): OwnedColumn<T> => ({
  key,
  label,
  w,
  sort: (g) => text(g) ?? "",
  cell: (g) => (
    <Text size="sm" lineClamp={2} title={text(g) ?? undefined} c={text(g) ? undefined : "dimmed"}>
      {text(g) ?? "–"}
    </Text>
  ),
});

const COLUMNS: OwnedColumn<Owned>[] = [
  { key: "price", label: "Price", w: 100, align: "right", sort: (g) => g.buy_price_cents, cell: (g) => euros(g.buy_price_cents) },
  { key: "sold_for", label: "Sold for", w: 95, align: "right", sort: (g) => g.sell_price_cents ?? -1, cell: (g) => euros(g.sell_price_cents) },
  { key: "bought", label: "Bought", w: 100, sort: (g) => g.buy_date ?? "", cell: (g) => day(g.buy_date) },
  { key: "sold_on", label: "Sold on", w: 100, sort: (g) => g.sell_date ?? "", cell: (g) => day(g.sell_date) },
  { key: "total", label: "Total", w: 100, align: "right", sort: (g) => g.net_cost_cents, cell: (g) => <b>{euros(g.net_cost_cents)}</b> },
  {
    key: "note",
    label: "Note",
    sort: (g) => g.notes ?? "",
    cell: (g) => (
      <Text size="sm" c="dimmed" lineClamp={1} title={g.notes ?? undefined}>
        {g.notes ?? ""}
      </Text>
    ),
  },
];

/** Everything in one table, by group, each with a header row; sorted within a group. `columns` come before the ones
 * for prices, dates and notes. */
export function OwnedTable<T extends Owned, C extends string>({
  goods,
  categoryOf,
  labels,
  icons,
  nameOf,
  columns,
  usageColumns = [],
  sortKey,
  onAdd,
  onEdit,
}: {
  goods: T[];
  categoryOf: (g: T) => C;
  labels: Record<C, string>;
  icons: Record<C, IconComponent>;
  nameOf: (g: T) => string;
  columns: OwnedColumn<T>[];
  /** Shown after the dates. */
  usageColumns?: OwnedColumn<T>[];
  /** Where the sort order is remembered. */
  sortKey: string;
  onAdd: (category: C) => void;
  onEdit: (g: T) => void;
}) {
  const [sort, setSort] = useLocalStorage<Sort>({
    key: sortKey,
    defaultValue: { key: "bought", desc: true },
    getInitialValueInEffect: false,
  });
  const all: OwnedColumn<T>[] = [...columns, ...COLUMNS.flatMap((c) => (c.key === "sold_on" ? [c, ...usageColumns] : [c]))];
  const sortBy = (all.find((c) => c.key === sort.key) ?? all.find((c) => c.key === "bought")!).sort;
  const sorted = (group: T[]) =>
    [...group].sort((a, b) => (sort.desc ? -1 : 1) * compareSortKeys(sortBy(a), sortBy(b)) || compareSortKeys(nameOf(a), nameOf(b)));
  return (
    <Card withBorder padding="md">
      <ScrollArea>
        <Table verticalSpacing={4} miw={sum(all.map((c) => c.w ?? 110)) + 44} layout="fixed" highlightOnHover>
          <Table.Thead>
            <Table.Tr>
              {all.map((c) => (
                <SortHeader key={c.key} label={c.label} sortKey={c.key} sort={sort} onSort={setSort} w={c.w} align={c.align} />
              ))}
              <Table.Th w={44} />
            </Table.Tr>
          </Table.Thead>
          {(Object.keys(labels) as C[]).map((category) => {
            const group = goods.filter((g) => categoryOf(g) === category);
            if (!group.length) return null;
            return (
              <Table.Tbody key={category}>
                <Table.Tr bg="var(--mantine-color-default-hover)">
                  <Table.Td colSpan={all.length}>
                    <Group gap={6} wrap="nowrap">
                      {createElement(icons[category], { size: 16 })}
                      <Text size="sm" fw={700}>
                        {labels[category]}
                      </Text>
                      <Text size="xs" c="dimmed">
                        {count(group.length)} · total {euros(sum(group.map((g) => g.net_cost_cents)))}
                      </Text>
                    </Group>
                  </Table.Td>
                  <Table.Td>
                    <ActionIcon variant="subtle" onClick={() => onAdd(category)} aria-label={`Add to ${labels[category]}`}>
                      <IconPlus size={16} />
                    </ActionIcon>
                  </Table.Td>
                </Table.Tr>
                {sorted(group).map((g) => (
                  <Table.Tr key={g.id} opacity={g.sold ? 0.6 : 1}>
                    {all.map((c) => (
                      <Table.Td key={c.key} ta={c.align}>
                        {c.cell(g)}
                      </Table.Td>
                    ))}
                    <Table.Td>
                      <ActionIcon variant="subtle" onClick={() => onEdit(g)} aria-label={`Edit ${nameOf(g)}`}>
                        <IconEdit size={16} />
                      </ActionIcon>
                    </Table.Td>
                  </Table.Tr>
                ))}
              </Table.Tbody>
            );
          })}
        </Table>
      </ScrollArea>
    </Card>
  );
}

/** The bought / sold / note part of a dialog: its inputs, the values to save, and whether they can be saved. */
export function useOwnedFields(goods?: Owned) {
  const [buyDate, setBuyDate] = useState<string | null>(goods ? goods.buy_date : todayIso());
  const [buyPrice, setBuyPrice] = useState<number | null>(goods?.buy_price_cents ?? null);
  const [sellDate, setSellDate] = useState<string | null>(goods?.sell_date ?? null);
  const [sellPrice, setSellPrice] = useState<number | null>(goods?.sell_price_cents ?? null);
  const [notes, setNotes] = useState(goods?.notes ?? "");
  const datesWrong = Boolean(buyDate && sellDate && sellDate < buyDate);
  return {
    valid: buyPrice !== null && !datesWrong,
    values: () => ({
      buy_date: buyDate,
      buy_price_cents: buyPrice!,
      sell_date: sellDate,
      sell_price_cents: sellPrice,
      notes: notes.trim() || null,
    }),
    fields: (
      <>
        <Group grow align="flex-start">
          <DateField label="Bought on" placeholder="Unknown" value={buyDate} onChange={setBuyDate} clearable />
          <MoneyInput label="Price" value={buyPrice} onChange={setBuyPrice} required />
        </Group>
        <Group grow align="flex-start">
          <DateField
            label="Sold on"
            placeholder="Not sold"
            value={sellDate}
            onChange={setSellDate}
            clearable
            error={datesWrong ? "Before the buy date" : null}
          />
          <MoneyInput label="Sold for" value={sellPrice} onChange={setSellPrice} />
        </Group>
        <Textarea label="Note" value={notes} onChange={(e) => setNotes(e.currentTarget.value)} autosize minRows={2} />
      </>
    ),
  };
}

/** Save, and Delete when editing (`name` set). */
export function OwnedDialogButtons({
  name,
  onDelete,
  onSave,
  saving,
  disabled,
}: {
  name?: string;
  onDelete: () => void;
  onSave: () => void;
  saving: boolean;
  disabled: boolean;
}) {
  return (
    <Group justify={name ? "space-between" : "flex-end"}>
      {name && (
        <Button
          variant="subtle"
          color="red"
          leftSection={<IconTrash size={16} />}
          onClick={() => confirmDelete(`Delete ${name}?`, "It is removed for good.", onDelete)}
        >
          Delete
        </Button>
      )}
      <Button onClick={onSave} loading={saving} disabled={disabled}>
        Save
      </Button>
    </Group>
  );
}
