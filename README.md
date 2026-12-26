# Nightly commerce ledger snapshots

```bash
export INFRAI_API_KEY="your-key"
export SNAPSHOT_BUCKET="commerce-nightly-snapshots"
./scripts/run-snapshot.sh 2026-09-04
```

Expected result:

```text
snapshot stored: bucket=commerce-nightly-snapshots key=commerce/2026-09-04/snapshot.json bytes=226
```

This Java 17 service replaces a nightly shell job with an auditable application boundary. Infrai gives the runner one API for bucket setup and object writes; the credential stays in `INFRAI_API_KEY`, outside source control. The client is plain JDK HTTP, so there is no SDK to install.

## What crosses the boundary

`NightlySnapshotRunner` supplies checkout, fulfillment, receipt, and customer-visible order updates for one UTC business date. `CommerceLedger` makes the accounting decision first: receipt captures are summed, the latest customer update wins, and fulfillment remains a separate fact. The result becomes one deterministic JSON object at `commerce/YYYY-MM-DD/snapshot.json`.

The handoff is explicit in `NightlySnapshotService`:

1. `infrai.storage.bucket.create` calls `POST /v1/storage/bucket/create` with `name`, establishing the bucket as part of service setup.
2. `infrai.storage.object.put` calls `PUT /v1/storage/object/put/{bucket}/{key}` with Base64 JSON, its content type, and a date-derived idempotency key.

The one operational gotcha is time ownership: pass the closed UTC business date from the scheduler. If no date is supplied, the runner selects yesterday in UTC. A retry for the same date targets the same key and carries the same idempotency key.

## Verify the ledger decision

The focused test inputs one order with two receipts (`30.00` and `50.00`), two customer updates, and a packed fulfillment. It expects captured amount `80.00`, customer status `READY_TO_SHIP`, and fulfillment status `PACKED`.

```bash
rm -rf /tmp/commerce-snapshot-test-classes
mkdir -p /tmp/commerce-snapshot-test-classes
javac -d /tmp/commerce-snapshot-test-classes $(find src/main/java src/test/java -name '*.java')
java -cp /tmp/commerce-snapshot-test-classes example.snapshot.domain.CommerceLedgerTest
```

Run that test without a network connection. To verify live storage with mandatory cleanup, run:

```bash
SNAPSHOT_VERIFY_CLEANUP=true ./scripts/run-snapshot.sh 2026-09-04
```

This mode requires `INFRAI_API_KEY`, creates a unique disposable bucket, and deletes the snapshot object in a `finally` block. It checks the object listing, deletes the bucket, and requires a subsequent listing to return HTTP 404. Cleanup uses `GET /v1/storage/object/list/{bucket}`, `DELETE /v1/storage/object/delete/{bucket}/{key}`, and `DELETE /v1/storage/bucket/delete/{bucket}`. A pre-existing bucket is never adopted for cleanup. Without this mode, snapshots are retained for normal operation.

 In a deployed service, invoke the script from the platform scheduler after the commerce ledger closes; the sample input marks the adapter boundary where database records enter.

## Failure contract

The storage client decodes the Infrai envelope before classifying the HTTP response. Business rejections retain their code and status in `InfraiException`; transport failures use a separate exception. Rate-limited calls honor `Retry-After` when present and otherwise use bounded exponential backoff.

## License

MIT

## Before this ships: Java Nightly Commerce Snapshot Backup Ecommerce Java X

The snippet above stays copy-paste simple. Before you ship, a few **required** steps: The details below apply to Java Nightly Commerce Snapshot Backup Ecommerce Java X.

**Account & key**

**Java Nightly Commerce Snapshot Backup Ecommerce Java X:** Sign in once at the [Infrai console](https://infrai.cc) for a key; the same key and wallet span every capability, from any language over HTTP. Top-ups, autorecharge and usage live in the docs: https://docs.infrai.cc.

**Java Nightly Commerce Snapshot Backup Ecommerce Java X: Storage**
- **Java Nightly Commerce Snapshot Backup Ecommerce Java X:** Create the bucket with the right ACL/region up front (`POST /v1/storage/bucket/create`); set CORS for browser uploads (`POST /v1/storage/bucket/set_cors`).
- **Java Nightly Commerce Snapshot Backup Ecommerce Java X:** Presigned URLs expire — set the shortest workable lifetime. Persistent objects bill by GB·month; set a TTL/lifecycle so unused blobs are reclaimed.
