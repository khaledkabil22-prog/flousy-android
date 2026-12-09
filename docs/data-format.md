# Flousy data format (data.json)

What the app reads and writes in the private `flousy-data` repo. Additive only: unknown keys are
ignored, missing keys keep their defaults.

**The `version` field is not a gate and nobody bumps it.** The app reads whatever `version` says and
reads `categories`, `budgets`, `category` and `subcategory` whenever they are present. A file with
categories at `version: 2` is read normally. Leaving the version alone is the rule on both sides.

## Categories

The starter set ships with the app at `app/src/main/assets/categories.json`, and that file is the one
list both sides use: the app bundles it, the pricing side reads it from the repo. A flat list of
parent categories, each with its own subcategories. Ids are lowercase ASCII, stable forever; the
Arabic names are display only and may be renamed.

The pricing side only ever adds an id when nothing in this list fits, and when it does it adds it to
this same file. data.json may carry a `categories` list; if it does, the app merges it over the
starter set, so a new id works before a new app build ships.

```json
"categories": [
  { "id": "food",  "name": "أكل وشرب", "subs": [ { "id": "grocery", "name": "بقالة" },
                                                 { "id": "coffee",  "name": "قهوة" } ] },
  { "id": "transport", "name": "مواصلات", "subs": [ { "id": "taxi", "name": "تاكسي" } ] }
]
```

Fuel is its own type (`fuel`, "بنزين"), not a subcategory of transport: he does not count petrol as
transport.

## An expense

```json
{ "id": 1734000000000, "title": "قهوة", "amount": 35, "at": 1734000000000,
  "category": "food", "subcategory": "coffee" }
```

* `category` is the parent id. `subcategory` is a sub id inside that parent, or `""` when the
  expense sits on the parent itself.
* Both are optional. Missing or unknown ids are shown as "حاجات تانية" and never invent a category.
* Who owns a tag: the file does. The phone only keeps its own category when it set that tag after
  its last successful sync, so a phone holding an older value never writes it back over a newer one.
  The app also writes `category_at` (when the phone set the tag, 0 when it never did); it is
  additive and safe to ignore.
* `lines` (optional) is what was bought inside the movement, one row per item:
  `{ "name": "لبن بخيره", "quantity": 1, "unit": "500 مل", "price": 27.0 }`. `price` is the unit
  price in EGP, `quantity` how many. The app only reads this; it never writes or edits it, so a row
  that carries `lines` keeps them through every sync. The app shows the items, their unit prices,
  the sum of the lines, and the movement's own amount; it never adjusts either to match the other.
* Old rows carry a free-text `category` (a display name, not an id). The app treats an unknown
  value as a parent category with that literal name, so nothing is lost and nothing is rewritten.

## Budgets

```json
"budgets": [
  { "category": "",       "limit": 4500, "month": "2026-12", "set_at": 1734000000000 },
  { "category": "food",   "limit": 1500, "month": "2026-12", "set_at": 1734000000000 }
]
```

* One row per limit change. `category` empty means the overall monthly limit.
* `month` is the month the limit applies from, `yyyy-MM`. A change made in December writes a row
  for December and leaves November's row untouched, so past months keep the limit they had.
* The limit in force for a month is the row with that month, or the newest row before it.

## Household items

`price`, `price_source`, `price_by`, `price_updated_at`, `needs_price`, `done`, plus
`prev_price` and `prev_price_at`: the price before the last change, used to show
"بقى 25 ج.م بعد ما كان 23 ج.م". Never write `prev_price` by hand; the app keeps it.

## Prices (prices.json)

What things actually cost him, so a later shopping list starts from his own numbers instead of a
guess. One line per item bought, newest appended at the end; nothing is ever rewritten in place.

```json
{ "item": "لبن بخيره", "unit": "500 مل", "quantity": 1, "price": 27.0,
  "shop": "ماركت النحاس", "place": "القنطرة شرق", "date": "2026-12-09",
  "source": "receipt", "total": 27.0 }
```

* `price` is the unit price in EGP; `quantity` is how many, and `total` is price times quantity.
* `shop` and `place` are `null` when he gave the price by word rather than on a receipt;
  `source` is `receipt` or `verbal`.
* The newest entry for an item is his current price for it.

