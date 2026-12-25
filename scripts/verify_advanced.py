import math
import os
import time

import traceback

from simulator import (
    api,
    isolated_center,
    run_suite,
    require,
    create_order,
    prepare_order,
    update_location,
    get_offers,
    accept_offer,
    update_status,
    get_order,
    wait_for_tracking_event
)


ROAD_MULTIPLIER = float(
    os.getenv("ETA_ROAD_DISTANCE_MULTIPLIER", "1.3")
)

SPEED_KMPH = float(
    os.getenv("ETA_AVERAGE_SPEED_KMPH", "20.0")
)


def provision(lat, lng, riders=1):

    return api(
        "POST",
        "/api/eval/actors",
        body={
            "riders": riders,
            "restaurants": 1,
            "customers": 1,
            "near": {
                "lat": lat,
                "lng": lng
            },
            "rider_capacity": 2
        }
    )


def road_distance(start, end):

    lat1, lng1 = map(math.radians, start)
    lat2, lng2 = map(math.radians, end)

    a = (
        math.sin((lat2 - lat1) / 2) ** 2
        + math.cos(lat1)
        * math.cos(lat2)
        * math.sin((lng2 - lng1) / 2) ** 2
    )

    a = max(0.0, min(1.0, a))

    distance = (
        6371.0
        * 2
        * math.atan2(
            math.sqrt(a),
            math.sqrt(1 - a)
        )
    )

    return distance * ROAD_MULTIPLIER


def expected_eta(distance):

    return max(
        1,
        math.ceil(distance / SPEED_KMPH * 3600)
    )


def wait_offer(rider, order_id, position, timeout=25):

    deadline = time.monotonic() + timeout

    while time.monotonic() < deadline:

        update_location(rider, *position)

        for offer in get_offers(rider):

            if offer["order_id"] == order_id:
                return offer

        time.sleep(0.5)

    raise AssertionError(
        f"Offer not received for order {order_id}"
    )


def snapshot(order, customer, status, rider, position):

    def matches(data):

        location = data.get("rider_location")

        return (
            data.get("status") == status
            and data.get("rider_id") == rider["id"]
            and location is not None
            and abs(location["lat"] - position[0]) < 0.000001
            and abs(location["lng"] - position[1]) < 0.000001
            and data.get("eta_seconds") is not None
        )

    return wait_for_tracking_event(
        order["id"],
        customer,
        matches
    )


def assert_eta(label, data, distance):

    expected = expected_eta(distance)
    actual = data["eta_seconds"]

    require(
        abs(actual - expected) <= 1,
        f"{label}: expected {expected}s, got {actual}s"
    )

    print(
        f"[PASS] {label}: "
        f"expected={expected}s, actual={actual}s"
    )


def verify_batch_eta_accuracy():

    print("\n--- BATCH ETA ACCURACY ---")

    center = isolated_center()

    actors = provision(*center)

    rider = actors["riders"][0]
    restaurant = actors["restaurants"][0]
    customer = actors["customers"][0]

    drop_a = (center[0] + .005, center[1] + .005)
    drop_b = (center[0] + .009, center[1] + .005)

    order_a = create_order(
        customer, restaurant, *drop_a
    )

    order_b = create_order(
        customer, restaurant, *drop_b
    )

    update_location(rider, *center)

    prepare_order(order_a, customer, restaurant)

    accept_offer(
        rider,
        wait_offer(rider, order_a["id"], center)
    )

    prepare_order(order_b, customer, restaurant)

    accept_offer(
        rider,
        wait_offer(rider, order_b["id"], center)
    )

    # Obtain actual restaurant coordinates because
    # evaluation actors have randomized locations.
    initial = snapshot(
        order_a, customer, "READY", rider, center
    )

    restaurant_location = initial["restaurant_location"]

    pickup = (
        restaurant_location["lat"],
        restaurant_location["lng"]
    )

    deliveries = [
        (order_a, drop_a),
        (order_b, drop_b)
    ]

    deliveries.sort(
        key=lambda item: road_distance(pickup, item[1])
    )

    first, first_drop = deliveries[0]
    second, second_drop = deliveries[1]

    update_location(rider, *pickup)

    update_status(first["id"], rider, "PICKED_UP")
    update_status(second["id"], rider, "PICKED_UP")

    # Use a position that is not on the direct
    # line between the two delivery destinations.
    position = (center[0] + .003, center[1] + .012)

    update_location(rider, *position)

    first_snapshot = snapshot(
        first, customer, "PICKED_UP", rider, position
    )

    second_snapshot = snapshot(
        second, customer, "PICKED_UP", rider, position
    )

    first_distance = road_distance(
        position, first_drop
    )

    second_distance = (
        first_distance
        + road_distance(first_drop, second_drop)
    )

    assert_eta(
        "First order route ETA",
        first_snapshot,
        first_distance
    )

    assert_eta(
        "Second order includes first delivery",
        second_snapshot,
        second_distance
    )

    require(
        second_snapshot["eta_seconds"]
        > first_snapshot["eta_seconds"],
        "Second delivery ETA must include extra travel"
    )

    # Move to first destination and complete it.
    update_location(rider, *first_drop)

    update_status(first["id"], rider, "DELIVERED")

    remaining = snapshot(
        second,
        customer,
        "PICKED_UP",
        rider,
        first_drop
    )

    assert_eta(
        "Remaining ETA after first delivery",
        remaining,
        road_distance(first_drop, second_drop)
    )

    update_location(rider, *second_drop)

    update_status(second["id"], rider, "DELIVERED")

    require(
        get_order(second["id"], customer)["status"]
        == "DELIVERED",
        "Second delivery was not completed"
    )

    print("[PASS] Numerical batch ETA verification")


def verify_surge_assignment():

    print("\n--- SURGE ASSIGNMENT ---")

    center = isolated_center()

    actors = provision(*center, riders=2)

    occupied = actors["riders"][0]
    idle = actors["riders"][1]

    restaurant = actors["restaurants"][0]
    customer = actors["customers"][0]

    far_away = (center[0] + .6, center[1])

    # Initially make only one rider available.
    update_location(idle, *far_away)
    update_location(occupied, *center)

    drop = (center[0] + .005, center[1] + .005)

    first = create_order(
        customer, restaurant, *drop
    )

    prepare_order(first, customer, restaurant)

    accept_offer(
        occupied,
        wait_offer(occupied, first["id"], center)
    )

    # Eval coordinates vary by at most .005 degrees per axis.
    # Center is within .8 km of pickup; the farther rider is
    # at least 2 km away and still inside the 5 km search radius.
    pickup = center
    farther_position = (center[0] + .025, center[1])

    # Idle rider is nearest to the restaurant.
    update_location(idle, *pickup)

    update_location(
        occupied, *farther_position
    )

    normal = create_order(
        customer, restaurant, *drop
    )

    prepare_order(normal, customer, restaurant)

    normal_offer = wait_offer(
        idle, normal["id"], pickup
    )

    accept_offer(idle, normal_offer)

    print("[PASS] Normal demand selects nearest idle rider")

    # Complete normal order so idle rider has
    # two available slots again.
    update_status(normal["id"], idle, "PICKED_UP")
    update_location(idle, *drop)
    update_status(normal["id"], idle, "DELIVERED")

    # Temporarily move both riders outside the
    # restaurant's dispatch radius.
    update_location(idle, *far_away)
    update_location(occupied, *far_away)

    waiting_orders = []

    for _ in range(5):

        order = create_order(
            customer, restaurant, *drop
        )

        prepare_order(
            order, customer, restaurant
        )

        waiting_orders.append(order)

    # Five waiting orders and three free slots:
    # demand / available capacity = 5 / 3.
    print("[INFO] Prepared surge demand: 5 orders")

    update_location(idle, *pickup)

    update_location(
        occupied, *farther_position
    )

    waiting_ids = {
        order["id"] for order in waiting_orders
    }

    deadline = time.monotonic() + 25
    occupied_offer = None

    while time.monotonic() < deadline:

        update_location(idle, *pickup)

        update_location(
            occupied, *farther_position
        )

        occupied_offer = next(
            (
                offer for offer in get_offers(occupied)
                if offer["order_id"] in waiting_ids
            ),
            None
        )

        if occupied_offer:
            break

        time.sleep(0.5)

    require(
        occupied_offer is not None,
        "No batching offer received during surge"
    )

    accept_offer(occupied, occupied_offer)

    print("[PASS] Occupied rider receives compatible surge order")

    print(
        "[INFO] Surge workload order IDs:",
        ", ".join(sorted(waiting_ids))
    )

    print(
        "[INFO] Surge workload will be resolved by suite cleanup"
    )


if __name__ == "__main__":
    run_suite("ADVANCED VERIFICATION", verify_batch_eta_accuracy, verify_surge_assignment)
