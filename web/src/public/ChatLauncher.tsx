import { useEffect, useRef, useState } from 'react';
import { Chatbot } from './Chatbot';

/**
 * The "Make my home smart" button in the corner of the public pages. It opens the chatbot in a small
 * window over the page. The page behind stays usable, Escape closes the window, and the keyboard
 * goes back to the button it came from.
 */
export function ChatLauncher() {
  const [open, setOpen] = useState(false);
  const chatWindow = useRef<HTMLDivElement>(null);
  const opener = useRef<HTMLButtonElement>(null);
  const wasOpen = useRef(false);

  useEffect(() => {
    if (open) chatWindow.current?.focus();
    else if (wasOpen.current) opener.current?.focus();
    wasOpen.current = open;
  }, [open]);

  return (
    <>
      <button
        type="button"
        className="chat-launcher"
        ref={opener}
        hidden={open}
        aria-haspopup="dialog"
        onClick={() => setOpen(true)}
      >
        Make my home smart
      </button>
      {open && (
        <div
          className="chat-window"
          role="dialog"
          aria-label="Make my home smart"
          tabIndex={-1}
          ref={chatWindow}
          onKeyDown={(event) => {
            if (event.key === 'Escape') setOpen(false);
          }}
        >
          <button type="button" className="chat-close" onClick={() => setOpen(false)}>
            Close
          </button>
          <Chatbot />
        </div>
      )}
    </>
  );
}
