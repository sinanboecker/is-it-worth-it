"""API flows through the real app (migrations + seeding on startup)."""

from datetime import date

from sqlmodel import Session

from app.models import Item


def test_health_and_seed(api):
    assert api.get("/health") == {"status": "ok"}
    (category,) = api.get("/categories")
    assert category["type"] == "hardware_only"
    assert api.get("/settings") == {"break_even_cph": 300, "bundle_split_mode": "proportional", "ggdeals_region": "de"}


def test_settings_update(api):
    assert api.put("/settings", {"break_even_cph": 250, "bundle_split_mode": "equal"})["break_even_cph"] == 250
    assert api.get("/settings")["bundle_split_mode"] == "equal"
    assert api.client.put("/api/v1/settings", json={"break_even_cph": 0}).status_code == 422


# --- categories -------------------------------------------------------------------------------


def test_category_rules(api):
    nintendo = api.category()
    assert api.client.post("/api/v1/categories", json={"name": "Nintendo"}).status_code == 409
    game = api.game(nintendo["id"])
    # can't delete a category with items, can't make it hardware-only while it has games
    assert api.client.delete(f"/api/v1/categories/{nintendo['id']}").status_code == 409
    assert api.client.patch(f"/api/v1/categories/{nintendo['id']}", json={"type": "hardware_only"}).status_code == 422
    # default device must be hardware
    assert (
        api.client.patch(f"/api/v1/categories/{nintendo['id']}", json={"default_device_id": game["id"]}).status_code
        == 422
    )
    # no games in the handhelds category
    response = api.client.post("/api/v1/items", json={"category_id": api.handhelds_id(), "kind": "game", "name": "X"})
    assert response.status_code == 422


# --- items & copies ---------------------------------------------------------------------------


def test_category_icon(api):
    plain = api.category("PC")
    assert plain["icon"] is None  # shown as the folder
    ps = api.category("Konsole", icon="playstation")
    assert ps["icon"] == "playstation"
    assert api.patch(f"/categories/{ps['id']}", {"icon": "xbox"})["icon"] == "xbox"
    assert api.patch(f"/categories/{ps['id']}", {"name": "Xbox"})["icon"] == "xbox"  # untouched when not sent
    assert api.patch(f"/categories/{ps['id']}", {"icon": None})["icon"] is None
    assert api.client.patch(f"/api/v1/categories/{ps['id']}", json={"icon": "toaster"}).status_code == 422


def test_new_game_links_category_default_device(api):
    nintendo = api.category()
    switch = api.hardware(nintendo["id"])
    api.patch(f"/categories/{nintendo['id']}", {"default_device_id": switch["id"]})
    game = api.game(nintendo["id"])
    assert [d["hardware_id"] for d in game["devices"]] == [switch["id"]]
    assert game["status"] == "backlog"


def test_wishlist_game_and_bought_it(api):
    nintendo = api.category()
    wish = api.game(nintendo["id"], price=None, target_price_cents=3000)
    assert wish["status"] == "wishlist"
    assert wish["value"] is None
    assert not wish["copies_summary"]["owned"] and not wish["copies_summary"]["sold"]
    # can't rate or finish a wishlist game, or set it to backlog without a copy
    assert api.client.patch(f"/api/v1/items/{wish['id']}", json={"rating": 4}).status_code == 422
    assert api.client.patch(f"/api/v1/items/{wish['id']}", json={"status": "backlog"}).status_code == 422

    bought = api.post(
        f"/items/{wish['id']}/copies", {"buy_date": "2026-10-01", "buy_price_cents": 2999, "format": "digital"}
    )
    assert bought["status"] == "backlog"
    assert bought["value"]["net_cost_cents"] == 2999


def test_copies_sold_logic(api):
    nintendo = api.category()
    game = api.game(nintendo["id"], price=6000, buy_date="2019-03-01")
    copy_a = game["copies"][0]["id"]
    game = api.post(
        f"/items/{game['id']}/copies", {"buy_date": "2024-03-01", "buy_price_cents": 2000, "format": "digital"}
    )
    copy_b = game["copies"][1]["id"]

    game = api.patch(f"/items/{game['id']}/copies/{copy_a}", {"sell_price_cents": 3000})
    sold_copy = game["copies"][0]
    assert sold_copy["is_sold"] and sold_copy["sell_date"] == date.today().isoformat()
    assert game["copies_summary"] == {
        **game["copies_summary"],
        "copies_count": 2,
        "sold_copies": 1,
        "sold": False,
        "owned": True,
    }
    assert game["value"]["net_cost_cents"] == 5000

    game = api.patch(f"/items/{game['id']}/copies/{copy_b}", {"sell_price_cents": 0, "sell_date": "2025-01-01"})
    assert game["copies_summary"]["sold"] and not game["copies_summary"]["owned"]

    # un-selling clears the sell date
    game = api.patch(f"/items/{game['id']}/copies/{copy_b}", {"sell_price_cents": None})
    assert game["copies"][1]["sell_date"] is None and not game["copies_summary"]["sold"]


def test_copy_validation(api):
    nintendo = api.category()
    game = api.game(nintendo["id"])
    url = f"/api/v1/items/{game['id']}/copies"
    assert (
        api.client.post(
            url, json={"buy_date": "2024-01-01", "buy_price_cents": 1, "format": "digital", "condition": "new"}
        ).status_code
        == 422
    )
    assert (
        api.client.post(
            url, json={"buy_date": "2024-01-01", "buy_price_cents": 1, "sell_date": "2024-02-01"}
        ).status_code
        == 422
    )
    assert api.client.post(url, json={"buy_date": "2024-01-01", "buy_price_cents": -1}).status_code == 422
    # hardware copies are always physical
    switch = api.hardware(nintendo["id"])
    hw = api.post(
        f"/items/{switch['id']}/copies", {"buy_date": "2024-01-01", "buy_price_cents": 6000, "format": "digital"}
    )
    assert {c["format"] for c in hw["copies"]} == {"physical"}


def test_list_filters_and_sort(api):
    nintendo = api.category()
    pc = api.category("PC")
    api.game(nintendo["id"], name="Alpha", price=1000, buy_date="2022-05-01")
    api.game(nintendo["id"], name="Beta", price=None)
    api.game(pc["id"], name="Gamma", price=500, buy_date="2023-05-01")

    names = lambda **params: [i["name"] for i in api.get("/items", params=params)]  # noqa: E731
    assert names(category=nintendo["id"]) == ["Alpha", "Beta"]
    assert names(status="wishlist") == ["Beta"]
    assert names(year=2023) == ["Gamma"]
    assert names(owned=True, sort="-name") == ["Gamma", "Alpha"]
    assert names(q="amm") == ["Gamma"]
    assert api.client.get("/api/v1/items", params={"sort": "nope"}).status_code == 422


# --- devices & hours --------------------------------------------------------------------------


def test_hours_per_device_and_total(api):
    nintendo = api.category()
    switch = api.hardware(nintendo["id"])
    brick = api.hardware(api.handhelds_id(), name="Trimui Brick", price=6000)
    game = api.game(nintendo["id"])

    game = api.put(
        f"/items/{game['id']}/play-links",
        [{"hardware_id": switch["id"], "hours": 10}, {"hardware_id": brick["id"], "hours": 2.5}],
    )
    devices = {d["hardware_name"]: d for d in game["devices"]}
    assert devices["Trimui Brick"]["emulated"] is True  # handheld category → emulated by default
    assert devices["Switch"]["emulated"] is False
    assert game["value"]["hours"] == 12.5

    result = api.post(f"/items/{game['id']}/hours", {"hours": 1.5, "hardware_id": brick["id"]})
    assert result["suggested_status"] == "playing"  # was backlog
    assert result["item"]["value"]["hours"] == 14.0
    assert result["item"]["last_played_on"] == date.today().isoformat()

    # without a device: the one used last
    result = api.post(f"/items/{game['id']}/hours", {"hours": 1})
    assert {d["hardware_name"]: d["hours"] for d in result["item"]["devices"]}["Trimui Brick"] == 5.0

    brick_detail = api.get(f"/items/{brick['id']}")
    assert brick_detail["value"]["hours"] == 5.0
    assert brick_detail["value"]["emulated_games"] == 1
    assert brick_detail["played_games"][0]["hardware_name"] == "Zelda"

    # a device with games can't be deleted
    assert api.client.delete(f"/api/v1/items/{brick['id']}").status_code == 409


def test_hours_validation(api):
    nintendo = api.category()
    game = api.game(nintendo["id"])
    assert api.client.post(f"/api/v1/items/{game['id']}/hours", json={"hours": 1}).status_code == 422  # no device
    assert api.client.post(f"/api/v1/items/{game['id']}/hours", json={"hours": 0}).status_code == 422
    assert (
        api.client.put(f"/api/v1/items/{game['id']}/play-links", json=[{"hardware_id": game["id"]}]).status_code == 422
    )
    switch = api.hardware(nintendo["id"])
    twice = [{"hardware_id": switch["id"]}, {"hardware_id": switch["id"]}]
    assert api.client.put(f"/api/v1/items/{game['id']}/play-links", json=twice).status_code == 422


# --- DLC & completions ------------------------------------------------------------------------


def test_dlc_adds_to_game_cost(api):
    nintendo = api.category()
    game = api.game(nintendo["id"], price=4000)
    game = api.post(
        f"/items/{game['id']}/dlc", {"name": "Expansion Pass", "buy_date": "2024-01-01", "price_cents": 2000}
    )
    assert game["value"]["total_paid_cents"] == 6000
    dlc_id = game["dlcs"][0]["id"]
    game = api.patch(f"/items/{game['id']}/dlc/{dlc_id}", {"price_cents": 1500})
    assert game["value"]["dlc_cost_cents"] == 1500
    game = api.delete(f"/items/{game['id']}/dlc/{dlc_id}")
    assert game["value"]["dlc_cost_cents"] == 0


def test_dlc_included_or_bought_and_finished(api):
    nintendo = api.category()
    game = api.game(nintendo["id"], price=4000)
    url = f"/items/{game['id']}/dlc"
    game = api.post(url, {"name": "Season Pass", "included": True, "buy_date": "2024-02-02", "price_cents": 999})
    (dlc,) = game["dlcs"]
    assert (dlc["included"], dlc["price_cents"], dlc["buy_date"], dlc["store"]) == (True, 0, None, None)
    assert game["value"]["total_paid_cents"] == 4000  # included: costs nothing
    assert api.client.post(f"/api/v1{url}", json={"name": "No date", "price_cents": 500}).status_code == 422

    dlc_url = f"{url}/{dlc['id']}"
    dlc = api.patch(dlc_url, {"finished_on": "2025-03-04"})["dlcs"][0]  # a finish date means finished
    assert (dlc["finished"], dlc["finished_on"]) == (True, "2025-03-04")
    dlc = api.patch(dlc_url, {"finished": False})["dlcs"][0]
    assert (dlc["finished"], dlc["finished_on"]) == (False, None)
    dlc = api.patch(dlc_url, {"finished": True})["dlcs"][0]  # finished, date unknown
    assert (dlc["finished"], dlc["finished_on"]) == (True, None)

    # bought after all: needs its date and price
    assert api.client.patch(f"/api/v1{dlc_url}", json={"included": False}).status_code == 422
    game = api.patch(dlc_url, {"included": False, "buy_date": "2024-02-02", "price_cents": 999})
    assert game["value"]["dlc_cost_cents"] == 999
    years = {r["year"]: r for r in api.get("/stats/yearly")}
    assert years[2024]["dlc_spent_cents"] == 999


def test_completions_and_status(api):
    nintendo = api.category()
    switch = api.hardware(nintendo["id"])
    game = api.game(nintendo["id"])
    game = api.patch(f"/items/{game['id']}", {"status": "playing"})
    assert game["started_on"] == date.today().isoformat()

    game = api.post(
        f"/items/{game['id']}/completions",
        {"finished_on": "2026-10-01", "hardware_id": switch["id"], "review": "Great"},
    )
    assert game["status"] == "finished"
    (completion,) = game["completions"]
    assert "rating" not in completion  # ratings belong to the game
    assert completion["review"] == "Great"
    assert completion["hardware_name"] == "Switch"
    assert completion["started_on"] == date.today().isoformat()
    assert game["started_on"] is None
    assert game["value"]["times_finished"] == 1

    assert api.patch(f"/items/{game['id']}", {"rating": 4.5})["rating"] == 4.5
    assert api.client.patch(f"/api/v1/items/{game['id']}", json={"rating": 4.3}).status_code == 422

    game = api.delete(f"/items/{game['id']}/completions/{completion['id']}")
    assert game["status"] == "played"


def test_finished_status_creates_completion(api):
    nintendo = api.category()
    game = api.game(nintendo["id"])
    game = api.patch(f"/items/{game['id']}", {"status": "finished", "finished_on": "2026-05-05"})
    assert [c["finished_on"] for c in game["completions"]] == ["2026-05-05"]


def test_hardware_has_no_status_or_rating(api):
    nintendo = api.category()
    switch = api.hardware(nintendo["id"])
    assert switch["status"] is None
    assert api.client.patch(f"/api/v1/items/{switch['id']}", json={"rating": 3}).status_code == 422
    assert (
        api.client.post(f"/api/v1/items/{switch['id']}/completions", json={"finished_on": "2026-01-01"}).status_code
        == 422
    )


# --- bundles ----------------------------------------------------------------------------------


def test_bundle_flow(api):
    playstation = api.category("PlayStation")
    existing_wish = api.game(playstation["id"], name="Astro Bot", price=None)
    bundle = api.post(
        "/bundles",
        {
            "name": "PS5 Slim + Astro Bot",
            "buy_date": "2024-11-29",
            "total_price_cents": 44900,
            "store": "Amazon",
            "entries": [
                {
                    "new_item": {"category_id": playstation["id"], "kind": "hardware", "name": "PS5 Slim"},
                    "reference_price_cents": 49900,
                },
                {
                    "item_id": existing_wish["id"],
                    "reference_price_cents": 5900,
                    "format": "physical",
                    "condition": "new",
                },
            ],
        },
    )
    assert bundle["split_mode"] == "proportional"  # default from settings
    assert [c["buy_price_cents"] for c in bundle["copies"]] == [40153, 4747]

    astro = api.get(f"/items/{existing_wish['id']}")
    assert astro["status"] == "backlog"  # wishlist → bought via the bundle
    assert astro["copies"][0]["store"] == "Amazon"
    assert astro["copies_summary"]["in_bundle"]

    # bundle copies: buy price is controlled by the bundle
    copy_id = astro["copies"][0]["id"]
    response = api.client.patch(f"/api/v1/items/{astro['id']}/copies/{copy_id}", json={"buy_price_cents": 1})
    assert response.status_code == 422

    # switch to equal split, then sell as a whole
    bundle = api.patch(f"/bundles/{bundle['id']}", {"split_mode": "equal"})
    assert [c["buy_price_cents"] for c in bundle["copies"]] == [22450, 22450]
    bundle = api.patch(
        f"/bundles/{bundle['id']}", {"sold_as_bundle": True, "sell_total_cents": 30001, "sell_date": "2026-01-01"}
    )
    assert [c["sell_price_cents"] for c in bundle["copies"]] == [15001, 15000]
    assert api.get(f"/items/{astro['id']}")["copies_summary"]["sold"]

    # undoing the sale clears the copies' sell prices
    bundle = api.patch(f"/bundles/{bundle['id']}", {"sold_as_bundle": False})
    assert {c["sell_price_cents"] for c in bundle["copies"]} == {None}

    # manual split must add up
    response = api.client.patch(
        f"/api/v1/bundles/{bundle['id']}",
        json={"split_mode": "manual", "manual_shares": {str(bundle["copies"][0]["copy_id"]): 40000}},
    )
    assert response.status_code == 422
    assert "left to assign" in response.json()["detail"]


def test_bundle_uses_default_split_mode_from_settings(api):
    api.put("/settings", {"bundle_split_mode": "equal"})
    pc = api.category("PC")
    bundle = api.post(
        "/bundles",
        {
            "name": "Humble Bundle",
            "buy_date": "2025-01-01",
            "total_price_cents": 1000,
            "entries": [
                {"new_item": {"category_id": pc["id"], "kind": "game", "name": n}, "format": "digital"} for n in "ABC"
            ],
        },
    )
    assert bundle["split_mode"] == "equal"
    assert [c["buy_price_cents"] for c in bundle["copies"]] == [334, 333, 333]


def test_bundle_entries_and_delete(api):
    pc = api.category("PC")
    entry = lambda name: {"new_item": {"category_id": pc["id"], "kind": "game", "name": name}, "format": "digital"}  # noqa: E731
    bundle = api.post(
        "/bundles",
        {
            "name": "B",
            "buy_date": "2025-01-01",
            "total_price_cents": 900,
            "split_mode": "equal",
            "entries": [entry("A")],
        },
    )
    bundle = api.post(f"/bundles/{bundle['id']}/entries", entry("B"))
    assert [c["buy_price_cents"] for c in bundle["copies"]] == [450, 450]

    game_a = bundle["copies"][0]["item_id"]
    assert api.client.delete(f"/api/v1/items/{game_a}").status_code == 409  # copy in a bundle

    bundle = api.delete(f"/bundles/{bundle['id']}/copies/{bundle['copies'][1]['copy_id']}")
    assert [c["buy_price_cents"] for c in bundle["copies"]] == [900]
    bundle = api.delete(f"/bundles/{bundle['id']}/copies/{bundle['copies'][0]['copy_id']}")  # the last one, too
    assert bundle["copies"] == [] and api.get(f"/items/{game_a}")["copies"] == []
    api.delete(f"/bundles/{bundle['id']}")
    assert api.get("/bundles") == []


def test_games_can_be_added_when_editing_a_bundle(api):
    pc = api.category("PC")
    existing = api.game(pc["id"], name="Already mine", price=None)  # a wishlist game
    bundle = api.post(
        "/bundles",
        {
            "name": "B",
            "buy_date": "2025-01-01",
            "total_price_cents": 1200,
            "split_mode": "proportional",
            "entries": [
                {"new_item": {"category_id": pc["id"], "kind": "game", "name": "A"}, "reference_price_cents": 1000}
            ],
        },
    )
    bundle = api.patch(
        f"/bundles/{bundle['id']}",
        {
            "total_price_cents": 1500,
            "new_entries": [
                {"new_item": {"category_id": pc["id"], "kind": "game", "name": "New"}, "reference_price_cents": 1000},
                {"item_id": existing["id"], "reference_price_cents": 3000, "format": "digital"},
            ],
        },
    )
    assert [(c["item_name"], c["buy_price_cents"]) for c in bundle["copies"]] == [
        ("A", 300),
        ("New", 300),
        ("Already mine", 900),
    ]  # 15 € split by standalone prices 10 : 10 : 30
    assert api.get(f"/items/{existing['id']}")["status"] == "backlog"  # bought now

    manual = api.patch(
        f"/bundles/{bundle['id']}",
        {
            "split_mode": "manual",
            "manual_shares": {c["copy_id"]: 500 for c in bundle["copies"]},
            "new_entries": [{"new_item": {"category_id": pc["id"], "kind": "game", "name": "D"}}],
        },
    )
    assert (
        api.client.patch(  # in manual mode the shares must add up: the new game's share is still 0
            f"/api/v1/bundles/{bundle['id']}",
            json={
                "new_entries": [
                    {"new_item": {"category_id": pc["id"], "kind": "game", "name": "E"}, "buy_price_cents": 100}
                ]
            },
        ).status_code
        == 422
    )
    assert [c["buy_price_cents"] for c in manual["copies"]] == [500, 500, 500, 0]


def test_bundle_without_games(api):
    """E.g. all games of the bundle were sold: only the price and the money from the sales."""
    bundle = api.post(
        "/bundles",
        {
            "name": "Humble Choice November 2025",
            "buy_date": "2025-11-04",
            "total_price_cents": 800,
            "other_sales_cents": 1000,
        },
    )
    assert bundle["copies"] == []
    assert (bundle["sold_cents"], bundle["value"]["net_cost_cents"], bundle["value"]["worth_it"]) == (1000, -200, True)
    bundle = api.patch(f"/bundles/{bundle['id']}", {"total_price_cents": 900, "split_mode": "equal"})
    assert bundle["value"]["net_cost_cents"] == -100


def test_preview_split(api):
    result = api.post(
        "/bundles/preview-split",
        {"total_price_cents": 44900, "split_mode": "proportional", "reference_prices": [49900, 5900]},
    )
    assert result == {"shares_cents": [40153, 4747]}


def test_stores_autocomplete(api):
    nintendo = api.category()
    game = api.game(nintendo["id"])
    api.post(
        f"/items/{game['id']}/copies",
        {"buy_date": "2024-01-01", "buy_price_cents": 100, "store": "eShop", "format": "digital"},
    )
    api.post(f"/items/{game['id']}/dlc", {"name": "D", "buy_date": "2024-01-01", "price_cents": 100, "store": "amazon"})
    assert api.get("/stores") == ["amazon", "eShop"]


def test_hours_on_finished_game_keep_it_finished(api):
    nintendo = api.category()
    switch = api.hardware(nintendo["id"])
    game = api.game(nintendo["id"])
    api.post(f"/items/{game['id']}/completions", {"finished_on": "2026-01-01", "hardware_id": switch["id"]})
    result = api.post(f"/items/{game['id']}/hours", {"hours": 3, "hardware_id": switch["id"]})
    assert result["item"]["status"] == "finished"
    assert result["suggested_status"] is None


def test_wishlist_game_gets_default_device_when_bought(api):
    nintendo = api.category()
    switch = api.hardware(nintendo["id"])
    api.patch(f"/categories/{nintendo['id']}", {"default_device_id": switch["id"]})
    wish = api.game(nintendo["id"], price=None)
    assert wish["devices"] == []
    bought = api.post(f"/items/{wish['id']}/copies", {"buy_date": "2026-01-01", "buy_price_cents": 100})
    assert [d["hardware_id"] for d in bought["devices"]] == [switch["id"]]
    again = api.post(f"/items/{wish['id']}/copies", {"buy_date": "2026-02-01", "buy_price_cents": 100})
    assert len(again["devices"]) == 1


def test_favorites(api):
    nintendo = api.category()
    zelda = api.game(nintendo["id"], name="Zelda")
    api.game(nintendo["id"], name="Mario")
    assert zelda["favorite"] is False
    assert api.patch(f"/items/{zelda['id']}", {"favorite": True})["favorite"] is True
    assert [g["name"] for g in api.get("/items", params={"favorite": True})] == ["Zelda"]
    assert api.patch(f"/items/{zelda['id']}", {"name": "Zelda TotK"})["favorite"] is True  # untouched by other edits
    assert api.patch(f"/items/{zelda['id']}", {"favorite": False})["favorite"] is False
    switch = api.hardware(nintendo["id"])
    assert api.client.patch(f"/api/v1/items/{switch['id']}", json={"favorite": True}).status_code == 422


def test_bundle_value_counts_sales_and_game_hours(api):
    pc = api.category("PC")
    device = api.hardware(pc["id"], name="Gaming PC")
    bundle = api.post(
        "/bundles",
        {
            "name": "Humble Bundle",
            "buy_date": "2025-01-01",
            "total_price_cents": 3000,
            "split_mode": "equal",
            "entries": [
                {"new_item": {"category_id": pc["id"], "kind": "game", "name": n}, "format": "digital"} for n in "ABC"
            ],
        },
    )
    a, b, c = bundle["copies"]
    api.post(f"/items/{a['item_id']}/hours", {"hours": 4, "hardware_id": device["id"]})
    api.post(f"/items/{b['item_id']}/hours", {"hours": 2, "hardware_id": device["id"]})
    api.patch(f"/items/{c['item_id']}/copies/{c['copy_id']}", {"sell_price_cents": 1200, "sell_date": "2025-06-01"})

    (bundle,) = api.get("/bundles")
    assert bundle["sold_cents"] == 1200
    value = bundle["value"]
    assert (value["hours"], value["net_cost_cents"], value["cost_per_hour_cents"]) == (6, 1800, 300)
    assert value["worth_it"] and value["threshold_cph"] == 300
    assert [(x["item_name"], x["value"]["hours"], x["sell_price_cents"]) for x in bundle["copies"]] == [
        ("A", 4, None),
        ("B", 2, None),
        ("C", 0, 1200),
    ]
    assert not bundle["copies"][1]["value"]["worth_it"]  # B alone: 10 € for 2 h


def test_bundle_other_sales_lower_the_shares_and_count_as_sold(api):
    pc = api.category("PC")
    body = {
        "name": "Humble Choice",
        "url": "https://www.humblebundle.com/membership",
        "buy_date": "2025-01-01",
        "total_price_cents": 1200,
        "other_sales_cents": 400,  # e.g. two keys sold that aren't tracked as games
        "split_mode": "equal",
        "entries": [
            {"new_item": {"category_id": pc["id"], "kind": "game", "name": n}, "format": "digital"} for n in "AB"
        ],
    }
    bundle = api.post("/bundles", body)
    assert bundle["url"] == "https://www.humblebundle.com/membership"
    assert [c["buy_price_cents"] for c in bundle["copies"]] == [400, 400]  # 12 € − 4 € shared by two games
    assert (bundle["sold_cents"], bundle["value"]["net_cost_cents"]) == (400, 800)

    bundle = api.patch(f"/bundles/{bundle['id']}", {"other_sales_cents": None, "url": None})
    assert [c["buy_price_cents"] for c in bundle["copies"]] == [600, 600]
    assert (bundle["other_sales_cents"], bundle["url"]) == (0, None)

    bundle = api.patch(f"/bundles/{bundle['id']}", {"other_sales_cents": 1500})  # sold for more than it cost
    assert [c["buy_price_cents"] for c in bundle["copies"]] == [0, 0]
    assert bundle["value"]["net_cost_cents"] == -300

    response = api.client.post("/api/v1/bundles", json={**body, "url": "javascript:alert(1)"})
    assert response.status_code == 422


def test_copies_can_be_tagged_as_won_or_traded(api):
    pc = api.category("PC")
    game = api.post(
        "/items",
        {"category_id": pc["id"], "kind": "game", "name": "Giveaway game",
         "first_copy": {"buy_date": "2024-01-01", "buy_price_cents": 0, "won": True}},
    )  # fmt: skip
    (copy,) = game["copies"]
    assert (copy["won"], copy["traded"], game["copies_summary"]["won"], game["copies_summary"]["traded"]) == (
        True,
        False,
        True,
        False,
    )
    game = api.patch(f"/items/{game['id']}/copies/{copy['id']}", {"traded": True, "won": None})  # null: unchanged
    assert (game["copies"][0]["won"], game["copies"][0]["traded"]) == (True, True)
    (listed,) = api.get("/items", params={"q": "Giveaway"})
    assert listed["copies_summary"]["traded"]


def test_backup_copies_are_free_digital_and_never_sold(api):
    pc = api.category("PC")
    game = api.post(
        "/items",
        {"category_id": pc["id"], "kind": "game", "name": "Backed up",
         "first_copy": {"buy_date": "2024-01-01", "buy_price_cents": 2000, "format": "physical", "condition": "new",
                        "backup": True}},
    )  # fmt: skip
    (copy,) = game["copies"]
    assert (copy["backup"], copy["buy_price_cents"], copy["buy_date"], copy["format"], copy["condition"]) == (
        True, 0, None, "digital", None,
    )  # fmt: skip
    assert game["copies_summary"]["backup"] and game["status"] == "backlog"

    url = f"/api/v1/items/{game['id']}/copies/{copy['id']}"
    assert api.client.patch(url, json={"sell_price_cents": 500}).status_code == 422
    assert api.client.patch(url, json={"buy_price_cents": 500}).json()["copies"][0]["buy_price_cents"] == 0
    sold = {"buy_price_cents": 0, "backup": True, "sell_price_cents": 100}
    assert api.client.post(f"/api/v1/items/{game['id']}/copies", json=sold).status_code == 422

    # a real copy that becomes a backup loses its price and date; a backup can stop being one
    other = api.post(f"/items/{game['id']}/copies", {"buy_date": "2023-01-01", "buy_price_cents": 3000})["copies"]
    real = next(c for c in other if not c["backup"])
    changed = api.patch(f"/items/{game['id']}/copies/{real['id']}", {"backup": True})
    assert all(c["buy_price_cents"] == 0 and c["backup"] for c in changed["copies"])
    back = api.patch(f"/items/{game['id']}/copies/{real['id']}", {"backup": False, "sell_price_cents": 100})
    assert next(c for c in back["copies"] if c["id"] == real["id"])["sell_price_cents"] == 100

    switch = api.hardware(api.category("Nintendo")["id"])
    url = f"/api/v1/items/{switch['id']}/copies"
    assert api.client.post(url, json={"buy_price_cents": 0, "backup": True}).status_code == 422


def test_the_same_game_on_other_platforms(api, engine):
    ps4, ps5, pc = (
        api.category("PS4", sort_order=2),
        api.category("PS5", sort_order=1),
        api.category("PC", sort_order=3),
    )
    old = api.game(ps4["id"], name="Ghost of Tsushima")
    new = api.game(ps5["id"], name="ghost of tsushima™")  # case and ™ don't matter
    cut = api.game(pc["id"], name="Ghost of Tsushima Director's Cut")
    alone = api.game(pc["id"], name="Zelda")
    api.hardware(pc["id"], name="Ghost of Tsushima")  # hardware is never the same game
    console = api.hardware(ps5["id"], name="PS5 console")
    api.post(f"/items/{new['id']}/hours", {"hours": 12, "hardware_id": console["id"]})

    others = api.get(f"/items/{old['id']}")["other_platforms"]
    assert [(o["id"], o["category_name"], o["hours"], o["status"]) for o in others] == [
        (new["id"], "PS5", 12, new["status"])
    ]
    assert api.get(f"/items/{alone['id']}")["other_platforms"] == []

    # the same RAWG game counts too, whatever the names
    with Session(engine) as session:
        for item in (old, cut):
            session.get(Item, item["id"]).rawg_id = 42
        session.commit()
    others = api.get(f"/items/{cut['id']}")["other_platforms"]
    assert [o["category_name"] for o in others] == ["PS4"]  # PS5's copy has no RAWG id and another name
    assert [o["category_name"] for o in api.get(f"/items/{old['id']}")["other_platforms"]] == ["PS5", "PC"]  # by order

    listed = {i["id"]: i for i in api.get("/items", params={"q": "tsushima"})}
    assert listed[old["id"]]["title_key"] == listed[new["id"]]["title_key"] == "ghost of tsushima"
    assert listed[old["id"]]["rawg_id"] == 42
    assert [i["title_key"] for i in listed.values() if i["kind"] == "hardware"] == [None]


def test_loaned_copies_are_like_backups_but_physical_or_digital(api):
    nintendo = api.category("Nintendo")
    game = api.post(
        "/items",
        {"category_id": nintendo["id"], "kind": "game", "name": "Borrowed",
         "first_copy": {"buy_date": "2024-01-01", "buy_price_cents": 2000, "format": "physical", "condition": "used",
                        "loaned": True}},
    )  # fmt: skip
    (copy,) = game["copies"]
    assert (copy["loaned"], copy["buy_price_cents"], copy["buy_date"]) == (True, 0, None)
    assert (copy["format"], copy["condition"]) == ("physical", "used")  # unlike a backup copy
    summary = game["copies_summary"]
    assert (summary["loaned"], summary["owned"], summary["first_bought_on"]) == (True, True, None)
    assert game["status"] == "backlog"

    url = f"/api/v1/items/{game['id']}/copies/{copy['id']}"
    assert api.client.patch(url, json={"sell_price_cents": 500}).status_code == 422
    assert api.client.patch(url, json={"backup": True}).status_code == 422
    assert api.client.patch(url, json={"buy_date": "2024-02-02"}).json()["copies"][0]["buy_date"] is None

    switch = api.post("/items", {"category_id": nintendo["id"], "kind": "hardware", "name": "Borrowed Switch"})
    lent = {"buy_price_cents": 0, "loaned": True}
    assert api.client.post(f"/api/v1/items/{switch['id']}/copies", json=lent).status_code == 422


def test_a_game_on_several_platforms_shares_its_rating_and_heart_and_has_totals(api):
    ps4, ps5, pc = api.category("PS4"), api.category("PS5"), api.category("PC")
    old = api.game(ps4["id"], name="Ghost of Tsushima", price=6000)
    new = api.game(ps5["id"], name="Ghost of Tsushima", price=2000)
    wished = api.game(pc["id"], name="Ghost of Tsushima", price=None)  # on the wishlist: not owned
    for game, device_category, played in ((old, ps4, 40), (new, ps5, 10)):
        console = api.hardware(device_category["id"], name=f"{device_category['name']} console")
        api.post(f"/items/{game['id']}/hours", {"hours": played, "hardware_id": console["id"]})

    api.patch(f"/items/{new['id']}", {"rating": 4.5, "favorite": True})
    assert {(api.get(f"/items/{g['id']}")["rating"], api.get(f"/items/{g['id']}")["favorite"]) for g in (old, new)} == {
        (4.5, True)
    }
    assert (api.get(f"/items/{wished['id']}")["rating"], api.get(f"/items/{wished['id']}")["favorite"]) == (None, False)
    api.patch(f"/items/{old['id']}", {"favorite": False})  # only the heart: the rating stays
    assert (api.get(f"/items/{new['id']}")["rating"], api.get(f"/items/{new['id']}")["favorite"]) == (4.5, False)

    combined = api.get(f"/items/{old['id']}")["all_platforms"]
    assert combined == {
        "entries": 2,  # the wishlist entry costs nothing and has no hours
        "total_paid_cents": 8000,
        "net_cost_cents": 8000,
        "hours": 50,
        "cost_per_hour_cents": 160,
        "worth_it": True,
        "hours_to_break_even": 0,
        "times_finished": 0,
    }
    assert api.get(f"/items/{api.game(pc['id'], name='Alone')['id']}")["all_platforms"] is None


def test_a_game_added_or_bought_on_another_platform_takes_over_its_rating_and_heart(api):
    ps5, pc, switch = api.category("PS5"), api.category("PC"), api.category("Switch")
    rated = api.game(ps5["id"], name="Mafia: The Old Country")
    api.patch(f"/items/{rated['id']}", {"rating": 4.5, "favorite": True})

    added = api.game(pc["id"], name="Mafia – The Old Country")  # a new entry of the same game
    assert (added["rating"], added["favorite"]) == (4.5, True)

    wished = api.game(switch["id"], name="Mafia The Old Country", price=None)  # wishlist: not rated
    assert (wished["rating"], wished["favorite"]) == (None, False)
    bought = api.post(f"/items/{wished['id']}/copies", {"buy_date": "2025-12-01", "buy_price_cents": 3000})
    assert (bought["rating"], bought["favorite"]) == (4.5, True)

    renamed = api.game(pc["id"], name="Something else")
    renamed = api.patch(f"/items/{renamed['id']}", {"name": "Mafia: The Old Country"})
    assert (renamed["rating"], renamed["favorite"]) == (4.5, True)
