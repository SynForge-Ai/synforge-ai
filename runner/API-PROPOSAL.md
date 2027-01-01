# Runner API: proposal for review

**Status:** questions 1 to 4 were approved by Shivam on 2026-12-31 (PR 37). The endpoints are built and now defined in `contracts/runner.yaml`, which wins if the two differ. **Still open:** Kush's answer to question 5, and the two limits marked "proposed".

The workplan names five actions for `RunnerClient` (P1-02): create, upload, exec, diff and destroy. No contract C1 to C10 gives their paths or fields. `RunnerClient` is the only caller, so this does not affect the web app or the platform packages.

## Endpoints

| Action | Request | Success |
|---|---|---|
| Create | `POST /sandboxes` with `{"stack": "node"}` (`node`, `java` or `python`) | `201 {"id": "<uuid>"}` |
| Upload | `PUT /sandboxes/{id}/files`, body is a gzipped tar | `204` |
| Exec | `POST /sandboxes/{id}/exec` with `{"command": "npm test", "timeoutSeconds": 300}` | `200`, see below |
| Diff | `GET /sandboxes/{id}/diff` | `200`, a patch against the uploaded files |
| Destroy | `DELETE /sandboxes/{id}` | `204`, also when it is already gone |

Exec result:

```json
{
  "exitCode": 0,
  "timedOut": false,
  "sandboxLost": false,
  "output": "Tests run 38, Failures 0",
  "truncated": false,
  "totalBytes": 24,
  "durationMs": 5300
}
```

- A command that fails or times out still returns `200`. `exitCode` is `null` when the command did not finish by itself.
- `sandboxLost: true` means the runner had to destroy the sandbox, so its files are gone.
- `timeoutSeconds` is 1 to 600, the same range as `run_command` in `contracts/internal.yaml`.
- Upload works once per sandbox. If it fails, the sandbox is destroyed.
- The diff is a git patch of the exact bytes, with binary files and without renames. New files that `.gitignore` names are left out. An empty body means no changes.
- Output is untrusted and **not redacted**. Java must redact it before storing or showing it.

| Error | When |
|---|---|
| `400` | Invalid request, or the archive is damaged or does not fit |
| `404` | Unknown sandbox |
| `409` | The sandbox is already running a command, already has its files, or has none to compare |
| `422` | There is no usable patch: it is over the limit, or the workspace holds another git repository. It is never cut |
| `503` | Docker is unavailable, all sandboxes are in use, or the command could not be started. A check must then be `not_run`, not failed |

## Proposed limits

The Reference requires these limits but gives no numbers. They are set in `application.yml`.

| Limit | Value |
|---|---|
| CPU | 2 |
| Memory, including files in the sandbox | 4 GB |
| Processes | 512 |
| Disk: workspace, home, `/tmp` | 1 GB, 1 GB, 256 MB |
| Output kept per command (start and end) | 256 KB |
| Largest diff | 10 MB |
| Longest upload or diff | 2 minutes |
| Largest archive (proposed) | 256 MB, and unpacked at most the workspace |
| Sandboxes at once on one machine (proposed) | 4, set with `SANDBOX_MAX_COUNT` |
| Longest command | 10 minutes |
| Longest sandbox lifetime | 2 hours |

## Questions

1. **Shivam:** are the endpoints and fields above approved? Should they also become a contract file, for example `contracts/runner.yaml`?
2. **Shivam:** are the limits approved?
3. **Shivam:** the Reference stores the full output as an artifact when it is cut. This proposal returns only the start and the end. Is that enough for Phase 1?
4. **Shivam:** callers are not authenticated until mutual TLS is decided (D-15), so the runner accepts connections only from its own machine. Is that acceptable until Phase 3?
5. **Kush:** sandboxes have no network now, so `npm install` and Maven downloads fail. Which registry proxy will `infra/` provide, and at which address? P1-03 needs it to build real projects.
