/** Mobile devices: their names, and reading manufacturer, model and type out of what's typed ("galaxy s24" → Samsung,
 * "Galaxy S24", phone). Works offline from the lists below; anything it doesn't know is left for the user to fill in. */
import type { MobileDeviceCategory } from "@/api/types";

/** Manufacturers, with the type of device when they mostly make one. */
const MANUFACTURERS: Record<string, MobileDeviceCategory | null> = {
  Acer: "laptop",
  Amazon: "tablet",
  Apple: null,
  Asus: null,
  BlackBerry: "phone",
  Dell: "laptop",
  Fairphone: "phone",
  Framework: "laptop",
  Fujitsu: "laptop",
  Gigabyte: "laptop",
  Google: "phone",
  Honor: "phone",
  HP: "laptop",
  HTC: "phone",
  Huawei: null,
  Lenovo: null,
  LG: null,
  Medion: "laptop",
  Microsoft: null,
  Motorola: "phone",
  MSI: "laptop",
  Nokia: "phone",
  Nothing: "phone",
  OnePlus: "phone",
  Oppo: "phone",
  Razer: "laptop",
  Realme: "phone",
  Samsung: null,
  Sony: null,
  Toshiba: "laptop",
  Tuxedo: "laptop",
  Vivo: "phone",
  Xiaomi: "phone",
  ZTE: "phone",
};

/** Product lines that give away the manufacturer, as they are written. */
const PRODUCT_LINES: Record<string, string[]> = {
  Acer: ["Aspire", "Swift", "Predator", "Nitro", "TravelMate"],
  Amazon: ["Kindle", "Fire HD"],
  Apple: ["iPhone", "iPad", "MacBook", "PowerBook", "iBook"],
  Asus: ["ROG", "ZenBook", "VivoBook", "Zenfone", "ExpertBook"],
  Dell: ["XPS", "Latitude", "Inspiron", "Alienware", "Vostro"],
  Google: ["Pixel", "Nexus", "Pixelbook"],
  HP: ["EliteBook", "ProBook", "Spectre", "Pavilion", "Envy", "Omen", "ZBook"],
  Huawei: ["MateBook", "MatePad", "MediaPad"],
  Lenovo: ["ThinkPad", "IdeaPad", "ThinkBook", "Yoga", "Legion"],
  Microsoft: ["Surface"],
  Motorola: ["Moto", "Razr"],
  OnePlus: ["Nord"],
  Razer: ["Blade"],
  Samsung: ["Galaxy"],
  Sony: ["Xperia", "Vaio"],
  Xiaomi: ["Redmi", "Poco"],
};

const TABLET = /\b(ipad|tab|tablet|pad|matepad|mediapad|kindle|fire hd|surface (pro|go)|nexus (7|9|10))\b/i;
const PHONE = /\b(iphone|phone|smartphone|galaxy (s|a|m|j|z|note|fold|flip|xcover)\s?\w*|pixel|nexus|redmi|poco|xperia|moto|razr|nord|zenfone)\b/i;
const LAPTOP =
  /\b(laptop|notebook|\w*book|thinkpad|ideapad|yoga|legion|xps|latitude|inspiron|alienware|vostro|rog|vaio|aspire|swift|predator|nitro|travelmate|blade|spectre|pavilion|envy|omen)\b/i;

const startsWithWord = (text: string, word: string) =>
  text.toLowerCase().startsWith(word.toLowerCase()) && !/^\w/.test(text.slice(word.length));

export interface ParsedDevice {
  manufacturer: string | null;
  model: string;
  category: MobileDeviceCategory | null;
}

/** Manufacturer, model and type of a typed device. `known`: manufacturers the user has entered before. */
export function parseDevice(input: string, known: string[] = []): ParsedDevice {
  const text = input.trim().replace(/\s+/g, " ");
  let manufacturer = [...Object.keys(MANUFACTURERS), ...known].find((m) => startsWithWord(text, m)) ?? null;
  let model = text;
  if (manufacturer) {
    const rest = text.slice(manufacturer.length).trim();
    // "Fairphone 5" and "OnePlus 12" are the models' names, not "5" and "12"
    model = /^\d/.test(rest) ? `${manufacturer} ${rest}` : rest;
  }
  for (const [maker, lines] of Object.entries(PRODUCT_LINES)) {
    const line = lines.find((l) => startsWithWord(model, l));
    if (!line || (manufacturer && manufacturer !== maker)) continue;
    manufacturer = maker;
    model = line + model.slice(line.length);
    break;
  }
  const category = TABLET.test(model)
    ? "tablet"
    : PHONE.test(model)
      ? "phone"
      : LAPTOP.test(model)
        ? "laptop"
        : ((manufacturer && MANUFACTURERS[manufacturer]) ?? null);
  return { manufacturer, model, category: category || null };
}

/** "Apple iPhone 15"; the manufacturer isn't repeated for models named after it ("Fairphone 5"). */
export const deviceName = (d: { manufacturer: string | null; model: string }): string =>
  !d.manufacturer || startsWithWord(d.model, d.manufacturer) ? d.model : `${d.manufacturer} ${d.model}`;
