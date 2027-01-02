-- The admin can now be a "Try as" button too (HOMEIFICATION_DEMO_ADMIN_BUTTON). Only the table's
-- description changes: it said the admin is never here.
comment on table demo_accounts is 'Security: an account the sign-in page shows as a "Try as" button. The admin account is here only while HOMEIFICATION_DEMO_ADMIN_BUTTON is on.';
