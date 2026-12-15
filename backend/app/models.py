"""Database tables. See PLANNING.md §3 for the meaning of each field.

Conventions: money is stored as integer cents (`*_cents`), playtime as integer minutes,
ratings as half-stars (0–10). Derived values (costs, cost per hour, …) are never stored;
they are computed in `app.calc`.
"""

from datetime import UTC, date, datetime
from enum import StrEnum

from sqlalchemy import Column, ForeignKey, Integer
from sqlmodel import Field, Relationship, SQLModel


def utcnow() -> datetime:
    return datetime.now(UTC)


class CategoryType(StrEnum):
    platform = "platform"
    hardware_only = "hardware_only"


class CategoryIcon(StrEnum):
    """Sidebar icon of a category; stored as plain text so new icons need no migration."""

    pc = "pc"
    playstation = "playstation"
    ps4 = "ps4"
    ps5 = "ps5"
    nintendo = "nintendo"
    switch2 = "switch2"
    xbox = "xbox"
    xbox360 = "xbox360"
    xbox_one = "xbox_one"
    xbox_series = "xbox_series"
    handheld = "handheld"
    folder = "folder"


class ItemKind(StrEnum):
    game = "game"
    hardware = "hardware"


class GameStatus(StrEnum):
    wishlist = "wishlist"
    backlog = "backlog"
    playing = "playing"
    on_hold = "on_hold"
    played = "played"
    finished = "finished"
    abandoned = "abandoned"
    endless = "endless"
    not_redeemed = "not_redeemed"  # a bundle key that was sold without playing (see status.update_redeemed)


class CopyFormat(StrEnum):
    physical = "physical"
    digital = "digital"


class CopyCondition(StrEnum):
    new = "new"
    used = "used"


class SplitMode(StrEnum):
    proportional = "proportional"
    equal = "equal"
    manual = "manual"


class Setting(SQLModel, table=True):
    key: str = Field(primary_key=True)
    value: str


class Category(SQLModel, table=True):
    id: int | None = Field(default=None, primary_key=True)
    name: str = Field(unique=True)
    type: CategoryType = CategoryType.platform
    break_even_cph: int | None = None
    # use_alter breaks the category ↔ item foreign key cycle for table creation order
    default_device_id: int | None = Field(
        default=None,
        sa_column=Column(
            Integer,
            ForeignKey("item.id", use_alter=True, name="fk_category_default_device", ondelete="SET NULL"),
        ),
    )
    sort_order: int = 0
    icon: str | None = None  # a CategoryIcon; None = folder

    items: list["Item"] = Relationship(
        back_populates="category",
        sa_relationship_kwargs={"foreign_keys": "Item.category_id"},
    )


class Item(SQLModel, table=True):
    id: int | None = Field(default=None, primary_key=True)
    category_id: int = Field(foreign_key="category.id", index=True)
    kind: ItemKind
    name: str = Field(index=True)
    status: GameStatus | None = None  # games only
    started_on: date | None = None
    last_played_on: date | None = None
    rating: int | None = None  # half-stars 0–10, games only
    favorite: bool = False  # games only
    notes: str | None = None

    # metadata (games), filled from RAWG (rawg.io)
    rawg_id: int | None = None
    rawg_slug: str | None = None
    rawg_name: str | None = None  # RAWG's name for the game (its own may differ), to find it on other platforms
    summary: str | None = None
    release_date: date | None = None
    genres: str | None = None
    developer: str | None = None
    cover_path: str | None = None
    steam_app_id: int | None = None
    ggdeals_slug: str | None = None
    target_price_cents: int | None = None
    deal_since: datetime | None = None
    image_path: str | None = None

    created_at: datetime = Field(default_factory=utcnow)
    updated_at: datetime = Field(default_factory=utcnow, sa_column_kwargs={"onupdate": utcnow})

    category: Category = Relationship(
        back_populates="items",
        sa_relationship_kwargs={"foreign_keys": "Item.category_id"},
    )
    copies: list["Copy"] = Relationship(
        back_populates="item",
        sa_relationship_kwargs={"cascade": "all, delete-orphan", "order_by": "Copy.buy_date"},
    )
    play_links: list["PlayLink"] = Relationship(
        back_populates="game",
        sa_relationship_kwargs={"foreign_keys": "PlayLink.game_id", "cascade": "all, delete-orphan"},
    )
    device_links: list["PlayLink"] = Relationship(
        back_populates="hardware",
        sa_relationship_kwargs={"foreign_keys": "PlayLink.hardware_id"},
    )
    sessions: list["PlaySession"] = Relationship(
        back_populates="game",
        sa_relationship_kwargs={
            "foreign_keys": "PlaySession.game_id",
            "cascade": "all, delete-orphan",
            "order_by": "PlaySession.played_on",
        },
    )
    dlcs: list["Dlc"] = Relationship(
        back_populates="game",
        sa_relationship_kwargs={"cascade": "all, delete-orphan", "order_by": "Dlc.buy_date"},
    )
    completions: list["Completion"] = Relationship(
        back_populates="game",
        sa_relationship_kwargs={
            "foreign_keys": "Completion.item_id",
            "cascade": "all, delete-orphan",
            "order_by": "Completion.finished_on",
        },
    )


class Bundle(SQLModel, table=True):
    id: int | None = Field(default=None, primary_key=True)
    name: str
    buy_date: date
    total_price_cents: int
    url: str | None = None  # e.g. the bundle's store page
    # money from selling parts of the bundle that aren't tracked as games (e.g. resold keys); lowers what the
    # bundle's copies cost
    other_sales_cents: int = 0
    store: str | None = None
    split_mode: SplitMode = SplitMode.proportional
    sold_as_bundle: bool = False
    sell_date: date | None = None
    sell_total_cents: int | None = None
    notes: str | None = None

    copies: list["Copy"] = Relationship(
        back_populates="bundle",
        sa_relationship_kwargs={"order_by": "Copy.id"},
    )


# yes/no tags of a copy; an item's copies summary says for each whether any copy has it
COPY_TAGS = ("won", "traded", "backup", "loaned")


class Copy(SQLModel, table=True):
    id: int | None = Field(default=None, primary_key=True)
    item_id: int = Field(foreign_key="item.id", index=True, ondelete="CASCADE")
    buy_date: date | None = None  # None = unknown (e.g. imported from a CSV without buy dates)
    buy_price_cents: int
    store: str | None = None
    format: CopyFormat = CopyFormat.physical
    condition: CopyCondition | None = None
    sell_price_cents: int | None = None  # set = sold
    sell_date: date | None = None
    note: str | None = None
    won: bool = False  # e.g. in a giveaway
    traded: bool = False  # got in a trade
    loaned: bool = False  # borrowed: like a backup copy (free, not bought, never sold), but physical or digital
    backup: bool = False  # a free backup copy (e.g. a digital copy that came with the game): costs nothing, never sold
    bundle_id: int | None = Field(default=None, foreign_key="bundle.id", index=True, ondelete="CASCADE")
    reference_price_cents: int | None = None

    item: Item = Relationship(back_populates="copies")
    bundle: Bundle | None = Relationship(back_populates="copies")

    @property
    def is_sold(self) -> bool:
        return self.sell_price_cents is not None


class PlayLink(SQLModel, table=True):
    game_id: int = Field(foreign_key="item.id", primary_key=True, ondelete="CASCADE")
    hardware_id: int = Field(foreign_key="item.id", primary_key=True, ondelete="CASCADE")
    emulated: bool = False
    minutes: int = 0
    last_played_at: datetime | None = None

    game: Item = Relationship(
        back_populates="play_links",
        sa_relationship_kwargs={"foreign_keys": "PlayLink.game_id"},
    )
    hardware: Item = Relationship(
        back_populates="device_links",
        sa_relationship_kwargs={"foreign_keys": "PlayLink.hardware_id"},
    )


class PlaySession(SQLModel, table=True):
    """When hours were played (optional): each "+ hours" logs one, and its minutes are part of the device's total
    (`PlayLink.minutes`), which stays the source of hours. Hours without a session are allowed (e.g. from before
    sessions were logged, or set directly)."""

    id: int | None = Field(default=None, primary_key=True)
    game_id: int = Field(foreign_key="item.id", index=True, ondelete="CASCADE")
    hardware_id: int = Field(foreign_key="item.id", ondelete="CASCADE")
    played_on: date = Field(index=True)
    minutes: int

    game: Item = Relationship(back_populates="sessions", sa_relationship_kwargs={"foreign_keys": "PlaySession.game_id"})
    hardware: Item = Relationship(sa_relationship_kwargs={"foreign_keys": "PlaySession.hardware_id"})


class Dlc(SQLModel, table=True):
    id: int | None = Field(default=None, primary_key=True)
    game_id: int = Field(foreign_key="item.id", index=True, ondelete="CASCADE")
    name: str
    buy_date: date | None = None  # None only for DLC included with the game
    store: str | None = None
    price_cents: int
    steam_app_id: int | None = None
    rawg_id: int | None = None
    notes: str | None = None
    included: bool = False  # came with the game (e.g. in an edition): costs nothing, no buy date of its own
    finished: bool = False
    finished_on: date | None = None  # None = finished, date unknown

    game: Item = Relationship(back_populates="dlcs")


class Completion(SQLModel, table=True):
    id: int | None = Field(default=None, primary_key=True)
    item_id: int = Field(foreign_key="item.id", index=True, ondelete="CASCADE")
    finished_on: date | None = None  # None = finished, date unknown (e.g. imported)
    started_on: date | None = None
    hardware_id: int | None = Field(default=None, foreign_key="item.id", ondelete="SET NULL")
    review: str | None = None
    note: str | None = None

    game: Item = Relationship(
        back_populates="completions",
        sa_relationship_kwargs={"foreign_keys": "Completion.item_id"},
    )
    hardware: Item | None = Relationship(
        sa_relationship_kwargs={"foreign_keys": "Completion.hardware_id"},
    )


class PcBuild(SQLModel, table=True):
    """A PC build made of PC parts (separate from games and their hardware)."""

    id: int | None = Field(default=None, primary_key=True)
    name: str
    # the device the build is used as (its game hours), e.g. "Gaming PC"
    hardware_id: int | None = Field(default=None, foreign_key="item.id", ondelete="SET NULL")
    notes: str | None = None

    hardware: Item | None = Relationship()
    parts: list["PcPart"] = Relationship(
        back_populates="build",
        sa_relationship_kwargs={"order_by": "PcPart.buy_date"},
    )


class PcPartCategory(StrEnum):
    cpu = "cpu"
    gpu = "gpu"
    mainboard = "mainboard"
    memory = "memory"
    storage = "storage"
    power_supply = "power_supply"
    cooling = "cooling"
    case = "case"
    other = "other"


class PcPurchase(SQLModel, table=True):
    """Parts bought together, e.g. a whole PC: one price, split across the parts (like a game bundle)."""

    id: int | None = Field(default=None, primary_key=True)
    name: str
    buy_date: date
    total_price_cents: int
    store: str | None = None
    split_mode: SplitMode = SplitMode.equal
    notes: str | None = None

    parts: list["PcPart"] = Relationship(back_populates="purchase", sa_relationship_kwargs={"order_by": "PcPart.id"})


class PcSale(SQLModel, table=True):
    """Parts sold together: one price, split across the parts."""

    id: int | None = Field(default=None, primary_key=True)
    name: str | None = None
    sell_date: date
    total_price_cents: int
    split_mode: SplitMode = SplitMode.proportional  # proportional = by the parts' buy prices
    notes: str | None = None

    parts: list["PcPart"] = Relationship(back_populates="sale", sa_relationship_kwargs={"order_by": "PcPart.id"})


class PcPart(SQLModel, table=True):
    id: int | None = Field(default=None, primary_key=True)
    name: str
    category: PcPartCategory = PcPartCategory.other
    build_id: int | None = Field(default=None, foreign_key="pcbuild.id", index=True, ondelete="SET NULL")
    buy_date: date
    used_until: date | None = None  # None = still in use
    buy_price_cents: int  # set by the purchase when bought together
    sell_price_cents: int | None = None  # set by the sale when sold together
    notes: str | None = None
    purchase_id: int | None = Field(default=None, foreign_key="pcpurchase.id", index=True, ondelete="SET NULL")
    value_cents: int | None = None  # what the part alone was worth, for splitting its purchase proportionally
    sale_id: int | None = Field(default=None, foreign_key="pcsale.id", index=True, ondelete="SET NULL")

    build: PcBuild | None = Relationship(back_populates="parts")
    purchase: PcPurchase | None = Relationship(back_populates="parts")
    sale: PcSale | None = Relationship(back_populates="parts")


class CameraGearCategory(StrEnum):
    body = "body"
    lens = "lens"
    adapter = "adapter"
    other = "other"


class CameraGear(SQLModel, table=True):
    """Camera bodies, lenses and other camera gear (separate from games and their hardware)."""

    id: int | None = Field(default=None, primary_key=True)
    name: str
    category: CameraGearCategory = CameraGearCategory.other
    manufacturer: str | None = None
    buy_date: date | None = None  # None = unknown
    buy_price_cents: int
    sell_date: date | None = None
    sell_price_cents: int | None = None  # set = sold
    notes: str | None = None


class MobileDeviceCategory(StrEnum):
    phone = "phone"
    tablet = "tablet"
    laptop = "laptop"


class MobileDevice(SQLModel, table=True):
    """Mobile phones, tablets and laptops (separate from games and their hardware)."""

    id: int | None = Field(default=None, primary_key=True)
    category: MobileDeviceCategory
    manufacturer: str | None = None
    model: str
    release_date: date | None = None  # None = unknown
    buy_date: date | None = None  # None = unknown
    buy_price_cents: int
    sell_date: date | None = None
    sell_price_cents: int | None = None  # set = sold
    notes: str | None = None
