# GoLyt bag QR label printing guide

Print-ready A4 PDF for admins, print vendors, and KIA officers using pre-printed bag labels.

| File | Purpose |
| ---- | ------- |
| `golyt-bag-qr-label-guide.html` | Source |
| `GoLyt-Bag-QR-Label-Guide.pdf` | Generated output |

## Regenerate

```bash
cd docs/label-guide

google-chrome --headless --no-sandbox --disable-gpu --no-pdf-header-footer \
  --print-to-pdf=GoLyt-Bag-QR-Label-Guide.pdf \
  "file://$PWD/golyt-bag-qr-label-guide.html"

ls -lh GoLyt-Bag-QR-Label-Guide.pdf
```
