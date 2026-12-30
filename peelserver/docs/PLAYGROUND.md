# Script playground (PEEL-04 / PEEL-05)

The public browser route `/playground` needs no PEEL account or project. The closed-beta Caddy Basic Auth gate still applies to pages and API calls. `/me/playground` and `/me/playground/:scriptId` need a PEEL session. Both use the same editor language support and execution output as projects, with independent test values. Neither exposes documents, stored project scripts, PDF or print jobs.

## API and ownership

`POST /api/playground/analyze` and `PUT /api/playground/run` accept only source, expected bindings, and (for runs) JSON test values. `/api/me/playground/analyze` and `/api/me/playground/run` have the same contract with authenticated limits. Session CSRF applies to all writes, including anonymous calls (an anonymous technical session is sufficient). Bearer tokens are not accepted. The controller selects `ComputeMode`; the client cannot choose a privilege, account or project. The worker receives only the submitted inputs.

`GET/POST /api/me/playground/scripts` lists metadata or creates a private script. `GET/PUT/DELETE /api/me/playground/scripts/{id}` opens, updates or deletes it. MongoDB collection `personal-scripts` has owner-scoped queries and a unique owner/name index. Store source, expected bindings, raw test JSON, name, timestamps and version. The client provides a UUID on creation so a lost response can be retried. Updates and deletes use the expected version; equivalent update retries are idempotent. Return 404 for absent or foreign IDs and 409 for conflicting changes or names. Default quota is 100 scripts per account, enforced by bounded striped locks in the single backend. A multi-backend deployment would need a transactional quota or equivalent shared reservation. Invalid JSON drafts can be saved but cannot run. List responses never contain source or binding values.

## Resource budgets and shared worker

| Limit | Public | Personal |
| --- | --- | --- |
| HTTP request | 128 KiB | 512 KiB |
| Script | 16 KiB UTF-8 | 65,536 characters (HTTP cap also applies) |
| Expected bindings | 64 / 16,384 characters total | 256 / 65,536 characters total |
| Test JSON when running | 32 KiB / depth 16 | 128 KiB / depth 32 |
| JSON nodes | 8,192 | 8,192 |
| Hard run / analysis deadline | 5 s / 3 s | 5 s / 3 s |
| Child JVM heap | 128 MiB | 128 MiB |
| Serialized output (including trace) | 512 KiB | 2 MiB |
| Runs per minute per IP/account | 6 | 20 |
| Analyses per minute per IP/account | 60 | 120 |
| Runs / analyses per minute globally per mode | 60 / 240 | 120 / 480 |

The public run also has stricter step/depth/trace limits. A configurable execution timeout below five seconds still applies. `PlaygroundAdmission` keeps rate counters in bounded, process-local fixed windows; the public key is the client IP resolved by the existing trusted-proxy configuration. No client identifiers appear in metrics. Rates can be shared by clients behind a NAT. The public mode has one run and one analysis slot at the API boundary; personal mode has two each, with at most one of each per account. There is no queue or guaranteed ordering. Exhausted rate budgets return 429 with Retry-After; occupied admission slots return 503 without consuming a rate token. A subsequent worker rejection still counts as an admitted request. Analysis retries transient 503/429 responses at most three times for an unchanged input. All budgets reset on process restart.

The existing isolated worker is shared. At default two script slots and two analysis slots, anonymous traffic can occupy at most one slot of each pool. Signed-in project and personal calls can use the remaining slots or borrow idle public capacity. If script slots are configured to one, public execution is disabled. `ChildComputeProcess` enforces playground analysis and execution deadlines and output bounds inside the same worker container, removing the temporary exchange files on normal completion or handled failure. This is slot reservation, not dedicated CPU or container memory. Shared cgroup exhaustion, worker failure or its existing watchdog can still affect all users. Keep at least two execution slots and load-test the shared worker's RAM/CPU budget before broadening access.

## Privacy and operations

Public drafts live only in browser memory. Do not log source, bindings, results, user IDs or IP addresses in playground metrics; Caddy's existing sanitized logs and no-store API responses remain in effect. Personal scripts are part of the MongoDB backup and restore, and deleting them does not immediately remove historical backups. The worker has no network or data-store credentials. The backend and worker must run the same image, including the updated socket protocol. The Grafana operations dashboard shows separate operation outcomes, resource/rate/busy failures and active admission slots. Monitor worker restarts and container memory separately; lower public rates or close public access if signed-in latency deteriorates.

The existing project APIs and permissions remain required for project execution. The playground is not a path to any stored project data.
