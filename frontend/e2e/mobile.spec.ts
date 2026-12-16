import { expect, test } from "@playwright/test";
import { fillMoney } from "./helpers";

test("add a phone by its name and a laptop by hand, sell the phone", async ({ page }) => {
  const id = Date.now();
  await page.goto("/dashboard");
  await page.getByRole("navigation").getByRole("link", { name: "Mobile" }).click();
  await page.getByRole("button", { name: "Add device" }).click();
  let dialog = page.getByRole("dialog");
  await dialog.getByRole("textbox", { name: "Device" }).fill(`iphone 15 ${id}`);
  await expect(dialog.getByRole("textbox", { name: "Manufacturer" })).toHaveValue("Apple"); // recognized
  await expect(dialog.getByRole("textbox", { name: "Model" })).toHaveValue(`iPhone 15 ${id}`);
  await expect(dialog.getByRole("textbox", { name: "Type" })).toHaveValue("Phone");
  await dialog.getByRole("textbox", { name: "Released on" }).fill("22.09.2023");
  await dialog.getByRole("textbox", { name: "Bought on" }).fill("01.10.2023");
  await fillMoney(page, "Price", "900");
  await dialog.getByRole("button", { name: "Save" }).click();
  await expect(page.getByText(`Apple iPhone 15 ${id} saved`)).toBeVisible();

  const phone = page.getByRole("row", { name: new RegExp(`iPhone 15 ${id}`) });
  await expect(phone).toContainText("22.09.2023");
  await phone.getByRole("button", { name: /^Edit/ }).click();
  dialog = page.getByRole("dialog");
  await dialog.getByRole("textbox", { name: "Sold on" }).fill("01.10.2025");
  await fillMoney(page, "Sold for", "400");
  await dialog.getByRole("button", { name: "Save" }).click();
  await expect(phone).toContainText("500,00 €"); // total: 900 − 400
  await expect(phone).toContainText("731"); // days from 01.10.2023 to 01.10.2025 (2024 is a leap year)
  await expect(phone).toContainText("2 years");
  await expect(phone).toContainText("0,68 €/day"); // 500 € over 731 days

  // what's filled in by hand stays when the device's name changes
  await page.getByRole("button", { name: "Add device" }).click();
  dialog = page.getByRole("dialog");
  await dialog.getByRole("textbox", { name: "Device" }).fill("Mystery");
  await dialog.getByRole("textbox", { name: "Manufacturer" }).fill("Schenker");
  await dialog.getByRole("textbox", { name: "Type" }).click();
  await page.getByRole("option", { name: "Laptop" }).click();
  await dialog.getByRole("textbox", { name: "Device" }).fill(`Mystery ${id}`);
  await expect(dialog.getByRole("textbox", { name: "Manufacturer" })).toHaveValue("Schenker");
  await fillMoney(page, "Price", "1200");
  await dialog.getByRole("button", { name: "Save" }).click();
  await expect(page.getByRole("row", { name: new RegExp(`Schenker Mystery ${id}`) })).toContainText("1.200,00 €");
  await expect(page.getByRole("row", { name: /^Laptops/ })).toBeVisible();
});
