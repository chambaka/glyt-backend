# GoLyt Dual-Entry Corridor Guide

Print-ready A4 guide for the full bag journey with **two ingestion points**:

1. **Website** — Individual Book → bag-count retail quote → `PENDING_PAYMENT` → traveller PSP (card via CRDB preferred) → `OPEN` → KIA intake
2. **KIA hub** — staff bag-count retail quote → desk booking `WALK_IN` / `PENDING_PAYMENT` → staff PSP (same providers) → `OPEN` → intake
3. **Partner portal** — approved Business Partner books at partner rate (default USD 75.65) (no second charge at KIA)

Retail, Business Partner, walk-in, and excess amounts live under Ops → **Configuration → Pricing** (no service catalog; Admin can assign per-partner rates).

All paths share seal → Finance shipment (4 docs + Payment Completed, internal) → airline handover → **confirm departure** → ZNZ → hotel POD.

**Public track (BRD V3):** Collected → Departed → Received in Zanzibar → In Transit to Hotel → Delivered at Hotel. Finance Payment Completed is not a public event.

Traveller service fees: majority **credit/debit card** through **CRDB Bank Lipa Hapa**; mobile money secondary.

## Files

- `golyt-dual-entry-corridor-guide.html` — source (A4 `@page`)
- `GoLyt-Dual-Entry-Corridor-Guide.pdf` — generated output
- `logo.png` — cover logo

## Regenerate the PDF

Requires Google Chrome / Chromium.

```bash
cd docs/corridor-guide
google-chrome --headless --no-sandbox --disable-gpu --no-pdf-header-footer \
  --print-to-pdf=GoLyt-Dual-Entry-Corridor-Guide.pdf \
  "file://$PWD/golyt-dual-entry-corridor-guide.html"
```

```bash
ls -lh GoLyt-Dual-Entry-Corridor-Guide.pdf
pdfinfo GoLyt-Dual-Entry-Corridor-Guide.pdf   # optional
```

For channel-by-channel customer onboarding through ZNZ hotel POD, see `docs/onboarding-guide/`.
