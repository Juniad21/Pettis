// Draws one sticker.
// Feature: Messages and group chat.
/**
 * Original Pettis stickers, drawn here as small SVGs (no images, no outside links). The keys match the server's
 * StickerCatalog: "{pack}/{name}". 4 packs x 10 stickers.
 */

const INK = '#1f2937';

// ---------- motifs (100 x 100 view box, centred around 50,46) ----------

function Paw({ c = INK }) {
  return (
    <g fill={c}>
      <ellipse cx="50" cy="58" rx="16" ry="13" />
      <ellipse cx="31" cy="40" rx="7" ry="9" />
      <ellipse cx="43" cy="31" rx="7" ry="9" />
      <ellipse cx="57" cy="31" rx="7" ry="9" />
      <ellipse cx="69" cy="40" rx="7" ry="9" />
    </g>
  );
}

function Heart({ c = '#e11d48', x = 50, y = 48, s = 1 }) {
  return (
    <path
      transform={`translate(${x} ${y}) scale(${s})`}
      d="M0 18 C-26 0 -22 -20 -8 -20 C-2 -20 0 -14 0 -12 C0 -14 2 -20 8 -20 C22 -20 26 0 0 18 Z"
      fill={c}
    />
  );
}

function Face({ fur, ear = 'dog', mood = 'happy' }) {
  const eyes = {
    happy: (
      <g stroke={INK} strokeWidth="3" fill="none" strokeLinecap="round">
        <path d="M37 46 q5 -5 10 0" />
        <path d="M53 46 q5 -5 10 0" />
      </g>
    ),
    sleepy: (
      <g stroke={INK} strokeWidth="3" strokeLinecap="round">
        <path d="M37 47 h10" />
        <path d="M53 47 h10" />
      </g>
    ),
    grumpy: (
      <g fill={INK}>
        <circle cx="42" cy="48" r="3.5" />
        <circle cx="58" cy="48" r="3.5" />
        <path d="M35 40 l12 4" stroke={INK} strokeWidth="3" strokeLinecap="round" />
        <path d="M65 40 l-12 4" stroke={INK} strokeWidth="3" strokeLinecap="round" />
      </g>
    ),
    curious: (
      <g fill={INK}>
        <circle cx="42" cy="47" r="5" />
        <circle cx="58" cy="47" r="5" />
        <circle cx="43.5" cy="45.5" r="1.6" fill="#fff" />
        <circle cx="59.5" cy="45.5" r="1.6" fill="#fff" />
      </g>
    ),
    judging: (
      <g>
        <path d="M36 47 h12" stroke={INK} strokeWidth="3" strokeLinecap="round" />
        <circle cx="58" cy="47" r="4" fill={INK} />
      </g>
    ),
    love: (
      <g>
        <Heart x={42} y={47} s={0.32} />
        <Heart x={58} y={47} s={0.32} />
      </g>
    ),
  }[mood];
  const mouth =
    mood === 'grumpy' || mood === 'judging' ? (
      <path d="M44 62 q6 -4 12 0" stroke={INK} strokeWidth="3" fill="none" strokeLinecap="round" />
    ) : (
      <path d="M44 59 q6 6 12 0" stroke={INK} strokeWidth="3" fill="none" strokeLinecap="round" />
    );
  return (
    <g>
      {ear === 'cat' ? (
        <g fill={fur}>
          <path d="M28 38 L32 14 L48 30 Z" />
          <path d="M72 38 L68 14 L52 30 Z" />
        </g>
      ) : (
        <g fill={fur} opacity="0.85">
          <ellipse cx="27" cy="42" rx="9" ry="17" transform="rotate(15 27 42)" />
          <ellipse cx="73" cy="42" rx="9" ry="17" transform="rotate(-15 73 42)" />
        </g>
      )}
      <circle cx="50" cy="50" r="24" fill={fur} />
      {eyes}
      <ellipse cx="50" cy="55" rx="4" ry="3" fill={INK} />
      {mouth}
      {ear === 'cat' && (
        <g stroke={INK} strokeWidth="1.5" strokeLinecap="round">
          <path d="M30 56 h10" />
          <path d="M60 56 h10" />
        </g>
      )}
    </g>
  );
}

function Bone() {
  return (
    <g fill="#fff7ed" stroke={INK} strokeWidth="3">
      <path d="M30 40 a8 8 0 1 1 6 -12 l28 0 a8 8 0 1 1 6 12 a8 8 0 1 1 -6 12 l-28 0 a8 8 0 1 1 -6 -12 z" />
    </g>
  );
}

function Ball({ c = '#facc15' }) {
  return (
    <g>
      <circle cx="50" cy="48" r="20" fill={c} stroke={INK} strokeWidth="3" />
      <path d="M33 38 q17 10 34 0 M33 58 q17 -10 34 0" stroke="#fff" strokeWidth="3" fill="none" />
    </g>
  );
}

function Fish({ c = '#fb923c' }) {
  return (
    <g>
      <path d="M24 48 q22 -22 44 0 q-22 22 -44 0 z" fill={c} stroke={INK} strokeWidth="2.5" />
      <path d="M68 48 l12 -10 v20 z" fill={c} stroke={INK} strokeWidth="2.5" />
      <circle cx="36" cy="45" r="2.5" fill={INK} />
    </g>
  );
}

function Bubbles() {
  return (
    <g fill="none" stroke="#38bdf8" strokeWidth="2.5">
      <circle cx="74" cy="30" r="5" />
      <circle cx="82" cy="18" r="3.5" />
      <circle cx="70" cy="14" r="2.5" />
    </g>
  );
}

function Bird({ c = '#22c55e' }) {
  return (
    <g>
      <ellipse cx="50" cy="52" rx="20" ry="17" fill={c} stroke={INK} strokeWidth="2.5" />
      <circle cx="58" cy="36" r="11" fill={c} stroke={INK} strokeWidth="2.5" />
      <path d="M68 36 l9 3 l-9 3 z" fill="#f59e0b" />
      <circle cx="61" cy="34" r="2.2" fill={INK} />
      <path d="M36 52 q10 10 20 0" stroke={INK} strokeWidth="2.5" fill="none" />
    </g>
  );
}

function Note() {
  return (
    <g fill={INK}>
      <path d="M76 14 v20 a5 4 0 1 1 -3 -4 v-12 l-8 2 v-4 z" />
    </g>
  );
}

function Bunny({ c = '#f1f5f9' }) {
  return (
    <g stroke={INK} strokeWidth="2.5">
      <ellipse cx="40" cy="24" rx="6" ry="16" fill={c} />
      <ellipse cx="60" cy="24" rx="6" ry="16" fill={c} />
      <circle cx="50" cy="52" r="20" fill={c} />
      <circle cx="43" cy="49" r="2.5" fill={INK} stroke="none" />
      <circle cx="57" cy="49" r="2.5" fill={INK} stroke="none" />
      <path d="M47 57 l3 3 l3 -3" fill="none" />
    </g>
  );
}

function Carrot() {
  return (
    <g>
      <path d="M62 30 L74 76 L84 34 Z" fill="#f97316" stroke={INK} strokeWidth="2" transform="rotate(20 74 50)" />
      <path d="M78 24 l-4 8 M84 24 l-6 8 M88 28 l-8 6" stroke="#16a34a" strokeWidth="3" strokeLinecap="round" />
    </g>
  );
}

function Wheel() {
  return (
    <g fill="none" stroke={INK} strokeWidth="3">
      <circle cx="50" cy="48" r="26" />
      <path d="M50 22 v52 M24 48 h52 M32 30 l36 36 M68 30 l-36 36" strokeWidth="1.5" />
      <circle cx="50" cy="48" r="8" fill="#fde68a" />
    </g>
  );
}

function Turtle() {
  return (
    <g stroke={INK} strokeWidth="2.5">
      <ellipse cx="78" cy="56" rx="8" ry="6" fill="#86efac" />
      <path d="M26 60 a24 22 0 0 1 48 0 z" fill="#4ade80" />
      <path d="M38 60 l6 -14 l12 0 l6 14" fill="none" />
      <circle cx="80" cy="54" r="1.6" fill={INK} />
    </g>
  );
}

function Drop() {
  return <path d="M50 18 C40 36 32 46 32 56 a18 18 0 0 0 36 0 C68 46 60 36 50 18 Z" fill="#38bdf8" stroke={INK} strokeWidth="2.5" />;
}

function Syringe() {
  return (
    <g stroke={INK} strokeWidth="2.5" transform="rotate(-35 50 50)">
      <rect x="30" y="42" width="34" height="14" rx="3" fill="#e0f2fe" />
      <rect x="30" y="42" width="16" height="14" fill="#7dd3fc" />
      <path d="M64 49 h14 M22 42 v14 M22 49 h8" fill="none" strokeLinecap="round" />
    </g>
  );
}

function Brush() {
  return (
    <g stroke={INK} strokeWidth="2.5">
      <rect x="22" y="30" width="44" height="16" rx="6" fill="#c4b5fd" />
      <path d="M66 38 h16" strokeWidth="6" strokeLinecap="round" />
      <path d="M28 46 v12 M36 46 v12 M44 46 v12 M52 46 v12 M60 46 v12" />
    </g>
  );
}

function Leash() {
  return (
    <g fill="none" stroke={INK} strokeWidth="3" strokeLinecap="round">
      <path d="M22 70 C34 30 66 70 78 26" />
      <circle cx="78" cy="22" r="6" fill="#fca5a5" />
    </g>
  );
}

function Cross() {
  return (
    <g>
      <rect x="22" y="20" width="56" height="56" rx="12" fill="#fff" stroke={INK} strokeWidth="2.5" />
      <path d="M50 32 v32 M34 48 h32" stroke="#ef4444" strokeWidth="9" strokeLinecap="round" />
    </g>
  );
}

function Bowl() {
  return (
    <g stroke={INK} strokeWidth="2.5">
      <path d="M38 44 q12 -14 24 0" fill="#a16207" />
      <circle cx="44" cy="40" r="4" fill="#a16207" />
      <circle cx="56" cy="40" r="4" fill="#a16207" />
      <path d="M22 46 h56 l-8 22 h-40 z" fill="#60a5fa" />
    </g>
  );
}

function Scissors() {
  return (
    <g stroke={INK} strokeWidth="2.5" fill="none">
      <circle cx="32" cy="64" r="8" />
      <circle cx="52" cy="70" r="8" />
      <path d="M38 58 L74 22 M47 63 L70 28" strokeLinecap="round" />
    </g>
  );
}

function Moon() {
  return <path d="M62 20 a28 28 0 1 0 18 44 a22 22 0 1 1 -18 -44 z" fill="#fde047" stroke={INK} strokeWidth="2.5" />;
}

function Check() {
  return (
    <g>
      <circle cx="50" cy="48" r="26" fill="#bbf7d0" stroke={INK} strokeWidth="2.5" />
      <path d="M38 48 l9 9 l17 -18" stroke="#15803d" strokeWidth="6" fill="none" strokeLinecap="round" />
    </g>
  );
}

function Yarn() {
  return (
    <g stroke={INK} strokeWidth="2">
      <circle cx="50" cy="48" r="22" fill="#f472b6" />
      <path d="M32 38 q18 8 36 -2 M30 50 q20 8 40 -4 M34 62 q16 4 30 -6" fill="none" stroke="#fff" />
      <path d="M70 60 q10 6 14 16" fill="none" />
    </g>
  );
}

function Sparkles() {
  return (
    <g fill="#facc15">
      <path d="M80 18 l2 6 l6 2 l-6 2 l-2 6 l-2 -6 l-6 -2 l6 -2 z" />
      <path d="M18 24 l1.5 4 l4 1.5 l-4 1.5 l-1.5 4 l-1.5 -4 l-4 -1.5 l4 -1.5 z" />
    </g>
  );
}

function Zzz() {
  return (
    <text x="70" y="26" fontSize="16" fontWeight="800" fill="#6366f1" fontFamily="system-ui, sans-serif">
      z z
    </text>
  );
}

function Motion() {
  return (
    <g stroke="#94a3b8" strokeWidth="3" strokeLinecap="round">
      <path d="M14 40 h10 M10 50 h14 M14 60 h10" />
    </g>
  );
}

// ---------- the catalogue ----------

const S = (bg, label, art) => ({ bg, label, art });
const dog = (mood) => <Face fur="#d6a46b" mood={mood} />;
const cat = (mood) => <Face fur="#fbbf77" ear="cat" mood={mood} />;

export const STICKERS = {
  'happy-paws': {
    label: 'Happy Paws',
    items: {
      wag: S('#fef3c7', 'Wag wag!', <>{dog('happy')}<Motion /></>),
      zoomies: S('#dbeafe', 'Zoomies!', <><Paw c="#1d4ed8" /><Motion /></>),
      treat: S('#ffedd5', 'Treat?', <Bone />),
      'good-pup': S('#dcfce7', 'Good pup', <>{dog('happy')}<Sparkles /></>),
      'belly-rub': S('#fce7f3', 'Belly rub', <>{dog('love')}</>),
      fetch: S('#fef9c3', 'Fetch!', <Ball />),
      nap: S('#e0e7ff', 'Nap time', <>{dog('sleepy')}<Zzz /></>),
      howl: S('#f1f5f9', 'Awoo!', <>{dog('curious')}<Note /></>),
      love: S('#ffe4e6', 'Love you', <><Heart s={1.6} /></>),
      'high-paw': S('#ccfbf1', 'High paw!', <><Paw c="#0f766e" /><Sparkles /></>),
    },
  },
  'cat-moods': {
    label: 'Cat Moods',
    items: {
      purr: S('#fef3c7', 'Purr...', cat('happy')),
      grumpy: S('#fee2e2', 'Hmph.', cat('grumpy')),
      loaf: S('#ffedd5', 'Loaf mode', <><ellipse cx="50" cy="62" rx="30" ry="14" fill="#fbbf77" />{cat('sleepy')}</>),
      curious: S('#e0f2fe', 'What is that?', cat('curious')),
      sleepy: S('#e0e7ff', 'Sleepy', <>{cat('sleepy')}<Zzz /></>),
      pounce: S('#dcfce7', 'Pounce!', <>{cat('curious')}<Motion /></>),
      judging: S('#f1f5f9', 'Judging you', cat('judging')),
      yarn: S('#fce7f3', 'Yarn time', <Yarn />),
      love: S('#ffe4e6', 'Cat love', cat('love')),
      hiss: S('#fecaca', 'Hiss!', <>{cat('grumpy')}<Sparkles /></>),
    },
  },
  'pet-care-tips': {
    label: 'Pet Care Tips',
    items: {
      water: S('#e0f2fe', 'Drink water', <Drop />),
      vaccine: S('#ede9fe', 'Vaccine day', <Syringe />),
      brush: S('#f3e8ff', 'Brush time', <Brush />),
      walk: S('#dcfce7', 'Walkies!', <Leash />),
      vet: S('#fee2e2', 'Vet visit', <Cross />),
      'healthy-food': S('#dbeafe', 'Healthy food', <Bowl />),
      'nail-trim': S('#f1f5f9', 'Nail trim', <Scissors />),
      'play-time': S('#fef9c3', 'Play time', <Ball c="#f472b6" />),
      rest: S('#e0e7ff', 'Rest well', <Moon />),
      checkup: S('#dcfce7', 'Check-up done', <Check />),
    },
  },
  'little-friends': {
    label: 'Little Friends',
    items: {
      'bunny-hop': S('#fce7f3', 'Hop hop!', <><Bunny /><Motion /></>),
      'bird-song': S('#dcfce7', 'Tweet!', <><Bird /><Note /></>),
      'fish-bubbles': S('#e0f2fe', 'Blub blub', <><Fish /><Bubbles /></>),
      'hamster-wheel': S('#fef3c7', 'Wheee!', <Wheel />),
      'turtle-slow': S('#ecfccb', 'Slow and steady', <Turtle />),
      'parrot-hello': S('#fee2e2', 'Hello!', <><Bird c="#ef4444" /><Sparkles /></>),
      'guinea-squeak': S('#ffedd5', 'Wheek!', <><Bunny c="#fdba74" /><Note /></>),
      'bunny-carrot': S('#fff7ed', 'Carrot!', <><Bunny /><Carrot /></>),
      'bird-love': S('#ffe4e6', 'Birdie love', <><Bird c="#38bdf8" /><Heart x={78} y={24} s={0.45} /></>),
      'fish-friends': S('#cffafe', 'Fish friends', <><Fish c="#facc15" /><Bubbles /></>),
    },
  },
};

export const STICKER_PACKS = Object.entries(STICKERS).map(([key, pack]) => ({
  key,
  label: pack.label,
  stickers: Object.keys(pack.items).map((name) => `${key}/${name}`),
}));

export function stickerInfo(key) {
  if (!key || !key.includes('/')) return null;
  const [pack, name] = key.split('/');
  return STICKERS[pack]?.items[name] || null;
}

/** One sticker; unknown keys show a plain placeholder. */
export default function Sticker({ stickerKey, size = 112 }) {
  const info = stickerInfo(stickerKey);
  if (!info) {
    return (
      <span className="inline-flex items-center justify-center rounded-2xl bg-slate-100 text-sm text-slate-600" style={{ width: size, height: size }}>
        Sticker
      </span>
    );
  }
  return (
    <svg viewBox="0 0 100 100" width={size} height={size} role="img" aria-label={`Sticker: ${info.label}`}>
      <rect x="3" y="3" width="94" height="94" rx="22" fill={info.bg} stroke="#fff" strokeWidth="4" />
      <g transform="translate(0 -4)">{info.art}</g>
      <text x="50" y="91" textAnchor="middle" fontSize="11" fontWeight="800" fill={INK} fontFamily="system-ui, sans-serif">
        {info.label}
      </text>
    </svg>
  );
}
