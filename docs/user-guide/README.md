# GoLyt Platform User Guide

A single, print-ready A4 guide that covers the whole GoLyt BRD V3 platform as built.

## Contents

| Part | Topic |
| ---- | ----- |
| A | Platform overview — four surfaces, dual entry, two payment models, public five events, booking statuses, custody ranks, seeded users |
| B | Public website (traveller) — Book (Individual), quote → pay Card(CRDB)/MM, track, account, cancel, support, referral |
| C | Business Partner portal — register/login, partner rate (default USD 75.65), dashboard, partner pays, no second charge at KIA |
| D | Ops console — who can login; every major menu (Dashboard through Users, incl. Shipments, Partners, CX desk, Revenue queue) |
| E | Finance officer day — SUBMITTED → four docs → Payment Completed; Revenue queue vs customer CRDB fee |
| F | CX Officer — Search 360 (masking), cases, interactions, queues, amendment requests; hard limits |
| G | Flutter officer app — KIA desk pay, intake/seal, top-up for extra/overweight, shipments, manifests, confirm flight departure |
| H | Flutter officer app — ZNZ receive, storage, DRIVER assign + geofence hotel POD, exceptions |
| I | Daily tips & FAQ — unpaid blocks bags, handover ≠ Departed, partial delivery, who to call |

## Files

- `golyt-platform-user-guide.html` — source (self-contained styles, A4 `@page`)
- `GoLyt-Platform-User-Guide.pdf` — generated output
- `screenshots/ops/` — `guide-01` … `guide-15` ops console screenshots (+ `guide-01b`, `guide-01c`)
- `screenshots/public/` — `customer-01` … `customer-09` website screenshots
- `screenshots/app/` — `app-01` … `app-11` officer phone app screenshots
- `screenshots/logo.png` — cover logo

Topics without a captured shot (Partners, CX desk, Revenue queue detail, hotel POD fields, Shipments) are described in text with a dashed “screen” callout — do not invent image filenames.

## Regenerate the PDF

Requires Google Chrome / Chromium.

```bash
cd docs/user-guide
google-chrome --headless --no-sandbox --disable-gpu --no-pdf-header-footer \
  --print-to-pdf=GoLyt-Platform-User-Guide.pdf \
  "file://$PWD/golyt-platform-user-guide.html"
```

Check the result:

```bash
ls -lh GoLyt-Platform-User-Guide.pdf
file GoLyt-Platform-User-Guide.pdf
pdfinfo GoLyt-Platform-User-Guide.pdf   # optional, needs poppler-utils
```

For the dedicated **all-channel onboarding → ZNZ hotel POD** execution guide, see `docs/onboarding-guide/`.

## Editing tips

- Edit `golyt-platform-user-guide.html` directly; each chapter is a `<section class="page">`
  and prints on its own page. Part dividers use `<section class="part-divider">`.
- Image paths are relative (`screenshots/ops/...`, `screenshots/public/...`, `screenshots/app/...`).
  Replace a PNG with the same file name to refresh a figure without editing the HTML.
- Use `.shot.narrow` / `.shot.medium` / `.shot.phone` to control screenshot width for tall or phone captures.
- Use `.screen-desc` for topics that need a textual screen description until a screenshot exists.

## Refreshing screenshots

- Ops console screenshots: see `glyt-admin-ui/docs/user-guide/` (`capture-screenshots.mjs`, `mock-api.mjs`).
- Website screenshots: capture from `glyt-website` (`npm run dev`) at about 1024 px wide, and save as
  `screenshots/public/customer-NN-*.png`.
- Officer app screenshots: run `flutter run -d chrome --web-port=5199 --dart-define=BACKEND_URL=http://127.0.0.1:8070`
  from `glyt-app`, sign in as `kia@golyt.co.tz` / `znz@golyt.co.tz`, capture phone-width views into
  `screenshots/app/app-NN-*.png`.
- Priority recaptures for BRD V3 gaps: Pricing (4 rates), Partners + per-partner rate, CX desk, Shipments (INVOICE/AWB/PAYMENT_PROOF/AIRLINE_PAYMENT_RECEIPT), Revenue queue, DRIVER hotel POD.

## Known screenshot note

`customer-05-book.png` may show a quote total of `TZS NaN` if captured without a configured retail price.
Recapture against a running backend when convenient; the guide text uses the seeded retail **USD 89** amount.
