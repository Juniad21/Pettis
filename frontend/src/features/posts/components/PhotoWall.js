// The feed as a wall of square photos.
// Feature: Pet Posts.
import Link from 'next/link';
import Emoji from '@/components/ui/Emoji';
import SafeImage from '@/components/ui/SafeImage';
import { speciesMeta } from '@/features/posts/utils/postFormat';

/** Each square opens its post. The numbers show on hover and on keyboard focus, and always on touch screens. */
export default function PhotoWall({ posts }) {
  return (
    <ul className="grid grid-cols-2 gap-1.5 overflow-hidden rounded-2xl sm:grid-cols-3 2xl:grid-cols-4">
      {posts.map((post, i) => {
        const photo = post.media?.find((m) => m.type !== 'VIDEO');
        const hasVideo = post.media?.some((m) => m.type === 'VIDEO');
        // every seventh photo is four times as big, so the wall has a rhythm
        const big = photo && i % 7 === 0;
        return (
          <li key={post.id} className={`aspect-square ${big ? 'col-span-2 row-span-2' : ''}`}>
            <Link
              href={`/posts/${post.id}`}
              aria-label={`Post by ${post.author.displayName}, ${post.likeCount} likes, ${post.commentCount} comments`}
              className="group relative block h-full w-full overflow-hidden bg-mint-100 focus-visible:ring-inset focus-visible:ring-offset-0"
            >
              {photo ? (
                <SafeImage
                  src={photo.url}
                  fallbackEmoji={speciesMeta(post.species).icon}
                  className="h-full w-full transition duration-500 group-hover:scale-105"
                />
              ) : (
                <span className="flex h-full flex-col items-center justify-center gap-2 p-4 text-center text-sm font-semibold text-brand-900">
                  <Emoji name={hasVideo ? 'clapper' : 'speaking'} size={34} decorative />
                  <span className="line-clamp-4">{post.caption}</span>
                </span>
              )}
              {post.media?.length > 1 && (
                <span aria-hidden="true" className="absolute right-2 top-2 rounded-full bg-black/60 px-2 py-0.5 text-xs font-bold text-white">
                  +{post.media.length - 1}
                </span>
              )}
              <span
                aria-hidden="true"
                className="absolute inset-x-0 bottom-0 flex justify-center gap-4 bg-gradient-to-t from-black/75 to-transparent p-3 pt-10 text-base font-bold text-white transition [@media(hover:hover)]:opacity-0 group-hover:opacity-100 group-focus-visible:opacity-100"
              >
                <span className="flex items-center gap-1.5">
                  <Emoji name="heart" size={18} decorative /> {post.likeCount}
                </span>
                <span className="flex items-center gap-1.5">
                  <Emoji name="chat" size={18} decorative /> {post.commentCount}
                </span>
              </span>
            </Link>
          </li>
        );
      })}
    </ul>
  );
}
