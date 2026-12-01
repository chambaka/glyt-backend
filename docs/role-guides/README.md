# GoLyt role guides (Parts B–H)

Standalone print-ready A4 HTML guides plus Chrome PDFs for each GoLyt role surface.
Visual style matches `docs/user-guide/golyt-platform-user-guide.html`. Screenshots are shared via the `screenshots` symlink → `../user-guide/screenshots`.

| Guide | HTML | PDF | Part |
| --- | --- | --- | --- |
| Website traveller | `golyt-website-traveller-guide.html` | `GoLyt-Website-Traveller-Guide.pdf` | B |
| Partner portal | `golyt-partner-portal-guide.html` | `GoLyt-Partner-Portal-Guide.pdf` | C |
| Ops console | `golyt-ops-console-guide.html` | `GoLyt-Ops-Console-Guide.pdf` | D |
| Finance officer | `golyt-finance-officer-guide.html` | `GoLyt-Finance-Officer-Guide.pdf` | E |
| CX officer | `golyt-cx-officer-guide.html` | `GoLyt-CX-Officer-Guide.pdf` | F |
| KIA officer (Flutter) | `golyt-kia-officer-guide.html` | `GoLyt-KIA-Officer-Guide.pdf` | G |
| ZNZ officer (Flutter) | `golyt-znz-officer-guide.html` | `GoLyt-ZNZ-Officer-Guide.pdf` | H |

Assets in this folder: `logo.png`, `screenshots` (symlink).

Companion guides elsewhere (optional): `docs/onboarding-guide/` (all-channel journey → hotel POD), `docs/customer-guide/`, `docs/desk-guides/`, `docs/finance-guide/`, `docs/corridor-guide/`, full platform book in `docs/user-guide/`.

## Regenerate PDFs (Chrome headless)

```bash
cd /home/lupo/projects/tz.co.chambaka/glyt-backend/docs/role-guides
for pair in \
  "golyt-website-traveller-guide:GoLyt-Website-Traveller-Guide" \
  "golyt-partner-portal-guide:GoLyt-Partner-Portal-Guide" \
  "golyt-ops-console-guide:GoLyt-Ops-Console-Guide" \
  "golyt-finance-officer-guide:GoLyt-Finance-Officer-Guide" \
  "golyt-cx-officer-guide:GoLyt-CX-Officer-Guide" \
  "golyt-kia-officer-guide:GoLyt-KIA-Officer-Guide" \
  "golyt-znz-officer-guide:GoLyt-ZNZ-Officer-Guide"
do
  html=${pair%%:*}; pdf=${pair##*:}
  google-chrome --headless --no-sandbox --disable-gpu --no-pdf-header-footer \
    --print-to-pdf="${pdf}.pdf" "file://$PWD/${html}.html"
done
ls -lh *.pdf
for f in *.pdf; do echo -n "$f: "; pdfinfo "$f" 2>/dev/null | grep Pages || file "$f"; done
```

Requires `google-chrome` (or Chromium) and optionally `pdfinfo` (poppler-utils) for page counts.
