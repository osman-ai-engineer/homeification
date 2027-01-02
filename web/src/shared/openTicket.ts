/** A ticket is open until whoever asked says it is solved, or it is closed because they never wrote back. */
export function isOpen(ticket: { status: string }): boolean {
  return ticket.status === 'New' || ticket.status === 'Answered';
}
