import kitchenOutlet from './sample-photos/kitchen-outlet.png';
import livingRoomLight from './sample-photos/living-room-light.png';
import storageRoomOutlet from './sample-photos/storage-room-outlet.png';
/** Maya's made-up details, from the customer's journey. A visitor follows the journey as her. */
export const MAYA = {
  firstName: 'Maya',
  lastName: 'Okafor',
  phone: '717-555-0101',
  email: 'maya.okafor@example.com',
  zipCode: '17011',
};

/** Maya's answers on the first call, from the customer's journey. A class fills them in with one button. */
export const MAYAS_ANSWERS = {
  ownsOrRents: 'Owns',
  address: '123 Example Street, 17011',
  ownWords: 'Switch everything on and off from a phone app, with smart plugs in the outlets she has',
  whatElse: 'Lights that go off by themselves when nobody is in the room',
  plugsOff: 'The iron, the TV and the lamps',
  neverOff: 'The fridge and the Wi-Fi router',
  kind: 'A single-family home with four bedrooms and two bathrooms',
  roomsInside: [
    'Bedroom 1',
    'Bedroom 2',
    'Bedroom 3',
    'Bedroom 4',
    'Bathroom 1',
    'Bathroom 2',
    'Living room',
    'Kitchen',
    'Pantry',
    'Finished basement',
    'Storage room',
    'Attached garage',
  ],
  outside: ['Front yard', 'Backyard'],
  counts: 'Maya will count them, inside and outside',
  firstCheck: 'Customer',
  heardFrom: 'Billboard',
  wants: [
    { what: 'Switch things on and off from her phone', howToTry: 'Turn each plug and light on and off in the app' },
    { what: 'Lights off when nobody is in the room', howToTry: 'Leave each room, and wait ten minutes' },
    {
      what: 'The iron, the TV and the lamps go off by themselves',
      howToTry: 'Leave the iron on in an empty room, and press Goodnight for the rest',
    },
    { what: 'The fridge and the Wi-Fi router never go off', howToTry: 'Press Goodnight, and check them' },
  ],
};

/** Maya's list, from Thursday night's round: 50 outlets (45 inside and 5 outside), 40 lights, 22 things to control. */
export const MAYAS_ROOMS = [
  { name: 'Bedroom 1', outside: false, outlets: 5, lights: 4, pluggedIn: 'TV, two lamps, iron', toControl: 'TV, left lamp, right lamp, iron' },
  { name: 'Bedroom 2', outside: false, outlets: 4, lights: 3, pluggedIn: 'Lamp, fan', toControl: 'Lamp, fan' },
  { name: 'Bedroom 3', outside: false, outlets: 4, lights: 3, pluggedIn: 'Lamp, fan', toControl: 'Lamp, fan' },
  { name: 'Bedroom 4', outside: false, outlets: 4, lights: 3, pluggedIn: 'Lamp', toControl: 'Lamp' },
  { name: 'Bathroom 1', outside: false, outlets: 2, lights: 3, pluggedIn: '', toControl: '' },
  { name: 'Bathroom 2', outside: false, outlets: 2, lights: 3, pluggedIn: '', toControl: '' },
  { name: 'Living room', outside: false, outlets: 6, lights: 5, pluggedIn: 'TV, two lamps, Wi-Fi router', toControl: 'TV, left lamp, right lamp' },
  { name: 'Kitchen', outside: false, outlets: 6, lights: 5, pluggedIn: 'Fridge, coffee machine, radio', toControl: 'Coffee machine, radio' },
  { name: 'Pantry', outside: false, outlets: 1, lights: 1, pluggedIn: '', toControl: '' },
  { name: 'Finished basement', outside: false, outlets: 6, lights: 5, pluggedIn: 'TV, two lamps, heater, washer', toControl: 'TV, left lamp, right lamp, heater' },
  { name: 'Storage room', outside: false, outlets: 2, lights: 1, pluggedIn: '', toControl: '' },
  { name: 'Attached garage', outside: false, outlets: 3, lights: 2, pluggedIn: 'Tools, charger', toControl: 'Tools, charger' },
  { name: 'Front yard', outside: true, outlets: 2, lights: 1, pluggedIn: 'String lights', toControl: 'String lights' },
  { name: 'Backyard', outside: true, outlets: 3, lights: 1, pluggedIn: 'Fountain', toControl: 'Fountain' },
];

/** The photos Maya sends with her list, the same three as in `database/seed/maya-rooms.json`. */
export const MAYAS_PHOTOS = [
  { fileName: 'kitchen-outlet.png', kind: 'Outlet', room: 'Kitchen', address: kitchenOutlet },
  { fileName: 'storage-room-outlet.png', kind: 'Outlet', room: 'Storage room', address: storageRoomOutlet },
  { fileName: 'living-room-light.png', kind: 'Light socket', room: 'Living room', address: livingRoomLight },
] as const;

/** The supplier's bill for Maya's order, in dollars. The journey names no amount, so the demo's own made-up one is used. */
export const MAYAS_SUPPLIER_BILL = '1400';
