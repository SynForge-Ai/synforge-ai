# SynForge AI: Temporary Task Handover Protocol

## 1. Purpose and basics

How work moves temporarily when Piyush, Kush or Ayush is unavailable, and how it moves back.

- **Shivam controls every handover and every return.**
- There are no permanent backups. The replacement is chosen each time.
- Only the named task and paths move. Normal responsibilities do not change.
- This protocol does not modify `SYNFORGE-WORKPLAN.md` or the Technical Architecture. Where they differ on what to build or who normally owns it, they win.
- Rules marked **(new)** are not in the existing documents and need Shivam's agreement.

**If Shivam is away:** a delegate he names for that absence approves in his place. The delegate never approves their own takeover or reviews their own code. If no delegate is named and Shivam cannot be reached, no new handover starts; everyone continues their own work on fakes and mocks. Wherever this document says "Shivam", it includes that delegate.

## 2. Flow

| Step | Who | Action | Record |
|---|---|---|---|
| 1 | Anyone | Tell Shivam who is unavailable and until when | Message |
| 2 | Shivam | Check the task, devlog, branches and PRs | Template A |
| 3 | Shivam | Choose the replacement | Template D |
| 4 | Shivam | Record the paths that move, and approve | Templates D, E |
| 5 | Replacement | Verify the code, then continue with Claude | Template B |
| 6 | Replacement | When the owner returns, report to Shivam | Template C |
| 7 | Shivam | Review and approve or reject the return | Templates D, E |
| 8 | Owner | Resume **only after approval** | Devlog |

Move a task only if it cannot wait: a broken `main`, a serious bug, or work that blocks another person or the current checkpoint.

### Choosing the replacement

1. **Skill:** can do this task alone, or with a named reviewer.
2. **Availability:** present long enough.
3. **Timeline:** can finish before it is needed.
4. **Familiarity and dependencies:** knows the module or the interface next to it.
5. **Workload:** among those suitable, the one whose own work is delayed least.

Low workload never outweighs missing skill. If nobody is suitable, the task waits. If Shivam takes a task himself, someone else reviews it, and he keeps it small.

## 3. Records and where they live **(new)**

| File | Content | Written by |
|---|---|---|
| `docs/handovers/register.md` | Active and closed transfers (Template E) | Shivam |
| `docs/handovers/<date>-<task-id>.md` | Handover document, approvals, return report | Shivam |
| `docs/devlog/<name>.md` | Each person's own entries | That person |

**Ownership check:** the Workplan says each file has one owner and that ownership moves by a PR to the ownership map. This protocol treats a handover as **temporary cover, not an ownership move**, so the map stays unchanged. For this to work:

- Shivam accepts this as the rule for temporary cover.
- `infra/scripts/check-ownership.sh` (task S0-02) also allows the paths in **Active** register rows. Without this, takeover PRs fail CI.
- The register entry is merged **before** the replacement changes any code.

Database tables needed by the task are listed with the paths and move only for that task.

## 4. Development and Git rules

| Topic | Rule |
|---|---|
| Branch | Start from the owner's branch (or `main` if none): `<replacement>/<task-id>-<slug>` |
| Commits | `<replacement>(<task-id>): message` |
| Owner's work | No force-push, rebase, deletion or history rewrite of their branch |
| Their open PR | Open a new PR from your branch, link theirs, close theirs with a comment |
| PRs | Into protected `main`, small, squash merge, CI green |
| Review | Shivam reviews. If he has not responded in 1 working day, another developer may approve a PR that stays inside the approved paths, with green CI; Shivam reviews afterwards |
| Sensitive paths | `common/port/`, `contracts/`, migrations, `security/`, `tools/`, `runner/`, `rules/*.yaml` need Shivam or his delegate |
| Frozen contracts | Change only by the `contract-change` procedure |
| Testing | Run tests before and after; paste real output. Every bug fix adds a test. A check that did not run is "not run" |
| Merge conflicts | Rebase your branch daily. Resolve conflicts only in approved paths. Otherwise stop and tell Shivam |
| Devlog | Write only in your own file, marked TAKEOVER from `<owner>` |

Owners should push their branch at the end of every session **(new)**; unpushed work cannot be handed over.

**Test commands** (work once the Phase 0 scripts exist):

| Area | Command |
|---|---|
| Backend | `cd server && ./mvnw test` or `./mvnw verify` |
| Agent service | `cd agents && pytest` (fake model) |
| Runner | `cd runner && ./mvnw test` |
| Web | `cd apps/web && npm test && npm run lint && npm run typecheck && npm run build` |
| End to end | `npx playwright test` |

## 5. Return handover

1. The owner tells Shivam they are back. They may read code and ask questions, but do not commit to the handed-over paths yet.
2. The replacement pushes everything, writes the return report (Template C) in their own devlog and sends it to Shivam.
3. Shivam checks the PRs, test output and unfinished items, and files the report.
4. A short walkthrough between replacement and owner.
5. Shivam **approves** or **returns it with changes**, aiming to do so within 1 working day **(new)**.
6. On approval Shivam marks the register row **Closed**.
7. The owner rebases on `main`, runs the tests and resumes. Work already merged is not redone.

The replacement never hands work back on their own. Until approval, the task stays with them. If they become unavailable too, Shivam starts a new handover.

---

## 6. Templates

### A. Temporary Task Handover Document
Prepared by Shivam. Write "none" rather than leaving a field blank.

```markdown
# Handover <date>: <task ID>
1. Original task owner:
2. Temporary task owner:
3. Current project phase:
4. Current task and subtask:
5. Exact starting point (branch, commit, file, next action):
6. Completed work (with PRs or commits):
7. Pending work:
8. Source files and directories:
   - May edit:
   - Read only:
9. Architecture references (sections):
10. Dependencies and integrations (ports, contracts, fakes in use):
11. Git branch and relevant commits:
12. Known bugs, issues and blockers:
13. Testing requirements (commands, last known result):
14. Expected deliverables ("Done when"):
15. Instructions and restrictions from Shivam:
16. Approval status: PENDING | APPROVED | REJECTED | CLOSED
    Expected return date:
```

### B. AI Continuation Prompt

Attach `AGENTS.md`, `SYNFORGE-WORKPLAN.md`, `docs/SYNFORGE-TECHNICAL-ARCHITECTURE.md`, `DEVLOG.md`, both devlogs, this protocol, the approved handover document and access to the code.

```text
TEMPORARY TAKEOVER on SynForge AI.
I am <replacement>, covering task <task ID> for <owner>.
Handover document: docs/handovers/<file>

Before changing any code:
1. Read every supplied document, including the handover document in full.
2. Understand the architecture and <owner>'s responsibilities
   (Workplan §0, §1, current phase in §3, and their prompt in §6).
3. Inspect the codebase, branch and commits.
4. Check what is really complete. An old "pending" note is not proof;
   verify against the code and test results.
5. Run the relevant tests and show the real output.
6. Report: completed, pending, blocked, the exact starting point, and
   your plan. Wait for my approval.

While working:
- Continue only from the specified starting point.
- Follow the architecture, AGENTS.md and existing coding standards.
- Edit only the "May edit" paths and docs/devlog/<replacement>.md.
- Do not duplicate completed work, refactor unnecessarily or touch
  unrelated modules.
- Keep existing API contracts, ports and dependencies. Invent nothing.
- Use branch <replacement>/<task-id>-<slug> and commit
  "<replacement>(<task-id>): message".
- If anything is unclear, missing or contradictory, or a change is needed
  outside the allowed paths, stop and tell me. Do not assume.
- If you cannot see the code or run a test, say so.

At the end of each session: run the tests, list completed and pending work,
and write my devlog entry using the DEVLOG.md template, marked
TAKEOVER from <owner>.
```

Never give Claude passwords, keys, tokens, real `.env` values or real customer code.

### C. Return Handover Report
Written by the replacement.

```markdown
## Return report <date>: <task ID> (for <owner>)
- Period covered:
- Tasks completed:
- Files created or modified:
- Commits and pull requests (state whether merged):
- Tests performed (command and result):
- Outstanding tasks:
- Known issues:
- Current implementation status:
- Decisions made, and who approved them:
- Recommended next steps:
```

### D. Shivam's Approval Record
Added to the handover file.

```markdown
## Takeover approval
- Unavailable member / dates:
- Replacement selected:
- Reason (skill, availability, timeline, familiarity, workload):
- Their own work postponed:
- Reviewer (not the author):
- Decision: APPROVED | REJECTED
- Approved by / date:

## Return approval
- Return report received:
- PRs and tests checked:
- Open items and who takes them:
- Decision: APPROVED | CHANGES NEEDED (what)
- Owner may resume from (date, commit):
- Approved by / date:
```

### E. Task Ownership Transfer Record
`docs/handovers/register.md`, one row per transfer.

```markdown
| ID | Task | Owner | Temporary owner | Paths and tables | Start | Closed | Status |
|----|------|-------|-----------------|------------------|-------|--------|--------|
| H-001 | | | | | | | Active / Closed |
```
