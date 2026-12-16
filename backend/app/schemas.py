"""Request/response models of the REST API.

API conventions: money in cents (`*_cents`), playtime in hours (float), ratings in stars (0–5, 0.5 steps).
Storage uses minutes and half-stars; the conversion happens here.
"""

from datetime import date, datetime
from typing import Annotated

from pydantic import AfterValidator, BaseModel, ConfigDict, Field, model_validator

from app import calc, pc, titles
from app.models import (
    COPY_TAGS,
    CameraGear,
    CameraGearCategory,
    CategoryIcon,
    CategoryType,
    Completion,
    Copy,
    CopyCondition,
    CopyFormat,
    Dlc,
    GameStatus,
    Item,
    ItemKind,
    MobileDevice,
    MobileDeviceCategory,
    PcPartCategory,
    PlayLink,
    SplitMode,
)


def _check_stars(value: float | None) -> float | None:
    if value is not None and (not 0 <= value <= 5 or (value * 2) % 1 != 0):
        raise ValueError("rating must be between 0 and 5 in 0.5 steps")
    return value


Stars = Annotated[float, AfterValidator(_check_stars)]
Cents = Annotated[int, Field(ge=0)]
Hours = Annotated[float, Field(ge=0)]


def stars_to_half(stars: float | None) -> int | None:
    return None if stars is None else round(stars * 2)


def half_to_stars(half: int | None) -> float | None:
    return None if half is None else half / 2


def hours_to_minutes(hours: float) -> int:
    return round(hours * 60)


class ApiModel(BaseModel):
    model_config = ConfigDict(from_attributes=True)


# --- categories -------------------------------------------------------------------------------


class CategoryCreate(BaseModel):
    name: str = Field(min_length=1)
    type: CategoryType = CategoryType.platform
    break_even_cph: int | None = Field(None, gt=0)
    default_device_id: int | None = None
    sort_order: int = 0
    icon: CategoryIcon | None = None


class CategoryUpdate(BaseModel):
    name: str | None = Field(None, min_length=1)
    type: CategoryType | None = None
    break_even_cph: int | None = Field(None, gt=0)
    default_device_id: int | None = None
    sort_order: int | None = None
    icon: CategoryIcon | None = None  # null = folder


class CategoryRead(ApiModel):
    id: int
    name: str
    type: CategoryType
    break_even_cph: int | None
    default_device_id: int | None
    sort_order: int
    icon: CategoryIcon | None


# --- copies -----------------------------------------------------------------------------------


class CopyCreate(BaseModel):
    buy_date: date | None = None
    buy_price_cents: Cents
    store: str | None = None
    format: CopyFormat = CopyFormat.physical
    condition: CopyCondition | None = None
    sell_price_cents: Cents | None = None
    sell_date: date | None = None
    note: str | None = None
    won: bool = False
    traded: bool = False
    backup: bool = False
    loaned: bool = False


class CopyUpdate(BaseModel):
    buy_date: date | None = None
    buy_price_cents: Cents | None = None
    store: str | None = None
    format: CopyFormat | None = None
    condition: CopyCondition | None = None
    sell_price_cents: Cents | None = None
    sell_date: date | None = None
    note: str | None = None
    won: bool | None = None
    traded: bool | None = None
    backup: bool | None = None
    loaned: bool | None = None


class CopyRead(ApiModel):
    id: int
    buy_date: date | None
    buy_price_cents: int
    store: str | None
    format: CopyFormat
    condition: CopyCondition | None
    sell_price_cents: int | None
    sell_date: date | None
    note: str | None
    won: bool
    traded: bool
    backup: bool
    loaned: bool
    bundle_id: int | None
    reference_price_cents: int | None
    is_sold: bool
    days_owned: int | None = Field(description="None while the buy date is unknown")

    @classmethod
    def build(cls, copy: Copy, today: date) -> "CopyRead":
        days = ((copy.sell_date or today) - copy.buy_date).days if copy.buy_date else None
        return cls.model_validate({**copy.model_dump(), "is_sold": copy.is_sold, "days_owned": days})


class CopiesSummary(ApiModel):
    copies_count: int
    sold_copies: int
    owned_copies: int
    copies_paid_cents: int
    copies_received_cents: int
    first_bought_on: date | None
    sold: bool
    owned: bool
    formats: list[CopyFormat]
    stores: list[str]
    in_bundle: bool
    won: bool = False  # a copy was won (e.g. in a giveaway)
    traded: bool = False  # a copy was got in a trade
    backup: bool = False  # a copy is a backup copy
    loaned: bool = False  # a copy is loaned (borrowed)


# --- play links / hours -----------------------------------------------------------------------


class PlayLinkIn(BaseModel):
    hardware_id: int
    emulated: bool | None = None  # None = default from the device's category
    hours: Hours = 0


class PlayLinkRead(BaseModel):
    hardware_id: int
    hardware_name: str
    emulated: bool
    hours: float
    last_played_at: datetime | None

    @classmethod
    def build(cls, link: PlayLink) -> "PlayLinkRead":
        return cls(
            hardware_id=link.hardware_id,
            hardware_name=link.hardware.name,
            emulated=link.emulated,
            hours=calc.minutes_to_hours(link.minutes),
            last_played_at=link.last_played_at,
        )


class PlaySessionRead(BaseModel):
    id: int
    played_on: date
    hardware_id: int
    hardware_name: str
    hours: float


class PlaySessionUpdate(BaseModel):
    played_on: date | None = None
    hours: float | None = Field(None, gt=0)
    hardware_id: int | None = None


class HoursAdd(BaseModel):
    hours: float = Field(gt=0)
    hardware_id: int | None = None  # None = device used last for this game
    played_on: date | None = None
    log_session: bool = Field(True, description="also log the hours as a play session on `played_on` (or today)")


# --- DLC --------------------------------------------------------------------------------------


class DlcCreate(BaseModel):
    name: str = Field(min_length=1)
    buy_date: date | None = Field(None, description="needed unless the DLC was included with the game")
    store: str | None = None
    price_cents: Cents = Field(0, description="0 for DLC included with the game")
    steam_app_id: int | None = None
    rawg_id: int | None = None
    notes: str | None = None
    included: bool = False
    finished: bool = False
    finished_on: date | None = None


class DlcUpdate(BaseModel):
    name: str | None = Field(None, min_length=1)
    buy_date: date | None = None
    store: str | None = None
    price_cents: Cents | None = None
    steam_app_id: int | None = None
    rawg_id: int | None = None
    notes: str | None = None
    included: bool | None = None
    finished: bool | None = None
    finished_on: date | None = None


class DlcRead(ApiModel):
    id: int
    name: str
    buy_date: date | None
    store: str | None
    price_cents: int
    steam_app_id: int | None
    rawg_id: int | None
    notes: str | None
    included: bool
    finished: bool
    finished_on: date | None

    @classmethod
    def build(cls, dlc: Dlc) -> "DlcRead":
        return cls.model_validate(dlc)


# --- completions ------------------------------------------------------------------------------


class CompletionCreate(BaseModel):
    finished_on: date | None  # null = date unknown
    started_on: date | None = None
    hardware_id: int | None = None
    review: str | None = None
    note: str | None = None


class CompletionUpdate(BaseModel):
    finished_on: date | None = None
    started_on: date | None = None
    hardware_id: int | None = None
    review: str | None = None
    note: str | None = None


class CompletionRead(BaseModel):
    id: int
    finished_on: date | None
    started_on: date | None
    hardware_id: int | None
    hardware_name: str | None
    review: str | None
    note: str | None

    @classmethod
    def build(cls, c: Completion) -> "CompletionRead":
        return cls(
            id=c.id,
            finished_on=c.finished_on,
            started_on=c.started_on,
            hardware_id=c.hardware_id,
            hardware_name=c.hardware.name if c.hardware else None,
            review=c.review,
            note=c.note,
        )


# --- items ------------------------------------------------------------------------------------


class ItemCreate(BaseModel):
    category_id: int
    kind: ItemKind
    name: str = Field(min_length=1)
    status: GameStatus | None = None  # games: default backlog with a first copy, else wishlist
    rating: Stars | None = None
    notes: str | None = None
    steam_app_id: int | None = None
    ggdeals_slug: str | None = None
    target_price_cents: Cents | None = None
    first_copy: CopyCreate | None = None


class ItemUpdate(BaseModel):
    category_id: int | None = None
    name: str | None = Field(None, min_length=1)
    status: GameStatus | None = None
    finished_on: date | None = None  # used when setting status "finished" on a game without completions
    rating: Stars | None = None
    favorite: bool | None = None
    notes: str | None = None
    started_on: date | None = None
    last_played_on: date | None = None
    rawg_id: int | None = None
    summary: str | None = None
    release_date: date | None = None
    genres: str | None = None
    developer: str | None = None
    steam_app_id: int | None = None
    ggdeals_slug: str | None = None
    target_price_cents: Cents | None = None


class ValueRead(BaseModel):
    hours: float
    net_cost_cents: int
    cost_per_hour_cents: int | None
    worth_it: bool
    hours_to_break_even: float
    threshold_cph: int
    dlc_cost_cents: int
    total_paid_cents: int
    times_finished: int
    last_finished_on: date | None
    games_played_on: int
    emulated_games: int

    @classmethod
    def build(cls, value: calc.Value | None) -> "ValueRead | None":
        if value is None:
            return None
        return cls(hours=value.hours, **{k: v for k, v in vars(value).items() if k != "minutes"})


class ItemSummary(BaseModel):
    id: int
    category_id: int
    kind: ItemKind
    name: str
    status: GameStatus | None
    rating: float | None
    favorite: bool
    started_on: date | None
    last_played_on: date | None
    cover_path: str | None
    image_path: str | None
    target_price_cents: int | None
    release_date: date | None
    rawg_id: int | None
    title_key: str | None = Field(description="games with the same key are the same game on other platforms")
    rawg_title_key: str | None = Field(description="the same for the game's name on RAWG; matches title_key too")
    copies_summary: CopiesSummary
    devices: list[PlayLinkRead]
    value: ValueRead | None

    @classmethod
    def fields_for(cls, item: Item, global_break_even_cph: int) -> dict:
        stats = calc.copy_stats(item.copies)
        return {
            "id": item.id,
            "category_id": item.category_id,
            "kind": item.kind,
            "name": item.name,
            "status": item.status,
            "rating": half_to_stars(item.rating),
            "favorite": item.favorite,
            "started_on": item.started_on,
            "last_played_on": item.last_played_on,
            "cover_path": item.cover_path,
            "image_path": item.image_path,
            "target_price_cents": item.target_price_cents,
            "release_date": item.release_date,
            "rawg_id": item.rawg_id,
            "title_key": titles.title_key(item),
            "rawg_title_key": titles.rawg_title_key(item),
            "copies_summary": CopiesSummary(
                **vars(stats),
                formats=sorted({c.format for c in item.copies}),
                stores=sorted({c.store for c in item.copies if c.store}),
                in_bundle=any(c.bundle_id for c in item.copies),
                **{tag: any(getattr(c, tag) for c in item.copies) for tag in COPY_TAGS},
            ),
            "devices": [PlayLinkRead.build(link) for link in item.play_links],
            "value": ValueRead.build(calc.item_value(item, global_break_even_cph)),
        }

    @classmethod
    def build(cls, item: Item, global_break_even_cph: int) -> "ItemSummary":
        return cls(**cls.fields_for(item, global_break_even_cph))


class OtherPlatform(BaseModel):
    """The same game in another category (see app.titles)."""

    id: int
    category_id: int
    category_name: str
    status: GameStatus | None
    hours: float


class AllPlatforms(BaseModel):
    """One game's entries on all platforms together (see app/titles.py). Wishlist entries cost nothing and have no
    hours, so they're left out; "worth it" uses the break-even of the entry asked for."""

    entries: int
    total_paid_cents: int
    net_cost_cents: int
    hours: float
    cost_per_hour_cents: int | None
    worth_it: bool
    hours_to_break_even: float
    times_finished: int

    @classmethod
    def build(cls, games: list[Item], global_break_even_cph: int) -> "AllPlatforms":
        values = [v for v in (calc.game_value(g, global_break_even_cph) for g in games) if v is not None]
        threshold = calc.threshold_for(games[0], global_break_even_cph)
        net = sum(v.net_cost_cents for v in values)
        minutes = sum(v.minutes for v in values)
        return cls(
            entries=len(values),
            total_paid_cents=sum(v.total_paid_cents for v in values),
            net_cost_cents=net,
            hours=calc.minutes_to_hours(minutes),
            cost_per_hour_cents=calc.cost_per_hour(net, minutes),
            worth_it=calc.is_worth_it(net, minutes, threshold),
            hours_to_break_even=calc.hours_to_break_even(net, minutes, threshold),
            times_finished=sum(v.times_finished for v in values),
        )


class ItemRead(ItemSummary):
    notes: str | None
    rawg_slug: str | None
    summary: str | None
    genres: str | None
    developer: str | None
    steam_app_id: int | None
    ggdeals_slug: str | None
    deal_since: datetime | None
    created_at: datetime
    updated_at: datetime
    copies: list[CopyRead]
    dlcs: list[DlcRead]
    completions: list[CompletionRead]
    played_games: list[PlayLinkRead] = []  # hardware only: games played on this device (hardware_name = game name)
    other_platforms: list[OtherPlatform] = []  # games only: the same game in other categories
    all_platforms: AllPlatforms | None = None  # games on several platforms: this entry and the others together
    sessions: list[PlaySessionRead] = []  # games only, newest first
    unlogged_hours: float = Field(0, description="hours without a play session (logged before, or set directly)")
    worth_it_since: date | None = Field(None, description="the session's date that made the game worth it")
    worth_it_before_logging: bool = Field(False, description="its hours without a session already made it worth it")

    @classmethod
    def build(cls, item: Item, global_break_even_cph: int, today: date | None = None) -> "ItemRead":
        today = today or date.today()
        played = [
            PlayLinkRead(
                hardware_id=link.game_id,
                hardware_name=link.game.name,
                emulated=link.emulated,
                hours=calc.minutes_to_hours(link.minutes),
                last_played_at=link.last_played_at,
            )
            for link in item.device_links
        ]
        sessions = item.sessions if item.kind is ItemKind.game else []
        device_names = {link.hardware_id: link.hardware.name for link in item.play_links}
        since = calc.worth_it_since(item, global_break_even_cph)
        return cls(
            **cls.fields_for(item, global_break_even_cph),
            sessions=[
                PlaySessionRead(
                    id=s.id,
                    played_on=s.played_on,
                    hardware_id=s.hardware_id,
                    hardware_name=device_names.get(s.hardware_id) or s.hardware.name,
                    hours=calc.minutes_to_hours(s.minutes),
                )
                for s in sorted(sessions, key=lambda s: (s.played_on, s.id), reverse=True)
            ],
            unlogged_hours=calc.minutes_to_hours(max(0, calc.game_minutes(item) - sum(s.minutes for s in sessions))),
            worth_it_since=since.on,
            worth_it_before_logging=since.before_logging,
            notes=item.notes,
            rawg_slug=item.rawg_slug,
            summary=item.summary,
            genres=item.genres,
            developer=item.developer,
            steam_app_id=item.steam_app_id,
            ggdeals_slug=item.ggdeals_slug,
            deal_since=item.deal_since,
            created_at=item.created_at,
            updated_at=item.updated_at,
            copies=[CopyRead.build(c, today) for c in item.copies],
            dlcs=[DlcRead.build(d) for d in item.dlcs],
            completions=[CompletionRead.build(c) for c in item.completions],
            played_games=played,
        )


class HoursResult(BaseModel):
    item: ItemRead
    suggested_status: GameStatus | None


# --- bundles ----------------------------------------------------------------------------------


class NewBundleItem(BaseModel):
    category_id: int
    kind: ItemKind
    name: str = Field(min_length=1)


class BundleEntryIn(BaseModel):
    item_id: int | None = None
    new_item: NewBundleItem | None = None
    reference_price_cents: Cents | None = None
    buy_price_cents: Cents | None = None  # only for split mode "manual"
    format: CopyFormat = CopyFormat.physical
    condition: CopyCondition | None = None
    note: str | None = None

    @model_validator(mode="after")
    def _one_target(self):
        if (self.item_id is None) == (self.new_item is None):
            raise ValueError("give either item_id or new_item")
        return self


HttpUrl = Annotated[str, Field(pattern=r"^https?://\S+$", max_length=2000)]


class BundleCreate(BaseModel):
    name: str = Field(min_length=1)
    buy_date: date
    total_price_cents: Cents
    url: HttpUrl | None = None
    other_sales_cents: Cents = 0
    store: str | None = None
    split_mode: SplitMode | None = None  # None = default from settings
    notes: str | None = None
    entries: list[BundleEntryIn] = []  # may be empty, e.g. when all games of the bundle were sold


class BundleUpdate(BaseModel):
    name: str | None = Field(None, min_length=1)
    buy_date: date | None = None
    total_price_cents: Cents | None = None
    url: HttpUrl | None = None
    other_sales_cents: Cents | None = None
    store: str | None = None
    split_mode: SplitMode | None = None
    sold_as_bundle: bool | None = None
    sell_date: date | None = None
    sell_total_cents: Cents | None = None
    notes: str | None = None
    reference_prices: dict[int, Cents] | None = None  # copy_id → standalone value
    manual_shares: dict[int, Cents] | None = None  # copy_id → buy price (split mode "manual")
    new_entries: list[BundleEntryIn] = Field([], description="games or devices to add to the bundle")


class BundleCopyRead(BaseModel):
    copy_id: int
    item_id: int
    item_name: str
    kind: ItemKind
    reference_price_cents: int | None
    buy_price_cents: int
    sell_price_cents: int | None
    sell_date: date | None
    status: GameStatus | None
    cover_path: str | None
    image_path: str | None
    value: ValueRead | None = Field(description="the whole game or device, not only this copy")


class BundleRead(BaseModel):
    id: int
    name: str
    buy_date: date
    total_price_cents: int
    url: str | None
    other_sales_cents: int
    store: str | None
    split_mode: SplitMode
    sold_as_bundle: bool
    sell_date: date | None
    sell_total_cents: int | None
    notes: str | None
    copies: list[BundleCopyRead]
    sold_cents: int = Field(description="what the bundle's copies and untracked parts were sold for so far")
    value: ValueRead = Field(description="the bundle as one purchase; hours are those of its games")


class SplitPreviewIn(BaseModel):
    total_price_cents: Cents
    split_mode: SplitMode
    reference_prices: list[Cents | None] | None = None
    manual_shares: list[Cents | None] | None = None
    count: int | None = Field(None, gt=0)


class SplitPreviewOut(BaseModel):
    shares_cents: list[int]


# --- PC builds & parts ------------------------------------------------------------------------


class PcPartCreate(BaseModel):
    name: str = Field(min_length=1)
    category: PcPartCategory = PcPartCategory.other
    build_id: int | None = Field(None, description="ignored for a sold part: sold parts aren't in a build")
    buy_date: date
    used_until: date | None = None  # empty = still in use
    buy_price_cents: Cents
    sell_price_cents: Cents | None = None
    notes: str | None = None

    @model_validator(mode="after")
    def _dates_in_order(self):
        if self.used_until is not None and self.used_until < self.buy_date:
            raise ValueError("'used until' is before the buy date")
        return self


class PcPartUpdate(BaseModel):
    name: str | None = Field(None, min_length=1)
    category: PcPartCategory | None = None
    build_id: int | None = None
    buy_date: date | None = None
    used_until: date | None = None
    buy_price_cents: Cents | None = None
    sell_price_cents: Cents | None = None
    notes: str | None = None


class PcPartRead(BaseModel):
    id: int
    name: str
    category: PcPartCategory
    build_id: int | None
    build_name: str | None
    buy_date: date
    used_until: date | None
    buy_price_cents: int
    sell_price_cents: int | None
    notes: str | None
    purchase_id: int | None
    purchase_name: str | None = Field(description="bought together with other parts: buy price and date come from it")
    value_cents: int | None = Field(description="what the part alone was worth (splits its purchase proportionally)")
    sale_id: int | None
    sale_name: str | None = Field(description="sold together with other parts: the sell price comes from it")
    in_use: bool
    used_days: int = Field(description="from the buy date until 'used until', or today while in use")
    used_years: float
    net_cost_cents: int = Field(description="buy price minus sell price")
    cost_per_day_cents: int | None = Field(description="net cost per used day; null for less than a day")


class PcBuildCreate(BaseModel):
    name: str = Field(min_length=1)
    hardware_id: int | None = None
    notes: str | None = None


class PcBuildUpdate(BaseModel):
    name: str | None = Field(None, min_length=1)
    hardware_id: int | None = None
    notes: str | None = None


class PcBuildRead(BaseModel):
    id: int
    name: str
    hardware_id: int | None
    hardware_name: str | None
    notes: str | None
    parts: list[PcPartRead] = Field(description="its parts; sold parts aren't in a build")
    buy_price_cents: int
    first_bought_on: date | None
    used_until: date | None = Field(description="when the last part went out of use; null while a part is in use")
    in_use: bool
    hours: float | None = Field(description="game hours of the linked device")
    cost_per_hour_cents: int | None = Field(description="buy price of the parts per game hour")


class PcPurchasePartIn(BaseModel):
    id: int | None = Field(None, description="an existing part; without it a new part is created")
    name: str = Field(min_length=1)
    category: PcPartCategory = PcPartCategory.other
    value_cents: Cents | None = Field(None, description="what the part alone is worth (split mode proportional)")
    buy_price_cents: Cents | None = Field(None, description="its share (split mode manual)")
    build_id: int | None = None
    notes: str | None = None


class PcPurchaseIn(BaseModel):
    name: str = Field(min_length=1)
    buy_date: date
    total_price_cents: Cents
    store: str | None = None
    split_mode: SplitMode = SplitMode.equal
    notes: str | None = None
    parts: list[PcPurchasePartIn] = Field([], description="all parts; on update, parts left out stay without purchase")


class PcPurchaseRead(BaseModel):
    id: int
    name: str
    buy_date: date
    total_price_cents: int
    store: str | None
    split_mode: SplitMode
    notes: str | None
    parts: list[PcPartRead]
    sold_parts: int
    sold_cents: int = Field(description="what its parts were sold for so far")
    left_cents: int = Field(description="price minus sold so far (negative: the purchase made a profit)")


class PcSalePartIn(BaseModel):
    id: int
    sell_price_cents: Cents | None = Field(None, description="its share (split mode manual)")


class PcSaleIn(BaseModel):
    name: str | None = None
    sell_date: date
    total_price_cents: Cents
    split_mode: SplitMode = Field(SplitMode.proportional, description="proportional = by the parts' buy prices")
    notes: str | None = None
    parts: list[PcSalePartIn] = Field(min_length=1)


class PcSaleRead(BaseModel):
    id: int
    name: str | None
    sell_date: date
    total_price_cents: int
    split_mode: SplitMode
    notes: str | None
    parts: list[PcPartRead]


# --- camera gear ------------------------------------------------------------------------------


class CameraGearCreate(BaseModel):
    name: str = Field(min_length=1)
    category: CameraGearCategory = CameraGearCategory.other
    manufacturer: str | None = None
    buy_date: date | None = None
    buy_price_cents: Cents
    sell_date: date | None = None
    sell_price_cents: Cents | None = None
    notes: str | None = None

    @model_validator(mode="after")
    def _dates_in_order(self):
        check_buy_sell_dates(self.buy_date, self.sell_date)
        return self


class CameraGearUpdate(BaseModel):
    name: str | None = Field(None, min_length=1)
    category: CameraGearCategory | None = None
    manufacturer: str | None = None
    buy_date: date | None = None
    buy_price_cents: Cents | None = None
    sell_date: date | None = None
    sell_price_cents: Cents | None = None
    notes: str | None = None


class CameraGearRead(BaseModel):
    id: int
    name: str
    category: CameraGearCategory
    manufacturer: str | None
    buy_date: date | None
    buy_price_cents: int
    sell_date: date | None
    sell_price_cents: int | None
    notes: str | None
    sold: bool
    net_cost_cents: int = Field(description="buy price minus sell price")

    @classmethod
    def build(cls, gear: CameraGear) -> "CameraGearRead":
        return cls(
            **gear.model_dump(),
            sold=gear.sell_price_cents is not None,
            net_cost_cents=gear.buy_price_cents - (gear.sell_price_cents or 0),
        )


def check_buy_sell_dates(buy_date: date | None, sell_date: date | None) -> None:
    if buy_date is not None and sell_date is not None and sell_date < buy_date:
        raise ValueError("the sell date is before the buy date")


# --- mobile devices ---------------------------------------------------------------------------


class MobileDeviceCreate(BaseModel):
    category: MobileDeviceCategory
    manufacturer: str | None = None
    model: str = Field(min_length=1)
    release_date: date | None = None
    buy_date: date | None = None
    buy_price_cents: Cents
    sell_date: date | None = None
    sell_price_cents: Cents | None = None
    notes: str | None = None

    @model_validator(mode="after")
    def _dates_in_order(self):
        check_buy_sell_dates(self.buy_date, self.sell_date)
        return self


class MobileDeviceUpdate(BaseModel):
    category: MobileDeviceCategory | None = None
    manufacturer: str | None = None
    model: str | None = Field(None, min_length=1)
    release_date: date | None = None
    buy_date: date | None = None
    buy_price_cents: Cents | None = None
    sell_date: date | None = None
    sell_price_cents: Cents | None = None
    notes: str | None = None


class MobileDeviceRead(BaseModel):
    id: int
    category: MobileDeviceCategory
    manufacturer: str | None
    model: str
    release_date: date | None
    buy_date: date | None
    buy_price_cents: int
    sell_date: date | None
    sell_price_cents: int | None
    notes: str | None
    sold: bool
    net_cost_cents: int = Field(description="buy price minus sell price")
    used_days: int | None = Field(
        description="from the buy date until the sell date, or today if not sold; None if a date is unknown"
    )
    used_years: float | None
    cost_per_day_cents: int | None = Field(description="net cost per used day; None for less than a day")

    @classmethod
    def build(cls, device: MobileDevice, today: date) -> "MobileDeviceRead":
        sold = device.sell_price_cents is not None
        net_cost = device.buy_price_cents - (device.sell_price_cents or 0)
        until = device.sell_date or (None if sold else today)  # sold on an unknown date: no end
        used = pc.usage(device.buy_date, until, net_cost) if device.buy_date and until else None
        return cls(
            **device.model_dump(),
            sold=sold,
            net_cost_cents=net_cost,
            used_days=used.days if used else None,
            used_years=used.years if used else None,
            cost_per_day_cents=used.cost_per_day_cents if used else None,
        )
