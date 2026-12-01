# Test results //

Run on 2026-12-01 with `./build.sh test`. All tests use a temporary data folder and demo data only.
Each test states what should happen before it runs (**Expected**); **Actual** is what the program really did.

**158 passed, 0 failed, out of 158.**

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

## Every test

| Test ID | Group | What was tested | Expected | Actual | Result |
| --- | --- | --- | --- | --- | --- |
| AUTH-01 | Authentication | First administrator is created and signs in with the right password | Setup is offered, the administrator is created, and signs in | Administrator created; sign-in worked; role ADMIN | PASS |
| AUTH-02 | Authentication | Wrong password gets one generic message | Message is exactly 'Wrong username or password.' | Message: Wrong username or password. | PASS |
| AUTH-03 | Authentication | Unknown username gets the same message as a wrong password (no user enumeration) | Same message for an unknown user and for a wrong password | Both gave: Wrong username or password. | PASS |
| AUTH-04 | Authentication | Empty username and password are refused without counting as an attempt | Refused with a hint, and no failed attempt is counted | Refused 3 times (Enter your username and your password.); recorded failures: 0 | PASS |
| AUTH-05 | Authentication | Injection-style text in the username is just a wrong username | Generic wrong-username message, nothing breaks | Both gave: Wrong username or password. | PASS |
| AUTH-06 | Authentication | A 10,000-character username is handled safely | Generic message, quick, no crash | Gave: Wrong username or password. | PASS |
| AUTH-07 | Authentication | Control characters in the username do not break anything | Generic message, nothing breaks, nothing odd is stored | Gave: Wrong username or password.; no control characters stored | PASS |
| AUTH-08 | Authentication | Attempts 1 to 4 with a wrong password | Each of the 4 attempts gives the generic message | 4 generic messages; not locked | PASS |
| AUTH-09 | Authentication | The 5th wrong attempt locks the account for 15 minutes | 5th wrong attempt: 'Too many wrong attempts. Try again in 15 minutes.' | Too many wrong attempts. Try again in 15 minutes. | PASS |
| AUTH-10 | Authentication | The right password is refused while locked | Locked message even with the right password | Too many wrong attempts. Try again in 15 minutes. | PASS |
| AUTH-11 | Authentication | The lock is per username: another user can still sign in | Another user signs in normally | finance.user signed in while ops.user was locked | PASS |
| AUTH-12 | Authentication | The lock is saved to disk and survives a restart | After a restart the user is still locked | New program on the same folder: Too many wrong attempts. Try again in 15 minutes. | PASS |
| AUTH-13 | Authentication | Boundary: 14 minutes after the lock it is still locked | Still locked at 14 minutes | After 14 minutes: Too many wrong attempts. Try again in 1 minute. | PASS |
| AUTH-14 | Authentication | Boundary: just over 15 minutes after the lock the user can sign in | Signs in after 15 minutes and 1 second | Signed in 15 minutes 1 second after the lock | PASS |
| AUTH-15 | Authentication | Failures older than 15 minutes are forgotten | Only 1 failure is counted after the pause | 4 old failures forgotten; now counted: 1 | PASS |
| AUTH-16 | Authentication | A successful sign-in clears earlier failures | No failures remain after a good sign-in | 3 failures cleared by one good sign-in | PASS |
| AUTH-17 | Authentication | An administrator reset removes the lock | The user can sign in at once | Locked, then reset by the administrator, then signed in | PASS |
| AUTH-18 | Authentication | Passwords are stored as salted PBKDF2 hashes, never as text | Stored value starts with pbkdf2$ and holds no password text | Stored: pbkdf2$120000$GvdqIlxBY2hUfU... | PASS |
| AUTH-19 | Authentication | The same password gives different hashes (unique salt) | Two different hashes, both verify | Hashes differ; both verify | PASS |
| AUTH-20 | Authentication | A hash made with fewer rounds is replaced by a stronger one at the next sign-in | After sign-in the stored hash uses today's rounds and still works | 1000 rounds replaced by 120000; password still works | PASS |
| AUTH-21 | Authentication | A damaged stored hash never matches and never crashes | No match, no crash, generic message | 6 damaged hashes: none matched, none crashed | PASS |
| AUTH-22 | Authentication | A failed sign-in is logged with the username but never with the password | Username is in the log; the password is nowhere | Log line: LOGIN_FAILED ops.user; password absent from memory and file | PASS |
| AUTH-23 | Authentication | A disabled user cannot sign in and gets the generic message | Generic message even with the right password | Wrong username or password. | PASS |
| AUTH-24 | Authentication | A session idle for 9 minutes is still valid, after 11 minutes it expires | Valid at 9 minutes, expired at 11 minutes | 9 minutes idle: valid; 11 minutes idle: expired | PASS |
| AUTH-25 | Authentication | The first-administrator function stops working once any user exists | Refused once a user exists | Second administrator denied; users: 1 | PASS |
| AUTH-26 | Authentication | Changing the password needs the right current password | Refused with a plain message | The current password is not right. | PASS |
| AUTH-27 | Authentication | The new password must be different from the current one | Refused with a plain message | The new password must be different from the current one. | PASS |
| AUTH-28 | Authentication | A valid change works: the old password stops working and the new one works | Old password refused, new password accepted | Old password refused, new password signs in | PASS |
| AUTH-29 | Authentication | A user created by the administrator must choose a new password at first sign-in | The session says the password must be changed; after the change it does not | mustChangePassword true at first sign-in, false after the change | PASS |
| USR-01 | Boundary | Boundary: 2 characters | Refused with a plain message | A username has 3 to 30 characters: a-z, 0-9, dot, underscore or hyphen. | PASS |
| USR-02 | Boundary | Boundary: exactly 3 characters | Accepted | Username 'abc' accepted | PASS |
| USR-03 | Boundary | Boundary: exactly 30 characters | Accepted | Username of 30 characters accepted | PASS |
| USR-04 | Boundary | Boundary: 31 characters | Refused | A username has 3 to 30 characters: a-z, 0-9, dot, underscore or hyphen. | PASS |
| USR-05 | Invalid input | A space and a symbol | Both refused | A username has 3 to 30 characters: a-z, 0-9, dot, underscore or hyphen. | PASS |
| USR-06 | Invalid input | Capital letters are turned into lower case | Stored as omar.ops | Typed Omar.OPS, stored omar.ops | PASS |
| USR-07 | Invalid input | Letters outside a-z | Refused | A username has 3 to 30 characters: a-z, 0-9, dot, underscore or hyphen. | PASS |
| USR-08 | Boundary | Boundary: 11 characters | Refused | A password must have 12 to 128 characters. | PASS |
| USR-09 | Boundary | Boundary: exactly 12 characters with a letter and a digit | Accepted | 12-character password with letters and digits accepted | PASS |
| USR-10 | Invalid input | Digits only | Refused | A password needs at least one letter and one digit. | PASS |
| USR-11 | Invalid input | Letters only | Refused | A password needs at least one letter and one digit. | PASS |
| USR-12 | Invalid input | Password contains the username | Refused | A password cannot contain the username. | PASS |
| USR-13 | Invalid input | A very common password | Refused | That password is too common. Choose another one. | PASS |
| USR-14 | Boundary | Boundary: 128 characters accepted, 129 rejected | 128 accepted, 129 refused | 128 characters accepted; 129 refused: A password must have 12 to 128 characters. | PASS |
| USR-15 | Invalid input | A control character in the password | Refused | A password cannot contain tabs, line breaks or other hidden characters. | PASS |
| USR-16 | Invalid input | A name with digits | Refused | A name can only have letters, spaces, apostrophes, dots and hyphens. | PASS |
| USR-17 | Invalid input | A normal name with an apostrophe | Accepted | Name saved as: Pat O'Brien | PASS |
| USR-18 | Invalid input | Duplicate username | Refused | That username is already used. | PASS |
| USR-19 | Invalid input | Duplicate name | Refused | A user with that name already exists. | PASS |
| USR-20 | Invalid input | Weak temporary password | Refused | That password is too common. Choose another one. | PASS |
| USR-21 | Permission | Only the administrator can create users (all 8 other roles) | Every other role is denied | 8 roles denied | PASS |
| USR-22 | Invalid input | You cannot disable your own account | Refused with a plain message | You cannot disable your own account. | PASS |
| USR-23 | Invalid input | The last active administrator cannot be demoted | Refused, still an administrator | The last active administrator cannot be changed to another role. | PASS |
| USR-24 | Invalid input | A user that does not exist | Refused with a plain message | There is no user with that username. | PASS |
| PRM-01 | Permission | Every role against every permission (9 roles x 17 permissions) | All 153 answers match the written table | 9 roles x 17 permissions = 153 answers, 0 differ | PASS |
| PRM-02 | Permission | Sales cannot list vouchers | Denied | denied | PASS |
| PRM-03 | Permission | Sales cannot create a voucher | Denied | denied | PASS |
| PRM-04 | Permission | Traffic staff cannot create a hotel voucher | Denied | denied | PASS |
| PRM-05 | Normal | Traffic staff can create a service voucher; it has no prices and is submitted | Saved with no prices, status SUBMITTED | Saved S-0001, prices empty, status SUBMITTED | PASS |
| PRM-06 | Permission | Traffic staff cannot create a VIP voucher | Denied | denied | PASS |
| PRM-07 | Normal | The Head of Traffic can create a VIP voucher | Saved | Saved V-0001 | PASS |
| PRM-08 | Permission | A traffic role that sends a price is refused | Denied for both traffic roles, nothing saved | 4 attempts denied; vouchers saved: 0 | PASS |
| PRM-09 | Security | Traffic roles see vouchers without price or cost | Price and cost are empty | Traffic staff and head of traffic saw the voucher with no price and no cost | PASS |
| PRM-10 | Security | Operations sees prices | Price 1500.50 and cost 900.00 are shown | Saw price 1500.50 and cost 900.00 | PASS |
| PRM-11 | Security | The stored voucher is not changed by hiding the price (view is a copy) | The stored voucher still has its price | Stored price 1500.50 unchanged after a traffic user looked | PASS |
| PRM-12 | Permission | Operations cannot approve a supplier | Denied | denied | PASS |
| PRM-13 | Normal | Finance can approve a supplier | Supplier is APPROVED | Status: APPROVED | PASS |
| PRM-14 | Permission | Operations cannot post a journal entry or open the trial balance | Both denied | denied | PASS |
| PRM-15 | Permission | Only the administrator can read the activity log (all 8 other roles) | Only the administrator passes; 8 roles are denied | Administrator allowed; 8 other roles denied | PASS |
| PRM-16 | Permission | Operations cannot approve a voucher | Denied | denied | PASS |
| PRM-17 | Permission | Operations cannot edit the prices of another operations user's voucher | Denied for the other user; allowed for the owner | ops.two denied; ops.one (the owner) saved the prices | PASS |
| PRM-18 | Permission | Operations cannot delete; only the heads and the administrator can | Ops denied; Head of Ops, Head of Contracting and Admin can | Ops denied; 3 vouchers deleted by the two heads and the administrator | PASS |
| PRM-19 | Permission | A Head of Operations can delete but cannot restore; the administrator restores | Head denied on restore; administrator restores | Head deleted it; head could not restore; administrator restored it | PASS |
| PRM-20 | Permission | Sales can log a visit but finance cannot | Sales logs 1 visit; finance denied | Visits: 1 | PASS |
| PRM-21 | Security | Denied attempts are written to the activity log | A DENIED line with the username is in the log | Log has: DENIED by sales.user | PASS |
| VCH-01 | Normal | Voucher numbers count separately for each type | H-0001, H-0002, S-0001, V-0001 | H-0001, H-0002, S-0001, V-0001 | PASS |
| VCH-02 | Normal | File numbers count separately for each direction | tIN-26/11/00001, tOUT-26/11/00001, tIN-26/11/00002 | tIN-26/11/00001, tOUT-26/11/00001, tIN-26/11/00002 | PASS |
| VCH-03 | Normal | The file counter starts again in a new month | November ends at 00002, December starts at 00001 | November: tIN-26/11/00002; December: tIN-26/12/00001 | PASS |
| VCH-04 | Invalid input | A pending supplier cannot be used | Refused | That supplier does not exist or is not approved yet. | PASS |
| VCH-05 | Normal | An approved supplier can be used | Saved | Saved H-0001 with supplier 1 | PASS |
| VCH-06 | Invalid input | Selling price of zero | Refused: more than zero | The selling price must be more than zero. | PASS |
| VCH-07 | Invalid input | Negative selling price | Refused | The selling price must be a number such as 1500 or 1500.50 (no commas, at most 2 decimals, not negative). | PASS |
| VCH-08 | Invalid input | Negative supplier cost | Refused | The supplier cost must be a number such as 1500 or 1500.50 (no commas, at most 2 decimals, not negative). | PASS |
| VCH-09 | Invalid input | Amount typed with 3 decimals, a comma, or a minus sign | All three refused | 10.123, 1,5 and -5 refused; vouchers saved: 0 | PASS |
| VCH-10 | Boundary | Largest accepted amount is 999999999.99 | 999999999.99 accepted; 1000000000 refused | 999999999.99 accepted; 1000000000 refused: The selling price must be a number such as 1500 or 1500.50 (no commas, at most 2 decimals, not negative). | PASS |
| VCH-11 | Invalid input | An unknown currency | Refused with the list of currencies | Choose one of these currencies: AED, EGP, EUR, GBP, KWD, SAR, USD. | PASS |
| VCH-12 | Boundary | 1 character rejected, 80 accepted, 81 rejected | 1 refused, 80 accepted, 81 refused | 1 character refused; 80 accepted; 81 refused | PASS |
| VCH-13 | Invalid input | A tab character inside the text | Refused with a plain message | The client name cannot contain tabs, line breaks or other hidden characters. | PASS |
| VCH-14 | Invalid input | Boundary: 300 characters accepted, 301 rejected | 300 accepted, 301 refused | 300 accepted; 301 refused: The notes can have at most 300 characters. | PASS |
| VCH-15 | Invalid input | A voucher for an agent or supplier that does not exist | Both refused | There is no agent with that number. / That supplier does not exist or is not approved yet. | PASS |
| VCH-16 | Normal | A voucher with an agent adds one booking to that agent | Bookings go from 0 to 1 | Bookings: 0 before, 1 after | PASS |
| VCH-17 | Invalid input | A voucher without a price cannot be approved | Refused: needs a price first | A voucher needs a selling price before it can be approved. | PASS |
| VCH-18 | Normal | Operations adds the price, then the head approves | Status goes SUBMITTED, then APPROVED | Traffic made it (SUBMITTED), operations priced it, the head approved it (APPROVED) | PASS |
| VCH-19 | Invalid input | An approved voucher cannot be approved again or have its prices changed | Both refused; price unchanged | This voucher is already approved. / An approved voucher can no longer be changed. | PASS |
| VCH-20 | Normal | A deleted voucher disappears from the list and returns when restored | Hidden, then visible again | Listed: 1, after delete: 0, after restore: 1 | PASS |
| VCH-21 | Normal | A person can submit their own draft but not someone else's | Own draft accepted; another person's draft denied | ops.two denied; ops.one submitted it (SUBMITTED) | PASS |
| SUP-01 | Normal | A supplier added by operations waits for approval | Status PENDING | Status PENDING | PASS |
| SUP-02 | Normal | A supplier added by finance is approved at once | Status APPROVED | Status APPROVED | PASS |
| SUP-03 | Security | An edit by operations sends an approved supplier back to pending | Status goes APPROVED to PENDING | APPROVED -> PENDING | PASS |
| SUP-04 | Normal | An edit by finance keeps the approval | Status stays APPROVED | Status stays APPROVED | PASS |
| SUP-05 | Invalid input | A second supplier with the same name in other letters | Refused | A supplier with that name already exists. | PASS |
| SUP-06 | Invalid input | A phone number with letters | Refused | A phone number has 6 to 15 digits (an optional + at the start). | PASS |
| SUP-07 | Normal | A rejected supplier cannot be used on a voucher | Refused | That supplier does not exist or is not approved yet. | PASS |
| AGT-01 | Normal | Sales adds an agent | Agent saved with number 1 | Saved agent 1: Nile Star Travel | PASS |
| AGT-02 | Boundary | Percentage 100 accepted, 100.01 and -1 rejected | 100 accepted; 100.01 and -1 refused | 100 accepted; 100.01 refused; -1 refused | PASS |
| AGT-03 | Invalid input | A bad email address | All refused | 4 bad addresses refused | PASS |
| AGT-04 | Invalid input | Duplicate agent name | Refused | An agent with that name already exists. | PASS |
| AGT-05 | Normal | Logging a visit adds one | Visits go from 0 to 1 | Visits: 1 | PASS |
| AGT-06 | Invalid input | A visit to an agent that does not exist | Refused with a plain message | There is no agent with that number. | PASS |
| ACC-01 | Normal | A balanced entry is saved and numbered 1 | Saved as entry number 1 | Entry 1 saved | PASS |
| ACC-02 | Normal | The next entry is numbered 2 | Saved as entry number 2 | Entry 2 saved | PASS |
| ACC-03 | Invalid input | An entry with one line | Refused: at least 2 lines | An entry needs at least 2 lines. | PASS |
| ACC-04 | Invalid input | Unbalanced entry | Refused, nothing saved | The entry does not balance: debit 100.00, credit 90.00. | PASS |
| ACC-05 | Boundary | A difference of exactly 0.01 is rejected (the web version tolerated it) | Refused | The entry does not balance: debit 100.01, credit 100.00. | PASS |
| ACC-06 | Normal | Money is exact: 0.10 + 0.20 balances against 0.30 | Accepted: 0.30 against 0.30 | Entry saved; debit 0.10 + 0.20 = credit 0.30. With 0.31 it is refused: The entry does not balance: debit 0.30, credit 0.31. | PASS |
| ACC-07 | Invalid input | An account that does not exist | Refused | There is no account with that code. | PASS |
| ACC-08 | Invalid input | A group account (not postable) | Refused | Account 11 is a group account. Post to one of its accounts. | PASS |
| ACC-09 | Invalid input | A line with both a debit and a credit | Refused | A line has either a debit or a credit, not both. | PASS |
| ACC-10 | Invalid input | A line with no amount | Refused | Every line needs an amount. | PASS |
| ACC-11 | Invalid input | A negative amount | Refused | The debit amount must be a number such as 1500 or 1500.50 (no commas, at most 2 decimals, not negative). | PASS |
| ACC-12 | Invalid input | A date that does not exist | Refused | Write the date as yyyy-mm-dd, for example 2026-11-30, and use a real day. | PASS |
| ACC-13 | Invalid input | Text instead of a date (the web version saved this) | Refused | Write the date as yyyy-mm-dd, for example 2026-11-30, and use a real day. | PASS |
| ACC-14 | Invalid input | A date written the wrong way round | Refused | Write the date as yyyy-mm-dd, for example 2026-11-30, and use a real day. | PASS |
| ACC-15 | Boundary | An entry dated more than a year ahead, and before 2000 | 2028-01-01 and 1999-12-31 refused; the limits themselves accepted | Too far ahead and too old refused; 2000-01-01 and 2027-11-20 accepted | PASS |
| ACC-16 | Boundary | Empty rejected, 200 accepted, 201 rejected | Empty refused, 200 accepted, 201 refused | Empty refused; 200 characters accepted; 201 refused | PASS |
| ACC-17 | Invalid input | Duplicate account code | Refused | An account with that code already exists. | PASS |
| ACC-18 | Invalid input | An account code with letters | Refused | An account code is digits only (up to 10). | PASS |
| ACC-19 | Normal | Total debit equals total credit | Both totals are equal | Total debit 53400.50 = total credit 53400.50 | PASS |
| ACC-20 | Normal | Parent totals equal the sum of their children (roll-up) | Every parent equals the sum of its children | 7 parent accounts checked; e.g. 'Cash and bank' = cash box + bank | PASS |
| ACC-21 | Normal | Depth of the tree is counted recursively | Depth 3; a lone account is 1 | Chart depth 3; one account 1; no accounts 0 | PASS |
| ACC-22 | Normal | Flattening lists each parent before its children with levels 0,1,2 | '1', '11', '1101'... with levels 0, 1, 2 | 1:0, 11:1, 1101:2, 1102:2 ... (16 accounts, every parent before its children) | PASS |
| ACC-23 | Normal | A date range leaves out entries outside it | Only the November entry remains | November only: total debit 1000.00 | PASS |
| ACC-24 | Normal | Running balance and closing balance | Rows with a running balance and a closing balance | Cash box: -900.00 after the cost, closing balance 100.00 | PASS |
| ACC-25 | Normal | Movements before the 'from' date become the opening balance | Opening balance includes the earlier movements | Opening -900.00, 1 row, closing 100.00 | PASS |
| ACC-26 | Invalid input | A ledger for an account that does not exist | Refused with a plain message | There is no account with that code. | PASS |
| DAT-01 | Normal | Everything saved is loaded again after a restart | Every table has the same content after a restart | Users 4, agent 1, supplier 1, voucher 1 (price 1500.50), entry 1 (100.25), 1 lockout, counters: all loaded again | PASS |
| DAT-02 | Normal | A backslash in a name survives saving and loading | The same name comes back with the backslash | Saved and loaded: Back\slash \n Hotel\ | PASS |
| DAT-03 | Security | Data files are readable by the owner only | Folder rwx------ and every file rw------- | Folder rwx------; 10 files, all rw------- | PASS |
| DAT-04 | Normal | No temporary file is left behind | No .tmp file in the folder | 10 files in the folder, none temporary | PASS |
| DAT-05 | Error handling | A damaged data file is reported, not shown as a crash | A DataFileException with plain words; no technical detail | Message: The data file 'users.tsv' is damaged. Restore it from a backup or ask the administrator. | PASS |
| ERR-01 | Error handling | An unexpected error shows only a reference, never details | Output has 'reference ERR-' and no exception name; the detail is in errors.log | Shown: Something went wrong (reference ERR-C353F7). Tell the administrator the reference. \| detail is in errors.log only | PASS |
| ERR-02 | Error handling | A broken rule is explained in plain words | 'The selling price must be more than zero.' and nothing technical | Shown: The selling price must be more than zero. | PASS |
| ERR-03 | Error handling | A denied action says only that it is not allowed | Only 'You are not allowed to do that.' | You are not allowed to do that. | PASS |
| UI-01 | Normal | First start: create the administrator, sign in, sign out | Setup, sign-in and sign-out all work through the screen | Setup offered, administrator created, menu shown, signed out | PASS |
| UI-02 | Invalid input | Setup refuses a weak password and mismatching repeats, then accepts | Each mistake is refused with a message; the right answers are accepted | Weak password refused; different repeat refused; then accepted | PASS |
| UI-03 | Authentication | Wrong password through the screen gives the generic message | 'Wrong username or password.' is shown | Shown: Wrong username or password. | PASS |
| UI-04 | Authentication | Five wrong passwords through the screen lock the account | The lock message appears, and again for the right password | 4 generic messages, then the lock message twice (5th wrong and the right password) | PASS |
| UI-05 | Invalid input | Letters or a number outside the menu are refused and asked again | Each is refused with 'Choose a number from the menu.' and the menu is shown again | 5 bad choices refused; the menu was shown 6 times | PASS |
| UI-06 | Invalid input | Bad amounts are refused one by one until a valid one is typed | 4 refusals, then the voucher is saved | -5, 1,5, abc and 1.234 refused; then: Saved voucher H-0001, file no. tIN-26/11/00001, status DRAFT. | PASS |
| UI-07 | Normal | /cancel at a question goes back to the menu | 'Cancelled.' and the menu; nothing saved | Cancelled. The menu came back; vouchers saved: 0 | PASS |
| UI-08 | Invalid input | Journal entry through the screen: bad code, bad side, unbalanced finish, then a balanced entry | Bad code, bad side, unbalanced finish refused; the balanced entry is saved as entry 1 | Refused: bad code, bad side, unbalanced (100.00 vs 90.00). Saved: Entry 1 | PASS |
| UI-09 | Permission | A sales user sees only agent and password items | Only agent and password items | Menu: Add an agent \| List agents \| Log a visit to an agent \| Change my password \| Sign out | PASS |
| UI-10 | Permission | A traffic staff user sees vouchers but no accounting, suppliers or agents | Voucher items only | Menu: Create a voucher \| List vouchers \| Send my draft voucher for approval \| Change my password \| Sign out | PASS |
| UI-11 | Authentication | A new user must choose a new password before the menu appears | The change is asked first; the menu comes after 'Password changed.' | Order: forced change, 'Password changed.', then the menu | PASS |
| UI-12 | Error handling | The input ending in the middle of a question closes the program cleanly | The program prints 'Input ended' and returns normally | Closed cleanly: Input ended. Goodbye. | PASS |
| UI-13 | Normal | The trial balance screen prints the tree and says the books balance | The tree with totals, then 'The books balance.' | Tree printed with levels; total 5000.00 each side; 'The books balance.' | PASS |
| UI-14 | Normal | The administrator's menu has every section | Every one of the 24 items is in the administrator's menu | 24 items shown, including 'Create a user', 'Read the activity log', 'Trial balance', 'Create a voucher' | PASS |
| UI-15 | Security | After 11 minutes without typing the person is signed out | Signed out with a message; the next menu choice is not run | 11 minutes without typing: 'You were signed out after 10 minutes without typing.' and the command did not run | PASS |
| UI-16 | Security | After 10 failed sign-ins in one run the program closes | The 10th failure closes the program | Closed after the 10th failed sign-in (10 sign-in prompts shown) | PASS |
