# ADR 0003: Money stored as integer minor units

**Status:** Accepted

## Context
Rent, payments and balances must add up exactly. Binary floating-point cannot represent most decimal amounts exactly.

## Decision
Store every amount as a `long` count of minor units (paise for INR), with fields suffixed `Minor`, for example `amountDueMinor`. Convert to a decimal string only at the API edge. Rounding of prorated amounts is HALF_UP to the nearest paise.

Balances are recalculated from the payment rows inside a transaction, not adjusted in place by a float delta.

## Consequences
- The UI formats values for display.
- Currency is a single configured value (INR, two decimal places) for now.
