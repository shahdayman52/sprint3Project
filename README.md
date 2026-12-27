# Shahn Bill Reminders

Shahn's nightly bill reminder batch in Java 21: it loads customers, bills and payments, decides how every bill
ends tonight, sends the reminders and prints a night report.

Repository: https://github.com/shahdayman52/sprint3Project

## Team
| Member | Role | Part |
|---|---|---|
| Shahd | Team lead | Shared contract, `BillOutcome`, `App`, README, merges, submission |
| Sherif | Domain builder | `Biller`, `Bill` |
| Ziad | Repository and loading | `InMemoryRepository`, `BatchLoader` |
| Haidy | Service builder | `ReminderService`: the rules and the nightly run |
| Roqaya | Messages | `ReminderMessages`, report format tests |
| Mohraeel | Concurrency builder | `BillerChecks` with virtual threads |
| Kareem | Test lead | End-to-end tests, checking that every rule is covered |

Everything here is fictional: customers, phone numbers and bills.

## Run it
- IntelliJ: File > Open > the folder with pom.xml, then run `App` and the tests.
- Terminal: `mvn test` and `mvn -q compile exec:java` (arguments: data folder, run date; defaults `data` and `2026-12-20`).
- Java 21 or newer. Money is in piastres (`long`), never `double`.

## Billers
| Code in bills.csv | Display name | Grace days | Late fee |
|---|---|---|---|
| ELECTRICITY | Electricity | 3 | 30.00 EGP (3000 piastres) |
| WATER | Water | 5 | 15.00 EGP (1500 piastres) |
| GAS | Gas | 3 | 20.00 EGP (2000 piastres) |
| INTERNET | Internet | 0 | 25.00 EGP (2500 piastres) |
| MOBILE | Mobile | 0 | 10.00 EGP (1000 piastres) |

`Biller.fromCode` trims and ignores case: ` electricity ` is ELECTRICITY. Anything else (for example `ELECTRICTY`) is `Optional.empty()`.

## Deciding a bill (in this order)
Fee date = due date + the biller's grace days. Tonight = `LocalDate.now(clock)`.
1. A payment exists and was made on or before the fee date: `Paid`.
2. A payment exists and was made after the fee date: `PaidLate`, with the biller's late fee.
3. No payment, and the customer is unknown, opted out, or has no phone: `Skipped`, with the reason. No message.
4. No payment, and tonight is after the fee date: `Overdue`, with the days late (tonight minus the due date) and the late fee. Reminder.
5. No payment, and the fee date is tonight or at most 3 days away: `DueSoon`, with the days left (fee date minus tonight). Reminder.
6. Anything else: `NotDue`. No message.

Late fees in the report = the fees of every `PaidLate` and `Overdue` bill.

## Broken bill lines
A line whose biller is unknown, or whose amount is 0 or less, is not loaded. Record `bills.csv line N: reason`
(N = the line number in the file, header = line 1) and go on with the next line.

## Messages (use text blocks; %s and %d as in String.formatted)
DueSoon:
```
Shahn: your %s bill %s of %s EGP is due %s.
Pay by %s to avoid a %s EGP late fee.
```
(display name, bill id, amount, `today` / `in 1 day` / `in N days`, fee date as yyyy-MM-dd, late fee)

Overdue:
```
Shahn: your %s bill %s of %s EGP is %d days late.
A late fee of %s EGP applies. Pay in the Shahn app today.
```
(display name, bill id, amount, days late, late fee). Amounts use `NightReport.egp(...)`, for example `415.00`.

## Part 4
Before a reminder is sent, `FakeBillerGateway.isStillOpen(billId)` asks the biller whether the bill is still open (200 ms a call). A bill that is no longer open was paid at a branch today: it becomes `Paid` with channel `BRANCH` and gets no message. Run the checks in parallel with virtual threads and put the time they took in the report.

## Tests every team must have (at least 10 in total)
- each of the six outcomes, with a fixed `Clock`
- rule order: a paid bill of an opted-out customer is `Paid`
- a fee date that is exactly tonight (`DueSoon`, 0 days, "is due today")
- a broken line is rejected with its line number, and the batch goes on
- the exact text of both messages, checked through a `Notifier` lambda that records messages in a list
- the full night report for the real data in `data/`

## Parallel biller checks (sequential vs parallel)
Before a reminder goes out, BillerChecks asks the biller whether the bill is still open. Every call to FakeBillerGateway takes about 200 ms, and the night has 9 such checks (7 reminders plus B-1014 and B-1015, which were paid at a branch).

| How | Time for 9 checks |
|---|---|
| One by one (a simple loop) | about 1800 ms (9 x 200 ms) |
| All at the same time (`BillerChecks`, virtual threads) | about 215 ms (one call, plus a little overhead) |

The parallel way is about 8 times faster. The checks only wait for the biller (they do not use the CPU), so one virtual thread per call is cheap, and all 9 waits happen together. BillerChecks submits all the calls first, then reads the futures in the same order as the bill ids, so the answers always come back in the order of the bills, even if an earlier call is slower. The time in the last line of the night report is measured with System.nanoTime(), because the Clock of the batch is fixed and would always show 0 ms.

(Measured on one machine with 3 runs: 1801-1803 ms one by one, 214-218 ms in parallel. Your own numbers can be a little different; they come from the last line of night-report.txt.)
