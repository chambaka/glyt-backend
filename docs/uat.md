# GoLyt UAT script (BRD v2)

Run against a seeded pilot database. Demo passwords: `Golyt#2026`. Mark each step Pass / Fail / Blocked.

## Acquisition & booking (UAT-01–03)

| # | Scenario | Expected |
| --- | --- | --- |
| UAT-01 | Individual website journey | Channel `INDIVIDUAL`; quote → `PENDING_PAYMENT` → CRDB/sandbox pay → `OPEN` |
| UAT-02 | Partner wholesale | Login `partner@golyt.co.tz`; quote at Configuration wholesale; partner pays; traveller not charged again at KIA |
| UAT-03 | Desk walk-in / referral | KIA app creates `WALK_IN`; `#/book?ref=GOLYT-REF` stores referral on retail `INDIVIDUAL` without wholesale |

## Payments (UAT-04)

| # | Scenario | Expected |
| --- | --- | --- |
| UAT-04 | CRDB success / fail / retry / duplicate | Sandbox: auto-complete works. Live (when credentials set): redirect to checkout; webhook idempotent; no duplicate charge; retry unpaid booking |

## KIA intake (UAT-05–06)

| # | Scenario | Expected |
| --- | --- | --- |
| UAT-05 | Booking lookup + weight discrepancy | Extra bags / >20 kg blocked until Admin **Approve intake amendment** |
| UAT-06 | QR, photos, seal | Unique bag code; full + tag photos; seal before manifest |

## Manifest & Finance (UAT-07–09)

| # | Scenario | Expected |
| --- | --- | --- |
| UAT-07 | Multi-bag manifest PDF | Totals match actual weights; Submit shipment to Finance |
| UAT-08 | Four Finance uploads | Invoice, AWB, GoLyt proof, cargo receipt; Payment Completed blocked if any missing |
| UAT-09 | Handover ≠ departure | Airline handover sets custody; **Confirm flight departure** separately; public Departed only after departure (or ZNZ receipt) |

## Zanzibar (UAT-10–12)

| # | Scenario | Expected |
| --- | --- | --- |
| UAT-10 | Partial receipt / seal check | Per-bag receive; missing stays outstanding; exception + photos |
| UAT-11 | Storage assign/release | Position occupied then freed on transit |
| UAT-12 | Hotel POD | Staff full name + date + authority; photo; failed delivery does not mark delivered |

## Tracking & exceptions (UAT-13–14)

| # | Scenario | Expected |
| --- | --- | --- |
| UAT-13 | Public five events | Collected → Departed → Received ZNZ → In Transit to Hotel → Delivered at Hotel (no public Payment Completed) |
| UAT-14 | Exception + audit | Role isolation; immutable audit; CX cannot mark paid / custody |

## Reports & CX (UAT-15 + CX)

| # | Scenario | Expected |
| --- | --- | --- |
| UAT-15 | Sales CSV + revenue queue + backup | Reports → Sales by channel; Payments → Revenue queue; backup restore documented |
| UAT-CX-01 | Partner booking privacy | CX search does not expose wholesale cost to traveller view |
| UAT-CX-02 | Pending payment | CX views status; cannot change paid |
| UAT-CX-03 | Two bags different events | 360 view accurate per bag |
| UAT-CX-04 | Case lifecycle | Create → assign → interact → resolve → reopen with audit |
| UAT-CX-05 | Hotel amendment after dispatch | Amendment request; ZNZ/Admin decide |
| UAT-CX-06 | Unauthorised actions rejected | CX blocked from refunds approve / custody / supplier Payment Completed |
| UAT-CX-07 | Share tracking + log contact | Interaction recorded |
| UAT-CX-08 | Overdue queue + masking | Unverified search masks phone/email |

## Demo accounts

| Email | Role |
| --- | --- |
| `lead@golyt.co.tz` | ADMIN |
| `kia@golyt.co.tz` | KIA_OFFICER |
| `znz@golyt.co.tz` | ZNZ_OFFICER |
| `finance@golyt.co.tz` | FINANCE_OFFICER |
| `board@golyt.co.tz` | READONLY |
| `cx@golyt.co.tz` | CX_OFFICER |
| `partner@golyt.co.tz` | PARTNER (website portal) |

## Exit criteria

- Zero Blocked on UAT-01–15 and UAT-CX-01–08 (or waived in writing)
- CRITICAL/HIGH defects closed
- Training walked with lead + officer per site + Finance + CX
- Cutover checklist signed
