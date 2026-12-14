// Top navigation. Each team member appends their feature page here in their stage.
const navItems = [
  { href: '/dashboard', label: 'Pet ID' },
  { href: '/vaccinations', label: 'Vaccinations' },
  { href: '/health-records', label: 'Health Records' },
  { href: '/assistant', label: 'AI Assistant' },
  { href: '/education', label: 'Education Hub' },
  { href: '/lost-found', label: 'Lost & Found' },
  { href: '/nearby', label: 'Nearby Services' },
  { href: '/sos', label: 'SOS' },
  { href: '/communities', label: 'Communities' },
  { href: '/posts', label: 'Pet Posts' },
  // Module 3 (Junaid): Tele-Vet and Adoption
  { href: '/vets', label: 'Find a Vet' },
  { href: '/adoption', label: 'Adoption' },
  // Module 3 (Zarif): service bookings and pet transport
  { href: '/services', label: 'Services' },
  { href: '/bookings', label: 'My Bookings' },
  { href: '/transport', label: 'Pet Transport' },
  // Module 3 (Anik): marketplace and Smart Refill
  { href: '/marketplace', label: 'Marketplace' },
  { href: '/cart', label: 'Cart' },
  { href: '/orders', label: 'Orders' },
  { href: '/refills', label: 'Refills' },
  // Module 3 (Moune): AI Pet Studio and Play & Challenges
  { href: '/ai-studio', label: 'AI Pet Studio' },
  { href: '/play', label: 'Play & Challenges' },
];

/** A VET account only sees the vet side of the app. */
export const vetNavItems = [
  { href: '/vet/dashboard', label: 'Vet Dashboard' },
  { href: '/vet/profile', label: 'My Profile' },
  { href: '/consultations', label: 'Consultations' },
  { href: '/adoption', label: 'Adoption' },
  { href: '/notifications', label: 'Notifications' },
];

/** A PROVIDER account only sees the provider side. The transport board is for TRANSPORT providers only. */
export const providerNavItems = [
  { href: '/provider/dashboard', label: 'Provider Dashboard' },
  { href: '/provider/bookings', label: 'Bookings' },
  { href: '/provider/transport', label: 'Transport Board', providerType: 'TRANSPORT' },
  { href: '/notifications', label: 'Notifications' },
];

export function navItemsFor(user) {
  if (user?.role === 'PROVIDER') {
    return providerNavItems.filter((i) => !i.providerType || i.providerType === user?.providerType);
  }
  return user?.role === 'VET' ? vetNavItems : navItems;
}

export default navItems;
