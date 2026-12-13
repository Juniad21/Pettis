'use client';

import Link from 'next/link';
import { useRouter } from 'next/navigation';
import PostForm from '@/components/posts/PostForm';

export default function NewPostPage() {
  const router = useRouter();
  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <Link href="/posts" className="text-sm font-semibold text-brand-700 hover:underline">
        ← Back to Pet Posts
      </Link>
      <PostForm onSaved={(post) => router.push(`/posts/${post.id}`)} />
    </div>
  );
}
