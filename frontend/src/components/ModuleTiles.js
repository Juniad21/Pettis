import FeatureTiles from '@/components/ui/FeatureTiles';

// The "What do you want to do?" row of a landing page. Only actions of that same feature: the way to other features is
// the main menu, and the pages of a feature are its tabs (see nav/menuConfig.js).
const tile = (href, icon, title, text, color) => ({ href, icon, title, text, color });

const TILES = {
  health: [
    tile('/health-records/new', 'note', 'Add a record', 'Write down a visit or illness', 'blue'),
    tile('/health-records/new?type=ALLERGY', 'warning', 'Add an allergy', 'So every vet knows about it', 'red'),
  ],
  lostFound: [
    tile('/lost-found/new', 'megaphone', 'My pet is missing', 'Tell everyone near you', 'red'),
    tile('/lost-found/new?type=FOUND', 'paw', 'I found a pet', 'Help it get back home', 'green'),
  ],
  play: [
    tile('/play/trivia', 'brain', 'Pet quiz', 'Ten quick questions', 'purple'),
    tile('/play/memory', 'joker', 'Memory game', 'Find all the pairs', 'blue'),
    tile('/play/challenges', 'trophy', 'Challenges', 'Small daily care habits', 'orange'),
    tile('/play/leaderboard', 'medal-gold', 'Leaderboard', 'See who is on top', 'amber'),
  ],
};

export default function ModuleTiles({ of }) {
  return <FeatureTiles tiles={TILES[of]} />;
}
