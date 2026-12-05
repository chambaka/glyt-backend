#!/usr/bin/env python3
"""Full Option A corridor: website quote/pay → KIA bags → Finance → dispatch → hotel delivery."""

import json
import time
from datetime import datetime, timezone
import urllib.error
import urllib.request

BASE = "http://localhost:8080"
JPEG = bytes.fromhex(
    "ffd8ffe000104a46494600010100000100010000ffdb00430006040506050406060506070706080a100a0a09090a140e0f0c1017141818171416161a1d251f1a1b231c1616202c20232627292a29191f2d302d283025282928ffdb0043010707070a080a130a0a13281a161a2828282828282828282828282828282828282828282828282828282828282828282828282828282828282828282828282828ffc00011080040004003012200021101031101ffc4001f0000010501010101010100000000000000000102030405060708090a0bffc400b5100002010303020403050504040000017d01020300041105122131410613516107227114328191a1082342b1c11552d1f02433627282090a161718191a25262728292a3435363738393a434445464748494a535455565758595a636465666768696a737475767778797a838485868788898a92939495969798999aa2a3a4a5a6a7a8a9aab2b3b4b5b6b7b8b9bac2c3c4c5c6c7c8c9cad2d3d4d5d6d7d8d9dae1e2e3e4e5e6e7e8e9eaf1f2f3f4f5f6f7f8f9faffc4001f0100030101010101010101010000000000000102030405060708090a0bffc400b51100020102040403040705040400010277000102031104052131061241510761711322328108144291a1b1c109233352f0156272d10a162434e125f11718191a262728292a35363738393a434445464748494a535455565758595a636465666768696a737475767778797a82838485868788898a92939495969798999aa2a3a4a5a6a7a8a9aab2b3b4b5b6b7b8b9bac2c3c4c5c6c7c8c9cad2d3d4d5d6d7d8d9dae2e3e4e5e6e7e8e9eaf2f3f4f5f6f7f8f9faffda000c03010002110311003f00af4515e61e0cf0b596b7a5cb73772dca3acc6302265030154f707d6be925269a491f9961f0f0a90954a92e551b74bef7f35d8f4fa2b8eff857da57fcfc5f7fdf69ff00c4d1ff000afb4aff009f8beffbed3ff89a5cd3edf897ec70bff3f5ff00e03ff04ec68ae3bfe15f695ff3f17dff007da7ff001347fc2bed2bfe7e2fbfefb4ff00e268e69f6fc43d8e17fe7ebffc07fe09d8d15e75e27f0769fa5687737b6f35d34b16dc0765239603b28f5aed7c3bff0022fe99ff005eb17fe8029c64dbb344d6c3538525569cf99376dade7dd9a15c77c2eff917ee3febe9bff404aec6b8ef85dff22fdc7fd7d37fe8094a5f1af99547fdd6afac7f53b1a28a2b438428a28a00e7fc7dff002295ff00fdb3ff00d18b5a1e1dff00917f4cff00af58bff40159fe3eff00914aff00fed9ff00e8c5ad0f0eff00c8bfa67fd7ac5ffa00acfedfc8ee7fee4bfc4ff2468571df0bbfe45fb8ff00afa6ff00d012bb1ae3be177fc8bf71ff005f4dff00a02512f8d7cc28ff00bad5f58fea763451456870851451401cff008fbfe452bfff00b67ffa316b43c3bff22fe99ff5eb17fe802b3fc7dff2295fff00db3ffd18b5a1e1dff917f4cffaf58bff0040159fdbf91dcffdc97f89fe48d0af3af016bfa6695a3cd05fdcf952b4e5c2f96cdc6d519e01f435e8b59ffd89a57fd032c7ff0001d3fc29ca2db4d1386ad4a14e74eaa6d4adb795fbfa99ff00f099683ff3ff00ff009064ff00e268ff0084cb41ff009fff00fc8327ff00135a1fd89a57fd032c7ff01d3fc28fec4d2bfe81963ff80e9fe14bdff22af82ed2fbd7f919ff00f099683ff3ff00ff009064ff00e268ff0084cb41ff009fff00fc8327ff00135a1fd89a57fd032c7ff01d3fc28fec4d2bfe81963ff80e9fe147bfe417c17697debfc8e5bc5fe25d2750f0edddada5df993c9b36af96e33875279231d01aea7c3bff0022fe99ff005eb17fe8028fec4d2bfe81963ff80e9fe157a3448a358e35544501555460003a00288c5deec55ab5274952a49ef7d6ddadd0ffd9"
)
PDF = b"%PDF-1.4\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n"


class Client:
    def __init__(self, token=None):
        self.token = token

    def call(self, method, path, body=None, expected=200):
        data = None if body is None else json.dumps(body).encode()
        headers = {"Accept": "application/json"}
        if data is not None:
            headers["Content-Type"] = "application/json"
        if self.token:
            headers["Authorization"] = f"Bearer {self.token}"
        request = urllib.request.Request(BASE + path, data=data, headers=headers, method=method)
        try:
            with urllib.request.urlopen(request) as response:
                raw = response.read()
                status = response.status
                payload = json.loads(raw) if raw else None
        except urllib.error.HTTPError as error:
            raw = error.read()
            status = error.code
            payload = json.loads(raw) if raw else None
        if status != expected:
            raise SystemExit(f"{method} {path} -> {status} {payload}, expected {expected}")
        return payload

    def upload_bag_photo(self, bag_id, stage, delivery_id=None):
        boundary = "----golytboundary"
        head = (
            f"--{boundary}\r\n"
            f'Content-Disposition: form-data; name="file"; filename="bag.jpg"\r\n'
            f"Content-Type: image/jpeg\r\n\r\n"
        ).encode()
        tail = f"\r\n--{boundary}--\r\n".encode()
        request = urllib.request.Request(
            (f"{BASE}/api/v1/bags/{bag_id}/photos?stage={stage}" if delivery_id is None
             else f"{BASE}/api/v1/deliveries/{delivery_id}/photo"),
            data=head + JPEG + tail,
            headers={
                "Authorization": f"Bearer {self.token}",
                "Content-Type": f"multipart/form-data; boundary={boundary}",
            },
            method="POST",
        )
        with urllib.request.urlopen(request) as response:
            if response.status != 200:
                raise SystemExit(f"upload {stage} failed")

    def upload_shipment_doc(self, shipment_id, document_type):
        boundary = "----golytdoc"
        head = (
            f"--{boundary}\r\n"
            f'Content-Disposition: form-data; name="file"; filename="{document_type.lower()}.pdf"\r\n'
            f"Content-Type: application/pdf\r\n\r\n"
        ).encode()
        tail = f"\r\n--{boundary}--\r\n".encode()
        request = urllib.request.Request(
            f"{BASE}/api/v1/shipments/{shipment_id}/documents?documentType={document_type}",
            data=head + PDF + tail,
            headers={
                "Authorization": f"Bearer {self.token}",
                "Content-Type": f"multipart/form-data; boundary={boundary}",
            },
            method="POST",
        )
        with urllib.request.urlopen(request) as response:
            if response.status != 200:
                raise SystemExit(f"upload {document_type} failed")
            return json.loads(response.read())


def login(email, password="Golyt#2026"):
    payload = Client().call("POST", "/api/v1/auth/login", {"email": email, "password": password})
    return Client(payload["token"])


def ensure_service(admin):
    services = Client().call("GET", "/api/v1/services")
    if services:
        return services[0]
    created = admin.call("POST", "/api/v1/catalog/services", {
        "code": "KIA-ZNZ-TRANSFER",
        "name": "KIA to Zanzibar bag transfer",
        "description": "Pilot corridor service",
        "active": True,
        "sortOrder": 10,
        "currency": "TZS",
        "amountMinor": 7500000,
        "unit": "BAG",
    })
    return created


def desk_paid_booking(admin):
    """Entry B: KIA desk quote → PENDING_PAYMENT booking → staff PSP → OPEN."""
    service = ensure_service(admin)
    stamp = str(int(time.time()))[-7:]
    kia = login("kia@golyt.co.tz")
    customer = kia.call("POST", "/api/v1/customers", {
        "fullName": "Desk Walkup",
        "phone": f"25571{stamp}",
        "email": f"desk{stamp}@example.com",
        "nationality": "TZ",
        "passportNumber": f"D{stamp}",
    })
    quote = kia.call("POST", "/api/v1/staff/quotations", {
        "serviceId": service["id"],
        "bagCount": 2,
    })
    kia.call("POST", "/api/v1/bookings", {
        "customerId": customer["id"],
        "quotationId": quote["id"],
        "internationalArrivalFlight": "KQ 480",
        "kiaArrivalDate": "2026-09-27",
        "zanzibarTravelDate": "2026-09-28",
        "zanzibarDepartureDate": "2026-10-05",
        "zanzibarHotel": "",
    }, expected=400)
    booking = kia.call("POST", "/api/v1/bookings", {
        "customerId": customer["id"],
        "quotationId": quote["id"],
        "internationalArrivalFlight": "KQ 480",
        "kiaArrivalDate": "2026-09-27",
        "zanzibarTravelDate": "2026-09-28",
        "zanzibarDepartureDate": "2026-10-05",
        "zanzibarFlight": "PW 714",
        "zanzibarHotel": "Acceptance Test Hotel",
        "notes": "Entry B desk acceptance",
    })
    assert booking["status"] == "PENDING_PAYMENT"
    assert booking["quotationId"] == quote["id"]

    # Bags blocked until paid.
    kia.call("POST", "/api/v1/bags", {
        "bookingId": booking["id"],
        "bag": {"bagType": "SUITCASE", "color": "Black", "weightKg": 12, "description": "Desk bag", "originalAirlineTag": "D1"},
    }, expected=400)

    payment = kia.call("POST", "/api/v1/payments/staff-initiate", {
        "provider": "MOBILE_MONEY",
        "bookingId": booking["id"],
        "quotationId": quote["id"],
        "idempotencyKey": f"desk-{booking['id']}-{quote['id']}",
    })
    completed = kia.call(
        "POST",
        f"/api/v1/payments/sandbox/complete?paymentId={payment['id']}&ref={payment.get('externalRef') or ''}",
    )
    paid = completed.get("payment") or completed
    assert paid["status"] == "SUCCEEDED"
    open_booking = kia.call("GET", f"/api/v1/bookings/{booking['id']}")
    assert open_booking["status"] == "OPEN"
    return open_booking


def website_paid_booking(admin):
    """Option A / Entry A: customer quote → book → traveller PSP pay → OPEN booking."""
    service = ensure_service(admin)
    stamp = str(int(time.time()))[-7:]
    email = f"traveller{stamp}@example.com"
    phone = f"25570{stamp}"
    registered = Client().call("POST", "/api/v1/customer/auth/register", {
        "fullName": "Asha Mwinyi",
        "email": email,
        "phone": phone,
        "password": "Traveller#2026xx",
        "nationality": "TZ",
        "passportNumber": f"T{stamp}",
        "preferredLanguage": "en",
    })
    customer = Client(registered["token"])
    quote = customer.call("POST", "/api/v1/customer/quotations", {
        "serviceId": service["id"],
        "bagCount": 2,
    })
    # Hotel is required for website bookings.
    customer.call("POST", "/api/v1/customer/bookings", {
        "quotationId": quote["id"],
        "internationalArrivalFlight": "KQ 480",
        "kiaArrivalDate": "2026-09-27",
        "zanzibarTravelDate": "2026-09-28",
        "zanzibarDepartureDate": "2026-10-05",
        "zanzibarHotel": "",
    }, expected=400)
    booking = customer.call("POST", "/api/v1/customer/bookings", {
        "quotationId": quote["id"],
        "internationalArrivalFlight": "KQ 480",
        "kiaArrivalDate": "2026-09-27",
        "zanzibarTravelDate": "2026-09-28",
        "zanzibarDepartureDate": "2026-10-05",
        "zanzibarFlight": "PW 714",
        "zanzibarHotel": "Acceptance Test Hotel",
        "notes": "Website Option A acceptance",
    })
    assert booking["status"] == "PENDING_PAYMENT"
    assert booking["zanzibarHotel"] == "Acceptance Test Hotel"

    payment = customer.call("POST", "/api/v1/payments/initiate", {
        "provider": "MOBILE_MONEY",
        "bookingId": booking["id"],
        "quotationId": quote["id"],
        "idempotencyKey": f"accept-{booking['id']}-{quote['id']}",
    })
    completed = customer.call(
        "POST",
        f"/api/v1/payments/sandbox/complete?paymentId={payment['id']}&ref={payment.get('externalRef') or ''}",
    )
    paid = completed.get("payment") or completed
    assert paid["status"] == "SUCCEEDED"
    bookings = customer.call("GET", "/api/v1/customer/bookings")
    open_booking = next(row for row in bookings if row["id"] == booking["id"])
    assert open_booking["status"] == "OPEN"
    return open_booking


def fix(latitude, longitude):
    return {"latitude": latitude, "longitude": longitude, "accuracyMeters": 5,
            "capturedAt": datetime.now(timezone.utc).isoformat()}


def seal_bag_on_booking(api, booking_id, weight=18, tag="117"):
    bag = api.call("POST", "/api/v1/bags", {"bookingId": booking_id, "bag": {
        "bagType": "SUITCASE", "color": "Navy", "weightKg": weight, "description": "Soft suitcase", "originalAirlineTag": tag
    }})
    assert bag["status"] == "BOOKED"
    api.upload_bag_photo(bag["id"], "KIA_FULL")
    api.upload_bag_photo(bag["id"], "KIA_TAG")
    bag = api.call("POST", f"/api/v1/bags/{bag['id']}/receive", {
        **fix(-3.4294, 37.0745),
        "weightKg": weight, "condition": "GOOD", "prohibitedConfirmed": True, "damageNote": ""
    })
    assert bag["status"] == "RECEIVED_KIA"
    api.upload_bag_photo(bag["id"], "KIA_SEAL")
    bag = api.call("POST", f"/api/v1/bags/{bag['id']}/seal", {
        "sealNumber": "TS" + str(bag["id"]).zfill(4), "condition": "GOOD", "acceptOverweight": False, "damageNote": ""
    })
    assert bag["status"] == "SEALED"
    return bag


def run_corridor(booking, label):
    kia = login("kia@golyt.co.tz")
    first = seal_bag_on_booking(kia, booking["id"], 18, "117")
    second = seal_bag_on_booking(kia, booking["id"], 16, "118")

    shipment = kia.call("POST", "/api/v1/shipments", {
        "bagIds": [first["id"], second["id"]],
        "notes": label,
    })
    assert shipment["code"].startswith("SHP-")
    shipment = kia.call("POST", f"/api/v1/shipments/{shipment['id']}/submit")
    assert shipment["status"] == "SUBMITTED"

    manifest = kia.call("POST", "/api/v1/manifests", {
        "airline": "Precision Air", "flightNumber": "PW401", "manifestDate": "2026-09-28", "route": "JRO-ZNZ", "notes": label
    })
    kia.call("POST", f"/api/v1/manifests/{manifest['id']}/bags", {"bagIds": [first["id"], second["id"]]})
    kia.call("POST", f"/api/v1/manifests/{manifest['id']}/finalise")
    kia.call("POST", f"/api/v1/manifests/{manifest['id']}/handover", expected=400)

    finance = login("finance@golyt.co.tz")
    finance.call("POST", f"/api/v1/shipments/{shipment['id']}/payment-completed", expected=400)
    for doc_type in ("INVOICE", "AWB", "PAYMENT_PROOF", "AIRLINE_PAYMENT_RECEIPT"):
        finance.upload_shipment_doc(shipment["id"], doc_type)
    shipment = finance.call("POST", f"/api/v1/shipments/{shipment['id']}/payment-completed")
    assert shipment["status"] == "PAYMENT_COMPLETED"
    assert shipment["paymentGateOpen"] is True

    manifest = kia.call("POST", f"/api/v1/manifests/{manifest['id']}/handover")
    assert manifest["status"] == "HANDED_OVER"
    kia.call("POST", f"/api/v1/manifests/{manifest['id']}/confirm-departure", fix(-3.4294, 37.0745))
    first = kia.call("GET", f"/api/v1/bags/{first['id']}")
    assert first["status"] == "HANDED_AIRLINE"
    shipment = kia.call("GET", f"/api/v1/shipments/{shipment['id']}")
    assert shipment["status"] == "DISPATCHED"

    znz = login("znz@golyt.co.tz")
    znz.upload_bag_photo(first["id"], "ZNZ_CONDITION")
    znz.upload_bag_photo(first["id"], "ZNZ_SEAL")
    first = znz.call("POST", f"/api/v1/bags/{first['id']}/receive-znz", {
        **fix(-6.222, 39.2249),
        "sealObserved": first["sealNumber"], "sealIntact": True, "sealDamaged": False, "condition": "GOOD", "exceptionNote": ""
    })
    assert first["status"] == "RECEIVED_ZNZ"

    driver = login("driver@golyt.co.tz")
    driver_id = driver.call("GET", "/api/v1/auth/me")["id"]
    assignment = znz.call("POST", "/api/v1/deliveries/assign", {"bagId": first["id"], "driverUserId": driver_id})
    path = f"/api/v1/deliveries/{assignment['id']}"
    assert driver.call("POST", path + "/start-transit", fix(-6.222, 39.2249))["status"] == "IN_TRANSIT"
    driver.upload_bag_photo(first["id"], "HOTEL_DELIVERY", delivery_id=assignment["id"])
    # This synthetic hotel center must be configured on the local acceptance server.
    delivered = driver.call("POST", path + "/complete", {
        **fix(-6.16, 39.19), "hotelStaffFullName": "Test Hotel Desk",
        "handoverDate": datetime.now(timezone.utc).date().isoformat(), "authorityVerified": True,
    })
    assert delivered["status"] == "DELIVERED"
    first = znz.call("GET", f"/api/v1/bags/{first['id']}")
    assert first["status"] == "DELIVERED_HOTEL"

    track = urllib.request.urlopen(first["trackingUrl"])
    html = track.read().decode()
    assert "Collected at Kilimanjaro" in html
    assert "Delivered to hotel" in html
    assert "passport" not in html.lower()

    znz.upload_bag_photo(second["id"], "ZNZ_CONDITION")
    znz.upload_bag_photo(second["id"], "ZNZ_SEAL")
    mismatch = znz.call("POST", f"/api/v1/bags/{second['id']}/receive-znz", {
        **fix(-6.222, 39.2249),
        "sealObserved": "WRONG", "sealIntact": False, "sealDamaged": True, "condition": "DAMAGED", "exceptionNote": "Seal does not match"
    })
    assert mismatch["status"] == "RECEIVED_ZNZ"
    assert mismatch["exceptionState"] == "OPEN"
    assert any(item["type"] == "SEAL_MISMATCH" for item in mismatch["exceptions"])


def main():
    admin = login("lead@golyt.co.tz")

    website = website_paid_booking(admin)
    run_corridor(website, "Entry A website pay")
    print("Entry A passed (website pay → Finance → hotel delivery).")

    desk = desk_paid_booking(admin)
    run_corridor(desk, "Entry B desk pay")
    print("Entry B passed (desk PSP → Finance → hotel delivery).")

    print("Acceptance flow passed (Entry A + Entry B).")


if __name__ == "__main__":
    main()
