// Edit a post.
// Feature: Pet Posts.
'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import { POSTS_API } from '@/features/posts/utils/postFormat';
import PostForm from '@/features/posts/components/PostForm';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';

export default function EditPostPage() {
  const { id } = useParams();
  const router = useRouter();
  const [post, setPost] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let cancelled = false;
    api(`${POSTS_API}/${id}`)
      .then((p) => !cancelled && setPost(p))
      .catch((e) => !cancelled && setError(e.status === 404 ? 'This post does not exist or was deleted.' : e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [id]);

  if (loading) return <Spinner />;

  if (error || !post?.canEdit) {
    return (
      <div className="card mx-auto max-w-lg space-y-3 p-8 text-center">
        <span className="text-5xl" aria-hidden>
          <Emoji name="lock" decorative />
        </span>
        <h1 className="text-lg font-bold text-brand-900">You cannot edit this post</h1>
        <p className="text-sm text-slate-600">{error || 'Only the person who shared a post can edit it.'}</p>
        <Link href="/posts" className="btn-primary">
          Back to Pet Posts
        </Link>
      </div>
    );
  }

  return (
    <div className="space-y-4">
      <Link href={`/posts/${post.id}`} className="back-link">
        ← Back to the post
      </Link>
      <PostForm initial={post} onSaved={(saved) => router.push(`/posts/${saved.id}`)} />
    </div>
  );
}
