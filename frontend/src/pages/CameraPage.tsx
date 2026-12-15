import { Button, Stack } from "@mantine/core";
import { IconPlus } from "@tabler/icons-react";
import { useState } from "react";
import { useCameraGear } from "@/api/queries";
import type { CameraGear, CameraGearCategory } from "@/api/types";
import { CAMERA_GEAR_ICON, CameraGearModal } from "@/components/CameraModals";
import { Empty, PageHeader, QueryView } from "@/components/common";
import { OwnedTable, OwnedTotals, textColumn, type OwnedColumn } from "@/components/OwnedGoods";
import { CAMERA_GEAR_CATEGORY } from "@/lib/labels";

const CATEGORIES = Object.keys(CAMERA_GEAR_CATEGORY) as CameraGearCategory[];

const COLUMNS: OwnedColumn<CameraGear>[] = [
  textColumn("name", "Name", (g) => g.name),
  textColumn("manufacturer", "Manufacturer", (g) => g.manufacturer, 115),
];

export function CameraPage() {
  const gear = useCameraGear();
  const [dialog, setDialog] = useState<{ gear?: CameraGear; category?: CameraGearCategory } | null>(null);
  return (
    <Stack>
      <PageHeader title="Camera">
        <Button leftSection={<IconPlus size={16} />} onClick={() => setDialog({})}>
          Add gear
        </Button>
      </PageHeader>
      <QueryView query={gear}>
        {(data) =>
          data.length ? (
            <>
              <OwnedTotals
                title="All camera gear"
                goods={data}
                groups={CATEGORIES.filter((c) => c !== "other").map((c) => ({
                  label: CAMERA_GEAR_CATEGORY[c],
                  goods: data.filter((g) => g.category === c),
                }))}
              />
              <OwnedTable
                goods={data}
                categoryOf={(g) => g.category}
                labels={CAMERA_GEAR_CATEGORY}
                icons={CAMERA_GEAR_ICON}
                nameOf={(g) => g.name}
                columns={COLUMNS}
                sortKey="camera-gear-sort"
                onAdd={(category) => setDialog({ category })}
                onEdit={(g) => setDialog({ gear: g })}
              />
            </>
          ) : (
            <Empty>No camera gear yet. Add bodies, lenses, adapters and more with “Add gear”.</Empty>
          )
        }
      </QueryView>
      {dialog && <CameraGearModal gear={dialog.gear} category={dialog.category} onClose={() => setDialog(null)} />}
    </Stack>
  );
}
