# Page lengths

"I have to scroll a lot" was true: a customer's record was 17 screens long, and the customer's own page 7. This page is the proof that it is not anymore: every page, with how long it is.

## The result

- 292 pages were measured, 253 of them in the portals. **No portal page is longer than three screens** at the desk: the longest is 2.8, the installation manager's calendar. Almost half of the portal pages (124 of 253) need no scrolling at all.
- **The customer's own page is at most 2.5 screens at the desk and 3.6 on the phone**, at every step of the journey but one (see below).
- The first tab of a customer's record is at most 1.2 screens.
- Measured on December 30, 2026, on this computer, against the package running in Docker (`docker compose up -d --build`).

A screen is 1280 x 800 pixels at the desk and 390 x 844 on the phone. 1.0 means the page fits without scrolling.

## The targets

| Page | At the desk | On the phone |
|---|---|---|
| A page of a portal | 3 screens | Measured, no target: a list of 20 rows stacks to about 7 screens |
| The customer's own page, and the pages below it | 2.5 screens | 5 screens |
| The first tab of a customer's record | 1.5 screens | |
| A public page | Measured, no target | |

One page may be longer, and `LONGER` in `web/e2e/every-page.spec.ts` says why: the customer's own page while the request is "Waiting for photos". It is the list she fills in, with one row for each room of her home, and her photos. A form that hides rooms she still has to fill in would be worse than a long one.

## How it is measured

`web/e2e/every-page.spec.ts` does it, as part of `npm run e2e`, and fails when a page is longer than its target.

- **Which pages:** the same as in `docs/speed.md`: the public pages, the customer's own pages in every one of the demo's 17 states, and every page of the twelve staff accounts in the state `a-busy-week`.
- **A page with tabs** is opened once for each tab, and each tab is a line of the table (`?tab=history`). Each also gets the accessibility check and the check that it fits a phone.
- **What the length is:** the height of the whole page as it opens, divided by the height of the screen. Lines that are closed stay closed.

Write the table again with:

```
cd web
HOMEIFICATION_LENGTH_TABLE=docs/page-lengths-table.md npx playwright test e2e/every-page.spec.ts
```

## How the pages stay short

- A big page has tabs, and shows one part at a time (`Tabs`).
- A page opens on what to do now. A finished step is one line that opens on a click (`Fold`).
- A long list shows 20 rows at a time (`Paged`).
- The top of a page is one line, and cards, tables and lists take their spacing from a few variables at the top of `styles.css`.

## Every page

| Who | State of the demo | Page | Screens at the desk (1280 x 800) | Screens on the phone (390 x 844) | Target |
|---|---|---|---|---|---|
| A visitor | brand-new | `/` | 7.0 | 8.0 | None |
| A visitor | brand-new | `/pricing` | 4.7 | 5.8 | None |
| Maya | waiting-for-photos | `/portal/customer` | 3.7 | 8.0 | None: it is the list she fills in, with one row for each room of her home, and her photos |
| A visitor | brand-new | `/how-it-works` | 3.4 | 4.8 | None |
| A visitor | brand-new | `/help` | 3.1 | 6.6 | None |
| installation-manager | a-busy-week | `/portal/operations/calendar` | 2.8 | 3.5 | 3 at the desk |
| admin | a-busy-week | `/portal/security/who-may-do-what` | 2.7 | 6.6 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/help-articles` | 2.6 | 4.8 | 3 at the desk |
| admin | a-busy-week | `/portal` | 2.5 | 7.5 | 3 at the desk |
| admin | a-busy-week | `/portal/security` | 2.5 | 7.5 | 3 at the desk |
| Maya | signed-and-paid | `/portal/customer/agreement/1` | 2.5 | 3.6 | 2.5 at the desk, 5 on the phone |
| Maya | ordered | `/portal/customer/agreement/1` | 2.5 | 3.6 | 2.5 at the desk, 5 on the phone |
| Maya | ready-to-install | `/portal/customer/agreement/1` | 2.5 | 3.6 | 2.5 at the desk, 5 on the phone |
| Maya | installing | `/portal/customer/agreement/1` | 2.5 | 3.6 | 2.5 at the desk, 5 on the phone |
| Maya | testing | `/portal/customer/agreement/1` | 2.5 | 3.6 | 2.5 at the desk, 5 on the phone |
| Maya | something-to-fix | `/portal/customer/agreement/1` | 2.5 | 3.6 | 2.5 at the desk, 5 on the phone |
| Maya | testing-again | `/portal/customer/agreement/1` | 2.5 | 3.6 | 2.5 at the desk, 5 on the phone |
| Maya | finished | `/portal/customer/agreement/1` | 2.5 | 3.6 | 2.5 at the desk, 5 on the phone |
| Maya | needs-help | `/portal/customer/agreement/1` | 2.5 | 3.6 | 2.5 at the desk, 5 on the phone |
| Maya | ticket-solved | `/portal/customer/agreement/1` | 2.5 | 3.6 | 2.5 at the desk, 5 on the phone |
| Maya | no-more-rounds | `/portal/customer/agreement/1` | 2.5 | 3.6 | 2.5 at the desk, 5 on the phone |
| Maya | a-busy-week | `/portal/customer/agreement/1` | 2.5 | 3.6 | 2.5 at the desk, 5 on the phone |
| project-specialist | a-busy-week | `/portal/projects/projects/6` | 2.5 | 3.6 | 3 at the desk |
| project-specialist | a-busy-week | `/portal/projects/customers/845?tab=history` | 2.3 | 5.1 | 3 at the desk |
| installation-specialist | a-busy-week | `/portal/operations/customers/845?tab=history` | 2.3 | 5.1 | 3 at the desk |
| installation-manager | a-busy-week | `/portal/operations/customers/845?tab=history` | 2.3 | 5.1 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/customers/844?tab=history` | 2.3 | 4.1 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/customers/844?tab=history` | 2.3 | 4.1 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/customers/844?tab=history` | 2.3 | 4.1 | 3 at the desk |
| admin | a-busy-week | `/portal/security/history` | 2.2 | 6.9 | 3 at the desk |
| accounting-associate | a-busy-week | `/portal` | 2.2 | 4.5 | 3 at the desk |
| accounting-associate | a-busy-week | `/portal/finance` | 2.2 | 4.5 | 3 at the desk |
| accounting-associate | a-busy-week | `/portal/finance/customers/844?tab=history` | 2.2 | 4.1 | 3 at the desk |
| Maya | quote-sent | `/portal/customer` | 2.2 | 3.3 | 2.5 at the desk, 5 on the phone |
| installation-specialist | a-busy-week | `/portal/operations/calendar` | 2.2 | 2.4 | 3 at the desk |
| installation-manager | a-busy-week | `/portal/operations/open-days` | 2.1 | 7.4 | 3 at the desk |
| supply-chain-specialist | a-busy-week | `/portal/operations/customers/849?tab=history` | 2.1 | 4.7 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/tickets/1` | 2.1 | 4.0 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/tickets/1` | 2.1 | 4.0 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/tickets/1` | 2.1 | 4.0 | 3 at the desk |
| admin | a-busy-week | `/portal/security/signed-in` | 2.0 | 5.2 | 3 at the desk |
| Maya | testing-again | `/portal/customer` | 2.0 | 2.8 | 2.5 at the desk, 5 on the phone |
| A visitor | brand-new | `/check-your-home` | 2.0 | 2.4 | None |
| admin | a-busy-week | `/portal/security/emails` | 1.9 | 3.1 | 3 at the desk |
| Maya | testing | `/portal/customer` | 1.9 | 2.7 | 2.5 at the desk, 5 on the phone |
| installation-specialist | a-busy-week | `/portal/operations/open-days` | 1.8 | 6.3 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/who-is-who` | 1.8 | 4.6 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/who-is-who` | 1.8 | 4.6 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/who-is-who` | 1.8 | 4.6 | 3 at the desk |
| admin | a-busy-week | `/portal/security/who-is-who` | 1.8 | 4.6 | 3 at the desk |
| supply-chain-specialist | a-busy-week | `/portal` | 1.8 | 3.3 | 3 at the desk |
| supply-chain-specialist | a-busy-week | `/portal/operations` | 1.8 | 3.3 | 3 at the desk |
| ceo | a-busy-week | `/portal` | 1.8 | 3.2 | 3 at the desk |
| ceo | a-busy-week | `/portal?tab=waits` | 1.8 | 3.2 | 3 at the desk |
| ceo | a-busy-week | `/portal?tab=goals` | 1.8 | 3.2 | 3 at the desk |
| ceo | a-busy-week | `/portal?tab=weeks` | 1.8 | 3.2 | 3 at the desk |
| ceo | a-busy-week | `/portal/executive` | 1.8 | 3.2 | 3 at the desk |
| sales-specialist | a-busy-week | `/portal/sales/who-is-who` | 1.7 | 4.6 | 3 at the desk |
| sales-manager | a-busy-week | `/portal/sales/who-is-who` | 1.7 | 4.6 | 3 at the desk |
| project-specialist | a-busy-week | `/portal/projects/who-is-who` | 1.7 | 4.6 | 3 at the desk |
| supply-chain-specialist | a-busy-week | `/portal/operations/who-is-who` | 1.7 | 4.6 | 3 at the desk |
| installation-specialist | a-busy-week | `/portal/operations/who-is-who` | 1.7 | 4.6 | 3 at the desk |
| installation-manager | a-busy-week | `/portal/operations/who-is-who` | 1.7 | 4.6 | 3 at the desk |
| accounting-associate | a-busy-week | `/portal/finance/who-is-who` | 1.7 | 4.6 | 3 at the desk |
| ceo | a-busy-week | `/portal/executive/who-is-who` | 1.7 | 4.6 | 3 at the desk |
| sales-specialist | a-busy-week | `/portal/sales/customers/847?tab=history` | 1.7 | 3.4 | 3 at the desk |
| sales-manager | a-busy-week | `/portal/sales/customers/847?tab=history` | 1.7 | 3.4 | 3 at the desk |
| A visitor | brand-new | `/contact` | 1.7 | 1.7 | None |
| Maya | ready-to-install | `/portal/customer` | 1.6 | 2.8 | 2.5 at the desk, 5 on the phone |
| Maya | installing | `/portal/customer` | 1.5 | 2.7 | 2.5 at the desk, 5 on the phone |
| sales-manager | a-busy-week | `/portal/sales/me` | 1.5 | 2.5 | 3 at the desk |
| sales-specialist | a-busy-week | `/portal` | 1.4 | 3.8 | 3 at the desk |
| sales-specialist | a-busy-week | `/portal/sales` | 1.4 | 3.8 | 3 at the desk |
| sales-manager | a-busy-week | `/portal/sales/customers-waiting` | 1.4 | 3.8 | 3 at the desk |
| ceo | a-busy-week | `/portal/executive?tab=weeks` | 1.4 | 3.0 | 3 at the desk |
| Maya | ordered | `/portal/customer` | 1.4 | 2.6 | 2.5 at the desk, 5 on the phone |
| A visitor | brand-new | `/sign-in` | 1.4 | 2.5 | None |
| installation-manager | a-busy-week | `/portal/operations/me` | 1.4 | 2.1 | 3 at the desk |
| Maya | no-more-rounds | `/portal/customer?tab=emails` | 1.4 | 2.0 | 2.5 at the desk, 5 on the phone |
| Maya | a-busy-week | `/portal/customer?tab=emails` | 1.4 | 2.0 | 2.5 at the desk, 5 on the phone |
| customer-support-manager | a-busy-week | `/portal/service/me` | 1.4 | 2.0 | 3 at the desk |
| ceo | a-busy-week | `/portal/executive/me` | 1.4 | 2.0 | 3 at the desk |
| ceo | a-busy-week | `/portal/executive?tab=goals` | 1.4 | 1.9 | 3 at the desk |
| A visitor | brand-new | `/help/what-homeification-does` | 1.4 | 1.5 | None |
| A visitor | brand-new | `/help/check-your-home-yourself` | 1.4 | 1.5 | None |
| A visitor | brand-new | `/help/the-agreement` | 1.4 | 1.4 | None |
| A visitor | brand-new | `/help/your-privacy` | 1.4 | 1.4 | None |
| sales-specialist | a-busy-week | `/portal/sales/customers/847?tab=request` | 1.3 | 2.4 | 3 at the desk |
| sales-manager | a-busy-week | `/portal/sales/customers/847?tab=request` | 1.3 | 2.4 | 3 at the desk |
| Maya | finished | `/portal/customer/list/1` | 1.3 | 2.1 | 2.5 at the desk, 5 on the phone |
| Maya | needs-help | `/portal/customer/list/1` | 1.3 | 2.1 | 2.5 at the desk, 5 on the phone |
| Maya | ticket-solved | `/portal/customer/list/1` | 1.3 | 2.1 | 2.5 at the desk, 5 on the phone |
| Maya | no-more-rounds | `/portal/customer/list/1` | 1.3 | 2.1 | 2.5 at the desk, 5 on the phone |
| Maya | a-busy-week | `/portal/customer/list/1` | 1.3 | 2.1 | 2.5 at the desk, 5 on the phone |
| Maya | signed-and-paid | `/portal/customer` | 1.3 | 2.0 | 2.5 at the desk, 5 on the phone |
| Maya | no-more-rounds | `/portal/customer` | 1.3 | 2.0 | 2.5 at the desk, 5 on the phone |
| Maya | a-busy-week | `/portal/customer` | 1.3 | 2.0 | 2.5 at the desk, 5 on the phone |
| supply-chain-specialist | a-busy-week | `/portal/operations/me` | 1.3 | 1.9 | 3 at the desk |
| installation-specialist | a-busy-week | `/portal/operations/me` | 1.3 | 1.9 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/me` | 1.3 | 1.9 | 3 at the desk |
| Maya | finished | `/portal/customer?tab=emails` | 1.3 | 1.8 | 2.5 at the desk, 5 on the phone |
| Maya | needs-help | `/portal/customer?tab=emails` | 1.3 | 1.8 | 2.5 at the desk, 5 on the phone |
| Maya | ticket-solved | `/portal/customer/tickets/1` | 1.3 | 1.8 | 2.5 at the desk, 5 on the phone |
| Maya | no-more-rounds | `/portal/customer/tickets/1` | 1.3 | 1.8 | 2.5 at the desk, 5 on the phone |
| Maya | a-busy-week | `/portal/customer/tickets/1` | 1.3 | 1.8 | 2.5 at the desk, 5 on the phone |
| sales-specialist | a-busy-week | `/portal/sales/me` | 1.3 | 1.8 | 3 at the desk |
| project-specialist | a-busy-week | `/portal/projects/me` | 1.3 | 1.8 | 3 at the desk |
| accounting-associate | a-busy-week | `/portal/finance/me` | 1.3 | 1.8 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/me` | 1.3 | 1.8 | 3 at the desk |
| admin | a-busy-week | `/portal/security/me` | 1.3 | 1.8 | 3 at the desk |
| Maya | needs-help | `/portal/customer?tab=help` | 1.3 | 1.7 | 2.5 at the desk, 5 on the phone |
| Maya | ticket-solved | `/portal/customer?tab=help` | 1.3 | 1.7 | 2.5 at the desk, 5 on the phone |
| Maya | ticket-solved | `/portal/customer?tab=emails` | 1.3 | 1.7 | 2.5 at the desk, 5 on the phone |
| Maya | finished | `/portal/customer?tab=help` | 1.3 | 1.6 | 2.5 at the desk, 5 on the phone |
| A visitor | brand-new | `/help/home-visit` | 1.3 | 1.5 | None |
| A visitor | brand-new | `/help/refunds` | 1.3 | 1.5 | None |
| A visitor | brand-new | `/help/installation-day` | 1.3 | 1.5 | None |
| A visitor | brand-new | `/help/what-stays-on` | 1.3 | 1.4 | None |
| A visitor | brand-new | `/help/get-help` | 1.3 | 1.4 | None |
| A visitor | brand-new | `/help/support-packages` | 1.3 | 1.4 | None |
| A visitor | brand-new | `/help/whose-problem-is-it` | 1.3 | 1.4 | None |
| A visitor | brand-new | `/help/when-you-pay` | 1.3 | 1.3 | None |
| Maya | no-more-rounds | `/portal/customer?tab=help` | 1.2 | 1.7 | 2.5 at the desk, 5 on the phone |
| Maya | a-busy-week | `/portal/customer?tab=help` | 1.2 | 1.7 | 2.5 at the desk, 5 on the phone |
| sales-manager | a-busy-week | `/portal/sales/customers/847` | 1.2 | 1.6 | 1.5 at the desk |
| A visitor | brand-new | `/help/what-a-smart-home-can-do` | 1.2 | 1.4 | None |
| A visitor | brand-new | `/help/old-outlets` | 1.2 | 1.4 | None |
| A visitor | brand-new | `/help/test-your-home` | 1.2 | 1.4 | None |
| A visitor | brand-new | `/help/the-first-call` | 1.2 | 1.3 | None |
| A visitor | brand-new | `/help/what-we-ask-for-and-why` | 1.2 | 1.3 | None |
| A visitor | brand-new | `/help/if-you-rent` | 1.2 | 1.3 | None |
| A visitor | brand-new | `/help/what-a-project-costs` | 1.2 | 1.3 | None |
| A visitor | brand-new | `/help/your-quote` | 1.2 | 1.3 | None |
| A visitor | brand-new | `/help/cancelling-a-home-visit` | 1.2 | 1.3 | None |
| A visitor | brand-new | `/help/cancelling-a-project` | 1.2 | 1.3 | None |
| A visitor | brand-new | `/help/warranty-and-returns` | 1.2 | 1.3 | None |
| A visitor | brand-new | `/help/emergencies` | 1.2 | 1.3 | None |
| A visitor | brand-new | `/help/where-we-work` | 1.2 | 1.2 | None |
| customer-support-specialist | a-busy-week | `/portal/service/customers` | 1.1 | 2.0 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/customers` | 1.1 | 2.0 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/customers` | 1.1 | 2.0 | 3 at the desk |
| Maya | finished | `/portal/customer` | 1.1 | 1.8 | 2.5 at the desk, 5 on the phone |
| Maya | needs-help | `/portal/customer` | 1.1 | 1.8 | 2.5 at the desk, 5 on the phone |
| Maya | ticket-solved | `/portal/customer` | 1.1 | 1.8 | 2.5 at the desk, 5 on the phone |
| Maya | testing | `/portal/customer?tab=emails` | 1.1 | 1.7 | 2.5 at the desk, 5 on the phone |
| sales-specialist | a-busy-week | `/portal/sales/customers/847` | 1.1 | 1.7 | 1.5 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/packages` | 1.1 | 1.7 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/packages` | 1.1 | 1.7 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/packages` | 1.1 | 1.7 | 3 at the desk |
| Maya | something-to-fix | `/portal/customer` | 1.1 | 1.6 | 2.5 at the desk, 5 on the phone |
| Maya | testing-again | `/portal/customer?tab=emails` | 1.1 | 1.6 | 2.5 at the desk, 5 on the phone |
| ceo | a-busy-week | `/portal/executive?tab=waits` | 1.1 | 1.6 | 3 at the desk |
| accounting-associate | a-busy-week | `/portal/finance/customers/844?tab=installation` | 1.1 | 1.5 | 3 at the desk |
| accounting-associate | a-busy-week | `/portal/finance/customers/844?tab=emails` | 1.1 | 1.5 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/customers/844?tab=installation` | 1.1 | 1.5 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/customers/844?tab=emails` | 1.1 | 1.5 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/customers/844?tab=installation` | 1.1 | 1.5 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/customers/844?tab=emails` | 1.1 | 1.5 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/customers/844?tab=installation` | 1.1 | 1.5 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/customers/844?tab=emails` | 1.1 | 1.5 | 3 at the desk |
| A visitor | brand-new | `/help/wiring` | 1.1 | 1.3 | None |
| admin | a-busy-week | `/portal/security/incidents` | 1.1 | 1.3 | 3 at the desk |
| A visitor | brand-new | `/help/energy-savings-estimates` | 1.1 | 1.2 | None |
| A visitor | brand-new | `/help/locks-alarms-cameras` | 1.1 | 1.2 | None |
| A visitor | brand-new | `/help/talking-to-a-person` | 1.1 | 1.1 | None |
| admin | a-busy-week | `/portal/security/test-results` | 1.0 | 2.5 | 3 at the desk |
| sales-specialist | a-busy-week | `/portal/sales/price-guide` | 1.0 | 1.9 | 3 at the desk |
| sales-manager | a-busy-week | `/portal/sales/price-guide` | 1.0 | 1.9 | 3 at the desk |
| accounting-associate | a-busy-week | `/portal/finance/supplier-bills` | 1.0 | 1.8 | 3 at the desk |
| Maya | finished | `/portal/customer?tab=package` | 1.0 | 1.7 | 2.5 at the desk, 5 on the phone |
| Maya | needs-help | `/portal/customer?tab=package` | 1.0 | 1.7 | 2.5 at the desk, 5 on the phone |
| Maya | ticket-solved | `/portal/customer?tab=package` | 1.0 | 1.7 | 2.5 at the desk, 5 on the phone |
| Maya | no-more-rounds | `/portal/customer?tab=package` | 1.0 | 1.7 | 2.5 at the desk, 5 on the phone |
| Maya | a-busy-week | `/portal/customer?tab=package` | 1.0 | 1.7 | 2.5 at the desk, 5 on the phone |
| sales-specialist | a-busy-week | `/portal/sales/outlet-guide` | 1.0 | 1.7 | 3 at the desk |
| sales-manager | a-busy-week | `/portal/sales/outlet-guide` | 1.0 | 1.7 | 3 at the desk |
| Maya | something-to-fix | `/portal/customer?tab=emails` | 1.0 | 1.5 | 2.5 at the desk, 5 on the phone |
| project-specialist | a-busy-week | `/portal/projects/customers/845` | 1.0 | 1.5 | 1.5 at the desk |
| supply-chain-specialist | a-busy-week | `/portal/operations/customers/849` | 1.0 | 1.5 | 1.5 at the desk |
| installation-specialist | a-busy-week | `/portal/operations/jobs/6` | 1.0 | 1.5 | 3 at the desk |
| installation-specialist | a-busy-week | `/portal/operations/customers/845` | 1.0 | 1.5 | 1.5 at the desk |
| installation-manager | a-busy-week | `/portal/operations/customers/845` | 1.0 | 1.5 | 1.5 at the desk |
| accounting-associate | a-busy-week | `/portal/finance/customers/844` | 1.0 | 1.5 | 1.5 at the desk |
| accounting-associate | a-busy-week | `/portal/finance/people/15` | 1.0 | 1.5 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/customers/844` | 1.0 | 1.5 | 1.5 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/customers/844` | 1.0 | 1.5 | 1.5 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/customers/844` | 1.0 | 1.5 | 1.5 at the desk |
| Maya | installing | `/portal/customer?tab=emails` | 1.0 | 1.4 | 2.5 at the desk, 5 on the phone |
| sales-manager | a-busy-week | `/portal/sales/waiting-too-long` | 1.0 | 1.4 | 3 at the desk |
| project-specialist | a-busy-week | `/portal/projects/customers/845?tab=installation` | 1.0 | 1.4 | 3 at the desk |
| supply-chain-specialist | a-busy-week | `/portal/operations/what-we-learned` | 1.0 | 1.4 | 3 at the desk |
| installation-specialist | a-busy-week | `/portal/operations/what-we-learned` | 1.0 | 1.4 | 3 at the desk |
| installation-specialist | a-busy-week | `/portal/operations/customers/845?tab=installation` | 1.0 | 1.4 | 3 at the desk |
| installation-manager | a-busy-week | `/portal/operations/what-we-learned` | 1.0 | 1.4 | 3 at the desk |
| installation-manager | a-busy-week | `/portal/operations/customers/845?tab=installation` | 1.0 | 1.4 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/refunds` | 1.0 | 1.4 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/what-we-learned` | 1.0 | 1.4 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/refunds` | 1.0 | 1.4 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/what-we-learned` | 1.0 | 1.4 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/what-we-learned` | 1.0 | 1.4 | 3 at the desk |
| Maya | finished | `/portal/customer/receipt/1` | 1.0 | 1.3 | 2.5 at the desk, 5 on the phone |
| Maya | needs-help | `/portal/customer/receipt/1` | 1.0 | 1.3 | 2.5 at the desk, 5 on the phone |
| Maya | needs-help | `/portal/customer/tickets/1` | 1.0 | 1.3 | 2.5 at the desk, 5 on the phone |
| Maya | ticket-solved | `/portal/customer/receipt/1` | 1.0 | 1.3 | 2.5 at the desk, 5 on the phone |
| Maya | no-more-rounds | `/portal/customer/receipt/1` | 1.0 | 1.3 | 2.5 at the desk, 5 on the phone |
| Maya | a-busy-week | `/portal/customer/receipt/1` | 1.0 | 1.3 | 2.5 at the desk, 5 on the phone |
| project-specialist | a-busy-week | `/portal/projects/my-projects` | 1.0 | 1.3 | 3 at the desk |
| supply-chain-specialist | a-busy-week | `/portal/operations/customers/849?tab=installation` | 1.0 | 1.3 | 3 at the desk |
| installation-specialist | a-busy-week | `/portal/operations/jobs` | 1.0 | 1.3 | 3 at the desk |
| installation-manager | a-busy-week | `/portal/operations/people/15` | 1.0 | 1.3 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal` | 1.0 | 1.3 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service` | 1.0 | 1.3 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/chatbot` | 1.0 | 1.3 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/tickets` | 1.0 | 1.3 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal` | 1.0 | 1.3 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service` | 1.0 | 1.3 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/chatbot` | 1.0 | 1.3 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/tickets` | 1.0 | 1.3 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal` | 1.0 | 1.3 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service` | 1.0 | 1.3 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/chatbot` | 1.0 | 1.3 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/tickets` | 1.0 | 1.3 | 3 at the desk |
| Maya | signed-and-paid | `/portal/customer?tab=emails` | 1.0 | 1.2 | 2.5 at the desk, 5 on the phone |
| Maya | signed-and-paid | `/portal/customer/receipt/1` | 1.0 | 1.2 | 2.5 at the desk, 5 on the phone |
| Maya | ordered | `/portal/customer?tab=emails` | 1.0 | 1.2 | 2.5 at the desk, 5 on the phone |
| Maya | ordered | `/portal/customer/receipt/1` | 1.0 | 1.2 | 2.5 at the desk, 5 on the phone |
| Maya | ready-to-install | `/portal/customer?tab=emails` | 1.0 | 1.2 | 2.5 at the desk, 5 on the phone |
| Maya | ready-to-install | `/portal/customer/receipt/1` | 1.0 | 1.2 | 2.5 at the desk, 5 on the phone |
| Maya | installing | `/portal/customer/receipt/1` | 1.0 | 1.2 | 2.5 at the desk, 5 on the phone |
| Maya | testing | `/portal/customer/receipt/1` | 1.0 | 1.2 | 2.5 at the desk, 5 on the phone |
| Maya | something-to-fix | `/portal/customer/receipt/1` | 1.0 | 1.2 | 2.5 at the desk, 5 on the phone |
| Maya | testing-again | `/portal/customer/receipt/1` | 1.0 | 1.2 | 2.5 at the desk, 5 on the phone |
| sales-manager | a-busy-week | `/portal` | 1.0 | 1.2 | 3 at the desk |
| sales-manager | a-busy-week | `/portal/sales` | 1.0 | 1.2 | 3 at the desk |
| project-specialist | a-busy-week | `/portal/projects/customers/845?tab=emails` | 1.0 | 1.2 | 3 at the desk |
| supply-chain-specialist | a-busy-week | `/portal/operations/customers/849?tab=emails` | 1.0 | 1.2 | 3 at the desk |
| installation-specialist | a-busy-week | `/portal/operations/customers/845?tab=emails` | 1.0 | 1.2 | 3 at the desk |
| installation-manager | a-busy-week | `/portal/operations/customers/845?tab=emails` | 1.0 | 1.2 | 3 at the desk |
| accounting-associate | a-busy-week | `/portal/finance/customers/844?tab=money` | 1.0 | 1.2 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/what-customers-say` | 1.0 | 1.2 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/customers/844?tab=money` | 1.0 | 1.2 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/what-customers-say` | 1.0 | 1.2 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/customers/844?tab=money` | 1.0 | 1.2 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/what-customers-say` | 1.0 | 1.2 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/customers/844?tab=money` | 1.0 | 1.2 | 3 at the desk |
| ceo | a-busy-week | `/portal/executive/what-customers-say` | 1.0 | 1.2 | 3 at the desk |
| sales-specialist | a-busy-week | `/portal/sales/people/15` | 1.0 | 1.1 | 3 at the desk |
| sales-specialist | a-busy-week | `/portal/sales/customers/847?tab=emails` | 1.0 | 1.1 | 3 at the desk |
| sales-manager | a-busy-week | `/portal/sales/people/15` | 1.0 | 1.1 | 3 at the desk |
| sales-manager | a-busy-week | `/portal/sales/customers/847?tab=emails` | 1.0 | 1.1 | 3 at the desk |
| project-specialist | a-busy-week | `/portal/projects/people/15` | 1.0 | 1.1 | 3 at the desk |
| supply-chain-specialist | a-busy-week | `/portal/operations/people/15` | 1.0 | 1.1 | 3 at the desk |
| installation-specialist | a-busy-week | `/portal/operations/people/15` | 1.0 | 1.1 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/people/15` | 1.0 | 1.1 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/people/15` | 1.0 | 1.1 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/people/15` | 1.0 | 1.1 | 3 at the desk |
| ceo | a-busy-week | `/portal/executive/people/15` | 1.0 | 1.1 | 3 at the desk |
| admin | a-busy-week | `/portal/security/people/15` | 1.0 | 1.1 | 3 at the desk |
| A visitor | brand-new | `/choose-password` | 1.0 | 1.0 | None |
| A visitor | brand-new | `/contact/question` | 1.0 | 1.0 | None |
| A visitor | brand-new | `/no-such-page` | 1.0 | 1.0 | None |
| Maya | brand-new | `/portal/customer` | 1.0 | 1.0 | 2.5 at the desk, 5 on the phone |
| Maya | brand-new | `/portal/customer?tab=emails` | 1.0 | 1.0 | 2.5 at the desk, 5 on the phone |
| Maya | new-request | `/portal/customer` | 1.0 | 1.0 | 2.5 at the desk, 5 on the phone |
| Maya | new-request | `/portal/customer?tab=emails` | 1.0 | 1.0 | 2.5 at the desk, 5 on the phone |
| Maya | waiting-for-photos | `/portal/customer?tab=emails` | 1.0 | 1.0 | 2.5 at the desk, 5 on the phone |
| Maya | photos-received | `/portal/customer` | 1.0 | 1.0 | 2.5 at the desk, 5 on the phone |
| Maya | photos-received | `/portal/customer?tab=emails` | 1.0 | 1.0 | 2.5 at the desk, 5 on the phone |
| Maya | quote-sent | `/portal/customer?tab=emails` | 1.0 | 1.0 | 2.5 at the desk, 5 on the phone |
| project-specialist | a-busy-week | `/portal` | 1.0 | 1.0 | 3 at the desk |
| project-specialist | a-busy-week | `/portal/projects` | 1.0 | 1.0 | 3 at the desk |
| project-specialist | a-busy-week | `/portal/projects/customers/845?tab=request` | 1.0 | 1.0 | 3 at the desk |
| project-specialist | a-busy-week | `/portal/projects/customers/845?tab=money` | 1.0 | 1.0 | 3 at the desk |
| supply-chain-specialist | a-busy-week | `/portal/operations/customers/849?tab=request` | 1.0 | 1.0 | 3 at the desk |
| supply-chain-specialist | a-busy-week | `/portal/operations/customers/849?tab=money` | 1.0 | 1.0 | 3 at the desk |
| installation-specialist | a-busy-week | `/portal` | 1.0 | 1.0 | 3 at the desk |
| installation-specialist | a-busy-week | `/portal/operations` | 1.0 | 1.0 | 3 at the desk |
| installation-specialist | a-busy-week | `/portal/operations/customers/845?tab=request` | 1.0 | 1.0 | 3 at the desk |
| installation-specialist | a-busy-week | `/portal/operations/customers/845?tab=money` | 1.0 | 1.0 | 3 at the desk |
| installation-manager | a-busy-week | `/portal` | 1.0 | 1.0 | 3 at the desk |
| installation-manager | a-busy-week | `/portal/operations` | 1.0 | 1.0 | 3 at the desk |
| installation-manager | a-busy-week | `/portal/operations/jobs` | 1.0 | 1.0 | 3 at the desk |
| installation-manager | a-busy-week | `/portal/operations/customers/845?tab=request` | 1.0 | 1.0 | 3 at the desk |
| installation-manager | a-busy-week | `/portal/operations/customers/845?tab=money` | 1.0 | 1.0 | 3 at the desk |
| accounting-associate | a-busy-week | `/portal/finance/customers/844?tab=request` | 1.0 | 1.0 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/questions` | 1.0 | 1.0 | 3 at the desk |
| customer-support-specialist | a-busy-week | `/portal/service/customers/844?tab=request` | 1.0 | 1.0 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/questions` | 1.0 | 1.0 | 3 at the desk |
| customer-support-manager | a-busy-week | `/portal/service/customers/844?tab=request` | 1.0 | 1.0 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/questions` | 1.0 | 1.0 | 3 at the desk |
| customer-experience-specialist | a-busy-week | `/portal/service/customers/844?tab=request` | 1.0 | 1.0 | 3 at the desk |
| admin | a-busy-week | `/portal/security/demo` | 1.0 | 1.0 | 3 at the desk |
