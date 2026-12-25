"""Focused concurrent lifecycle/SSE verification; no production changes."""
import json
import queue
import threading
import time
from concurrent.futures import ThreadPoolExecutor
from urllib.request import Request, urlopen
import simulator as s

COUNT = 10

class Stream:
    def __init__(self, oid, customer):
        self.oid = oid
        self.customer = customer
        self.events = queue.Queue()
        self.history = []
        self.stop = threading.Event()
        self.thread = threading.Thread(target=self.read, daemon=True)
        self.thread.start()

    def read(self):
        try:
            request = Request(s.BASE_URL + f'/api/orders/{self.oid}/track', headers={
                'Authorization': 'Bearer ' + self.customer['token'],
                'Accept': 'text/event-stream'})
            with urlopen(request, timeout=30) as response:
                s.require('text/event-stream' in response.headers.get('Content-Type', ''), 'Not SSE')
                lines = []
                while not self.stop.is_set():
                    raw = response.readline()
                    if not raw:
                        raise AssertionError('Stream closed before terminal event')
                    line = raw.decode('utf-8').rstrip('\r\n')
                    if line.startswith('data:'):
                        lines.append(line[5:].lstrip())
                    elif not line and lines:
                        event = json.loads('\n'.join(lines))
                        lines.clear()
                        s.require(event['order_id'] == self.oid, 'Cross-order event')
                        snap = event.get('data')
                        if isinstance(snap, dict):
                            self.events.put(snap)
                            if snap.get('status') in ('DELIVERED', 'CANCELLED'):
                                return
        except Exception as exc:
            self.events.put(exc)

    def expect(self, label, predicate, timeout=25):
        deadline = time.monotonic() + timeout
        while True:
            remaining = deadline - time.monotonic()
            if remaining <= 0:
                raise AssertionError(f'{self.oid}: missing {label}')
            try:
                snap = self.events.get(timeout=remaining)
            except queue.Empty:
                raise AssertionError(f'{self.oid}: missing {label}') from None
            if isinstance(snap, Exception):
                raise snap
            if predicate(snap):
                self.history.append({'check': label, 'snapshot': snap})
                return snap


def positive(snap):
    return isinstance(snap.get('eta_seconds'), (int, float)) and snap['eta_seconds'] > 0


def at(snap, lat, lng):
    loc = snap.get('rider_location') or {}
    return abs(loc.get('lat', 999)-lat) < .00001 and abs(loc.get('lng', 999)-lng) < .00001


def main():
    s.start_run()
    started = time.monotonic()
    records, streams, errors = {}, {}, []
    riders = []
    try:
        actors = s.api('POST', '/api/eval/actors', body={
            'riders': COUNT, 'restaurants': COUNT, 'customers': COUNT,
            'near': {'lat': s.LAT, 'lng': s.LNG}, 'rider_capacity': 2})
        riders = actors['riders']
        s.require(all(len(actors[k]) == COUNT for k in ('riders','restaurants','customers')), 'Actor count mismatch')
        # Separate restaurants prevent batching in this focused tracking test.
        # Sequential creation preserves the existing manifest writer's safety.
        for customer, restaurant in zip(actors['customers'], actors['restaurants']):
            order = s.create_order(customer, restaurant, s.LAT+.012, s.LNG)
            oid = order['id']
            records[oid] = (order, customer, restaurant)
            streams[oid] = Stream(oid, customer)
        def prepare(oid):
            order, customer, restaurant = records[oid]
            stream = streams[oid]
            stream.expect('PLACED', lambda x: x.get('status') == 'PLACED' and positive(x))
            s.pay_order(order)
            s.update_status(oid, restaurant, 'ACCEPTED')
            stream.expect('ACCEPTED', lambda x: x.get('status') == 'ACCEPTED' and positive(x))
            s.update_status(oid, restaurant, 'READY')
            stream.expect('READY', lambda x: x.get('status') == 'READY')
        with ThreadPoolExecutor(max_workers=COUNT) as pool:
            list(pool.map(lambda r: s.update_location(r, s.LAT, s.LNG), riders))
            list(pool.map(prepare, records))
            def deliver(rider):
                deadline = time.monotonic()+90
                while time.monotonic() < deadline:
                    s.update_location(rider, s.LAT, s.LNG)
                    offers = [o for o in s.get_offers(rider) if o['order_id'] in records]
                    if offers:
                        offer = offers[0]
                        break
                    time.sleep(1)
                else:
                    raise AssertionError('No offer for '+rider['id'])
                oid = offer['order_id']
                stream = streams[oid]
                rid = rider['id']
                s.accept_offer(rider, offer)
                stream.expect('assigned', lambda x: x.get('status') == 'READY' and x.get('rider_id') == rid and positive(x))
                s.update_status(oid, rider, 'PICKED_UP')
                before = stream.expect('PICKED_UP', lambda x: x.get('status') == 'PICKED_UP' and x.get('rider_id') == rid and positive(x) and at(x,s.LAT,s.LNG))
                # Controlled movement toward the known drop, not random pings.
                time.sleep(5)
                lat = s.LAT+.010
                s.update_location(rider, lat, s.LNG)
                after = stream.expect('movement', lambda x: x.get('status') == 'PICKED_UP' and x.get('rider_id') == rid and at(x,lat,s.LNG) and positive(x))
                s.require(after['eta_seconds'] < before['eta_seconds'], 'ETA did not decrease: '+oid)
                s.update_status(oid, rider, 'DELIVERED')
                stream.expect('DELIVERED', lambda x: x.get('status') == 'DELIVERED' and x.get('eta_seconds') == 0)
                print(f'[PASS] {oid}: ETA {before["eta_seconds"]} -> {after["eta_seconds"]} -> 0', flush=True)
            list(pool.map(deliver, riders))
    except Exception as exc:
        errors.append(str(exc))
    finally:
        for stream in streams.values():
            stream.stop.set()
        # Resolve only this run's orders; use assigned rider for picked-up orders.
        by_id = {r['id']:r for r in riders}
        for oid, (_, customer, _) in records.items():
            try:
                order = s.get_order(oid, customer)
                if order['status'] == 'PICKED_UP':
                    s.update_status(oid, by_id[order['rider_id']], 'DELIVERED')
                elif order['status'] in ('PLACED','ACCEPTED','READY'):
                    s.update_status(oid, s.ADMIN, 'CANCELLED')
                final = s.get_order(oid, customer)
                s.require(final['status'] in ('DELIVERED','CANCELLED'), 'Unresolved '+oid)
                if final['status'] == 'CANCELLED' and final['paid_at'] is not None:
                    s.require(final['refund_required'], 'Missing refund flag '+oid)
            except Exception as exc:
                errors.append(f'Cleanup {oid}: {exc}')
        completed = sum(any(e['check']=='DELIVERED' for e in st.history) for st in streams.values())
        if completed != COUNT:
            errors.append(f'Completed tracking streams: {completed}/{COUNT}')
        report = {'requested_orders':COUNT,'completed_streams':completed,
                  'elapsed_seconds':time.monotonic()-started,'errors':errors,
                  'passed':not errors,'tracking':{oid:st.history for oid,st in streams.items()}}
        path = s.RUN_FILE.with_name(s.RUN_FILE.stem+'-tracking-load-report.json')
        path.write_text(json.dumps(report,indent=2),encoding='utf-8')
        for error in errors: print('[ERROR]',error)
        print(f'Completed tracking streams: {completed}/{COUNT}')
        print('Report:',path)
        print('TRACKING LOAD:', 'FAIL' if errors else 'PASS')
    return int(bool(errors))

if __name__ == '__main__':
    raise SystemExit(main())
