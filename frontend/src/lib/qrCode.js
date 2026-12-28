/**
 * Draws QR codes in the browser, so the code always holds the address from lib/siteUrl. No package needed.
 * Follows the QR standard (ISO/IEC 18004): text as bytes, versions 1 to 10, the highest error correction (H), so a
 * small or scratched collar tag still scans.
 */
const MAX_VERSION = 10;
// Error correction level H, by version (index 0 is not used)
const ECC_PER_BLOCK = [0, 17, 28, 22, 16, 22, 28, 26, 26, 24, 28];
const BLOCKS = [0, 1, 1, 2, 4, 4, 4, 5, 6, 8, 8];
const LEVEL_H = 2;

const bit = (value, index) => ((value >>> index) & 1) === 1;

/** How many bytes (data and error correction) fit in a version. */
function rawCodewords(version) {
  let modules = (16 * version + 128) * version + 64;
  if (version >= 2) {
    const align = Math.floor(version / 7) + 2;
    modules -= (25 * align - 10) * align - 55;
    if (version >= 7) modules -= 36;
  }
  return Math.floor(modules / 8);
}

const dataCodewords = (version) => rawCodewords(version) - ECC_PER_BLOCK[version] * BLOCKS[version];

// ----- Reed-Solomon error correction -----

function multiply(x, y) {
  let z = 0;
  for (let i = 7; i >= 0; i -= 1) {
    z = (z << 1) ^ ((z >>> 7) * 0x11d);
    z ^= ((y >>> i) & 1) * x;
  }
  return z;
}

function divisorOf(degree) {
  const result = Array(degree).fill(0);
  result[degree - 1] = 1;
  let root = 1;
  for (let i = 0; i < degree; i += 1) {
    for (let j = 0; j < degree; j += 1) {
      result[j] = multiply(result[j], root);
      if (j + 1 < degree) result[j] ^= result[j + 1];
    }
    root = multiply(root, 2);
  }
  return result;
}

function remainderOf(data, divisor) {
  const result = Array(divisor.length).fill(0);
  data.forEach((byte) => {
    const factor = byte ^ result.shift();
    result.push(0);
    divisor.forEach((value, i) => {
      result[i] ^= multiply(value, factor);
    });
  });
  return result;
}

// ----- text to bytes -----

function encodeData(bytes, version) {
  const bits = [];
  const add = (value, length) => {
    for (let i = length - 1; i >= 0; i -= 1) bits.push((value >>> i) & 1);
  };
  const capacity = dataCodewords(version) * 8;
  add(4, 4); // byte mode
  add(bytes.length, version < 10 ? 8 : 16);
  bytes.forEach((byte) => add(byte, 8));
  add(0, Math.min(4, capacity - bits.length));
  add(0, (8 - (bits.length % 8)) % 8);
  for (let pad = 0xec; bits.length < capacity; pad ^= 0xec ^ 0x11) add(pad, 8);

  const data = [];
  for (let i = 0; i < bits.length; i += 8) data.push(parseInt(bits.slice(i, i + 8).join(''), 2));
  return data;
}

/** Splits the data in blocks, adds the error correction of each block and mixes them. */
function addErrorCorrection(data, version) {
  const count = BLOCKS[version];
  const eccLength = ECC_PER_BLOCK[version];
  const raw = rawCodewords(version);
  const shortBlocks = count - (raw % count);
  const shortData = Math.floor(raw / count) - eccLength;
  const divisor = divisorOf(eccLength);

  const blocks = [];
  let start = 0;
  for (let i = 0; i < count; i += 1) {
    const length = shortData + (i < shortBlocks ? 0 : 1);
    const part = data.slice(start, start + length);
    start += length;
    blocks.push({ part, ecc: remainderOf(part, divisor) });
  }

  const result = [];
  for (let i = 0; i <= shortData; i += 1) blocks.forEach(({ part }) => i < part.length && result.push(part[i]));
  for (let i = 0; i < eccLength; i += 1) blocks.forEach(({ ecc }) => result.push(ecc[i]));
  return result;
}

// ----- drawing the squares -----

const MASKS = [
  (x, y) => (x + y) % 2,
  (x, y) => y % 2,
  (x) => x % 3,
  (x, y) => (x + y) % 3,
  (x, y) => (Math.floor(x / 3) + Math.floor(y / 2)) % 2,
  (x, y) => ((x * y) % 2) + ((x * y) % 3),
  (x, y) => (((x * y) % 2) + ((x * y) % 3)) % 2,
  (x, y) => (((x + y) % 2) + ((x * y) % 3)) % 2,
];

/** The fixed parts: the three big corner squares, the small alignment squares, the timing lines and the version. */
function drawFixedParts(version, size, set) {
  for (let i = 0; i < size; i += 1) {
    set(6, i, i % 2 === 0);
    set(i, 6, i % 2 === 0);
  }
  [[3, 3], [size - 4, 3], [3, size - 4]].forEach(([cx, cy]) => {
    for (let dy = -4; dy <= 4; dy += 1) {
      for (let dx = -4; dx <= 4; dx += 1) {
        const distance = Math.max(Math.abs(dx), Math.abs(dy));
        set(cx + dx, cy + dy, distance !== 2 && distance !== 4);
      }
    }
  });

  let spots = [];
  if (version >= 7) spots = [6, (size - 1) / 2, size - 7];
  else if (version >= 2) spots = [6, size - 7];
  const last = spots.length - 1;
  spots.forEach((cx, i) => {
    spots.forEach((cy, j) => {
      if ((i === 0 && j === 0) || (i === 0 && j === last) || (i === last && j === 0)) return; // the big corners
      for (let dy = -2; dy <= 2; dy += 1) {
        for (let dx = -2; dx <= 2; dx += 1) set(cx + dx, cy + dy, Math.max(Math.abs(dx), Math.abs(dy)) !== 1);
      }
    });
  });

  if (version >= 7) {
    let rest = version;
    for (let i = 0; i < 12; i += 1) rest = (rest << 1) ^ ((rest >>> 11) * 0x1f25);
    const bits = (version << 12) | rest;
    for (let i = 0; i < 18; i += 1) {
      const a = size - 11 + (i % 3);
      const b = Math.floor(i / 3);
      set(a, b, bit(bits, i));
      set(b, a, bit(bits, i));
    }
  }
}

/** Tells the scanner which error correction level and mask were used. Written twice. */
function drawFormat(mask, size, set) {
  const data = (LEVEL_H << 3) | mask;
  let rest = data;
  for (let i = 0; i < 10; i += 1) rest = (rest << 1) ^ ((rest >>> 9) * 0x537);
  const bits = ((data << 10) | rest) ^ 0x5412;

  for (let i = 0; i <= 5; i += 1) set(8, i, bit(bits, i));
  set(8, 7, bit(bits, 6));
  set(8, 8, bit(bits, 7));
  set(7, 8, bit(bits, 8));
  for (let i = 9; i < 15; i += 1) set(14 - i, 8, bit(bits, i));

  for (let i = 0; i < 8; i += 1) set(size - 1 - i, 8, bit(bits, i));
  for (let i = 8; i < 15; i += 1) set(8, size - 15 + i, bit(bits, i));
  set(8, size - 8, true);
}

/** Lower is easier to scan: punishes long runs, 2x2 blocks and shapes that look like a corner square. */
function penaltyOf(grid) {
  const rows = grid.map((row) => row.map(Number).join(''));
  const columns = grid.map((_, x) => grid.map((row) => Number(row[x])).join(''));
  let score = 0;
  [...rows, ...columns].forEach((line) => {
    (line.match(/0{5,}|1{5,}/g) || []).forEach((run) => {
      score += run.length - 2;
    });
    score += 40 * (line.match(/(?=10111010000|00001011101)/g) || []).length;
  });
  for (let y = 1; y < grid.length; y += 1) {
    for (let x = 1; x < grid.length; x += 1) {
      const value = grid[y][x];
      if (value === grid[y - 1][x] && value === grid[y][x - 1] && value === grid[y - 1][x - 1]) score += 3;
    }
  }
  return score;
}

/** The QR code as rows of true (black) and false (white), without the white border. null when the text is too long. */
export function qrMatrix(text) {
  const bytes = Array.from(new TextEncoder().encode(text));
  let version = 1;
  while (version <= MAX_VERSION && dataCodewords(version) * 8 < 4 + (version < 10 ? 8 : 16) + bytes.length * 8) version += 1;
  if (version > MAX_VERSION) return null;

  const size = version * 4 + 17;
  const grid = Array.from({ length: size }, () => Array(size).fill(false));
  const fixed = Array.from({ length: size }, () => Array(size).fill(false));
  const set = (x, y, dark) => {
    if (x < 0 || y < 0 || x >= size || y >= size) return;
    grid[y][x] = dark;
    fixed[y][x] = true;
  };
  drawFixedParts(version, size, set);
  drawFormat(0, size, set); // keeps these squares free, the real values come later

  // The data runs in a zigzag, two columns at a time, from the bottom right corner
  const codewords = addErrorCorrection(encodeData(bytes, version), version);
  let index = 0;
  for (let right = size - 1; right >= 1; right -= 2) {
    if (right === 6) right = 5;
    const upward = ((right + 1) & 2) === 0;
    for (let step = 0; step < size; step += 1) {
      const y = upward ? size - 1 - step : step;
      for (let j = 0; j < 2; j += 1) {
        const x = right - j;
        if (!fixed[y][x] && index < codewords.length * 8) {
          grid[y][x] = bit(codewords[index >>> 3], 7 - (index & 7));
          index += 1;
        }
      }
    }
  }

  const toggleMask = (mask) => {
    for (let y = 0; y < size; y += 1) {
      for (let x = 0; x < size; x += 1) if (!fixed[y][x] && MASKS[mask](x, y) === 0) grid[y][x] = !grid[y][x];
    }
  };
  let best = 0;
  let lowest = Infinity;
  MASKS.forEach((_, mask) => {
    toggleMask(mask);
    drawFormat(mask, size, set);
    const penalty = penaltyOf(grid);
    if (penalty < lowest) {
      lowest = penalty;
      best = mask;
    }
    toggleMask(mask); // a second time puts it back
  });
  toggleMask(best);
  drawFormat(best, size, set);
  return grid;
}

export const QR_BORDER = 4; // white squares around the code, scanners need them

/** Saves a clean PNG for printing: the QR code with the pet's name and tag code under it. */
export async function downloadTagPng({ url, name, tagCode }) {
  const matrix = qrMatrix(url);
  if (!matrix) throw new Error('The address of this pet page is too long for a QR code.');

  const total = matrix.length + QR_BORDER * 2;
  const cell = Math.floor(1024 / total);
  const width = cell * total;
  const canvas = document.createElement('canvas');
  canvas.width = width;
  canvas.height = width + 190;
  const ctx = canvas.getContext('2d');
  ctx.fillStyle = '#ffffff';
  ctx.fillRect(0, 0, canvas.width, canvas.height);
  ctx.fillStyle = '#000000';
  matrix.forEach((row, y) =>
    row.forEach((dark, x) => dark && ctx.fillRect((x + QR_BORDER) * cell, (y + QR_BORDER) * cell, cell, cell)),
  );

  ctx.textAlign = 'center';
  ctx.textBaseline = 'middle';
  const line = (text, weight, biggest, y) => {
    let size = biggest;
    do {
      ctx.font = `${weight} ${size}px system-ui, sans-serif`;
      size -= 2;
    } while (size > 20 && ctx.measureText(text).width > width - 80);
    ctx.fillText(text, width / 2, y);
  };
  // MODIFY: text under the QR is line(text, weight, size, y). For a third line also make canvas.height bigger.
  line(name?.trim() || 'My pet', 800, 76, width + 40);
  line(tagCode, 500, 48, width + 122);

  const blob = await new Promise((resolve) => {
    canvas.toBlob(resolve, 'image/png');
  });
  if (!blob) throw new Error('The picture could not be made. Please try again.');
  const href = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = href;
  link.download = `pettis-${tagCode}-qr.png`;
  document.body.appendChild(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(href), 1000);
}
