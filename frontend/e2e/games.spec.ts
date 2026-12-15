import { expect, test } from "@playwright/test";
import pkg from "../package.json" with { type: "json" };
import { fillMoney, pickSegment, setup } from "./helpers";

test("add a game, log hours, finish it, see it in the journal", async ({ page, request }) => {
  const { category, device } = await setup(request);
  const name = `Zelda ${category.id}`;

  await page.goto(`/categories/${category.id}`);
  await page.getByRole("button", { name: "Game", exact: true }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByLabel("Name").fill(name);
  await fillMoney(page, "Buy price", "59,99");
  await dialog.getByRole("button", { name: "Add" }).click();
  await expect(page.getByText(`${name} added`)).toBeVisible();

  // the new game is in the table with its cost
  const row = page.getByRole("row", { name: new RegExp(name) });
  await expect(row).toContainText("59,99 €");
  await row.click();
  await expect(page.getByRole("heading", { name })).toBeVisible();

  // + hours (device pre-selected: the category's default device)
  await page.getByRole("button", { name: "Hours", exact: true }).click();
  await page.getByRole("dialog").getByLabel("Hours played").fill("20");
  await page.getByRole("dialog").getByRole("button", { name: "Add" }).click();
  // backlog game with hours → offer to switch to "Currently playing"
  await page.getByRole("button", { name: "Yes" }).click();
  await expect(page.getByText("20 h", { exact: true }).first()).toBeVisible();
  await expect(page.getByText("Currently playing").first()).toBeVisible();

  // cost per hour: 59,99 € / 20 h
  await expect(page.getByText("3,00 €/h").first()).toBeVisible();

  // finished, with a review and a rating for the game
  await page.getByRole("button", { name: "Finished", exact: true }).click();
  await page.getByRole("dialog").getByLabel("Review").fill("Great game");
  await page.getByRole("dialog").getByRole("button", { name: "Save" }).click();
  await expect(page.getByText(`${name} finished 🎉`)).toBeVisible();
  await expect(page.getByText("Great game")).toBeVisible();

  await page.getByRole("link", { name: "Journal" }).click();
  await expect(page.getByText(name).first()).toBeVisible();
  // the device it was finished on (the one it was played on last)
  await expect(page.locator(".mantine-Card-root", { hasText: name }).first()).toContainText(device.name);
  // totals of all finished games instead of the calendar, the game's category among them
  const totals = page.locator(".mantine-Card-root", { hasText: "All finished games" });
  await expect(totals.getByText("Games finished")).toBeVisible();
  await expect(totals.getByText(category.name)).toBeVisible();
  // the lists can be folded away (remembered in the browser)
  await totals.getByRole("button", { name: "Hide details" }).click();
  await expect(totals.getByText(category.name)).toBeHidden();
  await page.reload();
  await expect(totals.getByText("Games finished")).toBeVisible();
  await expect(totals.getByText(category.name)).toBeHidden();
  await totals.getByRole("button", { name: "Categories & ratings" }).click();
  await expect(totals.getByText(category.name)).toBeVisible();
});

test("add a second copy and sell the first one", async ({ page, request }) => {
  const { category } = await setup(request);
  const game = await (
    await request.post("/api/v1/items", {
      data: {
        category_id: category.id,
        kind: "game",
        name: `Mario ${category.id}`,
        first_copy: { buy_date: "2020-01-01", buy_price_cents: 6000, format: "physical" },
      },
    })
  ).json();

  await page.goto(`/items/${game.id}`);
  await page.getByRole("button", { name: "Add copy" }).click();
  await fillMoney(page, "Buy price", "20");
  await page.getByRole("dialog").getByRole("button", { name: "Save" }).click();
  await expect(page.getByText("Copies (2 owned)")).toBeVisible();

  await page.getByRole("button", { name: "Edit copy" }).first().click();
  await fillMoney(page, "Sold for", "30");
  await page.getByRole("dialog").getByRole("button", { name: "Save" }).click();
  await expect(page.getByText("Copies (1 owned, 1 sold)")).toBeVisible();
  // net cost: 60 + 20 − 30
  await expect(page.getByText("50,00 €").first()).toBeVisible();
});

test("all pages load without errors", async ({ page }) => {
  const errors: string[] = [];
  page.on("pageerror", (e) => errors.push(e.message));
  for (const url of ["/", "/dashboard", "/now-playing", "/journal", "/favorites", "/wishlist", "/backlog", "/bundles", "/pc", "/stats", "/settings"]) {
    await page.goto(url);
    await expect(page.getByRole("heading", { level: 2 }).first()).toBeVisible();
  }
  expect(errors).toEqual([]);
});

test("mark a game as favorite and find it on the favorites page", async ({ page, request }) => {
  const { category } = await setup(request);
  const name = `Favorite ${category.id}`;
  const game = await (
    await request.post("/api/v1/items", {
      data: { category_id: category.id, kind: "game", name, first_copy: { buy_date: "2024-01-01", buy_price_cents: 1000 } },
    })
  ).json();

  await request.patch(`/api/v1/items/${game.id}`, { data: { release_date: "2017-03-03" } });
  await page.goto(`/items/${game.id}`);
  await page.getByRole("button", { name: "Add to favorites" }).click();
  await expect(page.getByText(`${name} is a favorite ❤`)).toBeVisible();
  await expect(page.getByRole("button", { name: "Remove from favorites" })).toBeVisible();

  await page.getByRole("link", { name: "Favorites" }).click();
  await expect(page.getByRole("heading", { name: "Favorites" })).toBeVisible();
  await expect(page.getByText(name, { exact: true })).toBeVisible();

  // the list shows the release year, and stays the view after a reload
  await pickSegment(page, "List");
  await expect(page.getByRole("columnheader", { name: "Released" })).toBeVisible();
  await expect(page.getByRole("row", { name: new RegExp(name) })).toContainText("2017");
  await page.reload();
  await expect(page.getByRole("radio", { name: "List", exact: true })).toBeChecked();
  await expect(page.getByRole("columnheader", { name: "Released" })).toBeVisible();
  await pickSegment(page, "Grid");

  await page.getByText(name, { exact: true }).click();
  await page.getByRole("button", { name: "Remove from favorites" }).click();
  await page.getByRole("link", { name: "Favorites" }).click();
  await expect(page.getByText(name, { exact: true })).toHaveCount(0);
});

test("the last sort is remembered and used by all lists", async ({ page, request }) => {
  const { category } = await setup(request);
  for (const [name, price] of [["Cheap", 500], ["Pricey", 6000]] as const) {
    await request.post("/api/v1/items", {
      data: { category_id: category.id, kind: "game", name: `${name} ${category.id}`, first_copy: { buy_date: "2024-01-01", buy_price_cents: price } },
    });
  }
  await request.post("/api/v1/items", { data: { category_id: category.id, kind: "game", name: `Wish ${category.id}` } });
  const firstGame = () => page.getByRole("row").nth(1);

  await page.goto(`/categories/${category.id}`);
  await expect(page.getByRole("columnheader", { name: "Name" })).toHaveAttribute("aria-sort", "ascending");
  await page.getByRole("button", { name: "Cost", exact: true }).click();
  await page.getByRole("button", { name: "Cost", exact: true }).click();
  const cost = page.getByRole("columnheader", { name: "Cost" });
  await expect(cost).toHaveAttribute("aria-sort", "descending");
  await expect(page.getByRole("columnheader", { name: "Name" })).not.toHaveAttribute("aria-sort");
  await expect(firstGame()).toContainText(`Pricey ${category.id}`);

  await page.reload();
  await expect(cost).toHaveAttribute("aria-sort", "descending");
  await expect(firstGame()).toContainText(`Pricey ${category.id}`);

  await page.goto("/backlog"); // another list with a cost column sorts the same way
  await expect(page.getByRole("columnheader", { name: "Cost" })).toHaveAttribute("aria-sort", "descending");
  await page.goto("/wishlist"); // no cost column: the wishlist's own default
  await expect(page.getByRole("columnheader", { name: "Name" })).toHaveAttribute("aria-sort", "ascending");
});

test("add a category from the sidebar", async ({ page }) => {
  const name = `PlayStation ${Date.now()}`;
  await page.goto("/");
  await page.getByRole("navigation").getByRole("button", { name: "New category" }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByLabel("Name").fill(name);
  await dialog.getByRole("button", { name: "Save" }).click();
  await expect(page.getByText("Category saved")).toBeVisible();

  // opens the new category and lists it in the sidebar
  await expect(page).toHaveURL(/\/categories\/\d+$/);
  await expect(page.getByRole("heading", { name })).toBeVisible();
  await expect(page.getByRole("navigation").getByRole("link", { name })).toBeVisible();
});

test("search from the header and open the result", async ({ page, request }) => {
  const { category } = await setup(request);
  const name = `Metroid Dread ${category.id}`;
  await request.post("/api/v1/items", {
    data: { category_id: category.id, kind: "game", name, first_copy: { buy_date: "2024-01-01", buy_price_cents: 3999 } },
  });

  await page.goto("/");
  await page.keyboard.press("ControlOrMeta+k");
  const search = page.getByRole("banner").getByRole("textbox", { name: "Search" });
  await expect(search).toBeFocused();
  await search.fill(`dread ${category.id}`);
  const option = page.getByRole("option", { name: new RegExp(name) });
  await expect(option).toContainText(category.name);
  await option.click();

  await expect(page.getByRole("heading", { name })).toBeVisible();
  await expect(search).toHaveValue("");

  await search.fill("no such game xyz");
  await expect(page.getByText("Nothing found")).toBeVisible();
});

test("quick-add a game from the header", async ({ page, request }) => {
  const { category } = await setup(request);
  const header = page.getByRole("banner");

  // from the dashboard: pick the category in the dialog
  await page.goto("/");
  await header.getByRole("button", { name: "Add game" }).click();
  let dialog = page.getByRole("dialog");
  await dialog.getByRole("textbox", { name: "Category" }).click();
  await page.getByRole("option", { name: category.name, exact: true }).click();
  await dialog.getByLabel("Name").fill(`Kirby ${category.id}`);
  await fillMoney(page, "Buy price", "49,99");
  await dialog.getByRole("button", { name: "Add" }).click();
  await expect(page.getByRole("heading", { name: `Kirby ${category.id}` })).toBeVisible();

  // from a category page: that category is preselected
  await page.goto(`/categories/${category.id}`);
  await header.getByRole("button", { name: "Add game" }).click();
  dialog = page.getByRole("dialog");
  await expect(dialog.getByRole("textbox", { name: "Category" })).toHaveValue(category.name);
});

test("the start page is the dashboard", async ({ page }) => {
  await page.goto("/");
  await expect(page).toHaveURL(/\/dashboard$/);
  await expect(page.getByRole("heading", { name: "Dashboard" })).toBeVisible();
});

test("settings show the version and the repository link", async ({ page }) => {
  const { version } = pkg;
  await page.goto("/settings");
  const about = page.getByRole("heading", { name: "About" }).locator("..");
  await expect(about.getByRole("link", { name: version, exact: true })).toHaveAttribute(
    "href",
    `https://github.com/sinanboecker/is-it-worth-it/tree/v${version}`,
  );
  await expect(about.getByRole("link", { name: /github\.com\/sinanboecker\/is-it-worth-it/ })).toHaveAttribute(
    "href",
    "https://github.com/sinanboecker/is-it-worth-it",
  );
});

test("typed dates are read as day.month.year", async ({ page, request }) => {
  const { category } = await setup(request);
  await page.goto(`/categories/${category.id}`);
  await page.getByRole("button", { name: "Game", exact: true }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByLabel("Name").fill(`Date ${category.id}`);
  const date = dialog.getByRole("textbox", { name: "Bought on" });
  await date.fill("05.03.2024");
  await date.press("Tab");
  await expect(date).toHaveValue("05.03.2024");
  // a short date, then a click on the day it shows in the calendar: the date stays
  await date.click();
  await date.fill("13.1.22");
  await page.locator("[data-selected]").first().click();
  await date.press("Tab"); // the text is written out in full when leaving the field
  await expect(date).toHaveValue("13.01.2022");
  await date.click();
  await date.fill("5.3.24");
  await date.press("Tab");
  await expect(date).toHaveValue("05.03.2024");
  await fillMoney(page, "Buy price", "10");
  await dialog.getByRole("button", { name: "Add" }).click();
  await expect(page.getByText(`Date ${category.id} added`)).toBeVisible();

  const [game] = await (await request.get(`/api/v1/items?q=Date ${category.id}`)).json();
  const detail = await (await request.get(`/api/v1/items/${game.id}`)).json();
  expect(detail.copies[0].buy_date).toBe("2024-03-05");
});

test("pick a category icon in the category dialog", async ({ page, request }) => {
  const name = `Konsole ${Date.now()}`;
  await page.goto("/dashboard");
  await page.getByRole("navigation").getByRole("button", { name: "New category" }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByLabel("Name").fill(name);
  await expect(dialog.getByRole("radio", { name: "Folder" })).toBeChecked();
  await dialog.getByRole("radio", { name: "PlayStation", exact: true }).click();
  await expect(dialog.getByRole("radio", { name: "PlayStation", exact: true })).toBeChecked();
  await dialog.getByRole("button", { name: "Save" }).click();
  await expect(page.getByText("Category saved")).toBeVisible();

  const categories = await (await request.get("/api/v1/categories")).json();
  expect(categories.find((c: { name: string }) => c.name === name).icon).toBe("playstation");
});

test("rate a game and mark it as favorite right in the games list", async ({ page, request }) => {
  const { category } = await setup(request);
  const name = `Unrated ${category.id}`;
  const game = await (
    await request.post("/api/v1/items", {
      data: { category_id: category.id, kind: "game", name, first_copy: { buy_date: "2024-01-01", buy_price_cents: 1000 } },
    })
  ).json();

  await page.goto(`/categories/${category.id}`);
  const row = page.getByRole("row", { name: new RegExp(name) });
  const rating = row.getByRole("cell").nth(2); // name, status, rating
  await expect(rating).toHaveText("–"); // no rating yet
  await rating.hover(); // the stars and the heart become clickable
  await pickSegment(row, "4"); // the fourth star
  await row.getByRole("button", { name: "Add to favorites" }).click();
  await expect(page).toHaveURL(new RegExp(`/categories/${category.id}$`)); // still in the list

  await expect
    .poll(async () => {
      const item = await (await request.get(`/api/v1/items/${game.id}`)).json();
      return [item.rating, item.favorite];
    })
    .toEqual([4, true]);
  await page.mouse.move(0, 0);
  await expect(row.getByLabel("Favorite", { exact: true })).toBeVisible(); // the filled heart, no longer hovered
});

test("tag a copy as won or traded and find it in the category's views", async ({ page, request }) => {
  const { category } = await setup(request);
  const name = `Giveaway ${category.id}`;
  await page.goto(`/categories/${category.id}`);
  await expect(page.getByRole("radio", { name: "Won", exact: true })).toHaveCount(0); // nothing won yet
  await page.getByRole("button", { name: "Game", exact: true }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByLabel("Name").fill(name);
  await fillMoney(page, "Buy price", "12");
  await dialog.getByLabel("Won (e.g. in a giveaway)").check();
  await expect(dialog.getByRole("textbox", { name: "Buy price", exact: true })).toHaveValue("0,00 €"); // won: free
  await dialog.getByRole("button", { name: "Add" }).click();
  await expect(page.getByText(`${name} added`)).toBeVisible();

  await pickSegment(page, "Won");
  const row = page.getByRole("row", { name: new RegExp(name) });
  await expect(row.getByLabel("Won", { exact: true })).toBeVisible(); // the trophy
  await expect(page.getByRole("radio", { name: "Traded", exact: true })).toHaveCount(0);

  await row.click();
  await page.getByRole("button", { name: "Edit copy" }).click();
  await page.getByRole("dialog").getByLabel("Got it in a trade").check();
  await page.getByRole("dialog").getByRole("button", { name: "Save" }).click();
  await expect(page.getByText("Copy saved")).toBeVisible();
  await expect(page.getByRole("cell", { name: /won.*traded/ })).toBeVisible(); // both badges on the copy

  await page.goto(`/categories/${category.id}`);
  await pickSegment(page, "Traded");
  await expect(page.getByRole("row", { name: new RegExp(name) })).toBeVisible();
});

test("pick a year in a category: games first bought then and their totals", async ({ page, request }) => {
  const { category, device } = await setup(request); // the device was bought in 2022
  const post = (name: string, buy_date: string, buy_price_cents: number) =>
    request.post("/api/v1/items", {
      data: { category_id: category.id, kind: "game", name, status: "backlog", first_copy: { buy_date, buy_price_cents } },
    });
  await post(`Old ${category.id}`, "2023-03-01", 2000);
  await post(`New ${category.id}`, "2025-06-01", 5000);
  await page.goto(`/categories/${category.id}`);
  const year = page.getByRole("textbox", { name: "Year" });
  await expect(year).toHaveValue("All years");
  await expect(page.getByText("games 70,00 € · hardware 300,00 €")).toBeVisible();

  await year.click();
  await expect(page.getByRole("option")).toHaveText(["All years", "2025", "2023", "2022"]);
  await page.getByRole("option", { name: "2023" }).click();
  await expect(page.getByRole("row", { name: new RegExp(`Old ${category.id}`) })).toBeVisible();
  await expect(page.getByRole("row", { name: new RegExp(`New ${category.id}`) })).toHaveCount(0);
  await expect(page.getByText("games 20,00 € · hardware 0,00 €")).toBeVisible(); // only the 2023 game

  await page.getByRole("tab", { name: "Hardware" }).click();
  await expect(page.getByRole("row", { name: new RegExp(device.name) })).toHaveCount(0); // bought in 2022
});

test("add a game with a backup copy: free, digital, no buy date, can't be sold", async ({ page, request }) => {
  const { category } = await setup(request);
  const name = `Backup ${category.id}`;
  await page.goto(`/categories/${category.id}`);
  await page.getByRole("button", { name: "Game", exact: true }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByLabel("Name").fill(name);
  await fillMoney(page, "Buy price", "12");
  await pickSegment(dialog, "Physical");
  await dialog.getByLabel("Backup copy").check();
  await expect(dialog.getByRole("textbox", { name: "Buy price", exact: true })).toHaveValue("0,00 €");
  await expect(dialog.getByRole("textbox", { name: "Buy price", exact: true })).toBeDisabled();
  await expect(dialog.getByRole("textbox", { name: "Bought on" })).toHaveValue("");
  await expect(dialog.getByRole("radio", { name: "Digital", exact: true })).toBeChecked();
  await dialog.getByRole("button", { name: "Add" }).click();
  await expect(page.getByText(`${name} added`)).toBeVisible();

  const row = page.getByRole("row", { name: new RegExp(name) });
  await expect(row.getByLabel("Backup copy")).toBeVisible();
  await row.click();
  await expect(page.getByRole("cell", { name: /Digital.*backup/ })).toBeVisible();
  await page.getByRole("button", { name: "Edit copy" }).click();
  const edit = page.getByRole("dialog");
  await expect(edit.getByLabel("Backup copy")).toBeChecked();
  await expect(edit.getByRole("textbox", { name: "Sold for" })).toHaveCount(0); // backups can't be sold
  await edit.getByLabel("Backup copy").uncheck();
  await expect(edit.getByRole("textbox", { name: "Sold for" })).toBeVisible();
});

test("the same game on two platforms is one search result with a platform switch", async ({ page, request }) => {
  const { category, device } = await setup(request);
  const other = await (await request.post("/api/v1/categories", { data: { name: `PS5 ${category.id}` } })).json();
  const name = `Tsushima ${category.id}`;
  const add = async (categoryId: number, gameName: string) =>
    (
      await request.post("/api/v1/items", {
        data: { category_id: categoryId, kind: "game", name: gameName, first_copy: { buy_date: "2024-01-01", buy_price_cents: 4000 } },
      })
    ).json();
  const played = await add(category.id, name);
  await add(other.id, `${name}™`); // ™ doesn't make it another game
  await request.post(`/api/v1/items/${played.id}/hours`, { data: { hours: 12, hardware_id: device.id } });

  await page.goto("/dashboard");
  await page.getByRole("textbox", { name: "Search" }).fill(name);
  const result = page.getByRole("option", { name: new RegExp(name) });
  await expect(result).toHaveCount(1);
  await expect(result).toContainText(`${category.name} · ${other.name}`);
  await result.click();
  await expect(page).toHaveURL(new RegExp(`/items/${played.id}$`)); // the one with hours

  const platform = page.getByRole("radiogroup", { name: "Platform" });
  await expect(platform.getByRole("radio", { name: new RegExp(category.name) })).toBeChecked();
  await pickSegment(platform, other.name);
  await expect(page.getByRole("heading", { name: `${name}™` })).toBeVisible();
  await pickSegment(page.getByRole("radiogroup", { name: "Platform" }), `${category.name} · 12 h`);
  await expect(page).toHaveURL(new RegExp(`/items/${played.id}$`));
});

test("a favorite on two platforms is one favorite with the hours of both", async ({ page, request }) => {
  const { category, device } = await setup(request);
  const other = await (await request.post("/api/v1/categories", { data: { name: `PC ${category.id}` } })).json();
  const pcDevice = await (
    await request.post("/api/v1/items", {
      data: { category_id: other.id, kind: "hardware", name: `Rig ${other.id}`, first_copy: { buy_date: "2022-01-01", buy_price_cents: 0 } },
    })
  ).json();
  const name = `Mafia ${category.id}`;
  for (const [categoryId, hardwareId, played] of [
    [category.id, device.id, 10],
    [other.id, pcDevice.id, 30],
  ]) {
    const game = await (
      await request.post("/api/v1/items", {
        data: { category_id: categoryId, kind: "game", name, first_copy: { buy_date: "2024-01-01", buy_price_cents: 4000 } },
      })
    ).json();
    await request.patch(`/api/v1/items/${game.id}`, { data: { favorite: true } });
    await request.post(`/api/v1/items/${game.id}/hours`, { data: { hours: played, hardware_id: hardwareId } });
  }

  await page.goto("/favorites");
  await pickSegment(page, "List");
  const row = page.getByRole("row", { name: new RegExp(name) });
  await expect(row).toHaveCount(1);
  await expect(row).toContainText(`${category.name} · ${other.name}`);
  await expect(row).toContainText("40 h");
  await expect(row).toContainText("2,00 €/h"); // 80 € / 40 h
  await pickSegment(page, "Grid");
  await expect(page.getByRole("link", { name: new RegExp(name) })).toHaveCount(1);
});

test("add a game with a loaned copy: like a backup copy, but physical or digital", async ({ page, request }) => {
  const { category } = await setup(request);
  const name = `Borrowed ${category.id}`;
  await page.goto(`/categories/${category.id}`);
  await expect(page.getByRole("radio", { name: "Loaned", exact: true })).toHaveCount(0); // nothing loaned yet
  await page.getByRole("button", { name: "Game", exact: true }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByLabel("Name").fill(name);
  await fillMoney(page, "Buy price", "12");
  await dialog.getByLabel("Backup copy").check();
  await dialog.getByLabel("Loaned copy").check();
  await expect(dialog.getByLabel("Backup copy")).not.toBeChecked(); // one or the other
  await pickSegment(dialog, "Physical"); // unlike a backup copy
  await expect(dialog.getByRole("textbox", { name: "Buy price", exact: true })).toHaveValue("0,00 €");
  await expect(dialog.getByRole("textbox", { name: "Buy price", exact: true })).toBeDisabled();
  await expect(dialog.getByRole("textbox", { name: "Bought on" })).toHaveValue("");
  await dialog.getByRole("button", { name: "Add" }).click();
  await expect(page.getByText(`${name} added`)).toBeVisible();

  await pickSegment(page, "Loaned");
  const row = page.getByRole("row", { name: new RegExp(name) });
  await expect(row.getByLabel("Loaned copy")).toBeVisible();
  await row.click();
  await expect(page.getByRole("cell", { name: /Physical.*loaned/ })).toBeVisible();
  await page.getByRole("button", { name: "Edit copy" }).click();
  await expect(page.getByRole("dialog").getByRole("textbox", { name: "Sold for" })).toHaveCount(0);
});

test("hours become play sessions unless unticked; sessions can be edited and deleted", async ({ page, request }) => {
  const { category } = await setup(request);
  const game = await (
    await request.post("/api/v1/items", {
      data: { category_id: category.id, kind: "game", name: `Logged game ${category.id}`, first_copy: { buy_date: "2024-01-01", buy_price_cents: 3000 } },
    })
  ).json();
  const addHours = async (amount: string, log = true) => {
    await page.getByRole("button", { name: "Hours", exact: true }).click();
    const dialog = page.getByRole("dialog");
    await dialog.getByLabel("Hours played").fill(amount);
    if (!log) await dialog.getByLabel("Log as a session").uncheck();
    await dialog.getByRole("button", { name: "Add" }).click();
    await page.getByRole("button", { name: "No" }).click(); // keep the status
  };

  await page.goto(`/items/${game.id}`);
  await expect(page.getByRole("heading", { name: /^Sessions ·/ })).toHaveCount(0); // none yet: no section
  await addHours("4", false);
  await expect(page.getByRole("heading", { name: /^Sessions ·/ })).toHaveCount(0); // just the total, as before
  await addHours("2");
  const sessions = page.locator(".mantine-Card-root", { hasText: "Sessions · 1" });
  await expect(sessions).toContainText("2 h");
  await expect(sessions).toContainText("4 h without a session");
  const devices = page.locator(".mantine-Card-root").filter({ has: page.getByRole("heading", { name: "Devices & hours" }) });
  await expect(devices).toContainText("6 h");

  await sessions.getByRole("button", { name: /^Edit session/ }).click();
  await page.getByRole("dialog").getByLabel("Hours played").fill("5");
  await page.getByRole("dialog").getByRole("button", { name: "Save" }).click();
  await expect(page.getByText("Session saved")).toBeVisible();
  await expect(devices).toContainText("9 h"); // the device's total follows the session

  await sessions.getByRole("button", { name: /^Delete session/ }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Delete" }).click();
  await expect(page.getByRole("heading", { name: /^Sessions ·/ })).toHaveCount(0);
  await expect(devices).toContainText("4 h");

  await addHours("1,5");
  await page.goto("/now-playing");
  await expect(page.getByText(/Played this week \d/)).toBeVisible();

  await page.goto("/stats"); // today's square and this month's bar say what was played
  const now = new Date();
  const today = [now.getDate(), now.getMonth() + 1].map((n) => String(n).padStart(2, "0")).join(".");
  await page.getByRole("img", { name: new RegExp(`^${today}.${now.getFullYear()}: `) }).hover();
  await expect(page.getByRole("tooltip")).toContainText(game.name);
  await page.getByText("Months", { exact: true }).click();
  const played = page.locator(".mantine-Card-root").filter({ has: page.getByRole("heading", { name: "Hours played" }) });
  await played.locator(".recharts-bar-rectangle path").first().hover();
  await expect(played.getByText(/days? played/)).toBeVisible();
});

test("a game on two platforms shows totals for both and shares its heart", async ({ page, request }) => {
  const { category } = await setup(request);
  const other = await (await request.post("/api/v1/categories", { data: { name: `PS5 ${category.id}` } })).json();
  const name = `Shared ${category.id}`;
  const add = async (categoryId: number, price: number) =>
    (
      await request.post("/api/v1/items", {
        data: { category_id: categoryId, kind: "game", name, first_copy: { buy_date: "2024-01-01", buy_price_cents: price } },
      })
    ).json();
  const first = await add(category.id, 6000);
  const second = await add(other.id, 2000);

  await page.goto(`/items/${first.id}`);
  const all = page.locator(".mantine-Card-root").filter({ has: page.getByRole("heading", { name: "All platforms" }) });
  await expect(all).toContainText("80,00 €"); // 60 € + 20 €
  await expect(all).toContainText(`${category.name} · ${other.name}`);

  await page.getByRole("button", { name: "Add to favorites" }).click();
  await expect(page.getByText(`${name} is a favorite ❤`)).toBeVisible();
  await page.goto(`/items/${second.id}`);
  await expect(page.getByRole("button", { name: "Remove from favorites" })).toBeVisible(); // the other platform too
});

test("a DLC can be included with the game or bought, and marked as finished", async ({ page, request }) => {
  const { category } = await setup(request);
  const game = await (
    await request.post("/api/v1/items", {
      data: { category_id: category.id, kind: "game", name: `DLC game ${category.id}`, first_copy: { buy_date: "2024-01-01", buy_price_cents: 4000 } },
    })
  ).json();
  await page.goto(`/items/${game.id}`);
  await page.getByRole("button", { name: "Add DLC" }).click();
  let dialog = page.getByRole("dialog");
  await dialog.getByRole("textbox", { name: "Name" }).fill("Season Pass");
  await pickSegment(dialog, "Included with the game");
  await expect(dialog.getByRole("textbox", { name: "Price" })).toHaveCount(0); // free, no buy date
  await dialog.getByRole("checkbox", { name: "Finished" }).check();
  await dialog.getByRole("textbox", { name: "Finished on" }).fill("04.03.2025");
  await dialog.getByRole("textbox", { name: "Finished on" }).press("Tab"); // closes the date picker
  await dialog.getByRole("button", { name: "Save" }).click();
  await expect(page.getByText("DLC added")).toBeVisible();

  const row = page.getByRole("row", { name: /Season Pass/ });
  await expect(row).toContainText("finished 04.03.2025");
  await expect(row).toContainText("included");
  await expect(page.getByRole("heading", { name: "DLC · 0,00 €" })).toBeVisible();

  await row.getByRole("button", { name: "Edit DLC" }).click();
  dialog = page.getByRole("dialog");
  await pickSegment(dialog, "Bought");
  await fillMoney(page, "Price", "9,99");
  await dialog.getByRole("checkbox", { name: "Finished" }).uncheck();
  await dialog.getByRole("button", { name: "Save" }).click();
  await expect(page.getByText("DLC saved")).toBeVisible();
  await expect(page.getByRole("heading", { name: "DLC · 9,99 €" })).toBeVisible();
  await expect(row).not.toContainText("finished");
});

test("pick the order of Up next on Now Playing; it's remembered", async ({ page, request }) => {
  const { category } = await setup(request);
  const name = `Collector's edition ${category.id}`;
  await request.post("/api/v1/items", {
    data: { category_id: category.id, kind: "game", name, first_copy: { buy_date: "2026-01-01", buy_price_cents: 99_999_00 } },
  });
  await page.goto("/now-playing");
  const order = page.getByRole("textbox", { name: "Up next order" });
  await expect(order).toHaveValue("Oldest in backlog");
  await order.click();
  await page.getByRole("option", { name: "Most expensive" }).click();
  await expect(page.getByRole("link", { name })).toBeVisible(); // the most expensive backlog game of all
  await page.reload();
  await expect(order).toHaveValue("Most expensive");

  await order.click();
  await page.getByRole("option", { name: "Random" }).click();
  await expect(page.getByRole("button", { name: "Shuffle" })).toBeVisible();
});

test("after an update, a window shows what's new; Settings shows the whole changelog", async ({ page }) => {
  await page.addInitScript(() => {
    if (!sessionStorage.getItem("seeded")) {
      localStorage.setItem("last-seen-version", "0.2.21"); // as if this browser last saw 0.2.21
      sessionStorage.setItem("seeded", "1");
    }
  });
  await page.goto("/dashboard");
  const whatsNew = page.getByRole("dialog", { name: /what's new/ });
  await expect(whatsNew).toBeVisible();
  await expect(whatsNew).toContainText("0.2.22");
  await expect(whatsNew).not.toContainText("0.2.21"); // already seen
  await whatsNew.getByRole("button", { name: "Got it" }).click();
  await page.reload();
  await expect(page.getByRole("heading", { name: "Dashboard" })).toBeVisible();
  await expect(page.getByRole("dialog")).toHaveCount(0); // seen now

  await page.goto("/settings");
  await page.getByRole("button", { name: "Changelog" }).click();
  const changelog = page.getByRole("dialog", { name: "Changelog" });
  await expect(changelog).toContainText("0.1.0");
  await expect(changelog).toContainText("First release");
});

test("a first visit doesn't show what's new", async ({ page }) => {
  await page.goto("/dashboard");
  await expect(page.getByRole("heading", { name: "Dashboard" })).toBeVisible();
  await expect(page.getByRole("dialog")).toHaveCount(0);
});
