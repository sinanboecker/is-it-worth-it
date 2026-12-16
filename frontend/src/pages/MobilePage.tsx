import { Button, Stack } from "@mantine/core";
import { IconPlus } from "@tabler/icons-react";
import { useState } from "react";
import { useMobileDevices } from "@/api/queries";
import type { MobileDevice, MobileDeviceCategory } from "@/api/types";
import { Empty, PageHeader, QueryView } from "@/components/common";
import { MOBILE_DEVICE_ICON, MobileDeviceModal } from "@/components/MobileModals";
import { OwnedTable, OwnedTotals, textColumn, type OwnedColumn } from "@/components/OwnedGoods";
import { deviceName } from "@/lib/devices";
import { day, perDay, years } from "@/lib/format";
import { MOBILE_DEVICE_CATEGORY } from "@/lib/labels";

const CATEGORIES = Object.keys(MOBILE_DEVICE_CATEGORY) as MobileDeviceCategory[];

const COLUMNS: OwnedColumn<MobileDevice>[] = [
  textColumn("manufacturer", "Manufacturer", (d) => d.manufacturer, 115),
  textColumn("model", "Model", (d) => d.model),
  { key: "released", label: "Released", w: 100, sort: (d) => d.release_date ?? "", cell: (d) => day(d.release_date) },
];

/** From the buy date until the sell date, or today; the price per day is what it cost minus what it sold for. */
const USAGE_COLUMNS: OwnedColumn<MobileDevice>[] = [
  { key: "days", label: "Days", w: 75, align: "right", sort: (d) => d.used_days ?? -1, cell: (d) => d.used_days ?? "–" },
  { key: "years", label: "Years", w: 95, align: "right", sort: (d) => d.used_days ?? -1, cell: (d) => years(d.used_years) },
  {
    key: "per_day",
    label: "Per day",
    w: 100,
    align: "right",
    sort: (d) => d.cost_per_day_cents ?? Number.NEGATIVE_INFINITY, // can be below 0: sold for more than it cost
    cell: (d) => perDay(d.cost_per_day_cents),
  },
];

export function MobilePage() {
  const devices = useMobileDevices();
  const [dialog, setDialog] = useState<{ device?: MobileDevice; category?: MobileDeviceCategory } | null>(null);
  return (
    <Stack>
      <PageHeader title="Mobile">
        <Button leftSection={<IconPlus size={16} />} onClick={() => setDialog({})}>
          Add device
        </Button>
      </PageHeader>
      <QueryView query={devices}>
        {(data) =>
          data.length ? (
            <>
              <OwnedTotals
                title="All mobile devices"
                goods={data}
                groups={CATEGORIES.map((c) => ({ label: MOBILE_DEVICE_CATEGORY[c], goods: data.filter((d) => d.category === c) }))}
              />
              <OwnedTable
                goods={data}
                categoryOf={(d) => d.category}
                labels={MOBILE_DEVICE_CATEGORY}
                icons={MOBILE_DEVICE_ICON}
                nameOf={deviceName}
                columns={COLUMNS}
                usageColumns={USAGE_COLUMNS}
                sortKey="mobile-devices-sort"
                onAdd={(category) => setDialog({ category })}
                onEdit={(device) => setDialog({ device })}
              />
            </>
          ) : (
            <Empty>No mobile devices yet. Add phones, tablets and laptops with “Add device”.</Empty>
          )
        }
      </QueryView>
      {dialog && <MobileDeviceModal device={dialog.device} category={dialog.category} onClose={() => setDialog(null)} />}
    </Stack>
  );
}
