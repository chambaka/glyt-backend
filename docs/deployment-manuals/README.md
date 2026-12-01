# GoLyt deployment manuals (PDF)

Print-ready A4 deployment guides — one per app repository.

| Manual | HTML | PDF |
| --- | --- | --- |
| API / Compose (`glyt-backend`) | `golyt-backend-deployment-manual.html` | `GoLyt-Backend-Deployment-Manual.pdf` |
| Public website (`glyt-website`) | `golyt-website-deployment-manual.html` | `GoLyt-Website-Deployment-Manual.pdf` |
| Ops admin console (`glyt-admin-ui`) | `golyt-admin-ui-deployment-manual.html` | `GoLyt-Admin-UI-Deployment-Manual.pdf` |
| Officer Flutter app (`glyt-app`) | `golyt-app-deployment-manual.html` | `GoLyt-App-Deployment-Manual.pdf` |

## Regenerate all PDFs

```bash
cd /home/lupo/projects/tz.co.chambaka/glyt-backend/docs/deployment-manuals

google-chrome --headless --no-sandbox --disable-gpu --no-pdf-header-footer \
  --print-to-pdf=GoLyt-Backend-Deployment-Manual.pdf \
  "file://$PWD/golyt-backend-deployment-manual.html"

google-chrome --headless --no-sandbox --disable-gpu --no-pdf-header-footer \
  --print-to-pdf=GoLyt-Website-Deployment-Manual.pdf \
  "file://$PWD/golyt-website-deployment-manual.html"

google-chrome --headless --no-sandbox --disable-gpu --no-pdf-header-footer \
  --print-to-pdf=GoLyt-Admin-UI-Deployment-Manual.pdf \
  "file://$PWD/golyt-admin-ui-deployment-manual.html"

google-chrome --headless --no-sandbox --disable-gpu --no-pdf-header-footer \
  --print-to-pdf=GoLyt-App-Deployment-Manual.pdf \
  "file://$PWD/golyt-app-deployment-manual.html"
```

Related ops docs: `docs/production.md`, `docs/cutover.md`.
