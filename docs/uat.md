# GoLyt UAT script (BRD V3 / doc V6.0)

Run against a seeded pilot database. Demo passwords: `Golyt#2026`. Mark each step Pass / Fail / Blocked.

## Acquisition & booking (UAT-01–03)

| # | Scenario | Expected |
| --- | --- | --- |
| UAT-01 | Individual website journey | CTA Book Luggage Transfer; channel `INDIVIDUAL`; quote with optional estimated kg + $4/kg excess → `PENDING_PAYMENT` → CRDB/sandbox pay → `OPEN` |
| UAT-02 | Business Partner portal | Login `partner@golyt.co.tz` or `ops@chamaeleon-reisen.de`; quote at partner assigned rate (default $75.65); package/guest price optional; partner + traveller confirmation emails; dashboard KPIs |
| UAT-03 | Desk walk-in / referral | KIA app creates `WALK_IN`; `#/book?ref=GOLYT-REF` stores referral on retail `INDIVIDUAL` without partner rate |

## Payments (UAT-04)

| # | Scenario | Expected |
| --- | --- | --- |
| UAT-04 | CRDB success / fail / retry / duplicate | Sandbox: auto-complete works. Live (when credentials set): redirect to checkout; webhook idempotent; no duplicate charge; retry unpaid booking |

## KIA intake (UAT-05–06)

| # | Scenario | Expected |
| --- | --- | --- |
| UAT-05 | Weight / extra bag top-up | Extra bags or >20 kg create intake top-up quotation; staff payment clears hold; Admin `amendmentApproved` waives |
| UAT-06 | QR, photos, seal + GPS | Unique bag code; full + tag photos; seal before manifest; KIA intake location validated (or Admin override) |

## Manifest & Finance (UAT-07–09)

| # | Scenario | Expected |
| --- | --- | --- |
| UAT-07 | Multi-bag manifest PDF | Totals match actual weights; Submit shipment to Finance |
| UAT-08 | Four Finance uploads | Invoice, AWB, GoLyt payment proof, airline payment receipt (LPO optional); settlement fields; Payment Completed blocked if required docs missing |
| UAT-09 | Handover ≠ departure | Airline handover sets custody; **Confirm flight departure** separately with GPS; public Departed only after departure (or ZNZ receipt) |

## Zanzibar (UAT-10–12)

| # | Scenario | Expected |
| --- | --- | --- |
| UAT-10 | Partial receipt / seal check | Per-bag receive with GPS; missing stays outstanding; exception + photos |
| UAT-11 | Storage assign/release | Position occupied then freed on transit |
| UAT-12 | Driver hotel POD | ZNZ assigns DRIVER; driver start-transit / complete with geofence; fail opens `FAILED_HOTEL_DELIVERY` without marking delivered |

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
