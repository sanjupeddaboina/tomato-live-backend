"""Resolve only orders recorded by a Phase 8 verification run."""
import argparse
import getpass
import json
from pathlib import Path
from simulator import api, require, get_order, update_status


def resolve_orders(records, admin):
    # Validate ownership of every record before modifying any order.
    for record in records:
        order = get_order(record['id'], admin)
        require(order['customer_id'] == record['customer_id'] and
                order['restaurant_id'] == record['restaurant_id'],
                f"Manifest ownership mismatch: {record['id']}")
    unresolved = []
    for record in records:
        order_id = record['id']
        try:
            order = get_order(order_id, admin)
            if order['status'] in ('PLACED', 'ACCEPTED', 'READY'):
                update_status(order_id, admin, 'CANCELLED')
                order = get_order(order_id, admin)
            require(order['status'] in ('DELIVERED', 'CANCELLED'),
                    f"Order {order_id} is {order['status']}; assigned rider must finish delivery")
            if order['status'] == 'CANCELLED' and order['paid_at'] is not None:
                require(order['refund_required'], f"Missing refund flag: {order_id}")
            print(f"[RESOLVED] {order_id}: {order['status']}")
        except Exception as error:
            unresolved.append(order_id)
            print(f"[UNRESOLVED] {order_id}: {error}")
    require(not unresolved, f"Unresolved orders: {', '.join(unresolved)}")
    print(f"CLEANUP COMPLETE: {len(records)}/{len(records)}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('manifest', type=Path)
    args = parser.parse_args()
    records = json.loads(args.manifest.read_text(encoding='utf-8'))
    require(isinstance(records, list), 'Invalid manifest')
    auth = api('POST', '/api/auth/login', body={
        'email': input('Admin email: ').strip(),
        'password': getpass.getpass('Admin password: '),
    })
    token = auth.get('token') or auth.get('access_token')
    require(bool(token), 'Admin login returned no token')
    resolve_orders(records, {'token': token})


if __name__ == '__main__':
    main()
