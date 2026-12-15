/** Dialog for mobile devices: phones, tablets and laptops. */
import { Autocomplete, Group, Modal, Stack, TextInput } from "@mantine/core";
import { IconDeviceLaptop, IconDeviceMobile, IconDeviceTablet } from "@tabler/icons-react";
import { useState } from "react";
import { api, unwrap } from "@/api/client";
import { useApiMutation, useMobileDevices } from "@/api/queries";
import type { MobileDevice, MobileDeviceCategory } from "@/api/types";
import { deviceName, parseDevice } from "@/lib/devices";
import { DateField, IconSelect, type IconComponent } from "./inputs";
import { OwnedDialogButtons, useOwnedFields } from "./OwnedGoods";

export const MOBILE_DEVICE_ICON: Record<MobileDeviceCategory, IconComponent> = {
  phone: IconDeviceMobile,
  tablet: IconDeviceTablet,
  laptop: IconDeviceLaptop,
};

const SINGULAR: Record<MobileDeviceCategory, string> = { phone: "Phone", tablet: "Tablet", laptop: "Laptop" };

/** New or edit device. For a new one, manufacturer, model and type are read from the "Device" field; what the user
 * fills in by hand (kept in the states below, null = not touched) wins over that. */
export function MobileDeviceModal({
  device,
  category: initialCategory,
  onClose,
}: {
  device?: MobileDevice;
  category?: MobileDeviceCategory;
  onClose: () => void;
}) {
  const all = useMobileDevices();
  const manufacturers = [...new Set((all.data ?? []).map((d) => d.manufacturer).filter((m) => m !== null))].sort();
  const [input, setInput] = useState("");
  const [ownManufacturer, setManufacturer] = useState<string | null>(device ? (device.manufacturer ?? "") : null);
  const [ownModel, setModel] = useState<string | null>(device?.model ?? null);
  const [ownCategory, setCategory] = useState<MobileDeviceCategory | null>(device?.category ?? initialCategory ?? null);
  const [releaseDate, setReleaseDate] = useState<string | null>(device?.release_date ?? null);
  const owned = useOwnedFields(device);

  const parsed = parseDevice(input, manufacturers);
  const manufacturer = ownManufacturer ?? parsed.manufacturer ?? "";
  const model = ownModel ?? parsed.model;
  const category = ownCategory ?? parsed.category;
  const save = useApiMutation(
    () => {
      const body = {
        category: category!,
        manufacturer: manufacturer.trim() || null,
        model: model.trim(),
        release_date: releaseDate,
        ...owned.values(),
      };
      return device
        ? unwrap(api.PATCH("/api/v1/mobile/devices/{device_id}", { params: { path: { device_id: device.id } }, body }))
        : unwrap(api.POST("/api/v1/mobile/devices", { body }));
    },
    { success: (d) => `${deviceName(d)} saved`, onSuccess: onClose },
  );
  const remove = useApiMutation(
    () => unwrap(api.DELETE("/api/v1/mobile/devices/{device_id}", { params: { path: { device_id: device!.id } } })),
    { success: "Device deleted", onSuccess: onClose },
  );
  return (
    <Modal opened onClose={onClose} title={device ? `Edit ${deviceName(device)}` : "Add mobile device"}>
      <Stack>
        {!device && (
          <TextInput
            label="Device"
            description="Fills in manufacturer, model and type if they're recognized."
            placeholder="e.g. Apple iPhone 15 Pro"
            value={input}
            onChange={(e) => setInput(e.currentTarget.value)}
            data-autofocus
          />
        )}
        <Group grow align="flex-start">
          <Autocomplete label="Manufacturer" data={manufacturers} value={manufacturer} onChange={setManufacturer} />
          <TextInput label="Model" value={model} onChange={(e) => setModel(e.currentTarget.value)} required />
        </Group>
        <Group grow align="flex-start">
          <IconSelect label="Type" labels={SINGULAR} icons={MOBILE_DEVICE_ICON} value={category} onChange={setCategory} />
          <DateField label="Released on" placeholder="Unknown" value={releaseDate} onChange={setReleaseDate} clearable />
        </Group>
        {owned.fields}
        <OwnedDialogButtons
          name={device && deviceName(device)}
          onDelete={() => remove.mutate(undefined)}
          onSave={() => save.mutate(undefined)}
          saving={save.isPending}
          disabled={!model.trim() || !category || !owned.valid}
        />
      </Stack>
    </Modal>
  );
}
