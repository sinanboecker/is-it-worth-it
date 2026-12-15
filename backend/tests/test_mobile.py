"""Mobile devices: phones, tablets and laptops."""


def test_add_edit_sell_and_delete_devices(api):
    phone = api.post(
        "/mobile/devices",
        {"category": "phone", "manufacturer": "Google", "model": "Pixel 8", "release_date": "2023-10-12",
         "buy_date": "2023-11-01", "buy_price_cents": 70000},
    )  # fmt: skip
    assert (phone["release_date"], phone["sold"], phone["net_cost_cents"]) == ("2023-10-12", False, 70000)

    sold = api.patch(f"/mobile/devices/{phone['id']}", {"sell_date": "2025-05-01", "sell_price_cents": 30000})
    assert (sold["sold"], sold["net_cost_cents"], sold["model"]) == (True, 40000, "Pixel 8")

    api.post("/mobile/devices", {"category": "tablet", "model": "iPad Air", "buy_price_cents": 60000})
    laptop = {"category": "laptop", "model": "ThinkPad X1", "buy_date": "2024-01-01", "buy_price_cents": 90000}
    laptop = api.post("/mobile/devices", laptop)
    # newest first, unknown buy dates last
    assert [d["model"] for d in api.get("/mobile/devices")] == ["ThinkPad X1", "Pixel 8", "iPad Air"]

    api.delete(f"/mobile/devices/{laptop['id']}")
    assert [d["model"] for d in api.get("/mobile/devices")] == ["Pixel 8", "iPad Air"]


def test_invalid_devices(api):
    device = {"category": "phone", "model": "A", "buy_date": "2024-01-01", "buy_price_cents": 100}
    for wrong in ({"sell_date": "2023-01-01"}, {"category": "watch"}, {"model": ""}):
        assert api.client.post("/api/v1/mobile/devices", json=device | wrong).status_code == 422
    created = api.post("/mobile/devices", device)
    for change in ({"sell_date": "2023-12-31"}, {"model": None}, {"category": None}, {"buy_price_cents": None}):
        assert api.client.patch(f"/api/v1/mobile/devices/{created['id']}", json=change).status_code == 422
    assert api.client.patch("/api/v1/mobile/devices/999", json={"model": "B"}).status_code == 404
