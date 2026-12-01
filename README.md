# Trivnix ERP: a secure Java program

CN4001 Software Development project. **Trivnix** is a travel agency in Egypt (inbound, outbound and domestic tourism). It sells hotel stays,
VIP airport service, transfers and visas, to agents and guests, and buys from hotels and transport firms. This program is a Java console
version of its office system: **vouchers, suppliers, agents and accounting**. Every person signs in and gets a menu made for their role.

> All data in this repository and in the tests is **made up**. Nothing here comes from a real company.

## What the program does

- **Sign in** with a username and a password. Five wrong tries lock the username for 15 minutes; a person is signed out after 10 minutes without typing.
- **Vouchers** (hotel, service, VIP): the program makes the voucher number (`H-0001`) and the file number (`tIN-26/11/00001`) itself, so two people can never get the same number. Only suppliers that finance approved can be used. Traffic staff never see prices.
- **Suppliers and agents**: add, edit, approve (suppliers), log visits (agents). A supplier added by operations waits for finance to approve it.
- **Accounting**: a chart of accounts shown as a tree, double-entry journal entries (an entry is refused unless debit equals credit exactly), the trial balance and the ledger of one account.
- **Users and log** (administrator): create users, disable them, change roles, remove a lock, read the activity log. Every important action is recorded with the person's name.

## How to run it

You need a JDK, version 17 or newer (built and tested with 21). No other library is used.

```bash
./build.sh            # compile into ./out
./build.sh test       # compile and run all 158 tests (writes docs/test-results.md)
./build.sh run        # start the program
./build.sh run --demo # start it with made-up demo data (see below)
```

**On Windows** use `build.bat`, `build.bat test` or `build.bat run --demo` in a Command Prompt opened in the project folder.
`build.sh` and `build.bat` only call `Build.java`, which does the work and behaves the same on every system, so on any system you can also run it directly:

```
java Build.java test
java Build.java run --demo
```

(`java Build.java` needs no compiling first. It works with a space in the folder name too.) Tested on Linux with Java 21; `build.bat` is a three-line wrapper that checks that Java is installed and was not run on Windows itself.

Options: `--data FOLDER` chooses where the program keeps its files (default `./data`, which is not uploaded to GitHub); `--demo` fills an **empty** data folder with demo data.

**First start without `--demo`:** the program asks you to create the administrator (username, full name, a password of 12 or more characters with a letter and a digit, typed twice).
**With `--demo`:** one user per role already exists. Every demo user has the password `Demo-Passw0rd-2026`:

| Username | Role |
| --- | --- |
| `demo.admin` | Admin |
| `demo.finance`, `demo.financemgr` | Finance, Finance Manager |
| `demo.headops`, `demo.headcontracting`, `demo.ops` | Head of Operations, Head of Contracting, Operations |
| `demo.headtraffic`, `demo.traffic` | Head of Traffic, Traffic Staff |
| `demo.sales` | Sales |

At any question, typing `/cancel` goes back to the menu. Leaving the username empty at the sign-in screen closes the program.

## Users and what each role can do

| Who logs in | What they can do |
| --- | --- |
| Admin | Everything; creates users; reads the activity log |
| Finance, Finance Manager | Accounts, journal entries, reports; approve suppliers |
| Head of Operations, Head of Contracting, Operations | Create vouchers; heads approve and delete; add suppliers |
| Head of Traffic, Traffic Staff | Service vouchers (the head: VIP too); never see prices |
| Sales | Agents and visits only |

There are 9 roles and 17 permissions (`Role.java`, `Permission.java`). The services check the role for **every action**, not only the menu, so a menu that is
hidden is not the only protection. Denied attempts are written to the activity log.

## Menu, inputs and validation

| Menu option | Inputs | Validation rules |
| --- | --- | --- |
| Sign in | Username, password | Both required; locked after 5 wrong tries |
| Create a voucher | Type, direction, client, agent, supplier, currency, price, cost | Client 2-80 characters; approved supplier only; price above 0; cost not negative |
| Add a supplier | Name, address, bank details, phone | Name 2-80 and unique; phone digits only; edits wait for approval |
| Add an agent | Name, area, phone, email, percentage | Name unique; email format; percentage 0-100 |
| Post a journal entry | Date, description, account lines | Real date yyyy-mm-dd; 2 or more lines; debit equals credit exactly |
| Trial balance, ledger | Dates, account code | Code is digits only; finance roles only |
| Create a user (admin) | Username, name, role, password | Username 3-30 of a-z 0-9 . _ -; password 12+ with a letter and a digit |

Every question asks again until the answer is valid. Money is `BigDecimal`, so it is exact (0.10 + 0.20 balances against 0.30).

## Security

| What could go wrong | Protection |
| --- | --- |
| Someone guesses a password | Lockout after 5 tries (saved to disk, so a restart does not remove it); passwords stored as salted PBKDF2 hashes (`PasswordHasher.java:23`); a wrong username takes as long as a wrong password; one message for every sign-in failure |
| A user does something outside their role | Every action checks the role in the service (`Context.java:32`), not only in the menu |
| Wrong data saved | Every input checked in `Validator.java`; money is exact |
| Prices reach people who must not see them | Lists are built from a **copy** of the voucher with price and cost removed (`Voucher.java:62`) |
| A computer is left signed in | Signed out after 10 minutes without typing |
| Data files read by other people | Files are written readable by the owner only (`Database.java:297`), through a temporary file that is renamed, so a crash never leaves half a file |
| A log line is forged | Hidden characters in the log text are replaced; the log never holds a password |
| An error shows technical details | Unexpected errors show only a reference; the detail goes to `data/errors.log` |
| Still missing | Two-step login, backups, encrypted data folder |

**Private data** the program protects: passwords (hashed), supplier costs and profit, supplier bank details, agent details, guest names and travel dates.

## Where each CN4001 concept is used

Line numbers are for the files in `src/main/java/trivnix/`.

| Concept from the brief | Where it is used |
| --- | --- |
| Variables and data types | `int`, `long`, `boolean`, `String`; `BigDecimal` for money (`Voucher.java:30`); `LocalDate` for dates (`JournalEntry.java:14`); enums such as `Role` and `Voucher.Status` |
| Keyboard input (Scanner) | `Console.java:22`: `new Scanner(in)` and `nextLine()`; `Console.java:84` asks again until the answer is valid |
| Input validation | `Validator.java`: text (`Validator.java:30`), username, password (`Validator.java:55`), money (`Validator.java:90`), date (`Validator.java:106`), email, phone, currency, account code |
| if / else | `AuthService.java:41` (empty input, locked, wrong password, disabled user); `AccountingService.java:55` (date, lines, account, side and balance checks) |
| switch | `Role.can()` is a switch expression (`Role.java:29`); `Role.voucherTypes()` is a switch statement (`Role.java:52`); the menu is `App.perform()` (`App.java:264`) |
| Loops | `while (true)` retry loops in `Console` (`Console.java:84`) and `App` (`App.java:212`); the journal-line loop (`App.java:443`); `for` loops in `Database` (`Database.java:82`, `Database.java:170`) |
| Methods | `PasswordHasher.hash` (`PasswordHasher.java:23`) and `verify` (`PasswordHasher.java:31`); every `Validator.*`; `VoucherService.create` (`VoucherService.java:27`); `AccountingService.trialBalance` (`AccountingService.java:99`) |
| Recursion | `AccountTree.rollUp` (`AccountTree.java:58`), `depth` (`AccountTree.java:78`) and `flatten` (`AccountTree.java:95`): each calls itself for every child account; the base case is an account with no children |
| Secure login | `AuthService` (`AuthService.java:41`), `PasswordHasher`, `Session` (`Session.java:15`): hashed passwords, 5-try lockout, 10-minute timeout |
| Safe error messages | `ValidationException` (`ValidationException.java:4`) gives plain words; one sign-in message for every failure (`AuthService.java:7`); `App.guard` (`App.java:244`) shows only a reference for unexpected errors |

## Project layout

```
src/main/java/trivnix/   the program (Main, App, Console, the services, Validator, Database ...)
src/test/java/trivnix/   the 158 tests (TestRunner and the test classes)
docs/test-results.md     every test with its expected and actual result
Build.java               compile, test and run (works the same on every system)
build.sh, build.bat      short ways to start Build.java
```

## Testing

`./build.sh test` runs 158 tests on a temporary data folder with demo data only, and writes **`docs/test-results.md`**: every test with its ID, what it tests,
what should happen (expected) and what really happened (actual). The test runner stops with an error if any planned test is missing.

| Test group | Run | Passed | Failed |
| --- | --- | --- | --- |
| Authentication | 32 | 32 | 0 |
| Boundary | 13 | 13 | 0 |
| Invalid input | 49 | 49 | 0 |
| Permission | 17 | 17 | 0 |
| Normal | 34 | 34 | 0 |
| Security | 8 | 8 | 0 |
| Error handling | 5 | 5 | 0 |
| **Total** | 158 | 158 | 0 |

To check the tests themselves, four rules were broken on purpose in a copy of the program: the lock after 5 tries (now after 6), the balance check of journal entries (removed),
the permission table (operations may approve vouchers) and the price hiding (prices shown to everyone). Each break was caught by 4 to 6 tests (6, 4, 4 and 4), so the tests do notice when a rule stops working.

## What is not built yet

Two-step login, backups, and an encrypted data folder. The web version of Trivnix (a separate system) is not part of this project.
