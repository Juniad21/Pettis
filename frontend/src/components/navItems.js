/**
 * Top navigation as groups. Each group is one dropdown in the bar (and one accordion on phones):
 *   { id, label, icon, items: [{ href, label, icon, description }] }
 * Icons are Emoji names. Every route appears in exactly one group. Add a new page to the group where people expect it.
 */
const ownerGroups = [
  {
    id: 'pets',
    label: 'My Pets',
    icon: 'paw',
    items: [
      { href: '/dashboard', label: 'Pet ID and QR', icon: 'tag', description: 'Your pets, QR tags and scan alerts' },
      { href: '/pets/new', label: 'Add a Pet Profile', icon: 'dog', description: 'Photo, details and care notes' },
      { href: '/vaccinations', label: 'Vaccinations', icon: 'syringe', description: 'Due dates and reminders' },
      { href: '/health-records', label: 'Health Records', icon: 'clipboard', description: 'Visits, treatments and files' },
    ],
  },
  {
    id: 'care',
    label: 'Care and Help',
    icon: 'stethoscope',
    items: [
      { href: '/assistant', label: 'AI Assistant', icon: 'chat', description: 'Ask a pet care question' },
      { href: '/education', label: 'Education Hub', icon: 'books', description: 'Short guides in your language' },
      { href: '/vets', label: 'Find a Vet', icon: 'stethoscope', description: 'Talk to a vet online' },
      { href: '/consultations', label: 'My Consultations', icon: 'page', description: 'Your vet chats and advice' },
      { href: '/services', label: 'Pet Services', icon: 'scissors', description: 'Grooming, training and clinics' },
      { href: '/bookings', label: 'My Bookings', icon: 'calendar', description: 'Your service appointments' },
      { href: '/nearby', label: 'Nearby Services', icon: 'pin', description: 'Clinics and shops on the map' },
      { href: '/transport', label: 'Pet Transport', icon: 'van', description: 'Book a safe ride for your pet' },
    ],
  },
  {
    id: 'emergency',
    label: 'Emergency',
    icon: 'siren',
    items: [
      { href: '/sos', label: 'SOS', icon: 'siren', description: 'Ask for urgent help now' },
      { href: '/sos/board', label: 'SOS Board', icon: 'raised-hand', description: 'Help someone near you' },
      { href: '/lost-found', label: 'Lost and Found', icon: 'search', description: 'Report or find a missing pet' },
      { href: '/blood', label: 'Blood Donors', icon: 'drop-of-blood', description: 'Find or become a donor' },
      { href: '/rescue', label: 'Rescue an Animal', icon: 'ambulance', description: 'Report an animal in need' },
      { href: '/foster', label: 'Foster Care', icon: 'home', description: 'Find a temporary home for a pet' },
    ],
  },
  {
    id: 'community',
    label: 'Community',
    icon: 'people',
    items: [
      { href: '/communities', label: 'Communities', icon: 'people', description: 'Join groups of pet lovers' },
      { href: '/posts', label: 'Pet Posts', icon: 'camera', description: 'Share photos and stories' },
      { href: '/communities/messages', label: 'Messages', icon: 'chat', description: 'Your private chats', badge: 'chat' },
      { href: '/adoption', label: 'Adoption', icon: 'heart', description: 'Give a pet a new family' },
      { href: '/notifications', label: 'Notifications', icon: 'bell', description: 'All your updates in one list', badge: 'bell' },
    ],
  },
  {
    id: 'shop',
    label: 'Shop',
    icon: 'cart',
    items: [
      { href: '/marketplace', label: 'Marketplace', icon: 'bags', description: 'Food, toys and supplies' },
      { href: '/cart', label: 'Cart', icon: 'cart', description: 'Review and check out' },
      { href: '/orders', label: 'Orders', icon: 'box', description: 'Follow your deliveries' },
      { href: '/refills', label: 'Smart Refill', icon: 'repeat', description: 'Never run out of food' },
    ],
  },
  {
    id: 'play',
    label: 'Play',
    icon: 'game',
    items: [
      { href: '/play', label: 'Games and Challenges', icon: 'game', description: 'Play, earn points and badges' },
      { href: '/ai-studio', label: 'AI Pet Images', icon: 'art', description: 'Turn a photo into art' },
    ],
  },
];

/** A VET account only sees the vet side of the app. */
const vetGroups = [
  {
    id: 'practice',
    label: 'My Practice',
    icon: 'stethoscope',
    items: [
      { href: '/vet/dashboard', label: 'Vet Dashboard', icon: 'hospital', description: 'Requests and today at a glance' },
      { href: '/consultations', label: 'Consultations', icon: 'chat', description: 'Chats with pet owners' },
      { href: '/vet/profile', label: 'My Profile', icon: 'clipboard', description: 'Fees, hours and clinic details' },
    ],
  },
  {
    id: 'community',
    label: 'Community',
    icon: 'people',
    items: [
      { href: '/adoption', label: 'Adoption', icon: 'heart', description: 'Pets looking for a family' },
      { href: '/notifications', label: 'Notifications', icon: 'bell', description: 'All your updates in one list', badge: 'bell' },
    ],
  },
];

/** A PROVIDER account only sees the provider side. The transport board is for TRANSPORT providers only. */
const providerGroups = [
  {
    id: 'business',
    label: 'My Business',
    icon: 'bags',
    items: [
      { href: '/provider/dashboard', label: 'Provider Dashboard', icon: 'house', description: 'Profile, services and numbers' },
      { href: '/provider/bookings', label: 'Bookings', icon: 'calendar', description: 'Accept and finish bookings' },
      {
        href: '/provider/transport',
        label: 'Transport Board',
        icon: 'van',
        description: 'Trips waiting for a driver',
        providerType: 'TRANSPORT',
      },
    ],
  },
  {
    id: 'updates',
    label: 'Updates',
    icon: 'bell',
    items: [
      { href: '/notifications', label: 'Notifications', icon: 'bell', description: 'All your updates in one list', badge: 'bell' },
    ],
  },
];

/** A VOLUNTEER account (Module 3, Pronoy) sees the rescue, foster and blood-request side. */
const volunteerGroups = [
  {
    id: 'rescue',
    label: 'Rescue',
    icon: 'ambulance',
    items: [
      { href: '/volunteer/dashboard', label: 'Volunteer Dashboard', icon: 'helmet', description: 'Your status and cases' },
      { href: '/volunteer/cases', label: 'Rescue Cases', icon: 'ambulance', description: 'Animals that need help' },
      { href: '/volunteer/scan', label: 'Scan Pet QR', icon: 'camera', description: 'Look up a found pet' },
    ],
  },
  {
    id: 'help',
    label: 'Foster and Blood',
    icon: 'heart',
    items: [
      { href: '/foster', label: 'Foster Board', icon: 'home', description: 'Pets needing a temporary home' },
      { href: '/blood/board', label: 'Blood Requests', icon: 'drop-of-blood', description: 'Open requests near you' },
    ],
  },
  {
    id: 'updates',
    label: 'Updates',
    icon: 'bell',
    items: [
      { href: '/notifications', label: 'Notifications', icon: 'bell', description: 'All your updates in one list', badge: 'bell' },
    ],
  },
];

/** The groups this account may see. */
export function navItemsFor(user) {
  if (user?.role === 'VOLUNTEER') return volunteerGroups;
  if (user?.role === 'VET') return vetGroups;
  if (user?.role === 'PROVIDER') {
    return providerGroups.map((group) => ({
      ...group,
      items: group.items.filter((i) => !i.providerType || i.providerType === user?.providerType),
    }));
  }
  return ownerGroups;
}

/** Where the logo goes, and where a user lands after logging in. */
export function homeFor(user) {
  if (user?.role === 'VET') return '/vet/dashboard';
  if (user?.role === 'PROVIDER') return '/provider/dashboard';
  if (user?.role === 'VOLUNTEER') return '/volunteer/dashboard';
  return '/dashboard';
}

/** The link of the page being shown. The longest match wins, so /sos/board is not also counted as /sos. */
export function activeHref(groups, pathname) {
  const path = pathname || '';
  // Editing a pet belongs to the Pet ID page
  if (/^\/pets\/[^/]+\/edit/.test(path)) return '/dashboard';
  return groups
    .flatMap((g) => g.items)
    .map((i) => i.href)
    .filter((href) => path === href || path.startsWith(`${href}/`))
    .sort((a, b) => b.length - a.length)[0];
}

export default ownerGroups;
