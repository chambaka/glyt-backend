# Hotel delivery and location evidence

ZNZ officers and admins assign received, stored or ready bags using
`POST /api/v1/deliveries/assign` with `bagId`, `driverUserId`, and optional
`notes`. `GET /api/v1/deliveries/drivers` lists active drivers. In the staff
app, open **Menu → Hotel delivery**, search for a bag and choose **Assign driver**.
On a newly seeded database the driver account is `driver@golyt.co.tz`;
on existing installations provision a staff account with role `DRIVER`.

Drivers sign into the staff app to see their own deliveries. Start transit
at ZNZ. At the hotel, capture a delivery photo and enter the authorised
recipient's name and handover date. A failed delivery needs a reason but
can be reported without GPS. This opens a `FAILED_HOTEL_DELIVERY` exception;
it does not assert that a bag in transit has been returned to storage.

The driver endpoints under `/api/v1/deliveries` are `GET /mine`,
`POST /{id}/start-transit`, `POST /{id}/photo` (multipart field `file`),
`POST /{id}/complete`, and `POST /{id}/fail`. Location fields are top-level
JSON keys: `latitude`, `longitude`, optional `accuracyMeters`, and UTC
`capturedAt` (ISO 8601). Failure uses `reason`; completion uses
`hotelStaffFullName`, `handoverDate` (`YYYY-MM-DD`), `authorityVerified`, and
optional `notes`.

KIA intake and manifest departure use the KIA perimeter; ZNZ receipt and
hotel transit start use the ZNZ perimeter. Hotel completion checks the **booked
hotel's** configured center, never a center reported by the driver. Set these
centers before dispatching real hotel deliveries. For example, in a deployment
override (replace the example name and coordinates with verified values):

```yaml
app:
  geofence:
    hotels:
      "[Example Hotel]": {latitude: -6.16, longitude: 39.19}
```

Default airport radius: 2,500 m; hotel radius: 200 m; maximum fix age: 120 s.
A missing hotel center, invalid fix or out-of-zone fix rejects the action. An
admin can use the normal bag or manifest endpoint with a nonblank
`overrideReason`; the audit evidence retains `locationValid: false` and the
reason in `validationNote`. No continuous or background tracking is required.

For `scripts/acceptance.py`, enable the local `acceptance` Spring profile on
the seeded API. It supplies a synthetic center for `Acceptance Test Hotel`.
