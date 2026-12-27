# Team Plan: Shahn Bill Reminders

Seven members: Shahd, Sherif, Ziad, Haidy, Roqaya, Mohraeel, Kareem.
Final ZIP is due **tonight, Sunday 27 December 2026, 11:59 PM Cairo**. Internal target: submitted by 22:30.

## 1. How we avoid blocking each other

1. **Contract first.** Shahd merges one small PR containing every shared type and method signature (section 3). After that, everyone's code compiles against everyone else's, even while bodies still throw `"TODO"`.
2. **One owner per file.** Only the owner edits a file. If you need a change in someone else's file, ask them.
3. **Small foundations go first.** `Biller`, `Bill` and `InMemoryRepository` are short but needed at run time by nearly every test, so Sherif and Ziad merge them before anything else.

## 2. Who does what

| Member | Role | Owns (main) | Owns (tests) | Branch |
|---|---|---|---|---|
| **Shahd** | Team lead | `BillOutcome`, contract stubs, `App`, `README.md`, `pom.xml`, merges, ZIP | `BillOutcomeTest` | `feature/contract`, then `feature/app` |
| **Sherif** | Domain builder | `Biller`, `Bill` | `BillerTest`, `BillTest` | `feature/domain` |
| **Ziad** | Repository and loading | `InMemoryRepository`, `BatchLoader` | `InMemoryRepositoryTest`, `BatchLoaderTest` | `feature/repository`, then `feature/loader` |
| **Haidy** | Service builder | `ReminderService`: `decide()`, then `run()` | `ReminderServiceTest` | `feature/decide`, then `feature/run` |
| **Roqaya** | Messages | `ReminderMessages` | `ReminderMessagesTest`, `NightReportTest` | `feature/messages` |
| **Mohraeel** | Concurrency builder | `BillerChecks` | `BillerChecksTest` | `feature/biller-checks` |
| **Kareem** | Test lead | none | `NightBatchTest` (end to end), rule-breaking check | `feature/batch-tests` |

Given files nobody changes: `CsvFiles`, `CsvFilesTest`, `Notifier`, `ConsoleNotifier`, `BillerGateway`, `FakeBillerGateway`, `NightReport`, `Repository`, `Customer`, `Payment`, and everything in `data/`.

## 3. The contract (Shahd, first PR)

`BatchLoader`, `BillerChecks` and `ReminderMessages` are our additions. They split the work so that three people never edit `ReminderService` together.

```java
// domain/BillOutcome.java: complete in this PR
public sealed interface BillOutcome {
    Bill bill();

    record Paid(Bill bill, LocalDate paidOn, String channel) implements BillOutcome {}
    record PaidLate(Bill bill, LocalDate paidOn, long lateFeePiastres) implements BillOutcome {}
    record DueSoon(Bill bill, long daysLeft, LocalDate feeDate) implements BillOutcome {}
    record Overdue(Bill bill, long daysLate, long lateFeePiastres) implements BillOutcome {}
    record Skipped(Bill bill, String reason) implements BillOutcome {}
    record NotDue(Bill bill) implements BillOutcome {}

    /** True for DueSoon and Overdue. An exhaustive switch, no default. */
    default boolean needsReminder() { ... }
}

// io/BatchLoader.java: body by Ziad
public final class BatchLoader {
    public record BatchData(Repository<Customer, String> customers, Repository<Bill, String> bills,
                            Repository<Payment, String> payments,   // keyed by billId
                            int linesRead, List<String> rejectedLines) {}
    public static BatchData load(Path dataFolder) throws IOException
}

// gateway/BillerChecks.java: body by Mohraeel
public class BillerChecks {
    public record Result(List<Boolean> stillOpen, Duration took) {}   // same order as billIds
    public BillerChecks(BillerGateway gateway)
    public Result check(List<String> billIds)
}

// service/ReminderMessages.java: body by Roqaya
final class ReminderMessages {
    static String textFor(BillOutcome outcome)   // IllegalArgumentException if no reminder is needed
}

// service/ReminderService.java: bodies by Haidy
public BillOutcome decide(Bill bill)
public String message(BillOutcome outcome) { return ReminderMessages.textFor(outcome); }   // done in this PR
public NightReport run(List<Bill> bills, int linesRead, List<String> rejectedLines)
```

After this PR merges, a signature changes only if the whole team is told.

## 4. Tasks and definition of done

### Shahd: lead, contract, app
- Create the GitHub repository with `shahn-reminders/` as its root; add all members and the coach; protect `main` (one approval required).
- Merge the contract PR.
- `App`: load, build the service with `ConsoleNotifier` and `FakeBillerGateway`, run, print each rejected line, then print the report.
- README: repository link, members and roles. Then `night-report.txt`, the test screenshot and the ZIP.
- **Done when:** `mvn -q compile exec:java` prints the numbers in section 6.

### Sherif: domain (merge early)
- `Biller`: constructor with display name, grace days, late fee in piastres; `fromCode` trims, ignores case (`toUpperCase(Locale.ROOT)`), returns `Optional`, and never throws, including for `null`.
- `Bill`: compact constructor throws `IllegalArgumentException` for a missing id, customer, biller or due date, or an amount of 0 or less. The amount message must be exactly `amount must be more than 0`, because the loader prints it.
- **Done when:** tests cover all five billers, `"electricity "`, `"ELECTRICTY"`, `null`, and amounts 0 and -5000.
- Then: review early PRs, and pair with Kareem on the rule-breaking check.

### Ziad: repository (merge early), then loader
- `InMemoryRepository`: a `LinkedHashMap` filled through the key function; same id replaces; `findAll()` returns `List.copyOf(...)`.
- `BatchLoader`: read the three files with `CsvFiles`. For a broken bill line, record `bills.csv line N: reason` using `row.lineNumber()` and continue.
- `linesRead` counts all bill lines, including rejected ones (26).
- A non-numeric amount or bad date must also be rejected, not crash the batch. `DateTimeParseException` is not an `IllegalArgumentException`, so catch it separately.
- **Done when:** real data gives 24 bills and exactly the two rejected lines in section 6.

### Haidy: decide(), then run()
- `decide()`: the six rules in order; fee date = due date + grace days; tonight = `runDate()`; days from `ChronoUnit.DAYS.between`; `Optional` from the repositories, never `null`.
- `run()`: decide every bill; collect those with `needsReminder()`; check them in one `BillerChecks` call; turn closed ones into `Paid(bill, runDate(), "BRANCH")`; send the rest through the `Notifier`; count with an exhaustive switch.
- Late fees are summed **after** the biller checks, so B-1014 adds no fee.
- **Done when:** `ReminderServiceTest` has one test per outcome, paid before opted out, fee date exactly tonight, fee date 3 and 4 days away, and each of the three skip reasons.

### Roqaya: messages
- Exhaustive switch with record patterns, two text blocks from the README, amounts through `NightReport.egp(...)`.
- `today` / `in 1 day` / `in N days`. No trailing newline.
- `NightReportTest`: `egp` (5 gives `0.05`, 12500 gives `125.00`) and the exact layout of `print()`.
- **Done when:** exact text is tested for B-1001 and for 0, 1 and 2 days left, and a `NotDue` outcome throws.

### Mohraeel: parallel checks
- `Executors.newVirtualThreadPerTaskExecutor()` in try-with-resources; submit all, then read the futures in submission order.
- Measure with `System.nanoTime()`; the injected `Clock` is fixed and would always give 0.
- Handle `InterruptedException` (restore the flag) and `ExecutionException` (rethrow with the cause).
- **Done when:** tests prove order is kept when earlier calls are slower, an empty list works, and 9 calls to `FakeBillerGateway` take well under 1000 ms with `calls() == 9`.
- Then: write the short README note comparing sequential and parallel time.

### Kareem: end-to-end tests
- Start immediately after the contract PR: the expected values are all in section 6. The branch stays red until `run()` is merged, so do not merge it before then.
- `NightBatchTest` with a fixed `Clock` and a `Notifier` lambda that records into a list: full report for the real data, 7 messages, B-1001 message text, no message for B-1014 or B-1015, broken line does not stop the batch.
- Compare the first four report lines exactly; the fifth holds a measured time, so only assert it is under 1000 ms.
- **Rule-breaking check:** break each of the six rules locally, one at a time, and confirm a test goes red. If none does, ask that file's owner for a test. Never commit the broken code.

## 5. Schedule for tonight

| Time | Shahd | Sherif | Ziad | Haidy | Roqaya | Mohraeel | Kareem |
|---|---|---|---|---|---|---|---|
| 16:00-16:30 | Repo, contract PR | JDK 21+ set up, draft `Biller` | JDK, draft repository | JDK, draft `decide()` | JDK, draft texts | JDK, draft executor | JDK, draft expected values |
| 16:30-17:15 | `App`, merges | **Merge domain** | **Merge repository** | `decide()` | Messages | Checks | Batch tests |
| 17:15-18:30 | README, merges | Reviews | Merge loader | Merge `decide()` | Merge messages | Merge checks | Batch tests |
| 18:30-19:30 | Merge `App` | Reviews | Loader edge cases | **Merge `run()`** | Support `run()` | README timing note | Merge batch tests |
| 19:30-20:30 | Compare with section 6 | Rule-breaking check | Fixes | Fixes | Fixes | Fixes | Rule-breaking check |
| 20:30-21:30 | Collect ZIP files | Everyone: demo practice, each person explains a class they did not write | | | | | |
| 21:30 | **Code freeze** | | | | | | |
| 21:30-22:30 | Build, test and submit ZIP | Another member unzips it and runs `mvn test` | | | | | |

**The critical path** is contract, then domain and repository, then `decide()` and `run()`, then batch tests. If one of these is 30 minutes late, someone who is free pairs with the owner.

## 6. Expected results (run date 2026-12-20)

```text
Shahn night report · 2026-12-20
Lines read: 26 · Rejected lines: 2
Paid 7 · Paid late 3 · Due soon 4 · Overdue 3 · Skipped 3 · Not due 4
Reminders sent: 7 · Late fees: 125.00 EGP
```

```text
bills.csv line 14: unknown biller "ELECTRICTY"
bills.csv line 23: amount must be more than 0
```

Per bill, calculated from the data files and the rules; the totals match the brief:

| Outcome | Bills |
|---|---|
| Paid (7) | B-1003, B-1010, B-1016, B-1020, B-1022, and after the biller check B-1014, B-1015 |
| Paid late (3) | B-1004, B-1012, B-1021 |
| Due soon (4) | B-1002 (1 day), B-1006 (2), B-1009 (0, today), B-1017 (2) |
| Overdue (3) | B-1001 (5 days late), B-1011 (6), B-1018 (7) |
| Skipped (3) | B-1007 (opted out), B-1008 (no phone), B-1023 (unknown customer C-11) |
| Not due (4) | B-1005, B-1013, B-1019, B-1024 |

Before the biller check, `decide()` gives B-1014 `Overdue` (4 days late) and B-1015 `DueSoon` (1 day left).

## 7. Git rules

- Branch from `main`, open small PRs, and use clear commit messages, for example `feat: add grace days and late fees to Biller`.
- Pull `main` and run `mvn test` before asking for review. No red merge.
- Each author's reviewer, so everyone reviews at least once:

| Author | Reviewer |
|---|---|
| Shahd | Sherif |
| Sherif | Ziad |
| Ziad | Mohraeel |
| Mohraeel | Haidy |
| Haidy | Kareem |
| Kareem | Roqaya |
| Roqaya | Shahd |

- If a reviewer has not answered in 15 minutes, anyone else may review.

## 8. Ask the coach now

1. **Team size.** The brief says teams of four to five; we are seven. Confirm this is allowed.
2. **Message line break.** The README templates put the message on two lines; the brief shows B-1001 on one line. Until we hear back, follow the README. Roqaya keeps the choice inside `ReminderMessages`, so switching means ending the first template line with `\` and updating the expected texts in tests.

## 9. Things that will bite

- JDK 21 or newer is required, in IntelliJ's project SDK as well as in the terminal.
- No `default` in any switch over `BillOutcome`. No `double` for money. No `LocalDate.now()` without the clock.
- Leave Jackson commented out in `pom.xml`; "variant B" is not in our brief.
- Skip the quiet-hours stretch unless everything is done. `App` fixes the clock at midnight, which is inside quiet hours, so the rule would hold back all 7 reminders and break the self-check.

## 10. Submission checklist (Shahd)

- [ ] `mvn test` green with at least 10 tests of our own; labelled screenshot taken
- [ ] `night-report.txt` saved as UTF-8 and matching section 6
- [ ] README has the repository link, members and roles
- [ ] Coach is a collaborator on the repository
- [ ] `Sprint3_Project_TeamName.zip` (with our real team name) has no `target` folder
- [ ] ZIP unzipped and tested on another member's machine, then uploaded
