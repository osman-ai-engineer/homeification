// The picture of one of our people. It is always a drawing, made from three numbers saved with the
// person. Homeification is fictional, so no real photo of anyone is ever shown.

const SKIN = ['#f6d3b3', '#eab98f', '#c98f62', '#9a6238', '#6f4424'];
const HAIR = ['#2b1d16', '#5a3a22', '#8c5a2b', '#c9a15a', '#7d7d86', '#b0462c'];
const SHIRT = ['#1f5f5b', '#2d4f8a', '#7a3e62', '#8a5a1e', '#3f6b3a', '#59476e'];

function numbers(avatar: string | null): [number, number, number] {
  const found = /^(\d+):(\d+):(\d+)$/.exec(avatar ?? '');
  return found ? [Number(found[1]), Number(found[2]), Number(found[3])] : [0, 0, 0];
}

/** A drawn picture of a person. `name` is read to screen readers, with the word "drawing". */
export function Avatar({ avatar, name, size = 56 }: { avatar: string | null; name: string; size?: number }) {
  const [a, b, c] = numbers(avatar);
  const skin = SKIN[a % SKIN.length];
  const hair = HAIR[b % HAIR.length];
  const shirt = SHIRT[c % SHIRT.length];
  const longHair = (a + b) % 2 === 1;
  return (
    <svg
      className="avatar"
      width={size}
      height={size}
      viewBox="0 0 64 64"
      role="img"
      aria-label={`A drawing of ${name}`}
    >
      <circle cx="32" cy="32" r="32" fill="#eef3f1" />
      {longHair && <path d="M14 30c0-13 8-20 18-20s18 7 18 20v16H14z" fill={hair} />}
      <path d="M10 64c2-13 11-18 22-18s20 5 22 18z" fill={shirt} />
      <rect x="27" y="38" width="10" height="10" rx="4" fill={skin} />
      <circle cx="32" cy="28" r="13" fill={skin} />
      <path d={longHair ? 'M18 28c0-11 6-17 14-17s14 6 14 17c-5-6-11-9-14-9s-9 3-14 9z' : 'M19 25c0-9 6-14 13-14s13 5 13 14c-4-4-8-6-13-6s-9 2-13 6z'} fill={hair} />
      <circle cx="27" cy="29" r="1.6" fill="#2a2a2a" />
      <circle cx="37" cy="29" r="1.6" fill="#2a2a2a" />
      <path d="M27 34c3 3 7 3 10 0" fill="none" stroke="#2a2a2a" strokeWidth="1.6" strokeLinecap="round" />
    </svg>
  );
}

/** A person with their drawn picture, their name and their role. */
export function PersonCard({ person }: { person: { name: string; role: string; avatar: string | null } }) {
  return (
    <div className="person">
      <Avatar avatar={person.avatar} name={person.name} />
      <div>
        <strong>{person.name}</strong>
        <br />
        <span className="quiet">{person.role}</span>
      </div>
    </div>
  );
}
