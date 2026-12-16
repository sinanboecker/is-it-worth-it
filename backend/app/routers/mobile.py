"""Mobile devices: phones, tablets and laptops, with what they cost and sold for."""

from fastapi import APIRouter
from sqlmodel import Session, select

from app.models import MobileDevice
from app.routers.deps import SessionDep, TodayDep, invalid, not_found
from app.schemas import MobileDeviceCreate, MobileDeviceRead, MobileDeviceUpdate, check_buy_sell_dates

router = APIRouter(prefix="/mobile", tags=["mobile devices"])


def _load_device(session: Session, device_id: int) -> MobileDevice:
    device = session.get(MobileDevice, device_id)
    if device is None:
        raise not_found("Mobile device")
    return device


@router.get("/devices", response_model=list[MobileDeviceRead])
def list_devices(session: SessionDep, today: TodayDep):
    """All mobile devices, the newest first (unknown buy dates last)."""
    devices = session.exec(select(MobileDevice)).all()
    ordered = sorted(devices, key=lambda d: (d.buy_date is not None, d.buy_date, d.id), reverse=True)
    return [MobileDeviceRead.build(d, today) for d in ordered]


@router.post("/devices", response_model=MobileDeviceRead, status_code=201)
def create_device(data: MobileDeviceCreate, session: SessionDep, today: TodayDep):
    device = MobileDevice(**data.model_dump())
    session.add(device)
    session.commit()
    session.refresh(device)
    return MobileDeviceRead.build(device, today)


@router.patch("/devices/{device_id}", response_model=MobileDeviceRead)
def update_device(device_id: int, data: MobileDeviceUpdate, session: SessionDep, today: TodayDep):
    device = _load_device(session, device_id)
    changes = data.model_dump(exclude_unset=True)
    for key in ("model", "category", "buy_price_cents"):
        if key in changes and changes[key] is None:
            raise invalid(f"{key} can't be empty")
    for key, value in changes.items():
        setattr(device, key, value)
    try:
        check_buy_sell_dates(device.buy_date, device.sell_date)
    except ValueError as e:
        raise invalid(str(e)) from None
    session.commit()
    session.refresh(device)
    return MobileDeviceRead.build(device, today)


@router.delete("/devices/{device_id}", status_code=204)
def delete_device(device_id: int, session: SessionDep):
    session.delete(_load_device(session, device_id))
    session.commit()
