import { END, ROUND, sceneAt } from './night-story';

const everyMoment = Array.from({ length: END * 10 }, (_, i) => i / 10);
const lit = (t: number) => Object.values(sceneAt(t).lights).filter((light) => light === 'room').length;

test('it starts and ends with the tagline, and has words for everything in between', () => {
  expect(sceneAt(0).line).toBeNull();
  expect(sceneAt(END)).toMatchObject({ line: null, ended: true });
  expect([...new Set(everyMoment.map((t) => sceneAt(t).line))]).toEqual([
    null, 'Maya puts the kids to bed.', 'She switches off upstairs.', 'Her husband does the basement.', 'Then the first floor.',
    'Back up the stairs, to bed.', 'Every single night.', 'Smart outlets.', 'Smart lights.', 'Empty room? Light off.',
    'Maya puts the kids to bed.', 'Then to her own bed.', 'One tap.', 'The extras go off.', 'What matters stays on.', 'Goodnight.',
    'No more rounds.',
  ].filter((line, index, all) => all.indexOf(line) === index));
});

test('before Homeification every light and device is switched off by hand, and the round adds up', () => {
  expect(lit(0)).toBe(12);
  expect(lit(26)).toBe(0);
  expect(Object.values(sceneAt(26).devices)).toEqual([false, false, false, false]);
  expect(ROUND.map(({ count, what }) => `${count} ${what}`)).toEqual(['12 lights', '4 devices', '4 stair trips']);
  expect(everyMoment.filter((t) => sceneAt(t).everyNight).every((t) => sceneAt(t).line === 'Every single night.')).toBe(true);
});

test('after Homeification the whole house stays on until the tap, with the bedroom lamps off', () => {
  for (let t = 38; t < 47.8; t += 0.1) {
    expect(lit(t)).toBe(12);
    expect(sceneAt(t).lampsRestUntilTap).toBe(true);
  }
  expect(sceneAt(46).phone).toEqual({ lights: 12, devices: 4, pressed: false });
  expect(sceneAt(47.5).phone).toMatchObject({ pressed: true });
});

test('one tap switches off every room light and device, and the lamps stay on', () => {
  const { lights, devices, staysOn } = sceneAt(51);
  expect(staysOn).toBe(true);
  expect(Object.values(devices)).toEqual([false, false, false, false]);
  expect(Object.entries(lights).filter(([, light]) => light !== 'off')).toEqual([
    ['bedroom2', 'lamp'], ['bedroom3', 'lamp'], ['bedroom4', 'lamp'], ['primary', 'lamp'],
  ]);
  expect(sceneAt(END).lights.primary).toBe('off');
  expect(sceneAt(END).lights.bedroom2).toBe('lamp');
});

test('nobody ever walks backwards', () => {
  const people = (t: number) => {
    const { maya, husband, kids } = sceneAt(t);
    return [maya, husband, ...kids];
  };
  let moves = 0;
  for (let i = 1; i < everyMoment.length; i++) {
    const was = people(everyMoment[i - 1]);
    people(everyMoment[i]).forEach((now, who) => {
      const before = was[who];
      const moved = now && before ? now.x - before.x : 0;
      // A longer step than that is a new scene, not a walk.
      if (!now || Math.abs(moved) < 1 || Math.abs(moved) > 40) return;
      moves++;
      expect(Math.sign(moved)).toBe(now.face);
    });
  }
  expect(moves).toBeGreaterThan(200);
});
