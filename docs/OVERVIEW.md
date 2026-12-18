# Bank ATM at a Glance

**An ATM simulator in Java 21 that treats money the way a bank has to: exact to the cent, with a record of every change, and safe if the program crashes.**

---

## In plain terms

This is a working ATM in your terminal. Customers log in with a PIN to deposit, withdraw, and send money. An admin manages the customers and adds interest to savings.

What matters is what happens behind the menus:

- **Money can't appear or disappear.** Each change is written down before it happens, like an entry in an accountant's book.
- **Nothing is lost.** Turn the computer off in the middle of a transfer, and it either happened completely or not at all.
- **PINs stay secret.** The program can check a PIN, but it never stores it. Three wrong tries lock the account.

## For engineers

**Java 21** with no runtime dependencies, built on an **event-sourced, append-only ledger**.

- **Write-ahead:** events are validated, forced to disk, and then applied to memory.
- **Atomic transfers:** both sides are one record, so there is no state in between.
- **Crash recovery:** a partly written last record is dropped. Damage anywhere else stops the program instead of guessing.
- **Exact amounts:** `long` cents with overflow checks, and half-even rounding for interest.
- **Credentials:** PBKDF2 with 600,000 rounds and a random salt, constant-time comparison, and a lockout that survives a restart.
- **Modern Java:** records, a sealed interface for events, and pattern matching, so the compiler reports any event that isn't handled.

---

## A two-minute tour

Build it with `./mvnw package`, start it with `java -jar target/bank-atm.jar`, and choose an admin PIN. Then:

| Do this | What it shows |
|---|---|
| Log in as the admin and add customers 1001 and 1002 | Account management |
| Log in as 1001, deposit $100.50, and send $25 to 1002 | Deposits and transfers |
| Try to withdraw `-500` | It's refused |
| Quit, start again, and look at the statement | Everything was saved |
| Open `bank.ledger` in a text editor | The record of events, with no PINs in it |

---

## Questions and answers

**Why store events instead of balances?**
A balance says how much there is, but not why. With every event saved, a balance can always be explained and checked. Adding one line to a file is also much safer than rewriting all of it.

**What happens if it crashes during a transfer?**
If the line was saved, the transfer is there at the next start. If it was cut off, it's removed, and neither account changed. A test cuts the file at every single byte to prove it.

**Why not use `double` for money?**
It can't hold most decimal amounts exactly, so small errors build up. Whole cents are always exact.

**How is it tested?**
With 51 tests. One runs 1,000 random deposits, withdrawals, and transfers, and checks after each that the total is right to the cent. Others use the menus like a person would, damage the ledger on purpose, and make saving fail.

**Why rebuild it?**
The first version had problems that no bank could accept. Withdrawing a negative amount added money. Nothing was saved when the program closed. Adding an existing customer again erased their balance, interest meant to be 5% was paid every month, and the admin PIN was written in the code.

**What are its limits?**
One ATM can use a ledger at a time, where a real bank serves thousands. The file isn't encrypted, and a 4-digit PIN has only 10,000 possibilities, so anyone who copies the file could work out short PINs. It also reads the whole ledger at startup, so a very long one would need snapshots.

**What's next?**
A server with a database, so that several ATMs can share one bank.

---

## Key facts

| | |
|---|---|
| **Stack** | Java 21, Maven, and JUnit 5 |
| **Storage** | An append-only text file |
| **Tests** | 51, run on every push: `./mvnw verify` |
| **Setup** | Java 21, then two commands |

## Links

- **Source code:** [github.com/gadatiaamaan/Bank-ATM](https://github.com/gadatiaamaan/Bank-ATM)
- **Run it, and read about the design:** [README.md](../README.md)
