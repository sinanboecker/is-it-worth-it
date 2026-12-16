"""Mobile devices: phones, tablets and laptops."""

from datetime import date

from app.routers.deps import today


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


def test_used_days_and_years(api, client):
    client.app.dependency_overrides[today] = lambda: date(2026, 10, 27)
    device = {"category": "phone", "model": "A", "buy_date": "2024-10-27", "buy_price_cents": 100}

    def used(**changes):
        created = api.post("/mobile/devices", device | changes)
        return created["used_days"], created["used_years"]

    assert used() == (730, 2.0)  # until today
    assert used(sell_date="2025-10-27", sell_price_cents=50) == (365, 1.0)
    assert used(sell_date="2025-10-27") == (365, 1.0)  # given away: no price
    assert used(buy_date=None) == (None, None)
    assert used(sell_price_cents=50) == (None, None)  # sold, but unknown when
    assert used(buy_date="2026-12-01") == (0, 0)  # bought in the future

    def per_day(**changes):
        return api.post("/mobile/devices", device | {"buy_price_cents": 73000} | changes)["cost_per_day_cents"]

    assert per_day() == 100  # 730 € over 730 days
    assert per_day(sell_date="2025-10-27", sell_price_cents=36500) == 100  # the net cost: 365 € over 365 days
    assert per_day(buy_date=None) is None
    assert per_day(buy_date="2026-10-27") is None  # bought today
    client.app.dependency_overrides.pop(today, None)
