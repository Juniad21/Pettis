/**
 * The whole menu of Pettis, in one place. To add a page, add one line here.
 *
 *   feature: { id, label, icon, color, description, pages }   one line in the left bar, one card on the Welcome page
 *   page:    { href, label, icon }                            one tab at the top, inside that feature
 *   page.sub                                                  a second row of tabs, for a page that has its own pages
 *
 * Optional: covers  = other addresses that belong to this page, such as '/pets' for the page of one pet
 *           badge   = a live number: 'chat', 'bell' or 'sos'
 *           onlyFor = only for this kind of provider
 * icon is a name from ui/Emoji.js, color is a name from ui/FeatureTiles.js.
 */

/** The Welcome page: the first page after logging in, for everybody. */
export const HOME = '/home';

// ---------- features that more than one account type uses ----------

const POSTS = {
  href: '/posts',
  label: 'Pet Posts',
  icon: 'camera',
  sub: [
    { href: '/posts', label: 'Feed', icon: 'world' },
    { href: '/posts?tab=mine', label: 'My Posts', icon: 'paw' },
    { href: '/posts?tab=saved', label: 'Saved', icon: 'bookmark' },
    { href: '/posts/new', label: 'Share a Photo', icon: 'camera' },
  ],
};

const COMMUNITIES = {
  href: '/communities',
  label: 'Communities',
  icon: 'people',
  sub: [
    { href: '/communities', label: 'Discover and Join', icon: 'compass' },
    { href: '/communities?view=mine', label: 'My Communities', icon: 'paw' },
  ],
};

const MESSAGES = { href: '/communities/messages', label: 'Messages', icon: 'chat', badge: 'chat' };

const BLOOD = {
  href: '/blood',
  label: 'Blood Donors',
  icon: 'drop-of-blood',
  sub: [
    { href: '/blood', label: 'Find a Donor', icon: 'search' },
    { href: '/blood/board', label: 'Open Requests', icon: 'clipboard' },
    { href: '/blood/requests', label: 'My Requests', icon: 'folder' },
    { href: '/blood/donate', label: 'Become a Donor', icon: 'heart' },
  ],
};

const ADOPTION = {
  id: 'adoption',
  label: 'Adoption',
  icon: 'home',
  color: 'pink',
  description: 'Find a pet or give one a new family',
  pages: [
    { href: '/adoption', label: 'Find a Pet', icon: 'heart' },
    { href: '/adoption/mine', label: 'My Listings', icon: 'clipboard' },
    { href: '/adoption/new', label: 'List a Pet', icon: 'megaphone' },
  ],
};

/** A feature with only one page: the page gives its name and icon to the feature. */
const single = (id, color, description, page) => ({ id, color, description, label: page.label, icon: page.icon, pages: [page] });

// ---------- the menus, one per account type ----------

export const OWNER_MENU = [
  {
    id: 'pets',
    label: 'My Pets',
    icon: 'paw',
    color: 'green',
    description: 'QR tags, vaccines and health',
    pages: [
      { href: '/dashboard', label: 'Pet IDs and QR Tags', icon: 'tag', covers: ['/pets'] },
      { href: '/vaccinations', label: 'Vaccinations', icon: 'syringe' },
      { href: '/health-records', label: 'Health Records', icon: 'clipboard' },
    ],
  },
  {
    id: 'sos',
    label: 'SOS Emergency',
    icon: 'siren',
    color: 'red',
    description: 'Ask people near you for help now',
    pages: [
      { href: '/sos', label: 'My Requests', icon: 'siren' },
      { href: '/sos/board', label: 'Community Board', icon: 'handshake', badge: 'sos' },
      { href: '/sos/my-offers', label: 'My Offers', icon: 'raised-hand' },
    ],
  },
  {
    id: 'care',
    label: 'Vet, Blood and Rides',
    icon: 'stethoscope',
    color: 'blue',
    description: 'Ask a vet, find blood or book a ride',
    pages: [
      {
        href: '/vets',
        label: 'Ask a Vet',
        icon: 'stethoscope',
        sub: [
          { href: '/vets', label: 'Find a Vet', icon: 'search' },
          { href: '/consultations', label: 'My Consultations', icon: 'page' },
        ],
      },
      BLOOD,
      { href: '/transport', label: 'Book a Ride', icon: 'van' },
    ],
  },
  single('clinics', 'teal', 'Book a visit at a clinic', {
    href: '/services?type=VET_CLINIC',
    label: 'Vet Clinics',
    icon: 'hospital',
    covers: ['/services'],
  }),
  {
    id: 'grooming',
    label: 'Grooming and Training',
    icon: 'scissors',
    color: 'purple',
    description: 'Bath, haircut and good manners',
    pages: [
      { href: '/services?type=GROOMING', label: 'Grooming', icon: 'scissors' },
      { href: '/services?type=TRAINING', label: 'Training', icon: 'school' },
    ],
  },
  single('bookings', 'blue', 'Your clinic, grooming and training visits', { href: '/bookings', label: 'My Bookings', icon: 'calendar' }),
  {
    id: 'social',
    label: 'Social Media',
    icon: 'people',
    color: 'pink',
    description: 'Posts, communities and chats',
    pages: [POSTS, COMMUNITIES, MESSAGES],
  },
  {
    id: 'shop',
    label: 'Marketplace',
    icon: 'cart',
    color: 'orange',
    description: 'Food, toys and supplies',
    pages: [
      { href: '/marketplace', label: 'Shop', icon: 'bags' },
      { href: '/refills', label: 'Smart Refill', icon: 'repeat' },
      { href: '/cart', label: 'Cart', icon: 'cart' },
      { href: '/orders', label: 'Orders', icon: 'box' },
    ],
  },
  {
    id: 'ai',
    label: 'AI Helper',
    icon: 'sparkles',
    color: 'purple',
    description: 'Ask the AI or make a pet picture',
    pages: [
      { href: '/assistant', label: 'AI Assistant', icon: 'sparkles' },
      {
        href: '/ai-studio',
        label: 'AI Pet Pictures',
        icon: 'art',
        sub: [
          { href: '/ai-studio', label: 'Create with a Style', icon: 'art' },
          { href: '/ai-studio?view=custom', label: 'Create with Your Idea', icon: 'idea' },
          { href: '/ai-studio?view=gallery', label: 'My Gallery', icon: 'picture' },
        ],
      },
    ],
  },
  {
    id: 'lost',
    label: 'Lost and Found',
    icon: 'search',
    color: 'amber',
    description: 'Report or find a missing pet',
    pages: [
      { href: '/lost-found', label: 'All Reports', icon: 'search' },
      { href: '/lost-found/new', label: 'Report a Pet', icon: 'megaphone' },
      { href: '/lost-found/match', label: 'Match a Photo', icon: 'camera' },
      { href: '/lost-found/match/mine', label: 'My Photo Matches', icon: 'picture' },
    ],
  },
  {
    id: 'rescue',
    label: 'Rescue and Foster',
    icon: 'ambulance',
    color: 'red',
    description: 'Help an animal that has no home',
    pages: [
      { href: '/rescue', label: 'Rescue an Animal', icon: 'ambulance' },
      { href: '/foster', label: 'Foster Care', icon: 'house' },
    ],
  },
  ADOPTION,
  single('nearby', 'green', 'Hospitals and pet shops around you', { href: '/nearby', label: 'Nearby Map', icon: 'map' }),
  single('wiki', 'teal', 'Short guides and videos', { href: '/education', label: 'Pet Wiki', icon: 'books' }),
  {
    id: 'games',
    label: 'Games',
    icon: 'game',
    color: 'orange',
    description: 'Play, earn points and badges',
    pages: [
      { href: '/play', label: 'Overview', icon: 'game' },
      { href: '/play/trivia', label: 'Pet Quiz', icon: 'brain' },
      { href: '/play/memory', label: 'Memory Game', icon: 'joker' },
      { href: '/play/challenges', label: 'Challenges', icon: 'trophy' },
      { href: '/play/leaderboard', label: 'Leaderboard', icon: 'medal-gold' },
    ],
  },
];

const VET_MENU = [
  single('dashboard', 'green', 'New requests and today at a glance', { href: '/vet/dashboard', label: 'Vet Dashboard', icon: 'hospital' }),
  single('consultations', 'blue', 'Chats with pet owners', { href: '/consultations', label: 'Consultations', icon: 'stethoscope' }),
  single('profile', 'teal', 'Fees, hours and clinic details', { href: '/vet/profile', label: 'My Profile', icon: 'clipboard' }),
  {
    id: 'social',
    label: 'Social Media',
    icon: 'people',
    color: 'purple',
    description: 'Communities and chats',
    pages: [COMMUNITIES, MESSAGES],
  },
  ADOPTION,
];

const PROVIDER_MENU = [
  single('dashboard', 'green', 'Your profile, services and numbers', { href: '/provider/dashboard', label: 'My Business', icon: 'bags' }),
  single('bookings', 'blue', 'Accept and finish bookings', { href: '/provider/bookings', label: 'Bookings', icon: 'calendar' }),
  {
    ...single('transport', 'orange', 'Trips waiting for a driver', {
      href: '/provider/transport',
      label: 'Transport Board',
      icon: 'van',
      covers: ['/transport'],
    }),
    onlyFor: 'TRANSPORT',
  },
  single('messages', 'purple', 'Answer your customers', MESSAGES),
];

const VOLUNTEER_MENU = [
  single('dashboard', 'green', 'Your status and your cases', { href: '/volunteer/dashboard', label: 'Volunteer Dashboard', icon: 'helmet' }),
  single('cases', 'red', 'Animals that need help', { href: '/volunteer/cases', label: 'Rescue Cases', icon: 'ambulance' }),
  single('scan', 'blue', 'Look up a pet you found', { href: '/volunteer/scan', label: 'Scan Pet QR', icon: 'camera' }),
  single('foster', 'purple', 'Pets that need a temporary home', { href: '/foster', label: 'Foster Board', icon: 'house' }),
  single('blood', 'orange', 'Open requests near you', { ...BLOOD, href: '/blood/board', label: 'Blood Requests' }),
];

const MENUS = { OWNER: OWNER_MENU, VET: VET_MENU, PROVIDER: PROVIDER_MENU, VOLUNTEER: VOLUNTEER_MENU };

/** The features this account may see. */
export function menuFor(user) {
  const menu = MENUS[user?.role] || OWNER_MENU;
  return menu.filter((feature) => !feature.onlyFor || feature.onlyFor === user.providerType);
}

// ---------- phones: the four tabs next to the paw button ----------

const HOME_TAB = { href: HOME, label: 'Home', icon: 'house' };
const CHAT_TAB = { href: '/communities/messages', label: 'Chat', icon: 'chat', badge: 'chat' };
const ALERTS_TAB = { href: '/notifications', label: 'Alerts', icon: 'bell', badge: 'bell' };

const PHONE_TABS = {
  OWNER: [HOME_TAB, { href: '/sos', label: 'SOS', icon: 'siren' }, { href: '/posts', label: 'Posts', icon: 'camera' }, CHAT_TAB],
  VET: [HOME_TAB, { href: '/consultations', label: 'Consults', icon: 'stethoscope' }, CHAT_TAB, ALERTS_TAB],
  PROVIDER: [HOME_TAB, { href: '/provider/bookings', label: 'Bookings', icon: 'calendar' }, CHAT_TAB, ALERTS_TAB],
  VOLUNTEER: [
    HOME_TAB,
    { href: '/volunteer/cases', label: 'Cases', icon: 'ambulance' },
    { href: '/volunteer/scan', label: 'Scan', icon: 'camera' },
    ALERTS_TAB,
  ],
};

export function phoneTabsFor(user) {
  return PHONE_TABS[user?.role] || PHONE_TABS.OWNER;
}
