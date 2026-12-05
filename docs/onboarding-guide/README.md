# GoLyt customer onboarding journey

Step-by-step execution guide covering **all booking channels** through **KIA custody**, Finance cargo gate, and the **ZNZ hotel last leg (POD)**.

| File | Description |
| --- | --- |
| `golyt-customer-onboarding-journey.html` | Print-ready A4 HTML |
| `GoLyt-Customer-Onboarding-Journey.pdf` | Chrome headless PDF |
| `guide-common.css` | Shared print styles |
| `logo.png` | Cover logo |

## Channels covered

1. **Website** — `INDIVIDUAL` (retail; optional referral still retail)
2. **KIA walk-in** — `WALK_IN` (desk quote + Card / mobile money)
3. **Partner portal** — `PARTNER` (Business Partner rate; no second charge at desk)

Then shared corridor: OPEN → intake → seal → Finance Payment Completed → dispatch → ZNZ receive → hotel transit → hotel POD → `DELIVERED_HOTEL`.

## Regenerate PDF

```bash
cd /home/lupo/projects/tz.co.chambaka/glyt-backend/docs/onboarding-guide
google-chrome --headless --no-sandbox --disable-gpu --no-pdf-header-footer \
  --print-to-pdf="GoLyt-Customer-Onboarding-Journey.pdf" \
  "file://$PWD/golyt-customer-onboarding-journey.html"
pdfinfo GoLyt-Customer-Onboarding-Journey.pdf | grep Pages
```

Companions: `docs/corridor-guide/`, `docs/desk-guides/`, `docs/role-guides/` (Parts B–H).
