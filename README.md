# Gadatia Bank ATM

[![CI](https://github.com/gadatiaamaan/Bank-ATM/actions/workflows/ci.yml/badge.svg)](https://github.com/gadatiaamaan/Bank-ATM/actions/workflows/ci.yml)

A bank ATM for the terminal, written in Java 21. Amounts are exact to the cent, every change is saved to a ledger, and a crash can't lose or invent money. It uses no libraries outside of its tests.

**The short version:** the [Overview](docs/OVERVIEW.md) covers what it does and how it's built, in two minutes.

```
Customer 1001
  1. Balances
  2. Deposit
  3. Withdraw
  4. Move money between my accounts
  5. Send money to another customer
  6. Statement
  0. Log out
> 6
Statement for (c)hecking or (s)avings: c
  Dec 18, 2026 16:21  Deposit                  $100.50         $100.50
  Dec 18, 2026 16:21  To savings               -$40.00          $60.50
  Dec 18, 2026 16:21  To 1002                  -$25.00          $35.50
```

## Run it

You need Java 21. The Maven wrapper downloads everything else.

```sh
./mvnw package                  # build, and run the tests
java -jar target/bank-atm.jar   # start the ATM
```

On Windows, use `mvnw.cmd`.

The first time, you choose the admin's PIN. Then log in as the admin to add a customer, and log in as that customer to use the ATM. Everything is saved in `bank.ledger`.

## What it does

| Customers | Admins |
| --- | --- |
| See balances and statements | Add and remove customers |
| Deposit and withdraw | Unlock customers |
| Move money between checking and savings | List customers |
| Send money to another customer | Add interest to savings, at 5% a year compounded monthly |

## Design

- **Exact money:** amounts are whole cents, never `double`. In a `double`, 0.10 + 0.20 is 0.30000000000000004.
- **A ledger, not a list of balances:** the file only records what happened, one event per line. Balances are worked out from it when the ATM starts.
- **Save first, then change:** an event is checked, written to the disk, and only then applied. If it can't be saved, nothing changes.
- **All or nothing:** a transfer is a single line in the ledger, so it can't stop halfway. A last line that was cut off by a crash is removed at the next start.
- **Safe PINs:** only a salted PBKDF2 hash is stored. Three wrong PINs lock the customer, even if the ATM restarts in between.
- **Rules apart from menus:** `Bank` knows nothing about the screen, and `Atm` knows nothing about the rules.

## Files

| File | Contents |
| --- | --- |
| `bank/Bank.java` | The rules, and applying events |
| `bank/Event.java`, `bank/Ledger.java` | What can happen, and saving it |
| `bank/Money.java`, `bank/PinHash.java` | Exact amounts, and PIN checks |
| `bank/Account.java`, `bank/Customer.java` | What customers have |
| `bank/atm/` | The menus and the keyboard |

These are in `src/main/java`, and the tests are in `src/test/java`.
