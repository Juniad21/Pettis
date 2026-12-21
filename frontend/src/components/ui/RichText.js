// Shows simple formatted text safely.
// Feature: Shared building blocks.
/**
 * Renders assistant replies safely (no innerHTML): paragraphs, "- " or "* " bullet lists and **bold**.
 * Anything else is shown as plain text, so HTML in a reply is never interpreted.
 */
export default function RichText({ text }) {
  const blocks = parseBlocks(text || '');
  return (
    <div className="space-y-2 break-words">
      {blocks.map((block, i) =>
        block.type === 'list' ? (
          <ul key={i} className="list-disc space-y-1 pl-5">
            {block.items.map((item, j) => (
              <li key={j}>{renderInline(item)}</li>
            ))}
          </ul>
        ) : (
          <p key={i} className="whitespace-pre-line">
            {renderInline(block.text)}
          </p>
        ),
      )}
    </div>
  );
}

const BULLET = /^\s*[-*•]\s+(.*)$/;

/** Groups lines into paragraphs (split on blank lines) and bullet lists. */
function parseBlocks(text) {
  const blocks = [];
  let paragraph = [];
  let list = null;

  const flushParagraph = () => {
    if (paragraph.length) blocks.push({ type: 'p', text: paragraph.join('\n') });
    paragraph = [];
  };
  const flushList = () => {
    if (list) blocks.push(list);
    list = null;
  };

  for (const line of text.replace(/\r\n/g, '\n').split('\n')) {
    const bullet = line.match(BULLET);
    if (bullet) {
      flushParagraph();
      if (!list) list = { type: 'list', items: [] };
      list.items.push(bullet[1]);
    } else if (line.trim() === '') {
      flushParagraph();
      flushList();
    } else {
      flushList();
      paragraph.push(line);
    }
  }
  flushParagraph();
  flushList();
  return blocks;
}

/** Turns **bold** into <strong>; everything else stays a plain string. */
function renderInline(text) {
  return text.split(/(\*\*[^*]+\*\*)/g).map((part, i) =>
    part.startsWith('**') && part.endsWith('**') && part.length > 4 ? (
      <strong key={i} className="font-bold text-slate-900">
        {part.slice(2, -2)}
      </strong>
    ) : (
      part
    ),
  );
}
