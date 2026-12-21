// Write a post.
// Feature: Pet Posts.
'use client';

import Link from 'next/link';
import { useRouter } from 'next/navigation';
import PostForm from '@/features/posts/components/PostForm';

export default function NewPostPage() {
  const router = useRouter();
  return (
    <div className="space-y-4">
      <Link href="/posts" className="back-link">
        ← Back to Pet Posts
      </Link>
      <PostForm onSaved={(post) => router.push(`/posts/${post.id}`)} />
    </div>
  );
}
