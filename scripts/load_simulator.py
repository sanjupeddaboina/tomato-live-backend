"""Local Tomato Live load test. Requires Phase 8 simulator.py beside this file."""
import argparse
import json
import math
import random
import threading
import time
import uuid
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path
import simulator as s
from cleanup_surge import resolve_orders


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--orders', type=int, required=True)
    p.add_argument('--riders', type=int, default=100)
    p.add_argument('--workers', type=int, default=16)
    p.add_argument('--timeout', type=int, default=600)
    a = p.parse_args()
    if not (1 <= a.orders <= 800 and 1 <= a.riders <= 100 and 1 <= a.workers <= 32 and a.timeout >= 60):
        p.error('orders 1..800, riders 1..100, workers 1..32, timeout >=60')
    s.start_run()
    lock = threading.Lock()
    stop = threading.Event()
    ready = threading.Event()
    records = {}
    assignments = {}
    delivered = set()
    errors = []
    latencies = []
    movement = {}
    peak = 0
    submission_seconds = None
    tracking = None
    started = time.monotonic()
    report_path = s.RUN_FILE.with_name(s.RUN_FILE.stem + '-load-report.json')
    def error(message):
        with lock:
            errors.append(str(message))
        print('[ERROR]', message, flush=True)
    def provision(nr, ns, nc):
        return s.api('POST', '/api/eval/actors', body={'riders':nr,'restaurants':ns,'customers':nc,'near':{'lat':s.LAT,'lng':s.LNG},'rider_capacity':2})
    def create(i):
        customer = customers[i]
        restaurant = restaurants[i % len(restaurants)]
        body = {'restaurant_id':restaurant['id'],'items':[{'name':'Load meal','quantity':1,'unit_price':250}], 'drop':{'lat':s.LAT+random.uniform(-.004,.004),'lng':s.LNG+random.uniform(-.004,.004)}}
        key = str(uuid.uuid4())
        t = time.monotonic()
        # Same key on transport failure: recover a possibly committed creation.
        for attempt in range(2):
            try:
                order = s.api('POST','/api/orders',token=customer['token'],body=body,headers={'Idempotency-Key':key})
                break
            except (OSError, TimeoutError):
                if attempt: raise
        with lock:
            s.record_order(order, customer, restaurant)
            records[order['id']] = (customer, restaurant, time.monotonic())
            latencies.append(time.monotonic()-t)
        return order
    def prepare(order):
        customer, restaurant, _ = records[order['id']]
        s.prepare_order(order, customer, restaurant)
    def rider_loop(rider):
        nonlocal peak
        rid = rider['id']
        active = []
        next_ping = time.monotonic() + random.uniform(0, 5)
        try:
            while not stop.is_set():
                now = time.monotonic()
                if now >= next_ping:
                    s.update_location(rider,s.LAT+random.uniform(-.005,.005),s.LNG+random.uniform(-.005,.005))
                    with lock: movement[rid] = movement.get(rid,0)+1
                    next_ping = now+5
                if not ready.is_set():
                    stop.wait(.25)
                    continue
                for offer in s.get_offers(rider):
                    oid = offer['order_id']
                    with lock: known = oid in records
                    if not known: continue
                    try:
                        s.accept_offer(rider,offer)
                    except AssertionError as exc:
                        if any(code in str(exc) for code in ('OFFER_NOT_PENDING','OFFER_EXPIRED','ORDER_NOT_ASSIGNABLE','RIDER_DELIVERY_IN_PROGRESS')):
                            continue
                        raise
                    with lock:
                        if oid in assignments and assignments[oid] != rid:
                            raise AssertionError('Double assignment: '+oid)
                        assignments[oid] = rid
                        if oid not in active: active.append(oid)
                        peak = max(peak,len(active))
                        if len(active)>rider['capacity']: raise AssertionError('Capacity violation: '+rid)
                for oid in active:
                    customer, _, _ = records[oid]
                    order = s.get_order(oid,customer)
                    s.require(order['rider_id']==rid,'Unexpected rider: '+oid)
                    if order['status']=='READY': s.update_status(oid,rider,'PICKED_UP')
                for oid in list(active):
                    try:
                        s.update_status(oid,rider,'DELIVERED')
                    except AssertionError as exc:
                        if 'BATCH_DELIVERY_SEQUENCE' in str(exc) or 'BATCH_PICKUP_INCOMPLETE' in str(exc): continue
                        raise
                    active.remove(oid)
                    with lock: delivered.add(oid)
                stop.wait(random.uniform(2, 3))
        except Exception as exc:
            error(f'Rider {rid}: {exc}')
            stop.set()
    pool = None
    try:
        actors = provision(a.riders,min(20,a.orders),a.orders)
        riders, restaurants, customers = (actors[k] for k in ('riders','restaurants','customers'))
        s.require(len(riders)==a.riders and len(customers)==a.orders,'Actor count mismatch')
        pool = ThreadPoolExecutor(max_workers=a.riders)
        futures = [pool.submit(rider_loop,r) for r in riders]
        with ThreadPoolExecutor(max_workers=a.workers) as workers:
            t = time.monotonic()
            orders = list(workers.map(create,range(a.orders)))
            submission_seconds = time.monotonic()-t
            print(f'Created {len(orders)} orders in {submission_seconds:.2f}s',flush=True)
            # Initial SSE snapshot under workload, before dispatch begins.
            sample = orders[0]
            tracking = s.wait_for_tracking_event(sample['id'],customers[0],lambda x: isinstance(x.get('eta_seconds'),(int,float)) and x['eta_seconds']>0)
            ready.set()
            list(workers.map(prepare,orders))
        deadline = time.monotonic()+a.timeout
        while time.monotonic()<deadline and not stop.is_set():
            with lock: n = len(delivered)
            print(f'Delivered {n}/{a.orders}',flush=True)
            if n==a.orders: break
            stop.wait(5)
        s.require(len(delivered)==a.orders,'Delivery workload incomplete')
        s.require(submission_seconds<=120,'Submission exceeded 120 seconds')
        s.require(all(movement.get(r['id'],0)>=2 for r in riders),'Not all riders published multiple locations')
    except Exception as exc:
        error(exc)
    finally:
        stop.set()
        if pool: pool.shutdown(wait=True)
        try:
            # Finish already picked-up orders using their actual assigned rider.
            by_id = {r['id']:r for r in locals().get('riders',[])}
            for _ in range(2):
                for oid,(customer,_,_) in records.items():
                    order=s.get_order(oid,customer)
                    if order['status']=='PICKED_UP' and order['rider_id'] in by_id:
                        try: s.update_status(oid,by_id[order['rider_id']],'DELIVERED')
                        except AssertionError as exc:
                            if 'BATCH_' not in str(exc): raise
            # Admin default rate limit is 300/minute; use individual customer reads
            # and admin only for cancellation of unfinished orders.
            for oid,(customer,_,_) in records.items():
                order=s.get_order(oid,customer)
                if order['status'] in ('PLACED','ACCEPTED','READY'):
                    s.update_status(oid,s.ADMIN,'CANCELLED')
                    order=s.get_order(oid,customer)
                s.require(order['status'] in ('DELIVERED','CANCELLED'),'Unresolved '+oid)
                if order['status']=='CANCELLED' and order['paid_at'] is not None:
                    s.require(order['refund_required'],'Missing refund flag '+oid)
        except Exception as exc: error('Cleanup: '+str(exc))
        sorted_times=sorted(latencies)
        report={'requested_orders':a.orders,'requested_riders':a.riders,'created':len(records),'delivered_during_load':len(delivered),'submission_seconds':submission_seconds,'create_p95_seconds':sorted_times[math.ceil(.95*len(sorted_times))-1] if sorted_times else None,'observed_peak_accepted_load':peak,'observed_assignments':assignments,'location_updates':movement,'initial_tracking_snapshot':tracking,'elapsed_seconds':time.monotonic()-started,'errors':errors,'passed':not errors}
        report_path.write_text(json.dumps(report,indent=2),encoding='utf-8')
        print('Report:',report_path)
        print('LOAD WORKLOAD:', 'PASS' if not errors else 'FAIL')
    return int(bool(errors))

if __name__=='__main__':
    raise SystemExit(main())
