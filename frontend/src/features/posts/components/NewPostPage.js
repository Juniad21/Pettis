// Write a post.
// Feature: Pet Posts.
'use client';

import { useRouter } from 'next/navigation';
import PostForm from '@/features/posts/components/PostForm';

export default function NewPostPage() {
  const router = useRouter();
  return (
    <div className="space-y-4">
      <PostForm onSaved={(post) => router.push(`/posts/${post.id}`)} />
    </div>
  );
}
