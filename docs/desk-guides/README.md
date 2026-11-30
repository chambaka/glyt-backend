# GoLyt desk & officer app guides

Print-ready A4 PDFs for the KIA hub and Zanzibar desk.

| Guide | Audience | PDF |
| ----- | -------- | --- |
| KIA desk customer | Walk-up passengers at Kilimanjaro | `GoLyt-KIA-Desk-Customer-Guide.pdf` |
| KIA officer app | `KIA_OFFICER` on glyt-app | `GoLyt-KIA-Officer-App-Guide.pdf` |
| ZNZ officer app | `ZNZ_OFFICER` on glyt-app | `GoLyt-ZNZ-Officer-App-Guide.pdf` |

## Regenerate

```bash
cd docs/desk-guides

google-chrome --headless --no-sandbox --disable-gpu --no-pdf-header-footer \
  --print-to-pdf=GoLyt-KIA-Desk-Customer-Guide.pdf \
  "file://$PWD/golyt-kia-desk-customer-guide.html"

google-chrome --headless --no-sandbox --disable-gpu --no-pdf-header-footer \
  --print-to-pdf=GoLyt-KIA-Officer-App-Guide.pdf \
  "file://$PWD/golyt-kia-officer-app-guide.html"

google-chrome --headless --no-sandbox --disable-gpu --no-pdf-header-footer \
  --print-to-pdf=GoLyt-ZNZ-Officer-App-Guide.pdf \
  "file://$PWD/golyt-znz-officer-app-guide.html"
```
