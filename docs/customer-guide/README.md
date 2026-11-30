# GoLyt Website Customer Guide

Print-ready A4 guide for travellers using the public website.

The same content is also available live on the public site at **`#/guide`**
(header **Guide**, home / How / FAQ entry points).

## Contents

- What GoLyt does (KIA → Zanzibar hotel)
- Browse: home, how it works, services, pricing
- Book: quote, hotel, pay (card via CRDB / mobile money)
- Account, Track (5-event timeline), FAQ

## Files

- `golyt-website-customer-guide.html` — source
- `GoLyt-Website-Customer-Guide.pdf` — generated output
- `logo.png` — cover logo
- Screenshots loaded from `../user-guide/screenshots/public/`

## Regenerate the PDF

```bash
cd docs/customer-guide
google-chrome --headless --no-sandbox --disable-gpu --no-pdf-header-footer \
  --print-to-pdf=GoLyt-Website-Customer-Guide.pdf \
  "file://$PWD/golyt-website-customer-guide.html"
```
