/** Dialog for camera gear: bodies, lenses, adapters and other gear. */
import { Autocomplete, Group, Modal, Stack, TextInput } from "@mantine/core";
import { IconAperture, IconCamera, IconCirclesRelation, IconDots } from "@tabler/icons-react";
import { useState } from "react";
import { api, unwrap } from "@/api/client";
import { useApiMutation, useCameraGear } from "@/api/queries";
import type { CameraGear, CameraGearCategory } from "@/api/types";
import { IconSelect, type IconComponent } from "./inputs";
import { OwnedDialogButtons, useOwnedFields } from "./OwnedGoods";

export const CAMERA_GEAR_ICON: Record<CameraGearCategory, IconComponent> = {
  body: IconCamera,
  lens: IconAperture,
  adapter: IconCirclesRelation,
  other: IconDots,
};

const SINGULAR: Record<CameraGearCategory, string> = { body: "Camera body", lens: "Lens", adapter: "Adapter", other: "Other" };

/** New or edit gear: name, category, manufacturer, bought / sold (date and price), notes. */
export function CameraGearModal({
  gear,
  category: initialCategory,
  onClose,
}: {
  gear?: CameraGear;
  category?: CameraGearCategory;
  onClose: () => void;
}) {
  const all = useCameraGear();
  const [name, setName] = useState(gear?.name ?? "");
  const [category, setCategory] = useState<CameraGearCategory | null>(gear?.category ?? initialCategory ?? null);
  const [manufacturer, setManufacturer] = useState(gear?.manufacturer ?? "");
  const owned = useOwnedFields(gear);
  // manufacturers used so far, to pick from
  const manufacturers = [...new Set((all.data ?? []).map((g) => g.manufacturer).filter((m) => m !== null))].sort();
  const save = useApiMutation(
    () => {
      const body = { name: name.trim(), category: category!, manufacturer: manufacturer.trim() || null, ...owned.values() };
      return gear
        ? unwrap(api.PATCH("/api/v1/camera/gear/{gear_id}", { params: { path: { gear_id: gear.id } }, body }))
        : unwrap(api.POST("/api/v1/camera/gear", { body }));
    },
    { success: (g) => `${g.name} saved`, onSuccess: onClose },
  );
  const remove = useApiMutation(
    () => unwrap(api.DELETE("/api/v1/camera/gear/{gear_id}", { params: { path: { gear_id: gear!.id } } })),
    { success: "Gear deleted", onSuccess: onClose },
  );
  return (
    <Modal opened onClose={onClose} title={gear ? `Edit ${gear.name}` : "Add camera gear"}>
      <Stack>
        <Group grow align="flex-start">
          <TextInput label="Name" placeholder="e.g. X-T5" value={name} onChange={(e) => setName(e.currentTarget.value)} required data-autofocus />
          <IconSelect label="Category" labels={SINGULAR} icons={CAMERA_GEAR_ICON} value={category} onChange={setCategory} />
        </Group>
        <Autocomplete label="Manufacturer" placeholder="e.g. Fujifilm" data={manufacturers} value={manufacturer} onChange={setManufacturer} />
        {owned.fields}
        <OwnedDialogButtons
          name={gear?.name}
          onDelete={() => remove.mutate(undefined)}
          onSave={() => save.mutate(undefined)}
          saving={save.isPending}
          disabled={!name.trim() || !category || !owned.valid}
        />
      </Stack>
    </Modal>
  );
}
