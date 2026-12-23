// Generates docs/design/mandorla.figcraft: the main window, and its other states.
// Usage, from this folder:
//    node mockups.js > out.json
//    figcraft-cli run out.json --out mandorla.figcraft
// Colours are read from the app's stylesheets and become variables with a Light and a Dark mode, so the design and
// the app always have the same ones.

const fs = require('fs');
const path = require('path');

const W = 1440, H = 900, SPACE = 120;
const STYLES = path.join(__dirname, '../../mandorla-ui/src/main/resources/com/devlambda/mandorla/ui/css');
const COLLECTION = 'Colours';

function stylesheet(name) {
   const colours = {};
   const css = fs.readFileSync(path.join(STYLES, name), 'utf8');
   for (const [, token, value] of css.matchAll(/-mnd-([a-z0-9-]+):\s*([^;]+);/g)) {
      colours[token] = hex(value.trim());
   }
   return colours;
}

function hex(value) {
   const rgba = value.match(/^rgba\((\d+), (\d+), (\d+), ([\d.]+)\)$/);
   if (value === 'transparent') {
      return '#00000000';
   }
   return rgba === null ? value : '#' + [rgba[1], rgba[2], rgba[3], Math.round(rgba[4] * 255)]
      .map((n) => Number(n).toString(16).padStart(2, '0')).join('').toUpperCase();
}

const LIGHT = stylesheet('light.css'), DARK = stylesheet('dark.css');
const colour = (token) => ({ $var: token });
const T = {
   font: 'Segoe UI', radius: 10,
   win: colour('win'), card: colour('card'), chrome: colour('chrome'), border: colour('border'),
   text: colour('text'), text2: colour('text2'), text3: colour('text3'),
   create: colour('create'), change: colour('change'),
   accent: colour('accent'), accentSoft: colour('accent-soft'), onAccent: colour('on-accent'),
   marked: colour('marked'), folder: colour('folder'), danger: colour('danger'), dangerFill: colour('danger-fill'),
};

// ---- icons: 24x24 stroke paths, absolute M/L/C/Z only, scaled by rewriting numbers ----
// The outline that every icon of a kind of file starts with.
const FILE = 'M6 3 L14 3 L19 8 L19 21 L6 21 Z M14 3 L14 8 L19 8';

// The icon of a file by its name, as core.fs.FileKind tells it (only the extensions the mockups use).
function kindIcon(name) {
   const lower = name.toLowerCase();
   if (/\.(zip|jar|7z|tar|tgz|tar\.gz|tar\.bz2|tar\.xz)$/.test(lower)) return 'file-archive';
   const dot = lower.lastIndexOf('.');
   const ext = dot > 0 ? lower.slice(dot + 1) : '';
   const kinds = {
      'file-picture': ['jpg', 'jpeg', 'png', 'gif', 'svg', 'heic', 'webp', 'raw', 'psd'],
      'file-video': ['mp4', 'mov', 'mkv'], 'file-audio': ['mp3', 'wav', 'flac'],
      'file-document': ['doc', 'docx', 'odt'], 'file-sheet': ['xls', 'xlsx', 'csv'], 'file-slides': ['ppt', 'pptx'],
      'file-pdf': ['pdf'], 'file-code': ['java', 'js', 'ts', 'py', 'sh', 'html', 'css', 'json', 'xml', 'yml', 'yaml'],
      'file-text': ['txt', 'md', 'log', 'ini'], 'file-program': ['exe', 'msi', 'dll', 'deb'],
   };
   return Object.keys(kinds).find((k) => kinds[k].includes(ext)) || 'file';
}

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
   invert: 'M3 3 L11 3 L11 11 L3 11 Z M5 7 L6.5 8.5 L9 5.5 M13 13 L21 13 L21 21 L13 21 Z '
      + 'M14 7 L20 7 M17.5 4.5 L20 7 L17.5 9.5 M10 17 L4 17 M6.5 14.5 L4 17 L6.5 19.5',
   eye: 'M2 12 C5 6 19 6 22 12 C19 18 5 18 2 12 Z M12 9.5 C13.4 9.5 14.5 10.6 14.5 12 C14.5 13.4 13.4 14.5 12 14.5 '
      + 'C10.6 14.5 9.5 13.4 9.5 12 C9.5 10.6 10.6 9.5 12 9.5 Z',
   edit: 'M12 4 L5 4 L5 19 L20 19 L20 12 M17 3 L21 7 L13 15 L9 15 L9 11 Z',
   terminal: 'M4 7 L9 12 L4 17 M12 18 L20 18',
   search: 'M10.5 4 C14.1 4 17 6.9 17 10.5 C17 14.1 14.1 17 10.5 17 C6.9 17 4 14.1 4 10.5 C4 6.9 6.9 4 10.5 4 Z '
      + 'M15.5 15.5 L20 20',
   chevRight: 'M9 6 L15 12 L9 18',
   chevDown: 'M6 9 L12 15 L18 9',
   folder: 'M3 5 L9 5 L11 7 L21 7 L21 19 L3 19 Z',
   file: FILE,
   'file-picture': FILE + ' M8.5 18.5 L11.5 14 L13.5 16.5 L15 15 L16.5 18.5 Z M10 11 L10.2 11',
   'file-video': FILE + ' M10.5 12 L15.5 15 L10.5 18 Z',
   'file-audio': FILE + ' M11 18 L11 12 L16 11 L16 17 M11 18 C11 18.6 10.6 19 10 19 C9.4 19 9 18.6 9 18 '
      + 'C9 17.4 9.4 17 10 17 C10.6 17 11 17.4 11 18 Z M16 17 C16 17.6 15.6 18 15 18 C14.4 18 14 17.6 14 17 '
      + 'C14 16.4 14.4 16 15 16 C15.6 16 16 16.4 16 17 Z',
   'file-archive': FILE + ' M11 5 L12 5 M11 7.5 L12 7.5 M11 10 L12 10 M10.5 13 L12.5 13 L12.5 16.5 L10.5 16.5 Z',
   'file-document': FILE + ' M9 11.5 L13 11.5 M9 15 L16 15 M9 18 L16 18',
   'file-sheet': FILE + ' M8.5 12 L16.5 12 M8.5 15.25 L16.5 15.25 M8.5 18.5 L16.5 18.5 M12.5 12 L12.5 18.5',
   'file-slides': FILE + ' M12.5 11 L12.5 15 L16.5 15 C16.5 17.2 14.7 19 12.5 19 C10.3 19 8.5 17.2 8.5 15 '
      + 'C8.5 12.8 10.3 11 12.5 11 Z',
   'file-pdf': FILE + ' M10 11 L15 11 L15 19 L12.5 17 L10 19 Z',
   'file-code': FILE + ' M10.5 12 L8.5 14.75 L10.5 17.5 M14.5 12 L16.5 14.75 L14.5 17.5',
   'file-text': FILE + ' M9 12 L16 12 M9 15 L16 15 M9 18 L13 18',
   'file-program': FILE + ' M13.5 10.5 L10.5 15 L14 15 L11.5 19.5',
   drive: 'M3 14 L21 14 L21 19 L3 19 Z M5 14 L8 5 L16 5 L19 14',
   server: 'M4 4 L20 4 L20 11 L4 11 Z M4 13 L20 13 L20 20 L4 20 Z M7.5 7.5 L8 7.5 M7.5 16.5 L8 16.5',
   sliders: 'M4 6 L20 6 M4 12 L20 12 M4 18 L20 18 M8 4 L8 8 M15 10 L15 14 M10 16 L10 20',
   close: 'M6 6 L18 18 M18 6 L6 18',
   check: 'M5 12 L10 17 L19 7',
   lock: 'M6 11 L18 11 L18 20 L6 20 Z M8.5 11 L8.5 8 C8.5 5.8 10 4 12 4 C14 4 15.5 5.8 15.5 8 L15.5 11',
   undo: 'M9 5 L4 10 L9 15 M4 10 L14 10 C17.3 10 20 12.2 20 15 C20 17.8 17.3 20 14 20 L10 20',
   star: 'M12 3.5 L14.6 9 L20.6 9.7 L16.2 13.8 L17.4 19.8 L12 16.8 L6.6 19.8 L7.8 13.8 L3.4 9.7 L9.4 9 Z',
   clock: 'M12 4 C16.4 4 20 7.6 20 12 C20 16.4 16.4 20 12 20 C7.6 20 4 16.4 4 12 C4 7.6 7.6 4 12 4 Z M12 8 L12 12 L15 14',
   warning: 'M12 4 L21 20 L3 20 Z M12 10 L12 14.5 M12 17 L12 17.2',
   properties: 'M9 6 L20 6 M9 12 L20 12 M9 18 L20 18 M4.5 6 L5 6 M4.5 12 L5 12 M4.5 18 L5 18',
   chart: 'M4 20 L20 20 M7 16 L7 11 M12 16 L12 5 M17 16 L17 9',
   groups: 'M4 5 L12 5 M8 9 L20 9 M8 12.5 L20 12.5 M4 16.5 L12 16.5 M8 20 L20 20',
   minimize: 'M6 12 L18 12',
   maximize: 'M6 6 L18 6 L18 18 L6 18 Z',
   fullScreen: 'M14 10 L20 4 M15 4 L20 4 L20 9 M10 10 L4 4 M9 4 L4 4 L4 9 M14 14 L20 20 M20 15 L20 20 L15 20 '
      + 'M10 14 L4 20 M4 15 L4 20 L9 20',
   screen: 'M3 5 L21 5 L21 16 L3 16 Z M12 16 L12 20 M8 20 L16 20',
   sun: 'M12 8 C14.2 8 16 9.8 16 12 C16 14.2 14.2 16 12 16 C9.8 16 8 14.2 8 12 C8 9.8 9.8 8 12 8 Z M12 2.5 L12 5 '
      + 'M12 19 L12 21.5 M2.5 12 L5 12 M19 12 L21.5 12 M5.3 5.3 L7 7 M17 17 L18.7 18.7 M5.3 18.7 L7 17 M17 7 L18.7 5.3',
   moon: 'M20 14 C18.8 14.6 17.4 15 16 15 C11.6 15 8.5 11.9 8.5 7.8 C8.5 6.4 8.9 5.1 9.6 4 C6.3 5 4 8 4 11.8 '
      + 'C4 16.6 7.8 20 12.3 20 C15.8 20 18.8 17.6 20 14 Z',
};

function scalePath(d, size) {
   const s = size / 24;
   return d.replace(/-?\d+(\.\d+)?/g, (n) => String(Math.round(parseFloat(n) * s * 100) / 100));
}

function icon(name, size, color, x, y, opts = {}) {
   const filled = opts.filled === true;
   const line = { fill: 'none', stroke: color, strokeWeight: opts.weight || 1.6, strokeCap: 'round', strokeJoin: 'round' };
   const vec = {
      type: 'vector', name: name, x: 0, y: 0, path: scalePath(ICON[name], size),
      props: filled
         ? { fill: color, stroke: 'none' }
         : line,
   };
   return {
      type: 'frame', name: 'icon/' + name, x: x, y: y, width: size, height: size,
      props: { fill: 'none', clip: false }, children: [vec],
   };
}

function text(str, x, y, T, o = {}) {
   const n = {
      type: 'text', text: str, x: x, y: y, name: o.name || str,
      props: { fontFamily: o.font || T.font, fontSize: o.size || 13, fill: o.color || T.text, fontWeight: o.weight || 400 },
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
      ['f', 'readme.txt', '2 KB', 'Dec 14'], ['f', 'setup.exe', '86 MB', 'Oct 17'],
   ],
   cursor: 2, marked: [], favourite: true, footer: '11 items', free: '212 GB free', used: 0.62,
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
// A folder on Linux: rows have a mode, and the footer the owner of the file at the cursor.
const UNIX = {
   crumbs: ['/', 'srv'], here: 'www',
   rows: [
      ['d', 'html', '', 'Dec 12', 'rwxr-xr-x'], ['d', 'shared', '', 'Dec 10', 'rwxrwsr-x'],
      ['f', 'deploy.sh', '1 KB', 'Dec 11', 'rwxr-x---'], ['f', 'index.php', '4 KB', 'Dec 12', 'rw-r--r--'],
      ['f', 'robots.txt', '1 KB', 'Nov 30', 'rw-r--r--'],
   ],
   cursor: 2, marked: [], favourite: false, footer: '5 items', owner: 'deploy:www-data', free: '48 GB free', used: 0.4,
};
const UNIX_TREE = [
   [0, 'drive', '/', 'open'], [1, 'folder', 'etc', 'closed'], [1, 'folder', 'home', 'closed'],
   [1, 'folder', 'srv', 'open'], [2, 'folder', 'www', 'open', true], [3, 'folder', 'html', 'closed'],
   [3, 'folder', 'shared', 'none'], [1, 'folder', 'usr', 'closed'], [1, 'folder', 'var', 'closed'],
];
// The same folder on a server.
const SERVER = { ...UNIX, crumbs: ['web01', 'srv'], icon: 'server', remote: true };
const SERVER_TREE = [
   [0, 'drive', 'C:', 'closed'], [0, 'drive', 'D:', 'closed'], [0, 'drive', 'E:', 'closed'],
   ...UNIX_TREE.map((node, i) => i === 0 ? [0, 'server', 'web01', 'open'] : node),
];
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
const SETTINGS_X = W - 218;
const ROW_H = 30, HEAD_H = 46, COLS_H = 28, FOOT_H = 40, FILTER_H = 28;

function panel(T, data, active, x, preview, sheet, stats) {
   const inner = PANEL_W - 2 * FRAME;
   const kids = [];

   // breadcrumb header (auto layout)
   const crumbKids = [icon(data.icon || 'drive', 16, active ? T.accent : T.text3, 0, 0)];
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
   kids.push(icon('star', 16, data.favourite ? T.folder : T.text3, inner - 34, FRAME + 15, { filled: data.favourite }));
   if (preview) {
      kids.push(...previewOf(T, preview, inner));
   } else if (sheet) {
      kids.push(...propertiesOf(T, sheet, inner));
   } else if (stats) {
      kids.push(...statisticsOf(T, stats, inner));
   } else {
      kids.push(...list(T, data, active, inner));
   }
   kids.push(...footer(T, data, active, inner));

   return {
      type: 'frame', name: active ? 'panel (active)' : 'panel', x: x, y: WORK_Y, width: PANEL_W, height: WORK_H,
      props: {
         fill: T.card, cornerRadius: T.radius, clip: true,
         stroke: active ? T.accent : T.card, strokeWeight: FRAME, strokeAlign: 'inside',
      },
      children: kids,
   };
}

function list(T, data, active, inner) {
   const kids = [];
   const colY = FRAME + HEAD_H;
   const unix = data.rows.some((r) => r[4]);
   const sizeX = inner - 190 - (unix ? 80 : 0), dateX = inner - 100 - (unix ? 80 : 0), modeX = inner - 85;
   // The button that groups the panel, above the icons.
   kids.push(icon('groups', 14, T.text3, 33, colY + 7));
   kids.push(text('Name', 67, colY + 6, T, { size: 11, color: T.text3 }));
   kids.push({ type: 'vector', name: 'sorted', x: 102, y: colY + 10, path: 'M0 8 L4.5 0 L9 8 Z',
      props: { fill: T.text3, stroke: 'none' } });
   kids.push(text('Size', sizeX, colY + 6, T, { size: 11, color: T.text3, width: 70, align: 'right' }));
   kids.push(text('Modified', dateX, colY + 6, T, { size: 11, color: T.text3, width: 80, align: 'right' }));
   if (unix) {
      kids.push(text('Mode', modeX, colY + 6, T, { size: 11, color: T.text3 }));
   }
   kids.push({ type: 'rectangle', name: 'rule', x: FRAME + 12, y: colY + COLS_H - 1, width: inner - 24, height: 1,
      props: { fill: T.border } });
   if (data.filter) {
      kids.push(filterBar(T, data.filter, active, inner, colY + COLS_H + 3));
   }
   const rowsY = colY + COLS_H + 4 + (data.filter ? FILTER_H + 2 : 0);
   const fits = Math.floor((WORK_H - FRAME - FOOT_H - rowsY) / ROW_H);

   // rows
   data.rows.slice(0, fits).forEach((r, i) => {
      const y = rowsY + i * ROW_H;
      const isCursor = i === data.cursor;
      const isMarked = data.marked.includes(i);
      const onCursor = isCursor && active;
      const rowFill = onCursor ? T.accent : 'none';
      const rowStroke = isCursor && !active ? T.text3 : 'none';
      const nameColor = onCursor ? T.onAccent : isMarked ? T.marked : active ? T.text : T.text2;
      const metaColor = onCursor ? T.onAccent : T.text3;
      const rk = [];
      rk.push(r[0] === 'd'
         ? icon('folder', 18, onCursor ? T.onAccent : T.folder, 23, 5, { filled: true })
         : icon(kindIcon(r[1]), 18, onCursor ? T.onAccent : T.text3, 23, 5));
      const name = text(r[1], 0, 0, T, { color: nameColor, weight: isMarked || onCursor ? 600 : 400 });
      // From a subfolder: its folder, relative to the panel's, dimmed before the name.
      rk.push(r[5]
         ? { type: 'frame', name: 'name', x: 51, y: 5, height: 18, props: { fill: 'none', layout: 'horizontal',
            sizingH: 'hug' }, children: [text(r[5], 0, 0, T, { color: onCursor ? T.onAccent : T.text3 }), name] }
         : { ...name, x: 51, y: 5 });
      rk.push(text(r[2], sizeX - FRAME - 6, 6, T, { size: 12, color: metaColor, width: 70, align: 'right' }));
      rk.push(text(r[3], dateX - FRAME - 6, 6, T, { size: 12, color: metaColor, width: 80, align: 'right' }));
      if (unix) {
         rk.push(text(r[4], modeX - FRAME - 6, 7, T, { size: 12, font: 'Consolas', color: metaColor,
            weight: onCursor ? 700 : 400 }));
      }
      if (isMarked) {
         rk.unshift({ type: 'rectangle', name: 'mark', x: 4, y: 7, width: 3, height: 16,
            props: { fill: onCursor ? T.onAccent : T.marked, cornerRadius: 2 } });
      }
      kids.push({
         type: 'frame', name: 'row/' + r[1], x: FRAME + 6, y: y, width: inner - 12, height: ROW_H - 2,
         props: { fill: rowFill, stroke: rowStroke, strokeWeight: 1.5, strokeAlign: 'inside',
            cornerRadius: Math.min(T.radius - 2, 8), clip: false },
         children: rk,
      });
   });

   return kids;
}

// What F3 shows in place of the list in the opposite panel.
function previewOf(T, preview, inner) {
   const y = FRAME + HEAD_H;
   return [
      icon(kindIcon(preview.name), 18, T.text3, 28, y + 11),
      text(preview.name, 57, y + 10, T, { weight: 600 }),
      text(preview.size, inner - 130, y + 11, T, { size: 12, color: T.text3, width: 70, align: 'right' }),
      icon('close', 14, T.text3, inner - 38, y + 13),
      { type: 'rectangle', name: 'rule', x: FRAME + 12, y: y + 39, width: inner - 24, height: 1, props: { fill: T.border } },
      ...preview.lines.map((line, i) => text(line || ' ', 17, y + 48 + i * 19, T, { font: 'Consolas', name: 'line' })),
   ];
}

// What F9 shows in place of the list in the opposite panel. A row is [label, value, options]:
// `edit` makes the value a button, `flags` a row of toggles (filled: set, tinted: the marked files differ).
function propertiesOf(T, sheet, inner) {
   const y0 = FRAME + HEAD_H;
   const symbol = { folder: [T.folder, { filled: true }], check: [T.marked, { weight: 2.2 }], file: [T.text3, {}] };
   const kids = [
      icon(sheet.icon, 18, symbol[sheet.icon][0], 28, y0 + 11, symbol[sheet.icon][1]),
      text(sheet.name, 57, y0 + 10, T, { weight: 600 }),
      text(sheet.detail, inner - 230, y0 + 11, T, { size: 12, color: T.text3, width: 170, align: 'right' }),
      icon('close', 14, T.text3, inner - 38, y0 + 13),
      { type: 'rectangle', name: 'rule', x: FRAME + 12, y: y0 + 39, width: inner - 24, height: 1,
         props: { fill: T.border } },
   ];
   const chip = (str, x, y, o = {}) => {
      let fill = T.chrome, fg = o.icon ? T.text : T.text3;
      if (o.on) {
         fill = T.accent;
         fg = T.onAccent;
      } else if (o.mixed) {
         fill = T.accentSoft;
         fg = T.text;
      }
      return { type: 'frame', name: 'button/' + str, x: x, y: y, height: 26,
      props: { fill: fill, cornerRadius: 8, layout: 'horizontal',
         gap: 6, crossAlign: 'center', padding: [0, 9, 0, 9], sizingH: 'hug' },
      children: [...(o.icon ? [icon(o.icon, 13, T.text2, 0, 0)] : []),
         text(str, 0, 0, T, { size: 12, font: o.mono ? 'Consolas' : T.font, color: fg })] };
   };
   let y = y0 + 54;
   sheet.sections.forEach(([heading, rows]) => {
      kids.push(text(heading, 17, y, T, { size: 11, weight: 600, color: T.text3 }));
      y += 22;
      rows.forEach(([name, value, o = {}]) => {
         kids.push(text(name, 17, y + 4, T, { color: T.text2 }));
         if (o.flags) {
            let x = 134;
            o.flags.forEach(([flag, state]) => {
               kids.push(chip(flag, x, y, { on: state === true, mixed: state === 'mixed' }));
               x += flag.length * 7 + 26;
            });
         } else if (o.edit) {
            kids.push(chip(value, 134, y, { icon: o.edit, mono: o.mono }));
         } else {
            kids.push(text(value, 134, y + 4, T, { font: o.mono ? 'Consolas' : T.font,
               color: o.dim ? T.text3 : T.text }));
         }
         y += 31;
      });
      y += 12;
   });
   return kids;
}

// Below the column titles while the list is filtered: how much of it is shown, by what, and a way out.
function filterBar(T, filter, active, inner, y) {
   return {
      type: 'frame', name: 'filter bar', x: FRAME + 6, y: y, width: inner - 12, height: FILTER_H,
      props: { fill: active ? T.accentSoft : T.chrome, cornerRadius: 8 },
      children: [
         icon('chart', 14, active ? T.accent : T.text3, 10, 6),
         { type: 'frame', name: 'what', x: 32, y: 5, height: 18, props: { fill: 'none', layout: 'horizontal', gap: 8,
            sizingH: 'hug' }, children: [text(filter.count, 0, 0, T, { size: 12, weight: 600 }),
            text(filter.by, 0, 0, T, { size: 12, color: T.text2 })] },
         icon('close', 12, T.text2, inner - 36, 8),
      ],
   };
}

// What F12 shows in place of the list in the opposite panel: the active panel's folder as linked histograms,
// with the boxes for name and extensions above. Brushes and boxes filter the active panel.
function statisticsOf(T, s, inner) {
   const y0 = FRAME + HEAD_H;
   const chip = (str, ico, x, y, on) => ({ type: 'frame', name: 'button/' + str, x: x, y: y, height: 24,
      props: { fill: on ? T.accent : T.chrome, cornerRadius: 8, layout: 'horizontal', gap: 5, crossAlign: 'center',
         padding: [0, 8, 0, 8], sizingH: 'hug' },
      children: [icon(ico, 13, on ? T.onAccent : T.text2, 0, 0), text(str, 0, 0, T, { size: 12,
         color: on ? T.onAccent : T.text2 })] });
   const field = (str, hint, x, width, focused) => ({ type: 'frame', name: 'field/' + hint, x: x, y: y0 + 50,
      width: width, height: 30, props: { fill: T.win, cornerRadius: 8, stroke: focused ? T.accent : 'none',
         strokeWeight: 1.5, strokeAlign: 'inside' },
      children: [icon('search', 14, T.text3, 9, 8), text(str || hint, 30, 6, T, { color: str ? T.text : T.text3 })] });
   const kids = [
      icon('chart', 18, T.text2, 28, y0 + 11),
      text(s.name, 57, y0 + 10, T, { weight: 600 }),
      text(s.detail, inner - 336, y0 + 11, T, { size: 12, color: T.text3, width: 180, align: 'right' }),
      s.counting
         ? chip('Stop', 'close', inner - 148, y0 + 8, false)
         : chip('Subfolders', 'folder', inner - 148, y0 + 8, s.subfolders),
      icon('close', 14, T.text3, inner - 38, y0 + 13),
      { type: 'rectangle', name: 'rule', x: FRAME + 12, y: y0 + 39, width: inner - 24, height: 1,
         props: { fill: T.border } },
      field(s.query, 'Name', 17, 250, true),
      field(s.extensions, 'Extensions', 275, inner - 17 - 275, false),
   ];
   kids.push(...histograms(T, s, inner, y0 + 92, WORK_H - FRAME - FOOT_H - 4));
   return kids;
}

// ---- linked histograms (crossfiltering): one histogram per dimension, stacked top to bottom. A brush on one keeps
// the entries in its range; the brushes of all dimensions and the boxes must agree (AND). Each histogram is counted
// again from what the others let through and scaled to its own largest column. A brushed one ignores its own brush,
// so that it shows what could be brushed: columns inside the brush in the accent, outside in grey.
const LOG_SIZE = 10; // 1 B … 10 GB
const AGE_MAX = Math.log10(5 * 8760 + 1); // in hours: now … 5 years
const SIZE_TICKS = [['0 B', 1], ['1 KB', 1e3], ['1 MB', 1e6], ['1 GB', 1e9]];
const AGE_TICKS = [['5 y', 43800], ['1 y', 8760], ['1 mo', 720], ['1 wk', 168], ['1 d', 24], ['now', 0]];
const DEPTHS = ['0', '1', '2', '3', '4', '≥ 5'];
const SLOT = 40; // the place at the start of an axis for no value: folders on Size, times not known
const BINS = 22;

function axesOf(s) {
   const axes = [
      { key: 'size', label: 'Size', kind: 'size', none: '–', ticks: SIZE_TICKS },
      { key: 'type', label: 'Type', kind: 'category', values: s.types },
      { key: 'modified', label: 'Modified', kind: 'age', none: '?', ticks: AGE_TICKS },
      { key: 'created', label: 'Created', kind: 'age', none: '?', ticks: AGE_TICKS },
      { key: 'accessed', label: 'Accessed', kind: 'age', none: '?', ticks: AGE_TICKS },
   ];
   if (s.subfolders) {
      axes.push({ key: 'depth', label: 'Depth', kind: 'category', values: DEPTHS });
   }
   return axes;
}

// Where `value` lies on axis `a`, which runs from x0 to x1.
function position(a, value, x0, x1) {
   if (a.kind === 'category') {
      const v = typeof value === 'number' ? DEPTHS[Math.min(value, 5)] : value;
      return x0 + (x1 - x0) * (a.values.indexOf(v) + 0.5) / a.values.length;
   }
   if (value === null) {
      return x0 + SLOT / 2 - 4;
   }
   const from = x0 + SLOT;
   const t = a.kind === 'size'
      ? Math.log10(Math.max(value, 1)) / LOG_SIZE
      : 1 - Math.log10(value + 1) / AGE_MAX;
   return from + (x1 - from) * Math.min(1, Math.max(0, t));
}

// A brush is [from, to, label]: values of the axis, so points of a category axis.
function inBrush(a, brush, value) {
   if (a.kind !== 'category' && value === null) {
      return false;
   }
   const [p, q] = [position(a, brush[0], 0, 1000), position(a, brush[1], 0, 1000)].sort((m, n) => m - n);
   const at = position(a, value, 0, 1000);
   return at >= p - 0.5 && at <= q + 0.5;
}

function histograms(T, s, inner, top, bottom) {
   const axes = axesOf(s);
   const x0 = 22, x1 = inner - 22;
   const band = (bottom - top) / axes.length;
   // What the boxes and the brushes of all axes but `except` let through.
   const passing = (except) => s.records.filter((r) => r.named && axes.every((a) => a.key === except
      || !s.brushes[a.key] || inBrush(a, s.brushes[a.key], r[a.key])));
   const cursor = s.records.find((r) => r.cursor);
   const kids = [];
   axes.forEach((a, i) => {
      const bandTop = Math.round(top + i * band);
      const y = Math.round(bandTop + band - 24);
      kids.push(...axis(T, a, s.brushes[a.key], passing(a.key), cursor, bandTop, y, x0, x1, inner, s.sampled || 1));
   });
   return kids;
}

// One dimension: its title (with the handle to move it), its histogram, the axis line, ticks and the brush.
// `sampled`: how many entries each record of the mockup stands for.
function axis(T, a, brush, records, cursor, top, y, x0, x1, inner, sampled) {
   const kids = [];
   kids.push(text('⋮⋮', 15, top, T, { size: 11, color: T.text3 }));
   kids.push(text(a.label, 31, top, T, { size: 11, weight: 600, color: T.text2 }));
   kids.push(text(Math.round(records.length * sampled).toLocaleString('en-US'), 31 + a.label.length * 6.6 + 6, top, T,
      { size: 11, color: T.text3 }));

   const histTop = top + 22, histH = y - 2 - histTop;
   const step = (x1 - x0 - SLOT) / BINS;
   const slotOf = (r) => {
      if (a.kind === 'category') {
         return 'c' + a.values.indexOf(typeof r[a.key] === 'number' ? DEPTHS[Math.min(r[a.key], 5)] : r[a.key]);
      }
      if (r[a.key] === null) {
         return 'none';
      }
      return 'b' + Math.min(BINS - 1, Math.floor((position(a, r[a.key], x0, x1) - x0 - SLOT) / step));
   };
   const counts = new Map();
   records.forEach((r) => counts.set(slotOf(r), (counts.get(slotOf(r)) || 0) + 1));
   const max = Math.max(1, ...counts.values());
   const catW = Math.min(30, (x1 - x0) / (a.values || []).length - 8);
   counts.forEach((count, slot) => {
      const h = Math.max(2, Math.round(histH * count / max));
      let x, w, centre;
      if (slot === 'none') {
         x = x0;
         w = SLOT - 10;
         centre = null;
      } else if (slot[0] === 'c') {
         centre = a.values[Number(slot.slice(1))];
         x = position(a, centre, x0, x1) - catW / 2;
         w = catW;
      } else {
         x = x0 + SLOT + Number(slot.slice(1)) * step + 1;
         w = step - 2;
         centre = null;
      }
      let inside = true;
      if (brush && slot === 'none') {
         inside = false;
      } else if (brush) {
         inside = a.kind === 'category' ? inBrush(a, brush, centre) : inRange(x + w / 2, a, brush, x0, x1);
      }
      kids.push({ type: 'rectangle', name: 'column', x: x, y: y - 1 - h, width: w, height: h,
         props: { fill: inside ? T.accent : T.text3, opacity: inside ? 1 : 0.45, cornerRadius: [3, 3, 0, 0] } });
   });

   kids.push({ type: 'rectangle', name: 'axis', x: x0, y: y, width: x1 - x0, height: 1, props: { fill: T.text3 } });
   const tick = (label, x, o = {}) => {
      kids.push({ type: 'rectangle', name: 'tick', x: x, y: y, width: 1, height: 4, props: { fill: T.text3 } });
      kids.push(text(label, x - label.length * 2.8, y + 6, T, { size: 10, color: o.color || T.text3,
         weight: o.weight || 400 }));
   };
   if (a.kind === 'category') {
      a.values.forEach((v) => tick(v, position(a, v, x0, x1),
         brush && inBrush(a, brush, v) ? { color: T.accent, weight: 600 } : {}));
   } else {
      tick(a.none, position(a, null, x0, x1));
      a.ticks.forEach(([label, value]) => tick(label, position(a, value, x0, x1)));
   }
   if (cursor) {
      // The entry at the panel's cursor, followed as the cursor moves.
      kids.push({ type: 'ellipse', name: 'cursor', x: position(a, cursor[a.key], x0, x1) - 4, y: y - 3.5, width: 8,
         height: 8, props: { fill: T.text, stroke: T.card, strokeWeight: 1.5 } });
   }

   if (brush) {
      const ends = [position(a, brush[0], x0, x1), position(a, brush[1], x0, x1)].sort((p, q) => p - q);
      const pad = a.kind === 'category' ? (x1 - x0) / a.values.length / 2 : 0;
      const bx = ends[0] - pad, bw = ends[1] - ends[0] + 2 * pad;
      kids.push({ type: 'rectangle', name: 'brush', x: bx, y: histTop - 4, width: bw, height: y - histTop + 8,
         props: { fill: T.accent, opacity: 0.12, cornerRadius: 4 } });
      kids.push({ type: 'rectangle', name: 'brush frame', x: bx, y: histTop - 4, width: bw, height: y - histTop + 8,
         props: { fill: 'none', stroke: T.accent, strokeWeight: 1.5, strokeAlign: 'inside', cornerRadius: 4 } });
      const hy = histTop - 4 + (y - histTop + 8) / 2 - 8;
      [bx - 2, bx + bw - 2].forEach((hx) => kids.push({ type: 'rectangle', name: 'handle', x: hx, y: hy,
         width: 4, height: 16, props: { fill: T.accent, cornerRadius: 2 } }));
      kids.push(text(brush[2], inner - 40 - brush[2].length * 6.6, top, T, { size: 11, weight: 600,
         color: T.accent }));
      kids.push(icon('close', 11, T.text2, inner - 33, top + 2));
   }
   return kids;
}

function inRange(x, a, brush, x0, x1) {
   const [p, q] = [position(a, brush[0], x0, x1), position(a, brush[1], x0, x1)].sort((m, n) => m - n);
   return x >= p && x <= q;
}

// In place of the tree of the active side while F12 looks into subfolders: its folders as an icicle (d3.partition),
// sized by what the other dimensions keep, siblings largest first. On top the panel's folder (a click zooms out),
// below it two levels. A click on a folder picks it, which filters to what it holds; a double click zooms into it. It
// ignores its own pick, so the other folders stay, faded. A folder's own files are one box, outlined.
function icicle(T, data, x) {
   const seg = (label, i) => ({ type: 'frame', name: 'by/' + label, x: 8 + i * 64, y: 6, width: 62, height: 22,
      props: { fill: data.by === label ? T.card : 'none', cornerRadius: 6 },
      children: [text(label, 0, 3, T, { size: 11, color: data.by === label ? T.text : T.text3,
         weight: data.by === label ? 600 : 400, width: 62, align: 'center' })] });
   const kids = [
      { type: 'rectangle', name: 'by', x: 6, y: 4, width: 132, height: 26, props: { fill: T.chrome, cornerRadius: 8 } },
      seg('Size', 0), seg('Items', 1),
   ];
   const top = 38, bottom = WORK_H - 8 - (data.note ? 22 : 0), colW = (TREE_W - 4) / 2;
   kids.push(block(T, data, 0, top, TREE_W, 36, { root: true }));
   const areaTop = top + 40, areaH = bottom - areaTop;
   let y = areaTop;
   data.children.forEach((c) => {
      const h = areaH * c.value / data.value;
      const o = { picked: data.picked === c.name, faded: Boolean(data.picked) && data.picked !== c.name };
      kids.push(block(T, c, 0, y, colW, h - 2, { ...o, files: c.files }));
      let cy = y;
      (c.children || []).forEach((g) => {
         const gh = h * g.value / c.value;
         kids.push(block(T, g, colW + 4, cy, colW, gh - 2, { ...o, files: g.files }));
         cy += gh;
      });
      y += h;
   });
   if (data.note) {
      kids.push(text(data.note, 8, bottom + 4, T, { size: 11, color: T.text3 }));
   }
   return { type: 'frame', name: 'icicle', x: x, y: WORK_Y, width: TREE_W, height: WORK_H, props: { fill: 'none' },
      children: kids };
}

function block(T, n, x, y, w, h, o) {
   let fill = o.root ? T.accentSoft : T.chrome, fg = T.text, fg2 = T.text3;
   if (o.files) {
      fill = T.card;
      fg = T.text2;
   }
   if (o.picked) {
      fill = T.accent;
      fg = T.onAccent;
      fg2 = T.onAccent;
   }
   const kids = [];
   if (h >= 15) {
      kids.push(text(n.name, 8, h >= 34 ? 4 : Math.max(0, (h - 17) / 2), T, { size: 12,
         weight: h >= 34 && !o.files ? 600 : 400, color: fg }));
   }
   if (h >= 34) {
      kids.push(text(n.label, 8, 20, T, { size: 11, color: fg2 }));
   }
   return { type: 'frame', name: 'folder/' + n.name, x: x, y: y, width: w, height: Math.max(1, h),
      props: { fill: fill, cornerRadius: Math.min(6, h / 2), opacity: o.faded ? 0.5 : 1, clip: true,
         stroke: o.files && !o.picked ? T.border : 'none', strokeWeight: 1, strokeAlign: 'inside' },
      children: kids };
}

function footer(T, data, active, inner) {
   const kids = [];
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
   if (data.owner) {
      kids.push(text(data.owner, 80, fy + 12, T, { size: 12, color: T.text3 }));
   }
   const barX = inner - 190;
   kids.push({ type: 'rectangle', name: 'disk', x: barX, y: fy + 18, width: 80, height: 5,
      props: { fill: T.border, cornerRadius: 3 } });
   kids.push({ type: 'rectangle', name: 'disk-used', x: barX, y: fy + 18, width: Math.round(80 * data.used), height: 5,
      props: { fill: active ? T.accent : T.text3, cornerRadius: 3 } });
   kids.push(text(data.free, barX + 88, fy + 12, T, { size: 12, color: T.text3 }));

   return kids;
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
      rk.push(kind !== 'folder'
         ? icon(kind, 16, current && activeSide ? T.accent : T.text2, ix + 16, 6)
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

// `remote`: the active panel shows a server, where files cannot be edited and no terminal opens.
function toolbar(T, leftActive, x, viewing, remote, inspecting, surveying) {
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
         props: { fill: o.bg || 'none', cornerRadius: Math.min(T.radius, 12), opacity: o.off ? 0.4 : 1 }, children: ch };
   };
   const sep = () => ({ type: 'rectangle', name: 'sep', width: 24, height: 1, props: { fill: T.border } });
   const kids = [
      btn('copy', 'copy', { tall: true, fg: T.accent }),
      btn('move', 'move', { tall: true, fg: T.accent }),
      sep(),
      btn('new-folder', 'folderPlus', { fg: T.create }), btn('rename', 'rename', { fg: T.change }),
      btn('delete', 'trash', { fg: T.danger }), btn('undo', 'undo'),
      sep(),
      btn('swap', 'swap'), btn('mirror', 'mirror'), btn('compare', 'compare'), btn('invert-marks', 'invert'),
      sep(),
      btn('view', 'eye', viewing ? { bg: T.accent, fg: T.onAccent } : {}),
      btn('properties', 'properties', inspecting ? { bg: T.accent, fg: T.onAccent } : {}),
      btn('statistics', 'chart', surveying ? { bg: T.accent, fg: T.onAccent } : {}),
      btn('edit', 'edit', { off: remote }), btn('terminal', 'terminal', { off: remote }),
   ];
   return {
      type: 'frame', name: 'center toolbar', x: x, y: WORK_Y, width: BAR_W, height: WORK_H,
      props: { fill: T.card, cornerRadius: BAR_W / 2, layout: 'vertical', gap: 6, crossAlign: 'center',
         mainAlign: 'center', padding: [8, 8, 8, 8], stroke: T.border, strokeWeight: 1, strokeAlign: 'inside' },
      children: kids,
   };
}

function topbar(T, searching) {
   const kids = [
      { type: 'ellipse', name: 'logo-l', x: 16, y: 14, width: 20, height: 20,
         props: { fill: 'none', stroke: T.accent, strokeWeight: 2 } },
      { type: 'ellipse', name: 'logo-r', x: 26, y: 14, width: 20, height: 20,
         props: { fill: 'none', stroke: T.accent, strokeWeight: 2 } },
      {
         type: 'frame', name: 'palette', x: (W - 420) / 2, y: 9, width: 420, height: 30,
         props: { fill: T.card, stroke: searching ? T.accent : T.border, strokeWeight: 1, strokeAlign: 'inside', cornerRadius: 15 },
         children: [
            icon('search', 16, searching ? T.accent : T.text3, 12, 7),
            text('Search files or run a command', 36, 6, T, { size: 13, color: T.text3 }),
            text('Ctrl+Shift+P', 326, 7, T, { size: 11, color: T.text3, width: 80, align: 'right' }),
         ],
      },
      icon('server', 18, T.text2, SETTINGS_X - 34, 15), icon('sliders', 18, T.text2, SETTINGS_X, 15),
      // The app's own, beside the window buttons and looking like them.
      icon('fullScreen', 16, T.text2, W - 169, 16),
      // Drawn by the operating system, where it puts them.
      icon('minimize', 16, T.text2, W - 123, 16), icon('maximize', 16, T.text2, W - 77, 16),
      icon('close', 16, T.text2, W - 31, 16),
   ];
   return { type: 'frame', name: 'top bar', x: 0, y: 0, width: W, height: TOP, props: { fill: 'none' },
      children: kids };
}

function pill(T, x, width, children) {
   return { type: 'frame', name: 'operation', x: x, y: 5, width: width, height: 26,
      props: { fill: T.card, cornerRadius: 13 }, children: children };
}

function statusbar(T, o) {
   const kids = [];
   if (o.running) {
      kids.push(pill(T, GAP, 370, [
         icon(o.rightActive ? 'arrowLeft' : 'arrowRight', 16, T.accent, 10, 5),
         text(o.running.title, 34, 5, T, { size: 12 }),
         { type: 'rectangle', name: 'track', x: 152, y: 10, width: 140, height: 6, props: { fill: T.border, cornerRadius: 3 } },
         ...(o.running.percent ? [{ type: 'rectangle', name: 'progress', x: 152, y: 10, width: 1.4 * o.running.percent,
            height: 6, props: { fill: T.accent, cornerRadius: 3 } }] : []),
         text(o.running.percent + '%', 300, 5, T, { size: 12, color: T.text2, width: 34, align: 'right' }),
         icon('close', 12, T.text2, 346, 7),
      ]));
   }
   if (o.problem) {
      kids.push(pill(T, o.running ? GAP + 378 : GAP, 372, [
         icon('warning', 16, T.danger, 10, 5), text(o.problem, 34, 5, T, { size: 12 }), icon('close', 12, T.text2, 350, 7),
      ]));
   }
   kids.push({
      type: 'frame', name: 'keys-hint', x: W - 12 - 24, y: 7, width: 24, height: 22,
      props: { fill: T.card, stroke: T.border, strokeWeight: 1, strokeAlign: 'inside', cornerRadius: 6 },
      children: [text('?', 0, 3, T, { size: 12, weight: 600, color: T.text2, width: 24, align: 'center' })],
   });
   return { type: 'frame', name: 'status', x: 0, y: H - BOTTOM, width: W, height: BOTTOM, props: { fill: 'none' },
      children: kids };
}

const SHADOW = [{ type: 'dropShadow', color: '#00000047', offset: [0, 4], radius: 18 }];

// A button in a card: icon, its key, its name.
function option(T, label, ico, o = {}) {
   const fg = o.fill ? T.onAccent : T.text;
   return {
      type: 'frame', name: 'option/' + label, height: 31,
      props: { fill: o.fill || T.chrome, cornerRadius: 8, layout: 'horizontal', gap: 6, crossAlign: 'center',
         padding: [0, 10, 0, 10], sizingH: 'hug' },
      children: [icon(ico, 14, o.fill ? T.onAccent : T.text2, 0, 0),
         ...(o.key ? [text(o.key, 0, 0, T, { size: 11, weight: 700, color: o.fill ? T.onAccent : T.text3 })] : []),
         text(label, 0, 0, T, { color: fg })],
   };
}

// Questions and messages: at the bottom of the panel they are about, never a dialog.
function card(T, side, o) {
   const width = PANEL_W - 2 * FRAME - 20;
   const x = (side === 'left' ? PANEL_LEFT_X : PANEL_RIGHT_X) + FRAME + 10;
   const rowY = [o.height - 46 - (o.options2 ? 37 : 0), o.height - 46];
   const row = (options, y) => ({ type: 'frame', name: 'options', x: 16, y: y, width: width - 32, height: 31,
      props: { fill: 'none', layout: 'horizontal', gap: 6 }, children: options });
   return {
      type: 'frame', name: 'card', x: x, y: WORK_Y + WORK_H - FRAME - FOOT_H - 11 - o.height, width: width, height: o.height,
      props: { fill: T.card, cornerRadius: T.radius, stroke: o.danger ? T.danger : T.accent, strokeWeight: 1.5,
         strokeAlign: 'inside', effects: SHADOW },
      children: [icon(o.icon, 18, o.iconColor || T.accent, 16, 16), text(o.title, 44, 15, T, { size: 14, weight: 600 }),
         ...o.content, row(o.options, rowY[0]), ...(o.options2 ? [row(o.options2, rowY[1])] : [])],
   };
}

// Filled: allowed. Tinted: the marked files differ.
function permissions(T) {
   const field = (str, y) => ({ type: 'frame', name: 'field', x: 68, y: y, width: 150, height: 30,
      props: { fill: T.win, cornerRadius: 8 }, children: [text(str, 10, 6, T)] });
   const button = (letter, i, y, on) => ({ type: 'frame', name: 'permission/' + letter, x: 226 + i * 48, y: y, width: 40,
      height: 30, props: { fill: on ? T.accent : T.chrome, cornerRadius: 8 },
      children: [text(letter, 0, 6, T, { font: 'Consolas', color: on ? T.onAccent : T.text3, width: 40, align: 'center' })] });
   const buttons = (allowed, y) => ['r', 'w', 'x'].map((l, i) => button(l, i, y, allowed.includes(l)));
   return card(T, 'left', { icon: 'lock', title: 'Permissions of deploy.sh', height: 280, content: [
      ...['Read', 'Write', 'Run'].map((t, i) => text(t, 226 + i * 48, 46, T, { size: 11, color: T.text3, width: 40, align: 'center' })),
      label('Owner', 72), field('deploy', 66), ...buttons('rwx', 66),
      label('Group', 108), field('www-data', 102), ...buttons('rx', 102),
      label('Others', 144), ...buttons('', 138),
      label('Mode', 180), field('750', 174), text('rwxr-x---', 226, 181, T, { font: 'Consolas', color: T.text2 })],
      options: [option(T, 'OK', 'check', { fill: T.accent }), option(T, 'Cancel', 'close')] });
}

// The servers used before, the latest first, and a field for another one.
function connect(T) {
   const width = PANEL_W - 2 * FRAME - 52;
   const row = (name, i) => ({ type: 'frame', name: 'server/' + name, x: 16, y: 48 + i * 41, width: width, height: 37,
      props: { fill: T.chrome, cornerRadius: 8 }, children: [icon('server', 16, T.text2, 11, 10),
         text(name, 36, 9, T), icon('close', 12, T.text3, width - 24, 12)] });
   return card(T, 'left', { icon: 'server', title: 'Connect to server', height: 248, content: [
      row('dewald@web01', 0), row('root@nas:2222', 1), entry(T, 'user@host', 134, T.text3)],
      options: [option(T, 'Connect', 'check', { fill: T.accent }), option(T, 'Cancel', 'close')] });
}

function entry(T, str, y, color) {
   return { type: 'frame', name: 'field', x: 16, y: y, width: PANEL_W - 2 * FRAME - 52, height: 33,
      props: { fill: T.win, cornerRadius: 8 }, children: [text(str, 10, 7, T, { color: color || T.text })] };
}

function palette(T, rows) {
   return {
      type: 'frame', name: 'palette results', x: (W - 420) / 2, y: 45, width: 420, height: 12 + rows.length * 32,
      props: { fill: T.card, cornerRadius: T.radius, stroke: T.border, strokeWeight: 1, strokeAlign: 'inside', effects: SHADOW },
      children: rows.map(([ico, name, hint], i) => ({
         type: 'frame', name: 'result/' + name, x: 7, y: 6 + i * 32, width: 406, height: 32,
         props: { fill: i === 0 ? T.accent : 'none', cornerRadius: 8 },
         children: [
            icon(ico, 16, i === 0 ? T.onAccent : ico === 'star' || ico === 'folder' ? T.folder : T.text3, 10, 8,
               { filled: ico === 'star' || ico === 'folder' }),
            text(name, 36, 7, T, { color: i === 0 ? T.onAccent : T.text }),
            text(hint, 190, 8, T, { size: 11, color: i === 0 ? T.onAccent : T.text3, width: 206, align: 'right' }),
         ],
      })),
   };
}

// Opens under its button, and only holds what cannot be changed faster elsewhere.
function settings(T) {
   const width = 340;
   const choice = (ico, i, chosen) => ({
      type: 'frame', name: 'theme/' + ico, x: 180 + i * 48, y: 52, width: 44, height: 32,
      props: { fill: chosen ? T.accent : T.chrome, cornerRadius: 8 },
      children: [icon(ico, 18, chosen ? T.onAccent : T.text2, 13, 7)],
   });
   const small = (ico, x) => ({ type: 'frame', name: 'button/' + ico, x: x, y: 130, width: 32, height: 32,
      props: { fill: T.chrome, cornerRadius: 8 }, children: [icon(ico, 16, T.text2, 8, 8)] });
   return {
      type: 'frame', name: 'settings card', x: W - width - 12, y: TOP + 2, width: width, height: 226,
      props: { fill: T.card, cornerRadius: T.radius, stroke: T.accent, strokeWeight: 1.5, strokeAlign: 'inside',
         effects: SHADOW },
      children: [
         icon('sliders', 18, T.accent, 16, 15), text('Settings', 44, 14, T, { size: 14, weight: 600 }),
         icon('close', 14, T.text3, width - 30, 17),
         text('Theme', 16, 59, T, { color: T.text2 }), choice('screen', 0, true), choice('sun', 1), choice('moon', 2),
         text('Editor', 16, 106, T, { color: T.text2 }),
         { type: 'frame', name: 'editor', x: 16, y: 130, width: 232, height: 32, props: { fill: T.win, cornerRadius: 8 },
            children: [text('Visual Studio Code', 10, 7, T), text('automatic', 150, 8, T,
               { size: 11, color: T.text3, width: 72, align: 'right' })] },
         small('folder', 256), small('undo', 292),
         text('Hidden files', 16, 185, T, { color: T.text2 }),
         text('Ctrl+.', 210, 186, T, { size: 11, color: T.text3, width: 60, align: 'right' }),
         { type: 'frame', name: 'switch (off)', x: 284, y: 184, width: 40, height: 22, props: { fill: T.text3, cornerRadius: 11 },
            children: [{ type: 'ellipse', name: 'knob', x: 3, y: 3, width: 16, height: 16, props: { fill: '#FFFFFF' } }] },
      ],
   };
}

const PANEL_LEFT_X = GAP + TREE_W + GAP, PANEL_RIGHT_X = PANEL_LEFT_X + PANEL_W + GAP + BAR_W + GAP;

// Opens from the logo. The address is shortened, but copied whole.
function about(T) {
   const width = 420, inner = width - 32;
   const lines = ['Mandorla is Italian for almond. It is the shape you get where', 'two circles overlap. In old church art it frames holy figures,',
      'and many see in it the place where heaven and earth meet.', 'Here the two circles are two folders, side by side, and the', 'work happens in between: you copy, move and compare from',
      'one to the other.', '', 'Dewald Pretorius, DevLambda'];
   const ring = (x) => ({ type: 'ellipse', name: 'ring', x: x, y: 17, width: 26, height: 26,
      props: { fill: 'none', stroke: T.accent, strokeWeight: 2 } });
   const link = (label, ico, x, w) => ({ type: 'frame', name: 'link/' + label, x: x, y: 226, width: w, height: 31,
      props: { fill: T.chrome, cornerRadius: 8 }, children: [icon(ico, 14, T.text2, 10, 8), text(label, 30, 6, T)] });
   const address = (coin, value, y) => ({ type: 'frame', name: 'donate/' + coin, x: 16, y: y, width: inner, height: 33,
      props: { fill: T.win, cornerRadius: 8 }, children: [text(coin, 10, 7, T, { color: T.text2 }),
         text(value, 84, 8, T, { font: 'Consolas', size: 12 }), icon('copy', 14, T.text2, inner - 26, 9)] });
   return {
      type: 'frame', name: 'about card', x: 12, y: TOP + 2, width: width, height: 347,
      props: { fill: T.card, cornerRadius: T.radius, stroke: T.accent, strokeWeight: 1.5, strokeAlign: 'inside',
         effects: SHADOW },
      children: [ring(16), ring(29), text('Mandorla Commander', 68, 13, T, { size: 14, weight: 600 }),
         text('Version 1.0.0', 68, 33, T, { size: 12, color: T.text3 }), icon('close', 14, T.text3, width - 30, 17),
         ...lines.map((line, i) => text(line || ' ', 16, 62 + i * 19, T, { color: T.text2 })),
         link('Project', 'folder', 16, 86), link('What is new', 'clock', 108, 114),
         text('It is free. A donation helps me to keep going.', 16, 275, T, { color: T.text2 }),
         address('Bitcoin', 'bc1qp729g02c…y3dw6eevex', 298)],
   };
}

// Dragging the marked files of the left panel over the right one. Nothing of it moves the layout.
function dragging(T) {
   const width = PANEL_W - 2 * FRAME - 20;
   const strip = {
      type: 'frame', name: 'delete strip', x: PANEL_LEFT_X + FRAME + 10,
      y: WORK_Y + WORK_H - FRAME - FOOT_H - 10 - 46, width: width, height: 46,
      props: { fill: T.dangerFill, opacity: 0.8, cornerRadius: 8, layout: 'horizontal', gap: 8, crossAlign: 'center',
         mainAlign: 'center' },
      children: [icon('trash', 18, T.onAccent, 0, 0), text('Drop to delete', 0, 0, T, { weight: 700, color: T.onAccent })],
   };
   const target = { type: 'frame', name: 'drop target', x: PANEL_RIGHT_X, y: WORK_Y, width: PANEL_W, height: WORK_H,
      props: { fill: 'none', cornerRadius: T.radius, stroke: T.accent, strokeWeight: FRAME, strokeAlign: 'inside' } };
   const ghost = {
      type: 'frame', name: 'drag label', x: PANEL_RIGHT_X + 180, y: WORK_Y + 300, width: 124, height: 28,
      props: { fill: T.accent, cornerRadius: 6, layout: 'horizontal', gap: 6, crossAlign: 'center',
         padding: [0, 10, 0, 10], effects: SHADOW },
      children: [icon('copy', 14, T.onAccent, 0, 0), text('Copy 3 items', 0, 0, T, { color: T.onAccent })],
   };
   return [target, strip, ghost];
}

function windowFrame(T, name, px, py, o = {}) {
   const left = !o.rightActive;
   const barX = PANEL_LEFT_X + PANEL_W + GAP;
   return {
      type: 'frame', name: name, x: px, y: py, width: W, height: H, props: { fill: T.win, clip: true },
      children: [
         topbar(T, o.searching),
         o.icicle ? icicle(T, o.icicle, GAP) : tree(T, o.leftTree || LEFT_TREE, left, GAP),
         panel(T, { ...LEFT, ...o.left }, left, PANEL_LEFT_X),
         toolbar(T, left, barX, Boolean(o.preview), Boolean(o.left && o.left.remote), Boolean(o.properties),
            Boolean(o.stats)),
         panel(T, { ...RIGHT, ...o.right }, !left, PANEL_RIGHT_X, o.preview, o.properties, o.stats),
         tree(T, RIGHT_TREE, !left, PANEL_RIGHT_X + PANEL_W + GAP),
         statusbar(T, o), ...(o.overlay || []),
      ],
   };
}

const MARKED = { marked: [6, 7, 8], cursor: 8, footer: '3 marked · 3.6 MB' };

// Entries for the statistics: [type, size or null, and ages in hours of modified, created and accessed, null where
// not known, and the depth below the panel's folder]. "Today" is Dec 14, at five in the afternoon.
function random(seed) {
   return () => {
      seed = (seed + 0x6D2B79F5) | 0;
      let t = Math.imul(seed ^ (seed >>> 15), 1 | seed);
      t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
      return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
   };
}
const logUniform = (r, lo, hi) => Math.exp(Math.log(lo) + r() * (Math.log(hi) - Math.log(lo)));
function weighted(r, weights) {
   let t = r() * weights.reduce((sum, w) => sum + w[1], 0);
   for (const [value, weight] of weights) {
      t -= weight;
      if (t <= 0) {
         return value;
      }
   }
   return weights[0][0];
}
const SIZE_RANGE = { '.jpg': [2e6, 6e6], '.png': [5e4, 2e6], '.pdf': [1e5, 5e6], '.docx': [2e4, 5e5],
   '.txt': [500, 2e4], '.mp4': [5e7, 2e9], '.zip': [1e6, 1e9], '.xlsx': [1e4, 2e5], '.js': [500, 1e5],
   '.java': [500, 3e4], '.class': [500, 2e4], '.json': [100, 1e5], '.md': [200, 2e4], 'No ext': [100, 1e6],
   Other: [1e3, 1e8], '.o': [1e3, 1e6], '.rlib': [1e4, 5e6], '.d': [200, 5e3], '.rs': [500, 5e4],
   '.toml': [200, 3e3] };
function randomEntries(seed, count, types, o = {}) {
   const r = random(seed);
   return Array.from({ length: count }, () => {
      const type = weighted(r, types);
      const folder = type === 'Folders';
      const modified = logUniform(r, 1, 43000);
      return { type: type, size: folder ? null : logUniform(r, ...SIZE_RANGE[type]), modified: modified,
         created: r() < 0.08 ? null : Math.min(43000, modified * logUniform(r, 1, 20)),
         accessed: r() < 0.05 ? null : modified * logUniform(r, 0.02, 1),
         depth: Math.max(0, Math.floor(logUniform(r, 1, 7)) - (folder ? 1 : 0)), named: o.named === true };
   });
}
const ageOf = (date) => {
   const [month, day] = date.split(' ');
   const days = { Oct: 31 - day + 44, Nov: 30 - day + 14, Dec: 14 - day }[month];
   return days === 0 ? 5 : days * 24 + 8;
};
const bytesOf = (size) => {
   const m = /([\d.]+) (B|KB|MB|GB)/.exec(size);
   return m === null ? null : Number(m[1]) * { B: 1, KB: 1e3, MB: 1e6, GB: 1e9 }[m[2]];
};
// The rows of a panel as entries: created a while before they were last changed, read since.
const entriesOf = (rows, cursor) => rows.map((row, i) => ({
   type: row[0] === 'd' ? 'Folders' : row[1].slice(row[1].lastIndexOf('.')), size: row[0] === 'd' ? null
      : bytesOf(row[2]), modified: ageOf(row[3]), created: ageOf(row[3]) * (1.1 + (i * 37 % 10) / 3),
   accessed: ageOf(row[3]) * (0.1 + (i * 13 % 7) / 10), depth: row[5] ? row[5].split('/').length - 1 : 0,
   named: true, cursor: i === cursor }));

// F12 on the Projects folder of LEFT, without subfolders: its 11 entries, nothing filtered.
const STATS_PROJECTS = { name: 'Projects', detail: '11 items · 90 MB', subfolders: false, query: '', extensions: '',
   types: ['Folders', '.exe', '.pdf', '.png', '.xlsx', '.md', '.txt'], brushes: {},
   records: entriesOf(LEFT.rows, LEFT.cursor) };

// D:\Backup\2026 with its subfolders, filtered: "lisbon", .jpg or .png, modified 2 days to 3 weeks ago.
const LISBON_ROWS = [
   ...Array.from({ length: 19 }, (_, i) => ['f', 'lisbon-' + String(i + 1).padStart(3, '0') + '.jpg',
      (3.4 + (i * 7 % 9) / 10).toFixed(1) + ' MB',
      'Dec ' + String(i < 14 ? 3 + Math.floor(i / 4) : 8 + i - 14).padStart(2, '0'), '', 'photos/']),
   ['f', 'lisbon-map.png', '640 KB', 'Dec 10', '', 'december/'], ['f', 'lisbon-route.png', '1.4 MB', 'Dec 10', '',
      'december/'], ['f', 'lisbon-ticket.png', '180 KB', 'Dec 11', '', 'december/'],
   ['f', 'lisbon-wifi.png', '1.1 MB', 'Dec 12', '', 'december/'],
];
const LISBON = { crumbs: ['D:', 'Backup'], here: '2026', rows: LISBON_ROWS, cursor: 2, marked: [], favourite: false,
   footer: '23 items', free: '1.4 TB free', used: 0.31,
   filter: { count: '23 of 4,120', by: '"lisbon" · .jpg .png · modified 2 days – 3 weeks ago' } };
// Also named lisbon, but kept out by a brush: other types, or modified longer ago.
const LISBON_OTHERS = [
   ['.mp4', 3.2e8, 200], ['.mp4', 6.1e8, 210], ['.mp4', 1.4e8, 330], ['.pdf', 4.1e5, 300], ['.txt', 2e3, 100],
   ['.txt', 900, 120], ['.jpg', 3.6e6, 2100], ['.jpg', 4.2e6, 2300], ['.jpg', 3.1e6, 2400], ['.jpg', 3.9e6, 8000],
   ['.png', 7e5, 4500], ['.jpg', 3.3e6, 9100],
].map(([type, size, modified]) => ({ type: type, size: size, modified: modified, created: modified * 1.05,
   accessed: Math.min(modified, 400), depth: modified > 1000 ? 2 : 1, named: true }));
const BACKUP_TYPES = [['Folders', 5], ['.jpg', 44], ['.png', 10], ['.pdf', 9], ['.docx', 7], ['.txt', 5], ['.mp4', 3],
   ['.zip', 2], ['.xlsx', 2], ['Other', 13]];
const STATS_LISBON = { name: '2026', detail: '4,120 items · 38.6 GB', subfolders: true, query: 'lisbon',
   extensions: '', types: BACKUP_TYPES.map((t) => t[0]),
   brushes: { type: ['.jpg', '.png', '.jpg .png'], modified: [504, 48, '2 days – 3 weeks ago'] },
   records: [...randomEntries(7, 190, BACKUP_TYPES), ...entriesOf(LISBON_ROWS, 2), ...LISBON_OTHERS] };

// The Projects folder with its subfolders, still being counted.
const DEEP = { rows: [
   ['d', 'archive', '', 'Nov 02'], ['d', 'docs', '', 'Dec 14', '', 'mandorla/'], ['d', 'kwanzar', '', 'Dec 09'],
   ['d', 'mandorla', '', 'Dec 14'], ['d', 'mandorla-app', '', 'Dec 14', '', 'mandorla/'],
   ['d', 'mandorla-core', '', 'Dec 14', '', 'mandorla/'], ['d', 'meta', '', 'Dec 11'],
   ['d', 'resolver-mcp', '', 'Dec 03'], ['d', 'src', '', 'Dec 09', '', 'kwanzar/'],
   ['d', 'src', '', 'Dec 03', '', 'resolver-mcp/'], ['f', 'ARCHITECTURE.md', '9 KB', 'Dec 14', '', 'mandorla/docs/'],
   ['f', 'budget-2026.xlsx', '38 KB', 'Dec 01'], ['f', 'build.yml', '3 KB', 'Dec 12', '', 'mandorla/.github/'],
   ['f', 'cover.png', '1.2 MB', 'Nov 28'], ['f', 'design-review.pdf', '2.4 MB', 'Dec 12'],
   ['f', 'index.js', '14 KB', 'Dec 03', '', 'resolver-mcp/src/'], ['f', 'main.rs', '6 KB', 'Dec 09', '', 'kwanzar/src/'],
   ['f', 'notes.md', '4 KB', 'Dec 14'], ['f', 'package.json', '1 KB', 'Dec 03', '', 'resolver-mcp/'],
   ['f', 'pom.xml', '5 KB', 'Dec 14', '', 'mandorla/'], ['f', 'readme.txt', '2 KB', 'Dec 14'],
   ['f', 'setup.exe', '86 MB', 'Oct 17'],
], cursor: 0, footer: '58,210 items', filter: { count: '58,210', by: 'in subfolders · counting…' } };
const PROJECT_TYPES = [['Folders', 4812], ['.js', 12880], ['.java', 9402], ['.class', 8977], ['.json', 3310],
   ['.md', 1204], ['.png', 940], ['.txt', 610], ['No ext', 2105], ['Other', 13970]];
const STATS_DEEP = { name: 'Projects', detail: '58,210 · 1.9 GB · counting…', counting: true, subfolders: true,
   query: '', extensions: '', types: PROJECT_TYPES.map((t) => t[0]), brushes: {}, sampled: 58210 / 261,
   records: [...randomEntries(11, 260, PROJECT_TYPES, { named: true }),
      { ...entriesOf(DEEP.rows.slice(0, 1), 0)[0] }] };
// The folders of D:\Backup\2026, sized by the 23 entries the filter keeps; those without any are left out.
const ICICLE_LISBON = { name: '2026', label: '79 MB · 23 items', value: 79.3, by: 'Size',
   note: '+ november and 2 more, with none', children: [
      { name: 'photos', label: '76 MB · 19', value: 76, children: [
         { name: '19 files', label: '76 MB', value: 76, files: true }] },
      { name: 'december', label: '3.3 MB · 4', value: 3.3, children: [
         { name: '4 files', label: '3.3 MB', value: 3.3, files: true }] },
   ] };
// The folders of Projects; while counting they grow.
const PROJECT_FOLDERS = [
   { name: 'mandorla', label: '820 MB', value: 820, children: [
      { name: 'mandorla-app', label: '310 MB', value: 310 }, { name: 'mandorla-core', label: '220 MB', value: 220 },
      { name: 'target', label: '180 MB', value: 180 }, { name: 'docs', label: '60 MB', value: 60 },
      { name: '12 files', label: '50 MB', value: 50, files: true }] },
   { name: 'kwanzar', label: '610 MB', value: 610, children: [
      { name: 'target', label: '520 MB', value: 520 }, { name: 'src', label: '70 MB', value: 70 },
      { name: '5 files', label: '20 MB', value: 20, files: true }] },
   { name: 'resolver-mcp', label: '310 MB', value: 310, children: [
      { name: 'node_modules', label: '280 MB', value: 280 }, { name: 'src', label: '24 MB', value: 24 },
      { name: '4 files', label: '6 MB', value: 6, files: true }] },
   { name: 'archive', label: '90 MB', value: 90, children: [
      { name: '34 files', label: '90 MB', value: 90, files: true }] },
   { name: '6 files', label: '88 MB', value: 88, files: true },
   { name: 'meta', label: '40 MB', value: 40, children: [
      { name: 'notes', label: '30 MB', value: 30 }, { name: '3 files', label: '10 MB', value: 10, files: true }] },
];
const ICICLE_DEEP = { name: 'Projects', label: '1.9 GB so far', value: 1958, by: 'Size', children: PROJECT_FOLDERS };
const ICICLE_PICKED = { ...ICICLE_DEEP, label: '2.0 GB · 61,904 items', picked: 'kwanzar' };

// Projects, counted to the end, with the folder kwanzar picked in the icicle.
const KWANZAR = { rows: [
   ['d', 'src', '', 'Dec 09', '', 'kwanzar/'], ['d', 'target', '', 'Dec 09', '', 'kwanzar/'],
   ['d', 'debug', '', 'Dec 09', '', 'kwanzar/target/'], ['d', 'deps', '', 'Dec 09', '', 'kwanzar/target/debug/'],
   ['d', 'parser', '', 'Dec 08', '', 'kwanzar/src/'], ['d', 'release', '', 'Dec 02', '', 'kwanzar/target/'],
   ['f', 'ast.rs', '18 KB', 'Dec 08', '', 'kwanzar/src/parser/'], ['f', 'Cargo.lock', '41 KB', 'Dec 09', '', 'kwanzar/'],
   ['f', 'Cargo.toml', '1 KB', 'Dec 09', '', 'kwanzar/'], ['f', 'eval.rs', '22 KB', 'Dec 09', '', 'kwanzar/src/'],
   ['f', 'kwanzar', '9.4 MB', 'Dec 09', '', 'kwanzar/target/debug/'],
   ['f', 'kwanzar.d', '2 KB', 'Dec 09', '', 'kwanzar/target/debug/'], ['f', 'lexer.rs', '11 KB', 'Dec 08', '',
      'kwanzar/src/parser/'], ['f', 'lib.rs', '3 KB', 'Dec 09', '', 'kwanzar/src/'],
   ['f', 'libkwanzar.rlib', '2.1 MB', 'Dec 09', '', 'kwanzar/target/'],
   ['f', 'main.rs', '6 KB', 'Dec 09', '', 'kwanzar/src/'], ['f', 'mod.rs', '2 KB', 'Dec 08', '', 'kwanzar/src/parser/'],
   ['f', 'README.md', '4 KB', 'Nov 30', '', 'kwanzar/'], ['f', 'tests.rs', '9 KB', 'Dec 09', '', 'kwanzar/src/'],
   ['f', 'value.rs', '7 KB', 'Dec 07', '', 'kwanzar/src/'],
], cursor: 9, footer: '9,240 items', filter: { count: '9,240 of 61,904', by: 'in kwanzar' } };
const RUST_TYPES = [['Folders', 900], ['.o', 2100], ['.rlib', 1800], ['.d', 1700], ['.rs', 1400], ['.json', 300],
   ['.toml', 40], ['.md', 20], ['No ext', 700], ['Other', 280]];
const STATS_KWANZAR = { name: 'Projects', detail: '61,904 items · 2.0 GB', subfolders: true, query: '',
   extensions: '', types: RUST_TYPES.map((t) => t[0]), brushes: {}, sampled: 9240 / 181,
   records: [...randomEntries(13, 180, RUST_TYPES, { named: true }), ...entriesOf(KWANZAR.rows.slice(9, 10), 0)] };

const label = (str, y) => text(str, 16, y, T, { color: T.text2 });
const cancel = option(T, 'Cancel', 'close');

const STATES = [
   ['Command palette', { searching: true, overlay: [palette(T, [
      ['star', 'Projects', 'C:\\Users\\dewald'], ['star', '2026', 'D:\\Backup'], ['server', 'dewald@web01', 'Server'],
      ['copy', 'Copy to other panel', 'F5'], ['compare', 'Compare folders', ''], ['undo', 'Undo', 'Ctrl+Z'],
      ['swap', 'Switch panel', 'Tab'], ['folder', 'Open', 'Enter'], ['clock', 'photos', 'D:\\Backup\\2026'],
      ['file', 'notes.md', ''],
   ])] }],
   ['New folder or rename', { overlay: [card(T, 'left', { icon: 'folderPlus', title: 'New folder', height: 163,
      content: [{ type: 'frame', name: 'field', x: 16, y: 48, width: PANEL_W - 2 * FRAME - 52, height: 33,
         props: { fill: T.win, cornerRadius: 8 }, children: [text('drafts', 10, 7, T)] }],
      options: [option(T, 'OK', 'check', { fill: T.accent }), cancel] })] }],
   ['Copying, name taken', { left: { cursor: 9 }, running: { title: 'Copying 4 items', percent: 42 },
      overlay: [card(T, 'right', { icon: 'warning', iconColor: T.danger, title: 'readme.txt already exists', height: 186,
         content: [label('New', 46), label('Existing', 69),
            text('2 KB', 78, 46, T, { color: T.text2 }), text('Dec 14, 2026  16:48', 122, 46, T, { weight: 600 }),
            text('1 KB', 78, 69, T, { color: T.text2 }), text('Jan 4, 2026  09:12', 122, 69, T, { color: T.text2 })],
         options: [option(T, 'Keep both', 'copy', { fill: T.accent, key: 'K' }), option(T, 'Replace', 'swap', { key: 'R' }),
            option(T, 'Skip', 'arrowRight', { key: 'S' }), option(T, 'Stop', 'close')],
         options2: [option(T, 'Same for all', 'check', { key: 'A' })] })] }],
   ['Deleting for good', { left: MARKED, overlay: [card(T, 'left', { icon: 'warning', iconColor: T.danger, danger: true,
      title: 'Delete 3 items permanently?', height: 125, content: [label('The Recycle Bin is turned off for this drive', 47)],
      options: [option(T, 'Delete permanently', 'trash', { fill: T.dangerFill, key: 'D' }), cancel] })] }],
   ['View (F3)', { left: { cursor: 8 }, preview: { name: 'notes.md', size: '4 KB',
      lines: ['# Release notes', '', '- Undo for copy, move and rename', '- Programs open in their own folder', '',
         'Next: settings'] } }],
   ['Properties (F9), Windows', { left: { cursor: 7 }, properties: { icon: 'file', name: 'design-review.pdf',
      detail: 'PDF document', sections: [
         ['General', [['Folder', String.raw`C:\Users\dewald\Projects`], ['Size', '2.4 MB  ·  2,516,582 bytes'],
            ['Type', 'application/pdf']]],
         ['Times', [['Created', 'Nov 30, 2026  10:02'], ['Modified', 'Dec 12, 2026  14:37', { edit: 'edit' }],
            ['Accessed', 'Dec 18, 2026  08:15']]],
         ['Access', [['Owner', String.raw`DESKTOP-7Q\dewald`], ['Attributes', '', { flags: [['Read-only', false],
            ['Hidden', false], ['System', false], ['Archive', true]] }]]],
         ['Details', [['Streams', 'Zone.Identifier']]],
      ] } }],
   ['Properties of a folder, Linux, dark', { left: { ...UNIX, cursor: 1 }, leftTree: UNIX_TREE, properties: {
      icon: 'folder', name: 'shared', detail: 'Folder', sections: [
         ['General', [['Folder', '/srv/www'], ['Contains', '1,204 files, 87 folders'],
            ['Size', '3.4 GB  ·  counting…', { dim: true }]]],
         ['Times', [['Modified', 'Dec 10, 2026  09:41', { edit: 'edit' }], ['Accessed', 'Dec 18, 2026  07:58'],
            ['Changed', 'Dec 10, 2026  09:41']]],
         ['Access', [['Owner', 'deploy'], ['Group', 'www-data'],
            ['Permissions', 'rwxrwsr-x  2775', { edit: 'lock', mono: true }]]],
         ['Details', [['Inode', '1048593', { mono: true }], ['Device', '259,2', { mono: true }],
            ['Hard links', '4'], ['Attributes', 'user.origin']]],
      ] } }, true],
   ['Properties of marked files', { left: MARKED, properties: { icon: 'check', name: '3 items', detail: '3 files',
      sections: [
         ['General', [['Folder', String.raw`C:\Users\dewald\Projects`], ['Size', '3.6 MB  ·  3,779,620 bytes']]],
         ['Times', [['Modified', 'Nov 28 – Dec 14, 2026', { edit: 'edit' }]]],
         ['Access', [['Attributes', '', { flags: [['Read-only', 'mixed'], ['Hidden', false], ['System', false],
            ['Archive', true]] }]]],
      ] } }],
   ['Statistics (F12)', { stats: STATS_PROJECTS }],
   ['Statistics, filtered', { left: LISBON, icicle: ICICLE_LISBON, stats: STATS_LISBON }],
   ['Statistics of subfolders, counting, dark', { left: DEEP, icicle: ICICLE_DEEP, stats: STATS_DEEP }, true],
   ['Statistics, a folder picked', { left: KWANZAR, icicle: ICICLE_PICKED, stats: STATS_KWANZAR }],
   ['Marked, with a problem reported', { left: MARKED, problem: 'setup.exe: Access denied, or in use by another program' }],
   ['Something did not work', { left: { cursor: 10 }, overlay: [card(T, 'left', { icon: 'warning', iconColor: T.danger,
      title: 'Could not be opened', height: 125, content: [label('setup.exe no longer exists', 47)],
      options: [option(T, 'Close', 'close', { fill: T.accent })] })] }],
   ['Permissions, on Linux', { left: UNIX, leftTree: UNIX_TREE, overlay: [permissions(T)] }],
   ['Connect to server', { overlay: [connect(T)] }],
   ['Connecting', { overlay: [card(T, 'left', { icon: 'server', title: 'Connecting to web01…', height: 106,
      content: [], options: [cancel] })] }],
   ['No connection', { overlay: [card(T, 'left', { icon: 'warning', iconColor: T.danger, title: 'No connection to web01',
      height: 125, content: [label('There is no computer with this name', 47)],
      options: [option(T, 'Close', 'close', { fill: T.accent })] })] }],
   ['Server not known yet', { overlay: [card(T, 'left', { icon: 'server', title: 'Is this the right server?', height: 163,
      content: [label('web01 is new here. Its fingerprint is', 47),
         text('SHA256:PE2qJl3Z4KdNjvRm0jDBx9o9LX26yd9H9aUhMkvDU4w', 16, 66, T, { color: T.text2 }),
         label('Compare it if you can.', 85)],
      options: [option(T, 'Trust it', 'check', { fill: T.accent, key: 'T' }), cancel] })] }],
   ['Signing in', { overlay: [card(T, 'left', { icon: 'lock', title: 'Password of dewald on web01', height: 139,
      content: [entry(T, '••••••••', 48)], options: [option(T, 'OK', 'check', { fill: T.accent }), cancel] })] }],
   ['Password not accepted', { overlay: [card(T, 'left', { icon: 'lock', title: 'Password of dewald on web01', height: 164,
      content: [label('That was not accepted. Try again.', 47), entry(T, '', 73)],
      options: [option(T, 'OK', 'check', { fill: T.accent }), cancel] })] }],
   ['A server, and the offer of a key', { left: SERVER, leftTree: SERVER_TREE, overlay: [card(T, 'left', { icon: 'lock',
      title: 'Sign in without a password from now on?', height: 164,
      content: [label('Makes a key file on this computer that opens web01.', 47),
         entry(T, 'Passphrase for the key file, or leave empty', 73, T.text3)],
      options: [option(T, 'Set up', 'check', { fill: T.accent }), option(T, 'Not now', 'close')] })] }],
   ['The key is set up, dark', { left: SERVER, leftTree: SERVER_TREE, overlay: [card(T, 'left', { icon: 'check',
      title: 'Done', height: 125, content: [label('web01 no longer needs the password', 47)],
      options: [option(T, 'Close', 'close', { fill: T.accent })] })] }, true],
   ['Dragging to copy', { left: MARKED, overlay: dragging(T) }],
   ['About', { overlay: [about(T)] }],
   ['Settings, light', { overlay: [settings(T)] }],
   ['Settings, dark', { overlay: [settings(T)] }, true],
];

const script = [];
const run = (command, params) => script.push({ command: command, params: params });
const page = (name) => run('page.add', { name: name });
const add = (frame, dark) => {
   run('node.create', frame);
   // Acts on the frame just made, which is selected.
   run('variable.setMode', { collection: COLLECTION, mode: dark ? 'Dark' : 'Light' });
};

run('variable.createCollection', { name: COLLECTION, modes: ['Light', 'Dark'] });
Object.keys(LIGHT).forEach((token) => run('variable.create',
   { collection: COLLECTION, name: token, type: 'color', values: { Light: LIGHT[token], Dark: DARK[token] } }));

run('page.rename', { name: 'Main window' });
[false, true].forEach((dark) => [false, true].forEach((rightActive) => add(windowFrame(T,
   (dark ? 'Dark' : 'Light') + (rightActive ? ', right active' : ', left active'),
   rightActive ? W + SPACE : 0, dark ? H + SPACE : 0, { rightActive: rightActive }), dark)));

page('States');
STATES.forEach(([name, o, dark], i) => add(
   windowFrame(T, name, (i % 3) * (W + SPACE), Math.floor(i / 3) * (H + SPACE), o), dark));

run('page.select', { index: 0 });
process.stdout.write(JSON.stringify(script));
