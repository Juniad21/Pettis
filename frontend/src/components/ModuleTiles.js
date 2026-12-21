import FeatureTiles from '@/components/ui/FeatureTiles';

// The "What do you want to do?" row of every landing page. A feature keeps its colour and icon on every page.
const tile = (href, icon, title, text, color) => ({ href, icon, title, text, color });

const TILES = {
  vaccinations: [
    tile('/vaccinations/new', 'syringe', 'Add a vaccine', 'Save a dose and its next date', 'teal'),
    tile('/services', 'hospital', 'Book a clinic', 'Ask for a time that suits you', 'purple'),
    tile('/health-records', 'clipboard', 'Health records', 'Illnesses, allergies and visits', 'blue'),
    tile('/nearby', 'pin', 'Find a vet nearby', 'See clinics on the map', 'amber'),
  ],
  health: [
    tile('/health-records/new', 'note', 'Add a record', 'Write down a visit or illness', 'blue'),
    tile('/health-records/new?type=ALLERGY', 'warning', 'Add an allergy', 'So every vet knows about it', 'red'),
    tile('/vaccinations', 'syringe', 'Vaccinations', 'See what is due next', 'teal'),
    tile('/vets', 'stethoscope', 'Ask a vet', 'Chat online about your pet', 'purple'),
  ],
  assistant: [
    tile('/vets', 'stethoscope', 'Ask a real vet', 'Chat online about your pet', 'blue'),
    tile('/education', 'books', 'Read a guide', 'Simple pet-care lessons', 'purple'),
    tile('/nearby', 'pin', 'Find a place', 'Vets and shops near you', 'amber'),
    tile('/sos', 'siren', 'Emergency help', 'Ask people near you now', 'red'),
  ],
  education: [
    tile('/assistant', 'sparkles', 'Ask the AI', 'Quick answers about pet care', 'green'),
    tile('/vets', 'stethoscope', 'Ask a vet', 'Chat online about your pet', 'blue'),
    tile('/play/trivia', 'brain', 'Take the pet quiz', 'See how much you know', 'purple'),
    tile('/communities', 'people', 'Ask other owners', 'Join a pet community', 'pink'),
  ],
  vets: [
    tile('/consultations', 'chat', 'My consultations', 'See your chats with vets', 'blue'),
    tile('/services', 'hospital', 'Visit a clinic', 'Book a time at a clinic', 'purple'),
    tile('/health-records', 'clipboard', 'Health records', 'Share them with your vet', 'teal'),
    tile('/sos', 'siren', 'Emergency help', 'Ask people near you now', 'red'),
  ],
  consultations: [
    tile('/vets', 'stethoscope', 'Find a vet', 'See who can help you', 'blue'),
    tile('/health-records', 'clipboard', 'Health records', 'Keep them ready for the vet', 'teal'),
    tile('/nearby', 'pin', 'Find a clinic', 'See clinics on the map', 'amber'),
    tile('/assistant', 'sparkles', 'Ask the AI', 'Quick answers about pet care', 'green'),
  ],
  services: [
    tile('/bookings', 'calendar', 'My bookings', 'See your requests and times', 'blue'),
    tile('/transport', 'van', 'Book a ride', 'Safe transport for your pet', 'teal'),
    tile('/nearby', 'pin', 'See the map', 'Pet places around you', 'amber'),
    tile('/vets', 'stethoscope', 'Ask a vet online', 'Chat from your home', 'purple'),
  ],
  nearby: [
    tile('/services', 'scissors', 'Book a service', 'Clinics, groomers and trainers', 'purple'),
    tile('/transport', 'van', 'Book a ride', 'Safe transport for your pet', 'teal'),
    tile('/vets', 'stethoscope', 'Ask a vet online', 'Chat from your home', 'blue'),
    tile('/sos', 'siren', 'Emergency help', 'Ask people near you now', 'red'),
  ],
  transport: [
    tile('#new-transport', 'van', 'Ask for a ride', 'Fill in the short form', 'teal'),
    tile('/bookings', 'calendar', 'My bookings', 'Clinics, groomers and trainers', 'blue'),
    tile('/services', 'scissors', 'Book a service', 'Choose where to go', 'purple'),
    tile('/sos', 'siren', 'It is an emergency', 'Ask people near you now', 'red'),
  ],
  lostFound: [
    tile('/lost-found/new', 'megaphone', 'My pet is missing', 'Tell everyone near you', 'red'),
    tile('/lost-found/new?type=FOUND', 'paw', 'I found a pet', 'Help it get back home', 'green'),
    tile('/dashboard', 'camera', 'Print a QR tag', 'So finders can call you', 'blue'),
    tile('/communities', 'people', 'Ask the community', 'More eyes on the street', 'pink'),
  ],
  sos: [
    tile('/sos/new', 'siren', 'Ask for help now', 'Send an SOS in one minute', 'red'),
    tile('/sos/board', 'raised-hand', 'Help someone', 'See who needs help near you', 'green'),
    tile('/blood', 'drop-of-blood', 'Find blood', 'Search matching donors', 'pink'),
    tile('/nearby', 'hospital', 'Nearest vet', 'See open clinics on the map', 'blue'),
  ],
  blood: [
    tile('/blood/requests/new', 'drop-of-blood', 'Ask for blood', 'Tell matching donors', 'red'),
    tile('/blood/donate', 'heart', 'Become a donor', 'Register your dog or cat', 'pink'),
    tile('/blood/board', 'clipboard', 'Open requests', 'See who needs blood now', 'amber'),
    tile('/blood/requests', 'folder', 'My requests', 'Follow the offers you got', 'blue'),
  ],
  rescue: [
    tile('/rescue?tab=report', 'ambulance', 'Report an animal', 'Hurt, lost or in danger', 'red'),
    tile('/foster', 'house', 'Foster a pet', 'Give a home for a while', 'amber'),
    tile('/blood', 'drop-of-blood', 'Blood donors', 'Find or become a donor', 'pink'),
    tile('/adoption', 'home', 'Adopt a pet', 'Give a home for good', 'green'),
  ],
  foster: [
    tile('/foster/new', 'house', 'Ask for a foster home', 'For an animal you found', 'amber'),
    tile('/rescue', 'ambulance', 'Report an animal', 'Hurt, lost or in danger', 'red'),
    tile('/adoption', 'home', 'Adopt a pet', 'Give a home for good', 'green'),
    tile('/communities', 'people', 'Ask the community', 'Talk to other pet owners', 'pink'),
  ],
  volunteer: [
    tile('/volunteer/cases', 'ambulance', 'Find a case', 'Animals that need you', 'red'),
    tile('/volunteer/scan', 'camera', 'Scan a pet tag', 'See who to contact', 'blue'),
    tile('/foster', 'house', 'Foster a pet', 'Give a home for a while', 'amber'),
    tile('/blood/board', 'drop-of-blood', 'Blood requests', 'See who needs blood now', 'pink'),
  ],
  community: [
    tile('/posts', 'camera', 'Pet posts', 'Photos and videos of pets', 'pink'),
    tile('/communities/messages', 'chat', 'Messages', 'Chat with people and groups', 'blue'),
    tile('/adoption', 'home', 'Adopt a pet', 'Meet pets that need a home', 'amber'),
    tile('/play', 'game', 'Play', 'Games and care challenges', 'purple'),
  ],
  posts: [
    tile('/posts/new', 'camera', 'Share a photo', 'Show us your pet', 'pink'),
    tile('/communities', 'people', 'Communities', 'Join a group of owners', 'green'),
    tile('/communities/messages', 'chat', 'Messages', 'Chat with people and groups', 'blue'),
    tile('/ai-studio', 'art', 'Make an AI picture', 'Cartoon, sticker and more', 'purple'),
  ],
  adoption: [
    tile('/adoption/new', 'megaphone', 'List a pet', 'Find a good home for it', 'amber'),
    tile('/adoption/mine', 'clipboard', 'My listings', 'See requests and answers', 'blue'),
    tile('/foster', 'house', 'Foster instead', 'Give a home for a while', 'teal'),
    tile('/education', 'books', 'Before you adopt', 'Read simple care guides', 'purple'),
  ],
  shop: [
    tile('/cart', 'cart', 'My cart', 'Check it and place the order', 'orange'),
    tile('/orders', 'box', 'My orders', 'Follow your deliveries', 'blue'),
    tile('/refills', 'repeat', 'Smart refill', 'Never run out of food', 'green'),
    tile('/assistant', 'sparkles', 'What to buy?', 'Ask the AI about food', 'purple'),
  ],
  refills: [
    tile('/marketplace', 'bags', 'Add a product', 'Open one and set up a refill', 'orange'),
    tile('/cart', 'cart', 'My cart', 'Check it and place the order', 'green'),
    tile('/orders', 'box', 'My orders', 'Follow your deliveries', 'blue'),
    tile('/health-records', 'clipboard', 'Health records', 'Medicine and treatments', 'teal'),
  ],
  play: [
    tile('/play/trivia', 'brain', 'Pet quiz', 'Ten quick questions', 'purple'),
    tile('/play/memory', 'joker', 'Memory game', 'Find all the pairs', 'blue'),
    tile('/play/challenges', 'trophy', 'Challenges', 'Small daily care habits', 'orange'),
    tile('/play/leaderboard', 'medal-gold', 'Leaderboard', 'See who is on top', 'amber'),
  ],
  studio: [
    tile('#studio', 'art', 'Make a picture', 'Pick a photo and a style', 'purple'),
    tile('#gallery', 'picture', 'My pictures', 'See and save your gallery', 'blue'),
    tile('/posts/new', 'camera', 'Share it', 'Post it for other owners', 'pink'),
    tile('/play', 'game', 'Play', 'Games and care challenges', 'orange'),
  ],
  vet: [
    tile('/consultations', 'chat', 'My consultations', 'Answer pet owners', 'blue'),
    tile('/vet/profile', 'stethoscope', 'My profile', 'What owners see about you', 'green'),
    tile('/communities', 'people', 'Communities', 'Share what you know', 'pink'),
    tile('/notifications', 'bell', 'Notifications', 'See what is new', 'amber'),
  ],
  provider: [
    tile('/provider/bookings', 'calendar', 'Booking requests', 'Accept or decline', 'blue'),
    tile('/provider/transport', 'van', 'Transport jobs', 'For transport providers', 'teal'),
    tile('#services', 'tag', 'My services', 'Prices and times', 'orange'),
    tile('/communities/messages', 'chat', 'Messages', 'Answer your customers', 'pink'),
  ],
};

export default function ModuleTiles({ of }) {
  return <FeatureTiles tiles={TILES[of]} />;
}
