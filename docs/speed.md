# Speed

"Each page opens in under a second." This page is the proof: every page, with the time it took to open.

## The result

- 213 pages were opened. **Every one opened in under a second.**
- The slowest took 737 ms: `/portal/projects/my-projects`, opened by the project specialist. Half of the pages opened in 325 ms or less.
- Measured on December 29, 2026, on this computer, against the package running in Docker (`docker compose up -d --build`), while the other test suites ran on the same computer.

## How it is measured

`web/e2e/every-page.spec.ts` does it, as part of `npm run e2e`, and fails when a page takes a second or more.

- **Which pages:** the public pages with every help article; the customer's own page and the pages below it (the agreement, the receipt, the signed list, a ticket) in every one of the demo's 17 states; and every page of the twelve staff accounts of the sign-in page (the last is the admin), in the state `a-busy-week`, where 15 customers are at different steps. The test follows the links of each account, and opens each kind of page once: one customer's record, one project, one ticket, one person.
- **How a page is opened:** in a browser window of its own, with nothing kept from the page before. Every file is fetched again, as on a first visit.
- **What the time is:** from the moment the browser asks for the address until the last thing the page needed has arrived: the page itself, its script and styles, the fonts, and every answer of the backend it waits for.
- **A slow moment of the computer is not a slow page:** a page that takes a second or more is opened twice more, and its best time counts.

Write the table again with:

``
cd web
HOMEIFICATION_SPEED_TABLE=docs/speed-table.md npx playwright test e2e/every-page.spec.ts
``

## What keeps it fast

- The website's script, styles and fonts are sent compressed, and a browser keeps the files with a fingerprint in their name for a year. The times here are without that help: nothing was kept.
- React and the router are in a file of their own, which changes rarely.
- The busiest tables have the indexes their pages need (`history` by time, `sessions` by account and by when they run out).

## Every page

### The public pages

39 pages. The slowest: 594 ms.

| Who | State of the demo | Page | Opened in |
|---|---|---|---|
| A visitor | `brand-new` | `/help/your-privacy` | 594 ms |
| A visitor | `brand-new` | `/help` | 565 ms |
| A visitor | `brand-new` | `/` | 564 ms |
| A visitor | `brand-new` | `/pricing` | 505 ms |
| A visitor | `brand-new` | `/sign-in` | 474 ms |
| A visitor | `brand-new` | `/help/your-quote` | 466 ms |
| A visitor | `brand-new` | `/contact/question` | 442 ms |
| A visitor | `brand-new` | `/help/if-you-rent` | 412 ms |
| A visitor | `brand-new` | `/help/the-agreement` | 406 ms |
| A visitor | `brand-new` | `/check-your-home` | 401 ms |
| A visitor | `brand-new` | `/how-it-works` | 399 ms |
| A visitor | `brand-new` | `/contact` | 390 ms |
| A visitor | `brand-new` | `/help/home-visit` | 389 ms |
| A visitor | `brand-new` | `/help/test-your-home` | 388 ms |
| A visitor | `brand-new` | `/help/energy-savings-estimates` | 370 ms |
| A visitor | `brand-new` | `/help/what-a-smart-home-can-do` | 363 ms |
| A visitor | `brand-new` | `/help/talking-to-a-person` | 359 ms |
| A visitor | `brand-new` | `/help/what-stays-on` | 357 ms |
| A visitor | `brand-new` | `/help/cancelling-a-home-visit` | 356 ms |
| A visitor | `brand-new` | `/choose-password` | 354 ms |
| A visitor | `brand-new` | `/help/check-your-home-yourself` | 354 ms |
| A visitor | `brand-new` | `/help/old-outlets` | 353 ms |
| A visitor | `brand-new` | `/help/what-a-project-costs` | 351 ms |
| A visitor | `brand-new` | `/help/locks-alarms-cameras` | 348 ms |
| A visitor | `brand-new` | `/help/when-you-pay` | 330 ms |
| A visitor | `brand-new` | `/help/the-first-call` | 327 ms |
| A visitor | `brand-new` | `/help/where-we-work` | 327 ms |
| A visitor | `brand-new` | `/help/what-homeification-does` | 325 ms |
| A visitor | `brand-new` | `/help/get-help` | 325 ms |
| A visitor | `brand-new` | `/help/cancelling-a-project` | 318 ms |
| A visitor | `brand-new` | `/no-such-page` | 315 ms |
| A visitor | `brand-new` | `/help/what-we-ask-for-and-why` | 315 ms |
| A visitor | `brand-new` | `/help/support-packages` | 314 ms |
| A visitor | `brand-new` | `/help/wiring` | 314 ms |
| A visitor | `brand-new` | `/help/whose-problem-is-it` | 313 ms |
| A visitor | `brand-new` | `/help/refunds` | 306 ms |
| A visitor | `brand-new` | `/help/installation-day` | 299 ms |
| A visitor | `brand-new` | `/help/emergencies` | 293 ms |
| A visitor | `brand-new` | `/help/warranty-and-returns` | 291 ms |

### The customer's own pages, at every step of the journey

50 pages. The slowest: 657 ms.

| Who | State of the demo | Page | Opened in |
|---|---|---|---|
| Maya | `testing-again` | `/portal/customer/receipt/1` | 657 ms |
| Maya | `signed-and-paid` | `/portal/customer` | 649 ms |
| Maya | `photos-received` | `/portal/customer` | 631 ms |
| Maya | `no-more-rounds` | `/portal/customer/receipt/1` | 628 ms |
| Maya | `ready-to-install` | `/portal/customer/receipt/1` | 623 ms |
| Maya | `brand-new` | `/portal/customer` | 471 ms |
| Maya | `installing` | `/portal/customer` | 427 ms |
| Maya | `ticket-solved` | `/portal/customer/list/1` | 421 ms |
| Maya | `testing` | `/portal/customer/agreement/1` | 393 ms |
| Maya | `needs-help` | `/portal/customer` | 391 ms |
| Maya | `ready-to-install` | `/portal/customer` | 389 ms |
| Maya | `ordered` | `/portal/customer` | 385 ms |
| Maya | `a-busy-week` | `/portal/customer/agreement/1` | 384 ms |
| Maya | `needs-help` | `/portal/customer/receipt/1` | 375 ms |
| Maya | `signed-and-paid` | `/portal/customer/agreement/1` | 364 ms |
| Maya | `quote-sent` | `/portal/customer` | 363 ms |
| Maya | `new-request` | `/portal/customer` | 359 ms |
| Maya | `testing` | `/portal/customer` | 355 ms |
| Maya | `finished` | `/portal/customer/agreement/1` | 354 ms |
| Maya | `signed-and-paid` | `/portal/customer/receipt/1` | 352 ms |
| Maya | `ticket-solved` | `/portal/customer/agreement/1` | 351 ms |
| Maya | `waiting-for-photos` | `/portal/customer` | 347 ms |
| Maya | `finished` | `/portal/customer/receipt/1` | 342 ms |
| Maya | `needs-help` | `/portal/customer/list/1` | 341 ms |
| Maya | `installing` | `/portal/customer/receipt/1` | 340 ms |
| Maya | `something-to-fix` | `/portal/customer/agreement/1` | 338 ms |
| Maya | `ordered` | `/portal/customer/agreement/1` | 318 ms |
| Maya | `testing` | `/portal/customer/receipt/1` | 315 ms |
| Maya | `a-busy-week` | `/portal/customer/tickets/1` | 312 ms |
| Maya | `ticket-solved` | `/portal/customer/tickets/1` | 303 ms |
| Maya | `testing-again` | `/portal/customer` | 299 ms |
| Maya | `ready-to-install` | `/portal/customer/agreement/1` | 297 ms |
| Maya | `no-more-rounds` | `/portal/customer` | 296 ms |
| Maya | `something-to-fix` | `/portal/customer` | 289 ms |
| Maya | `needs-help` | `/portal/customer/tickets/1` | 288 ms |
| Maya | `ordered` | `/portal/customer/receipt/1` | 280 ms |
| Maya | `testing-again` | `/portal/customer/agreement/1` | 279 ms |
| Maya | `ticket-solved` | `/portal/customer` | 275 ms |
| Maya | `installing` | `/portal/customer/agreement/1` | 271 ms |
| Maya | `needs-help` | `/portal/customer/agreement/1` | 255 ms |
| Maya | `finished` | `/portal/customer/list/1` | 253 ms |
| Maya | `no-more-rounds` | `/portal/customer/agreement/1` | 251 ms |
| Maya | `finished` | `/portal/customer` | 246 ms |
| Maya | `a-busy-week` | `/portal/customer/list/1` | 240 ms |
| Maya | `something-to-fix` | `/portal/customer/receipt/1` | 238 ms |
| Maya | `a-busy-week` | `/portal/customer/receipt/1` | 238 ms |
| Maya | `no-more-rounds` | `/portal/customer/list/1` | 230 ms |
| Maya | `a-busy-week` | `/portal/customer` | 225 ms |
| Maya | `no-more-rounds` | `/portal/customer/tickets/1` | 222 ms |
| Maya | `ticket-solved` | `/portal/customer/receipt/1` | 216 ms |

### The staff pages, in a busy week

124 pages. The slowest: 737 ms.

| Who | State of the demo | Page | Opened in |
|---|---|---|---|
| Project specialist | `a-busy-week` | `/portal/projects/my-projects` | 737 ms |
| Admin | `a-busy-week` | `/portal` | 729 ms |
| Sales manager | `a-busy-week` | `/portal/sales/me` | 705 ms |
| Customer support specialist | `a-busy-week` | `/portal/service/questions` | 704 ms |
| Installation manager | `a-busy-week` | `/portal/operations/open-days` | 648 ms |
| Admin | `a-busy-week` | `/portal/security/demo` | 644 ms |
| Project specialist | `a-busy-week` | `/portal/projects/me` | 642 ms |
| Project specialist | `a-busy-week` | `/portal/projects` | 641 ms |
| Customer support specialist | `a-busy-week` | `/portal/service/who-is-who` | 639 ms |
| Customer support specialist | `a-busy-week` | `/portal` | 637 ms |
| Project specialist | `a-busy-week` | `/portal/projects/who-is-who` | 627 ms |
| Installation specialist | `a-busy-week` | `/portal/operations/open-days` | 625 ms |
| Supply chain specialist | `a-busy-week` | `/portal/operations/me` | 618 ms |
| Supply chain specialist | `a-busy-week` | `/portal` | 611 ms |
| Sales specialist | `a-busy-week` | `/portal/sales/outlet-guide` | 603 ms |
| Sales manager | `a-busy-week` | `/portal/sales/customers-waiting` | 577 ms |
| Accounting associate | `a-busy-week` | `/portal/finance/customers/300` | 538 ms |
| Customer experience specialist | `a-busy-week` | `/portal/service/customers/300` | 516 ms |
| Customer support specialist | `a-busy-week` | `/portal/service/customers/300` | 509 ms |
| Sales specialist | `a-busy-week` | `/portal/sales/customers/303` | 462 ms |
| Sales manager | `a-busy-week` | `/portal/sales/customers/303` | 460 ms |
| Supply chain specialist | `a-busy-week` | `/portal/operations/customers/305` | 453 ms |
| Customer support specialist | `a-busy-week` | `/portal/service/people/15` | 450 ms |
| Project specialist | `a-busy-week` | `/portal/projects/customers/301` | 449 ms |
| Installation manager | `a-busy-week` | `/portal/operations/customers/301` | 440 ms |
| Customer support manager | `a-busy-week` | `/portal/service/people/15` | 440 ms |
| Chief executive officer | `a-busy-week` | `/portal/executive/people/15` | 439 ms |
| Customer support manager | `a-busy-week` | `/portal/service/customers/300` | 433 ms |
| Admin | `a-busy-week` | `/portal/security/signed-in` | 422 ms |
| Admin | `a-busy-week` | `/portal/security` | 414 ms |
| Admin | `a-busy-week` | `/portal/security/history` | 413 ms |
| Installation specialist | `a-busy-week` | `/portal/operations/customers/301` | 409 ms |
| Sales specialist | `a-busy-week` | `/portal/sales` | 407 ms |
| Customer support specialist | `a-busy-week` | `/portal/service/tickets` | 403 ms |
| Sales specialist | `a-busy-week` | `/portal/sales/people/15` | 397 ms |
| Admin | `a-busy-week` | `/portal/security/me` | 393 ms |
| Admin | `a-busy-week` | `/portal/security/emails` | 393 ms |
| Customer support specialist | `a-busy-week` | `/portal/service/chatbot` | 383 ms |
| Customer experience specialist | `a-busy-week` | `/portal/service/who-is-who` | 372 ms |
| Admin | `a-busy-week` | `/portal/security/who-may-do-what` | 369 ms |
| Supply chain specialist | `a-busy-week` | `/portal/operations/people/15` | 368 ms |
| Admin | `a-busy-week` | `/portal/security/incidents` | 365 ms |
| Installation specialist | `a-busy-week` | `/portal/operations` | 362 ms |
| Installation specialist | `a-busy-week` | `/portal/operations/what-we-learned` | 360 ms |
| Installation specialist | `a-busy-week` | `/portal/operations/people/15` | 354 ms |
| Customer support specialist | `a-busy-week` | `/portal/service/refunds` | 353 ms |
| Installation manager | `a-busy-week` | `/portal/operations/jobs` | 350 ms |
| Installation manager | `a-busy-week` | `/portal/operations/people/15` | 341 ms |
| Customer support manager | `a-busy-week` | `/portal/service` | 340 ms |
| Installation specialist | `a-busy-week` | `/portal` | 338 ms |
| Project specialist | `a-busy-week` | `/portal` | 337 ms |
| Customer support manager | `a-busy-week` | `/portal` | 334 ms |
| Admin | `a-busy-week` | `/portal/security/test-results` | 328 ms |
| Sales manager | `a-busy-week` | `/portal/sales/people/15` | 325 ms |
| Installation specialist | `a-busy-week` | `/portal/operations/jobs` | 325 ms |
| Customer support specialist | `a-busy-week` | `/portal/service/tickets/1` | 324 ms |
| Accounting associate | `a-busy-week` | `/portal` | 320 ms |
| Sales manager | `a-busy-week` | `/portal/sales/outlet-guide` | 319 ms |
| Supply chain specialist | `a-busy-week` | `/portal/operations/what-we-learned` | 317 ms |
| Sales specialist | `a-busy-week` | `/portal/sales/price-guide` | 315 ms |
| Installation specialist | `a-busy-week` | `/portal/operations/calendar` | 313 ms |
| Installation manager | `a-busy-week` | `/portal/operations/what-we-learned` | 308 ms |
| Supply chain specialist | `a-busy-week` | `/portal/operations/who-is-who` | 302 ms |
| Customer support manager | `a-busy-week` | `/portal/service/tickets` | 302 ms |
| Customer support specialist | `a-busy-week` | `/portal/service/me` | 300 ms |
| Supply chain specialist | `a-busy-week` | `/portal/operations` | 297 ms |
| Accounting associate | `a-busy-week` | `/portal/finance/people/15` | 296 ms |
| Customer experience specialist | `a-busy-week` | `/portal/service/me` | 295 ms |
| Installation specialist | `a-busy-week` | `/portal/operations/jobs/6` | 294 ms |
| Accounting associate | `a-busy-week` | `/portal/finance/me` | 293 ms |
| Sales manager | `a-busy-week` | `/portal` | 292 ms |
| Customer support manager | `a-busy-week` | `/portal/service/what-customers-say` | 290 ms |
| Sales specialist | `a-busy-week` | `/portal/sales/me` | 289 ms |
| Customer support specialist | `a-busy-week` | `/portal/service/customers` | 287 ms |
| Customer support manager | `a-busy-week` | `/portal/service/tickets/1` | 286 ms |
| Customer experience specialist | `a-busy-week` | `/portal` | 280 ms |
| Sales specialist | `a-busy-week` | `/portal/sales/who-is-who` | 278 ms |
| Accounting associate | `a-busy-week` | `/portal/finance` | 278 ms |
| Accounting associate | `a-busy-week` | `/portal/finance/who-is-who` | 275 ms |
| Admin | `a-busy-week` | `/portal/security/who-is-who` | 274 ms |
| Sales manager | `a-busy-week` | `/portal/sales/who-is-who` | 272 ms |
| Project specialist | `a-busy-week` | `/portal/projects/people/15` | 272 ms |
| Accounting associate | `a-busy-week` | `/portal/finance/supplier-bills` | 271 ms |
| Customer support specialist | `a-busy-week` | `/portal/service` | 269 ms |
| Admin | `a-busy-week` | `/portal/security/people/15` | 268 ms |
| Sales manager | `a-busy-week` | `/portal/sales/price-guide` | 265 ms |
| Installation specialist | `a-busy-week` | `/portal/operations/who-is-who` | 263 ms |
| Customer experience specialist | `a-busy-week` | `/portal/service` | 261 ms |
| Installation specialist | `a-busy-week` | `/portal/operations/me` | 259 ms |
| Customer support specialist | `a-busy-week` | `/portal/service/what-customers-say` | 259 ms |
| Installation manager | `a-busy-week` | `/portal` | 258 ms |
| Customer support specialist | `a-busy-week` | `/portal/service/packages` | 256 ms |
| Customer support manager | `a-busy-week` | `/portal/service/me` | 255 ms |
| Installation manager | `a-busy-week` | `/portal/operations/me` | 254 ms |
| Installation manager | `a-busy-week` | `/portal/operations/who-is-who` | 254 ms |
| Installation manager | `a-busy-week` | `/portal/operations` | 252 ms |
| Customer support manager | `a-busy-week` | `/portal/service/customers` | 251 ms |
| Customer support manager | `a-busy-week` | `/portal/service/what-we-learned` | 251 ms |
| Sales specialist | `a-busy-week` | `/portal` | 249 ms |
| Sales manager | `a-busy-week` | `/portal/sales` | 246 ms |
| Sales manager | `a-busy-week` | `/portal/sales/waiting-too-long` | 243 ms |
| Customer support specialist | `a-busy-week` | `/portal/service/what-we-learned` | 237 ms |
| Customer support manager | `a-busy-week` | `/portal/service/chatbot` | 235 ms |
| Customer support manager | `a-busy-week` | `/portal/service/refunds` | 235 ms |
| Project specialist | `a-busy-week` | `/portal/projects/projects/6` | 227 ms |
| Installation manager | `a-busy-week` | `/portal/operations/calendar` | 225 ms |
| Chief executive officer | `a-busy-week` | `/portal/executive` | 218 ms |
| Customer experience specialist | `a-busy-week` | `/portal/service/questions` | 207 ms |
| Customer experience specialist | `a-busy-week` | `/portal/service/what-we-learned` | 207 ms |
| Chief executive officer | `a-busy-week` | `/portal` | 206 ms |
| Customer support manager | `a-busy-week` | `/portal/service/packages` | 203 ms |
| Customer support manager | `a-busy-week` | `/portal/service/questions` | 202 ms |
| Customer experience specialist | `a-busy-week` | `/portal/service/chatbot` | 189 ms |
| Customer experience specialist | `a-busy-week` | `/portal/service/customers` | 187 ms |
| Customer experience specialist | `a-busy-week` | `/portal/service/tickets/1` | 182 ms |
| Customer support manager | `a-busy-week` | `/portal/service/who-is-who` | 178 ms |
| Chief executive officer | `a-busy-week` | `/portal/executive/me` | 178 ms |
| Chief executive officer | `a-busy-week` | `/portal/executive/who-is-who` | 178 ms |
| Customer experience specialist | `a-busy-week` | `/portal/service/help-articles` | 175 ms |
| Customer experience specialist | `a-busy-week` | `/portal/service/what-customers-say` | 173 ms |
| Customer experience specialist | `a-busy-week` | `/portal/service/packages` | 171 ms |
| Customer experience specialist | `a-busy-week` | `/portal/service/people/15` | 169 ms |
| Chief executive officer | `a-busy-week` | `/portal/executive/what-customers-say` | 169 ms |
| Customer experience specialist | `a-busy-week` | `/portal/service/tickets` | 154 ms |
