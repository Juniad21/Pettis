'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import { POSTS_API } from '@/lib/postFormat';
import PostForm from '@/components/posts/PostForm';
import Spinner from '@/components/Spinner';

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
          🔒
        </span>
        <h1 className="text-lg font-bold text-slate-800">You cannot edit this post</h1>
        <p className="text-sm text-slate-500">{error || 'Only the person who shared a post can edit it.'}</p>
        <Link href="/posts" className="btn-primary">
          Back to Pet Posts
        </Link>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <Link href={`/posts/${post.id}`} className="text-sm font-semibold text-brand-700 hover:underline">
        ← Back to the post
      </Link>
      <PostForm initial={post} onSaved={(saved) => router.push(`/posts/${saved.id}`)} />
    </div>
  );
}
