// Stories made from recent posts.
// Feature: Pet Posts.

const SEEN_KEY = 'pettis_seen_moments';
const KEEP = 200;

/** Posts with a photo or a video, one group per author, newest author first. */
export function momentsFrom(posts) {
  const groups = new Map();
  for (const post of posts) {
    if (!post.media?.length || !post.author || post.hiddenUnderReview) continue;
    const group = groups.get(post.author.id) || { author: post.author, posts: [] };
    group.posts.push(post);
    groups.set(post.author.id, group);
  }
  return [...groups.values()];
}

/** The ids of the posts this person has already watched, saved on this device only. */
export function readSeen() {
  try {
    return new Set(JSON.parse(localStorage.getItem(SEEN_KEY)) || []);
  } catch {
    return new Set();
  }
}

export function saveSeen(seen) {
  try {
    localStorage.setItem(SEEN_KEY, JSON.stringify([...seen].slice(-KEEP)));
  } catch {
    // no storage: the coloured rings come back next time, nothing else changes
  }
}
