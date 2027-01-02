# The API

What the website asks the backend. Every address starts with `/api`. Requests and answers are JSON.

## Who is asking

Signing in sets a cookie, `HOMEIFICATION_SESSION`, that scripts in the page cannot read. The browser sends it with every request. A session lasts 8 hours.

Every request that changes something (`POST`, `DELETE`) must also carry the header `X-XSRF-TOKEN`, with the value of the cookie `XSRF-TOKEN`. Without it the answer is 403.

## When the answer is no

| Status | Meaning |
|---|---|
| 400 | Something in the request is missing or wrong |
| 401 | Not signed in, or the email address and password don't match |
| 403 | Signed in, but this role may not do it |
| 404 | No such thing |
| 405 | That address has no such method |
| 413 | The body is too big: more than 1 MB, at an address that takes no photos or documents |
| 429 | Too many requests from one address, or sign-in for this account is paused. Wait, then try again |
| 500 | Something nobody expected. The body also has `requestId`, the number of the request, to find the error in the logs |

The body is always `{ "message": "…" }`, in words a person can read. An error never shows what happened inside the backend.

Every answer carries `X-Request-Id`, a number of its own that is also in the backend's log lines (`watching.md`).

## What every answer carries

| Header | Value | Why |
|---|---|---|
| `Content-Security-Policy` | `default-src 'self'; img-src 'self' data: blob:; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'` | A page loads only our own files, and nobody shows our pages inside theirs. A photo or a document that is opened has a stricter one of its own |
| `X-Content-Type-Options` | `nosniff` | A file is what we say it is |
| `X-Frame-Options` | `DENY` | For browsers that don't know `frame-ancestors` |
| `Referrer-Policy` | `no-referrer` | Another website never learns which page someone came from |
| `Permissions-Policy` | `camera=(), microphone=(), geolocation=(), payment=()` | The website never asks for these |
| `Strict-Transport-Security` | One year, with subdomains | Only when the visitor came over HTTPS (`running-as-a-cloud-would.md`) |
| `Cache-Control` | `no-store` on pages and on every `/api` answer; one year on `/assets/…`; one day on the fonts and the logo | What a signed-in person reads is never kept |

Text answers above 1 KB are sent compressed (gzip) to a browser that asks for it.

## Limits for one address

Counted in the computer's own time, for each visitor's address. Above the limit the answer is 429. `HOMEIFICATION_RATE_LIMITS` makes them all wider or narrower, and starting the demo over starts every count again.

| What | Limit |
|---|---|
| Wrong sign-ins (`POST /api/session` that was refused), whatever the account | 20 in 10 minutes. Then also the right password is refused from that address. Signing in right is never counted |
| The buttons of the sign-in page (`POST /api/session/demo`) | 300 in 10 minutes |
| Opening a chat, and checking a zip code | 30 each in 10 minutes |
| Leaving details in the chatbot | 10 in 10 minutes |
| A question from the contact form, and writing in it | 5 in 10 minutes |
| Reading the help center and the home-check guide | 120 a minute |
| Opening a private link, and choosing a password | 30 in 10 minutes |
| Asking for a new private link | 5 in 10 minutes |

One account is also paused for 15 minutes after five wrong passwords in a row, from any address.

Money is whole cents. A field that ends in `Cents` with a number that is not whole, such as `140000.5`, answers 400: nothing is rounded.

A `typedName` that signs something (the agreement, an extra, the test list) must be the customer's own name: at least two letters, and the same name whatever the capitals and the spaces. Otherwise the answer is 400, and nothing is signed.

## Session

| Request | Body | Answer |
|---|---|---|
| `GET /api/session` | | The session. When nobody is signed in: `signedIn` is `false` |
| `POST /api/session` | `{ "email", "password" }` | The session. The one this browser had until now ends: a browser has one at a time |
| `POST /api/session/demo` | `{ "key" }` | The session, signed in as that demo account. The one this browser had until now ends. 404 for a key that is not on the sign-in page, which includes `admin` while `HOMEIFICATION_DEMO_ADMIN_BUTTON` is `off` |
| `DELETE /api/session` | | The session, signed out |
| `GET /api/demo-accounts` | | The demo accounts shown on the sign-in page, in the order of `database/seed/demo-accounts.json`: `[{ "key", "label", "opens", "department", "departmentKey" }]`. `label` is the role ("Sales specialist"). `department` is the name of the department of the role the account's person fills today, and `departmentKey` is that department's portal key (`sales`, `projects`, `operations`, `finance`, `service`, `executive`, `security`); both are `null` for Maya, the customer. All thirteen accounts are listed. The admin (key `admin`, under Security) is listed only while `HOMEIFICATION_DEMO_ADMIN_BUTTON` is `on`: with `off` there are twelve, and the admin signs in with the password only |
| `GET /api/demo-journey` | | Where Maya's journey is now, for the strip on the "Follow Maya's journey" page: `{ "step", "status", "waits", "action", "next" }`. `step` is the journey's step, 0 to 9. `action` is `role` (the demo account `next` acts), `clock` (a day has to come first: `next` is `admin`, who moves the clock) or `ask` (the chatbot, and `next` is `null`). Anyone may read it. It tells only about the demo's made-up customer, and none of her details |

The session:

```json
{
  "signedIn": true,
  "kind": "staff",
  "name": "…",
  "email": "…",
  "roles": [{ "key", "title", "genericRole", "team", "department", "departmentKey" }],
  "portals": [{ "key", "name" }],
  "permissions": ["portal.sales"]
}
```

`kind` is `staff` or `customer`. `portals` are the portals this person's roles open.

## Portals

| Request | Needs | Answer |
|---|---|---|
| `GET /api/portals/{key}` | The permission `portal.{key}` | `{ "key", "name", "ledBy", "teams": [{ "name", "roles": [] }] }` |

The keys are the departments (`executive`, `legal`, `people`, `finance`, `product`, `sales`, `operations`, `service`, `technology`, `projects`, `security`) and `customer`. A refusal is written in the history.

## Security

Every request here is refused with 403 for a role without the permission, and the refusal is written in the history.

| Request | Needs | Answer |
|---|---|---|
| `GET /api/security/accounts` | `security.accounts.manage` (the Cyber security team, the chief security officer) | `[{ "id", "email", "name", "kind", "roles", "open", "shownOnSignIn", "pausedUntil", "signedIn" }]`. `signedIn` is how many sessions of the account are running |
| `POST /api/security/accounts/{id}/close` | `security.accounts.manage` | The accounts. Closes the account and ends its sessions at once. Refused for an account of the sign-in page, and for your own |
| `POST /api/security/accounts/{id}/reopen` | `security.accounts.manage` | The accounts |
| `POST /api/security/accounts/{id}/new-link` | `security.accounts.manage` | The accounts. Emails a customer a new link to choose a password. Only for a customer's open account that is not on the sign-in page. The link is never in the answer |
| `GET /api/security/role-access` | `security.access.read` (Security) | `[{ "title", "department", "team", "permissions": [] }]`: every role, with what it may see or do |
| `GET /api/security/sessions` | `security.sessions.manage` (the Cyber security team, the chief security officer) | Who is signed in, the newest first, at most 200 sessions: `[{ "id", "accountId", "name", "email", "roles", "since", "until", "you" }]`. Never a session's token |
| `POST /api/security/sessions/{id}/end` | `security.sessions.manage` | Signs someone out. Refused for your own session |
| `GET /api/security/history?who=&role=&what=&day=&refused=&page=` | `security.history.read` (Security) | `{ "lines": [{ "id", "at", "who", "role", "what", "record", "refused" }], "page", "pages", "found" }`, newest first, 50 lines a page. Each filter is optional: part of a name, part of a role, part of what was done, a day (`2027-01-12`, by the computer's own time on the office clock), and `refused=true` for refusals only. There is no request that changes the history |
| `GET /api/security/incidents` | `security.incidents.manage` (Security) | `[{ "id", "whatHappened", "happenedAt", "whatWeDid", "enteredBy", "enteredAt", "closedBy", "closedAt" }]`, the open ones first |
| `POST /api/security/incidents` | `security.incidents.manage` | `{ "whatHappened", "happenedAt", "whatWeDid", "incidents" }`. `happenedAt` is a time on the office clock (`2027-01-12T09:30`), or empty for now. `incidents` is how many the page showed, so a double click enters one |
| `POST /api/security/incidents/{id}/close` | `security.incidents.manage` | `{ "whatWeDid" }`. Closes it, once |

Five wrong passwords in a row for one account pause its sign-in for 15 minutes: `POST /api/session` then answers 429, even with the right password. A button of the sign-in page is not paused.

## The public pages

These need no sign-in. Each has a limit for one address, and every text has a longest length.

| Request | Body | Answer | Limit |
|---|---|---|---|
| `GET /api/chatbot` | | `{ "greeting", "choices": [] }`: what the chatbot says first, and its three choices | 120 a minute |
| `POST /api/chatbot/chats` | `{ "picked" }` | `{ "says", "chatId" }`. The chat is counted | 30 in 10 minutes |
| `POST /api/chatbot/zip-code` | `{ "zipCode" }` | `{ "says", "served" }`. Outside the service area, only the zip code is saved | 30 in 10 minutes |
| `POST /api/chatbot/details` | `{ "chatId", "picked", "zipCode", "firstName", "lastName", "phone", "email" }` | `{ "says" }`. Makes the customer, the home and the request, or adds a note when this customer already has a request that is not over | 10 in 10 minutes |
| `GET /api/help/articles?q=` | | `[{ "slug", "title", "category", "summary" }]`. With `q`, only the articles that match | 120 a minute |
| `GET /api/help/articles/{slug}` | | `{ "slug", "title", "category", "summary", "body": [], "updatedOn" }` | 120 a minute |
| `POST /api/contact` | `{ "name", "email", "text" }` | `{ "says" }`. Opens a ticket for Customer Service, with the status New | 5 in 10 minutes |

A customer is found by email address or phone number. A new request starts with the status `New`, nobody has it, and it waits for `Sales and Marketing`.

## The customer's own page

All of them need the permission `portal.customer`. The customer comes from the session, never from the request, so nobody can ask for someone else's.

| Request | Body | Answer |
|---|---|---|
| `GET /api/my/requests` | | Their own requests: `[{ "id", "picked", "arrived", "zipCode", "status", "reason", "forYou", "callAt", "callWords", "asksForATime", "yourAnswer", "requirements", "homeCheck", "visit", "quote", "yourQuestion" }]`. `forYou` says in plain words what happens next. `requirements` is empty until they are confirmed. `homeCheck` is their rooms and files while they wait for photos; `visit` is the fee, the times with room and what is booked; `quote` is the price once it is sent |
| `GET /api/my/emails` | | The emails we sent them, newest first: `[{ "id", "requestId", "kind", "address", "subject", "body", "link", "sentAt" }]` |
| `POST /api/my/requests/{id}/good-time` | `{ "text" }` | Their requests. The answer to "We tried to call you. When is a good time?", saved on their record in their own words. Only while the status is `Called, no answer`. Someone else's request answers 404 |

Step 4 adds these. Each one answers with their requests, and someone else's request, room or file answers 404.

| Request | Body | What it does |
|---|---|---|
| `POST /api/my/requests/{id}/rooms` | `{ "rooms": [{ "id", "name", "outside", "outlets", "lights", "pluggedIn", "toControl" }] }` | Saves the list for later. A room without an `id` is a new room; a room they added and left out is taken out. Only while the status is `Waiting for photos` |
| `POST /api/my/requests/{id}/photos` | A form with `kind` (`Outlet`, `Light socket` or `Document`), `roomId` (may be empty) and `files` | Saves the files. JPEG, PNG, WebP or PDF, told by the first bytes and never by the name; 5 MB each, 6 at once, 40 for a request. `Document` is a renter's lease, and may be a PDF; photos may not |
| `DELETE /api/my/requests/{id}/photos/{photoId}` | | Takes one of their files out, before the list is sent |
| `GET /api/my/files/{photoId}` | | The file itself, with its saved type, `nosniff`, a content security policy that runs nothing, and no caching. A PDF is a download |
| `POST /api/my/requests/{id}/send-list` | The rooms, as above | "Send my list and photos". Every room needs its two numbers, and at least one photo. Status `Photos received`, waiting for Sales and Marketing |
| `POST /api/my/requests/{id}/want-visit` | | "I'd like a visit instead". Status `Visit requested` |
| `POST /api/my/requests/{id}/own-check` | | Back to their own check, before a visit is booked. Status `Waiting for photos` |
| `POST /api/my/requests/{id}/visit` | `{ "day", "part", "paymentWorks" }` | Books the visit and takes the pretend payment of $199 in one step. `part` is `Morning` or `Afternoon`. Status `Visit booked`, waiting for Operations. When the time is full, or the payment fails (`paymentWorks` false), the answer is 400 and nothing is booked |
| `POST /api/my/requests/{id}/question` | `{ "text" }` | "Ask a question about your price". Saved on their record, for the sales specialist. Only while the status is `Quote sent` |
| `POST /api/my/requests/{id}/say-no` | `{ "reason" }` | Says no to the price. Status `Closed`, with the reason "said no" and their words |

Step 5 adds these. A request in `GET /api/my/requests` also carries `askedForFewerRooms`, `signing` (while the status is `Quote sent`: `{ "quoteId", "days", "keptDay", "keptUntil", "text", "addressNeeded", "payNowCents", "whyNot" }`; `whyNot` says in plain words why it can't be signed right now) and `signed` (after signing: `{ "day", "signedAt", "paidCents", "canCancel", "fullRefund", "freeUntil", "refunds" }`).

| Request | Body | What it does |
|---|---|---|
| `POST /api/my/requests/{id}/fewer-rooms` | `{ "text" }` | "It costs too much". Saved on their record, for the sales specialist, who writes a new quote. The status stays `Quote sent`, and the quote they have stays as it is |
| `POST /api/my/requests/{id}/sign` | `{ "quoteId", "day", "agreed", "typedName", "drawn", "address", "paymentWorks" }` | "Yes, go ahead": the day, the signature and the first payment, all three or none. `quoteId` must be the newest sent quote, and not older than 30 days. `day` must be one of `signing.days`. `drawn` is a PNG as a data URL (200 KB at most, and not empty), or `typedName` is their name. `address` is needed when `addressNeeded`. Status `Signed and paid`, and Project Management has it. When the payment fails (`paymentWorks` false) the answer is 400, nothing is signed, and the day is kept for 24 hours. A day somebody else just took answers 400 |
| `POST /api/my/requests/{id}/cancel` | `{ "fullRefund" }` | "Cancel my installation". `fullRefund` is what the page promised (`signed.fullRefund`); if that is no longer true the answer is 400, so they read it again. Status `Closed` with the reason "cancelled", and the day is free again. Two working days or more before the day, the refund of the first payment is approved by the policy; later, it waits for the customer support manager |
| `GET /api/my/requests/{id}/agreement` | | Their signed agreement, word for word: `{ "requestId", "customer", "termsVersion", "text", "signedName", "signatureImage", "signedAt" }`. `signatureImage` is a PNG as a data URL |
| `GET /api/my/requests/{id}/receipt` | | `{ "requestId", "customer", "paid": [{ "what", "amountCents", "at" }], "paidBack": [] }`: the payments that worked, and the refunds we paid |

Step 6 adds these. From `Signed and paid` to `Testing`, a request in `GET /api/my/requests` also carries `installing`: `{ "day", "mayMove", "moveWhy", "moneyBack", "days", "whoComes": [{ "id", "name", "role", "avatar" }], "orderedAt", "arrivedAt", "order": [{ "id", "pieceKey", "piece", "howMany", "arrived" }], "extras", "pieces", "toTry", "lastPaymentCents" }`. `days` are the days to pick from while `mayMove` is true. `moneyBack` is true when cancelling gives everything back, because we couldn't come. `avatar` is three numbers a drawing is made from: never a photo. `pieces` and `toTry` are filled at `Testing`. An email may carry `picture`: `{ "name", "avatar" }`.

| Request | Body | What it does |
|---|---|---|
| `POST /api/my/requests/{id}/new-day` | `{ "day" }` | Picks a new day for the installation, for free. Only while we said the day can't stay (`installing.mayMove`), and only a day from `installing.days`. The team is chosen again for the new day |
| `POST /api/my/requests/{id}/extras/{extraId}/answer` | `{ "yes", "typedName", "drawn" }` | Yes or no to an extra. A yes needs a typed name or a drawn signature, like the agreement: without one the answer is 400 and nothing is added. An extra is answered once. An extra of another customer answers 404 |

Step 7 adds these. From `Testing` on, a request in `GET /api/my/requests` also carries `testing`: `{ "lines": [{ "wantId", "what", "howToTry", "takenOut" }], "rounds": [{ "round", "answeredAt", "enteredBy", "answers": [{ "wantId", "works", "comment" }] }], "fixes": [{ "id", "why", "day", "time", "whoGoes", "whatWeDid", "outcome", "doneAt" }], "canAnswer", "nextRound", "canSign", "lastPaymentCents", "signed": { "round", "signedName", "signatureImage", "signedAt", "lastPaymentCents", "freeHelpUntil", "warrantyUntil" }, "money": { "lastPaymentCents", "paidCents", "openCents", "nextCents", "plan": { "wholeCents", "agreedBy", "agreedAt", "parts": [{ "position", "dueDay", "amountCents", "paidAt" }] } }, "askedForSomethingNew" }`. `canSign` is true only when every answer of the newest round is Yes; a line that is `takenOut` needs none. `signed` and `money` are filled from the moment the customer signed. `installing` stays, with `pieces`, to "Finished".

| Request | Body | What it does |
|---|---|---|
| `POST /api/my/requests/{id}/test-list` | `{ "round", "answers": [{ "wantId", "works", "comment" }] }` | Sends the list: an answer for every line that is not taken out, and a No with the customer's own words. `round` is `testing.nextRound`, so a double click sends one round. Any No: status `Something to fix`, waiting for Operations, and a fix for each No. Only at `Testing` |
| `POST /api/my/requests/{id}/sign-test-list` | `{ "round", "typedName", "drawn", "paymentWorks" }` | Signs the list and pays the last payment with the pretend button, both together. Only when every answer of the newest round is Yes: otherwise 400, and nothing is saved. Status `Finished`. With `paymentWorks` false the list is signed, the status is `Finished`, and the payment stays open |
| `POST /api/my/requests/{id}/last-payment` | `{ "openCents", "paymentWorks" }` | Pays a last payment that is still open: all of it, or the next part of the way to pay. `openCents` is what the page showed as open, so a double click pays once |
| `POST /api/my/requests/{id}/something-new` | `{ "text" }` | A new request for the same customer and home, which starts at Sales and Marketing. This request goes on as it is. From `Testing` on, and once while the new request has no signed agreement |
| `GET /api/my/requests/{id}/test-list` | | The signed list, to read and print: `{ "requestId", "customer", "address", "lines", "rounds", "signed" }`. Another customer's answers 404 |


Steps 8 and 9 add these, once a home is finished. Another customer's ticket or request answers 404, exactly like one that doesn't exist.

| Request | Body | What it does |
|---|---|---|
| `GET /api/my/help` | | `{ "homes": [{ "requestId", "address", "freeHelpUntil", "warrantyUntil", "freeHelpNow", "warrantyNow", "personalHelp", "happy": { "asked", "askedAt", "happy", "words", "answeredAt" } }], "yourPackage", "offers", "tickets": [{ "id", "requestId", "kind", "status", "opened", "since", "firstWords", "waitingFor" }], "safety", "says" }`. `homes` is empty until a home is finished. The posts below that answer with this fill `says` with what the page tells the customer |
| `POST /api/my/tickets` | `{ "requestId", "kind", "text", "tickets" }` | Opens a ticket. `kind` is `Question` (in the 30 days of free help, or with a paid package; otherwise 400 with the help articles and the packages in the message) or `Something we installed` (while the warranty runs). `tickets` is how many the page showed, so a double click opens one |
| `GET /api/my/tickets/{id}` | | `{ "id", "kind", "status", "reason", "opened", "since", "messages": [{ "id", "ours", "by", "role", "text", "at" }], "visits", "canSolve", "writeLabel", "seen": { "statusId", "changes" }, "says" }` |
| `POST /api/my/tickets/{id}/messages` | `{ "seen", "text" }` | Writes in the ticket. If we had answered, or it was solved or closed, it is "New" again, and whoever had it keeps it |
| `POST /api/my/tickets/{id}/solved` | `{ "seen", "text" }` | "This solved it", with their own words if they like. Only while the status is "Answered" |
| `POST /api/my/package` | `{ "requestId", "packageKey", "paymentWorks" }` | Takes `plus` or `care`, and pays the first month with the pretend payment. A payment that fails answers 400, and nothing changes. One package at a time |
| `POST /api/my/package/pay` | `{ "paidUntil", "paymentWorks" }` | Pays the next month. `paidUntil` is what the page showed, so a double click pays once. Not more than 60 days ahead |
| `POST /api/my/package/stop` | | Stops the package. Nothing is paid back |
| `POST /api/my/requests/{id}/happy` | `{ "happy", "words" }` | The answer to "Are you happy with your home?", once, and only after we asked. A `false` opens a ticket of the kind `Not happy`, which the customer support manager has |

## A question from the contact form

Public, with a limit for each address. `link` is the secret part of the address in our email (`/contact/question#<link>`). A wrong link answers 404. The answers never carry anything about a customer.

| Request | Body | Answer |
|---|---|---|
| `POST /api/contact/question` | `{ "link" }` | The question and our answers, as `GET /api/my/tickets/{id}` |
| `POST /api/contact/question/messages` | `{ "link", "seen", "text" }` | Writes back |
| `POST /api/contact/question/solved` | `{ "link", "seen", "text" }` | "This solved it" |

## The private link

Public, because the customer has no password yet. The link is a random token in the email, after the `#` of `/choose-password#…`. It travels in the body of these requests, never in an address. The database keeps only its SHA-256 fingerprint. A link works once, and for 7 days on the company's clock; a new link ends the old one.

| Request | Body | Answer | Limit for one address |
|---|---|---|---|
| `POST /api/account-links/check` | `{ "token" }` | `{ "valid" }`, and nothing else about the link | 30 in 10 minutes |
| `POST /api/account-links/use` | `{ "token", "password" }` | The session, signed in as the customer. The password needs at least 12 characters, a letter and a number, and at least 5 different characters, can't be the email address, and can be at most 72 bytes long. A password that is refused doesn't use the link up | 30 in 10 minutes |
| `POST /api/account-links/again` | `{ "email" }` | `{ "says" }`, the same sentence whether we know the address or not. A customer's account that is not a demo account of the sign-in page gets a new link by email | 5 in 10 minutes |

## Sales and Marketing

The lists need `sales.requests.work` (the Sales team and the chief sales and marketing officer). Each row is `{ "requestId", "customerId", "customer", "status", "picked", "zipCode", "phone", "email", "arrived", "waitingFor", "waitingSince", "whoHasIt", "toDo", "late" }`, longest wait first.

| Request | Needs | Answer |
|---|---|---|
| `GET /api/sales/requests` | `sales.requests.work` | The requests Sales and Marketing has to act on today |
| `GET /api/sales/requests/with-the-customer` | `sales.requests.work` | The requests that wait for the customer, or for the time they picked |
| `GET /api/sales/requests/late` | `sales.requests.oversee` (the sales manager, the sales analyst, the chief sales and marketing officer) | The requests that have waited too long. This is where the sales manager is told |

The buttons on a request need `sales.calls.make` (the sales specialists and the sales manager). Every body carries `"seen": { "statusId", "calls" }` from the record, which is what the page showed. If the request changed since, the answer is 400, so a double click, or two people at once, never do the same thing twice. Each one answers with the customer's record as it is afterwards.

| Request | Body, besides `seen` | What it does |
|---|---|---|
| `POST /api/sales/requests/{id}/take` | | Takes a request nobody has |
| `POST /api/sales/requests/{id}/take-over` | | Takes it from a colleague. Everything below is refused until then |
| `POST /api/sales/requests/{id}/no-answer` | | Saves a call. The first time: status `Called, no answer`, and the email "We tried to call you. When is a good time?" |
| `POST /api/sales/requests/{id}/call-time` | `{ "words", "at" }` | Status `Call agreed`, waiting for the customer's words, such as "Thursday, lunchtime". `at` is a time on the office clock, such as `2027-01-14T12:30`, still to come and within 60 days |
| `POST /api/sales/requests/{id}/requirements` | `{ "ownsOrRents", "address", "ownWords", "whatElse", "plugsOff", "neverOff", "kind", "roomsInside": [], "outside": [], "counts", "firstCheck", "heardFrom", "wants": [{ "what", "howToTry" }], "saidYes" }` | The answered call. Saved only when `saidYes` is true. Status `Requirements confirmed`. `ownsOrRents` is `Owns` or `Rents`, `firstCheck` is `Customer` or `Visit`, and `address` may stay empty |
| `POST /api/sales/requests/{id}/link` | | Emails the private link. Status `Waiting for photos`, or `Visit requested` when the customer chose our visit |
| `POST /api/sales/requests/{id}/close` | `{ "reason", "said" }` | Status `Closed`, with the reason. `said` is needed for "changed their mind" |

Step 4 adds these buttons. They work the same way: `seen` in the body, and the record as the answer. The first six need `sales.calls.make`; the quote needs `sales.quotes.write` (the sales specialists and the sales manager).

| Request | Body, besides `seen` | What it does |
|---|---|---|
| `POST /api/sales/requests/{id}/call` | `{ "answered", "about" }` | Saves a phone call after the first one, such as the call on day 7 |
| `POST /api/sales/requests/{id}/ask-again` | `{ "photoId", "roomId", "what" }` | Asks for one photo or one room again, or for a room that is missing (both numbers empty). The status goes back to `Waiting for photos`, with an email that says only what is asked |
| `POST /api/sales/requests/{id}/unsafe-outlet` | `{ "photoId", "where" }` | A photo shows a burnt or broken outlet: saves the call made at once, and a note that the customer was told to stop using it |
| `POST /api/sales/requests/{id}/electrician` | `{ "rooms": [{ "roomId", "outlets", "why" }] }` | Marks the outlets a licensed electrician must change first. They are left out of the quote's suggestion, and make the sentence under its total |
| `POST /api/sales/requests/{id}/list-complete` | | "The list and photos are complete". Needed before a quote. A renter needs a document first |
| `POST /api/sales/requests/{id}/product-question` | `{ "question" }` | Asks Product and Services about something that isn't in the price guide. The quote waits for the answer |
| `POST /api/sales/requests/{id}/quote` | `{ "lines": [{ "pieceId", "howMany" }], "electrician", "askedFor", "numbersMatch", "fitsPhotos" }` | Writes the quote. Every line is a smart device the price guide sells, at the guide's price. The three questions must be true. Up to $5,000 it is sent at once: the email "Your price is ready", status `Quote sent`, valid for 30 days. Above $5,000 it waits for the sales manager, and the status stays. A sent quote is done (`quote-done` in `actions`): a new one is refused until the customer asks for fewer rooms, has an open question, or the price is no longer valid |
| `POST /api/sales/requests/{id}/quote-take-back` | | The writer takes back a quote that waits for the check |
| `POST /api/sales/requests/{id}/answer-question` | `{ "text" }` | Answers the customer's question about their price, by email |

**The check above $5,000.** These need `sales.quotes.check` (the sales manager and the chief sales and marketing officer). Whoever wrote a quote can never check it: the service refuses, the refusal is written in the history, and the database refuses a sent quote above $5,000 that has no checker or whose checker is its writer.

| Request | Body | Answer |
|---|---|---|
| `GET /api/sales/quotes/to-check` | | The quotes that wait for the check: `[{ "quoteId", "requestId", "customerId", "customer", "totalCents", "writtenBy", "writtenAt", "yours" }]`. `yours` is true for a quote the reader wrote, which someone else must check |
| `GET /api/sales/quotes/late` | | Needs `sales.requests.oversee`. The requests whose quote has taken more than two working days |
| `POST /api/sales/quotes/{quoteId}/check` | | Checks the quote and sends it in the same step. Answers with the customer's record |
| `POST /api/sales/quotes/{quoteId}/send-back` | `{ "why" }` | Sends it back to its writer with the reason. Nothing is sent to the customer |

**Follow-ups.** `FollowUpService` runs when the company moves to the next working day, and on a schedule (`HOMEIFICATION_FOLLOW_UPS_CRON`, every 15 minutes unless set; `-` turns it off). Running it twice changes nothing. A `New` request nobody called in two working days: the customer gets the email "We haven't forgotten you", and the request is on the late list. `Called, no answer`: the call is due again the next working day and on day 7, and on day 30 the request is closed with the reason "no answer", with an email. `Waiting for photos`, and `Visit requested` with no day picked: a reminder by email on day 3, a call due on day 7, closed on day 30. `Photos received` for more than two working days: the request is on the list of late quotes, and the customer gets the email that their price is taking longer. A booked visit is never closed for silence.

## Product and Services

| Request | Needs | Answer |
|---|---|---|
| `GET /api/product/outlet-guide` | `product.outlet-guide.read` (Product and Services, and everyone with `sales.requests.work`) | `{ "columns": [{ "behaviour", "rule", "machines": [{ "id", "name" }] }] }`: Always on, Switches itself off, Can go off by itself |
| `POST /api/product/outlet-guide` | `product.outlet-guide.edit` (the tangible products manager and specialists, the chief product officer) | Adds `{ "name", "behaviour" }`. Answers with the guide |
| `POST /api/product/outlet-guide/{id}` | `product.outlet-guide.edit` | Changes a machine's name or column |
| `DELETE /api/product/outlet-guide/{id}` | `product.outlet-guide.edit` | Takes a machine out |

The home-check guide and the price guide:

| Request | Needs | Answer |
|---|---|---|
| `GET /api/home-check-guide` | Nothing: it is public, with a limit for one address | "Check your home yourself": `{ "steps": [{ "id", "position", "whatToDo", "whatToPhotograph" }] }` |
| `POST /api/product/home-check-guide` | `product.home-check-guide.edit` (the services manager and specialists, the chief product officer) | Adds `{ "whatToDo", "whatToPhotograph", "position" }`. Answers with the guide |
| `POST /api/product/home-check-guide/{id}` | `product.home-check-guide.edit` | Changes a step, or moves it |
| `DELETE /api/product/home-check-guide/{id}` | `product.home-check-guide.edit` | Takes a step out. The last step stays |
| `GET /api/product/price-guide` | `product.price-guide.read` (Product and Services, and everyone with `sales.requests.work`) | `{ "pieces": [{ "id", "key", "name", "unit", "priceCents", "sold" }] }` |
| `POST /api/product/price-guide` | `product.price-guide.edit` (the tangible products manager and specialists, the chief product officer) | Adds `{ "name", "unit", "priceCents" }` |
| `POST /api/product/price-guide/{id}` | `product.price-guide.edit` | Changes a smart device, or stops selling it (`"sold": false`). A smart device is never deleted, and a quote already sent keeps its own prices |
| `GET /api/product/questions` | `product.questions.see` (Product and Services) | What Sales asked: `[{ "id", "requestId", "customer", "question", "askedBy", "askedAt", "answer", "answeredBy", "answeredAt" }]` |
| `POST /api/product/questions/{id}/answer` | `product.questions.answer` (the tangible products manager and specialists, the chief product officer) | Answers with `{ "answer" }`, once |

## Operations

| Request | Needs | Answer |
|---|---|---|
| `GET /api/operations/open-days` | `operations.visits.see` (the Installation team, the chief operating officer) | The working days of the next 60 days: `[{ "day", "installations", "installationsTaken", "visits", "morningBooked", "afternoonBooked" }]`. `visits` is the room in each half of the day |
| `POST /api/operations/open-days/{day}` | `operations.visits.plan` (the installation manager, the chief operating officer) | Changes the room on a day: `{ "installations", "visits" }`. Never below what is booked, or below the installations customers picked |
| `GET /api/operations/visits` | `operations.visits.see` | The visits, with the customer, the address, who goes, and who could go |
| `POST /api/operations/visits/{id}/who-goes` | `operations.visits.plan` | `{ "personId" }`: someone who does visits, and is not at another home in that half of the day |
| `GET /api/operations/visits/{id}` | `operations.visits.do` (the Installation team) | The visit and the customer's rooms and files |
| `POST /api/operations/visits/{id}/rooms` | `operations.visits.do` | Saves the counts. Only the person who goes, and not before the day |
| `POST /api/operations/visits/{id}/photos` and `DELETE …/photos/{photoId}` | `operations.visits.do` | The photos, with the same rules as the customer's own |
| `POST /api/operations/visits/{id}/done` | `operations.visits.do` | The check is done. Status `Photos received`, waiting for Sales and Marketing |

Step 6 adds the orders, the calendar and the jobs.

An order row is `{ "requestId", "customerId", "customer", "day", "state", "askedAt", "askedBy", "orderId", "orderedAt", "arrivedAt", "lines": [{ "id", "pieceKey", "piece", "howMany", "arrived" }], "billCents", "billPaidAt", "seen", "youMayWork" }`. `state` is `To place`, `Waiting for the supplier` or `Arrived`.

| Request | Needs | Answer |
|---|---|---|
| `GET /api/operations/orders` | `operations.orders.see` (the Supply Chain team, the chief operating officer) | The orders: to place, waiting for the supplier, and arrived |
| `POST /api/operations/orders/{requestId}/place` | `operations.orders.work` (the Supply Chain team) | `{ "seen", "billCents" }`. Places the order a project specialist asked for: the lines of the signed quote, and a switch cover with a button for each sensor. Status `Ordered`, waiting for the supplier. The supplier's bill goes to Finance. Placed twice answers 400 |
| `POST /api/operations/orders/{orderId}/arrived` | `operations.orders.work` | `{ "lines": [{ "lineId", "arrived" }] }`: how many of each smart device are here. Never more than ordered, and never fewer than before. When every smart device is here: status `Smart devices arrived`, waiting for Project Management to schedule the installation, and the customer gets an email |
| `GET /api/operations/calendar` | `operations.calendar.see` (the Installation team, the chief operating officer) | `{ "today", "days": [{ "day", "installations": [], "visits": [], "away": [] }] }` for the next ten working days. An installation has its `team`, `needsSomeone`, `mayMove`, and for the installation manager the `candidates` |
| `GET /api/operations/installations/to-schedule` | `operations.installations.plan` | The installations that wait for their team, the nearest day first: `[{ "day", "askedAt", "askedBy", "late", "installation" }]`. `late` is true from two working days before the day. Each candidate has `thatWeek`: in how many other homes they install that week |
| `POST /api/operations/installations/{requestId}/team` | `operations.installations.plan` (the installation manager, the chief operating officer) | `{ "installationSpecialistId", "installerId" }`: an installation specialist and one more installer of the crews. Only once the project specialist scheduled the installation. Someone who is away that day, or in another home or on a visit that day, answers 400 with the reason. The first team sets the status `Ready to install`, waiting for the day the customer picked |
| `POST /api/operations/installations/{requestId}/cannot-come` | `operations.installations.plan` | Nobody is free: the customer gets an email, and picks a new day for free or cancels and gets everything back. Only while the team is not complete |
| `GET /api/operations/jobs` | `operations.jobs.see` (the Installation team) | The installations the reader is on, from today: `[{ "requestId", "customerId", "customer", "address", "phone", "day", "status", "yourRole", "yours", "today", "team" }]` |
| `GET /api/operations/jobs/{requestId}` | `operations.jobs.see` | The Job page: `{ ..., "team", "requirements", "bought": [{ "pieceKey", "piece", "howMany", "installed" }], "rooms": [{ "id", "name", "outside", "suggested", "installed" }], "hubRoomId", "extras", "canAdd", "toTry", "never", "lastPaymentCents", "actions", "seen": { "statusId", "changes" }, "whyNotFinish" }` |

Every button of the Job page needs `operations.jobs.do` (an installation specialist) **and** that the reader is the installation specialist of this job: anyone else gets 403, and the refusal is in the history. Each sends back `seen`, so a double click, or two people at once, never installs anything twice (400). Each answers with the Job page as it is afterwards.

| Request | Body | What it does |
|---|---|---|
| `POST /api/operations/jobs/{requestId}/start` | `{ "seen" }` | The team is in the home, on the day itself. Status `Installing`, and the installation specialist has the request |
| `POST …/nobody-home` | `{ "seen", "called", "waited" }` | Both must be true: the call and the 15-minute wait are recorded, and the customer picks a new day on their own page |
| `POST …/pieces` | `{ "seen", "roomId", "pieces": [{ "piece", "howMany", "controls" }] }` | Marks smart devices as installed in one room. `piece` is its key, such as `hub` or `plug-inside`. The hub comes first. Never more than the customer bought |
| `POST …/pieces/{pieceId}/take-back` | `{ "seen" }` | Takes back a mark made by mistake. The row stays |
| `POST …/extras` | `{ "seen", "pieceId", "howMany" }` | Offers an extra from the price guide, at its price. It counts only once the customer said yes in writing |
| `POST …/unsafe-outlet` | `{ "seen", "roomId", "controls", "what" }` | An outlet is loose or hot: it is not used, the customer is told to call a licensed electrician, one plug is taken out, and its price comes off the last payment |
| `POST …/hub-moved` | `{ "seen", "roomId", "why" }` | A room is too far from the hub: the hub is in another room now, and a note says so |
| `POST …/note` | `{ "seen", "text" }` | A note about the job, on the customer's record |
| `POST …/finish` | `{ "seen" }` | Only when every smart device is marked or taken out, and every extra is answered. Status `Testing`, waiting for the customer, who gets the list of things to try |

Step 7 adds the test list and the fixes to the job. A row of `GET /api/operations/jobs` also carries `toDo` and `late`, and a job stays on the list at `Testing` and `Something to fix`. The job page also carries `testing` (`{ "lines", "rounds", "fixes", "signed", "money" }`) and `toDo`. Its `actions` are `call` and `answers` at `Testing`, and `call`, `plan-fix` and `do-fix` at `Something to fix`. Each needs `operations.jobs.do`, and only the installation specialist of the job may.

| Request | Body | What it does |
|---|---|---|
| `POST /api/operations/jobs/{requestId}/call` | `{ "seen", "answered", "about" }` | A call about the list or the fix, saved as a call on the record |
| `POST …/answers` | `{ "seen", "answers": [{ "wantId", "works", "comment" }] }` | The customer's answers, typed with the customer on the phone. The round says who entered it. The customer still signs and pays on their own page |
| `POST …/plan-fix` | `{ "seen", "fixId", "day", "time", "whoGoesId" }` | Plans the fix: a day from today, a time, and someone of the job's team who is not away that day. Only after a call the customer answered. The customer gets an email. A fix that is not done can be planned again |
| `POST …/do-fix` | `{ "seen", "fixId", "whatWeDid", "outcome", "pieceId", "pieceIds" }` | What we did, not before the planned day. `outcome` is `Fixed`, `Replaced a piece` (with `pieceId`: a new one, for free) or `Took it out` (with `pieceIds`: their price comes off the last payment, and the line needs no Yes any more; the hub stays, and one line must stay). When every fix is done: status `Testing`, waiting for the customer |


## Finance

| Request | Needs | Answer |
|---|---|---|
| `GET /api/finance/payments` | `finance.payments.see` (Finance) | Every payment a customer tried, newest first: `[{ "id", "requestId", "customerId", "customer", "whatFor", "amountCents", "worked", "paidAt" }]`. Payments are pretend, and none is ever changed or deleted |

A refund is `{ "id", "requestId", "customerId", "customer", "amountCents", "mostCents", "why", "askedBy", "askedAt", "state", "byPolicy", "decidedBy", "decidedAt", "decidedWhy", "approvedCents", "paidAt", "paidBy", "youMayDecide", "youMayPay" }`. `state` is `Waiting`, `Approved` or `Refused`.

| Request | Needs | Answer |
|---|---|---|
| `GET /api/finance/refunds` | `finance.payments.see` | The approved refunds: the ones to pay, then the ones paid |
| `POST /api/finance/refunds/{id}/pay` | `finance.refunds.pay` (the Accounting team) | "Pay the refund": exactly the approved amount, once. The customer gets an email. A refund that isn't approved, or is already paid, answers 400 |

A supplier bill is `{ "id", "orderId", "requestId", "customerId", "customer", "amountCents", "createdAt", "paidAt", "paidBy", "youMayPay" }`.

| Request | Needs | Answer |
|---|---|---|
| `GET /api/finance/supplier-bills` | `finance.payments.see` | The supplier's bills: the ones to pay, then the ones paid |
| `POST /api/finance/supplier-bills/{id}/pay` | `finance.supplier-bills.pay` (the Accounting team) | Marks the bill as paid, once. A bill that is paid already answers 400 |

Step 7 adds the last payments. A row is `{ "requestId", "customerId", "customer", "phone", "signedAt", "daysOpen", "money", "calls", "lastCallAt", "toDo", "late", "mayCall", "mayAgreeParts" }`, with `money` as on the customer's own page.

| Request | Needs | Answer |
|---|---|---|
| `GET /api/finance/last-payments` | `finance.payments.see` | The last payment of every signed list, the open ones first, each with what is due |
| `POST /api/finance/last-payments/{requestId}/call` | `finance.payments.collect` (the Accounting team) | `{ "calls", "answered", "about" }`: Finance's call about a payment that is open. `calls` is how many the page showed, so a double click saves one |
| `POST /api/finance/last-payments/{requestId}/parts` | `finance.payments.collect` | `{ "parts", "firstDay" }`: a way to pay what is open in 2 to 12 equal parts, one a month. Only from day 30, and once. The customer pays each part on their own page |


## Legal and Compliance

| Request | Needs | Answer |
|---|---|---|
| `GET /api/legal/agreement-terms` | `legal.terms.read` (Legal and Compliance) | `{ "versions": [{ "id", "version", "text", "validFrom", "writtenBy", "writtenAt", "current" }], "youMayWrite", "today" }`, newest first. `current` is the version a customer signs today |
| `POST /api/legal/agreement-terms` | `legal.terms.write` (the legal manager, the legal specialist, the chief legal officer) | `{ "text", "validFrom" }` adds a version. Valid from today or later, and later than the newest one; 20,000 letters at most. A version is never changed or deleted |

## Project Management

| Request | Needs | Answer |
|---|---|---|
| `GET /api/projects/new` | `projects.new.see` (Project Management) | The requests that are signed and paid, longest wait first: `[{ "requestId", "customerId", "customer", "address", "zipCode", "since", "day", "totalCents", "paidCents" }]` |

Step 6 adds the projects. The project page is `{ "requestId", "customerId", "customer", "address", "phone", "status", "waitingFor", "day", "mayMove", "moveWhy", "runBy", "yours", "startedAt", "closedAt", "due", "late", "plan": [{ "what", "state", "done" }], "people": [{ "id", "name", "role", "avatar" }], "issues": [{ "id", "kind", "what", "whatWeDo", "state", "addedBy", "addedAt", "solvedBy", "solvedAt" }], "orderAskedAt", "order", "pieces", "extras", "lastPaymentCents", "coming": { "text", "sendsOn", "sentAt" }, "actions", "seen", "teamAskedAt" }`. `teamAskedAt` is when the project specialist scheduled the installation. Every change answers with it.

| Request | Needs | Answer |
|---|---|---|
| `GET /api/projects` | `projects.see` (Project Management) | The projects that are not closed, the reader's own first: `[{ "requestId", "customerId", "customer", "address", "status", "waitingFor", "day", "runBy", "yours", "due", "late" }]` |
| `GET /api/projects/{requestId}` | `projects.see` | The project page |
| `POST /api/projects/{requestId}/take` | `projects.run` (a project specialist, the chief project officer) | Takes a request that is signed and paid, and runs it from there. Taken twice answers 400 |
| `POST /api/projects/{requestId}/take-over` | `projects.run` | Takes a colleague's project over |
| `POST /api/projects/{requestId}/ask-for-order` | `projects.run`, and it is your project | "Order smart devices": asks Supply Chain to place the order, once |
| `POST /api/projects/{requestId}/schedule-installation` | `projects.run`, and it is your project | "Schedule the installation": only at `Smart devices arrived`, once. The request then waits for Operations, and the installation manager chooses the team |
| `POST /api/projects/{requestId}/order-late` | `projects.run`, and it is your project | `{ "what" }`: the order is late, or a smart device is missing. The customer gets an email, and picks a new day for free |
| `POST /api/projects/{requestId}/issues` | `projects.run`, and it is your project | `{ "kind", "what", "whatWeDo" }`: a `Risk` or a `Problem` |
| `POST /api/projects/{requestId}/issues/{issueId}/solve` | `projects.run`, and it is your project | Marks it as solved, once |
| `POST /api/projects/{requestId}/close` | `projects.run`, and it is your project | Closes the project. Only when the request is `Finished`: the customer signed their test list. The request stays `Finished`, with Customer Service |

## People

| Request | Needs | Answer |
|---|---|---|
| `GET /api/people/days-away` | `people.days-away.see` (People, the installation manager, the chief operating officer) | `{ "away": [{ "id", "personId", "name", "day", "reason" }], "people": [{ "id", "name", "crew" }], "youMayEnter" }`, from today on. The installation manager gets the people of the crews |
| `POST /api/people/days-away` | `people.days-away.enter` (the Employee services team, the chief people officer, the installation manager) | `{ "personId", "day", "reason" }`. Someone who is away leaves the installations of that day that have not started, and the project gets a problem |
| `DELETE /api/people/days-away/{id}` | `people.days-away.enter` | Takes back a day that was entered by mistake |

"Who can see private data": a person's name, roles, department and work email are for everyone in the company. The private parts have their own addresses, and each is checked there.

| Request | Needs | Answer |
|---|---|---|
| `GET /api/people/directory` | `people.directory.read` (every role; never a customer) | "Who is who": `[{ "id", "name", "workEmail", "roles", "departments", "avatar" }]` |
| `GET /api/people/company` | `people.company.read` (People) | `{ "people", "departments": [{ "key", "name", "people", "leaders": [seat], "teams": [{ "name", "roles": [seat] }] }] }`. A seat is `{ "title", "genericRole", "people": [{ "id", "name" }] }`, and an open role has no people |
| `GET /api/people/{id}` | `people.directory.read` | `{ "id", "name", "workEmail", "avatar", "you", "roles": [{ "assignmentId", "roleId", "title", "department", "from", "to", "approvedBy", "now", "promotedTo" }], "training": [], "may": { "privateData", "pay", "daysAway", "changeRoles", "changePay" }, "rolesToGive": [], "waiting": [change] }`. `to` is the day a role ended. Nothing private |
| `GET /api/people/{id}/private` | People (`people.private.read`), or that person | `{ "address", "phone", "emergencyContact" }` |
| `GET /api/people/{id}/pay` | People and Finance (`people.pay.read`), or that person | `{ "employment": [{ "id", "type", "hourlyPayCents", "hoursAWeek", "from", "to", "approvedBy", "now" }], "roleFromCents", "roleToCents", "lowestCents" }`, newest first |
| `GET /api/people/{id}/days-away` | `people.days-away.see`, or that person | `[{ "id", "personId", "name", "day", "reason" }]`, from today on |
| `GET /api/people/me` | `people.directory.read` | "My page": `{ "page", "privateData", "pay", "daysAway", "team": { "name", "away": [] }, "toDecide": [change] }`. `team` is filled for a manager (their team), a chief (their department), and the founder and the chief executive officer (the company) |
| `GET /api/people/changes` | `people.changes.read` (People) | `{ "waiting": [change], "decided": [change] }` |
| `POST /api/people/changes` | `people.roles.change` (the Employee services manager and specialist, the chief people officer), or `people.pay.change` for a raise (the Compensation and benefits manager and specialist, the chief people officer) | `{ "kind", "personId", "roleId", "assignmentId", "employmentType", "hourlyPayCents", "hoursAWeek", "toDay", "why" }`. `kind` is `Role`, `Promotion`, `End of a role` or `Raise`. The answer is the person's page. Refused for your own record, below the lowest pay, for a contract without an end date, and while the same change waits |
| `POST /api/people/changes/{id}/decide` | `people.changes.approve` (the chiefs, the chief executive officer, the founder), and the change is yours to decide | `{ "approve" }`. The answer is "My page". The chief of the role's department decides a role below chief; the chief people officer or the chief financial officer a raise; the chief executive officer and the founder any. Never whoever proposed it, and never the person it is about |

A change is `{ "id", "kind", "personId", "person", "what", "pay", "why", "proposedBy", "proposedAt", "state", "decidedBy", "decidedAt", "whoDecides", "youMayDecide" }`. `pay` is filled only for a reader who may see that pay, or decides it.


## The customer's record

| Request | Needs | Answer |
|---|---|---|
| `GET /api/customers/{id}/files/{photoId}` | `customers.record.read` | A file of that customer, with the same safe headers as on the customer's own page. A file of another customer answers 404 |
| `GET /api/customers/{id}/record` | `customers.record.read` (Sales and Marketing, Operations, Customer Service, Projects, Finance) | `{ "customer", "homes": [], "requests": [], "notes": [], "emails": [], "timeline": [], "waits": [] }` |

`waits` has one entry for each finished request: `{ "requestId", "waits" }`, the same breakdown as in the weekly results, with the customer's first name in place of "The customer".

Each request carries its `statuses`: `[{ "id", "status", "since", "whoHasIt", "waitingFor", "reason", "lastedSeconds" }]`, oldest first, and `callAt`, `callWords`, `toDo`, `late`, `answered`, its `calls`, its `requirements`, and `seen`. Since step 4 it also carries `homeCheck` (the rooms, the files, and whether the list was found complete), `visit`, `quotes` (each with its lines, its state, who wrote it and who checked it), `quoteDraft` (the price guide and what the list suggests), `priceQuestions` and `customerQuestion` (the customer's question about the price that nobody has answered). `actions` lists what the reader may do with it now: `take`, `take-over`, `no-answer`, `agree-time`, `requirements`, `send-link`, `close`, `call`, `ask-again`, `unsafe-outlet`, `electrician`, `list-complete`, `product-question`, `quote`, `quote-take-back`, `answer-question`. For a role that doesn't call customers it is empty: other departments read the record, and change nothing in it. A home carries its `rooms`. An email is shown without its private link. Since step 5 a request also carries `fewerRooms`, `installation` (`{ "day", "state", "mayMove", "takenAt", "heldUntil", "freedAt" }`, where `state` is `Kept until the payment works`, `Booked` or `Given back`), `agreement` (as the customer's own, above), `payments` and `refunds`. `timeline` is everything in the order it happened: `[{ "at", "what", "who", "lastedSeconds" }]`. Since step 6 a request carries `project`, and since step 7 `testing`: `{ "lines", "rounds", "fixes", "signed", "money" }`, as on the job page. Since step 8 the record carries `help`: `{ "tickets": [], "packages": [], "answers": [{ "requestId", "happy" }] }`, where a ticket is as on Customer Service's ticket page, with no `actions`.

## Customer Service

| Request | Needs | Answer |
|---|---|---|
| `GET /api/service/questions` | `service.tickets.see` (Customer Service) | The questions from the contact form: `[{ "ticketId", "name", "email", "text", "arrived", "status", "whoHasIt", "waitingFor" }]` |
| `GET /api/service/chats` | `service.chats.see` (Customer Service) | This week and last week: `[{ "weekStarts", "opened", "leftDetails", "leftWithoutDetails", "outsideArea" }]` |
| `GET /api/service/customers` | `service.customers.see` (Customer Service) | The customers whose home is finished, newest first: `[{ "requestId", "customerId", "customer", "address", "phone", "email", "finishedAt", "freeHelpUntil", "warrantyUntil", "freeHelpNow", "warrantyNow", "pieces", "rooms", "openCents" }]`. Their record has every smart device by room |

| `GET /api/service/refunds` | `service.refunds.see` (the Customer support team, the chief customer officer) | Every refund request, the waiting ones first |
| `POST /api/service/refunds/{id}/decide` | `service.refunds.decide` (the customer support manager, the chief customer officer) | `{ "approve", "amountCents", "why" }`: approves an amount, never more than `mostCents`, or refuses. `why` is needed for both, and the customer reads it. Never the person who asked for the refund: the service refuses it, and so does the database. A refund that is already decided answers 400 |

Steps 8 and 9 add these. Every button of the ticket page sends `seen` (`{ "statusId", "changes" }`, what the page showed), and answers with the ticket's page as it is afterwards. A ticket that changed since answers 400. Taking a ticket aside, each one needs the ticket to be yours.

| Request | Needs | What it does |
|---|---|---|
| `GET /api/service/tickets` | `service.tickets.see` (Customer Service) | Every ticket: `[{ "ticketId", "customerId", "from", "fromContactForm", "kind", "firstWords", "opened", "status", "since", "whoHasIt", "waitingFor", "packageName", "care", "yours" }]`. First what waits for us, then what waits for someone else, then what is over. In each part Care customers come first, then the oldest |
| `GET /api/service/tickets/{id}` | `service.tickets.see` | `{ "ticketId", "fromContactForm", "customerId", "requestId", "name", "email", "kind", "opened", "status", "whoHasIt", "waitingFor", "yours", "statuses", "messages", "calls", "visits", "refunds", "refundRoom": { "limitCents", "hadCents", "aloneCents", "mostCents" }, "lesson", "beside", "readyAnswers", "rule", "actions", "seen" }`. `beside` is the rest of the customer's record: `{ "phone", "address", "freeHelpUntil", "warrantyUntil", "freeHelpNow", "warrantyNow", "packageName", "pieces", "fixed", "setUp", "otherTickets" }`. For a ticket from the contact form `customerId`, `requestId`, `refundRoom` and `beside` are empty, and `rule` is the reminder |
| `POST /api/service/tickets/{id}/take`, `/take-over` | `service.tickets.work` (the Customer support team, the chief customer officer) | `{ "seen" }`. Takes a ticket nobody has, or takes it over from a colleague |
| `POST /api/service/tickets/{id}/answer` | `service.tickets.work` | `{ "seen", "text" }`. The status is "Answered", it waits for the customer, and they get an email. A contact-form question is answered by email, with the link to its page |
| `POST /api/service/tickets/{id}/call` | `service.tickets.work` | `{ "seen", "answered", "about" }`. Saves a call on the ticket and on the record |
| `POST /api/service/tickets/{id}/to-operations` | `service.tickets.work` | `{ "seen", "why" }`. A fix for the job's installation specialist, on "Jobs". Only while the warranty runs, and one at a time |
| `POST /api/service/tickets/{id}/refund` | `service.refunds.ask` | `{ "seen", "amountCents", "why" }`. With `service.refunds.small` (the customer support specialist and manager) it is approved at once while every approved refund of this customer, with this one, is at most $100. Otherwise it waits on "Refunds to decide". Never more than the customer paid and didn't get back |
| `POST /api/service/tickets/{id}/lesson` | `service.tickets.work` | `{ "seen", "whatHappened", "whatWeDo" }`. Once for a ticket |
| `GET /api/service/packages` | `service.customers.see` | The packages customers have or had: `[{ "id", "customerId", "customer", "phone", "name", "priceCents", "startedAt", "paidUntil", "paidNow", "nextReviewOn", "reviewDue", "endedAt", "monthsPaid", "youMayCall" }]` |
| `POST /api/service/packages/{id}/review-call` | `service.tickets.work` | `{ "nextReviewOn", "answered", "about" }`. Care's yearly review call, when it is due. Answered, the next one is in a year |
| `GET /api/service/happy-answers` | `service.answers.see` (Customer Service) | `{ "weekStarts", "weekEnds", "thisWeek": [{ "firstName", "happy", "words", "answeredAt", "journeyDays", "customerId" }], "earlier", "asked", "notAnswered" }` |
| `GET /api/service/articles` | `service.articles.edit` (the Customer experience team, the chief customer officer) | The help articles as their editor sees them: `[{ "id", "slug", "title", "category", "summary", "body", "keywords", "updatedOn" }]` |
| `POST /api/service/articles`, `POST /api/service/articles/{id}` | `service.articles.edit` | `{ "title", "category", "summary", "body", "keywords" }`. Adds or changes an article. The address of an article comes from its first title, and never changes |
| `DELETE /api/service/articles/{id}` | `service.articles.edit` | Takes an article out of the help center |

## What other departments read

| Request | Needs | Answer |
|---|---|---|
| `GET /api/lessons` | `lessons.read` (Operations, Product and Services, Customer Service) | What the tickets taught us, newest first: `[{ "id", "ticketId", "about", "whatHappened", "whatWeDo", "toldBy", "toldAt", "takenUp": [{ "department", "by", "at" }], "youMayTakeUp" }]`. `ticketId` and `about` (the customer's first words) are filled only for Customer Service |
| `POST /api/lessons/{id}/taken-up` | `lessons.take-up` (the chiefs, managers and specialists of Operations and of Product and Services) | "We took this up", once for a department |
| `GET /api/product/package-guide` | `product.package-guide.read` (Product and Services, Customer Service) | The support packages we offer: `[{ "id", "key", "name", "priceCents", "whatIsInIt", "answeredFirst", "yearlyReview" }]` |
| `GET /api/executive/what-customers-say` | `executive.answers.read` (the founder, the chief executive officer) | As `GET /api/service/happy-answers`, without `customerId` |

## Executive Leadership: the weekly results

| Request | Needs | Answer |
|---|---|---|
| `GET /api/executive/results?week=` | `executive.results.read` (the founder, the chief executive officer) | The results of the week that holds the day `week` (`2027-01-28`), or of the company's current week. A week that hasn't come is refused |
| `POST /api/executive/goals?week=` | `executive.goals.set` (the founder, the chief executive officer) | `{ "measure", "today", "howMuch", "byWhen" }`. `measure` is `asked`, `got-a-price`, `signed` or `finished`. The same goal twice is refused. The answer is the results of `week` |

The results are `{ "week", "weekBefore", "closedWhy": [{ "reason", "howMany" }], "closedWhyBefore", "money", "moneyBefore", "waits", "goals": [{ "id", "measure", "what", "today", "howMuch", "byWhen", "thisWeek", "setBy" }], "weeks": [week], "thisWeek", "youMaySetGoals" }`.

- A week is `{ "from", "to", "asked", "gotAPrice", "signed", "finished", "closed" }`, from its Monday on the office clock. Each number counts the requests that reached that status in the week. `weeks` are the last eight, the newest first.
- `money` is `{ "salesSignedCents", "paymentsCents", "refundsCents", "supplierBillsCents" }`: the price of the agreements signed, the payments that worked, the refunds paid, and the supplier bills paid, in the week.
- `waits` is `{ "homes", "seconds", "inWords", "by": [{ "who", "seconds", "inWords" }], "longest": { "status", "seconds", "from", "to", "overAWeekend" } }`, from the first request to the status "Finished", for the homes finished in the eight weeks up to the week asked for, as their average. `by` has the four of them, the longest wait first: `Homeification`, `The day the customer picked`, `The supplier` and `The customer`. It is `null` when no home was finished. Nothing in the results says who a customer is.

## Technology: the demo

All seven need `technology.demo.run`: the Technology department, and the roles that manage accounts (the admin).

| Request | Body | Answer |
|---|---|---|
| `GET /api/technology/clock` | | The company's clock: `{ "now", "today", "workingDay", "startedAs", "nextInstallationDay", "afterFreeHelp", "afterWarranty" }`. `nextInstallationDay` is the nearest booked installation day after today of a request that is not finished and not closed, or `null`. `afterFreeHelp` is the first working day after the free help of a finished home ends, the nearest one after today, or `null`; `afterWarranty` is the same for the warranty |
| `POST /api/technology/clock/next-working-day` | | The clock, moved to the same time on the next working day |
| `POST /api/technology/clock/installation-day` | `{ "day" }`: the `nextInstallationDay` the page showed | The clock, moved to that installation day one working day at a time, so every follow-up on the way runs, as if "next working day" were pressed that often. Each working day is saved on its own: if one fails, the clock stays on the last day reached. It stops early if the day is given back on the way. One line in the history. 400 with "No installation is planned after today." when there is none, and 400 with "The next installation day has changed. Please look at the clock again." when `day` is not the next one, so a second click changes nothing |
| `POST /api/technology/clock/end-of-free-help` | `{ "day" }`: the `afterFreeHelp` the page showed | The clock, moved to that day one working day at a time, as for the installation day: every follow-up on the way runs, each working day is saved on its own, and there is one line in the history. On the day it arrives, the company asks "Are you happy with your home?". 400 with "No free help ends after today." when there is none, and 400 with "The day the free help ends next has changed. Please look at the clock again." when `day` is not the next one |
| `POST /api/technology/clock/end-of-warranty` | `{ "day" }`: the `afterWarranty` the page showed | The same for the warranty: about 260 working days, which takes about a quarter of a minute. From that day a repair is a new quote. 400 with "No warranty ends after today.", and 400 with "The day the warranty ends next has changed. Please look at the clock again." |
| `GET /api/technology/demo/states` | | The points the demo can start in: `[{ "key", "step", "name", "day" }]`. `step` is the step of Maya's journey, 0 to 9, as on the strip; the busy week has `null` |
| `POST /api/technology/demo/start-over` | `{ "state" }`, or nothing for `brand-new` | The clock. Everything customers created is emptied; the history is kept |

The states are `brand-new`, `new-request`, `waiting-for-photos`, `photos-received`, `quote-sent`, `signed-and-paid`, `ordered`, `ready-to-install`, `installing`, `testing`, `something-to-fix`, `testing-again`, `finished`, `needs-help`, `ticket-solved`, `no-more-rounds` and `a-busy-week`. Every refusal on this page, and each of these two changes, is written in the history. Moving to the next working day also runs the follow-ups.

## Technology: the test results

| Request | Needs | Answer |
|---|---|---|
| `GET /api/technology/test-results` | `technology.test-results.read` (the Technology department, and the roles that manage accounts) | The runs of the tests, newest first, at most 100: `[{ "id", "suite", "version", "ranAt", "passed", "failed" }]` |
| `POST /api/technology/test-results` | `technology.test-results.add` (the same roles) | `{ "suite", "version", "passed", "failed" }`. `suite` is `Backend`, `Pages` or `Browser`. A run with no tests is refused. The answer is the list. A result is never changed or deleted, and starting the demo over keeps them |

A whole run of the browser tests (`npm run e2e`) adds its own result when it is over.

## Technology: the emails sent

| Request | Needs | Answer |
|---|---|---|
| `GET /api/technology/emails` | `technology.emails.read` (the Technology department, and the roles that manage accounts) | The test inbox, newest first, at most 200: `[{ "id", "requestId", "kind", "address", "subject", "body", "link", "sentAt" }]`. Nothing ever leaves the computer, so a private link is read here |

## Health

`GET /actuator/health` answers `{ "status": "UP" }` when the backend and the database are working, and 503 when they are not. It needs no sign-in, and says nothing else. No other address of the actuator is open. `watching.md` says who asks it.

## What the backend does by itself

| When | What |
|---|---|
| Every 15 minutes, and when the clock moves to the next working day | The follow-ups of every department |
| Every night at 3:00, in the company's time zone | The demo starts over as `brand-new`, and the sessions that were signed out or ran out are removed. The history gets a line, and is never emptied |
