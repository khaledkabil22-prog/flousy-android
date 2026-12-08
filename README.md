# Flousy for Android

Arabic RTL expense tracker with home-screen widgets.

- Household list: tick an item (strikethrough), small delete button per item, and a + button that opens a small add-item dialog. Data lives in one shared store so the app and the widget always agree.
- Budget widget: the month's budget, what was spent, what is left, with a progress bar.
- Expenses: add, list, daily and monthly totals, empty states.
- Income: record by day, week or month with totals for today, this week and this month.
- Budget is set in the app (settings) and shows on the widget.

Built with Kotlin, plain Android framework views (no third-party libraries), minSdk 24, targetSdk 34.

## Build

    gradle assembleDebug

## Tests

Widget RemoteViews are covered by Robolectric tests that inflate each widget layout and assert the
texts, visibility and progress they show:

    gradle testDebugUnitTest
