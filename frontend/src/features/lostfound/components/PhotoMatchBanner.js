// Links to photo matching at the top of the Lost and Found page.
// Feature: Lost and Found.
'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import Badge from '@/components/ui/Badge';
import Button from '@/components/ui/Button';

export default function PhotoMatchBanner() {
  const [count, setCount] = useState(0);

  useEffect(() => {
    api('/api/lost-found/match/mine?size=1')
      .then((page) => setCount(page.newCount))
      .catch(() => {}); // the links work without the number
  }, []);

  return (
    <div className="flex flex-col items-center gap-2 sm:flex-row sm:gap-5">
      <Button href="/lost-found/match" variant="accent" icon="camera" className="w-full sm:w-auto">
        Found a pet? Match by photo
      </Button>
      <Link href="/lost-found/match/mine" className="text-btn">
        Possible matches for my lost pets
        {count > 0 && <Badge tone="red">{count} new</Badge>}
      </Link>
    </div>
  );
}
