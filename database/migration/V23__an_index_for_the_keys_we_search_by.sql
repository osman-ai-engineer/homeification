-- PostgreSQL makes no index for a column that points to another table. These are the ones that a
-- page searches by, or that are checked when a room is deleted. They grow with every customer.
create index tickets_request on tickets (request_id);
create index calls_ticket on calls (ticket_id);
create index fixes_ticket on fixes (ticket_id);
create index refund_requests_ticket on refund_requests (ticket_id);

create index requests_home on requests (home_id);
create index visits_request on visits (request_id);
create index emails_request on emails (request_id);

create index photos_room on photos (room_id);
create index pieces_room on pieces (room_id);
create index extras_room on extras (room_id);
