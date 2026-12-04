const EMOJI = { dog: '🐶', cat: '🐱', bird: '🐦', rabbit: '🐰' };

export default function PetAvatar({ photoUrl, species, name, size = 'h-20 w-20' }) {
  if (photoUrl) {
    // eslint-disable-next-line @next/next/no-img-element
    return <img src={photoUrl} alt={name || 'Pet photo'} className={`${size} rounded-full object-cover ring-4 ring-white`} />;
  }
  const emoji = EMOJI[(species || '').toLowerCase()] || '🐾';
  return (
    <span className={`${size} flex items-center justify-center rounded-full bg-brand-100 text-3xl ring-4 ring-white`}>
      {emoji}
    </span>
  );
}
