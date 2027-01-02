/**
 * The agreement as it is saved: plain text. A line in capital letters is a heading, and every other
 * line is a sentence of its own. Nothing in the text is ever treated as code.
 */
export function AgreementText({ text, level = 4 }: { text: string; level?: 3 | 4 }) {
  const Heading = level === 3 ? 'h3' : 'h4';
  return (
    <div className="agreement-text">
      {text
        .split('\n')
        .map((line) => line.trim())
        .filter((line) => line !== '')
        .map((line, index) =>
          isHeading(line) ? <Heading key={index}>{inWords(line)}</Heading> : <p key={index}>{line}</p>,
        )}
    </div>
  );
}

function isHeading(line: string): boolean {
  return /[A-Z]/.test(line) && line === line.toUpperCase() && line.length <= 80;
}

/** "WHAT YOU GET" is shown as "What you get": capital letters only are hard to read. */
function inWords(line: string): string {
  return line.charAt(0) + line.slice(1).toLowerCase().replace(/\bhomeification\b/g, 'Homeification');
}
