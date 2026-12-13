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
];

/** A VET account only sees the vet side of the app. */
export const vetNavItems = [
  { href: '/vet/dashboard', label: 'Vet Dashboard' },
  { href: '/vet/profile', label: 'My Profile' },
  { href: '/consultations', label: 'Consultations' },
  { href: '/adoption', label: 'Adoption' },
  { href: '/notifications', label: 'Notifications' },
];

export function navItemsFor(user) {
  return user?.role === 'VET' ? vetNavItems : navItems;
}

export default navItems;
