# GoLyt Finance Shipment Guide

Print-ready A4 guide for Finance officers working the cargo payment gate.

## Contents

- What Finance owns (cargo docs + Payment Completed) vs traveller PSP
- Shipment statuses (`DRAFT` → `SUBMITTED` → `PAYMENT_COMPLETED` → `DISPATCHED`)
- Ops console Shipments workflow
- Required documents: `INVOICE`, `AWB`, `PAYMENT_PROOF`, `AIRLINE_PAYMENT_RECEIPT` (LPO optional)
- Roles, alerts, troubleshooting

## Files

- `golyt-finance-shipment-guide.html` — source
- `GoLyt-Finance-Shipment-Guide.pdf` — generated output
- `logo.png` — cover logo

## Regenerate the PDF

```bash
cd docs/finance-guide
google-chrome --headless --no-sandbox --disable-gpu --no-pdf-header-footer \
  --print-to-pdf=GoLyt-Finance-Shipment-Guide.pdf \
  "file://$PWD/golyt-finance-shipment-guide.html"
```
