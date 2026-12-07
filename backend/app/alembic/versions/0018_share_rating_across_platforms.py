"""share rating and heart across platforms

Revision ID: 0018
Revises: 0017
Create Date: 2026-12-07 12:00:00

Data only: a game's owned entries on several platforms (the same name, its own or RAWG's, or the same RAWG game; see
app/titles.py) get one rating and heart, as they do from 0.2.20 on when either is changed. The rating of the most
recently changed entry that has one wins; the heart is set if any entry has it. Wishlist entries stay as they are.
"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

from app.names import name_key

revision: str = '0018'
down_revision: str | None = '0017'
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    conn = op.get_bind()
    games = conn.execute(
        sa.text(
            "SELECT id, name, rawg_name, rawg_id, rating, favorite, updated_at FROM item"
            " WHERE kind = 'game' AND (status IS NULL OR status != 'wishlist')"
        )
    ).all()

    # group the entries: union-find over their name keys and RAWG ids
    parent = {g.id: g.id for g in games}

    def root(i: int) -> int:
        while parent[i] != i:
            parent[i] = parent[parent[i]]
            i = parent[i]
        return i

    first_with: dict[str, int] = {}
    for g in games:
        keys = {f"name:{name_key(g.name)}"} | ({f"name:{name_key(g.rawg_name)}"} if g.rawg_name else set())
        keys |= {f"rawg:{g.rawg_id}"} if g.rawg_id else set()
        for key in keys:
            if key in first_with:
                parent[root(g.id)] = root(first_with[key])
            else:
                first_with[key] = g.id

    groups: dict[int, list] = {}
    for g in games:
        groups.setdefault(root(g.id), []).append(g)
    for entries in groups.values():
        if len(entries) < 2:
            continue
        rated = sorted((g for g in entries if g.rating is not None), key=lambda g: str(g.updated_at), reverse=True)
        rating = rated[0].rating if rated else None
        favorite = any(g.favorite for g in entries)
        conn.execute(
            sa.text("UPDATE item SET rating = :rating, favorite = :favorite WHERE id IN :ids").bindparams(
                sa.bindparam("ids", expanding=True)
            ),
            {"rating": rating, "favorite": favorite, "ids": [g.id for g in entries]},
        )


def downgrade() -> None:
    pass  # the ratings before can't be told apart any more
