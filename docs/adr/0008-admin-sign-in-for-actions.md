# 0008. Admin sign-in for a page that can change things

- Status: accepted (issue #237; Jithin approved Phase 2 of the admin page on 24 Dec 2026)
- Date: 2026-12-24

## Context

The `/admin` page was view-only and signed in with `API_TOKEN`, the same secret the owner's
phone uses. Phase 2 adds actions (add a person and invite, turn a person off, set a daily
limit, revoke a phone). A page that changes things needs a sign-in the phone's token cannot
open, protection against forged forms from other sites, and a record of what was done.

## Decision

- **`ADMIN_TOKEN`** (at least 32 characters, not a placeholder, not equal to `API_TOKEN`)
  signs in to `/admin` when it is set, and `API_TOKEN` then no longer does. The cookie
  signature key is derived from it, so changing it signs everyone out. Pages that change
  things exist only when `ADMIN_TOKEN` is set. Without it the page stays view-only and signs
  in with `API_TOKEN` as before, so an existing server keeps working until it is updated.
- **CSRF token on every form.** It is an HMAC of the signed-in session id with the admin key,
  put in a hidden `csrf` field; a POST without the token of its own session gets 403. The
  cookie is also `SameSite=Lax`, the Content Security Policy has `form-action 'self'`, and
  there is no JavaScript on the pages, except `/admin/copy.js` (Copy buttons) on the invite page.
- **Audit log** (`admin_audit`): when, actor (`admin`), kind of action and the user id it
  touched. Never a name, token, code, email or any text. `user_id` is a plain column, so the
  line stays after a person is erased. Sign-in, sign-out and failed sign-ins
  (`login_failed`, no token, no address) are logged too.
- **The sign-in form has no CSRF token, on purpose:** a forged login needs the secret, and it
  gives an attacker nothing. Sessions live in memory, so a server restart signs the admin out.
- **Each action asks to confirm** and names the person; the code of an invite is shown once.
- One admin only (the owner). Making another admin stays a command-line step.

## Consequences

- Operators set one more secret (`ADMIN_TOKEN`) before they can use actions; `docs/admin.md`
  and `.env.example` say how.
- A stolen phone token cannot open the admin page once `ADMIN_TOKEN` is set.
- The audit log has no page yet; it is read with the store or the database. A page can come
  with the next admin issue.
