/**
 * Every picture-style icon in Pettis. Draws the emoji as an image from the Twemoji CDN, so it looks the same on every
 * phone and computer. No emoji characters are typed in the code: use a name from the map below.
 *   <Emoji name="dog" size={24} />
 * A raw emoji sent by the server (a badge, a chat reaction) also works as the name. Without a size it follows the text.
 */
const CDN = 'https://cdn.jsdelivr.net/gh/jdecked/twemoji@latest/assets/svg';

export const EMOJI_CODES = {
  // pets and animals
  dog: '1f436', 'dog-full': '1f415', poodle: '1f429', 'guide-dog': '1f9ae', cat: '1f431', 'cat-full': '1f408',
  paw: '1f43e', bone: '1f9b4', fish: '1f41f', 'tropical-fish': '1f420', rabbit: '1f430', 'rabbit-full': '1f407',
  bird: '1f426', parrot: '1f99c', hamster: '1f439', turtle: '1f422', lizard: '1f98e', horse: '1f434',
  // alerts and status
  bell: '1f514', 'bell-off': '1f515', warning: '26a0', siren: '1f6a8', sos: '1f198', check: '2705', tick: '2714',
  cross: '274c', question: '2753', exclamation: '2757', 'red-circle': '1f534', star: '2b50', sparkles: '2728',
  fire: '1f525', party: '1f389', trophy: '1f3c6', 'medal-gold': '1f947', 'medal-silver': '1f948',
  'medal-bronze': '1f949', flag: '1f6a9', lock: '1f512', unlock: '1f513', shield: '1f6e1', idea: '1f4a1',
  // places, maps and travel
  pin: '1f4cd', 'push-pin': '1f4cc', map: '1f5fa', compass: '1f9ed', house: '1f3e0', home: '1f3e1',
  neighbourhood: '1f3d8', hospital: '1f3e5', school: '1f393', car: '1f697', van: '1f690', ambulance: '1f691',
  world: '1f30d', lifebuoy: '1f6df',
  // health
  stethoscope: '1fa7a', syringe: '1f489', pill: '1f48a', 'drop-of-blood': '1fa78', bandage: '1fa79',
  helmet: '26d1', scales: '2696', lungs: '1fac1', skull: '2620',
  // talking
  phone: '1f4de', mobile: '1f4f1', 'mobile-alert': '1f4f2', chat: '1f4ac', thought: '1f4ad', mail: '2709',
  'mail-in': '1f4e8', mailbox: '1f4ed', 'love-letter': '1f48c', megaphone: '1f4e3', speaking: '1f5e3',
  reply: '21a9', wave: '1f44b', people: '1f465', 'raised-hand': '1f64b', handshake: '1f91d',
  'sound-on': '1f50a', 'sound-off': '1f507', link: '1f517',
  // things
  camera: '1f4f7', 'camera-flash': '1f4f8', video: '1f3a5', clapper: '1f3ac', picture: '1f5bc', art: '1f3a8',
  scissors: '2702', calendar: '1f4c5', 'calendar-pad': '1f5d3', clock: '1f552', stopwatch: '23f1', alarm: '23f0',
  pause: '23f8', cart: '1f6d2', bags: '1f6cd', box: '1f4e6', tag: '1f3f7', cash: '1f4b5', gift: '1f381',
  game: '1f3ae', joker: '1f0cf', brain: '1f9e0', ball: '1f3be', bath: '1f6c1', bucket: '1faa3', bed: '1f6cf',
  food: '1f356', stew: '1f372', carrot: '1f955', yarn: '1f9f6', teddy: '1f9f8', search: '1f50d',
  'search-right': '1f50e', book: '1f4d8', books: '1f4da', bookmark: '1f516', 'bookmark-tabs': '1f4d1',
  clipboard: '1f4cb', page: '1f4c4', note: '1f4dd', pencil: '270f', writing: '270d', folder: '1f5c2',
  paperclip: '1f4ce', trash: '1f5d1', upload: '2b06', download: '2b07', repeat: '1f501', bolt: '26a1',
  plus: '2795', gear: '2699', door: '1f6aa', eyes: '1f440',
  // weather and nature
  sun: '2600', moon: '1f319', 'sun-cloud': '1f324', 'sun-rain': '1f326', rain: '1f327', leaf: '1f33f',
  // faces and hearts
  smile: '1f642', laugh: '1f602', wow: '1f62e', sad: '1f622', peek: '1f648', 'thumbs-up': '1f44d', heart: '2764',
  'heart-green': '1f49a', 'heart-orange': '1f9e1', 'heart-blue': '1f499', 'heart-yellow': '1f49b',
};

const PLAIN = /^[\x20-\x7e]+$/;

/** Twemoji file name for a raw emoji character, for example one stored by the server. */
function codeOf(raw) {
  const text = raw.includes('‍') ? raw : raw.replace(/️/g, '');
  return Array.from(text, (c) => c.codePointAt(0).toString(16)).join('-');
}

export function emojiUrl(name) {
  const key = name || 'paw';
  return `${CDN}/${EMOJI_CODES[key] || (PLAIN.test(key) ? EMOJI_CODES.paw : codeOf(key))}.svg`;
}

/** `decorative` hides it from screen readers: use it when the text next to it already says the same thing. */
export default function Emoji({ name = 'paw', size = '1.25em', className = '', label, decorative = false }) {
  const words = label || (PLAIN.test(name || '') ? String(name).replace(/-/g, ' ') : 'emoji');
  return (
    // eslint-disable-next-line @next/next/no-img-element
    <img
      src={emojiUrl(name)}
      alt={decorative ? '' : words}
      aria-hidden={decorative || undefined}
      loading="lazy"
      draggable={false}
      className={`inline-block shrink-0 select-none align-[-0.2em] ${className}`}
      style={{ width: size, height: size }}
    />
  );
}
