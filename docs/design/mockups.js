// Generates the Mandorla main-window mockups as a FigCraft command script.
// Usage: node mockups.js > out.json && figcraft-cli run out.json --out mandorla.figcraft
// One layout, three visual directions (token sets), each with the left and the right panel active.

const W = 1440, H = 900;

const DIRECTIONS = {
   A: {
      name: 'A · Calm', font: 'Inter',
      win: '#F3F4F6', card: '#FFFFFF', chrome: '#EBEDF0', border: '#E2E5EA',
      text: '#1B1F24', text2: '#5B6573', text3: '#98A2B3',
      accent: '#2F6FED', accentSoft: '#E6EEFD', onAccent: '#FFFFFF', marked: '#2F6FED',
      folder: '#F2B33D', radius: 10, shadow: '#1B1F2414',
   },
   B: {
      name: 'B · Editor (dark)', font: 'Inter',
      win: '#0F1115', card: '#171A20', chrome: '#0F1115', border: '#262A33',
      text: '#E6E9EF', text2: '#A3ABB9', text3: '#646C7C',
      accent: '#4F9DFF', accentSoft: '#1B2A40', onAccent: '#0B1220', marked: '#F5C451',
      folder: '#D9A94A', radius: 6, shadow: '#00000000',
   },
   C: {
      name: 'C · Warm', font: 'Inter',
      win: '#F4F1EB', card: '#FFFDF9', chrome: '#ECE7DE', border: '#E2DCD1',
      text: '#25211C', text2: '#6B645A', text3: '#A39C90',
      accent: '#D2603A', accentSoft: '#FBE7DE', onAccent: '#FFFFFF', marked: '#D2603A',
      folder: '#C9973A', radius: 14, shadow: '#3B2A1A12',
   },
};

// ---- icons: 24x24 stroke paths, absolute M/L/C/Z only, scaled by rewriting numbers ----
const ICON = {
   arrowRight: 'M4 12 L20 12 M14 6 L20 12 L14 18',
   arrowLeft: 'M20 12 L4 12 M10 6 L4 12 L10 18',
   copy: 'M9 9 L20 9 L20 20 L9 20 Z M5 15 L4 15 L4 4 L15 4 L15 5',
   move: 'M6 4 L14 4 L18 8 L18 20 L6 20 Z',
   folderPlus: 'M3 6 L9 6 L11 8 L21 8 L21 19 L3 19 Z M12 11 L12 16 M9.5 13.5 L14.5 13.5',
   rename: 'M4 20 L8 20 L19 9 L15 5 L4 16 Z M13 7 L17 11',
   trash: 'M4 7 L20 7 M9 7 L9 4 L15 4 L15 7 M6 7 L7 20 L17 20 L18 7',
   swap: 'M4 8 L20 8 M16 4 L20 8 L16 12 M20 16 L4 16 M8 12 L4 16 L8 20',
   mirror: 'M3 5 L10 5 L10 19 L3 19 Z M14 5 L21 5 L21 19 L14 19 Z',
   compare: 'M12 3 L12 21 M4 8 L9 8 M4 12 L9 12 M15 8 L20 8 M15 16 L20 16',
   eye: 'M2 12 C5 6 19 6 22 12 C19 18 5 18 2 12 Z M12 9.5 C13.4 9.5 14.5 10.6 14.5 12 C14.5 13.4 13.4 14.5 12 14.5 '
      + 'C10.6 14.5 9.5 13.4 9.5 12 C9.5 10.6 10.6 9.5 12 9.5 Z',
   edit: 'M12 4 L5 4 L5 19 L20 19 L20 12 M17 3 L21 7 L13 15 L9 15 L9 11 Z',
   terminal: 'M4 7 L9 12 L4 17 M12 18 L20 18',
   search: 'M10.5 4 C14.1 4 17 6.9 17 10.5 C17 14.1 14.1 17 10.5 17 C6.9 17 4 14.1 4 10.5 C4 6.9 6.9 4 10.5 4 Z '
      + 'M15.5 15.5 L20 20',
   chevRight: 'M9 6 L15 12 L9 18',
   chevDown: 'M6 9 L12 15 L18 9',
   folder: 'M3 5 L9 5 L11 7 L21 7 L21 19 L3 19 Z',
   file: 'M6 3 L14 3 L19 8 L19 21 L6 21 Z M14 3 L14 8 L19 8',
   drive: 'M3 14 L21 14 L21 19 L3 19 Z M5 14 L8 5 L16 5 L19 14',
   sliders: 'M4 6 L20 6 M4 12 L20 12 M4 18 L20 18 M8 4 L8 8 M15 10 L15 14 M10 16 L10 20',
   close: 'M6 6 L18 18 M18 6 L6 18',
   check: 'M5 12 L10 17 L19 7',
};

function scalePath(d, size) {
   const s = size / 24;
   return d.replace(/-?\d+(\.\d+)?/g, (n) => String(Math.round(parseFloat(n) * s * 100) / 100));
}

function icon(name, size, color, x, y, opts = {}) {
   const filled = opts.filled === true;
   const vec = {
      type: 'vector', name: name, x: 0, y: 0, path: scalePath(ICON[name], size),
      props: filled
         ? { fill: color, stroke: 'none' }
         : { fill: 'none', stroke: color, strokeWeight: opts.weight || 1.6, strokeCap: 'round', strokeJoin: 'round' },
   };
   return {
      type: 'frame', name: 'icon/' + name, x: x, y: y, width: size, height: size,
      props: { fill: 'none', clip: false }, children: [vec],
   };
}

function text(str, x, y, T, o = {}) {
   const n = {
      type: 'text', text: str, x: x, y: y, name: o.name || str,
      props: { fontFamily: T.font, fontSize: o.size || 13, fill: o.color || T.text, fontWeight: o.weight || 400 },
   };
   if (o.width) {
      n.width = o.width;
      n.props.textAlign = o.align || 'left';
   }
   return n;
}

// ---- data ----
const LEFT = {
   crumbs: ['C:', 'Users', 'dewald'], here: 'Projects',
   rows: [
      ['d', 'archive', '', 'Nov 02'], ['d', 'kwanzar', '', 'Dec 09'], ['d', 'mandorla', '', 'Dec 14'],
      ['d', 'meta', '', 'Dec 11'], ['d', 'resolver-mcp', '', 'Dec 03'],
      ['f', 'budget-2026.xlsx', '38 KB', 'Dec 01'], ['f', 'cover.png', '1.2 MB', 'Nov 28'],
      ['f', 'design-review.pdf', '2.4 MB', 'Dec 12'], ['f', 'notes.md', '4 KB', 'Dec 14'],
      ['f', 'setup.exe', '86 MB', 'Oct 17'],
   ],
   cursor: 2, marked: [6, 7, 8], footer: '3 marked · 3.6 MB', free: '212 GB free', used: 0.62,
};
const RIGHT = {
   crumbs: ['D:', 'Backup'], here: '2026',
   rows: [
      ['d', 'december', '', 'Dec 14'], ['d', 'november', '', 'Nov 30'], ['d', 'photos', '', 'Dec 10'],
      ['f', 'invoices.zip', '12 MB', 'Dec 02'], ['f', 'readme.txt', '1 KB', 'Jan 04'],
      ['f', 'report-q3.docx', '220 KB', 'Oct 05'],
   ],
   cursor: 2, marked: [], footer: '6 items', free: '1.4 TB free', used: 0.31,
};
const LEFT_TREE = [
   [0, 'drive', 'C:', 'open'], [1, 'folder', 'Program Files', 'closed'], [1, 'folder', 'Users', 'open'],
   [2, 'folder', 'dewald', 'open'], [3, 'folder', 'Desktop', 'closed'], [3, 'folder', 'Documents', 'closed'],
   [3, 'folder', 'Projects', 'open', true], [4, 'folder', 'archive', 'none'], [4, 'folder', 'kwanzar', 'closed'],
   [4, 'folder', 'mandorla', 'closed'], [4, 'folder', 'meta', 'closed'], [4, 'folder', 'resolver-mcp', 'closed'],
   [1, 'folder', 'Windows', 'closed'], [0, 'drive', 'D:', 'closed'], [0, 'drive', 'E:', 'closed'],
];
const RIGHT_TREE = [
   [0, 'drive', 'C:', 'closed'], [0, 'drive', 'D:', 'open'], [1, 'folder', 'Backup', 'open'],
   [2, 'folder', '2025', 'closed'], [2, 'folder', '2026', 'open', true], [3, 'folder', 'december', 'closed'],
   [3, 'folder', 'november', 'closed'], [3, 'folder', 'photos', 'closed'], [1, 'folder', 'Media', 'closed'],
   [0, 'drive', 'E:', 'closed'],
];

// ---- layout constants ----
const TOP = 48, BOTTOM = 36, GAP = 8, TREE_W = 212, BAR_W = 56;
const WORK_Y = TOP, WORK_H = H - TOP - BOTTOM;
const PANEL_W = (W - 2 * TREE_W - BAR_W - 6 * GAP) / 2;
const FRAME = 3; // the active frame width, ALWAYS reserved on every panel
const ROW_H = 30, HEAD_H = 46, COLS_H = 28, FOOT_H = 40;

function panel(T, data, active, x) {
   const inner = PANEL_W - 2 * FRAME;
   const kids = [];

   // breadcrumb header (auto layout)
   const crumbKids = [icon('drive', 16, active ? T.accent : T.text3, 0, 0)];
   data.crumbs.slice(1).concat([data.here]).forEach((c, i, arr) => {
      crumbKids.push(icon('chevRight', 12, T.text3, 0, 0));
      const last = i === arr.length - 1;
      crumbKids.push(text(c, 0, 0, T, { size: last ? 14 : 13, weight: last ? 600 : 400,
         color: last ? T.text : T.text2 }));
   });
   crumbKids.splice(1, 0, text(data.crumbs[0], 0, 0, T, { color: T.text2 }));
   kids.push({
      type: 'frame', name: 'header', x: FRAME, y: FRAME, width: inner, height: HEAD_H,
      props: { fill: active ? T.accentSoft : T.card, layout: 'horizontal', gap: 6, crossAlign: 'center',
         padding: [0, 14, 0, 14], cornerRadius: [T.radius - 2, T.radius - 2, 0, 0] },
      children: crumbKids,
   });

   // column header
   const colY = FRAME + HEAD_H;
   const sizeX = inner - 190, dateX = inner - 100;
   kids.push(text('Name', 44, colY + 8, T, { size: 11, color: T.text3 }));
   kids.push(text('Size', sizeX, colY + 8, T, { size: 11, color: T.text3, width: 70, align: 'right' }));
   kids.push(text('Modified', dateX, colY + 8, T, { size: 11, color: T.text3, width: 80, align: 'right' }));
   kids.push({ type: 'rectangle', name: 'rule', x: FRAME + 12, y: colY + COLS_H - 1, width: inner - 24, height: 1,
      props: { fill: T.border } });

   // rows
   data.rows.forEach((r, i) => {
      const y = colY + COLS_H + 4 + i * ROW_H;
      const isCursor = i === data.cursor;
      const isMarked = data.marked.includes(i);
      const onCursor = isCursor && active;
      const rowFill = onCursor ? T.accent : 'none';
      const rowStroke = isCursor && !active ? T.text3 : 'none';
      const nameColor = onCursor ? T.onAccent : isMarked ? T.marked : active ? T.text : T.text2;
      const metaColor = onCursor ? T.onAccent : T.text3;
      const rk = [];
      rk.push(r[0] === 'd'
         ? icon('folder', 18, onCursor ? T.onAccent : T.folder, 14, 6, { filled: true })
         : icon('file', 18, onCursor ? T.onAccent : T.text3, 14, 6));
      rk.push(text(r[1], 42, 7, T, { color: nameColor, weight: isMarked || onCursor ? 600 : 400 }));
      rk.push(text(r[2], sizeX - FRAME - 6, 8, T, { size: 12, color: metaColor, width: 70, align: 'right' }));
      rk.push(text(r[3], dateX - FRAME - 6, 8, T, { size: 12, color: metaColor, width: 80, align: 'right' }));
      if (isMarked) {
         rk.unshift({ type: 'rectangle', name: 'mark', x: 4, y: 7, width: 3, height: 16,
            props: { fill: T.marked, cornerRadius: 2 } });
      }
      kids.push({
         type: 'frame', name: 'row/' + r[1], x: FRAME + 6, y: y, width: inner - 12, height: ROW_H - 2,
         props: { fill: rowFill, stroke: rowStroke, strokeWeight: 1.5, strokeAlign: 'inside',
            cornerRadius: Math.min(T.radius - 2, 8), clip: false },
         children: rk,
      });
   });

   // footer: marked summary + free-space bar
   const fy = WORK_H - FRAME - FOOT_H;
   kids.push({ type: 'rectangle', name: 'rule', x: FRAME + 12, y: fy, width: inner - 24, height: 1,
      props: { fill: T.border } });
   const hasMarks = data.marked.length > 0;
   if (hasMarks) {
      kids.push(icon('check', 14, T.marked, 18, fy + 13, { weight: 2.2 }));
   }
   kids.push(text(data.footer, hasMarks ? 38 : 18, fy + 12, T, { size: 12, color: hasMarks ? T.marked : T.text3,
      weight: hasMarks ? 600 : 400 }));
   const barX = inner - 190;
   kids.push({ type: 'rectangle', name: 'disk', x: barX, y: fy + 18, width: 80, height: 5,
      props: { fill: T.border, cornerRadius: 3 } });
   kids.push({ type: 'rectangle', name: 'disk-used', x: barX, y: fy + 18, width: Math.round(80 * data.used), height: 5,
      props: { fill: active ? T.accent : T.text3, cornerRadius: 3 } });
   kids.push(text(data.free, barX + 88, fy + 12, T, { size: 12, color: T.text3 }));

   return {
      type: 'frame', name: active ? 'panel (active)' : 'panel', x: x, y: WORK_Y, width: PANEL_W, height: WORK_H,
      props: {
         fill: T.card, cornerRadius: T.radius, clip: true,
         stroke: active ? T.accent : T.card, strokeWeight: FRAME, strokeAlign: 'inside',
         effects: [{ type: 'dropShadow', color: T.shadow, offset: [0, 1], radius: 3 }],
      },
      children: kids,
   };
}

function tree(T, items, activeSide, x) {
   const kids = items.map((it, i) => {
      const [lvl, kind, label, state, current] = it;
      const y = 8 + i * 28;
      const rk = [];
      const ix = 8 + lvl * 14;
      if (state === 'open' || state === 'closed') {
         rk.push(icon(state === 'open' ? 'chevDown' : 'chevRight', 12, T.text3, ix, 8));
      }
      rk.push(kind === 'drive'
         ? icon('drive', 16, current && activeSide ? T.accent : T.text2, ix + 16, 6)
         : icon('folder', 16, T.folder, ix + 16, 6, { filled: true }));
      rk.push(text(label, ix + 38, 6, T, { size: 13, color: current ? (activeSide ? T.accent : T.text) : T.text2,
         weight: current ? 600 : 400 }));
      return {
         type: 'frame', name: 'node/' + label, x: 0, y: y, width: TREE_W, height: 26,
         props: { fill: current ? (activeSide ? T.accentSoft : T.chrome) : 'none',
            cornerRadius: Math.min(T.radius - 2, 8), clip: false },
         children: rk,
      };
   });
   return { type: 'frame', name: 'tree', x: x, y: WORK_Y, width: TREE_W, height: WORK_H,
      props: { fill: 'none' }, children: kids };
}

function toolbar(T, leftActive, x) {
   const dir = leftActive ? 'arrowRight' : 'arrowLeft';
   const btn = (name, ico, o = {}) => {
      const size = o.tall ? 56 : 40;
      const ch = [];
      if (o.tall) {
         ch.push(icon(ico, 20, o.fg, 10, 8));
         ch.push(icon(dir, 16, o.fg, 12, 32, { weight: 2 }));
      } else {
         ch.push(icon(ico, 20, o.fg || T.text2, 10, 10));
      }
      return { type: 'frame', name: 'btn/' + name, width: 40, height: size,
         props: { fill: o.bg || 'none', cornerRadius: Math.min(T.radius, 12) }, children: ch };
   };
   const sep = () => ({ type: 'rectangle', name: 'sep', width: 24, height: 1, props: { fill: T.border } });
   const kids = [
      btn('copy', 'copy', { tall: true, bg: T.accent, fg: T.onAccent }),
      btn('move', 'move', { tall: true, bg: T.accentSoft, fg: T.accent }),
      sep(),
      btn('new-folder', 'folderPlus'), btn('rename', 'rename'), btn('delete', 'trash'),
      sep(),
      btn('swap', 'swap'), btn('mirror', 'mirror'), btn('compare', 'compare'),
      sep(),
      btn('view', 'eye'), btn('edit', 'edit'), btn('terminal', 'terminal'),
   ];
   return {
      type: 'frame', name: 'center toolbar', x: x, y: WORK_Y, width: BAR_W, height: WORK_H,
      props: { fill: T.card, cornerRadius: BAR_W / 2, layout: 'vertical', gap: 6, crossAlign: 'center',
         mainAlign: 'center', padding: [8, 8, 8, 8], stroke: T.border, strokeWeight: 1, strokeAlign: 'inside' },
      children: kids,
   };
}

function topbar(T) {
   const kids = [
      { type: 'ellipse', name: 'logo-l', x: 16, y: 14, width: 20, height: 20,
         props: { fill: 'none', stroke: T.accent, strokeWeight: 2 } },
      { type: 'ellipse', name: 'logo-r', x: 26, y: 14, width: 20, height: 20,
         props: { fill: 'none', stroke: T.accent, strokeWeight: 2 } },
      {
         type: 'frame', name: 'palette', x: (W - 420) / 2, y: 9, width: 420, height: 30,
         props: { fill: T.card, stroke: T.border, strokeWeight: 1, strokeAlign: 'inside', cornerRadius: 15 },
         children: [
            icon('search', 16, T.text3, 12, 7),
            text('Search files or run a command', 36, 7, T, { size: 13, color: T.text3 }),
            text('Ctrl ⇧ P', 340, 8, T, { size: 11, color: T.text3, width: 64, align: 'right' }),
         ],
      },
      icon('sliders', 18, T.text2, W - 34, 15),
   ];
   return { type: 'frame', name: 'top bar', x: 0, y: 0, width: W, height: TOP, props: { fill: 'none' },
      children: kids };
}

function statusbar(T, leftActive) {
   const target = leftActive ? 'D:\\Backup\\2026' : 'C:\\Users\\dewald\\Projects';
   const y = H - BOTTOM;
   return {
      type: 'frame', name: 'status', x: 0, y: y, width: W, height: BOTTOM, props: { fill: 'none' },
      children: [
         {
            type: 'frame', name: 'operation', x: GAP, y: 4, width: 520, height: 28,
            props: { fill: T.card, cornerRadius: 14, stroke: T.border, strokeWeight: 1, strokeAlign: 'inside' },
            children: [
               icon(leftActive ? 'arrowRight' : 'arrowLeft', 14, T.accent, 12, 7, { weight: 2 }),
               text('Copying 3 items  →  ' + target, 32, 6, T, { size: 12, color: T.text2 }),
               { type: 'rectangle', name: 'track', x: 300, y: 12, width: 150, height: 4,
                  props: { fill: T.border, cornerRadius: 2 } },
               { type: 'rectangle', name: 'progress', x: 300, y: 12, width: 63, height: 4,
                  props: { fill: T.accent, cornerRadius: 2 } },
               text('42%', 458, 6, T, { size: 12, color: T.text2 }),
               icon('close', 12, T.text3, 498, 8),
            ],
         },
         {
            type: 'frame', name: 'keys-hint', x: W - GAP - 28, y: 6, width: 24, height: 22,
            props: { fill: T.card, stroke: T.border, strokeWeight: 1, strokeAlign: 'inside', cornerRadius: 6 },
            children: [text('?', 0, 3, T, { size: 12, weight: 600, color: T.text2, width: 24, align: 'center' })],
         },
      ],
   };
}

function windowFrame(T, leftActive, px, py) {
   let x = GAP;
   const treeL = tree(T, LEFT_TREE, leftActive, x); x += TREE_W + GAP;
   const panL = panel(T, LEFT, leftActive, x); x += PANEL_W + GAP;
   const bar = toolbar(T, leftActive, x); x += BAR_W + GAP;
   const panR = panel(T, RIGHT, !leftActive, x); x += PANEL_W + GAP;
   const treeR = tree(T, RIGHT_TREE, !leftActive, x);
   return {
      type: 'frame', name: T.name + (leftActive ? ' — left active' : ' — right active'),
      x: px, y: py, width: W, height: H,
      props: { fill: T.win, clip: true },
      children: [topbar(T), treeL, panL, bar, panR, treeR, statusbar(T, leftActive)],
   };
}

const script = [];
Object.values(DIRECTIONS).forEach((T, i) => {
   script.push({ command: 'node.create', params: windowFrame(T, true, i * (W + 120), 0) });
   script.push({ command: 'node.create', params: windowFrame(T, false, i * (W + 120), H + 120) });
});
process.stdout.write(JSON.stringify(script));
