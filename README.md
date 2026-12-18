# Penny

A private, on-device personal finance app for Android, with a desktop companion planned.

Penny is bookkeeping only: it never moves money. It tracks a monthly spending pool, money owed to you, holdings, net worth, budgets, liabilities, projections and goals, and is meant to eventually replace a Google Sheets finance tracker.

> **Status:** early development. v1 (later pool + owed list) is in progress.

---

## Why Penny

- **Your data stays on your devices.** No accounts, no cloud. The only internet use is fetching share prices (tickers only).
- **Quick actions on the phone.** A home-screen widget logs spending from the "later" pool in one tap.
- **Built for a monthly routine.** Cycles run from payday to payday, with a monthly net-worth snapshot.

## Tech

| Area              | Choice                                                                     |
|-------------------|----------------------------------------------------------------------------|
| Platform          | Android (min SDK 37 / Android 17)                                          |
| Language          | Kotlin                                                                     |
| Package           | `com.penny`                                                                |
| Core logic        | Plain Kotlin module, no Android dependencies (reusable by the desktop app) |
| Desktop (planned) | Kotlin Multiplatform / Compose for Desktop                                 |
| Sync (planned)    | Phone ↔ desktop over home Wi-Fi only, paired by QR code                    |

### Data model in brief

- Amounts are stored in **cents** (integers, no floating point).
- Every change is an **event** in an append-only log, not a running balance. Undo, history, export and sync all build on this.
- Each event has a UUID, the ID of the device that made it, a timestamp plus counter, and the cycle it belongs to.
- Events are never deleted; removing something is its own event.

## Getting started

Requirements: Android Studio with JDK 17+, and the Android SDK for API 37 (compileSdk 37.2).

```bash
git clone https://github.com/HighOnMelatonin/Penny
cd Penny
./gradlew assembleDebug   # build the app (gradlew.bat on Windows)
./gradlew :core:test      # unit tests for the core logic
```

Open the project in Android Studio and run the `app` configuration on a device or emulator with Android 17 (API 37) or newer. Then add the **Penny** widget from the home-screen widget picker; tap it to set your first Later amount.

Main libraries: Jetpack Compose (Material 3), Glance for the widget, SQLDelight for storage, kotlinx-serialization for event payloads. Versions are in `gradle/libs.versions.toml`.

## Project structure

```
Penny/
├── core/                        # plain Kotlin/JVM, no Android dependencies
│   └── src/
│       ├── main/kotlin/com/penny/core/
│       │   ├── Cents.kt         # money as Long cents: parse, format, exact arithmetic
│       │   ├── Event.kt         # event + payload types, ledgers, log ordering
│       │   ├── PayloadCodec.kt  # payload <-> JSON
│       │   ├── Commands.kt      # user actions -> new events (withdraw, undo, reset, owed…)
│       │   └── Projection.kt    # totals computed from the log (later pool, owed list)
│       └── test/                # unit tests
├── app/                         # Android app (package com.penny)
│   └── src/main/
│       ├── java/com/penny/
│       │   ├── PennyApp.kt      # creates the database and event store
│       │   ├── MainActivity.kt  # main screen
│       │   ├── data/            # EventStore: append-only log on SQLite
│       │   ├── later/           # home-screen widget, Later dialog, shared actions
│       │   ├── owed/            # owed-to-me screen and actions
│       │   └── ui/theme/        # Compose theme
│       └── sqldelight/          # database schema (UPDATE/DELETE blocked by triggers)
└── desktop/                     # (planned) Compose for Desktop app
```

## Privacy

- No analytics, no ads, no account.
- No bank, brokerage or Singpass/Myinfo connections (a brokerage API is under review).
- Backups are local export files. Keep them safe: there is no cloud copy.

## License


---

## Roadmap

### Rules for every phase
- Data stays on the user's own devices. The only internet use is fetching share prices (tickers only). Devices sync with each other only over home Wi-Fi (see "Sync and desktop").
- Money never moves; Penny is bookkeeping only.
- Amounts are stored in cents. Every change is recorded as an action (event log), not a running balance, so undo, history, export and sync keep working.
- Every event carries: a unique ID (UUID), the ID of the device that made it, a timestamp (plus a counter for ordering), and the cycle it belongs to. Events are never deleted; removing something is its own event. (Needed from v1 so sync can be added later without migrating data.)
- Core logic (event log, cents, cycles, totals) lives in a plain Kotlin module with no Android dependencies, so a desktop app can reuse it.
- Separate ledgers for "me" and "family"; they never mix in totals.
- Monthly cycle runs from payday to the day before the next payday.

### v1 — Later pool + owed list *(in progress)*
**Scope**
- Home-screen widget showing what's left in the later pool, with −$100 and Undo buttons.
- Pop-up for custom amounts and a manual reset at the start of each cycle.
- Owed-to-me list: club claims and loans to friends (who, amount, date, settled).
- Interest is ignored; leftover later-pool money returns to savings each month (no rollover).

**Done when**
- Widget updates right away after −$100, a custom amount or Undo, and survives a phone restart.
- Reset starts a new cycle with the set amount; the previous cycle's history stays.
- Owed items can be added, marked settled, and totaled.
- Events are stored with the sync-ready fields listed in the rules above.

**Out of scope:** bank or statement import, automatic reset, reminders, sync, desktop.

### v2 — Holdings, balances and automatic net-worth snapshots
**Scope**
- Holdings: ticker, quantity, cost price, owner (me / family), currency. Prices fetched online.
- Per holding, also recorded: dividend rate (user-entered yield or $ per share, and payout frequency) and the costs of trading it: brokerage fee, exchange/clearing fees, FX conversion fee for non-SGD holdings, and dividend withholding tax where it applies (e.g. US stocks). These are data only; the calculator that uses them lives in v5 Plans.
- Balances: funds (e.g. money-market or robo-advisor funds), cash not for spending, CPF.
- CPF is entered manually in the monthly snapshot: one total, or OA / SA / MA if a split is wanted, copied from the CPF app.
- Liquidity grouping: investable / cash / semi-liquid, with % split.
- Snapshot on payday: Penny calculates and saves net worth; the user confirms or edits the manual balances.
- Net-worth history chart.

**Done when**
- The monthly snapshot needs only the manual balances typed in; everything else is calculated.
- The net worth matches the sheet's figure for the same month.
- Family totals never appear in "my" net worth.
- Every holding can store its dividend rate and fee/tax settings, and edits are recorded as events.

**Out of scope:** brokerage API connections (under review), Singpass/Myinfo, live price alerts, buying or selling.

### Sync and desktop *(from around v2–v3)*
**Why:** heavy-typing and big-screen work (monthly snapshot, budget setup, projections, goals, sheet import, charts) is easier on a desktop; quick actions (widget, owed list) stay on the phone.

**Scope**
- Desktop app sharing the core Kotlin module (Kotlin Multiplatform / Compose for Desktop).
- Two-way sync between phone and desktop over home Wi-Fi only; nothing goes over the internet.
- Devices find each other on the local network and are paired once by scanning a QR code, which also sets up the encryption key.
- Sync = each side sends the events the other is missing; merge is the union of both logs with duplicates dropped, ordered by timestamp/counter with device ID as tie-breaker.
- Manual balances edited on both devices: newer edit wins (or show both and let the user pick).
- Fallback: manual export/import of the backup file.

**Done when**
- An action made on either device, including offline, appears on the other after the next sync, with identical totals on both.
- An offline action made before a reset on the other device lands in the correct cycle.
- Removed events stay removed after syncing.

**Out of scope:** sync away from home, cloud services, a self-hosted server.

### v3 — Monthly budget
**Scope**
- Budget screen in the style of the spreadsheet's budget tab: income lines → Needs / Wants / Savings → Remaining.
- Recurring needs (e.g. subscriptions) fill in automatically each month.
- The later pool is shown as part of Wants and uses v1's numbers.
- Month-by-month history and a simple trend of spending against budget.
- Occasional overspending reminder (local notification) when Remaining goes negative.

**Done when**
- A month can be set up in under a minute, using last month as a template.
- Remaining is correct and matches the sheet's logic (income − all allocations).

**Out of scope:** tracking each transaction, categorising receipts, reading bank statements.

### v4 — Liabilities and projections
**Scope**
- Liabilities: projected costs owed with no fixed payment plan and no interest (e.g. tuition fees, living costs).
- Cash-flow plan (from the spreadsheet's cash-flow table), per month: gross salary → take-home after CPF (80%) → minus rental/utilities, liability payment, lifestyle spending → savings, which roll over to the next month. Salary steps up over time; age is marked yearly.
- CPF balance grows by 37% of gross (20% employee + 17% employer), added to the current CPF balance.
- Penny fills in the liability payment column and shows the payoff date.
- Projection scenarios: user-defined target growth rates plus monthly input amounts (not market data). They start from the latest snapshot and are compared side by side, including the liability payoff timeline.
- Payment planning is plain deterministic code, no ML: a month-by-month simulation. Because liabilities carry no interest, payoff order doesn't change total cost, so the user's priority order is used as-is.

**Done when**
- Changing any input (salary, rent, payment amount, growth rate) updates the payoff date and every scenario right away.
- The cash-flow plan reproduces the spreadsheet's cash-flow table.

**Out of scope:** tax calculation, market-based return forecasts, investment advice, ML models.

### v5 — Goals, retirement and plans
**Scope — goals**
- Goals with title, term (short / medium / long), target date and cost.
- Funding by earmarked buckets: a virtual amount from savings is set aside for each goal; money doesn't move.
- Split setting: the user chooses a % or $ split of monthly savings between liabilities and goals.
- Optional "suggest a split": Penny simulates every split from 0% to 100% (1% steps) and suggests the one that meets goal dates while paying liabilities off soonest. Still plain simulation, no ML.
- Each goal shows progress, the amount still needed, and the projected date at the current contribution rate.
- Finished goals are archived with the date they were reached.

**Scope — retirement**
- Target amount and target year.
- On-track check: shows whether each v4 projection scenario reaches the target by the target year.
- Required savings: the monthly amount needed to reach the target.
- Includes CPF: CPF balance and contributions (from v4) count toward retirement.
- Drawdown phase: models withdrawals after retiring and shows how long the money lasts.
- Customisable emergency buffer: a user-set amount kept aside that isn't counted toward goals or retirement.

**Scope — plans (decision what-ifs)**
- A plan = one upcoming cost (e.g. $2,800 due in two years) plus one or more funding options to compare.
- Funding options: cash already earmarked, future income (e.g. a summer job or part-time work: amount, months), selling holdings, and loans.
- Loan calculator, two types:
    - Instalment loan: amount, tenor, flat rate → monthly payment, total interest, EIR (e.g. $3,000 / 24 mo / 1.28% flat → $128.20/mo, $76.80 interest).
    - Balloon / balance transfer: amount, tenor, % repaid monthly, processing fee → monthly payment, final lump sum, EIR (e.g. $3,000 / 12 mo / 3% / $57 fee → $90/mo, $2,010 final, EIR 2.30%).
- Investment calculator: uses each holding's v2 dividend rate and fee/tax settings to show expected dividends over a period, the net amount from selling (after brokerage, exchange and FX fees), dividend withholding tax, and the net result of borrowing to invest or selling to fund a cost (e.g. selling $20,000 of shares vs a 2.30% EIR loan).
- Pulls real numbers: holdings, dividend rates, fees and cash from v2, monthly spare cash and allowance/income from the v3 budget, emergency buffer from v5, liabilities from v4.
- Month-by-month cash-flow timeline per option, with user-marked dates (e.g. a contract ending or a new job starting) so payments before/after each date are visible.
- Warnings: emergency buffer dips below its set amount; a large payment falls in a month with no income; an earmarked fund doesn't cover its cost; loan payments exceed monthly spare cash.
- Side-by-side comparison of options: total cost, lowest cash balance, months with payments, payoff date.
- Selling holdings uses v4's user-set growth rates for the "keep invested" comparison, not market forecasts.
- Adopting a plan creates the matching goal bucket and/or a liability with a fixed payment schedule (the first interest-bearing liability → avalanche rule applies).

**Done when**
- Earmarked buckets can never add up to more than the savings available, and Penny warns if they would.
- Changing the split, a goal or a retirement input updates progress, projected dates and the on-track result right away.
- The emergency buffer is subtracted before any goal or retirement figure is calculated.
- The loan calculator reproduces a bank's published loan calculator for both examples above (monthly, final payment, fee/interest, EIR to 0.01%).
- The investment calculator's sale proceeds and dividends use each holding's v2 settings, and change right away when those settings are edited.
- Changing any plan input, or a new snapshot/budget month, updates every option's timeline and warnings right away.

**Out of scope:** CPF LIFE payout modelling, inflation-adjusted planning, insurance planning, a chat/AI assistant (would need data to leave the device), recommendations of which option to pick, applying for loans, fetching dividend rates or fee schedules online. (Each can become a later phase.)

### Before retiring the sheet
- Import the spreadsheet's snapshot history, holdings, budget tabs and goals.
- Optional: a one-off import of CPF transaction history.
- Local backup/export file. This is required before the sheet is retired, because all data lives only on the user's devices.

**Done when:** every number in the sheet's latest month can be found in Penny, and a restore from backup on a fresh install brings everything back.

### Decisions
- Data stays on the user's own devices; share prices are the only internet use. *(Updated 9 Dec 2026: replaces "fully local on the phone" to allow home-Wi-Fi sync with a desktop.)*
- Phone ↔ desktop sync is two-way, home Wi-Fi only.
- Min SDK 37 (Android 17): Penny is for the user's own phone only. Lower it if it ever needs to run on an older phone. *(Updated 9 Dec 2026: was 26.)*
- Interest is ignored for the later pool.
- No Singpass / Myinfo integration: it needs an ACRA-registered organisation and onboarding approval, Singpass can't be the only input method, and FAPI 2.0 implies a server, which conflicts with keeping data on the user's devices.
- Goals use earmarked buckets; savings are split between liabilities and goals by a user-set % or $.
- No ML for payment planning: the current liabilities are interest-free, so deterministic simulation is enough. If an interest-bearing liability is ever added, pay the highest rate first (avalanche).
- Plans (decision what-ifs) go in v5 and pull real numbers from v2–v5 rather than manual entry only. *(10 Dec 2026)*
- Dividend rates and trading fees/taxes are recorded per holding in v2; the investment calculator interface lives in v5 Plans. *(10 Dec 2026)*

