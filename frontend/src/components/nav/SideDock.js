'use client';

import { useEffect, useRef, useState } from 'react';
import Emoji from '@/components/ui/Emoji';
import NavLink, { badgeCount } from '@/components/nav/NavLink';

/**
 * One button of the dock and the panel that opens next to it. Click, Enter, Space or Arrow Right opens it.
 * In the dock, Arrow Up and Down move between groups. In the panel the arrows move between links, and Esc closes it.
 */
function DockGroup({ group, current, unread, open, setOpenId }) {
  const button = useRef(null);
  const panel = useRef(null);
  const here = group.items.some((i) => i.href === current);
  const news = group.items.some((i) => badgeCount(i, unread) > 0);
  const panelId = `dock-${group.id}`;
  const columns = group.items.length > 4 ? 2 : 1;

  const links = () => Array.from(panel.current?.querySelectorAll('[role="menuitem"]') || []);
  const focusLink = (index) => {
    const list = links();
    if (list.length) list[(index + list.length) % list.length].focus();
  };

  function onButtonKey(e) {
    if (e.key === 'ArrowRight') {
      e.preventDefault();
      setOpenId(group.id);
      setTimeout(() => focusLink(0), 30); // the panel can take the focus once it is visible
    } else if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault();
      const all = Array.from(document.querySelectorAll('[data-dock-group]'));
      const step = e.key === 'ArrowDown' ? 1 : -1;
      all[(all.indexOf(button.current) + step + all.length) % all.length]?.focus();
    } else if (e.key === 'Escape') {
      setOpenId(null);
    }
  }

  function onPanelKey(e) {
    const at = links().indexOf(document.activeElement);
    const moves = { ArrowDown: at + columns, ArrowUp: at - columns, ArrowRight: at + 1, Home: 0, End: -1 };
    if (columns === 2 && at % 2 === 1) moves.ArrowLeft = at - 1;
    if (e.key in moves) {
      e.preventDefault();
      focusLink(moves[e.key]);
    } else if (e.key === 'Escape' || e.key === 'ArrowLeft') {
      e.preventDefault();
      setOpenId(null);
      button.current?.focus();
    } else if (e.key === ' ') {
      e.preventDefault();
      document.activeElement?.click();
    } else if (e.key === 'Tab') {
      setOpenId(null);
    }
  }

  return (
    <li>
      <button
        ref={button}
        type="button"
        data-dock-group={group.id}
        aria-haspopup="menu"
        aria-expanded={open}
        aria-controls={panelId}
        onClick={() => setOpenId(open ? null : group.id)}
        onKeyDown={onButtonKey}
        className={`group relative flex h-[68px] w-[76px] flex-col items-center justify-center gap-1 rounded-2xl text-center text-xs font-bold leading-tight transition ${
          here ? 'text-white' : open ? 'bg-mint-100 text-brand-900' : 'text-slate-700 hover:bg-mint-50'
        }`}
      >
        <Emoji
          name={group.icon}
          size={26}
          decorative
          className="transition-transform duration-200 group-hover:-translate-y-0.5 group-hover:scale-125"
        />
        {group.label}
        {news && (
          <span className="absolute right-3 top-2 h-2.5 w-2.5 rounded-full bg-danger-500 ring-2 ring-white" role="img" aria-label="New updates" />
        )}
      </button>
      <div
        id={panelId}
        ref={panel}
        role="menu"
        aria-label={group.label}
        onKeyDown={onPanelKey}
        className={`absolute left-full top-1/2 ml-3 -translate-y-1/2 overflow-hidden rounded-3xl bg-white p-3 shadow-lift ring-1 ring-black/10 transition duration-200 ${
          columns === 2 ? 'w-[38rem]' : 'w-80'
        } ${open ? 'visible translate-x-0 opacity-100' : 'invisible -translate-x-3 opacity-0'}`}
      >
        <span aria-hidden="true" className="absolute -right-6 -top-6 opacity-10">
          <Emoji name={group.icon} size={130} decorative />
        </span>
        <p className="relative px-3 pb-2 pt-1 text-lg font-extrabold text-brand-900">{group.label}</p>
        <div className={`relative grid gap-1 ${columns === 2 ? 'grid-cols-2' : ''}`}>
          {group.items.map((item) => (
            <NavLink
              key={item.href}
              item={item}
              role="menuitem"
              active={item.href === current}
              unread={unread}
              onSelect={() => setOpenId(null)}
            />
          ))}
        </div>
      </div>
    </li>
  );
}

/** Computers: a floating dock on the left edge. The green block glides to the group you are in. */
export default function SideDock({ groups, current, unread, openId, setOpenId }) {
  const root = useRef(null);
  const [glow, setGlow] = useState(null); // the top of the active button, in pixels
  const activeId = groups.find((g) => g.items.some((i) => i.href === current))?.id;

  useEffect(() => {
    const active = activeId && root.current?.querySelector(`[data-dock-group="${activeId}"]`);
    setGlow(active ? active.offsetTop : null);
  }, [activeId, groups]);

  useEffect(() => {
    if (!openId || openId === 'user') return undefined;
    const close = (e) => !root.current?.contains(e.target) && setOpenId(null);
    document.addEventListener('mousedown', close);
    return () => document.removeEventListener('mousedown', close);
  }, [openId, setOpenId]);

  return (
    <nav
      ref={root}
      aria-label="Main"
      className="fixed left-3 top-[calc(50%+2rem)] z-30 hidden -translate-y-1/2 rounded-[1.75rem] bg-white p-2 shadow-lift ring-1 ring-black/10 lg:block"
    >
      {glow !== null && (
        <span
          aria-hidden="true"
          className="absolute left-2 top-0 h-[68px] w-[76px] rounded-2xl bg-brand-700 shadow-card transition-transform duration-300 ease-out"
          style={{ transform: `translateY(${glow}px)` }}
        />
      )}
      <ul className="space-y-1">
        {groups.map((group) => (
          <DockGroup key={group.id} group={group} current={current} unread={unread} open={openId === group.id} setOpenId={setOpenId} />
        ))}
      </ul>
    </nav>
  );
}
