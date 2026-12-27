import hashlib
import hmac
import json
import os
import time
import uuid
import random
import traceback
import getpass
from pathlib import Path

from urllib.request import Request, urlopen
from urllib.error import HTTPError, URLError
from http.client import RemoteDisconnected, IncompleteRead
import ssl
from concurrent.futures import ThreadPoolExecutor


BASE_URL = os.getenv(
    "SIM_BASE_URL",
    "http://127.0.0.1:8080"
).rstrip("/")
PAYMENT_SECRET = os.environ.get("PAYMENT_WEBHOOK_SECRET")

# Dedicated synthetic test location.
def isolated_center():
    # Broad synthetic area, separated from normal Hyderabad workloads.
    return (random.uniform(10, 28), random.uniform(72, 86))

LAT, LNG = isolated_center()
RUN_FILE = None
RUN_ORDERS = []
ADMIN = None


def start_run():
    global RUN_FILE, ADMIN
    require(bool(PAYMENT_SECRET), "PAYMENT_WEBHOOK_SECRET is missing")
    api("GET", "/actuator/health")
    email = os.getenv("SIM_ADMIN_EMAIL") or input("Admin email: ").strip()
    password = os.getenv("SIM_ADMIN_PASSWORD") or getpass.getpass("Admin password: ")
    auth = api("POST", "/api/auth/login", body={"email": email, "password": password})
    token = auth.get("token") or auth.get("access_token")
    require(bool(token), "Admin login returned no token")
    ADMIN = {"token": token}
    folder = Path(__file__).resolve().parent.parent / "simulation-results"
    folder.mkdir(exist_ok=True)
    RUN_FILE = folder / f"phase8-{uuid.uuid4()}.json"
    RUN_FILE.write_text("[]", encoding="utf-8")
    print(f"Run manifest: {RUN_FILE}")


def record_order(order, customer, restaurant):
    require(RUN_FILE is not None, "Call start_run before creating orders")
    RUN_ORDERS.append({"id": order["id"], "customer_id": customer["id"],
                       "restaurant_id": restaurant["id"]})
    temporary = RUN_FILE.with_suffix(".tmp")
    temporary.write_text(json.dumps(RUN_ORDERS, indent=2), encoding="utf-8")
    temporary.replace(RUN_FILE)


def run_suite(label, *checks):
    started = time.monotonic()
    failed = False
    try:
        start_run()
        for check in checks:
            check()
    except Exception:
        failed = True
        traceback.print_exc()
    finally:
        if RUN_FILE is not None:
            from cleanup_surge import resolve_orders
            try:
                resolve_orders(RUN_ORDERS, ADMIN)
            except Exception:
                failed = True
                traceback.print_exc()
                print(f"Unresolved orders: inspect {RUN_FILE}")
    print(f"{label}: {'FAIL' if failed else 'PASS'} ({time.monotonic()-started:.2f}s)")
    if failed:
        raise SystemExit(1)



def require(condition, message):
    if not condition:
        raise AssertionError(message)


def api(method, path, token=None, body=None,
        headers=None, expected=200):

    method = method.upper()

    request_headers = {
        "Content-Type": "application/json"
    }

    if token:
        request_headers["Authorization"] = f"Bearer {token}"

    if headers:
        request_headers.update(headers)

    data = None

    if body is not None:
        data = (
            body if isinstance(body, bytes)
            else json.dumps(body).encode("utf-8")
        )

    # Retry only operations that support safe repetition.
    retry_safe = (
        method == "GET"
        or (
            method == "POST"
            and path == "/api/orders"
            and "Idempotency-Key" in request_headers
        )
        or (
            method == "POST"
            and path.startswith("/api/riders/")
            and (
                path.endswith("/location")
                or (
                    "/offers/" in path
                    and path.endswith("/accept")
                )
            )
        )
        or (
            method == "POST"
            and path.startswith("/api/orders/")
            and path.endswith("/status")
        )
    )

    max_attempts = (
        max(1, int(os.getenv("SIM_HTTP_ATTEMPTS", "1")))
        if retry_safe else 1
    )

    timeout = int(os.getenv("SIM_HTTP_TIMEOUT", "30"))

    for attempt in range(max_attempts):

        request = Request(
            BASE_URL + path,
            data=data,
            headers=request_headers,
            method=method
        )

        try:
            with urlopen(request, timeout=timeout) as response:
                status = response.status
                raw = response.read()

        except HTTPError as error:
            status = error.code
            raw = error.read()

            if (
                status != expected
                and status in (502, 503, 504)
                and attempt + 1 < max_attempts
            ):
                delay = min(4, 0.5 * (2 ** attempt))
                delay += random.uniform(0, 0.5)

                print(
                    f"[RETRY] {method} {path}: "
                    f"HTTP {status}, waiting {delay:.2f}s",
                    flush=True
                )

                time.sleep(delay)
                continue

        except (
            URLError,
            TimeoutError,
            ConnectionError,
            ssl.SSLError,
            RemoteDisconnected,
            IncompleteRead
        ) as error:

            if attempt + 1 >= max_attempts:
                raise

            delay = min(4, 0.5 * (2 ** attempt))
            delay += random.uniform(0, 0.5)

            print(
                f"[RETRY] {method} {path}: "
                f"{type(error).__name__}, "
                f"waiting {delay:.2f}s",
                flush=True
            )

            time.sleep(delay)
            continue

        require(
            status == expected,
            f"{method} {path}: expected {expected}, "
            f"received {status}: "
            f"{raw.decode('utf-8', errors='replace')}"
        )

        return json.loads(raw) if raw else {}

    raise RuntimeError(
        f"Request attempts exhausted: {method} {path}"
    )

def create_actors():
    return api(
        "POST",
        "/api/eval/actors",
        body={
            "riders": 1,
            "restaurants": 1,
            "customers": 1,
            "near": {
                "lat": LAT,
                "lng": LNG
            },
            "rider_capacity": 2
        }
    )


def create_order(customer, restaurant, lat, lng):

    require(RUN_FILE is not None, "Call start_run before creating orders")
    key = str(uuid.uuid4())

    body = {
        "restaurant_id": restaurant["id"],
        "items": [
            {
                "name": "Simulator Test Meal",
                "quantity": 1,
                "unit_price": 250
            }
        ],
        "drop": {
            "lat": lat,
            "lng": lng
        }
    }

    order = api(
        "POST",
        "/api/orders",
        token=customer["token"],
        body=body,
        headers={"Idempotency-Key": key}
    )

    record_order(order, customer, restaurant)

    require(order["status"] == "PLACED",
            "New order must be PLACED")

    duplicate = api(
        "POST",
        "/api/orders",
        token=customer["token"],
        body=body,
        headers={"Idempotency-Key": key}
    )

    require(
        duplicate["id"] == order["id"],
        "Idempotency returned a different order"
    )

    return order


def get_order(order_id, customer):

    return api(
        "GET",
        f"/api/orders/{order_id}",
        token=customer["token"]
    )


def pay_order(order):

    payload = {
        "id": str(uuid.uuid4()),
        "type": "payment.succeeded",
        "data": {
            "order_id": order["id"],
            "amount": order["total"]
        }
    }

    raw = json.dumps(
        payload,
        separators=(",", ":")
    ).encode("utf-8")

    timestamp = str(int(time.time()))

    signed_content = (
        timestamp.encode("utf-8") + b"." + raw
    )

    signature = hmac.new(
        PAYMENT_SECRET.encode("utf-8"),
        signed_content,
        hashlib.sha256
    ).hexdigest()

    api(
        "POST",
        "/api/payments/webhook",
        body=raw,
        headers={
            "X-Signature": (
                f"t={timestamp},v1={signature}"
            )
        }
    )


def update_status(order_id, actor, status,
                  expected=200):

    return api(
        "POST",
        f"/api/orders/{order_id}/status",
        token=actor["token"],
        body={"status": status},
        expected=expected
    )


def prepare_order(order, customer, restaurant):

    pay_order(order)

    paid = get_order(order["id"], customer)

    require(
        paid["paid_at"] is not None,
        "Payment was not recorded"
    )

    update_status(
        order["id"], restaurant, "ACCEPTED"
    )

    update_status(
        order["id"], restaurant, "READY"
    )


def update_location(rider, lat=LAT, lng=LNG):

    api(
        "POST",
        f"/api/riders/{rider['id']}/location",
        token=rider["token"],
        body={
            "lat": lat,
            "lng": lng
        },
        expected=204
    )


def get_offers(rider):

    result = api(
        "GET",
        f"/api/riders/{rider['id']}/offers",
        token=rider["token"]
    )

    return result["offers"]


def accept_offer(rider, offer):

    result = api(
        "POST",
        f"/api/riders/{rider['id']}"
        f"/offers/{offer['offer_id']}/accept",
        token=rider["token"]
    )

    require(
        result["status"] == "ACCEPTED",
        "Offer acceptance failed"
    )

    require(
        result["rider_id"] == rider["id"],
        "Unexpected assigned rider"
    )


def wait_for_offers(rider, order_ids, timeout=25):

    deadline = time.monotonic() + timeout
    expected_ids = set(order_ids)

    while time.monotonic() < deadline:

        update_location(rider)

        offers = get_offers(rider)

        require(
            len(offers) <= 2,
            "Rider received more than two pending offers"
        )

        matching = [
            offer for offer in offers
            if offer["order_id"] in expected_ids
        ]

        if {o["order_id"] for o in matching} == expected_ids:
            return matching

        time.sleep(1)

    raise AssertionError(
        f"Timed out waiting for offers: {order_ids}"
    )


def verify_no_offer(rider, order_id, duration=8):

    deadline = time.monotonic() + duration

    while time.monotonic() < deadline:

        update_location(rider)

        offers = get_offers(rider)

        require(
            all(
                offer["order_id"] != order_id
                for offer in offers
            ),
            "Third order offered to a full rider"
        )

        time.sleep(1)


def wait_for_tracking_event(order_id, customer, predicate):

    request = Request(
        BASE_URL + f"/api/orders/{order_id}/track",
        headers={
            "Authorization": f"Bearer {customer['token']}",
            "Accept": "text/event-stream"
        },
        method="GET"
    )

    deadline = time.monotonic() + 15

    with urlopen(request, timeout=15) as response:

        require(
            "text/event-stream" in
            response.headers.get("Content-Type", ""),
            "Expected SSE content type"
        )

        data_lines = []

        while time.monotonic() < deadline:

            try:
                raw = response.readline()
            except TimeoutError as error:
                raise AssertionError(f"SSE timeout for order {order_id}: expected snapshot not received") from error

            if not raw:
                break

            line = raw.decode("utf-8").rstrip("\r\n")

            if line.startswith("data:"):
                data_lines.append(line[5:].strip())

            elif not line and data_lines:

                event = json.loads("\n".join(data_lines))
                data_lines.clear()

                require(
                    event["order_id"] == order_id,
                    "Tracking event belongs to another order"
                )

                snapshot = event.get("data")

                # Ignore events without a valid tracking snapshot.
                if not isinstance(snapshot, dict):
                    continue

                if predicate(snapshot):
                    return snapshot

    raise AssertionError(
        f"Expected tracking event not received: {order_id}"
    )


def verify_batch_tracking(first, second, rider, customer):

    target_lat = LAT + 0.002
    target_lng = LNG + 0.002

    def matches_location(snapshot):

        location = snapshot.get("rider_location")

        return (
            snapshot.get("rider_id") == rider["id"]
            and location is not None
            and abs(location["lat"] - target_lat) < 0.00001
            and abs(location["lng"] - target_lng) < 0.00001
            and snapshot.get("eta_seconds") is not None
        )

    with ThreadPoolExecutor(max_workers=2) as executor:

        first_future = executor.submit(
            wait_for_tracking_event,
            first["id"],
            customer,
            matches_location
        )

        second_future = executor.submit(
            wait_for_tracking_event,
            second["id"],
            customer,
            matches_location
        )

        time.sleep(1)

        update_location(rider, target_lat, target_lng)

        first_snapshot = first_future.result(timeout=20)
        second_snapshot = second_future.result(timeout=20)

    require(
        first_snapshot["eta_seconds"] > 0,
        "First order ETA must be positive"
    )

    require(
        second_snapshot["eta_seconds"] > 0,
        "Second order ETA must be positive"
    )

    print("[PASS] SSE tracking available for both batched orders")
    print("[PASS] Both orders contain updated rider location and ETA")

def verify_incompatible_batching():

    # Use a separate test area from the previous workflow.
    lat, lng = isolated_center()

    actors = api(
        "POST",
        "/api/eval/actors",
        body={
            "riders": 1,
            "restaurants": 1,
            "customers": 1,
            "near": {
                "lat": lat,
                "lng": lng
            },
            "rider_capacity": 2
        }
    )

    rider = actors["riders"][0]
    restaurant = actors["restaurants"][0]
    customer = actors["customers"][0]

    first = create_order(
        customer, restaurant,
        lat + 0.005, lng
    )

    prepare_order(first, customer, restaurant)

    update_location(rider, lat, lng)

    deadline = time.monotonic() + 25
    first_offer = None

    while time.monotonic() < deadline:

        offers = get_offers(rider)

        first_offer = next(
            (
                offer for offer in offers
                if offer["order_id"] == first["id"]
            ),
            None
        )

        if first_offer:
            break

        time.sleep(1)

    require(
        first_offer is not None,
        "Initial order offer not received"
    )

    accept_offer(rider, first_offer)

    # More than 4 km between destinations.
    # Exceeds the configured 2 km batching limit.
    second = create_order(
        customer, restaurant,
        lat + 0.045, lng
    )

    prepare_order(second, customer, restaurant)

    deadline = time.monotonic() + 8

    while time.monotonic() < deadline:

        update_location(rider, lat, lng)

        offers = get_offers(rider)

        require(
            all(
                offer["order_id"] != second["id"]
                for offer in offers
            ),
            "Incompatible order incorrectly batched"
        )

        time.sleep(1)

    require(
        get_order(second["id"], customer)["rider_id"] is None,
        "Incompatible order incorrectly assigned"
    )

    print("[PASS] Incompatible batching rejected despite free capacity")

    # Complete the first order to release the reserved slot.
    update_status(first["id"], rider, "PICKED_UP")
    update_status(first["id"], rider, "DELIVERED")

    deadline = time.monotonic() + 25
    second_offer = None

    while time.monotonic() < deadline:

        update_location(rider, lat, lng)

        second_offer = next(
            (
                offer for offer in get_offers(rider)
                if offer["order_id"] == second["id"]
            ),
            None
        )

        if second_offer:
            break

        time.sleep(1)

    require(
        second_offer is not None,
        "Independent delivery offer not received"
    )

    accept_offer(rider, second_offer)

    update_status(second["id"], rider, "PICKED_UP")
    update_status(second["id"], rider, "DELIVERED")

    print("[PASS] Incompatible order delivered independently")

def functional_test():

    actors = create_actors()

    rider = actors["riders"][0]
    restaurant = actors["restaurants"][0]
    customer = actors["customers"][0]

    print("[PASS] Evaluation actors created")

    # Identical drop locations guarantee proximity
    # and minimize additional batching detour.
    first = create_order(
        customer, restaurant,
        LAT + 0.005, LNG + 0.005
    )

    second = create_order(
        customer, restaurant,
        LAT + 0.005, LNG + 0.005
    )

    print("[PASS] Order creation and idempotency")

    prepare_order(first, customer, restaurant)
    prepare_order(second, customer, restaurant)

    print("[PASS] Signed payments and READY transitions")

    update_location(rider)

    offers = wait_for_offers(
        rider,
        [first["id"], second["id"]]
    )

    print("[PASS] Two compatible orders offered to one rider")

    for offer in offers:
        accept_offer(rider, offer)

    for order in [first, second]:

        assigned = get_order(order["id"], customer)

        require(
            assigned["rider_id"] == rider["id"],
            "Batch assignment mismatch"
        )

    print("[PASS] Both orders assigned to the same rider")

    verify_batch_tracking(first, second, rider, customer)

    third = create_order(
        customer, restaurant,
        LAT + 0.005, LNG + 0.005
    )

    prepare_order(third, customer, restaurant)

    verify_no_offer(rider, third["id"])

    waiting = get_order(third["id"], customer)

    require(
        waiting["rider_id"] is None,
        "Third order assigned despite full capacity"
    )

    print("[PASS] Third order blocked by rider capacity")

    # Identical destinations use Java UUID.compareTo
    # as the deterministic delivery-order tie-breaker.
    def java_uuid_key(order):

        value = uuid.UUID(order["id"]).int

        high = value >> 64
        low = value & ((1 << 64) - 1)

        if high >= (1 << 63):
            high -= 1 << 64

        if low >= (1 << 63):
            low -= 1 << 64

        return high, low

    first, second = sorted(
        [first, second],
        key=java_uuid_key
    )

    update_status(first["id"], rider, "PICKED_UP")

    rejected = update_status(
        first["id"],
        rider,
        "DELIVERED",
        expected=409
    )

    require(
        rejected.get("code") == "BATCH_PICKUP_INCOMPLETE",
        "Unexpected pickup validation error"
    )

    print("[PASS] Delivery blocked before both pickups")

    update_status(second["id"], rider, "PICKED_UP")

    rejected = update_status(
        second["id"],
        rider,
        "DELIVERED",
        expected=409
    )

    require(
        rejected.get("code") == "BATCH_DELIVERY_SEQUENCE",
        "Unexpected delivery sequence error"
    )

    print("[PASS] Incorrect delivery sequence rejected")

    update_location(
        rider,
        LAT + 0.005,
        LNG + 0.005
    )

    update_status(first["id"], rider, "DELIVERED")
    update_status(second["id"], rider, "DELIVERED")

    for order in [first, second]:

        delivered = get_order(order["id"], customer)

        require(
            delivered["status"] == "DELIVERED",
            "Order was not delivered"
        )

    print("[PASS] Both batched orders delivered")

    offers = wait_for_offers(rider, [third["id"]])

    accept_offer(rider, offers[0])

    update_status(third["id"], rider, "PICKED_UP")
    update_status(third["id"], rider, "DELIVERED")

    require(
        get_order(third["id"], customer)["status"]
        == "DELIVERED",
        "Third order delivery failed"
    )

    print("[PASS] Released capacity reused successfully")

    print("\nCreated order IDs:")
    for order in [first, second, third]:
        print(order["id"])


if __name__ == "__main__":
    import sys
    sys.modules["simulator"] = sys.modules[__name__]
    run_suite("FUNCTIONAL VERIFICATION", functional_test, verify_incompatible_batching)
