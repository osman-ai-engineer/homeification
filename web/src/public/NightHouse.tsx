import { memo } from 'react';
import type { DeviceKey, Light, RoomKey, Scene, Walker } from './night-story';

type Box = { name: string; x: number; y: number; w: number; h: number; labelX?: number };

const ROOMS: Record<RoomKey, Box> = {
  primaryBath: { name: 'Bathroom', x: 55, y: 110, w: 80, h: 95 },
  primary: { name: 'Bedroom 1', x: 143, y: 110, w: 151, h: 95 },
  bedroom2: { name: 'Bedroom 2', x: 346, y: 110, w: 132, h: 95 },
  bedroom3: { name: 'Bedroom 3', x: 486, y: 110, w: 132, h: 95 },
  bedroom4: { name: 'Bedroom 4', x: 626, y: 110, w: 132, h: 95 },
  sharedBath: { name: 'Bathroom', x: 766, y: 110, w: 79, h: 95 },
  living: { name: 'Living room', x: 55, y: 215, w: 239, h: 110 },
  dining: { name: 'Dining', x: 346, y: 215, w: 184, h: 110, labelX: 388 },
  kitchen: { name: 'Kitchen', x: 530, y: 215, w: 227, h: 110, labelX: 600 },
  powder: { name: 'Powder room', x: 765, y: 215, w: 80, h: 110 },
  basement: { name: 'Basement', x: 346, y: 342, w: 411, h: 100 },
  basementBath: { name: 'Bathroom', x: 765, y: 342, w: 80, h: 100 },
};
const ROOM_KEYS = Object.keys(ROOMS) as RoomKey[];

const SKIN = '#a86b45';
const MAYAS_HAIR = '#3b2418';
const DARK_HAIR = '#1d130d';
const SHADOW = '#08232a';
const KIDS = [
  { room: 'bedroom2', bed: 362, blanket: '#e4572e' },
  { room: 'bedroom3', bed: 502, blanket: '#7b5ea7' },
  { room: 'bedroom4', bed: 642, blanket: '#2e86ab' },
] as const;

/** A lamp shade standing on y. The same shape is drawn dark, lit, and glowing. */
const shade = (x: number, y: number) => `M${x - 11} ${y - 36}h22l-5-15h-12Z`;

type Colors = { back: string; ceiling: string; floor: string; left: string; right: string };
const DARK: Colors = { back: '#0b2b33', ceiling: '#0d323b', floor: '#07212a', left: '#092630', right: '#08232c' };
const LIT: Colors = { back: 'url(#night-light)', ceiling: '#e9b44c', floor: '#a86f1e', left: '#dba33a', right: '#c98f2a' };

/** A room is a small open box: back wall, ceiling, floor and two sides. Dining and kitchen share one open space. */
function RoomBox({ room, colors }: { room: RoomKey; colors: Colors }) {
  const { x, y, w, h } = ROOMS[room];
  const left = x + (room === 'kitchen' ? 0 : 10);
  const right = x + w - (room === 'dining' ? 0 : 10);
  const top = y + 8;
  const floor = y + h - 16;
  return (
    <>
      <path fill={colors.ceiling} d={`M${x} ${y}H${x + w}L${right} ${top}H${left}Z`} />
      <path fill={colors.floor} d={`M${x} ${y + h}H${x + w}L${right} ${floor}H${left}Z`} />
      <path fill={colors.left} d={`M${x} ${y}L${left} ${top}V${floor}L${x} ${y + h}Z`} />
      <path fill={colors.right} d={`M${x + w} ${y}L${right} ${top}V${floor}L${x + w} ${y + h}Z`} />
      <path fill={colors.back} d={`M${left} ${top}H${right}V${floor}H${left}Z`} />
    </>
  );
}

const Room = memo(function Room({ room, light }: { room: RoomKey; light: Light }) {
  return (
    <g className={light === 'room' ? 'night-room night-room-on' : 'night-room'}>
      <RoomBox room={room} colors={DARK} />
      <g className="night-room-light">
        <RoomBox room={room} colors={LIT} />
      </g>
    </g>
  );
});

const Bed = ({ x, w }: { x: number; w: number }) => (
  <path d={`M${x} 168h6v12h2v-7h18v7h${w - 26}v22h-6v-8h${12 - w}v8h-6Z`} />
);
const FloorLamp = ({ x, y }: { x: number; y: number }) => (
  <>
    <rect x={x - 1.5} y={y - 38} width="3" height="38" />
    <path d={shade(x, y)} />
  </>
);
const CeilingLamp = ({ x }: { x: number }) => <path d={`M${x - 1} 222h2v19h4l6 12h-22l6-12h4Z`} />;
const Bathroom = ({ x, y }: { x: number; y: number }) => (
  <>
    <path d={`M${x + 10} ${y - 32}h8v14h18q0 11-9 12v6h-9v-12h-8Z`} />
    <path d={`M${x + 44} ${y - 28}h24v6h-9v22h-6v-22h-9Z`} />
    <rect x={x + 48} y={y - 60} width="16" height="22" rx="8" />
  </>
);
const Sofa = ({ x, y, w }: { x: number; y: number; w: number }) => (
  <>
    <rect x={x} y={y - 30} width={w} height="24" rx="8" />
    <rect x={x - 6} y={y - 38} width="14" height="34" rx="6" />
    <rect x={x + w - 8} y={y - 38} width="14" height="34" rx="6" />
  </>
);
const Tv = ({ x, y, w }: { x: number; y: number; w: number }) => (
  <>
    <rect x={x} y={y - 52} width={w} height="30" rx="3" />
    <rect x={x + w / 2 - 3} y={y - 22} width="6" height="8" rx="3" />
    <rect x={x - 4} y={y - 14} width={w + 8} height="14" rx="3" />
  </>
);

/** Everything that never changes: the ground, the walls, the stairs and the furniture. */
const Shell = memo(function Shell() {
  return (
    <>
      <rect x="10" y="331" width="880" height="140" fill="#03100f" />
      <path d="M10 331H890" stroke="#1c4a3a" strokeWidth="3" />
      <rect x="690" y="34" width="38" height="56" fill="#0a2830" />
      <path d="M22 106 450 16 878 106Z" fill="#0a2830" stroke="#12414b" strokeWidth="5" strokeLinejoin="round" />
      <rect x="47" y="102" width="806" height="229" fill="#12414b" />
      <rect x="291" y="331" width="562" height="119" fill="#12414b" />
    </>
  );
});

function steps(from: number, to: number, count: number) {
  const height = (to - from) / count;
  return Array.from({ length: count }, (_, i) => (
    <rect key={i} x="299" y={from + i * height} width="42" height={height * 0.55} fill={i % 2 ? '#3a6974' : '#3f707b'} />
  ));
}

const Stairs = memo(function Stairs() {
  return (
    <>
      <rect x="299" y="110" width="42" height="32" fill="#0a2830" />
      <rect x="299" y="142" width="42" height="300" fill="#17414b" />
      {steps(142, 205, 5)}
      {steps(215, 325, 9)}
      {steps(335, 442, 9)}
      <rect x="299" y="205" width="42" height="10" fill="#5b8b95" />
      <rect x="299" y="325" width="42" height="10" fill="#5b8b95" />
    </>
  );
});

const Furniture = memo(function Furniture() {
  return (
    <g fill={SHADOW}>
      <Bathroom x={55} y={202} />
      <Bed x={158} w={84} />
      <FloorLamp x={268} y={202} />
      {KIDS.map(({ bed }) => (
        <g key={bed}>
          <Bed x={bed} w={70} />
          <FloorLamp x={bed + 92} y={202} />
        </g>
      ))}
      <Bathroom x={766} y={202} />

      <Sofa x={120} y={322} w={82} />
      <Tv x={228} y={322} w={44} />
      <FloorLamp x={82} y={322} />

      {/* Dining: a table and two chairs */}
      <CeilingLamp x={438} />
      <path d="M388 286h100v6h-8v30h-5v-30h-74v30h-5v-30h-8Z" />
      <path d="M366 275h5v21h13v5h-13v21h-5Z" />
      <path d="M510 275h-5v21h-13v5h13v21h5Z" />

      {/* Kitchen: the fridge, the counter, a cabinet and the coffee machine */}
      <CeilingLamp x={650} />
      <rect x="552" y="246" width="34" height="76" rx="3" />
      <rect x="598" y="289" width="138" height="33" rx="3" />
      <rect x="682" y="244" width="48" height="24" rx="3" />
      <rect x="612" y="268" width="17" height="21" rx="3" />
      <Bathroom x={765} y={322} />

      <Sofa x={420} y={439} w={96} />
      <Tv x={560} y={439} w={60} />
      <FloorLamp x={380} y={439} />
      <path d="M652 407h88v8h-7v24h-7v-24h-59v24h-7v-24h-8Z" />
      <rect x="684" y="397" width="28" height="10" rx="3" />
      <Bathroom x={765} y={439} />
    </g>
  );
});

const DEVICES: Record<DeviceKey, React.ReactNode> = {
  livingTv: <rect x="231" y="273" width="38" height="24" fill="#8fd3ff" />,
  coffee: <circle cx="620" cy="274" r="3.4" fill="#ff5a3c" />,
  basementTv: <rect x="563" y="390" width="54" height="24" fill="#8fd3ff" />,
  console: <circle cx="705" cy="402" r="3.4" fill="#ff5a3c" />,
};
const DEVICE_KEYS = Object.keys(DEVICES) as DeviceKey[];

const Fade = ({ on, children, className = '' }: { on: boolean | number; children: React.ReactNode; className?: string }) => (
  <g className={`night-fade ${className}`} style={{ opacity: Number(on) }}>
    {children}
  </g>
);

/** The soft light of a small lamp, and the bed that shows in it. */
const KidsLamp = memo(function KidsLamp({ on, x, bed }: { on: boolean; x: number; bed: number }) {
  return (
    <Fade on={on}>
      <clipPath id={`night-lamp-${x}`}>
        <rect x={x} y="110" width="132" height="95" />
      </clipPath>
      <circle cx={x + 108} cy="161" r="40" fill="url(#night-lamp)" clipPath={`url(#night-lamp-${x})`} />
      <g fill="#3f5f63">
        <Bed x={bed} w={70} />
      </g>
      <rect x={x + 23} y="172" width="21" height="10" rx="4" fill="#dfe8e6" />
      <rect x={x + 106.5} y="166" width="3" height="36" fill="#6f6241" />
      <path d={shade(x + 108, 202)} fill="#d9b876" />
    </Fade>
  );
});

const PrimaryLamp = memo(function PrimaryLamp({ on }: { on: boolean }) {
  return (
    <Fade on={on}>
      <clipPath id="night-lamp-primary">
        <rect x="143" y="110" width="151" height="95" />
      </clipPath>
      <g clipPath="url(#night-lamp-primary)" fill="url(#night-lamp)">
        <circle cx="268" cy="161" r="62" />
        <circle cx="268" cy="161" r="40" />
      </g>
      <rect x="266.5" y="166" width="3" height="36" fill="#8a7340" />
      <path d={shade(268, 202)} fill="#ffe3a3" />
    </Fade>
  );
});

const LAMPS: Partial<Record<RoomKey, [x: number, y: number]>> = {
  primary: [268, 202], bedroom2: [454, 202], bedroom3: [594, 202], bedroom4: [734, 202], living: [82, 322], basement: [380, 439],
};
const isBedroom = (room: RoomKey) => room === 'primary' || room.startsWith('bedroom');

/** Somebody lying in a bed at x: hair, face and blanket. */
function Asleep({ x, w, blanket, hair }: { x: number; w: number; blanket: string; hair: string }) {
  return (
    <>
      <circle cx={x + 17} cy="171" r="6.5" fill={hair} />
      <circle cx={x + 18} cy="172.5" r="5" fill={SKIN} />
      <path d={`M${x + 25} 181q4-11 16-10l${w - 50} 2q8 2 8 14h${26 - w}Z`} fill={blanket} />
    </>
  );
}

const place = ({ x, y, face }: Walker) => `translate(${x} ${y}) scale(${face} 1)`;
const Legs = ({ stride, color, width }: { stride: number; color: string; width: number }) => (
  <path d={`M-4-18 ${-stride} 0M4-18 ${stride} 0`} stroke={color} strokeWidth={width} strokeLinecap="round" />
);

function Maya({ at, phone }: { at: Walker; phone: boolean }) {
  return (
    <g transform={place(at)} data-person="maya">
      <circle cx="0" cy="-54" r="8.5" fill={MAYAS_HAIR} />
      <path d="M-9-50q9-16 18 0v14h-18Z" fill={MAYAS_HAIR} />
      <circle cx="3.2" cy="-53" r="6" fill={SKIN} />
      <circle cx="9.2" cy="-52" r="1.6" fill={SKIN} />
      <circle cx="5.6" cy="-54.5" r="1" fill={DARK_HAIR} />
      <path d="M-8-43q8-5 16 0l4 26h-24Z" fill="#1f8a8f" />
      <Legs stride={at.stride} color="#0a2830" width={5} />
      <Fade on={phone}>
        <path d="M6-36 17-42" stroke={SKIN} strokeWidth="4" strokeLinecap="round" />
        <rect x="14" y="-54" width="9" height="15" rx="2" fill="#fff" />
      </Fade>
    </g>
  );
}

function Husband({ stride }: { stride: number }) {
  return (
    <>
      <path d="M-9-44q9-5 18 0l2 24h-22Z" fill="#f1ece0" />
      <circle cx="0" cy="-55" r="8" fill={SKIN} />
      <circle cx="8.4" cy="-53.5" r="1.7" fill={SKIN} />
      <circle cx="4.2" cy="-55.5" r="1" fill={DARK_HAIR} />
      <path d="M-5-49q-5-4-4-9a9 9 0 0 1 16-3q-5 1-9 1-2 6-3 11Z" fill={DARK_HAIR} />
      <Legs stride={stride} color="#1c3f5c" width={6} />
    </>
  );
}

function Child({ at, shirt }: { at: Walker; shirt: string }) {
  return (
    <g transform={place(at)}>
      <circle cx="0" cy="-34" r="7.5" fill={MAYAS_HAIR} />
      <circle cx="2.8" cy="-33" r="5.5" fill={SKIN} />
      <circle cx="8.2" cy="-32" r="1.4" fill={SKIN} />
      <circle cx="5" cy="-34" r=".9" fill={DARK_HAIR} />
      <path d="M-7-26q7-4 14 0l2 15h-18Z" fill={shirt} />
      <path d="M-4-11-5 0M4-11 5 0" stroke="#0a2830" strokeWidth="4" strokeLinecap="round" />
    </g>
  );
}

/** How far a movement is, from 0 to 1, between two moments. */
const between = (now: number, from: number, to: number) => Math.min(1, Math.max(0, (now - from) / (to - from)));

/**
 * A smart outlet goes onto the outlet that is already there. It is an outlet itself:
 * the device's own plug then goes into it, and its light comes on.
 */
function OutletCloseUp({ seconds }: { seconds: number }) {
  const outletLeft = Math.pow(1 - between(seconds, 0.3, 1), 3);
  const plugLeft = Math.pow(1 - between(seconds, 1.2, 1.9), 3);
  return (
    <g transform="translate(50 -28)">
      <clipPath id="night-outlet">
        <circle cx="400" cy="262" r="119" />
      </clipPath>
      <circle cx="400" cy="262" r="122" fill="#fdf4e0" stroke="#f5b83d" strokeWidth="6" />
      <g clipPath="url(#night-outlet)">
        <rect x="352" y="196" width="78" height="126" rx="9" fill="#fff" stroke="#b9b29f" strokeWidth="3" />
        <path d="M376 220h5v15h-5ZM400 220h5v15h-5ZM376 276h5v15h-5ZM400 276h5v15h-5Z" fill="#4a4a44" />
        <circle cx="391" cy="245" r="4" fill="#4a4a44" />
        <circle cx="391" cy="301" r="4" fill="#4a4a44" />
        <g transform={`translate(${outletLeft * 95} ${outletLeft * 30})`}>
          <rect x="355" y="256" width="72" height="62" rx="12" fill="#e6f5f2" stroke="#1f8a8f" strokeWidth="4" />
          <path d="M376 270h5v15h-5ZM400 270h5v15h-5Z" fill="#0e3b43" />
          <circle cx="391" cy="297" r="4" fill="#0e3b43" />
          <circle cx="416" cy="307" r="4" fill={seconds > 2 ? '#2fbf71' : '#b9c9c6'} />
        </g>
        <g transform={`translate(${plugLeft * 80} ${plugLeft * 100})`} opacity={seconds > 1.2 ? 1 : 0}>
          <path d="M391 284q26 50 100 130" fill="none" stroke="#2b2b28" strokeWidth="7" strokeLinecap="round" />
          <rect x="371" y="265" width="40" height="36" rx="11" fill="#2b2b28" />
        </g>
      </g>
    </g>
  );
}

/** The old bulb comes out, a smart one goes in, and its sensor sees somebody leave. */
function BulbCloseUp({ seconds }: { seconds: number }) {
  const out = between(seconds, 0.7, 1.2);
  const into = between(seconds, 1.2, 1.8);
  const leaving = between(seconds, 3.2, 4);
  const dark = (seconds > 1.1 && seconds < 1.8) || seconds > 4.15;
  return (
    <>
      <clipPath id="night-bulb">
        <circle cx="450" cy="250" r="137" />
      </clipPath>
      <circle cx="450" cy="250" r="140" fill="#fdf4e0" stroke="#f5b83d" strokeWidth="6" />
      <g clipPath="url(#night-bulb)">
        <rect x="310" y="110" width="280" height="280" fill="#0b2b33" />
        <circle cx="450" cy="205" r="150" fill="url(#night-light)" opacity={dark ? 0 : 1} />
        <rect x="310" y="348" width="280" height="50" fill="#5a3f17" />
        <path d="M447 108h6v40h13v18h-32v-18h13Z" fill="#0e3b43" />
        <g transform={`translate(${-150 * out} ${60 * out})`} opacity={1 - out}>
          <rect x="440" y="166" width="20" height="13" fill="#8d8d85" />
          <circle cx="450" cy="199" r="24" fill="#fff3c4" stroke="#b99a45" strokeWidth="2" />
          <path d="M443 200l4-9 3 9 3-9 4 9" fill="none" stroke="#b5651d" strokeWidth="2" />
        </g>
        <g transform={`translate(0 ${90 * (1 - into)})`} opacity={into}>
          <rect x="436" y="166" width="28" height="20" rx="4" fill="#1f8a8f" />
          <path d="M430 186h40q8 42-20 44-28-2-20-44Z" fill={dark ? '#9fb4b7' : '#fff6d8'} stroke="#1f8a8f" strokeWidth="2" />
        </g>
        <g opacity={between(seconds, 1.8, 2.1)}>
          <rect x="528" y="196" width="22" height="32" rx="8" fill="#fff" stroke="#0e3b43" strokeWidth="2.5" />
          <circle cx="539" cy="212" r="5" fill={dark ? '#c2ccc9' : '#2fbf71'} />
          <path
            d="M518 202q-8 10 0 20M507 195q-13 17 0 34M496 188q-18 24 0 48"
            fill="none"
            stroke="#1d6b43"
            strokeWidth="3.5"
            strokeLinecap="round"
            opacity={seconds > 2.1 && seconds < 4.15 ? 0.35 + 0.65 * Math.abs(Math.sin(seconds * 4)) : 0}
          />
        </g>
        <g transform={`translate(${395 - 150 * leaving} 352) scale(-1.45 1.45)`}>
          <Husband stride={leaving > 0 && leaving < 1 ? Math.sin(seconds * 14) * 7 : 4} />
        </g>
      </g>
    </>
  );
}

const Phone = ({ lights, devices, pressed }: { lights: number; devices: number; pressed: boolean }) => (
  <g textAnchor="middle" className="night-display">
    <circle cx="590" cy="262" r="140" fill="#fdf4e0" stroke="#f5b83d" strokeWidth="6" />
    <rect x="528" y="146" width="124" height="232" rx="20" fill="#0a2830" />
    <rect x="536" y="156" width="108" height="212" rx="13" fill="#fff" />
    <text x="590" y="184" fontSize="16" fill="#0e3b43">Your home</text>
    <text x="590" y="209" fontSize="14" fill="#3d646b">{lights} lights on</text>
    <text x="590" y="229" fontSize="14" fill="#3d646b">{devices} devices on</text>
    <circle cx="590" cy="298" r={pressed ? 37 : 44} fill="#f5b83d" />
    <text x="590" y="308" fontSize="29" fill="#061a1f">Off</text>
  </g>
);

const Ring = ({ x, y, r }: { x: number; y: number; r: number }) => (
  <circle cx={x} cy={y} r={r} fill="none" stroke="#f5b83d" strokeWidth="2.5" />
);
const Pill = ({ x, y, w, children }: { x: number; y: number; w: number; children: string }) => (
  <>
    <rect x={x - w / 2} y={y - 12} width={w} height="24" rx="12" fill="#f5b83d" />
    <text x={x} y={y + 5} fontSize="14" fill="#061a1f">{children}</text>
  </>
);

/**
 * The house, cut open so every room shows, at one moment of the story.
 * The picture is decoration: the words beside it tell the same story.
 */
export function NightHouse({ scene }: { scene: Scene }) {
  const { lights, devices } = scene;
  return (
    <svg className="night-house" viewBox="10 8 880 452" aria-hidden="true" focusable="false">
      <defs>
        <radialGradient id="night-light" cx="50%" cy="38%" r="75%">
          <stop offset="0%" stopColor="#fff1c9" />
          <stop offset="45%" stopColor="#f9c95e" />
          <stop offset="100%" stopColor="#d99b28" />
        </radialGradient>
        <radialGradient id="night-lamp">
          <stop offset="0" stopColor="#f3c06a" stopOpacity=".42" />
          <stop offset=".35" stopColor="#e0a64a" stopOpacity=".16" />
          <stop offset="1" stopColor="#f5b83d" stopOpacity="0" />
        </radialGradient>
      </defs>

      <Shell />
      {ROOM_KEYS.map((room) => (
        <Room key={room} room={room} light={lights[room]} />
      ))}
      <Stairs />
      <Furniture />
      {DEVICE_KEYS.map((device) => (
        <Fade key={device} on={devices[device]}>{DEVICES[device]}</Fade>
      ))}

      {/* The fridge and the Wi-Fi never go off. */}
      <circle cx="575" cy="258" r="2.6" fill="#7dffb2" />
      <circle cx="280" cy="303" r="2.6" fill="#7dffb2" />

      {KIDS.map(({ room, bed }) => (
        <KidsLamp key={room} on={lights[room] === 'lamp'} x={ROOMS[room].x} bed={bed} />
      ))}
      <PrimaryLamp on={lights.primary === 'lamp'} />
      {ROOM_KEYS.map((room) => {
        const lamp = LAMPS[room];
        if (!lamp) return null;
        const on = lights[room] === 'room' && !(scene.lampsRestUntilTap && isBedroom(room));
        return (
          <Fade key={room} on={on}>
            <path d={shade(...lamp)} fill="#fff6d8" stroke="#8a5a00" strokeWidth="1.5" />
          </Fade>
        );
      })}

      <g className="night-labels" textAnchor="middle">
        <text x="320" y="132">Stairs</text>
        {ROOM_KEYS.map((room) => {
          const { name, x, y, w, labelX } = ROOMS[room];
          return (
            <text key={room} x={labelX ?? x + w / 2} y={y + 22} className={lights[room] === 'room' ? 'night-label-lit' : undefined}>
              {name}
            </text>
          );
        })}
      </g>

      {KIDS.map(({ bed, blanket }, index) => (
        <Fade key={bed} on={scene.kids[index] === null}>
          <Asleep x={bed} w={70} blanket={blanket} hair={MAYAS_HAIR} />
        </Fade>
      ))}
      <Fade on={scene.husband === null}>
        <g transform="translate(2 -8)">
          <Asleep x={158} w={84} blanket="#d8d2c2" hair={DARK_HAIR} />
        </g>
      </Fade>
      <Fade on={scene.maya === null}>
        <g fill="#31545a">
          <Bed x={158} w={84} />
        </g>
        <rect x="165" y="172" width="21" height="10" rx="4" fill="#b9c9ca" />
        <Asleep x={158} w={84} blanket="#1f8a8f" hair={MAYAS_HAIR} />
      </Fade>

      <Fade on={{ none: 0, faint: 0.25, on: 1 }[scene.sensors]}>
        {ROOM_KEYS.map((room) => (
          <circle key={room} cx={ROOMS[room].x + ROOMS[room].w - 7} cy={ROOMS[room].y + 6} r="2.6" fill="#7dffb2" />
        ))}
      </Fade>

      {scene.kids.map((at, index) => at && <Child key={index} at={at} shirt={KIDS[index].blanket} />)}
      {scene.husband && (
        <g transform={place(scene.husband)} data-person="husband">
          <Husband stride={scene.husband.stride} />
        </g>
      )}
      {scene.maya && <Maya at={scene.maya} phone={scene.mayaHoldsPhone} />}

      <Fade on={scene.saysOff} className="night-display">
        <path d="M216 34h76a12 12 0 0 1 12 12v24a12 12 0 0 1-12 12h-22l-8 18-6-18h-40a12 12 0 0 1-12-12v-24a12 12 0 0 1 12-12Z" fill="#fff" />
        <text x="254" y="68" textAnchor="middle" fontSize="27" fill="#0e3b43">Off.</text>
      </Fade>

      {scene.outlet !== null && <OutletCloseUp seconds={scene.outlet} />}
      {scene.bulb !== null && <BulbCloseUp seconds={scene.bulb} />}

      <Fade on={scene.staysOn}>
        {KIDS.map(({ bed }) => <Ring key={bed} x={bed + 92} y={159} r={19} />)}
        <Ring x={575} y={258} r={10} />
        <Ring x={280} y={303} r={10} />
        <g className="night-display night-pills" textAnchor="middle">
          <Pill x={552} y={210} w={100}>Kids’ lamps</Pill>
          <Pill x={575} y={285} w={66}>Fridge</Pill>
          <Pill x={235} y={303} w={62}>Wi-Fi</Pill>
        </g>
      </Fade>

      {scene.phone && <Phone {...scene.phone} />}
    </svg>
  );
}
